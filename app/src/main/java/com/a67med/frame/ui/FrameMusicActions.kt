/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.utils.media.MediaUtils
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.music.MusicPlaylist
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.PlaylistEntry
import com.a67med.frame.music.SongFormat
import com.a67med.frame.music.albumTitleOf
import com.a67med.frame.music.canNamePlaylist
import com.a67med.frame.music.discOf
import com.a67med.frame.music.formatLength
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.playlistItems
import com.a67med.frame.music.songCount
import com.a67med.frame.music.toPlaybackItem
import com.a67med.frame.music.toVideo
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameDropdownMenu
import com.a67med.frame.theme.FrameDropdownMenuItem
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * What can be done with songs and what holds them, the same on every page of Music and in search
 * results. Holding an item opens one sheet with one set of actions.
 */
@Stable
class FrameMusicActions internal constructor(
  private val context: Context,
  /** Lives as long as the screen. A sheet's own scope ends when it closes, which would cut its work short. */
  internal val scope: CoroutineScope,
  private val playback: MusicPlayback,
  private val store: MusicLibraryStore,
  private val feed: FrameMusicFeed,
  private val snackbar: SnackbarHostState,
  private val navigate: (Screen) -> Unit,
) {
  internal sealed interface Panel {
    /** [from] is the playlist the song was held in, so that it can be taken out. */
    class Song(
      val song: MusicSong,
      val from: MusicPlaylist? = null,
      val entry: PlaylistEntry? = null,
    ) : Panel

    class Group(
      val group: MusicGroup,
      /** Opened from the page of the group itself. */
      val isOnPage: Boolean,
    ) : Panel

    class About(
      val song: MusicSong,
    ) : Panel

    class Collect(
      val items: List<PlaybackItem>,
      val suggestedName: String,
    ) : Panel
  }

  internal var panel by mutableStateOf<Panel?>(null)

  /** Set by pages whose items can be selected together. Gets the key of the item. */
  internal var onSelect: ((String) -> Unit)? = null

  /** Called when something is opened or played from this page. */
  internal var onOpened: () -> Unit = {}
  internal var deleting by mutableStateOf<List<MusicSong>>(emptyList())
  internal var isDeleting by mutableStateOf(false)
  internal var renaming by mutableStateOf<MusicPlaylist?>(null)
  internal var removing by mutableStateOf<List<MusicGroup>>(emptyList())

  fun show(song: MusicSong) {
    panel = Panel.Song(song)
  }

  internal fun show(
    entry: PlaylistEntry,
    playlist: MusicPlaylist,
  ) {
    panel = entry.song?.let { Panel.Song(it, playlist, entry) }
  }

  internal fun show(
    group: MusicGroup,
    isOnPage: Boolean = false,
  ) {
    panel = Panel.Group(group, isOnPage)
  }

  internal fun open(group: MusicGroup) = navigate(group.screen)

  internal fun open(screen: Screen) = navigate(screen)

  fun play(
    songs: List<MusicSong>,
    index: Int = 0,
  ) = playItems(songs.map { it.toPlaybackItem() }, index)

  internal fun playItems(
    items: List<PlaybackItem>,
    index: Int = 0,
  ) {
    onOpened()
    playback.play(context, items, index)
  }

  internal fun shuffle(items: List<PlaybackItem>) = playback.shuffle(context, items)

  internal fun playNext(items: List<PlaybackItem>) {
    if (items.isEmpty()) return
    if (playback.playNext(context, items)) tell("${nameOf(items)} ${if (items.size == 1) "plays" else "play"} next")
  }

  internal fun addToQueue(items: List<PlaybackItem>) {
    if (items.isEmpty()) return
    if (playback.addToQueue(context, items)) tell("Added ${nameOf(items)} to the queue")
  }

  internal fun collect(
    items: List<PlaybackItem>,
    suggestedName: String = "",
  ) {
    if (items.isNotEmpty()) panel = Panel.Collect(items, suggestedName)
  }

  private fun nameOf(items: List<PlaybackItem>) = if (items.size == 1) "“${items.first().title}”" else songCount(items.size)

  fun setFavorite(
    songs: List<MusicSong>,
    isFavorite: Boolean,
    /** The heart in a sheet already shows what happened. */
    tells: Boolean = true,
  ) {
    scope.launch {
      feed.setFavorite(songs, isFavorite)
      val what = if (songs.size == 1) "“${songs.first().title}”" else songCount(songs.size)
      if (tells) say(if (isFavorite) "Added $what to Favorites" else "Removed $what from Favorites")
    }
  }

  fun share(songs: List<MusicSong>) {
    if (songs.isNotEmpty()) MediaUtils.shareVideos(context, songs.map { it.toVideo() })
  }

  /** Takes entries out of a playlist. The songs stay in the library. */
  internal fun removeFrom(
    playlist: MusicPlaylist,
    entries: List<PlaylistEntry>,
  ) {
    if (entries.isEmpty()) return
    scope.launch {
      feed.removeEntries(entries)
      val what = if (entries.size == 1) "“${entries.first().title}”" else songCount(entries.size)
      if (say("Removed $what from “${playlist.name}”", "Undo")) feed.restoreEntries(entries)
    }
  }

  internal fun tell(message: String) {
    scope.launch { say(message) }
  }

  /** Shows a short message. True when the user chose its action. */
  suspend fun say(
    message: String,
    action: String? = null,
  ): Boolean = snackbar.say(message, action)

  internal suspend fun delete(songs: List<MusicSong>) {
    isDeleting = true
    val result =
      try {
        store.delete(songs)
      } finally {
        isDeleting = false
      }
    playback.removeFromQueue(result.deleted)
    val what = if (songs.size == 1) "“${songs.first().title}”" else songCount(result.deleted.size)
    when {
      result.failed.isEmpty() -> say("Deleted $what")
      result.needsAccess -> {
        val done = if (result.deleted.isEmpty()) "" else "Deleted ${songCount(result.deleted.size)}. "
        val rest = if (result.failed.size == 1) "“${result.failed.first().title}”" else songCount(result.failed.size)
        if (say("${done}Android doesn’t let Frame delete $rest yet", "Allow")) waitingForAccess = result.failed
      }
      result.deleted.isEmpty() -> say("Couldn’t delete $what")
      else -> say("Deleted $what, ${result.failed.size} couldn’t be deleted")
    }
  }

  /** Songs whose folder has to be chosen again before they can be deleted. */
  internal var waitingForAccess by mutableStateOf<List<MusicSong>>(emptyList())
}

