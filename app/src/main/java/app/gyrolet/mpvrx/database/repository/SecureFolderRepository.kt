/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.database.repository

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.gyrolet.mpvrx.database.dao.SecureMediaDao
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Read-only inventory of older installations. Only a verified user-directed export retires a source. */
class SecureFolderRepository(private val dao: SecureMediaDao) {
  private val lock = Mutex()
  private data class Entry(val source: File, val name: String, val mime: String, val id: Long?)

  private suspend fun entries(context: Context): List<Entry> {
    val root = File(context.filesDir, "secure_media")
    val indexed = dao.getAll().map { Entry(File(it.secureFilePath), it.fileName, it.mimeType, it.id) }
    val paths = indexed.mapTo(mutableSetOf()) { it.source.absolutePath }
    return indexed + root.listFiles().orEmpty().filter { it.isFile && it.absolutePath !in paths }.map {
      Entry(it, it.name, "application/octet-stream", null)
    }
  }

  suspend fun pending(context: Context): Int = withContext(Dispatchers.IO) { entries(context).size }

  suspend fun recover(context: Context, destination: Uri): Int = withContext(Dispatchers.IO) {
    lock.withLock {
      val folder = DocumentFile.fromTreeUri(context, destination) ?: throw IOException("Folder unavailable")
      val root = File(context.filesDir, "secure_media").canonicalFile
      val resolver = context.contentResolver
      var recovered = 0
      for (entry in entries(context)) {
        currentCoroutineContext().ensureActive()
        val source = entry.source
        if (source.canonicalFile.parentFile != root || !source.isFile) continue
        val name = File(entry.name).name.ifBlank { source.name }
        try {
          // SAF createDocument allocates a new document even when the display name already exists.
          val target = folder.createFile(entry.mime.ifBlank { "application/octet-stream" }, name) ?: continue
          var verified = false
          try {
            val original = source.inputStream().use { input ->
              (resolver.openOutputStream(target.uri, "w") ?: throw IOException()).use { digest(input, it) }
            }
            val restored = (resolver.openInputStream(target.uri) ?: throw IOException()).use { digest(it) }
            check(MessageDigest.isEqual(original, restored))
            verified = true
            // Removing the index first leaves a discoverable orphan if the process dies before unlink.
            entry.id?.let { dao.deleteById(it) }
            if (source.delete()) recovered++
          } finally {
            if (!verified) runCatching { target.delete() }
          }
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          // Continue independent files. A failed source remains in the next inventory.
        }
      }
      recovered
    }
  }

  private suspend fun digest(input: InputStream, output: OutputStream? = null): ByteArray {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
      currentCoroutineContext().ensureActive()
      val count = input.read(buffer)
      if (count < 0) break
      output?.write(buffer, 0, count)
      hash.update(buffer, 0, count)
    }
    return hash.digest()
  }
}
