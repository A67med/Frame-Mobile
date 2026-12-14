// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A cancelled grid cell releases only its own interest in an image. */
internal class ImageRequests<T>(
  private val scope: CoroutineScope,
) {
  private class Flight<T>(
    val work: Deferred<T>,
    var users: Int = 0,
  )

  private val flights = mutableMapOf<String, Flight<T>>()

  suspend fun join(
    key: String,
    load: suspend () -> T,
  ): T {
    val flight =
      synchronized(flights) {
        flights
          .getOrPut(key) { Flight(scope.async(start = CoroutineStart.LAZY) { load() }) }
          .also { it.users++ }
      }
    return try {
      flight.work.await()
    } finally {
      val cancel =
        synchronized(flights) {
          if (--flight.users == 0) flights.remove(key) else null
        }
      cancel?.work?.cancel()
    }
  }
}

internal const val MAX_IMAGE_BYTES = 6 * 1024 * 1024

internal fun InputStream.readImage(
  length: Long,
  checkActive: () -> Unit,
): ByteArray? {
  if (length == 0L || length > MAX_IMAGE_BYTES) return null
  val bytes = ByteArrayOutputStream(16 * 1024)
  val buffer = ByteArray(16 * 1024)
  while (true) {
    checkActive()
    val count = read(buffer)
    if (count < 0) break
    if (bytes.size() + count > MAX_IMAGE_BYTES) return null
    bytes.write(buffer, 0, count)
  }
  if (bytes.size() == 0 || length > 0 && bytes.size().toLong() != length) return null
  return bytes.toByteArray()
}

/** Accessed under the image cache lock. Keep legacy .img filenames for offline upgrades. */
internal class PosterStore(
  val directory: File,
  private val limit: Long,
) {
  private val entries = LinkedHashMap<File, Long>(16, 0.75f, true)
  private var total = 0L

  init {
    directory.listFiles().orEmpty().sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name }).forEach {
      val size = it.length()
      if (it.extension == "img" && size in 1L..MAX_IMAGE_BYTES.toLong()) {
        entries[it] = size
        total += size
      } else if (it.isFile) {
        it.delete()
      }
    }
    trim()
  }

  fun read(file: File): ByteArray? {
    val size = entries[file] ?: return null
    val data = runCatching { file.inputStream().use { it.readImage(size) {} } }.getOrNull()
    if (data == null) remove(file) else file.setLastModified(System.currentTimeMillis())
    return data
  }

  fun remove(file: File) {
    if (file.delete() || !file.exists()) total -= entries.remove(file) ?: 0L
  }

  fun put(
    file: File,
    bytes: ByteArray,
  ) {
    if (bytes.size !in 1..MAX_IMAGE_BYTES || bytes.size > limit) return
    directory.mkdirs()
    val temp = File.createTempFile("frame", ".tmp", directory)
    try {
      temp.writeBytes(bytes)
      Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
      total += bytes.size - (entries.put(file, bytes.size.toLong()) ?: 0L)
      trim()
    } finally {
      temp.delete()
    }
  }

  private fun trim() {
    if (total <= limit) return
    for (old in entries.keys.toList()) {
      remove(old)
      if (total <= limit) break
    }
  }
}