/** Holds the actions of one page and draws their sheets. */
@Composable
fun rememberFrameMusicActions(
  snackbar: SnackbarHostState,
  onSelect: ((String) -> Unit)? = null,
  onOpened: () -> Unit = {},
): FrameMusicActions {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val playback = koinInject<MusicPlayback>()
  val store = koinInject<MusicLibraryStore>()
  val feed = koinInject<FrameMusicFeed>()
  val backStack = LocalBackStack.current
  val opened by rememberUpdatedState(onOpened)
  val actions =
    remember(context, scope, playback, store, feed, snackbar, backStack) {
      FrameMusicActions(context, scope, playback, store, feed, snackbar) {
        opened()
        backStack.navigateTo(it)
      }
    }
  SideEffect {
    actions.onSelect = onSelect
    actions.onOpened = onOpened
  }
  val close = { actions.panel = null }
  when (val panel = actions.panel) {
    is FrameMusicActions.Panel.Song -> SongSheet(actions, feed, panel, close)
    is FrameMusicActions.Panel.Group -> GroupSheet(actions, feed, panel.group, panel.isOnPage, close)
    is FrameMusicActions.Panel.About -> AboutSongSheet(panel.song, close)
    is FrameMusicActions.Panel.Collect -> CollectSongsSheet(actions, store, panel, close)
    null -> {}
  }
  DeleteSongs(actions, store)
  RenamePlaylist(actions, feed)
  RemovePlaylists(actions, feed)
  return actions
}

