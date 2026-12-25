/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.LocalNavigationPageActive
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.FrameLibraryHealth
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatAgo
import com.a67med.frame.library.formatRating
import com.a67med.frame.library.formatRuntime
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.genres
import com.a67med.frame.library.movieFacts
import com.a67med.frame.library.posterFacts
import com.a67med.frame.library.posterProgress
import com.a67med.frame.library.rating
import com.a67med.frame.library.showRating
import com.a67med.frame.library.year
import com.a67med.frame.music.initialOf
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSelection
import com.a67med.frame.theme.FrameSelectionTools
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.FrameToolButton
import com.a67med.frame.theme.PosterBadges
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

internal const val LIBRARY_MOVIES = 0
internal const val LIBRARY_SHOWS = 1
internal const val LIBRARY_HISTORY = 2

private enum class LibraryBody { LOADING, EMPTY, GRID, LIST, HISTORY }

@Composable
fun FrameLibraryTab(
  selectedSection: Int,
  onSectionSelected: (Int) -> Unit,
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val haptics = rememberAppHaptics()
  val motion = frameMotion()
  val feed = koinInject<FrameLibraryFeed>()
  val manager = koinInject<SmartLibraryManager>()
  val preferences = koinInject<FramePreferences>()
  val healthFeed = koinInject<FrameLibraryHealth>()

  val loaded by feed.page.collectAsState()
  val health by healthFeed.health.collectAsState()
  val scan by manager.scanState.collectAsState()
  val continueItems by manager.continueWatching.collectAsState()
  val viewModeName by preferences.libraryViewMode.collectAsState()
  val viewMode = LibraryViewMode.fromPref(viewModeName)
  val storedFilters by preferences.libraryFilters.collectAsState()
  val folderNames = remember(health) { health?.folders?.associate { it.id to it.displayName } }
  val filters =
    remember(storedFilters, folderNames) {
      val decoded = LibraryFilters.decode(storedFilters)
      if (folderNames == null) decoded else decoded.keepingFolders(folderNames.keys)
    }
  // A folder that was removed must not go on filtering without anything to show for it.
  LaunchedEffect(filters) { filters.encode().let { if (it != preferences.libraryFilters.get()) preferences.libraryFilters.set(it) } }
  val quickFilterName by preferences.libraryQuickFilter.collectAsState()
  val quickFilter = LibraryQuickFilter.fromPref(quickFilterName)
  val hideWatched by preferences.libraryHideWatchedMovies.collectAsState()
  val unidentifiedOnly by preferences.libraryUnmatchedOnly.collectAsState()

  var searchText by rememberSaveable { mutableStateOf("") }
  var isSearching by rememberSaveable { mutableStateOf(false) }
  var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
  var sheet by rememberSaveable { mutableStateOf<String?>(null) }
  var resumeListOpen by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(searchText) { feed.search(searchText) }

  val snackbar = remember { SnackbarHostState() }
  val actions = rememberFrameMediaActions(snackbar, onSelect = { selected = listOf(it) })
  val history = rememberHistoryActions(snackbar, actions)

  val page = loaded
  val section = selectedSection.coerceIn(LIBRARY_MOVIES, LIBRARY_HISTORY)
  val content = page?.content ?: LibraryContent()
  val library = page?.library ?: LibrarySnapshot.Loading
  val active =
    remember(filters, folderNames, section) {
      // The length of a movie says nothing about a show, so it is not applied to shows.
      filters.active(folderNames.orEmpty()).filterNot { section == LIBRARY_SHOWS && it.key.startsWith("length:") }
    }
  val showsUnidentifiedOnly = section == LIBRARY_MOVIES && unidentifiedOnly
  val isFiltered = section != LIBRARY_HISTORY && (active.isNotEmpty() || showsUnidentifiedOnly || quickFilter != LibraryQuickFilter.ALL)
  val isSelecting = selected.isNotEmpty()

  fun setFilters(next: LibraryFilters) = preferences.libraryFilters.set(next.encode())

  fun clearFilters() {
    preferences.libraryQuickFilter.set(LibraryQuickFilter.ALL.name)
    // These have no effect on shows, so clearing there must not change what Movies shows.
    if (section == LIBRARY_MOVIES) preferences.libraryUnmatchedOnly.set(false)
    setFilters(if (section == LIBRARY_SHOWS) LibraryFilters(lengths = filters.lengths) else LibraryFilters.None)
  }

  fun clearSearch() {
    searchText = ""
    isSearching = false
  }

  fun toggle(key: String) {
    haptics.tick()
    selected = if (key in selected) selected - key else selected + key
  }

  val body =
    when {
      page == null -> LibraryBody.LOADING
      section == LIBRARY_HISTORY -> if (page.history.isEmpty()) LibraryBody.EMPTY else LibraryBody.HISTORY
      section == LIBRARY_MOVIES && content.movies.isEmpty() || section == LIBRARY_SHOWS && content.shows.isEmpty() -> LibraryBody.EMPTY
      viewMode == LibraryViewMode.GRID -> LibraryBody.GRID
      else -> LibraryBody.LIST
    }

  val moviesGrid = rememberLazyGridState()
  val moviesList = rememberLazyListState()
  val showsGrid = rememberLazyGridState()
  val showsList = rememberLazyListState()
  val historyList = rememberLazyListState()
  val listState =
    when {
      section == LIBRARY_HISTORY -> historyList
      section == LIBRARY_MOVIES -> if (viewMode == LibraryViewMode.GRID) moviesGrid else moviesList
      else -> if (viewMode == LibraryViewMode.GRID) showsGrid else showsList
    }
  val fabState = rememberScrollAwareFabState(resetKey = section, canScrollBackward = listState.canScrollBackward)
  val headerMayFold by rememberUpdatedState({ !isSelecting && listState.canScroll() })
  val header = remember { CollapsingHeaderState { headerMayFold() } }
  val headerConnection = remember(header, motion.reduced) { header.nestedScrollConnection(animate = !motion.reduced) }
  LaunchedEffect(section, body, isSelecting) { header.expand() }

  // Show new results from the top. This runs before they are laid out; otherwise the lists would
  // first follow the item that was at the top to its new place.
  val shownQuery = remember { arrayOfNulls<LibraryQuery>(1) }
  SideEffect {
    val query = page?.query ?: return@SideEffect
    val previous = shownQuery[0]
    if (previous == query) return@SideEffect
    shownQuery[0] = query
    if (previous == null) return@SideEffect
    moviesGrid.requestScrollToItem(0)
    moviesList.requestScrollToItem(0)
    showsGrid.requestScrollToItem(0)
    showsList.requestScrollToItem(0)
    if (previous.searchQuery != query.searchQuery) historyList.requestScrollToItem(0)
    header.expand()
  }

  // Nothing may stay selected that can no longer be seen, or an action would reach it unnoticed.
  LaunchedEffect(page, section) {
    if (page == null || selected.isEmpty()) return@LaunchedEffect
    val visible = page.visibleKeys(section)
    selected = selected.filter { it in visible }
  }

  BackHandler(isSearching || searchText.isNotEmpty()) { clearSearch() }
  BackHandler(resumeListOpen) { resumeListOpen = false }
  BackHandler(isSelecting) { selected = emptyList() }

  val addFolder =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        scope.launch {
          manager.addSelectedFolder(uri).onSuccess { manager.startScan(folderIds = setOf(it.id)) }.onFailure { actions.say("Couldn’t save access to that folder") }
        }
      }
    }
  val openFile =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) manager.launchPickedVideo(context, uri)
    }

  val density = LocalDensity.current
  val ime = WindowInsets.ime
  val isKeyboardClosed by remember(density, ime) { derivedStateOf { ime.getBottom(density) == 0 } }
  val candidates = continueItems.orEmpty()
  val showResume = !isSelecting && candidates.isNotEmpty() && isKeyboardClosed
  val listBottom = bottomContentPadding + if (showResume) 84.dp else 20.dp
  val isPageActive = LocalNavigationPageActive.current
  LaunchedEffect(candidates.size, isSelecting, section, isPageActive) {
    if (candidates.size <= 1 || isSelecting || !isPageActive) resumeListOpen = false
  }

  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = bottomContentPadding)) },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding).nestedScroll(fabState.nestedScrollConnection).nestedScroll(headerConnection)) {
      Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
        AnimatedContent(
          targetState = isSelecting,
          transitionSpec = { motion.swap() },
          modifier = Modifier.collapsingHeader(header),
          label = "libraryHeader",
        ) { selecting ->
          if (selecting) {
            SelectionBar(
              section = section,
              selected = selected,
              page = page,
              actions = actions,
              onClear = { selected = emptyList() },
              onSelectAll = { page?.let { selected = it.visibleKeys(section).toList() } },
              onRemoveHistory = { keys ->
                selected = emptyList()
                history.remove(keys)
              },
            )
          } else {
            Row(
              Modifier.fillMaxWidth().heightIn(min = FrameSizes.TopBarHeight).padding(horizontal = 16.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val tabs = remember { listOf("Movies", "TV shows", "History") }
              FrameSegmentedTabsRow(
                items = tabs,
                selectedIndex = section,
                labelSelector = { it },
                onSelect = { index, _ ->
                  if (index != section) {
                    haptics.tick()
                    selected = emptyList()
                    onSectionSelected(index)
                  }
                },
                modifier = Modifier.weight(1f),
              )
              val searchOpen = isSearching || searchText.isNotEmpty()
              FrameToolButton(
                icon = if (searchOpen) Icons.RoundedFilled.Close else Icons.RoundedFilled.Search,
                contentDescription = if (searchOpen) "Close library search" else "Search library",
                onClick = { if (searchOpen) clearSearch() else isSearching = true },
              )
              FrameToolButton(
                icon = Icons.RoundedFilled.Tune,
                contentDescription = "Manage library",
                onClick = { sheet = SHEET_MANAGE },
                activeCount = health?.foldersToReconnect?.size ?: 0,
              )
            }
          }
        }

        AnimatedVisibility(isSearching || searchText.isNotEmpty(), enter = motion.expand(), exit = motion.collapse()) {
          FrameSearchField(
            query = searchText,
            opensForTyping = true,
            onQueryChange = { searchText = it },
            placeholder =
              when (section) {
                LIBRARY_MOVIES -> "Search movies"
                LIBRARY_SHOWS -> "Search TV shows"
                else -> "Search history"
              },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }

        AnimatedVisibility(scan.isScanning, enter = motion.expand(), exit = motion.collapse()) {
          FrameScanStatus(scan, manager::stopScan, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }

        AnimatedVisibility(section != LIBRARY_HISTORY && !isSelecting, enter = motion.expand(), exit = motion.collapse()) {
          Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
              FrameToolButton(
                icon = Icons.RoundedFilled.FilterList,
                contentDescription = "Filters",
                onClick = { sheet = SHEET_FILTERS },
                activeCount = active.size + if (showsUnidentifiedOnly) 1 else 0,
              )
              LazyRow(
                contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                items(LibraryQuickFilter.entries, key = { it.name }) { filter ->
                  FrameChip(filter.label, quickFilter == filter, {
                    haptics.tick()
                    preferences.libraryQuickFilter.set(filter.name)
                  })
                }
                if (section == LIBRARY_MOVIES) {
                  item(key = "hideWatched") {
                    FrameChip(
                      label = "Hide watched",
                      selected = hideWatched,
                      icon = if (hideWatched) Icons.RoundedFilled.VisibilityOff else Icons.RoundedFilled.Visibility,
                      role = Role.Checkbox,
                      onClick = {
                        haptics.tick()
                        preferences.libraryHideWatchedMovies.set(!hideWatched)
                      },
                    )
                  }
                }
              }
            }
            FrameActiveFilters(
              filters = listOfNotNull(if (showsUnidentifiedOnly) ShownFilter(UNIDENTIFIED, "Not identified") else null) + active.map { ShownFilter(it.key, it.label) },
              onRemove = { key ->
                if (key == UNIDENTIFIED) preferences.libraryUnmatchedOnly.set(false) else active.firstOrNull { it.key == key }?.let { setFilters(it.removed) }
              },
              onClear = ::clearFilters,
            )
          }
        }

        AnimatedContent(
          targetState = section to body,
          transitionSpec = {
            if (initialState.first != targetState.first) motion.slide(targetState.first > initialState.first) else motion.swap()
          },
          modifier = Modifier.fillMaxWidth().weight(1f),
          label = "libraryBody",
        ) { (shownSection, shownBody) ->
          val listHeader: @Composable () -> Unit = {
            if (shownSection != LIBRARY_HISTORY) {
              val criteria = if (shownSection == LIBRARY_MOVIES) content.availableMovieCriteria else content.availableShowCriteria
              val sort = page?.query?.sortSpec ?: LibrarySortSpec()
              FrameListTools(
                text =
                  if (shownSection == LIBRARY_MOVIES) {
                    listOfNotNull(
                      countOf(content.movies.size, "movie"),
                      content.hiddenWatchedMatches.takeIf { it > 0 }?.let { "$it watched hidden" },
                    ).joinToString(" · ")
                  } else {
                    countOf(content.shows.size, "show")
                  },
                sortLabel = (sort.criterion.takeIf { it in criteria } ?: LibrarySortCriterion.ADDED_DATE).label,
                isAscending = sort.ascending,
                isGrid = viewMode == LibraryViewMode.GRID,
                onSort = { sheet = SHEET_SORT },
                onSwitchView = {
                  haptics.tick()
                  preferences.libraryViewMode.set((if (viewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID).name)
                },
              )
            }
          }
          when (shownBody) {
            LibraryBody.LOADING -> Spacer(Modifier.fillMaxSize())
            LibraryBody.EMPTY ->
              EmptyLibrary(
                state =
                  emptyState(
                    section = shownSection,
                    content = content,
                    search = searchText.trim(),
                    isFiltered = isFiltered,
                    quickFilter = quickFilter,
                    hasHistory = library.history.isNotEmpty(),
                    hasFolders = !health?.folders.isNullOrEmpty(),
                    isScanning = scan.isScanning,
                  ),
                bottomPadding = listBottom,
                onAction = { action ->
                  when (action) {
                    EmptyAction.ADD_FOLDER -> addFolder.launch(null)
                    EmptyAction.OPEN_FILE -> openFile.launch(arrayOf("video/*"))
                    EmptyAction.SHOW_WATCHED -> preferences.libraryHideWatchedMovies.set(false)
                    EmptyAction.CLEAR_FILTERS -> clearFilters()
                    EmptyAction.CLEAR_SEARCH -> clearSearch()
                  }
                },
              )
            LibraryBody.HISTORY ->
              HistoryList(
                records = page?.history.orEmpty(),
                library = library,
                state = historyList,
                selected = selected,
                actions = history,
                onToggle = ::toggle,
                bottomPadding = listBottom,
              )
            LibraryBody.GRID ->
              if (shownSection == LIBRARY_MOVIES) {
                MovieGrid(content.movies, library, page?.query?.sortSpec, moviesGrid, selected, actions, ::toggle, listBottom, listHeader)
              } else {
                ShowGrid(content.shows, library, page?.query?.sortSpec, showsGrid, selected, actions, ::toggle, listBottom, listHeader)
              }
            LibraryBody.LIST ->
              if (shownSection == LIBRARY_MOVIES) {
                MovieList(content.movies, library, page?.query?.sortSpec, moviesList, selected, actions, ::toggle, listBottom, listHeader)
              } else {
                ShowList(content.shows, library, page?.query?.sortSpec, showsList, selected, actions, ::toggle, listBottom, listHeader)
              }
          }
        }
      }

      FrameSmartResumeOverlay(
        visible = showResume,
        candidates = candidates,
        expanded = resumeListOpen,
        buttonExtended = fabState.extended,
        onResumeButtonClick = {
          if (candidates.size == 1) {
            haptics.confirm()
            actions.resume(candidates.first())
          } else {
            haptics.tick()
            resumeListOpen = true
          }
        },
        onDismissMenu = {
          if (resumeListOpen) haptics.tick()
          resumeListOpen = false
        },
        onSelectCandidate = { item ->
          haptics.confirm()
          resumeListOpen = false
          actions.resume(item)
        },
      )
    }
  }

  val close = { sheet = null }
  when (sheet) {
    SHEET_SORT ->
      LibrarySortSheet(
        criteria = if (section == LIBRARY_MOVIES) content.availableMovieCriteria else content.availableShowCriteria,
        spec = page?.query?.sortSpec ?: LibrarySortSpec(),
        onChange = { spec ->
          preferences.librarySortCriterion.set(spec.criterion.name)
          preferences.librarySortAscending.set(spec.ascending)
        },
        onDismiss = close,
      )
    SHEET_FILTERS ->
      LibraryFilterSheet(
        filters = filters,
        choices = if (section == LIBRARY_MOVIES) content.movieChoices else content.showChoices,
        folderNames = folderNames.orEmpty(),
        isForShows = section == LIBRARY_SHOWS,
        unidentifiedOnly = unidentifiedOnly,
        resultCount = if (section == LIBRARY_MOVIES) content.movies.size else content.shows.size,
        isFiltered = isFiltered,
        onChange = ::setFilters,
        onUnidentifiedOnlyChange = { preferences.libraryUnmatchedOnly.set(it) },
        onClear = ::clearFilters,
        onDismiss = close,
      )
    SHEET_MANAGE ->
      LibraryManageSheet(
        health = health,
        scan = scan,
        onScan = { manager.startScan(forceRematchUnmatched = true) },
        onStopScan = manager::stopScan,
        onOpen = {
          close()
          backStack.navigateTo(it)
        },
        onOpenFile = {
          close()
          openFile.launch(arrayOf("video/*"))
        },
        onDismiss = close,
      )
  }
}

