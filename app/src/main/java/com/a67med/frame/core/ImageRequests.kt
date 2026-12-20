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

private const val TMDB_IMAGE_PREFIX = "https://image.tmdb.org/t/p/"
private val TMDB_FALLBACK_SIZES = listOf("w342", "w500", "w780", "w185", "w300", "w154")

/**
 * Given a TMDB image URL, returns candidate alternate size URLs for the same asset path so
 * offline mode and network failures can seamlessly reuse an already-cached variant.
 */
internal fun tmdbImageFallbackUrls(url: String): List<String> {
  if (!url.startsWith(TMDB_IMAGE_PREFIX)) return emptyList()
  val rest = url.removePrefix(TMDB_IMAGE_PREFIX)
  val slash = rest.indexOf('/')
  if (slash <= 0 || slash >= rest.lastIndex) return emptyList()
  val currentSize = rest.substring(0, slash)
  val assetPath = rest.substring(slash) // keeps leading '/'
  return TMDB_FALLBACK_SIZES
    .filter { it != currentSize }
    .map { size -> "$TMDB_IMAGE_PREFIX$size$assetPath" }
}

/**
 * Bounded cooldown cache preventing repeated failed network attempts during scrolling
 * while allowing quick recovery after transient outages or explicit cache clears.
 */
internal class ImageFailureCooldown(
  private val maxEntries: Int = 512,
  private val transientTtlMs: Long = 30_000L,
  private val permanentTtlMs: Long = 5L * 60_000L,
) {
  private val expiresAtByUrl = LinkedHashMap<String, Long>(32, 0.75f, true)

  @Synchronized
  fun isInCooldown(
    url: String,
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val expiresAt = expiresAtByUrl[url] ?: return false
    if (nowMs >= expiresAt) {
      expiresAtByUrl.remove(url)
      return false
    }
    return true
  }

  @Synchronized
  fun recordFailure(
    url: String,
    permanent: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val ttl = if (permanent) permanentTtlMs else transientTtlMs
    expiresAtByUrl[url] = nowMs + ttl
    if (expiresAtByUrl.size > maxEntries) {
      val iter = expiresAtByUrl.entries.iterator()
      while (expiresAtByUrl.size > maxEntries && iter.hasNext()) {
        val _ = iter.next()
        iter.remove()
      }
    }
  }

  @Synchronized
  fun clear(url: String) {
    expiresAtByUrl.remove(url)
  }

  @Synchronized
  fun clearAll() {
    expiresAtByUrl.clear()
  }
}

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

  fun contains(file: File): Boolean = entries.containsKey(file)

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
