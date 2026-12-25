/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.dragElevation
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.ui.utils.rememberReorderFeedback
import com.a67med.frame.library.countOf
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicLibrary
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.NowPlaying
import com.a67med.frame.music.PlaylistEntry
import com.a67med.frame.music.albumTitleOf
import com.a67med.frame.music.discOf
import com.a67med.frame.music.facts
import com.a67med.frame.music.formatLength
import com.a67med.frame.music.formatTotalLength
import com.a67med.frame.music.hasArtwork
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.songCount
import com.a67med.frame.music.toPlaybackItem
import com.a67med.frame.music.toPlaylistItem
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDragHandle
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSelection
import com.a67med.frame.theme.FrameSelectionTools
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameSwipeToRemove
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.theme.moved
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What every page of Music works with. */
private class MusicPageState(
  val feed: FrameMusicFeed,
  /** Null until it was read. */
  val library: MusicLibrary?,
  val now: NowPlaying?,
  val snackbar: SnackbarHostState,
  val selection: MusicSelection,
  val actions: FrameMusicActions,
  val listState: LazyListState,
)

@Composable
private fun rememberMusicPage(): MusicPageState {
  val library by koinInject<MusicLibraryStore>().library.collectAsState()
  val now by koinInject<MusicPlayback>().nowPlaying.collectAsState()
  val snackbar = remember { SnackbarHostState() }
  val selection = rememberMusicSelection()
  val actions = rememberFrameMusicActions(snackbar, onSelect = { selection.choose(listOf(it)) })
  return MusicPageState(koinInject(), library, now, snackbar, selection, actions, rememberLazyListState())
}

/** The selection tools of a page that lists songs. */
private fun MusicPageState.chosenOf(songs: List<MusicSong>): ChosenMusic =
  songs.filter { it.selectionKey in selection.keys }.let { chosen -> ChosenMusic(chosen.map { it.toPlaybackItem() }, chosen) }

/** The page of an album, artist, folder or playlist: its cover and name, then what it holds. */
@Composable
private fun MusicPage(
  page: MusicPageState,
  /** Null while it is read, and once it is gone. */
  group: MusicGroup?,
  isLoaded: Boolean,
  facts: String,
  /** What can be selected here. */
  keys: () -> Collection<String>,
  chosen: () -> ChosenMusic,
  tools: @Composable RowScope.() -> Unit = {},
  heading: @Composable ColumnScope.() -> Unit = {},
  content: LazyListScope.() -> Unit,
) {
  val backStack = LocalBackStack.current
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val density = LocalDensity.current
  val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val selection = page.selection
  // It was deleted, or the last of its songs was.
  LaunchedEffect(group == null, isLoaded) { if (group == null && isLoaded) backStack.popSafely() }
  LaunchedEffect(group) { if (group != null && selection.isActive) selection.keepOnly(keys().toSet()) }
  BackHandler(selection.isActive) { selection.clear() }
  val titleLine = with(density) { (statusBar + FrameSizes.TopBarHeight + 118.dp).toPx() }
  val isBarSolid by remember(titleLine) {
    derivedStateOf {
      val visible = page.listState.layoutInfo.visibleItemsInfo
      val hero = visible.firstOrNull { it.key == HERO }
      visible.isNotEmpty() && (hero == null || hero.offset + hero.size < titleLine)
    }
  }
  Box(Modifier.fillMaxSize().background(colors.background)) {
    if (group != null) {
      LazyColumn(
        state = page.listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
      ) {
        item(key = HERO, contentType = HERO) { MusicHero(group, facts, page.actions, heading) }
        content()
      }
    }
    DetailBar(isBarSolid || selection.isActive) {
      AnimatedContent(selection.isActive, Modifier.weight(1f), transitionSpec = { motion.swap() }, label = "musicBar") { selecting ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (selecting) 4.dp else 8.dp)) {
          if (selecting) {
            FrameSelectionTools(
              FrameSelection(selection.keys.size, selection::clear) { MusicSelectionTools(selection, page.actions, keys, chosen) },
              containerColor = Color.Transparent,
            )
          } else {
            DetailTopButton(Icons.RoundedFilled.ArrowBack, "Back") { backStack.popSafely() }
            DetailBarTitle(group?.title.orEmpty(), isBarSolid)
            if (group != null) {
              tools()
              DetailTopButton(Icons.RoundedFilled.MoreVert, "More actions") { page.actions.show(group, isOnPage = true) }
            }
          }
        }
      }
    }
    SnackbarHost(page.snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
  }
}

