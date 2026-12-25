/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import androidx.compose.runtime.Immutable
import com.a67med.frame.core.closestFirst
import com.a67med.frame.core.distanceOf
import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords

/** What a search finds in the music library, the closest first. */
@Immutable
data class MusicResults(
  val query: String = "",
  val songs: List<MusicSong> = emptyList(),
  val albums: List<MusicAlbum> = emptyList(),
  val artists: List<MusicArtist> = emptyList(),
  val playlists: List<MusicPlaylist> = emptyList(),
  val smartPlaylists: List<SmartSongs> = emptyList(),
  val folders: List<MusicFolder> = emptyList(),
) {
  /** What was found, with the kind whose first result fits best at the front. */
  val kinds: List<MusicResultKind> =
    searchWords(query).joinToString(" ").let { text ->
      listOf(
        MusicResultKind.SONGS to songs.firstOrNull()?.title,
        MusicResultKind.ARTISTS to artists.firstOrNull()?.name,
        MusicResultKind.ALBUMS to albums.firstOrNull()?.title,
        MusicResultKind.PLAYLISTS to (playlists.map { it.name } + smartPlaylists.map { it.playlist.name }).minByOrNull { distanceOf(it, text) },
        MusicResultKind.FOLDERS to folders.firstOrNull()?.name,
      ).filter { it.second != null }.sortedBy { distanceOf(it.second.orEmpty(), text) }.map { it.first }
    }

  val isEmpty: Boolean get() = kinds.isEmpty()
}

enum class MusicResultKind { SONGS, ARTISTS, ALBUMS, PLAYLISTS, FOLDERS }

/** Searches titles, artists, albums and names. Every word of [query] has to be found; its order, accents and case do not matter. */
fun searchMusic(
  query: String,
  library: MusicLibrary,
  playlists: List<MusicPlaylist> = emptyList(),
  smartPlaylists: List<SmartSongs> = emptyList(),
): MusicResults {
  val words = searchWords(query)
  if (words.isEmpty()) return MusicResults(query)
  val text = words.joinToString(" ")

  fun String.matches() = searchKey(this).let { name -> words.all { it in name } }
  return MusicResults(
    query = query,
    songs = library.songs.filter { it.matches(words) }.closestFirst(text) { it.title },
    albums = library.albums.filter { it.matches(words) }.closestFirst(text) { it.title },
    artists = library.artists.filter { it.id.isNotEmpty() && it.matches(words) }.closestFirst(text) { it.name },
    playlists = playlists.filter { it.name.matches() }.closestFirst(text) { it.name },
    smartPlaylists = smartPlaylists.filter { it.playlist.name.matches() }.closestFirst(text) { it.playlist.name },
    folders = library.folders.filter { it.matches(words) }.closestFirst(text) { it.name },
  )
}