private const val SHEET_SORT = "sort"
private const val SHEET_FILTERS = "filters"
private const val SHEET_MANAGE = "manage"
private const val UNIDENTIFIED = "unidentified"

private fun LibraryPage.visibleKeys(section: Int): Set<String> =
  when (section) {
    LIBRARY_MOVIES -> content.movies.mapTo(linkedSetOf()) { it.selectionKey }
    LIBRARY_SHOWS -> content.shows.mapTo(linkedSetOf()) { it.first }
    else -> history.mapTo(linkedSetOf()) { it.mediaKey }
  }

@Composable
private fun SelectionBar(
  section: Int,
  selected: List<String>,
  page: LibraryPage?,
  actions: FrameMediaActions,
  onClear: () -> Unit,
  onSelectAll: () -> Unit,
  onRemoveHistory: (Set<String>) -> Unit,
) {
  val keys = selected.toHashSet()
  val movies = if (section == LIBRARY_MOVIES) page?.content?.movies.orEmpty().filter { it.selectionKey in keys } else emptyList()
  val titles =
    if (section == LIBRARY_SHOWS) {
      page?.content?.shows.orEmpty().filter { it.first in keys }.flatMap { it.third }
    } else {
      movies
    }
  Row(
    Modifier.fillMaxWidth().heightIn(min = FrameSizes.TopBarHeight).padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    FrameSelectionTools(
      FrameSelection(selected.size, onClear) {
        FrameIconButton(onSelectAll, Icons.RoundedFilled.Checklist, "Select all", containerColor = Color.Transparent)
        if (section == LIBRARY_HISTORY) {
          FrameIconButton({ onRemoveHistory(keys) }, Icons.RoundedFilled.Delete, "Remove from history", containerColor = Color.Transparent)
        } else {
          val allWatched = titles.isNotEmpty() && page != null && titles.all(page.library::isWatched)
          FrameIconButton(
            {
              onClear()
              actions.setWatched(titles, !allWatched)
            },
            if (allWatched) Icons.RoundedFilled.Restore else Icons.RoundedFilled.CheckCircle,
            if (allWatched) "Mark as not watched" else "Mark as watched",
            containerColor = Color.Transparent,
          )
        }
        if (section == LIBRARY_MOVIES) {
          FrameIconButton(
            {
              onClear()
              actions.collect(movies)
            },
            Icons.RoundedFilled.Collections,
            "Add to a collection",
            containerColor = Color.Transparent,
          )
          FrameIconButton(
            {
              onClear()
              actions.hide(movies)
            },
            Icons.RoundedFilled.VisibilityOff,
            "Hide from the library",
            containerColor = Color.Transparent,
          )
        }
      },
      containerColor = Color.Transparent,
    )
  }
}

