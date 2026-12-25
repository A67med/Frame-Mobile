/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import androidx.compose.runtime.Immutable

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
  val isEmpty: Boolean
    get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty() && smartPlaylists.isEmpty() && folders.isEmpty()
}

/** Searches titles, artists, albums and names. Every word of [query] has to be found; its order, accents and case do not matter. */
fun searchMusic(
  query: String,
  library: MusicLibrary,
  playlists: List<MusicPlaylist> = emptyList(),
  smartPlaylists: List<SmartSongs> = emptyList(),
): MusicResults {
  val words = musicSearchWords(query)
  if (words.isEmpty()) return MusicResults(query)
  val text = words.joinToString(" ")

  fun String.matches() = musicKey(this).let { name -> words.all { it in name } }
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

/** The name itself, then names that start with the search, then those with a word that does, then the rest. */
internal fun <T> List<T>.closestFirst(
  text: String,
  name: (T) -> String,
): List<T> =
  map { item ->
    val key = musicKey(name(item))
    val distance =
      when {
        key == text -> 0
        key.startsWith(text) -> 1
        " $text" in key -> 2
        text in key -> 3
        else -> 4
      }
    distance to item
  }.sortedBy { it.first }.map { it.second }