private const val HERO = "hero"

/** The cover over its own colors, the name, and the two ways to begin. */
@Composable
private fun MusicHero(
  group: MusicGroup,
  facts: String,
  actions: FrameMusicActions,
  heading: @Composable ColumnScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val window = LocalWindowInfo.current.containerSize
  val (width, height) = with(LocalDensity.current) { window.width.toDp() to window.height.toDp() }
  val isWide = width >= 600.dp
  val coverSize = if (isWide) minOf(240.dp, height * 0.5f).coerceAtLeast(140.dp) else minOf(width * 0.58f, height * 0.36f).coerceIn(140.dp, 280.dp)
  val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + FrameSizes.TopBarHeight + 12.dp
  val items = remember(group) { group.items }
  val cover: @Composable (Modifier) -> Unit = { modifier ->
    val shape = if (group is MusicGroup.Artist) androidx.compose.foundation.shape.CircleShape else FrameRadius.CardShape
    Box(modifier.size(coverSize).shadow(18.dp, shape).posterSharedElement(group.key).clip(shape)) { GroupCover(group, CoverSize.PAGE, Modifier.fillMaxSize()) }
  }
  val texts: @Composable ColumnScope.() -> Unit = {
    DetailHeading(group.title, "", "")
    heading()
    Text(facts, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
    Row(Modifier.padding(top = 16.dp, bottom = 12.dp).widthIn(max = 420.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      FrameButton({ actions.playItems(items) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = items.isNotEmpty()) {
        ButtonLabel(Icons.RoundedFilled.PlayArrow, "Play")
      }
      FrameSecondaryButton({ actions.shuffle(items) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = items.size > 1) {
        ButtonLabel(Icons.RoundedFilled.Shuffle, "Shuffle")
      }
    }
  }
  Box(Modifier.fillMaxWidth()) {
    SoftCover(remember(group) { group.songs.firstOrNull { it.hasArtwork } }, Modifier.matchParentSize())
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to colors.background.copy(alpha = 0.34f), 0.5f to colors.background.copy(alpha = 0.52f), 1f to colors.background)))
    if (isWide) {
      Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        cover(Modifier.padding(bottom = 12.dp))
        Column(Modifier.weight(1f), content = texts)
      }
    } else {
      Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top)) {
        cover(Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.size(20.dp))
        texts()
      }
    }
  }
}

@Composable
private fun RowScope.ButtonLabel(
  icon: app.gyrolet.mpvrx.ui.icons.AppIcon,
  label: String,
) {
  Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
  Spacer(Modifier.width(8.dp))
  Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
}

private fun LazyListScope.shelf(
  key: String,
  title: String,
  groups: List<MusicGroup>,
  actions: FrameMusicActions,
) {
  if (groups.isEmpty()) return
  item(key = "$key:title", contentType = "title") { FrameSectionHeader(title) }
  item(key = key, contentType = "shelf") { MusicShelf(groups, actions, horizontalPadding = 20.dp) }
}

private val RowPadding = Modifier.padding(horizontal = 12.dp)