@Composable
private fun MovieGrid(
  movies: List<LibraryMediaEntity>,
  library: LibrarySnapshot,
  sort: LibrarySortSpec?,
  state: LazyGridState,
  selected: List<String>,
  actions: FrameMediaActions,
  onToggle: (String) -> Unit,
  bottomPadding: Dp,
  header: @Composable () -> Unit,
) {
  val now = remember(library) { System.currentTimeMillis() }
  val context = LocalContext.current
  PrefetchPosters(movies.size, { FrameTmdbClient.posterUrl(movies[it].posterPath) }, movies) { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
  Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
      state = state,
      columns = GridCells.Adaptive(minSize = 104.dp),
      contentPadding = frameGridPadding(bottomPadding),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      item(key = "tools", span = { GridItemSpan(maxLineSpan) }) { header() }
      items(movies, key = { it.selectionKey }, contentType = { "poster" }) { movie ->
        val progress = library.progressOf(movie)
        val key = movie.selectionKey
        FramePosterCard(
          title = movie.title,
          subtitle = movie.sortedFact(sort?.criterion, progress) { Formatter.formatShortFileSize(context, it) } ?: movie.posterFacts(),
          posterUrl = FrameTmdbClient.posterUrl(movie.posterPath),
          localUri = movie.documentUri,
          badges = PosterBadges.forMovie(progress?.watched == true, library.isInProgress(movie), movie.addedAt, now, library.versions.of(movie).size),
          progress = progress?.posterProgress(),
          sharedElementKey = movie.posterKey,
          isSelected = if (selected.isEmpty()) null else key in selected,
          onClick = { if (selected.isEmpty()) actions.open(movie) else onToggle(key) },
          onLongClick = { if (selected.isEmpty()) actions.show(movie) else onToggle(key) },
          modifier = frameItemMotion(),
        )
      }
    }
    FrameScrollBar(bottomPadding, firstItems = 1, gridState = state) { movies.getOrNull(it)?.scrollLabel(sort, library, context) }
  }
}