@Composable
private fun CollectSongsSheet(
  actions: FrameMusicActions,
  store: MusicLibraryStore,
  panel: FrameMusicActions.Panel.Collect,
  close: () -> Unit,
) {
  val library by store.library.collectAsState()
  FramePlaylistSheet(
    items = remember(panel, library) { library.playlistItems(panel.items) },
    subtitle = if (panel.items.size == 1) panel.items.first().title.orEmpty() else songCount(panel.items.size),
    suggestedName = panel.suggestedName,
    onDismiss = close,
    onDone = actions::tell,
  )
}

/** The actions every kind of item shares. */
@Composable
private fun PlayRows(
  actions: FrameMusicActions,
  items: () -> List<PlaybackItem>,
  enabled: Boolean,
  suggestedName: String,
  run: (() -> Unit) -> Unit,
) {
  FrameActionRow("Play next", { run { actions.playNext(items()) } }, icon = Icons.RoundedFilled.PlayNext, enabled = enabled)
  FrameActionRow("Add to queue", { run { actions.addToQueue(items()) } }, icon = Icons.RoundedFilled.PlayLast, enabled = enabled)
  FrameActionRow("Add to playlist", { actions.collect(items(), suggestedName) }, icon = Icons.RoundedFilled.PlaylistAdd, enabled = enabled)
}

@Composable
private fun SongSheet(
  actions: FrameMusicActions,
  feed: FrameMusicFeed,
  panel: FrameMusicActions.Panel.Song,
  close: () -> Unit,
) {
  val song = panel.song
  val library by koinInject<MusicLibraryStore>().library.collectAsState()
  val history by feed.history.collectAsState()
  val isFavorite = history?.favorites?.contains(song.path) == true
  val album = library?.albumOf(song)
  val artist = library?.artistOf(song)?.takeIf { it.id.isNotEmpty() }

  fun run(action: () -> Unit) {
    close()
    action()
  }

  FrameSheet(
    onDismiss = close,
    title = song.title,
    subtitle = joinFacts(song.artistLabel, albumTitleOf(song)),
    headerAction = {
      FrameIconButton(
        onClick = { actions.setFavorite(listOf(song), !isFavorite, tells = false) },
        icon = if (isFavorite) Icons.RoundedFilled.Favorite else Icons.RoundedFilled.FavoriteBorder,
        contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
        tint = if (isFavorite) FrameTheme.colors.accent else FrameTheme.colors.iconPrimary,
        containerColor = Color.Transparent,
      )
    },
  ) {
    FramePanel {
      PlayRows(actions, { listOf(song.toPlaybackItem()) }, enabled = true, suggestedName = "", run = ::run)
      if (album != null) {
        FrameActionRow("Go to album", { run { actions.open(FrameAlbumScreen(album.id)) } }, subtitle = album.title, icon = Icons.RoundedFilled.Album)
      }
      if (artist != null) {
        FrameActionRow("Go to artist", { run { actions.open(FrameArtistScreen(artist.id)) } }, subtitle = artist.name, icon = Icons.RoundedFilled.Artist)
      }
      actions.onSelect?.let { select ->
        FrameActionRow("Select several", { run { select(panel.entry?.selectionKey ?: song.selectionKey) } }, icon = Icons.RoundedFilled.Checklist)
      }
    }
    FramePanel(Modifier.padding(top = 12.dp)) {
      FrameActionRow("About this song", { actions.panel = FrameMusicActions.Panel.About(song) }, icon = Icons.RoundedFilled.Info)
      FrameActionRow("Share", { run { actions.share(listOf(song)) } }, icon = Icons.RoundedFilled.Share)
      if (panel.from != null && panel.entry != null) {
        FrameActionRow(
          title = if (panel.from.isFavorites) "Remove from Favorites" else "Remove from this playlist",
          subtitle = "The song stays in your library",
          icon = Icons.RoundedFilled.PlaylistRemove,
          onClick = { run { actions.removeFrom(panel.from, listOf(panel.entry)) } },
        )
      }
      FrameActionRow("Delete from this device", { run { actions.deleting = listOf(song) } }, icon = Icons.RoundedFilled.Delete, destructive = true)
    }
  }
}

