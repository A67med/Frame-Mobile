/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.library.countOf
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicAlbum
import com.a67med.frame.music.MusicArtist
import com.a67med.frame.music.MusicFolder
import com.a67med.frame.music.MusicPlaylist
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.NowPlaying
import com.a67med.frame.music.SmartSongs
import com.a67med.frame.music.facts
import com.a67med.frame.music.formatTotalLength
import com.a67med.frame.music.hasArtwork
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.songCount
import com.a67med.frame.music.toPlaybackItem
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion

/** What holds songs and has a page of its own: an album, an artist, a folder or a playlist. */
@Immutable
internal sealed interface MusicGroup {
  /** Its name in lists, selections and transitions between screens. */
  val key: String
  val title: String
  val facts: String
  val songs: List<MusicSong>

  /** What the player gets. A playlist can also hold addresses on the web. */
  val items: List<PlaybackItem> get() = songs.map { it.toPlaybackItem() }
  val screen: Screen

  class Album(
    val album: MusicAlbum,
    /** False where the page already says who made it. */
    namesArtist: Boolean = true,
  ) : MusicGroup {
    override val key = "album:${album.id}"
    override val title get() = album.title
    override val facts = if (namesArtist) album.facts else joinFacts(album.year.takeIf { it > 0 }?.toString(), songCount(album.songs.size))
    override val songs get() = album.songs
    override val screen get() = FrameAlbumScreen(album.id)
  }

  class Artist(
    val artist: MusicArtist,
  ) : MusicGroup {
    override val key = "artist:${artist.id}"
    override val title get() = artist.name
    override val facts = joinFacts(artist.albums.size.takeIf { it > 0 }?.let { countOf(it, "album") }, songCount(artist.songs.size))
    override val songs get() = artist.songs
    override val screen get() = FrameArtistScreen(artist.id)
  }

  class Folder(
    val folder: MusicFolder,
  ) : MusicGroup {
    override val key = "folder:${folder.id}"
    override val title get() = folder.name
    override val facts =
      joinFacts(songCount(folder.songs.size), formatTotalLength(folder.durationMs), folder.path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }?.let { "in $it" })
    override val songs get() = folder.songs
    override val screen get() = FrameMusicFolderScreen(folder.id)
  }

  class Playlist(
    val playlist: MusicPlaylist,
  ) : MusicGroup {
    override val key = "playlist:${playlist.id}"
    override val title get() = playlist.name
    override val facts = playlist.facts
    override val songs get() = playlist.songs
    override val items get() = playlist.entries.mapNotNull { it.toPlaybackItem() }
    override val screen get() = FramePlaylistScreen(playlist.id)
  }

  class Smart(
    val smart: SmartSongs,
  ) : MusicGroup {
    override val key = "smart:${smart.playlist.id}"
    override val title get() = smart.playlist.name
    override val facts = songCount(smart.songs.size)
    override val songs get() = smart.songs
    override val screen get() = FrameSmartPlaylistScreen(smart.playlist.id)
  }
}

@Composable
internal fun GroupCover(
  group: MusicGroup,
  size: CoverSize,
  modifier: Modifier = Modifier,
) {
  when (group) {
    is MusicGroup.Album -> MusicCover(remember(group) { group.songs.firstOrNull { it.hasArtwork } }, size, modifier, icon = Icons.RoundedFilled.Album)
    is MusicGroup.Artist -> ArtistCover(group.title, group.songs, size, modifier)
    is MusicGroup.Folder -> MusicCollage(group.songs, size, modifier, icon = Icons.RoundedFilled.Folder)
    is MusicGroup.Playlist -> PlaylistCover(group.playlist, size, modifier)
    is MusicGroup.Smart -> MusicCollage(group.songs, size, modifier, isAutomatic = true)
  }
}

/** The chosen items of one list. While nothing is chosen, a tap opens or plays. */
@Stable
internal class MusicSelection(
  initial: Set<String> = emptySet(),
  private val onTick: () -> Unit = {},
) {
  var keys by mutableStateOf(initial)
    private set

  val isActive: Boolean get() = keys.isNotEmpty()

  /** Null outside of selecting. */
  fun stateOf(key: String): Boolean? = if (isActive) key in keys else null

  fun toggle(key: String) {
    onTick()
    keys = if (key in keys) keys - key else keys + key
  }

  fun choose(chosen: Collection<String>) {
    keys = chosen.toSet()
  }

  fun clear() {
    keys = emptySet()
  }

  /** Nothing may stay chosen that can no longer be seen, or an action would reach it unnoticed. */
  fun keepOnly(visible: Set<String>) {
    if (keys.any { it !in visible }) keys = keys.filterTo(linkedSetOf()) { it in visible }
  }
}