@Composable
private fun MovieList(
  movies: List<LibraryMediaEntity>,
  library: LibrarySnapshot,
  sort: LibrarySortSpec?,
  state: LazyListState,
  selected: List<String>,
  actions: FrameMediaActions,
  onToggle: (String) -> Unit,
  bottomPadding: Dp,
  header: @Composable () -> Unit,
) {
  val context = LocalContext.current
  PrefetchPosters(movies.size, { FrameTmdbClient.posterUrl(movies[it].posterPath, "w185") }, movies) { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = state, contentPadding = frameGridPadding(bottomPadding), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
      item(key = "tools") { header() }
      items(movies, key = { it.selectionKey }, contentType = { "row" }) { movie ->
        val key = movie.selectionKey
        MovieRow(movie, library, actions, frameItemMotion(), sort, isSelected = if (selected.isEmpty()) null else key in selected, onToggle = { onToggle(key) })
      }
    }
    FrameScrollBar(bottomPadding, firstItems = 1, listState = state) { movies.getOrNull(it)?.scrollLabel(sort, library, context) }
  }
}

/** A movie of the library as a row: in its list view and in search results. */
@Composable
internal fun MovieRow(
  movie: LibraryMediaEntity,
  library: LibrarySnapshot,
  actions: FrameMediaActions,
  modifier: Modifier = Modifier,
  sort: LibrarySortSpec? = null,
  /** Null while nothing is being selected. */
  isSelected: Boolean? = null,
  onToggle: () -> Unit = {},
  /** Shorter and without a ground of its own, for lists that hold several kinds of things. */
  plain: Boolean = false,
) {
  val context = LocalContext.current
  val progress = library.progressOf(movie)
  val left = progress?.takeIf { library.isInProgress(movie) && it.durationMs > 0 }?.let { formatTimeLeft(it.durationMs - it.positionMs) }
  FrameMediaRow(
    title = movie.title,
    subtitle = movie.movieFacts(withGenre = true).ifBlank { movie.fileName },
    supporting = movie.overview.takeIf { !plain && it.isNotBlank() },
    imageUrl = FrameTmdbClient.posterUrl(movie.posterPath, "w185"),
    localUri = movie.documentUri,
    watched = progress?.watched == true,
    progress = progress?.posterProgress(),
    status = (left ?: movie.sortedFact(sort?.criterion, progress) { Formatter.formatShortFileSize(context, it) })?.let { it to if (left != null) FrameTone.ACCENT else FrameTone.NEUTRAL },
    sharedElementKey = movie.posterKey,
    isSelected = isSelected,
    plain = plain,
    onClick = { if (isSelected == null) actions.open(movie) else onToggle() },
    onLongClick = { if (isSelected == null) actions.show(movie) else onToggle() },
    trailing = if (isSelected == null) ({ FramePlayDot({ actions.play(movie) }, "Play ${movie.title}") }) else null,
    modifier = modifier,
  )
}