@Composable
private fun GroupSheet(
  actions: FrameMusicActions,
  feed: FrameMusicFeed,
  group: MusicGroup,
  isOnPage: Boolean,
  close: () -> Unit,
) {
  val library by koinInject<MusicLibraryStore>().library.collectAsState()

  fun run(action: () -> Unit) {
    close()
    action()
  }

  val items = remember(group) { group.items }
  val hasSongs = items.isNotEmpty()
  FrameSheet(onDismiss = close, title = group.title, subtitle = group.facts) {
    FramePanel {
      FrameActionRow("Play", { run { actions.playItems(items) } }, icon = Icons.RoundedFilled.PlayArrow, enabled = hasSongs)
      FrameActionRow("Shuffle", { run { actions.shuffle(items) } }, icon = Icons.RoundedFilled.Shuffle, enabled = hasSongs)
      PlayRows(actions, { items }, hasSongs, suggestedName = if (group is MusicGroup.Artist) "" else group.title, run = ::run)
      if (group is MusicGroup.Album) {
        val artist = group.songs.firstOrNull()?.takeIf { !group.album.isCompilation }?.let { library?.artistOf(it) }?.takeIf { it.id.isNotEmpty() }
        if (artist != null) {
          FrameActionRow("Go to artist", { run { actions.open(FrameArtistScreen(artist.id)) } }, subtitle = artist.name, icon = Icons.RoundedFilled.Artist)
        }
      }
      actions.onSelect?.takeIf { !isOnPage && group !is MusicGroup.Smart }?.let { select ->
        FrameActionRow("Select several", { run { select(group.key) } }, icon = Icons.RoundedFilled.Checklist)
      }
    }
    when (group) {
      is MusicGroup.Playlist ->
        if (!group.playlist.isFavorites) {
          FramePanel(Modifier.padding(top = 12.dp)) {
            FrameActionRow("Rename", { run { actions.renaming = group.playlist } }, icon = Icons.RoundedFilled.Edit)
            FrameActionRow(
              "Delete playlist",
              { run { actions.removing = listOf(group) } },
              subtitle = "Its songs stay in your library",
              icon = Icons.RoundedFilled.Delete,
              destructive = true,
            )
          }
        }
      is MusicGroup.Smart -> FramePanel(Modifier.padding(top = 12.dp)) { SmartPlaylistRows(actions, feed, group, ::run) }
      else -> {}
    }
  }
}

/** What can be changed about a smart playlist. One of Frame's own can be hidden, or taken as a start. */
@Composable
private fun SmartPlaylistRows(
  actions: FrameMusicActions,
  feed: FrameMusicFeed,
  group: MusicGroup.Smart,
  run: (() -> Unit) -> Unit,
) {
  val playlist = group.smart.playlist
  if (playlist.isBuiltIn) {
    FrameActionRow(
      title = "Make your own from this",
      subtitle = "Starts a new smart playlist with the same rules",
      icon = Icons.RoundedFilled.Edit,
      onClick = { run { actions.open(FrameSmartPlaylistEditScreen(copyOf = playlist.id)) } },
    )
    FrameActionRow(
      title = "Hide",
      icon = Icons.RoundedFilled.VisibilityOff,
      onClick = {
        run {
          feed.remove(playlist)
          actions.scope.launch { if (actions.say("Hid “${playlist.name}”", "Undo")) feed.showAgain(playlist) }
        }
      },
    )
  } else {
    FrameActionRow("Edit rules", { run { actions.open(FrameSmartPlaylistEditScreen(id = playlist.id)) } }, icon = Icons.RoundedFilled.Edit)
    FrameActionRow(
      title = "Delete smart playlist",
      subtitle = "Its songs stay in your library",
      icon = Icons.RoundedFilled.Delete,
      destructive = true,
      onClick = { run { actions.removing = listOf(group) } },
    )
  }
}