@Serializable
data class FrameAlbumScreen(
  val id: String,
) : Screen {
  @Composable
  override fun Content() {
    val page = rememberMusicPage()
    val library = page.library
    val album = library?.album(id)
    val group = remember(album) { album?.let { MusicGroup.Album(it) } }
    val artist = remember(library, album) { album?.takeIf { !it.isCompilation }?.let { library.artistOf(it.songs.first()) }?.takeIf { it.id.isNotEmpty() } }
    val songs = album?.songs.orEmpty()
    val discs = remember(album) { songs.groupBy(::discOf).toList() }
    val more = remember(artist, id) { artist?.albums.orEmpty().filter { it.id != id }.map { MusicGroup.Album(it) } }
    MusicPage(
      page = page,
      group = group,
      isLoaded = library != null,
      facts =
        joinFacts(
          album?.year?.takeIf { it > 0 }?.toString(),
          songCount(songs.size),
          formatTotalLength(album?.durationMs ?: 0L),
          album?.discCount?.takeIf { it > 1 }?.let { countOf(it, "disc") },
        ),
      keys = { songs.map { it.selectionKey } },
      chosen = { page.chosenOf(songs) },
      heading = {
        if (artist != null) {
          ArtistLink(artist.name) { page.actions.open(FrameArtistScreen(artist.id)) }
        } else if (album != null) {
          Text(album.artist, style = MaterialTheme.typography.titleMedium, fontFamily = fontFamilyForText(album.artist), color = FrameTheme.colors.textPrimary)
        }
      },
    ) {
      if (album == null) return@MusicPage
      var before = 0
      for ((disc, onDisc) in discs) {
        val first = before
        before += onDisc.size
        if (discs.size > 1) item(key = "disc:$disc", contentType = "title") { FrameSectionHeader("Disc $disc") }
        songRows(
          songs = onDisc,
          now = page.now,
          selection = page.selection,
          actions = page.actions,
          modifier = RowPadding,
          subtitle = { song -> joinFacts(song.artist.takeIf { it.isNotBlank() && it != album.artist }, formatLength(song.durationMs)) },
          number = { it.track },
          onPlay = { page.actions.play(songs, first + it) },
        )
      }
      shelf("more", "More by ${album.artist}", more, page.actions)
    }
  }
}

