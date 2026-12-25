/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.music.MusicResultKind
import com.a67med.frame.music.MusicResults
import com.a67med.frame.music.NowPlaying
import com.a67med.frame.theme.frameItemMotion

private const val FIRST_SONGS = 5

/** What a search in Music found, by kind. The kind that fits best comes first. */
@Composable
internal fun MusicResultsList(
  /** Null while it is searched for the first time. */
  results: MusicResults?,
  query: String,
  now: NowPlaying?,
  state: LazyListState,
  actions: FrameMusicActions,
  bottom: Dp,
  onClear: () -> Unit,
) {
  if (results == null) {
    Spacer(Modifier.fillMaxSize())
    return
  }
  if (results.isEmpty) {
    FrameEmptyState(
      title = "Nothing found",
      message = "No song, album, artist, playlist or folder matches “$query”.",
      primaryActionLabel = "Clear search",
      onPrimaryAction = onClear,
      icon = Icons.RoundedFilled.SearchOff,
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom),
    )
    return
  }
  var allSongs by rememberSaveable(results.query) { mutableStateOf(false) }
  // Not used for selecting here, but the rows expect one.
  val selection = remember { MusicSelection() }
  val albums = remember(results) { results.albums.map { MusicGroup.Album(it) } }
  val artists = remember(results) { results.artists.map { MusicGroup.Artist(it) } }
  val lists = remember(results) { results.playlists.map { MusicGroup.Playlist(it) } + results.smartPlaylists.map { MusicGroup.Smart(it) } }
  val folders = remember(results) { results.folders.map { MusicGroup.Folder(it) } }
  LazyColumn(state = state, contentPadding = PaddingValues(top = 4.dp, bottom = bottom), modifier = Modifier.fillMaxSize()) {
    for (kind in results.kinds) {
      when (kind) {
        MusicResultKind.SONGS -> {
          item(key = "songsTitle", contentType = "title") {
            FrameSectionHeader(
              "Songs",
              actionLabel = if (!allSongs && results.songs.size > FIRST_SONGS) "All ${results.songs.size}" else null,
              onActionClick = { allSongs = true },
              horizontalPadding = 16.dp,
            )
          }
          val shown = if (allSongs) results.songs else results.songs.take(FIRST_SONGS)
          songRows(shown, now, selection, actions, Modifier.padding(horizontal = 8.dp), onPlay = { actions.play(results.songs, it) })
        }
        MusicResultKind.ARTISTS -> {
          item(key = "artistsTitle", contentType = "title") { FrameSectionHeader("Artists", horizontalPadding = 16.dp) }
          item(key = "artists", contentType = "shelf") { MusicShelf(artists, actions) }
        }
        MusicResultKind.ALBUMS -> {
          item(key = "albumsTitle", contentType = "title") { FrameSectionHeader("Albums", horizontalPadding = 16.dp) }
          item(key = "albums", contentType = "shelf") { MusicShelf(albums, actions) }
        }
        MusicResultKind.PLAYLISTS -> {
          item(key = "playlistsTitle", contentType = "title") { FrameSectionHeader("Playlists", horizontalPadding = 16.dp) }
          items(lists, key = { it.key }, contentType = { "row" }) { MusicGroupRow(it, selection, actions, Modifier.padding(horizontal = 8.dp).then(frameItemMotion())) }
        }
        MusicResultKind.FOLDERS -> {
          item(key = "foldersTitle", contentType = "title") { FrameSectionHeader("Folders", horizontalPadding = 16.dp) }
          items(folders, key = { it.key }, contentType = { "row" }) { MusicGroupRow(it, selection, actions, Modifier.padding(horizontal = 8.dp).then(frameItemMotion())) }
        }
      }
    }
  }
}
