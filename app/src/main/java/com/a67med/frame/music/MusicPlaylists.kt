/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.net.Uri
import androidx.compose.runtime.Immutable
import app.gyrolet.mpvrx.database.entities.PlaylistEntity
import app.gyrolet.mpvrx.database.entities.PlaylistItemEntity
import app.gyrolet.mpvrx.database.repository.PlaylistItemInput
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.ui.player.PlaybackItem

/** One place in a playlist. [song] is null for what is not in the library, such as a web address. */
@Immutable
class PlaylistEntry(
  val item: PlaylistItemEntity,
  val song: MusicSong?,
) {
  val id: Int get() = item.id
  val isPlayable: Boolean get() = song != null || item.filePath.startsWith("http://", true) || item.filePath.startsWith("https://", true)
  val title: String get() = song?.title ?: item.fileName.ifBlank { item.filePath.substringAfterLast('/') }

  override fun equals(other: Any?): Boolean = other is PlaylistEntry && item == other.item && song == other.song

  override fun hashCode(): Int = item.hashCode()
}

/** A playlist the user made, or Favorites. */
@Immutable
data class MusicPlaylist(
  val id: Int,
  val name: String,
  val isFavorites: Boolean,
  val updatedAt: Long,
  val entries: List<PlaylistEntry>,
) {
  val songs: List<MusicSong> = entries.mapNotNull { it.song }
  val paths: Set<String> = entries.mapTo(hashSetOf()) { it.item.filePath }
  val unavailable: Int = entries.count { !it.isPlayable }

  val facts: String
    get() =
      joinFacts(
        songCount(entries.size),
        formatTotalLength(songs.sumOf { it.durationMs }),
        if (unavailable > 0) "$unavailable not found" else null,
      )

  companion object {
    fun of(
      playlist: PlaylistEntity,
      items: List<PlaylistItemEntity>,
      library: MusicLibrary,
    ) = MusicPlaylist(
      id = playlist.id,
      name = playlist.name,
      isFavorites = playlist.name.equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true),
      updatedAt = playlist.updatedAt,
      entries = items.sortedBy { it.position }.map { PlaylistEntry(it, library.songAt(it.filePath)) },
    )
  }
}

/** A smart playlist with the songs it holds now. */
@Immutable
data class SmartSongs(
  val playlist: SmartPlaylist,
  val songs: List<MusicSong>,
)

/** Favorites is found by its name, so no other playlist can have it. */
internal fun canNamePlaylist(name: String): Boolean = name.isNotBlank() && !name.trim().equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true)

/** What the player gets for an entry. Null when its file was not found. */
internal fun PlaylistEntry.toPlaybackItem(): PlaybackItem? =
  song?.toPlaybackItem() ?: if (isPlayable) PlaybackItem.fromUri(item.filePath, title = title, mimeType = "audio/*") else null

/** What the player holds, in the form in which it is added to a playlist. */
internal fun MusicLibrary?.playlistItems(items: List<PlaybackItem>): List<PlaylistItemInput> =
  items.map { item ->
    this?.songAt(item.originalUri)?.toPlaylistItem()
      ?: PlaylistItemInput(filePath = item.originalUri, fileName = item.title?.ifBlank { null } ?: Uri.decode(item.originalUri).substringAfterLast('/'))
  }

/** The form in which songs are added to a playlist. The name finds the song again if its file moves. */
internal fun MusicSong.toPlaylistItem() = PlaylistItemInput(filePath = path, fileName = fileName.ifBlank { title })