@Composable
private fun ShowGrid(
  shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>>,
  library: LibrarySnapshot,
  sort: LibrarySortSpec?,
  state: LazyGridState,
  selected: List<String>,
  actions: FrameMediaActions,
  onToggle: (String) -> Unit,
  bottomPadding: Dp,
  header: @Composable () -> Unit,
) {
  val now = remember(library) { System.currentTimeMillis() }
  PrefetchPosters(shows.size, { index -> FrameTmdbClient.posterUrl(library.posterOf(shows[index])) }, shows) { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
  Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
      state = state,
      columns = GridCells.Adaptive(minSize = 104.dp),
      contentPadding = frameGridPadding(bottomPadding),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      item(key = "tools", span = { GridItemSpan(maxLineSpan) }) { header() }
      items(shows, key = { it.first }, contentType = { "poster" }) { show ->
        val (key, head, episodes) = show
        val watched = episodes.count(library::isWatched)
        FramePosterCard(
          title = library.seriesOf(key)?.title?.takeIf(String::isNotBlank) ?: head.title,
          subtitle = showFact(sort?.criterion, library, key, head, episodes) ?: countOf(episodes.size, "episode"),
          posterUrl = FrameTmdbClient.posterUrl(library.posterOf(show)),
          localUri = head.documentUri,
          badges = PosterBadges.forShow(episodes.size, watched, watched > 0 || episodes.any(library::isInProgress), episodes.maxOf { it.addedAt }, now),
          isSelected = if (selected.isEmpty()) null else key in selected,
          onClick = { if (selected.isEmpty()) actions.openSeries(key, head) else onToggle(key) },
          onLongClick = { if (selected.isEmpty()) actions.showSeries(key) else onToggle(key) },
          modifier = frameItemMotion(),
        )
      }
    }
    FrameScrollBar(bottomPadding, firstItems = 1, gridState = state) { index -> shows.getOrNull(index)?.let { showScrollLabel(sort, library, it) } }
  }
}

