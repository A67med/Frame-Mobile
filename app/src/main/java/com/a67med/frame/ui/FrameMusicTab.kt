/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.pullrefresh.PullRefreshBox
import app.gyrolet.mpvrx.ui.browser.NavigationBarSelectionEffect
import app.gyrolet.mpvrx.ui.browser.components.ExpressiveScrollBar
import app.gyrolet.mpvrx.ui.browser.music.MusicSortField
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.MusicViewMode
import app.gyrolet.mpvrx.ui.browser.music.resolveVisibleMusicTabs
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalNavigationPageActive
import app.gyrolet.mpvrx.ui.utils.NavigationPager
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import app.gyrolet.mpvrx.ui.utils.rememberTabNavigation
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatAgo
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.music.MusicPlaylist
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.MusicSort
import com.a67med.frame.music.MusicSource
import com.a67med.frame.music.NowPlaying
import com.a67med.frame.music.RestoredQueue
import com.a67med.frame.music.SmartSongs
import com.a67med.frame.music.SongAdded
import com.a67med.frame.music.SongRuleChoices
import com.a67med.frame.music.SongRules
import com.a67med.frame.music.albumTitleOf
import com.a67med.frame.music.facts
import com.a67med.frame.music.formatLength
import com.a67med.frame.music.initialOf
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.label
import com.a67med.frame.music.toPlaybackItem
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRemovableChip
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSelection
import com.a67med.frame.theme.FrameSelectionTools
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameToolButton
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val SHEET_SORT = "sort"
private const val SHEET_FILTERS = "filters"
private const val SHEET_MANAGE = "manage"

/** The scroll positions of every section, so that each one is where it was left. */
@Stable
private class MusicListStates(
  private val lists: Map<MusicTab, LazyListState>,
  private val grids: Map<MusicTab, LazyGridState>,
) {
  fun list(tab: MusicTab): LazyListState = lists.getValue(tab)

  fun grid(tab: MusicTab): LazyGridState = grids.getValue(tab)

  fun toTop(tab: MusicTab) {
    list(tab).requestScrollToItem(0)
    grid(tab).requestScrollToItem(0)
  }
}

@Composable
private fun rememberMusicListStates(): MusicListStates {
  val lists = MusicTab.entries.associateWith { rememberLazyListState() }
  val grids = MusicTab.entries.associateWith { rememberLazyGridState() }
  return remember { MusicListStates(lists, grids) }
}

