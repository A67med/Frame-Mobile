/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import android.content.Context
import app.gyrolet.mpvrx.utils.logging.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/** Keeps the finished parts of translations that were stopped, for a month. */
internal class TranslationStore(
  private val folder: File,
) {
  constructor(context: Context) : this(File(context.filesDir, "ai_translation_cache"))

  @Serializable
  private data class Saved(
    val words: Map<Int, String>,
  )

  /** A translation goes on with another provider or model too, which is why someone may have changed it. */
  fun memoryOf(
    file: String,
    language: String,
  ): TranslationMemory {
    val digest = MessageDigest.getInstance("SHA-256").digest("$file\u001F${language.trim().lowercase()}".toByteArray())
    val place = File(folder, digest.joinToString("") { "%02x".format(it) } + ".json")
    return object : TranslationMemory {
      override fun load(): Map<Int, String> =
        if (place.isFile) runCatching { json.decodeFromString(Saved.serializer(), place.readText()).words }.getOrDefault(emptyMap()) else emptyMap()

      override fun save(words: Map<Int, String>) {
        runCatching {
          folder.mkdirs()
          // A half-written file would lose everything that was finished before.
          val next = File(folder, place.name + ".new")
          next.writeText(json.encodeToString(Saved.serializer(), Saved(words)))
          if (!next.renameTo(place)) {
            place.delete()
            next.renameTo(place)
          }
        }.onFailure { Log.w("TranslationStore", "Could not keep a translation", it) }
      }

      override fun clear() {
        place.delete()
      }
    }
  }

  fun size(): Long = files().sumOf(File::length)

  fun clear() {
    files().forEach(File::delete)
  }

  fun forgetOld(now: Long = System.currentTimeMillis()) {
    files().filter { now - it.lastModified() > KEPT_MS }.forEach(File::delete)
  }

  private fun files(): List<File> = folder.listFiles()?.filter(File::isFile).orEmpty()

  private companion object {
    const val KEPT_MS = 30L * 24 * 60 * 60 * 1000
    val json = Json { ignoreUnknownKeys = true }
  }
}