@Composable
private fun ShowList(
  shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>>,
  library: LibrarySnapshot,
  sort: LibrarySortSpec?,
  state: LazyListState,
  selected: List<String>,
  actions: FrameMediaActions,
  onToggle: (String) -> Unit,
  bottomPadding: Dp,
  header: @Composable () -> Unit,
) {
  PrefetchPosters(shows.size, { index -> FrameTmdbClient.posterUrl(library.posterOf(shows[index]), "w185") }, shows) { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = state, contentPadding = frameGridPadding(bottomPadding), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
      item(key = "tools") { header() }
      items(shows, key = { it.first }, contentType = { "row" }) { (key, head, episodes) ->
        ShowRow(key, head, episodes, library, actions, frameItemMotion(), sort, isSelected = if (selected.isEmpty()) null else key in selected, onToggle = { onToggle(key) })
      }
    }
    FrameScrollBar(bottomPadding, firstItems = 1, listState = state) { index -> shows.getOrNull(index)?.let { showScrollLabel(sort, library, it) } }
  }
}

/** The same for a show. */
@Composable
internal fun ShowRow(
  key: String,
  head: LibraryMediaEntity,
  episodes: List<LibraryMediaEntity>,
  library: LibrarySnapshot,
  actions: FrameMediaActions,
  modifier: Modifier = Modifier,
  sort: LibrarySortSpec? = null,
  isSelected: Boolean? = null,
  onToggle: () -> Unit = {},
  plain: Boolean = false,
) {
  val series = library.seriesOf(key)
  val title = series?.title?.takeIf(String::isNotBlank) ?: head.title
  val watched = episodes.count(library::isWatched)
  val seasons = episodes.mapNotNull { it.seasonNumber }.filter { it > 0 }.distinct().size
  FrameMediaRow(
    title = title,
    subtitle =
      listOfNotNull(
        if (seasons > 1) countOf(seasons, "season") else null,
        countOf(episodes.size, "episode"),
        formatRating(showRating(series, head))?.let { "★ $it" },
        series?.genresCsv?.substringBefore(',')?.trim()?.takeIf(String::isNotEmpty) ?: head.genres.firstOrNull(),
      ).joinToString(" · "),
    supporting = series?.overview?.takeIf { !plain && it.isNotBlank() },
    imageUrl = FrameTmdbClient.posterUrl(series?.posterPath ?: head.posterPath, "w185"),
    localUri = head.documentUri,
    watched = watched == episodes.size,
    progress = if (watched in 1 until episodes.size) watched.toFloat() / episodes.size else null,
    status =
      when {
        watched in 1 until episodes.size -> "$watched of ${episodes.size} watched" to FrameTone.ACCENT
        else -> showFact(sort?.criterion, library, key, head, episodes)?.let { it to FrameTone.NEUTRAL }
      },
    isSelected = isSelected,
    plain = plain,
    onClick = { if (isSelected == null) actions.openSeries(key, head) else onToggle() },
    onLongClick = { if (isSelected == null) actions.showSeries(key) else onToggle() },
    trailing = if (isSelected == null) ({ FramePlayDot({ actions.playShow(library, key) }, "Play $title") }) else null,
    modifier = modifier,
  )
}