/** The Music tab: songs, albums, artists, playlists and folders, and a search over all of them. */
@Composable
fun FrameMusicTab(
  bottomContentPadding: Dp,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val haptics = rememberAppHaptics()
  val motion = frameMotion()
  val feed = koinInject<FrameMusicFeed>()
  val store = koinInject<MusicLibraryStore>()
  val playback = koinInject<MusicPlayback>()
  val audioPreferences = koinInject<AudioPreferences>()
  val browserPreferences = koinInject<BrowserPreferences>()
  val framePreferences = koinInject<FramePreferences>()
  val showButton by koinInject<AppearancePreferences>().showQuickPlayFab.collectAsState()
  val sections by feed.sections.collectAsState()
  val playlists by feed.playlists.collectAsState()
  val smartPlaylists by feed.smartPlaylists.collectAsState()
  val results by feed.results.collectAsState()
  val now by playback.nowPlaying.collectAsState()
  val leftOff by playback.leftOff.collectAsState(null)
  val scan by store.scan.collectAsState()
  val sources by store.sources.collectAsState(null)
  val hiddenPlaylists by framePreferences.hiddenSmartPlaylists.collectAsState()
  val viewMode by browserPreferences.musicViewMode.collectAsState()
  val rowSize by browserPreferences.musicCoverArtSize.collectAsState()
  val cardSize by browserPreferences.musicGridCoverArtSize.collectAsState()
  val tabOrder by audioPreferences.musicTabOrder.collectAsState()
  val enabledTabs by audioPreferences.enabledMusicTabs.collectAsState()
  val tabs = remember(tabOrder, enabledTabs) { resolveVisibleMusicTabs(tabOrder, enabledTabs) }
  val lost = sources.orEmpty().filter { it.access != FolderAccess.AVAILABLE }

  // New files are looked for, and missing details looked up, only while somebody looks at Music.
  val isPageActive = LocalNavigationPageActive.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(isPageActive, lifecycle) {
    if (isPageActive) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { store.keepFresh() }
  }

  var tabName by rememberSaveable { mutableStateOf(tabs.first().name) }
  var searchText by rememberSaveable { mutableStateOf("") }
  var isSearching by rememberSaveable { mutableStateOf(false) }
  var sheet by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(searchText) { feed.search(searchText) }
  val showsResults = searchText.isNotBlank()

  val pager = rememberPagerState(initialPage = tabs.indexOfFirst { it.name == tabName }.coerceAtLeast(0)) { tabs.size }
  val goTo = rememberTabNavigation(pager)
  val tab = tabs.getOrElse(pager.currentPage) { tabs.first() }
  val selection = rememberMusicSelection()
  var tappedAt by remember { mutableLongStateOf(0L) }
  LaunchedEffect(pager, tabs) {
    // The section stays the same when others before it are hidden or moved in Settings.
    val index = tabs.indexOfFirst { it.name == tabName }.coerceAtLeast(0)
    if (pager.currentPage != index) pager.scrollToPage(index)
    snapshotFlow { pager.settledPage }.collect { page ->
      val name = tabs.getOrNull(page)?.name ?: return@collect
      if (name != tabName) {
        tabName = name
        selection.clear()
        // A tap on a section has already been felt.
        if (SystemClock.uptimeMillis() - tappedAt > 450L) haptics.tick()
      }
    }
  }

  val snackbar = remember { SnackbarHostState() }
  val actions = rememberFrameMusicActions(snackbar, onSelect = if (showsResults) null else ({ selection.choose(listOf(it)) }))
  val states = rememberMusicListStates()
  val isGrid = viewMode == MusicViewMode.GRID && (tab == MusicTab.ALBUMS || tab == MusicTab.ARTISTS)
  val resultsState = rememberLazyListState()
  val listState: ScrollableState = if (showsResults) resultsState else if (isGrid) states.grid(tab) else states.list(tab)
  val buttonState = rememberScrollAwareFabState(resetKey = tab, canScrollBackward = listState.canScrollBackward)
  val headerMayFold by rememberUpdatedState({ !selection.isActive && listState.canScroll() })
  val header = remember { CollapsingHeaderState { headerMayFold() } }
  val headerConnection = remember(header, motion.reduced) { header.nestedScrollConnection(animate = !motion.reduced) }
  LaunchedEffect(tab, showsResults, selection.isActive) { header.expand() }

  // A new order or other filters are shown from the top.
  val shown = remember { arrayOfNulls<MusicSections>(1) }
  SideEffect {
    val current = sections ?: return@SideEffect
    val previous = shown[0]
    shown[0] = current
    if (previous == null) return@SideEffect
    for (section in MusicTab.entries) {
      if (previous.sorts[section] != current.sorts[section] || (section == MusicTab.SONGS && previous.rules != current.rules)) states.toTop(section)
    }
  }
  LaunchedEffect(results?.query) { resultsState.requestScrollToItem(0) }

  val groups = remember(sections, playlists) { MusicGroups.of(sections, playlists.orEmpty()) }

  fun visibleKeys(): Set<String> =
    if (tab == MusicTab.SONGS) sections?.songs.orEmpty().mapTo(linkedSetOf()) { it.selectionKey } else groups[tab].mapTo(linkedSetOf()) { it.key }

  fun chosen(): ChosenMusic {
    if (tab == MusicTab.SONGS) {
      val songs = sections?.songs.orEmpty().filter { it.selectionKey in selection.keys }
      return ChosenMusic(songs.map { it.toPlaybackItem() }, songs)
    }
    val picked = groups[tab].filter { it.key in selection.keys }
    return ChosenMusic(
      items = picked.flatMap { it.items }.distinctBy { it.originalUri },
      playlists = picked.filter { it is MusicGroup.Playlist && !it.playlist.isFavorites },
    )
  }
  LaunchedEffect(sections, groups, tab) { if (selection.isActive) selection.keepOnly(visibleKeys()) }
  NavigationBarSelectionEffect(inSelectionMode = selection.isActive, onlyVideos = false)

  fun clearSearch() {
    searchText = ""
    isSearching = false
  }
  BackHandler(isSearching || searchText.isNotEmpty()) { clearSearch() }
  BackHandler(selection.isActive) { selection.clear() }

  val addFolder =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) store.addFolder(uri).onFailure { actions.tell("Couldn’t save access to that folder") }
    }
  var isCreating by rememberSaveable { mutableStateOf(false) }
  val buttonShown = showButton && !selection.isActive && !showsResults && sections?.library?.isEmpty == false && (tab != MusicTab.SONGS || sections?.songs?.isNotEmpty() == true)
  val listBottom = bottomContentPadding + if (buttonShown) 84.dp else 20.dp

  Scaffold(
    modifier = modifier,
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = bottomContentPadding)) },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding).nestedScroll(buttonState.nestedScrollConnection).nestedScroll(headerConnection)) {
      Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
        Column(Modifier.collapsingHeader(header)) {
          AnimatedContent(selection.isActive, transitionSpec = { motion.swap() }, label = "musicHeader") { selecting ->
            Row(
              Modifier.fillMaxWidth().heightIn(min = FrameSizes.TopBarHeight).padding(start = if (selecting) 8.dp else 20.dp, end = if (selecting) 8.dp else 16.dp, top = 6.dp, bottom = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (selecting) 4.dp else 8.dp),
            ) {
              if (selecting) {
                FrameSelectionTools(
                  FrameSelection(selection.keys.size, selection::clear) { MusicSelectionTools(selection, actions, ::visibleKeys, ::chosen) },
                  containerColor = Color.Transparent,
                )
              } else {
                Text(
                  "Music",
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = FrameTheme.colors.textPrimary,
                  modifier = Modifier.weight(1f).semantics { heading() },
                )
                val searchOpen = isSearching || searchText.isNotEmpty()
                FrameToolButton(
                  icon = if (searchOpen) Icons.RoundedFilled.Close else Icons.RoundedFilled.Search,
                  contentDescription = if (searchOpen) "Close music search" else "Search music",
                  onClick = { if (searchOpen) clearSearch() else isSearching = true },
                )
                FrameToolButton(
                  icon = Icons.RoundedFilled.Tune,
                  contentDescription = "Manage music",
                  onClick = { sheet = SHEET_MANAGE },
                  activeCount = lost.size,
                )
              }
            }
          }
          AnimatedVisibility(isSearching || searchText.isNotEmpty(), enter = motion.expand(), exit = motion.collapse()) {
            FrameSearchField(
              query = searchText,
              onQueryChange = { searchText = it },
              placeholder = "Songs, albums, artists, playlists",
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
          }
          AnimatedVisibility(!showsResults && tabs.size > 1, enter = motion.expand(), exit = motion.collapse()) {
            FrameSegmentedTabsRow(
              items = tabs,
              selectedIndex = pager.targetPage,
              labelSelector = { stringResource(it.titleRes) },
              onSelect = { index, _ ->
                if (index != pager.currentPage) {
                  haptics.tick()
                  tappedAt = SystemClock.uptimeMillis()
                  goTo(index)
                }
              },
              contentPadding = PaddingValues(horizontal = 16.dp),
              continuousPosition = pager.currentPage + pager.currentPageOffsetFraction,
              isSwiping = pager.isScrollInProgress,
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
          }
          val resumable = leftOff.takeIf { !selection.isActive && !showsResults }
          AnimatedVisibility(resumable != null, enter = motion.expand(), exit = motion.collapse()) {
            KeepLast(resumable) { queue ->
              LeftOffRow(
                queue,
                onResume = {
                  haptics.confirm()
                  playback.resume(context, queue)
                },
                onDismiss = playback::forgetLeftOff,
              )
            }
          }
        }

        AnimatedVisibility(scan.isScanning && sections?.library?.isEmpty == false && scan.total > 0, enter = motion.expand(), exit = motion.collapse()) {
          FrameScanStatus(scan.message, scan.progress, store::stopScan, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }

        AnimatedContent(showsResults, Modifier.fillMaxWidth().weight(1f), transitionSpec = { motion.swap() }, label = "musicBody") { searching ->
          val current = sections
          when {
            searching -> MusicResultsList(results, searchText.trim(), now, resultsState, actions, listBottom, onClear = ::clearSearch)
            current == null -> Spacer(Modifier.fillMaxSize())
            current.library.isEmpty ->
              EmptyMusic(scan.isScanning, sources, lost, listBottom, onChooseFolder = { addFolder.launch(null) }, onScan = store::rescan)
            else -> {
              val isRefreshing = remember { mutableStateOf(false) }
              PullRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = store::refresh,
                enabled = !selection.isActive,
                modifier = Modifier.fillMaxSize(),
              ) {
                NavigationPager(pager, Modifier.fillMaxSize(), key = { tabs[it].name }, allowNestedSwipes = true) { page ->
                  val section = tabs[page]
                  val list = MusicListScope(section, current.sorts[section], now, selection, actions, states, listBottom, rowSize.dp, cardSize.dp) { sheet = SHEET_SORT }
                  when (section) {
                    MusicTab.SONGS -> list.Songs(current, onFilter = { sheet = SHEET_FILTERS }, onRules = feed::setRules)
                    MusicTab.ALBUMS, MusicTab.ARTISTS ->
                      list.Groups(groups[section], isGrid = viewMode == MusicViewMode.GRID) {
                        haptics.tick()
                        browserPreferences.musicViewMode.set(if (viewMode == MusicViewMode.GRID) MusicViewMode.LIST else MusicViewMode.GRID)
                      }
                    MusicTab.FOLDERS -> list.Groups(groups[section], isGrid = null) {}
                    MusicTab.PLAYLISTS -> list.Playlists(groups[section], smartPlaylists.orEmpty(), playlists)
                  }
                }
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = buttonShown,
        enter = motion.appear(),
        exit = motion.disappear(),
        modifier = Modifier.align(Alignment.BottomEnd).frameFloatingButtonPlacement(),
      ) {
        val creates = tab == MusicTab.PLAYLISTS
        FrameFloatingActionButton(
          icon = if (creates) Icons.RoundedFilled.Add else Icons.RoundedFilled.Shuffle,
          label = if (creates) "New playlist" else "Shuffle",
          contentDescription = if (creates) "New playlist" else "Shuffle songs",
          extended = buttonState.extended,
          onClick = {
            haptics.confirm()
            if (creates) isCreating = true else actions.shuffle(sections?.songs.orEmpty().map { it.toPlaybackItem() })
          },
        )
      }
    }
  }

  val close = { sheet = null }
  val current = sections
  when (sheet) {
    SHEET_SORT ->
      if (current != null) MusicSortSheet(tab, current.sorts[tab], hasCards = isGrid, onChange = { feed.setSort(tab, it) }, onDismiss = close)
    SHEET_FILTERS ->
      if (current != null) {
        val choices by produceState<SongRuleChoices?>(null, current.library) { value = withContext(Dispatchers.Default) { SongRuleChoices.of(current.library) } }
        choices?.let {
          SongFilterSheet(
            rules = current.rules,
            choices = it,
            resultCount = current.songs.size,
            onChange = feed::setRules,
            onSave = {
              close()
              actions.open(FrameSmartPlaylistEditScreen(rules = current.rules.encode()))
            },
            onDismiss = close,
          )
        }
      }
    SHEET_MANAGE ->
      MusicManageSheet(
        scan = scan,
        sources = sources.orEmpty(),
        copies = current?.library?.copies?.size ?: 0,
        hiddenPlaylists = hiddenPlaylists.size,
        onScan = store::rescan,
        onStopScan = store::stopScan,
        onAddFolder = {
          close()
          addFolder.launch(null)
        },
        onShowHiddenPlaylists = {
          close()
          feed.showHiddenSmartPlaylists()
        },
        onOpen = {
          close()
          actions.open(it)
        },
        onDismiss = close,
      )
  }
  if (isCreating) {
    NewPlaylistSheet(
      onDismiss = { isCreating = false },
      onSmart = {
        isCreating = false
        actions.open(FrameSmartPlaylistEditScreen())
      },
      onCreate = { name ->
        isCreating = false
        scope.launch { actions.open(FramePlaylistScreen(feed.createPlaylist(name))) }
      },
    )
  }
}

/** What each section other than Songs lists. */
private class MusicGroups private constructor(
  private val byTab: Map<MusicTab, List<MusicGroup>>,
) {
  operator fun get(tab: MusicTab): List<MusicGroup> = byTab[tab].orEmpty()

  companion object {
    fun of(
      sections: MusicSections?,
      playlists: List<MusicPlaylist>,
    ) = MusicGroups(
      mapOf(
        MusicTab.ALBUMS to sections?.albums.orEmpty().map { MusicGroup.Album(it) },
        MusicTab.ARTISTS to sections?.artists.orEmpty().map { MusicGroup.Artist(it) },
        MusicTab.FOLDERS to sections?.folders.orEmpty().map { MusicGroup.Folder(it) },
        MusicTab.PLAYLISTS to playlists.map { MusicGroup.Playlist(it) },
      ),
    )
  }
}

/** Everything a section needs to draw itself. */
private class MusicListScope(
  val tab: MusicTab,
  val sort: MusicSort,
  val now: NowPlaying?,
  val selection: MusicSelection,
  val actions: FrameMusicActions,
  val states: MusicListStates,
  val bottom: Dp,
  val rowSize: Dp,
  val cardSize: Dp,
  val onSort: () -> Unit,
) {
  @Composable
  fun Songs(
    sections: MusicSections,
    onFilter: () -> Unit,
    onRules: (SongRules) -> Unit,
  ) = Box(Modifier.fillMaxSize()) {
    val state = states.list(tab)
    LazyColumn(state = state, contentPadding = PaddingValues(top = 2.dp, bottom = bottom), modifier = Modifier.fillMaxSize()) {
      item(key = "filters", contentType = "filters") { SongFilterRow(sections, onFilter, onRules) }
      if (sections.songs.isEmpty()) {
        item(key = "empty", contentType = "empty") {
          FrameEmptyState(
            title = "Nothing matches",
            message = "None of your songs match all the filters.",
            primaryActionLabel = "Clear filters",
            onPrimaryAction = { onRules(SongRules.None) },
            icon = Icons.RoundedFilled.FilterList,
          )
        }
      } else {
        item(key = "tools", contentType = "tools") {
          FrameListTools(sections.songs.facts(), sort.field.label(tab), sort.isAscending, onSort, Modifier.padding(horizontal = 16.dp))
        }
        songRows(
          songs = sections.songs,
          now = now,
          selection = selection,
          actions = actions,
          modifier = Modifier.padding(horizontal = 8.dp),
          coverSize = rowSize,
          subtitle = { it.sortedFacts(sort.field) },
        )
      }
    }
    MusicScrollBar(state, null, bottom, firstItems = 2) { index -> sections.songs.getOrNull(index)?.scrollLabel(sort.field) }
  }

  @Composable
  fun Groups(
    groups: List<MusicGroup>,
    /** Null where there are only rows. */
    isGrid: Boolean?,
    onSwitchView: () -> Unit,
  ) = Box(Modifier.fillMaxSize()) {
    val text =
      when (tab) {
        MusicTab.ALBUMS -> countOf(groups.size, "album")
        MusicTab.ARTISTS -> countOf(groups.size, "artist")
        else -> countOf(groups.size, "folder")
      }
    val tools: @Composable (Modifier) -> Unit = { FrameListTools(text, sort.field.label(tab), sort.isAscending, onSort, it, isGrid, onSwitchView) }
    if (groups.isEmpty()) {
      // Songs without tags still belong to a folder, so only albums can be missing here.
      FrameEmptyState(
        title = "No albums here",
        message = "Your songs don’t say which album they are from.",
        icon = Icons.RoundedFilled.Album,
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom),
      )
    } else if (isGrid == true) {
      val state = states.grid(tab)
      LazyVerticalGrid(
        state = state,
        columns = GridCells.Adaptive(cardSize),
        contentPadding = frameGridPadding(bottom),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        item(key = "tools", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") { tools(Modifier) }
        items(groups, key = { it.key }, contentType = { "card" }) { MusicGroupCard(it, selection, actions, frameItemMotion()) }
      }
      MusicScrollBar(null, state, bottom, firstItems = 1) { index -> groups.getOrNull(index)?.scrollLabel(sort.field) }
    } else {
      val state = states.list(tab)
      LazyColumn(state = state, contentPadding = PaddingValues(top = 2.dp, bottom = bottom), modifier = Modifier.fillMaxSize()) {
        item(key = "tools", contentType = "tools") { tools(Modifier.padding(horizontal = 16.dp)) }
        items(groups, key = { it.key }, contentType = { "row" }) { MusicGroupRow(it, selection, actions, Modifier.padding(horizontal = 8.dp).then(frameItemMotion()), rowSize) }
      }
      MusicScrollBar(state, null, bottom, firstItems = 1) { index -> groups.getOrNull(index)?.scrollLabel(sort.field) }
    }
  }

  @Composable
  fun Playlists(
    groups: List<MusicGroup>,
    smart: List<SmartSongs>,
    /** Null until they were read. */
    playlists: List<MusicPlaylist>?,
  ) {
    val state = states.list(tab)
    LazyColumn(state = state, contentPadding = PaddingValues(top = 2.dp, bottom = bottom), modifier = Modifier.fillMaxSize()) {
      item(key = "smartTitle", contentType = "title") {
        FrameSectionHeader(
          "Smart playlists",
          subtitle = "Fill themselves from your library",
          actionLabel = "New",
          onActionClick = { actions.open(FrameSmartPlaylistEditScreen()) },
          horizontalPadding = 16.dp,
        )
      }
      if (smart.isNotEmpty()) {
        item(key = "smart", contentType = "shelf") {
          MusicShelf(remember(smart) { smart.map { MusicGroup.Smart(it) } }, actions)
        }
      }
      item(key = "ownTitle", contentType = "title") {
        val own = playlists.orEmpty().count { !it.isFavorites }
        FrameSectionHeader(
          "Your playlists",
          subtitle = if (playlists != null && own == 0) "Make one with the button below, or from any song" else null,
          horizontalPadding = 16.dp,
        )
      }
      if (groups.size > 1) {
        item(key = "tools", contentType = "tools") {
          FrameListTools(countOf(groups.size, "playlist"), sort.field.label(tab), sort.isAscending, onSort, Modifier.padding(horizontal = 16.dp))
        }
      }
      items(groups, key = { it.key }, contentType = { "row" }) { MusicGroupRow(it, selection, actions, Modifier.padding(horizontal = 8.dp).then(frameItemMotion()), rowSize) }
    }
  }
}

/** A row of cards that scrolls sideways. */
@Composable
internal fun MusicShelf(
  groups: List<MusicGroup>,
  actions: FrameMusicActions,
  modifier: Modifier = Modifier,
  horizontalPadding: Dp = 16.dp,
) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = modifier.padding(bottom = 10.dp),
  ) {
    items(groups, key = { it.key }, contentType = { "card" }) { MusicGroupCard(it, null, actions, Modifier.width(136.dp).then(frameItemMotion())) }
  }
}

/** The filters in use, then ones that suit this library. One tap adds or removes. */
@Composable
private fun SongFilterRow(
  sections: MusicSections,
  onOpen: () -> Unit,
  onRules: (SongRules) -> Unit,
) {
  val rules = sections.rules
  val active = remember(rules) { rules.active() }
  val genres = remember(sections.library, rules.genres) { sections.library.genres.filter { it.first !in rules.genres }.take(6) }
  Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    FrameToolButton(Icons.RoundedFilled.FilterList, "Filters", onOpen, activeCount = active.size)
    LazyRow(
      contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items(active, key = { it.key }, contentType = { "active" }) { FrameRemovableChip(it.label, { onRules(it.removed) }, frameItemMotion()) }
      if (active.size > 1) {
        item(key = "clear") {
          FrameGhostButton({ onRules(SongRules.None) }, frameItemMotion()) { Text("Clear all", style = MaterialTheme.typography.labelLarge) }
        }
      }
      if (!rules.favoritesOnly) {
        item(key = "favorites", contentType = "more") {
          FrameChip("Favorites", false, { onRules(rules.copy(favoritesOnly = true)) }, frameItemMotion(), icon = Icons.RoundedFilled.FavoriteBorder)
        }
      }
      if (rules.added == null) {
        item(key = "added", contentType = "more") { FrameChip("Recently added", false, { onRules(rules.copy(added = SongAdded.MONTH)) }, frameItemMotion()) }
      }
      items(genres, key = { "genre:${it.first}" }, contentType = { "more" }) { (genre, _) ->
        FrameChip(genre, false, { onRules(rules.copy(genres = rules.genres + genre)) }, frameItemMotion())
      }
    }
  }
}