/** What the file says about a song, and what it is made of. */
@Composable
private fun AboutSongSheet(
  song: MusicSong,
  close: () -> Unit,
) {
  val context = LocalContext.current
  val format by produceState<SongFormat?>(null, song) { value = SongFormat.read(context, song) }
  FrameSheet(onDismiss = close, title = "About this song") {
    FramePanel {
      AboutRow("Title", song.title)
      AboutRow("Artist", song.artistLabel)
      AboutRow("Album", albumTitleOf(song))
      AboutRow("Album artist", song.albumArtist.takeIf { it != song.artist })
      AboutRow("Track", song.track.takeIf { it > 0 }?.let { joinFacts("$it", if (song.disc > 0 || discOf(song) > 1) "disc ${discOf(song)}" else null) })
      AboutRow("Year", song.year.takeIf { it > 0 }?.toString())
      AboutRow("Genre", song.genre)
      AboutRow("Length", formatLength(song.durationMs), isLast = true)
    }
    FramePanel(Modifier.padding(top = 12.dp)) {
      AboutRow("File", song.fileName)
      AboutRow("Folder", song.folderPath)
      AboutRow("Size", song.size.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) })
      AboutRow("Format", joinFacts(song.format, format?.facts))
      AboutRow("Added", song.addedAt.takeIf { it > 0 }?.let { DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR) }, isLast = true)
    }
  }
}

@Composable
private fun AboutRow(
  label: String,
  value: String?,
  isLast: Boolean = false,
) {
  if (value.isNullOrBlank()) return
  val colors = FrameTheme.colors
  Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, modifier = Modifier.width(108.dp))
    SelectionContainer(Modifier.weight(1f)) {
      Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
  }
  if (!isLast) FrameDivider()
}

@Composable
private fun RenamePlaylist(
  actions: FrameMusicActions,
  feed: FrameMusicFeed,
) {
  val playlist = actions.renaming ?: return
  var name by rememberSaveable(playlist.id) { mutableStateOf(playlist.name) }
  FrameDialog(
    onDismissRequest = { actions.renaming = null },
    title = "Rename playlist",
    confirmLabel = "Save",
    confirmEnabled = canNamePlaylist(name),
    onConfirm = {
      actions.renaming = null
      actions.scope.launch { feed.rename(playlist, name) }
    },
  ) { FrameTextField(name, { name = it.take(80) }, placeholder = "Name", modifier = Modifier.fillMaxWidth()) }
}

@Composable
private fun RemovePlaylists(
  actions: FrameMusicActions,
  feed: FrameMusicFeed,
) {
  val groups = actions.removing
  if (groups.isEmpty()) return
  FrameDialog(
    onDismissRequest = { actions.removing = emptyList() },
    title = if (groups.size == 1) "Delete “${groups.first().title}”?" else "Delete ${groups.size} playlists?",
    subtitle = "Only the ${if (groups.size == 1) "playlist goes" else "playlists go"}. The songs stay in your library and on this device.",
    confirmLabel = "Delete",
    confirmDestructive = true,
    onConfirm = {
      actions.removing = emptyList()
      actions.scope.launch {
        groups.filterIsInstance<MusicGroup.Smart>().forEach { feed.remove(it.smart.playlist) }
        feed.delete(groups.filterIsInstance<MusicGroup.Playlist>().map { it.playlist })
        actions.say(if (groups.size == 1) "Deleted “${groups.first().title}”" else "Deleted ${groups.size} playlists")
      }
    },
  )
}

@Composable
private fun DeleteSongs(
  actions: FrameMusicActions,
  store: MusicLibraryStore,
) {
  val folder =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val songs = actions.waitingForAccess
      actions.waitingForAccess = emptyList()
      if (uri == null || songs.isEmpty()) return@rememberLauncherForActivityResult
      actions.scope.launch {
        if (store.allowDeleting(uri, songs.first())) {
          actions.delete(songs)
        } else {
          actions.say("Choose “${songs.first().folderPath.substringBefore('/')}” to allow deleting from it")
        }
      }
    }
  LaunchedEffect(actions.waitingForAccess) {
    val song = actions.waitingForAccess.firstOrNull() ?: return@LaunchedEffect
    folder.launch(Uri.parse(song.sourceTreeUri))
  }
  val songs = actions.deleting
  if (songs.isEmpty()) return
  FrameDialog(
    onDismissRequest = { actions.deleting = emptyList() },
    title = if (songs.size == 1) "Delete “${songs.first().title}”?" else "Delete ${songCount(songs.size)}?",
    subtitle =
      if (songs.size == 1) {
        "${songs.first().fileName} is removed from this device for good, and from your playlists."
      } else {
        "The files are removed from this device for good, and from your playlists."
      },
    confirmLabel = "Delete",
    confirmDestructive = true,
    onConfirm = {
      actions.deleting = emptyList()
      actions.scope.launch { actions.delete(songs) }
    },
  )
}