private fun LibrarySnapshot.posterOf(show: Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>): String? =
  seriesOf(show.first)?.posterPath ?: show.second.posterPath

/** What the list is sorted by, when a poster would not say it otherwise. */
private fun LibraryMediaEntity.sortedFact(
  criterion: LibrarySortCriterion?,
  progress: WatchProgressEntity?,
  formatSize: (Long) -> String,
): String? =
  when (criterion) {
    LibrarySortCriterion.DURATION -> (runtimeMinutes?.takeIf { it > 0 } ?: progress?.durationMs?.let { (it / 60_000).toInt() }?.takeIf { it > 0 })?.let(::formatRuntime)
    LibrarySortCriterion.FILE_SIZE -> fileSize.takeIf { it > 0 }?.let(formatSize)
    LibrarySortCriterion.LAST_PLAYED -> progress?.lastWatchedAt?.takeIf { it > 0 }?.let { "Played ${formatAgo(it)}" }
    LibrarySortCriterion.WATCH_PROGRESS -> progress?.posterProgress()?.let { "${(it * 100).toInt()}% watched" }
    LibrarySortCriterion.RELEASE_DATE -> year?.toString()
    else -> null
  }

private fun showFact(
  criterion: LibrarySortCriterion?,
  library: LibrarySnapshot,
  key: String,
  head: LibraryMediaEntity,
  episodes: List<LibraryMediaEntity>,
): String? =
  when (criterion) {
    LibrarySortCriterion.LAST_PLAYED -> episodes.maxOf { library.progressOf(it)?.lastWatchedAt ?: 0L }.takeIf { it > 0 }?.let { "Played ${formatAgo(it)}" }
    LibrarySortCriterion.RELEASE_DATE -> library.seriesOf(key)?.firstAirDate?.take(4)?.takeIf(String::isNotBlank) ?: head.year?.toString()
    LibrarySortCriterion.IMDB_RATING -> formatRating(showRating(library.seriesOf(key), head))?.let { "★ $it" }
    else -> null
  }

/** What the scroll bar says while it is pulled past this movie. */
private fun LibraryMediaEntity.scrollLabel(
  sort: LibrarySortSpec?,
  library: LibrarySnapshot,
  context: Context,
): String? =
  when (sort?.criterion) {
    LibrarySortCriterion.TITLE -> initialOf(title)
    LibrarySortCriterion.ADDED_DATE -> monthOf(addedAt)
    LibrarySortCriterion.IMDB_RATING -> formatRating(rating)
    LibrarySortCriterion.LAST_PLAYED -> monthOf(library.progressOf(this)?.lastWatchedAt ?: 0L)
    LibrarySortCriterion.WATCH_PROGRESS -> library.progressOf(this)?.posterProgress()?.let { "${(it * 100).toInt()}%" }
    LibrarySortCriterion.POPULARITY, null -> null
    else -> sortedFact(sort.criterion, library.progressOf(this)) { Formatter.formatShortFileSize(context, it) }
  }

private fun showScrollLabel(
  sort: LibrarySortSpec?,
  library: LibrarySnapshot,
  show: Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>,
): String? {
  val (key, head, episodes) = show
  return when (sort?.criterion) {
    LibrarySortCriterion.TITLE -> initialOf(library.seriesOf(key)?.title?.takeIf(String::isNotBlank) ?: head.title)
    LibrarySortCriterion.ADDED_DATE -> monthOf(episodes.maxOf { it.addedAt })
    LibrarySortCriterion.LAST_PLAYED -> monthOf(episodes.maxOf { library.progressOf(it)?.lastWatchedAt ?: 0L })
    else -> showFact(sort?.criterion, library, key, head, episodes)
  }
}

/** Loads the next posters before they are scrolled to, so a long list fills in without flicker. */
@Composable
private fun PrefetchPosters(
  count: Int,
  urlAt: (Int) -> String?,
  key: Any,
  lastVisible: () -> Int,
) {
  val context = LocalContext.current
  val client = koinInject<OkHttpClient>()
  val preferences = koinInject<FramePreferences>()
  val offlineOnly by preferences.offlineModeOnly.collectAsState()
  LaunchedEffect(key, offlineOnly) {
    snapshotFlow(lastVisible).distinctUntilChanged().collect { last ->
      val urls = (last + 1 until minOf(last + 7, count)).mapNotNull(urlAt)
      if (urls.isNotEmpty()) FrameImageCache.prefetch(context, client, urls, offlineOnly = offlineOnly, maxDimensionPx = 640)
    }
  }
}