/** Offers to go on with the music of last time. */
@Composable
private fun LeftOffRow(
  queue: RestoredQueue,
  onResume: () -> Unit,
  onDismiss: () -> Unit,
) {
  Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
    FrameSongRow(
      title = queue.song.title,
      subtitle = joinFacts("Go on at ${formatLength(queue.seconds * 1000L).ifEmpty { "0:00" }}", queue.song.artistLabel),
      onClick = onResume,
      isLifted = true,
      trailing = {
        FrameIconButton(onResume, Icons.RoundedFilled.PlayArrow, "Go on playing", containerColor = FrameTheme.colors.accent, tint = FrameTheme.colors.onAccent)
        FrameIconButton(onDismiss, Icons.RoundedFilled.Close, "Forget this queue", containerColor = Color.Transparent, tint = FrameTheme.colors.textSecondary)
      },
    ) { SongRowCover(queue.song, null) }
  }
}

/** Keeps drawing the last value while its place closes. */
@Composable
private fun <T : Any> KeepLast(
  value: T?,
  content: @Composable (T) -> Unit,
) {
  val last = remember { arrayOfNulls<Any>(1) }
  if (value != null) last[0] = value
  @Suppress("UNCHECKED_CAST")
  (last[0] as T?)?.let { content(it) }
}