/** What the tools of a selection work with. */
internal class ChosenMusic(
  val items: List<PlaybackItem>,
  /** Songs with a file on this device, which can be shared and deleted. Empty for albums and other groups. */
  val songs: List<MusicSong> = emptyList(),
  /** Entries of the playlist the page shows. */
  val entries: List<PlaylistEntry> = emptyList(),
  val playlist: MusicPlaylist? = null,
  /** Chosen playlists the user made. */
  val playlists: List<MusicGroup> = emptyList(),
)

/** What can be done with the chosen items of a page. The rarer actions are in a menu. */
@Composable
internal fun RowScope.MusicSelectionTools(
  selection: MusicSelection,
  actions: FrameMusicActions,
  all: () -> Collection<String>,
  chosen: () -> ChosenMusic,
) {
  var isMenuOpen by remember { mutableStateOf(false) }

  fun run(action: (ChosenMusic) -> Unit) {
    val music = chosen()
    isMenuOpen = false
    selection.clear()
    action(music)
  }
  FrameIconButton({ selection.choose(all()) }, Icons.RoundedFilled.Checklist, "Select all", containerColor = Color.Transparent)
  FrameIconButton({ run { actions.playItems(it.items) } }, Icons.RoundedFilled.PlayArrow, "Play", containerColor = Color.Transparent)
  FrameIconButton({ run { actions.collect(it.items) } }, Icons.RoundedFilled.PlaylistAdd, "Add to playlist", containerColor = Color.Transparent)
  Box {
    FrameIconButton({ isMenuOpen = true }, Icons.RoundedFilled.MoreVert, "More actions", containerColor = Color.Transparent)
    FrameDropdownMenu(isMenuOpen, { isMenuOpen = false }) {
      // Worked out only while the menu is open: a selection can hold thousands of songs.
      val music = remember(selection.keys) { chosen() }
      FrameDropdownMenuItem("Shuffle", { run { actions.shuffle(it.items) } }, icon = Icons.RoundedFilled.Shuffle)
      FrameDropdownMenuItem("Play next", { run { actions.playNext(it.items) } }, icon = Icons.RoundedFilled.PlayNext)
      FrameDropdownMenuItem("Add to queue", { run { actions.addToQueue(it.items) } }, icon = Icons.RoundedFilled.PlayLast)
      if (music.songs.isNotEmpty()) {
        if (music.playlist?.isFavorites != true) {
          FrameDropdownMenuItem("Add to Favorites", { run { actions.setFavorite(it.songs, true) } }, icon = Icons.RoundedFilled.FavoriteBorder)
        }
        FrameDropdownMenuItem("Share", { run { actions.share(it.songs) } }, icon = Icons.RoundedFilled.Share)
      }
      if (music.playlist != null && music.entries.isNotEmpty()) {
        FrameDropdownMenuItem("Remove from playlist", { run { actions.removeFrom(it.playlist!!, it.entries) } }, icon = Icons.RoundedFilled.PlaylistRemove)
      }
      if (music.songs.isNotEmpty()) {
        FrameDropdownMenuItem("Delete from this device", { run { actions.deleting = it.songs } }, icon = Icons.RoundedFilled.Delete, destructive = true)
      }
      if (music.playlists.isNotEmpty()) {
        FrameDropdownMenuItem("Delete ${if (music.playlists.size == 1) "playlist" else "playlists"}", { run { actions.removing = it.playlists } }, icon = Icons.RoundedFilled.Delete, destructive = true)
      }
    }
  }
}

internal val PlaylistEntry.selectionKey: String get() = "entry:$id"