private enum class EmptyAction(
  val label: String,
) {
  ADD_FOLDER("Choose a folder"),
  OPEN_FILE("Open a video"),
  SHOW_WATCHED("Show watched movies"),
  CLEAR_FILTERS("Clear filters"),
  CLEAR_SEARCH("Clear search"),
}

private class EmptyState(
  val icon: AppIcon,
  val title: String,
  val message: String,
  vararg val actions: EmptyAction,
)

/** Says why there is nothing to see, and offers the step that changes it. */
private fun emptyState(
  section: Int,
  content: LibraryContent,
  search: String,
  isFiltered: Boolean,
  quickFilter: LibraryQuickFilter,
  hasHistory: Boolean,
  hasFolders: Boolean,
  isScanning: Boolean,
): EmptyState {
  val icons = Icons.RoundedFilled
  if (section == LIBRARY_HISTORY) {
    return if (hasHistory) {
      EmptyState(icons.SearchOff, "Nothing found", "Nothing in your history matches “$search”.", EmptyAction.CLEAR_SEARCH)
    } else {
      EmptyState(icons.History, "No history yet", "What you play shows up here, with the place where you stopped.")
    }
  }
  val isMovies = section == LIBRARY_MOVIES
  val things = if (isMovies) "movies" else "shows"
  return when {
    (if (isMovies) content.totalMoviesCount else content.totalShowsCount) == 0 ->
      when {
        isScanning -> EmptyState(icons.FolderSearch, "Looking through your folders", "Your $things appear here as they are found.")
        !hasFolders ->
          EmptyState(icons.FolderOpen, "Your library is empty", "Choose a folder with your movies and shows. Everything stays on this device.", EmptyAction.ADD_FOLDER, EmptyAction.OPEN_FILE)
        isMovies -> EmptyState(icons.Movie, "No movies here", "Frame found no movies in your folders.", EmptyAction.ADD_FOLDER, EmptyAction.OPEN_FILE)
        else ->
          EmptyState(icons.Tv, "No shows here", "Frame recognizes episodes by names like “S01E04” or folders like “Season 1”.", EmptyAction.ADD_FOLDER)
      }
    isMovies && content.hiddenWatchedMatches > 0 ->
      EmptyState(
        icons.VisibilityOff,
        if (content.hiddenWatchedMatches == 1) "1 watched movie is hidden" else "${content.hiddenWatchedMatches} watched movies are hidden",
        if (search.isEmpty() && !isFiltered) "You have seen every movie in your library." else "You have already seen everything that matches.",
        EmptyAction.SHOW_WATCHED,
        *(if (search.isNotEmpty()) arrayOf(EmptyAction.CLEAR_SEARCH) else if (isFiltered) arrayOf(EmptyAction.CLEAR_FILTERS) else emptyArray()),
      )
    search.isNotEmpty() ->
      EmptyState(
        icons.SearchOff,
        "Nothing found",
        if (isFiltered) "None of your $things match “$search” and the filters." else "None of your $things match “$search”.",
        EmptyAction.CLEAR_SEARCH,
        *(if (isFiltered) arrayOf(EmptyAction.CLEAR_FILTERS) else emptyArray()),
      )
    quickFilter == LibraryQuickFilter.CONTINUE_WATCHING ->
      EmptyState(icons.PlayCircle, "Nothing started", "${if (isMovies) "Movies" else "Shows"} you have begun to watch appear here.", EmptyAction.CLEAR_FILTERS)
    quickFilter == LibraryQuickFilter.UNWATCHED ->
      EmptyState(icons.CheckCircle, "All watched", "There is nothing here you haven’t seen.", EmptyAction.CLEAR_FILTERS)
    quickFilter == LibraryQuickFilter.RECENTLY_ADDED ->
      EmptyState(icons.AccessTime, "Nothing new", "${if (isMovies) "Movies" else "Shows"} added in the last 30 days appear here.", EmptyAction.CLEAR_FILTERS)
    else -> EmptyState(icons.FilterList, "Nothing matches", "None of your $things match all the filters.", EmptyAction.CLEAR_FILTERS)
  }
}

@Composable
private fun EmptyLibrary(
  state: EmptyState,
  bottomPadding: Dp,
  onAction: (EmptyAction) -> Unit,
) {
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding)) {
    val first = state.actions.getOrNull(0)
    val second = state.actions.getOrNull(1)
    FrameEmptyState(
      icon = state.icon,
      title = state.title,
      message = state.message,
      primaryActionLabel = first?.label,
      onPrimaryAction = first?.let { { onAction(it) } },
      secondaryActionLabel = second?.label,
      onSecondaryAction = second?.let { { onAction(it) } },
    )
  }
}