@Composable
internal fun rememberMusicSelection(): MusicSelection {
  val haptics = rememberAppHaptics()
  val saver =
    remember(haptics) {
      Saver<MusicSelection, ArrayList<String>>(
        // The saved state of an app has little room, so a very long selection is not kept in it.
        save = { if (it.keys.size <= 400) ArrayList(it.keys) else ArrayList() },
        restore = { MusicSelection(it.toSet(), haptics::tick) },
      )
    }
  return rememberSaveable(saver = saver) { MusicSelection(onTick = haptics::tick) }
}

internal val MusicSong.selectionKey: String get() = "song:$id"

/** Whether [path] plays now. Null when it is not the current song. */
internal fun NowPlaying?.stateOf(path: String): Boolean? = if (this?.path == path) !isPaused else null

/** The songs of a page. A tap plays from there on, holding a song or its button opens what else can be done. */
internal fun LazyListScope.songRows(
  songs: List<MusicSong>,
  now: NowPlaying?,
  selection: MusicSelection,
  actions: FrameMusicActions,
  modifier: Modifier = Modifier,
  subtitle: (MusicSong) -> String = { it.facts },
  onPlay: (Int) -> Unit = { actions.play(songs, it) },
  onMore: (MusicSong) -> Unit = actions::show,
  coverSize: Dp = 50.dp,
  /** Its number on an album. Other lists show covers. */
  number: ((MusicSong) -> Int)? = null,
) {
  itemsIndexed(songs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
    val isPlaying = now.stateOf(song.path)
    val key = song.selectionKey
    FrameSongRow(
      title = song.title,
      subtitle = subtitle(song),
      isPlaying = isPlaying,
      isSelected = selection.stateOf(key),
      onClick = { if (selection.isActive) selection.toggle(key) else onPlay(index) },
      onLongClick = { if (selection.isActive) selection.toggle(key) else onMore(song) },
      trailing = { SongMenuButton(song.title) { onMore(song) } },
      coverSize = coverSize,
      modifier = modifier.then(frameItemMotion()),
    ) {
      if (number != null) SongNumber(number(song), isPlaying) else SongRowCover(song, isPlaying)
    }
  }
}

@Composable
internal fun SongMenuButton(
  title: String,
  onClick: () -> Unit,
) {
  FrameIconButton(
    onClick,
    Icons.RoundedFilled.MoreVert,
    "Actions for $title",
    containerColor = Color.Transparent,
    tint = FrameTheme.colors.textSecondary,
  )
}

/** An album, artist, folder or playlist as a row, in the measure of a song. */
@Composable
internal fun MusicGroupRow(
  group: MusicGroup,
  selection: MusicSelection,
  actions: FrameMusicActions,
  modifier: Modifier = Modifier,
  coverSize: Dp = 50.dp,
) {
  val flight = rememberPictureFlight(group.key)
  FrameSongRow(
    title = group.title,
    subtitle = if (group is MusicGroup.Album) joinFacts(group.facts, songCount(group.songs.size)) else group.facts,
    isSelected = selection.stateOf(group.key),
    onClick = { if (selection.isActive) selection.toggle(group.key) else actions.open(group) },
    onLongClick = { if (selection.isActive) selection.toggle(group.key) else actions.show(group) },
    trailing = { SongMenuButton(group.title) { actions.show(group) } },
    coverSize = coverSize,
    modifier = modifier.then(flight.card),
  ) {
    GroupCover(group, CoverSize.ROW, Modifier.matchParentSize().then(flight.picture))
  }
}

/** The same as a card with a large cover. */
@Composable
internal fun MusicGroupCard(
  group: MusicGroup,
  selection: MusicSelection?,
  actions: FrameMusicActions,
  modifier: Modifier = Modifier,
) {
  FrameMusicCard(
    title = group.title,
    subtitle = group.facts,
    isSelected = selection?.stateOf(group.key),
    isCentered = group is MusicGroup.Artist,
    sharedElementKey = group.key,
    onClick = { if (selection?.isActive == true) selection.toggle(group.key) else actions.open(group) },
    onLongClick = { if (selection?.isActive == true) selection.toggle(group.key) else actions.show(group) },
    modifier = modifier,
  ) { cover -> GroupCover(group, CoverSize.CARD, cover) }
}
