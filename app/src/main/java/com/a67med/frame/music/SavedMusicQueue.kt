/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import kotlinx.serialization.Serializable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The queue of songs that played last, kept so that it can go on after Frame was closed. */
@Serializable
data class SavedMusicQueue(
  val paths: List<String>,
  val index: Int,
  val seconds: Int = 0,
  /** The places in [paths] in the order a shuffled queue plays them, or empty. */
  val order: List<Int> = emptyList(),
) {
  /** Songs that are no longer in the library are left out. Null when the one that played is among them. */
  fun restoredFrom(library: MusicLibrary): RestoredQueue? {
    val current = paths.getOrNull(index)?.let(library::songAt) ?: return null
    val songs = ArrayList<MusicSong>(paths.size)
    val newIndexes = HashMap<Int, Int>()
    paths.forEachIndexed { place, path ->
      library.songAt(path)?.let {
        newIndexes[place] = songs.size
        songs += it
      }
    }
    val isNearEnd = current.durationMs > 0 && seconds >= current.durationMs / 1000L - NEAR_END_SECONDS
    return RestoredQueue(
      songs = songs,
      index = newIndexes.getValue(index),
      seconds = if (isNearEnd) 0 else seconds.coerceAtLeast(0),
      order = if (order.size == paths.size) order.mapNotNull(newIndexes::get) else emptyList(),
    )
  }
}

data class RestoredQueue(
  val songs: List<MusicSong>,
  val index: Int,
  val seconds: Int,
  val order: List<Int>,
) {
  val song: MusicSong get() = songs[index]
}

/**
 * Two files, because the songs of a queue rarely change while the position does all the time. The
 * position names its song, so the two can never be mixed up.
 */
internal class SavedMusicQueueFiles(
  directory: File,
) {
  private val queueFile = File(directory, "music_queue_v1.json")
  private val positionFile = File(directory, "music_position_v1.txt")

  fun saveQueue(queue: SavedMusicQueue) = queueFile.replaceWith(rulesJson.encodeToString(queue))

  fun savePosition(
    index: Int,
    path: String,
    seconds: Int,
  ) = positionFile.replaceWith("$index\n$seconds\n$path")

  fun read(): SavedMusicQueue? =
    runCatching {
      val queue = rulesJson.decodeFromString<SavedMusicQueue>(queueFile.readText())
      val (index, seconds, path) = runCatching { positionFile.readText().split('\n', limit = 3) }.getOrNull() ?: return@runCatching queue
      val at = index.toInt()
      if (queue.paths.getOrNull(at) == path) queue.copy(index = at, seconds = seconds.toInt()) else queue
    }.getOrNull()

  fun delete() {
    queueFile.delete()
    positionFile.delete()
  }

  /** A process that ends halfway leaves the old file. */
  private fun File.replaceWith(text: String) {
    val next = File(parentFile, "$name.next")
    next.writeText(text)
    Files.move(next.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
  }
}

// Not in a companion: a private one hides the serializer of the class, and nothing can be saved.
private const val NEAR_END_SECONDS = 5