@Composable
private fun BoxScope.MusicScrollBar(
  listState: LazyListState?,
  gridState: LazyGridState?,
  bottom: Dp,
  /** Items before the first one that has a label. */
  firstItems: Int,
  label: (Int) -> String?,
) {
  val state: ScrollableState = listState ?: gridState ?: return
  if (!state.canScroll()) return
  ExpressiveScrollBar(
    listState = listState,
    gridState = gridState,
    dragLabelProvider = { label((it - firstItems).coerceAtLeast(0)) },
    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp, top = 6.dp, bottom = bottom + 6.dp),
  )
}

/** The line under a song says what the list is sorted by, when it would not otherwise. */
private fun MusicSong.sortedFacts(field: MusicSortField): String =
  when (field) {
    MusicSortField.ALBUM -> joinFacts(artistLabel, albumTitleOf(this).ifBlank { "No album" })
    MusicSortField.YEAR -> joinFacts(artistLabel, if (year > 0) "$year" else "No year")
    MusicSortField.DATE_ADDED -> joinFacts(artistLabel, addedAt.takeIf { it > 0 }?.let { formatAgo(it) })
    else -> facts
  }

private val MONTHS: DateTimeFormatter = DateTimeFormatter.ofPattern("LLL yy")

private fun monthOf(time: Long): String? = time.takeIf { it > 0 }?.let { MONTHS.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }

private fun MusicSong.scrollLabel(field: MusicSortField): String? =
  when (field) {
    MusicSortField.ARTIST -> initialOf(mainArtist)
    MusicSortField.ALBUM -> initialOf(albumTitleOf(this))
    MusicSortField.DURATION -> formatLength(durationMs)
    MusicSortField.DATE_ADDED -> monthOf(addedAt)
    MusicSortField.YEAR -> year.takeIf { it > 0 }?.toString()
    else -> initialOf(title)
  }

private fun MusicGroup.scrollLabel(field: MusicSortField): String? =
  when (field) {
    MusicSortField.ARTIST -> initialOf((this as? MusicGroup.Album)?.album?.artist ?: title)
    MusicSortField.DATE_ADDED -> monthOf(songs.maxOfOrNull { it.addedAt } ?: 0L)
    MusicSortField.YEAR -> (this as? MusicGroup.Album)?.album?.year?.takeIf { it > 0 }?.toString()
    MusicSortField.TRACK_COUNT -> "${songs.size}"
    else -> initialOf(title)
  }

/** Says why there is no music, and offers the step that changes it. */
@Composable
private fun EmptyMusic(
  isScanning: Boolean,
  /** Null until they were read. */
  sources: List<MusicSource>?,
  lost: List<MusicSource>,
  bottom: Dp,
  onChooseFolder: () -> Unit,
  onScan: () -> Unit,
) {
  if (sources == null) return
  val icons = Icons.RoundedFilled
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom)) {
    when {
      sources.isEmpty() ->
        FrameEmptyState("No music yet", "Choose the folder with your music. Everything stays on this device.", "Choose a folder", onChooseFolder, icon = icons.Audiotrack)
      isScanning -> FrameEmptyState("Looking through your folders", "Your songs appear here in a moment.", icon = icons.FolderSearch)
      lost.isNotEmpty() ->
        FrameEmptyState(
          title = if (lost.size == 1) "Frame can’t read “${lost.first().name}”" else "Frame can’t read your folders",
          message = "The folder was moved, or Android took the access back. Choose it again to see your music.",
          primaryActionLabel = "Choose the folder",
          onPrimaryAction = onChooseFolder,
          secondaryActionLabel = "Try again",
          onSecondaryAction = onScan,
          icon = icons.FolderOff,
        )
      else ->
        FrameEmptyState(
          title = "No songs here",
          message = "Frame found no music in ${if (sources.size == 1) "“${sources.first().name}”" else "your folders"}.",
          primaryActionLabel = "Choose another folder",
          onPrimaryAction = onChooseFolder,
          secondaryActionLabel = "Scan again",
          onSecondaryAction = onScan,
          icon = icons.Audiotrack,
        )
    }
  }
}