@Composable
private fun ArtistLink(
  name: String,
  onClick: () -> Unit,
) {
  val colors = FrameTheme.colors
  Row(
    Modifier.clip(FrameRadius.PosterShape).clickable(role = Role.Button, onClickLabel = "Show artist", onClick = onClick).heightIn(min = 40.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      name,
      style = MaterialTheme.typography.titleMedium,
      fontFamily = fontFamilyForText(name),
      color = colors.accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
  }
}

@Serializable
data class FrameArtistScreen(
  val id: String,
) : Screen {
  @Composable
  override fun Content() {
    val page = rememberMusicPage()
    val artist = page.library?.artist(id)
    val group = remember(artist) { artist?.let { MusicGroup.Artist(it) } }
    val albums = remember(artist) { artist?.albums.orEmpty().map { MusicGroup.Album(it) } }
    val appearsOn = remember(artist) { artist?.appearsOn.orEmpty().map { MusicGroup.Album(it) } }
    val songs = artist?.songs.orEmpty()
    MusicPage(
      page = page,
      group = group,
      isLoaded = page.library != null,
      facts = joinFacts(group?.facts, formatTotalLength(songs.sumOf { it.durationMs })),
      keys = { songs.map { it.selectionKey } },
      chosen = { page.chosenOf(songs) },
    ) {
      shelf("albums", "Albums", albums, page.actions)
      shelf("appears", "Appears on", appearsOn, page.actions)
      if (albums.isNotEmpty() || appearsOn.isNotEmpty()) item(key = "songs", contentType = "title") { FrameSectionHeader("Songs") }
      songRows(
        songs = songs,
        now = page.now,
        selection = page.selection,
        actions = page.actions,
        modifier = RowPadding,
        subtitle = { joinFacts(albumTitleOf(it).ifBlank { null }, formatLength(it.durationMs)) },
      )
    }
  }
}

@Serializable
data class FrameMusicFolderScreen(
  val id: String,
) : Screen {
  @Composable
  override fun Content() {
    val page = rememberMusicPage()
    val folder = page.library?.folder(id)
    val group = remember(folder) { folder?.let { MusicGroup.Folder(it) } }
    val songs = folder?.songs.orEmpty()
    MusicPage(
      page = page,
      group = group,
      isLoaded = page.library != null,
      facts = joinFacts(songs.facts(), folder?.path),
      keys = { songs.map { it.selectionKey } },
      chosen = { page.chosenOf(songs) },
    ) { songRows(songs, page.now, page.selection, page.actions, RowPadding) }
  }
}

@Serializable
data class FrameSmartPlaylistScreen(
  val id: String,
) : Screen {
  @Composable
  override fun Content() {
    val page = rememberMusicPage()
    val all by page.feed.smartPlaylists.collectAsState()
    val smart = all?.firstOrNull { it.playlist.id == id }
    val group = remember(smart) { smart?.let { MusicGroup.Smart(it) } }
    val songs = smart?.songs.orEmpty()
    MusicPage(
      page = page,
      group = group,
      isLoaded = all != null,
      facts = songs.facts(),
      keys = { songs.map { it.selectionKey } },
      chosen = { page.chosenOf(songs) },
      tools = {
        if (smart?.playlist?.isBuiltIn == false) {
          DetailTopButton(Icons.RoundedFilled.Edit, "Edit rules") { page.actions.open(FrameSmartPlaylistEditScreen(id = id)) }
        }
      },
      heading = {
        val rules = smart?.playlist?.rules
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          Icon(Icons.RoundedFilled.AutoAwesome, contentDescription = null, tint = FrameTheme.colors.accent, modifier = Modifier.size(15.dp))
          Text(
            joinFacts("Fills itself", rules?.takeIf { !it.isEmpty }?.summary(), smart?.playlist?.order?.label),
            style = MaterialTheme.typography.bodyMedium,
            color = FrameTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      },
    ) {
      if (group != null && songs.isEmpty()) {
        item(key = "empty") { FrameEmptyState("No songs match yet", "This playlist fills itself as soon as your library has songs that match its rules.", icon = Icons.RoundedFilled.AutoAwesome) }
      }
      songRows(songs, page.now, page.selection, page.actions, RowPadding)
    }
  }
}

/** A playlist the user made, or Favorites. Entries whose file is gone stay until the user removes them. */
@Serializable
data class FramePlaylistScreen(
  val id: Int,
) : Screen {
  @Composable
  override fun Content() {
    val page = rememberMusicPage()
    val scope = rememberCoroutineScope()
    val all by page.feed.playlists.collectAsState()
    val playlist = all?.firstOrNull { it.id == id }
    val group = remember(playlist) { playlist?.let { MusicGroup.Playlist(it) } }
    val stored = playlist?.entries.orEmpty()
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var entries by remember { mutableStateOf(stored) }
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(stored) { if (!isDragging) entries = stored }
    LaunchedEffect(stored.size) { if (stored.size < 2) isEditing = false }
    BackHandler(isEditing) { isEditing = false }

    fun save() {
      isDragging = false
      val order = entries.map { it.id }
      if (order != stored.map { it.id }) scope.launch { page.feed.reorder(id, order) }
    }
    val feedback = rememberReorderFeedback()
    val reorder =
      rememberReorderableLazyListState(page.listState) { from, to ->
        isDragging = true
        entries = entries.moved(entries.indexOfFirst { it.id == from.key }, entries.indexOfFirst { it.id == to.key })
        feedback.move(from.index, to.index)
      }
    val playable = remember(entries) { entries.filter { it.isPlayable } }

    MusicPage(
      page = page,
      group = group,
      isLoaded = all != null,
      facts = playlist?.facts.orEmpty(),
      keys = { entries.map { it.selectionKey } },
      chosen = {
        val chosen = entries.filter { it.selectionKey in page.selection.keys }
        ChosenMusic(chosen.playbackItems(), chosen.mapNotNull { it.song }, chosen, playlist)
      },
      tools = {
        if (isEditing) {
          DetailTopButton(Icons.RoundedFilled.Check, "Done") { isEditing = false }
        } else {
          DetailTopButton(Icons.RoundedFilled.Add, "Add songs") { isAdding = true }
          if (entries.size > 1) DetailTopButton(Icons.RoundedFilled.Reorder, "Change the order") { isEditing = true }
        }
      },
    ) {
      if (playlist == null) return@MusicPage
      if (entries.isEmpty()) {
        item(key = "empty") {
          FrameEmptyState(
            title = if (playlist.isFavorites) "No favorites yet" else "No songs yet",
            message = if (playlist.isFavorites) "Tap the heart of a song you love, and it is kept here." else "Add songs here, or hold any song in Music and choose “Add to playlist”.",
            primaryActionLabel = "Add songs",
            onPrimaryAction = { isAdding = true },
            icon = if (playlist.isFavorites) Icons.RoundedFilled.FavoriteBorder else Icons.RoundedFilled.QueueMusic,
          )
        }
      }
      if (playlist.unavailable > 0) {
        item(key = "missing", contentType = "missing") {
          Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              "${songCount(playlist.unavailable)} can’t be found. They may come back with their folder or memory card.",
              style = MaterialTheme.typography.bodySmall,
              color = FrameTheme.colors.textSecondary,
              modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            FrameGhostButton({ page.actions.removeFrom(playlist, playlist.entries.filterNot { it.isPlayable }) }) { Text("Remove", style = MaterialTheme.typography.labelLarge) }
          }
        }
      }
      items(entries, key = { it.id }, contentType = { "entry" }) { entry ->
        ReorderableItem(reorder, key = entry.id, animateItemModifier = frameItemMotion()) { dragging ->
          val key = entry.selectionKey
          val selection = page.selection
          val index = entries.indexOf(entry)
          FrameSwipeToRemove(
            enabled = isEditing && !dragging,
            label = if (playlist.isFavorites) "Remove from Favorites" else "Remove from this playlist",
            icon = Icons.RoundedFilled.PlaylistRemove,
            onRemove = { page.actions.removeFrom(playlist, listOf(entry)) },
            modifier = RowPadding,
          ) { row, isMoving ->
            FrameSongRow(
              title = entry.title,
              subtitle = entry.facts,
              dimmed = !entry.isPlayable,
              isPlaying = page.now.stateOf(entry.item.filePath),
              isSelected = selection.stateOf(key),
              isLifted = dragging || isMoving,
              onClick = {
                when {
                  selection.isActive -> selection.toggle(key)
                  entry.isPlayable -> page.actions.playItems(playable.playbackItems(), playable.indexOf(entry))
                  else -> page.actions.tell("Frame can’t find “${entry.title}”")
                }
              },
              onLongClick =
                if (isEditing) {
                  null
                } else {
                  { if (selection.isActive || entry.song == null) selection.toggle(key) else page.actions.show(entry, playlist) }
                },
              trailing = {
                when {
                  isEditing ->
                    FrameDragHandle(
                      label = "Move ${entry.title}",
                      feedback = feedback,
                      canMoveUp = index > 0,
                      canMoveDown = index < entries.lastIndex,
                      onMove = { up ->
                        entries = entries.moved(index, if (up) index - 1 else index + 1)
                        save()
                      },
                      onDropped = ::save,
                    )
                  entry.song != null -> SongMenuButton(entry.title) { page.actions.show(entry, playlist) }
                  else ->
                    FrameIconButton(
                      { page.actions.removeFrom(playlist, listOf(entry)) },
                      Icons.RoundedFilled.PlaylistRemove,
                      "Remove ${entry.title}",
                      containerColor = Color.Transparent,
                      tint = FrameTheme.colors.textSecondary,
                    )
                }
              },
              modifier = row.shadow(dragElevation(dragging), FrameRadius.CardShape),
            ) { SongRowCover(entry.song, page.now.stateOf(entry.item.filePath)) }
          }
        }
      }
    }

    if (isAdding && playlist != null) {
      FrameSongPickerSheet(
        title = "Add to “${playlist.name}”",
        present = playlist.paths,
        onDismiss = { isAdding = false },
        onPicked = { songs ->
          isAdding = false
          scope.launch {
            page.feed.addToPlaylist(id, songs.map { it.toPlaylistItem() })
            page.actions.say("Added ${songCount(songs.size)}")
          }
        },
      )
    }
  }
}

private fun List<PlaylistEntry>.playbackItems() = mapNotNull { it.toPlaybackItem() }

private val PlaylistEntry.facts: String
  get() = song?.facts ?: if (isPlayable) "From the web" else "Not found"
