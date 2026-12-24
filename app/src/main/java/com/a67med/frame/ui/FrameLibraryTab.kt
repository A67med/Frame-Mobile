/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalMediaStatusColors
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.LocalNavigationPageActive
import app.gyrolet.mpvrx.ui.utils.NavigationBackHandler
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import okhttp3.OkHttpClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.DeleteMovieResult
import com.a67med.frame.library.FramePlaybackSync
import com.a67med.frame.library.SmartLibraryManager
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameVideoWidgetSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.Locale
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalMaterial3Api::class)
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
  val reduceMotion = AppMotion.shouldReduceMotion()
  val libraryDao = koinInject<LibraryDao>()
  val watchHistoryDao = koinInject<WatchHistoryDao>()
  val libraryManager = koinInject<SmartLibraryManager>()
  val framePrefs = koinInject<FramePreferences>()
  val httpClient = koinInject<OkHttpClient>()
  val offlineOnly by framePrefs.offlineModeOnly.collectAsState()
  val frameColors = FrameTheme.colors

  val loadedFolders by remember(libraryDao) { libraryDao.observeFolders() }.collectAsState(initial = null)
  val folders = loadedFolders.orEmpty()
  val scan = libraryManager.scanState.collectAsState()
  val scanning by remember(scan) { derivedStateOf { scan.value.isScanning } }

  val viewModeRaw by framePrefs.libraryViewMode.collectAsState()
  val sortCriterionState = framePrefs.librarySortCriterion.collectAsState()
  val sortAscendingState = framePrefs.librarySortAscending.collectAsState()
  val hideWatchedMoviesState = framePrefs.libraryHideWatchedMovies.collectAsState()
  val sortCriterionRaw by sortCriterionState
  val sortAscending by sortAscendingState
  val hideWatchedMovies by hideWatchedMoviesState
  val viewMode = remember(viewModeRaw) { LibraryViewMode.fromPref(viewModeRaw) }
  val sortCriterion = remember(sortCriterionRaw) { LibrarySortCriterion.fromPref(sortCriterionRaw) }
  val unmatchedOnlyState = framePrefs.libraryUnmatchedOnly.collectAsState()
  val quickFilterState = framePrefs.libraryQuickFilter.collectAsState()
  val showUnmatchedOnly by unmatchedOnlyState
  val quickFilterName by quickFilterState
  val quickFilter =
    remember(quickFilterName) { LibraryQuickFilter.fromPref(quickFilterName) }
  var searchExpanded by rememberSaveable { mutableStateOf(false) }
  var searchQuery by rememberSaveable { mutableStateOf("") }

  val hasActiveFilters = quickFilter != LibraryQuickFilter.ALL || (selectedSection == 0 && showUnmatchedOnly)
  fun clearFilters() {
    framePrefs.libraryQuickFilter.set(LibraryQuickFilter.ALL.name)
    // It has no effect on TV shows, so clearing there must not change the Movies view.
    if (selectedSection == 0) framePrefs.libraryUnmatchedOnly.set(false)
  }

  val loadedLibrary by remember(libraryDao, watchHistoryDao, framePrefs) {
    val indexes =
      combine(
        libraryDao.observeAvailableMedia(),
        libraryDao.observeAllSeries(),
        watchHistoryDao.observeHistory(),
      ) { media, allSeries, allHistory ->
        val seriesMap = allSeries.associateBy { it.tmdbId }
        val uriMap = allHistory.associateBy { it.documentUri }
        val keyMap = allHistory.associateBy { it.mediaKey }
        LibraryCombinedState(
          seriesById = seriesMap,
          history = allHistory,
          progressByUri = uriMap,
          progressByKey = keyMap,
        ) to LibraryIndex(media, seriesMap, uriMap, keyMap)
      }
    val queries =
      snapshotFlow {
        LibraryQuery(
          sortSpec = LibrarySortSpec(LibrarySortCriterion.fromPref(sortCriterionState.value), sortAscendingState.value),
          showUnmatchedOnly = unmatchedOnlyState.value,
          hideWatchedMovies = hideWatchedMoviesState.value,
          quickFilter = LibraryQuickFilter.fromPref(quickFilterState.value),
          searchQuery = searchQuery,
        )
      }.distinctUntilChanged()
    // Conflated: while one result is being prepared, only the newest query waits.
    combine(indexes, queries, ::Pair)
      .conflate()
      .map { (loaded, query) ->
        val (state, index) = loaded
        state.copy(
          query = query,
          content = index.content(query),
          filteredHistory = filterHistoryEntries(state.history, query.searchQuery),
        )
      }.distinctUntilChanged()
      .flowOn(Dispatchers.Default)
  }.collectAsState(initial = null)
  val libraryBundle = loadedLibrary ?: remember { LibraryCombinedState() }
  // Until both have loaded nothing is known about the library, so no "empty" message may show.
  val libraryLoaded = loadedLibrary != null && loadedFolders != null
  val content = libraryBundle.content
  val seriesById = libraryBundle.seriesById
  val history = libraryBundle.history
  val filteredHistory = libraryBundle.filteredHistory
  val progressByUri = libraryBundle.progressByUri
  val progressByKey = libraryBundle.progressByKey

  val sync = koinInject<FramePlaybackSync>()
  val resumableMovies by remember(libraryManager) { libraryManager.observeResumableMovies() }.collectAsState(initial = emptyList())
  val snack = remember { SnackbarHostState() }
  var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
  var confirmClear by rememberSaveable { mutableStateOf(false) }
  var showSortSheet by rememberSaveable { mutableStateOf(false) }
  var showManageSheet by rememberSaveable { mutableStateOf(false) }
  var resumeChooserExpanded by rememberSaveable { mutableStateOf(false) }
  var pendingDeleteConfirm by remember { mutableStateOf<LibraryMediaEntity?>(null) }
  var pendingDeleteAuth by remember { mutableStateOf<DeleteMovieResult.NeedsAuthorization?>(null) }
  var isDeletingMovie by remember { mutableStateOf(false) }
  val selecting = selectedSection == 2 && selected.isNotEmpty()
  val libraryDensity = LocalDensity.current
  val imeInsets = WindowInsets.ime
  val isImeClosed by remember(libraryDensity, imeInsets) { derivedStateOf { imeInsets.getBottom(libraryDensity) == 0 } }
  val showResume = !selecting && resumableMovies.isNotEmpty() && isImeClosed

  val isPageActive = LocalNavigationPageActive.current
  val moviesGridState = rememberLazyGridState()
  val showsGridState = rememberLazyGridState()
  val moviesListState = rememberLazyListState()
  val showsListState = rememberLazyListState()
  val historyListState = rememberLazyListState()
  val activeCanScrollBackward =
    when (selectedSection) {
      0 -> if (viewMode == LibraryViewMode.GRID) moviesGridState.canScrollBackward else moviesListState.canScrollBackward
      1 -> if (viewMode == LibraryViewMode.GRID) showsGridState.canScrollBackward else showsListState.canScrollBackward
      else -> historyListState.canScrollBackward
    }
  val fabScrollState =
    rememberScrollAwareFabState(
      resetKey = selectedSection,
      canScrollBackward = activeCanScrollBackward,
    )

  fun dismissResumeChooser(withHaptic: Boolean = true) {
    if (!resumeChooserExpanded) return
    if (withHaptic) haptics.tick()
    resumeChooserExpanded = false
  }

  LaunchedEffect(resumableMovies.size, selecting, selectedSection, isPageActive) {
    if (resumableMovies.size <= 1 || selecting || !isPageActive) {
      resumeChooserExpanded = false
    }
  }

  val listCanScroll = {
    when (selectedSection) {
      0 -> if (viewMode == LibraryViewMode.GRID) moviesGridState.canScroll() else moviesListState.canScroll()
      1 -> if (viewMode == LibraryViewMode.GRID) showsGridState.canScroll() else showsListState.canScroll()
      else -> historyListState.canScroll()
    }
  }
  val currentListCanScroll by rememberUpdatedState(listCanScroll)
  val header = remember { CollapsingHeaderState { currentListCanScroll() } }
  val headerConnection = remember(header, reduceMotion) { header.nestedScrollConnection(animate = !reduceMotion) }
  val sectionIsEmpty =
    when (selectedSection) {
      0 -> content.movies.isEmpty()
      1 -> content.shows.isEmpty()
      else -> filteredHistory.isEmpty()
    }
  LaunchedEffect(selectedSection, viewMode, sectionIsEmpty) { header.expand() }

  // Show new results from the top. This runs before they are laid out; otherwise the lists would
  // first follow the previously visible item to its new place.
  val shownQuery = remember { mutableStateOf<LibraryQuery?>(null) }
  SideEffect {
    val query = loadedLibrary?.query ?: return@SideEffect
    val previous = shownQuery.value
    if (previous == query) return@SideEffect
    shownQuery.value = query
    if (previous == null) return@SideEffect
    moviesGridState.requestScrollToItem(0)
    moviesListState.requestScrollToItem(0)
    showsGridState.requestScrollToItem(0)
    showsListState.requestScrollToItem(0)
    if (previous.searchQuery != query.searchQuery) historyListState.requestScrollToItem(0)
    header.expand()
  }

  // A search must not leave entries selected that can no longer be seen, or "Delete selected" would
  // remove them too.
  LaunchedEffect(libraryLoaded, filteredHistory) {
    if (!libraryLoaded || selected.isEmpty()) return@LaunchedEffect
    val visible = filteredHistory.mapTo(HashSet()) { it.mediaKey }
    selected = selected.filter { it in visible }
  }

  val listBottom = bottomContentPadding + if (showResume) 84.dp else 18.dp
  NavigationBackHandler(resumeChooserExpanded) { dismissResumeChooser(withHaptic = true) }
  NavigationBackHandler(selecting) { selected = emptyList() }
  NavigationBackHandler(searchExpanded) {
    searchQuery = ""
    searchExpanded = false
  }

  fun toggle(key: String) {
    selected = if (key in selected) selected - key else selected + key
  }

  fun remove(keys: Set<String>?) {
    scope.launch {
      try {
        val undo = sync.remove(keys)
        selected = emptyList()
        if (undo != null && snack.showSnackbar(
            "Removed from history",
            "Undo",
            withDismissAction = true,
            duration = androidx.compose.material3.SnackbarDuration.Long,
          ) == SnackbarResult.ActionPerformed
        ) {
          if (!sync.undo(undo)) snack.showSnackbar("Playback history changed since removal")
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        snack.showSnackbar("Couldn’t finish updating playback history")
      }
    }
  }

  if (confirmClear) {
    AlertDialog(
      onDismissRequest = { confirmClear = false },
      title = { Text("Clear playback history?") },
      text = { Text("This resets playback history, watched status and saved positions. Your media files, library entries and source folders are kept.") },
      confirmButton = { TextButton(onClick = { confirmClear = false; remove(null) }) { Text("Clear history") } },
      dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
    )
  }

  val addFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        scope.launch {
          libraryManager.addSelectedFolder(uri).onSuccess { libraryManager.scanAllFolders() }
        }
      }
    }

  val openFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) libraryManager.launchPickedVideo(context, uri)
    }

  val mediaStoreDeleteLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      val auth = pendingDeleteAuth
      pendingDeleteAuth = null
      if (auth == null) return@rememberLauncherForActivityResult
      scope.launch {
        isDeletingMovie = true
        try {
          if (result.resultCode == Activity.RESULT_OK) {
            when (val completed = libraryManager.completeAuthorizedMovieDeletion(auth.mediaId)) {
              is DeleteMovieResult.Deleted -> snack.showSnackbar("Deleted \"${auth.title}\" from device")
              is DeleteMovieResult.Failed -> snack.showSnackbar(completed.message)
              is DeleteMovieResult.NeedsAuthorization -> snack.showSnackbar("Could not complete deleting \"${auth.title}\"")
            }
          } else {
            snack.showSnackbar("Deletion canceled")
          }
        } finally {
          isDeletingMovie = false
        }
      }
    }

  val folderWriteAuthLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val auth = pendingDeleteAuth
      pendingDeleteAuth = null
      if (auth == null) return@rememberLauncherForActivityResult
      if (uri == null) {
        scope.launch { snack.showSnackbar("Deletion canceled") }
        return@rememberLauncherForActivityResult
      }
      scope.launch {
        isDeletingMovie = true
        try {
          val upgraded =
            libraryManager.upgradeFolderWritePermission(auth.folderTreeUri, uri).getOrDefault(false)
          if (!upgraded) {
            val folderHint = auth.folderDisplayName?.let { "\"$it\"" } ?: "the movie's source folder"
            snack.showSnackbar("Select $folderHint to allow deleting \"${auth.title}\"")
            return@launch
          }
          when (val retried = libraryManager.deleteMovieFromDevice(auth.mediaId)) {
            is DeleteMovieResult.Deleted -> snack.showSnackbar("Deleted \"${auth.title}\" from device")
            is DeleteMovieResult.Failed -> snack.showSnackbar(retried.message)
            is DeleteMovieResult.NeedsAuthorization -> {
              if (retried.mediaStoreIntentSender != null) {
                pendingDeleteAuth = retried
                mediaStoreDeleteLauncher.launch(IntentSenderRequest.Builder(retried.mediaStoreIntentSender).build())
              } else {
                snack.showSnackbar("Storage denied deleting \"${auth.title}\"")
              }
            }
          }
        } finally {
          isDeletingMovie = false
        }
      }
    }

  fun performMovieDelete(movie: LibraryMediaEntity) {
    if (isDeletingMovie) return
    scope.launch {
      isDeletingMovie = true
      try {
        when (val outcome = libraryManager.deleteMovieFromDevice(movie.id)) {
          is DeleteMovieResult.Deleted -> snack.showSnackbar("Deleted \"${movie.title}\" from device")
          is DeleteMovieResult.Failed -> snack.showSnackbar(outcome.message)
          is DeleteMovieResult.NeedsAuthorization -> {
            pendingDeleteAuth = outcome
            when {
              outcome.mediaStoreIntentSender != null -> {
                mediaStoreDeleteLauncher.launch(
                  IntentSenderRequest.Builder(outcome.mediaStoreIntentSender).build(),
                )
              }
              outcome.folderTreeUri != null -> {
                folderWriteAuthLauncher.launch(outcome.folderTreeUri)
              }
              else -> {
                pendingDeleteAuth = null
                snack.showSnackbar("Write permission is required to delete \"${movie.title}\"")
              }
            }
          }
        }
      } finally {
        isDeletingMovie = false
      }
    }
  }

  pendingDeleteConfirm?.let { target ->
    FrameDialog(
      onDismissRequest = { pendingDeleteConfirm = null },
      title = "Delete \"${target.title}\" from device?",
      subtitle = "This permanently deletes the video file from your device storage. Subtitles, other files, and your watch history are kept.",
      confirmLabel = "Delete",
      dismissLabel = "Cancel",
      confirmDestructive = true,
      onConfirm = {
        pendingDeleteConfirm = null
        performMovieDelete(target)
      },
    )
  }

  val filteredMovies = content.movies
  val groupedShows = content.shows

  // Pre-warm upcoming poster artwork ahead of scroll so large libraries stay smooth and flicker-free.
  LaunchedEffect(selectedSection, viewMode, filteredMovies, groupedShows, seriesById, offlineOnly) {
    if (selectedSection == 0 && filteredMovies.isNotEmpty()) {
      val stateFlow =
        if (viewMode == LibraryViewMode.GRID) {
          snapshotFlow { moviesGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
        } else {
          snapshotFlow { moviesListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
        }
      stateFlow.distinctUntilChanged().collect { lastVisible ->
        val start = (lastVisible + 1).coerceAtMost(filteredMovies.size)
        val end = (start + 6).coerceAtMost(filteredMovies.size)
        if (start < end) {
          val urls =
            filteredMovies.subList(start, end).mapNotNull { movie ->
              FrameTmdbClient.posterUrl(movie.posterPath)
            }
          FrameImageCache.prefetch(context, httpClient, urls, offlineOnly = offlineOnly, maxDimensionPx = 640)
        }
      }
    } else if (selectedSection == 1 && groupedShows.isNotEmpty()) {
      val stateFlow =
        if (viewMode == LibraryViewMode.GRID) {
          snapshotFlow { showsGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
        } else {
          snapshotFlow { showsListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
        }
      stateFlow.distinctUntilChanged().collect { lastVisible ->
        val start = (lastVisible + 1).coerceAtMost(groupedShows.size)
        val end = (start + 6).coerceAtMost(groupedShows.size)
        if (start < end) {
          val urls =
            groupedShows.subList(start, end).mapNotNull { (_, head, _) ->
              val path = seriesById[head.seriesTmdbId]?.posterPath ?: head.posterPath
              FrameTmdbClient.posterUrl(path)
            }
          FrameImageCache.prefetch(context, httpClient, urls, offlineOnly = offlineOnly, maxDimensionPx = 640)
        }
      }
    }
  }

  val statusTopPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)

  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = bottomContentPadding)) },
  ) { padding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(padding)
          .nestedScroll(fabScrollState.nestedScrollConnection)
          .nestedScroll(headerConnection),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .windowInsetsPadding(statusTopPadding),
      ) {
        // Section tabs, search and management slide away while scrolling down; the rows below stay.
        Row(
          modifier = Modifier.fillMaxWidth().collapsingHeader(header).padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val libraryTabs = remember { listOf(0 to "Movies", 1 to "TV Shows", 2 to "History") }
          FrameSegmentedTabsRow(
            items = libraryTabs,
            selectedIndex = selectedSection.coerceIn(0, libraryTabs.lastIndex),
            labelSelector = { it.second },
            onSelect = { _, (sectionIndex, _) ->
              if (selectedSection != sectionIndex) {
                haptics.tick()
                selected = emptyList()
                onSectionSelected(sectionIndex)
              }
            },
            modifier = Modifier.weight(1f),
          )

          // Compact circular Library Search toggle button
          val searchActive = searchExpanded || searchQuery.isNotBlank()
          val searchInteraction = remember { MutableInteractionSource() }
          Box(
            modifier =
              Modifier
                .size(44.dp)
                .appPressFeedback(searchInteraction, enabled = true, pressedScale = 0.92f, reduceMotion = reduceMotion),
            contentAlignment = Alignment.Center,
          ) {
            FrameAdaptiveGlassSurface(
              shape = CircleShape,
              containerColor =
                if (searchActive) {
                  MaterialTheme.colorScheme.primaryContainer
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHigh
                },
              modifier =
                Modifier
                  .size(40.dp)
                  .clickable(
                    interactionSource = searchInteraction,
                    indication = null,
                    onClick = {
                      haptics.tick()
                      if (searchActive) {
                        searchQuery = ""
                        searchExpanded = false
                      } else {
                        searchExpanded = true
                      }
                    },
                  ),
            ) {
              Icon(
                imageVector = if (searchActive) Icons.RoundedFilled.Close else Icons.RoundedFilled.Search,
                contentDescription = if (searchActive) "Close library search" else "Search library",
                tint =
                  if (searchActive) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                modifier = Modifier.size(19.dp),
              )
            }
          }

          // Compact circular Library Management button
          val manageBadgeActive = (selectedSection == 0 && (showUnmatchedOnly || hideWatchedMovies)) || hasActiveFilters
          val manageInteraction = remember { MutableInteractionSource() }
          Box(
            modifier =
              Modifier
                .size(44.dp)
                .appPressFeedback(manageInteraction, enabled = true, pressedScale = 0.92f, reduceMotion = reduceMotion),
            contentAlignment = Alignment.Center,
          ) {
            FrameAdaptiveGlassSurface(
              shape = CircleShape,
              containerColor =
                if (manageBadgeActive) {
                  MaterialTheme.colorScheme.primaryContainer
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHigh
                },
              modifier =
                Modifier
                  .size(40.dp)
                  .clickable(
                    interactionSource = manageInteraction,
                    indication = null,
                    onClick = {
                      haptics.tick()
                      showManageSheet = true
                    },
                  ),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Tune,
                contentDescription = "Manage library",
                tint =
                  if (manageBadgeActive) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                modifier = Modifier.size(20.dp),
              )
            }
            if (manageBadgeActive) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
              )
            }
          }
        }

        if (scanning) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
          )
        }

        // Collapsible inline Library search field (preserves sorting, Hide Watched, and filters independently)
        AnimatedVisibility(
          visible = searchExpanded || searchQuery.isNotBlank(),
          enter = if (reduceMotion) fadeIn(tween(0)) else fadeIn(tween(140)),
          exit = if (reduceMotion) fadeOut(tween(0)) else fadeOut(tween(110)),
        ) {
          FrameSearchField(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder =
              when (selectedSection) {
                0 -> "Search movies…"
                1 -> "Search TV shows…"
                else -> "Search watch history…"
              },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }

        // Compact Quick Filters + Hide Watched (Movies only) row
        if (selectedSection == 0 || selectedSection == 1) {
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            items(LibraryQuickFilter.entries, key = { it.name }) { filter ->
              val isSelected = quickFilter == filter
              LibraryFilterChip(
                label = filter.label,
                selected = isSelected,
                onClick = {
                  haptics.tick()
                  framePrefs.libraryQuickFilter.set(filter.name)
                },
              )
            }
            if (selectedSection == 0) {
              item(key = "hide_watched_movies") {
                LibraryFilterChip(
                  label = "Hide Watched",
                  selected = hideWatchedMovies,
                  leadingIcon = if (hideWatchedMovies) Icons.RoundedFilled.VisibilityOff else Icons.RoundedFilled.Visibility,
                  onClick = {
                    haptics.tick()
                    framePrefs.libraryHideWatchedMovies.set(!hideWatchedMovies)
                  },
                )
              }
            }
          }
        }

        // Compact secondary control row (count + Clear Filters + sort + direction + Grid/List toggle)
        if (selectedSection == 0 || selectedSection == 1) {
          val activeCriteria =
            if (selectedSection == 0) content.availableMovieCriteria else content.availableShowCriteria
          val effectiveCriterion =
            if (sortCriterion in activeCriteria) sortCriterion else LibrarySortCriterion.ADDED_DATE
          val itemCountLabel =
            if (selectedSection == 0) {
              val n = filteredMovies.size
              "$n ${if (n == 1) "movie" else "movies"}"
            } else {
              val n = groupedShows.size
              "$n ${if (n == 1) "show" else "shows"}"
            }
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              Text(
                text = itemCountLabel,
                style = MaterialTheme.typography.labelMedium,
                color = frameColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (hasActiveFilters) {
                Surface(
                  onClick = {
                    haptics.tick()
                    clearFilters()
                  },
                  shape = CircleShape,
                  color = frameColors.accentContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "Clear filters",
                      style = MaterialTheme.typography.labelSmall,
                      color = frameColors.onAccentContainer,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                    )
                    Icon(
                      imageVector = Icons.RoundedFilled.Close,
                      contentDescription = "Clear filters",
                      tint = frameColors.onAccentContainer,
                      modifier = Modifier.size(13.dp),
                    )
                  }
                }
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              // Sort criterion pill
              Surface(
                onClick = {
                  haptics.tick()
                  showSortSheet = true
                },
                shape = CircleShape,
                color = frameColors.surfacePanel,
                border = BorderStroke(1.dp, frameColors.borderSubtle),
              ) {
                Row(
                  modifier = Modifier.heightIn(min = 32.dp).padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.SwapVert,
                    contentDescription = "Sort library",
                    tint = frameColors.accent,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = effectiveCriterion.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = frameColors.textPrimary,
                    maxLines = 1,
                  )
                }
              }

              // Sort direction toggle button
              Surface(
                onClick = {
                  haptics.tick()
                  framePrefs.librarySortAscending.set(!sortAscending)
                },
                shape = CircleShape,
                color = frameColors.surfacePanel,
                border = BorderStroke(1.dp, frameColors.borderSubtle),
              ) {
                Box(
                  modifier = Modifier.size(32.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = if (sortAscending) Icons.RoundedFilled.KeyboardArrowUp else Icons.RoundedFilled.KeyboardArrowDown,
                    contentDescription = if (sortAscending) "Sort ascending, tap to reverse" else "Sort descending, tap to reverse",
                    tint = frameColors.textPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }

              // Grid / List presentation toggle
              Surface(
                onClick = {
                  haptics.tick()
                  val next = if (viewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID
                  framePrefs.libraryViewMode.set(next.name)
                },
                shape = CircleShape,
                color = frameColors.surfacePanel,
                border = BorderStroke(1.dp, frameColors.borderSubtle),
              ) {
                Box(
                  modifier = Modifier.size(32.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = if (viewMode == LibraryViewMode.GRID) Icons.RoundedFilled.ViewList else Icons.RoundedFilled.GridView,
                    contentDescription = if (viewMode == LibraryViewMode.GRID) "Switch to list view" else "Switch to grid view",
                    tint = frameColors.textPrimary,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
        }

        when (selectedSection) {
          // 0: Local Movies
          0 -> {
            if (!libraryLoaded) {
              Spacer(Modifier.fillMaxSize())
            } else if (filteredMovies.isEmpty()) {
              val trimmedSearch = searchQuery.trim()
              when {
                folders.isEmpty() && content.totalMoviesCount == 0 ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.FolderOpen,
                    title = "Your library is empty",
                    message = "Add a folder with your local movies to start building your library.",
                    primaryActionLabel = "Select Media Folder",
                    onPrimaryAction = { addFolderLauncher.launch(null) },
                    secondaryActionLabel = "Open Single Video",
                    onSecondaryAction = { openFileLauncher.launch(arrayOf("video/*")) },
                  )
                content.totalMoviesCount == 0 ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.Movie,
                    title = "No movies found",
                    message = "No movie files were found in your selected folders. Add another folder or open a video directly.",
                    primaryActionLabel = "Select Media Folder",
                    onPrimaryAction = { addFolderLauncher.launch(null) },
                    secondaryActionLabel = "Open Single Video",
                    onSecondaryAction = { openFileLauncher.launch(arrayOf("video/*")) },
                  )
                content.hiddenWatchedMatches > 0 -> {
                  val hidden = content.hiddenWatchedMatches
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.VisibilityOff,
                    title = if (hidden == 1) "1 watched movie is hidden" else "$hidden watched movies are hidden",
                    message =
                      if (trimmedSearch.isEmpty() && !hasActiveFilters) {
                        "You have watched every movie in your library, and Hide Watched is on."
                      } else {
                        "Everything that matches is already watched, and Hide Watched is on."
                      },
                    primaryActionLabel = "Show watched movies",
                    onPrimaryAction = { framePrefs.libraryHideWatchedMovies.set(false) },
                    secondaryActionLabel = if (trimmedSearch.isNotEmpty()) "Clear search" else null,
                    onSecondaryAction = if (trimmedSearch.isNotEmpty()) ({ searchQuery = "" }) else null,
                  )
                }
                trimmedSearch.isNotEmpty() ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.Search,
                    title = "No matching movies",
                    message =
                      if (hasActiveFilters) {
                        "No movies match \"$trimmedSearch\" with your active filters."
                      } else {
                        "No movies in your library match \"$trimmedSearch\"."
                      },
                    primaryActionLabel = "Clear search",
                    onPrimaryAction = { searchQuery = "" },
                    secondaryActionLabel = if (hasActiveFilters) "Clear filters" else null,
                    onSecondaryAction = if (hasActiveFilters) ({ clearFilters() }) else null,
                  )
                quickFilter == LibraryQuickFilter.CONTINUE_WATCHING ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.PlayArrow,
                    title = "Nothing to continue",
                    message = "Movies you start watching will appear here so you can pick up right where you left off.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                quickFilter == LibraryQuickFilter.UNWATCHED ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.CheckCircle,
                    title = "No unwatched movies",
                    message = "You have finished watching every movie in your library.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                quickFilter == LibraryQuickFilter.RECENTLY_ADDED ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.AccessTime,
                    title = "No recently added movies",
                    message = "Movies added to your library in the last 30 days will appear here.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                showUnmatchedOnly ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.CheckCircle,
                    title = "All movies are matched",
                    message = "Every indexed movie in your library has a metadata match.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                else ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.Tune,
                    title = "No movies match",
                    message = "Try adjusting or clearing your active filters.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
              }
            } else if (viewMode == LibraryViewMode.GRID) {
              LazyVerticalGrid(
                state = moviesGridState,
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(filteredMovies, key = { it.id }, contentType = { "movie_grid" }) { movie ->
                  val entry = progressByUri[movie.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(movie)]
                  FrameLocalPosterCard(
                    media = movie,
                    progress = entry?.posterProgress(),
                    watched = entry?.watched == true,
                    sharedElementKey = "poster-movie-${movie.tmdbId?.takeIf { it > 0 } ?: movie.id}",
                    onClick = { backStack.navigateTo(movie.detailsScreen()) },
                    onHideFromLibrary = {
                      scope.launch {
                        if (libraryManager.hideMovie(movie.id)) {
                          val action =
                            snack.showSnackbar(
                              message = "Hidden \"${movie.title}\" from Library",
                              actionLabel = "Undo",
                              withDismissAction = true,
                              duration = androidx.compose.material3.SnackbarDuration.Long,
                            )
                          if (action == SnackbarResult.ActionPerformed) {
                            libraryManager.unhideMovie(movie.id)
                          }
                        }
                      }
                    },
                    onDeleteFromDevice = {
                      if (!isDeletingMovie) pendingDeleteConfirm = movie
                    },
                  )
                }
              }
            } else {
              LazyColumn(
                state = moviesListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(filteredMovies, key = { it.id }, contentType = { "movie_list" }) { movie ->
                  val entry = progressByUri[movie.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(movie)]
                  LibraryMovieListRow(
                    movie = movie,
                    progressEntry = entry,
                    reduceMotion = reduceMotion,
                    onClick = { backStack.navigateTo(movie.detailsScreen()) },
                    onPlay = { scope.launch { libraryManager.launchPlayback(context, movie) } },
                    onMarkWatched = { scope.launch { libraryManager.markWatched(movie) } },
                    onHideFromLibrary = {
                      scope.launch {
                        if (libraryManager.hideMovie(movie.id)) {
                          val action =
                            snack.showSnackbar(
                              message = "Hidden \"${movie.title}\" from Library",
                              actionLabel = "Undo",
                              withDismissAction = true,
                              duration = androidx.compose.material3.SnackbarDuration.Long,
                            )
                          if (action == SnackbarResult.ActionPerformed) {
                            libraryManager.unhideMovie(movie.id)
                          }
                        }
                      }
                    },
                    onDeleteFromDevice = {
                      if (!isDeletingMovie) pendingDeleteConfirm = movie
                    },
                  )
                }
              }
            }
          }

          // 1: Local TV Shows
          1 -> {
            if (!libraryLoaded) {
              Spacer(Modifier.fillMaxSize())
            } else if (groupedShows.isEmpty()) {
              val trimmedSearch = searchQuery.trim()
              when {
                folders.isEmpty() && content.totalShowsCount == 0 ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.FolderOpen,
                    title = "No media folders added",
                    message = "Add a folder with TV episodes using S01E01 or Season folder naming.",
                    primaryActionLabel = "Select Media Folder",
                    onPrimaryAction = { addFolderLauncher.launch(null) },
                  )
                content.totalShowsCount == 0 ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.Tv,
                    title = "No TV series indexed",
                    message = "Place episodes using standard S01E01 or Season folder naming inside your selected media folder.",
                    primaryActionLabel = "Select Media Folder",
                    onPrimaryAction = { addFolderLauncher.launch(null) },
                  )
                trimmedSearch.isNotEmpty() ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.Search,
                    title = "No matching TV shows",
                    message =
                      if (hasActiveFilters) {
                        "No TV shows match \"$trimmedSearch\" with your active filters."
                      } else {
                        "No TV shows in your library match \"$trimmedSearch\"."
                      },
                    primaryActionLabel = "Clear search",
                    onPrimaryAction = { searchQuery = "" },
                    secondaryActionLabel = if (hasActiveFilters) "Clear filters" else null,
                    onSecondaryAction = if (hasActiveFilters) ({ clearFilters() }) else null,
                  )
                quickFilter == LibraryQuickFilter.CONTINUE_WATCHING ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.PlayArrow,
                    title = "Nothing to continue",
                    message = "Episodes you start watching will appear here so you can resume right away.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                quickFilter == LibraryQuickFilter.UNWATCHED ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.CheckCircle,
                    title = "No unwatched TV shows",
                    message = "Every episode across your indexed TV shows is marked as watched.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                quickFilter == LibraryQuickFilter.RECENTLY_ADDED ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.AccessTime,
                    title = "No recently added shows",
                    message = "TV shows with episodes added in the last 30 days will appear here.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
                else ->
                  FrameEmptyState(
                    icon = Icons.RoundedFilled.Tune,
                    title = "No TV shows match",
                    message = "Try adjusting or clearing your active filters.",
                    primaryActionLabel = "Clear filters",
                    onPrimaryAction = ::clearFilters,
                  )
              }
            } else if (viewMode == LibraryViewMode.GRID) {
              LazyVerticalGrid(
                state = showsGridState,
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(groupedShows, key = { it.first }, contentType = { "show_grid" }) { (key, head, eps) ->
                  val seasonCount = eps.mapNotNull { it.seasonNumber }.distinct().size.coerceAtLeast(1)
                  val allWatched =
                    eps.isNotEmpty() &&
                      eps.all { (progressByUri[it.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(it)])?.watched == true }
                  FrameLocalPosterCard(
                    media = head,
                    progress = eps.firstNotNullOfOrNull { (progressByUri[it.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(it)])?.posterProgress() },
                    watched = allWatched,
                    title = seriesById[head.seriesTmdbId]?.title ?: head.title,
                    subtitle = "$seasonCount ${if (seasonCount == 1) "season" else "seasons"} · ${eps.size} ep",
                    posterPath = seriesById[head.seriesTmdbId]?.posterPath ?: head.posterPath,
                    onClick = {
                      backStack.navigateTo(
                        FrameSeriesDetailScreen(
                          seriesTmdbId = head.seriesTmdbId,
                          localSeriesTitle = head.title,
                          localSeriesKey = key,
                        ),
                      )
                    },
                  )
                }
              }
            } else {
              LazyColumn(
                state = showsListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(groupedShows, key = { it.first }, contentType = { "show_list" }) { (key, head, eps) ->
                  val seriesEntity = seriesById[head.seriesTmdbId]
                  val watchedEps =
                    eps.count { (progressByUri[it.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(it)])?.watched == true }
                  val activeProgress =
                    eps.firstNotNullOfOrNull { (progressByUri[it.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(it)])?.posterProgress() }
                  LibraryShowListRow(
                    head = head,
                    series = seriesEntity,
                    episodes = eps,
                    watchedEpisodeCount = watchedEps,
                    activeEpisodeProgress = activeProgress,
                    reduceMotion = reduceMotion,
                    onClick = {
                      backStack.navigateTo(
                        FrameSeriesDetailScreen(
                          seriesTmdbId = head.seriesTmdbId,
                          localSeriesTitle = head.title,
                          localSeriesKey = key,
                        ),
                      )
                    },
                  )
                }
              }
            }
          }

          // 2: History
          2 -> {
            if (!libraryLoaded) {
              Spacer(Modifier.fillMaxSize())
            } else if (history.isEmpty()) {
              FrameEmptyState(
                icon = Icons.RoundedFilled.History,
                title = "No watch history yet",
                message = "Your movies and episodes will appear here with saved progress after playback.",
              )
            } else if (filteredHistory.isEmpty()) {
              FrameEmptyState(
                icon = Icons.RoundedFilled.Search,
                title = "No matching history",
                message = "No watch history entries match \"${searchQuery.trim()}\".",
                primaryActionLabel = "Clear search",
                onPrimaryAction = { searchQuery = "" },
              )
            } else {
              Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (selecting) {
                  Text("${selected.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                  TextButton(onClick = { selected = filteredHistory.map { it.mediaKey } }) { Text("Select all") }
                  IconButton(onClick = { remove(selected.toSet()) }) { Icon(Icons.RoundedFilled.Delete, "Delete selected") }
                  IconButton(onClick = { selected = emptyList() }) { Icon(Icons.RoundedFilled.Close, "Cancel selection") }
                } else {
                  Text(
                    "${filteredHistory.size} ${if (filteredHistory.size == 1) "entry" else "entries"}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  TextButton(onClick = { confirmClear = true }) { Text("Clear history") }
                }
              }
              LazyColumn(
                state = historyListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(filteredHistory, key = { it.mediaKey }) { entry ->
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (entry.mediaKey in selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                          onLongClickLabel = "Select entry",
                          onLongClick = { toggle(entry.mediaKey) },
                          onClick = { if (selecting) toggle(entry.mediaKey) else scope.launch { libraryManager.launchHistory(context, entry) } },
                        ),
                  ) {
                    Row(
                      modifier = Modifier.padding(10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      FrameAsyncImage(
                        url = FrameTmdbClient.posterUrl(entry.posterPath, "w154"),
                        localUri = entry.documentUri,
                        contentDescription = entry.title,
                        maxDimensionPx = 256,
                        modifier = Modifier.width(44.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                          if (entry.watched) "Watched" else entry.subtitle.ifBlank { "In progress" },
                          style = MaterialTheme.typography.bodySmall,
                          color =
                            if (entry.watched) {
                              LocalMediaStatusColors.current?.watched ?: MaterialTheme.colorScheme.primary
                            } else {
                              LocalMediaStatusColors.current?.inProgress ?: MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                      }
                      if (selecting) {
                        Checkbox(entry.mediaKey in selected, onCheckedChange = null)
                      } else {
                        Box {
                          var menu by remember { mutableStateOf(false) }
                          IconButton(onClick = { menu = true }) { Icon(Icons.RoundedFilled.MoreVert, "Actions for ${entry.title}") }
                          DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                              text = { Text(if (entry.watched) "Mark unwatched" else "Mark watched") },
                              onClick = { menu = false; scope.launch { libraryManager.setWatched(entry, !entry.watched) } },
                            )
                            DropdownMenuItem(text = { Text("Select") }, onClick = { menu = false; toggle(entry.mediaKey) })
                            DropdownMenuItem(text = { Text("Remove from history") }, onClick = { menu = false; remove(setOf(entry.mediaKey)) })
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Unified reversible morphing Smart Resume control & synchronized scrim
      FrameSmartResumeOverlay(
        visible = showResume,
        candidates = resumableMovies,
        expanded = resumeChooserExpanded,
        buttonExtended = fabScrollState.extended,
        onResumeButtonClick = {
          if (resumableMovies.size == 1) {
            haptics.confirm()
            scope.launch { libraryManager.resumeMovie(context, resumableMovies.first()) }
          } else if (resumableMovies.size > 1) {
            haptics.tick()
            resumeChooserExpanded = true
          }
        },
        onDismissMenu = { dismissResumeChooser(withHaptic = true) },
        onSelectCandidate = { candidate ->
          haptics.confirm()
          resumeChooserExpanded = false
          scope.launch { libraryManager.resumeMovie(context, candidate) }
        },
      )
    }
  }

  if (showManageSheet) {
    ModalBottomSheet(
      onDismissRequest = { showManageSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = frameColors.surfaceSecondary,
      contentColor = frameColors.textPrimary,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Library management",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(bottom = 4.dp),
        )
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            LibrarySheetActionRow(
              icon = Icons.RoundedFilled.CreateNewFolder,
              title = "Manage source folders",
              subtitle =
                if (folders.isEmpty()) {
                  "Add folders where your movies and shows live"
                } else {
                  "${folders.size} ${if (folders.size == 1) "folder" else "folders"} configured"
                },
              onClick = {
                showManageSheet = false
                backStack.navigateTo(FrameSourceFoldersScreen)
              },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            LibrarySheetActionRow(
              icon = Icons.RoundedFilled.Refresh,
              title = if (scanning) "Scanning library…" else "Refresh & rescan library",
              subtitle = "Detect added, moved or renamed video files and retry unmatched titles",
              onClick = {
                showManageSheet = false
                scope.launch { libraryManager.scanAllFolders(forceRematchUnmatched = true) }
              },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            LibrarySheetActionRow(
              icon = Icons.RoundedFilled.VideoLibrary,
              title = "Open single video",
              subtitle = "Play any video file directly without adding its folder",
              onClick = {
                showManageSheet = false
                openFileLauncher.launch(arrayOf("video/*"))
              },
            )
          }
        }

        if (selectedSection == 0) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .toggleable(
                      value = hideWatchedMovies,
                      role = Role.Switch,
                      onValueChange = { framePrefs.libraryHideWatchedMovies.set(it) },
                    ).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Hide Watched", style = MaterialTheme.typography.bodyLarge)
                  Text(
                    "Hide fully watched movies from Library. TV shows and watch history are unaffected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                FrameSwitch(checked = hideWatchedMovies, onCheckedChange = null)
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .toggleable(
                      value = showUnmatchedOnly,
                      role = Role.Switch,
                      onValueChange = { framePrefs.libraryUnmatchedOnly.set(it) },
                    ).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Show unmatched only", style = MaterialTheme.typography.bodyLarge)
                  Text(
                    "Filter to local movies waiting for a TMDB metadata match",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                FrameSwitch(checked = showUnmatchedOnly, onCheckedChange = null)
              }
              if (hasActiveFilters) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                TextButton(
                  onClick = {
                    clearFilters()
                    showManageSheet = false
                  },
                  modifier = Modifier.align(Alignment.End).padding(horizontal = 8.dp),
                ) {
                  Text("Clear filters")
                }
              }
            }
          }
        } else if (selectedSection == 1 && hasActiveFilters) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Active filter: ${quickFilter.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              TextButton(
                onClick = {
                  clearFilters()
                  showManageSheet = false
                },
              ) {
                Text("Clear filters")
              }
            }
          }
        }
      }
    }
  }

  if (showSortSheet) {
    val criteria =
      if (selectedSection == 0) content.availableMovieCriteria else content.availableShowCriteria
    val activeCriterion = if (sortCriterion in criteria) sortCriterion else LibrarySortCriterion.ADDED_DATE
    ModalBottomSheet(
      onDismissRequest = { showSortSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = frameColors.surfaceSecondary,
      contentColor = frameColors.textPrimary,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Sort by",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
          )
          Surface(
            onClick = {
              haptics.tick()
              framePrefs.librarySortAscending.set(!sortAscending)
            },
            shape = CircleShape,
            color = frameColors.surfacePanel,
            border = BorderStroke(1.dp, frameColors.borderSubtle),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (sortAscending) Icons.RoundedFilled.KeyboardArrowUp else Icons.RoundedFilled.KeyboardArrowDown,
                contentDescription = null,
                tint = frameColors.accent,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = activeCriterion.directionLabel(sortAscending),
                style = MaterialTheme.typography.labelMedium,
                color = frameColors.textPrimary,
              )
            }
          }
        }

        Surface(
          shape = FrameRadius.PanelShape,
          color = frameColors.surfacePanel,
          border = BorderStroke(1.dp, frameColors.borderSubtle),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            criteria.forEachIndexed { index, criterion ->
              val isSelected = criterion == activeCriterion
              if (index > 0) {
                HorizontalDivider(color = frameColors.divider)
              }
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clickable {
                      haptics.tick()
                      if (isSelected) {
                        framePrefs.librarySortAscending.set(!sortAscending)
                      } else {
                        framePrefs.librarySortCriterion.set(criterion.name)
                        framePrefs.librarySortAscending.set(criterion.defaultAscending)
                      }
                      showSortSheet = false
                    }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = criterion.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) frameColors.accent else frameColors.textPrimary,
                  )
                  if (isSelected) {
                    Text(
                      text = criterion.directionLabel(sortAscending),
                      style = MaterialTheme.typography.bodySmall,
                      color = frameColors.textSecondary,
                    )
                  }
                }
                if (isSelected) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Check,
                    contentDescription = "Selected",
                    tint = frameColors.accent,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LibraryMovieListRow(
  movie: LibraryMediaEntity,
  progressEntry: WatchProgressEntity?,
  reduceMotion: Boolean,
  onClick: () -> Unit,
  onPlay: () -> Unit,
  onMarkWatched: () -> Unit,
  onHideFromLibrary: () -> Unit,
  onDeleteFromDevice: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val manager = koinInject<SmartLibraryManager>()
  val scope = rememberCoroutineScope()
  val interaction = remember { MutableInteractionSource() }
  var showMenu by remember { mutableStateOf(false) }
  var showMatchDialog by remember { mutableStateOf(false) }

  val progress = progressEntry?.posterProgress()
  val watched = progressEntry?.watched == true
  val remaining =
    remember(progressEntry?.positionMs, progressEntry?.durationMs, watched) {
      if (!watched && progressEntry != null && progress != null) {
        FrameVideoWidgetSelector.formatRemainingTime(progressEntry.positionMs, progressEntry.durationMs)
      } else {
        ""
      }
    }
  val ratingChip =
    remember(movie.imdbRating, movie.voteAverage) {
      movie.imdbRating?.takeIf { it > 0.0 }?.let { "IMDb ${String.format(Locale.US, "%.1f", it)}" }
        ?: movie.voteAverage.takeIf { it > 0.1 }?.let { "★ ${String.format(Locale.US, "%.1f", it)}" }
    }
  val metaLine =
    remember(movie.runtimeMinutes, movie.genresCsv) {
      val runtime = HomeDashboardLogic.formatRuntimeShort(movie.runtimeMinutes)
      val genres =
        movie.genresCsv
          .split(",")
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .take(2)
          .joinToString(" · ")
          .takeIf { it.isNotEmpty() }
      listOfNotNull(runtime, genres).joinToString(" · ")
    }

  Box(modifier = Modifier.fillMaxWidth()) {
    Surface(
      shape = FrameRadius.CardShape,
      color = frameColors.surfacePanel,
      border = BorderStroke(1.dp, frameColors.borderSubtle),
      modifier =
        Modifier
          .fillMaxWidth()
          .appPressFeedback(interaction, pressedScale = 0.985f, reduceMotion = reduceMotion)
          .clip(FrameRadius.CardShape)
          .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
            onLongClick = { showMenu = true },
            onLongClickLabel = "Media actions",
          ),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Box(
          modifier =
            Modifier
              .width(66.dp)
              .aspectRatio(2f / 3f)
              .posterSharedElement("poster-movie-${movie.tmdbId?.takeIf { it > 0 } ?: movie.id}")
              .clip(RoundedCornerShape(8.dp))
              .background(frameColors.surfaceSecondary),
        ) {
          FrameAsyncImage(
            url = FrameTmdbClient.posterUrl(movie.posterPath, "w342"),
            localUri = movie.documentUri,
            contentDescription = movie.title,
            maxDimensionPx = 360,
            modifier = Modifier.fillMaxSize(),
            placeholderContent = { FrameMark(Modifier.size(22.dp)) },
          )
          if (watched) {
            Box(
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .padding(4.dp)
                  .size(18.dp)
                  .clip(CircleShape)
                  .background(frameColors.accent.copy(alpha = 0.94f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.RoundedFilled.Check, "Watched", Modifier.size(11.dp), tint = frameColors.onAccent)
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = movie.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          if (ratingChip != null || metaLine.isNotBlank()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (ratingChip != null) {
                Text(
                  text = ratingChip,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.accent,
                  maxLines = 1,
                )
              }
              if (metaLine.isNotBlank()) {
                Text(
                  text = if (ratingChip != null) "· $metaLine" else metaLine,
                  style = MaterialTheme.typography.labelSmall,
                  color = frameColors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          if (movie.overview.isNotBlank()) {
            Text(
              text = movie.overview,
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }

          if (progress != null) {
            Column(
              modifier = Modifier.padding(top = 4.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = frameColors.progressActive,
                trackColor = frameColors.progressTrack,
              )
              if (remaining.isNotBlank()) {
                Text(
                  text = remaining,
                  style = MaterialTheme.typography.labelSmall,
                  color = frameColors.textSecondary,
                )
              }
            }
          } else if (watched) {
            Text(
              text = "Watched",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium,
              color = frameColors.accent,
              modifier = Modifier.padding(top = 2.dp),
            )
          }
        }
      }
    }

    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
      DropdownMenuItem(
        text = { Text("Play or resume") },
        onClick = {
          showMenu = false
          onPlay()
        },
      )
      DropdownMenuItem(
        text = { Text("Correct metadata match") },
        onClick = {
          showMenu = false
          showMatchDialog = true
        },
      )
      DropdownMenuItem(
        text = { Text("Mark as watched") },
        onClick = {
          showMenu = false
          onMarkWatched()
        },
      )
      DropdownMenuItem(
        text = { Text("Hide from Library") },
        onClick = {
          showMenu = false
          onHideFromLibrary()
        },
      )
      DropdownMenuItem(
        text = { Text("Delete from device", color = frameColors.error) },
        onClick = {
          showMenu = false
          onDeleteFromDevice()
        },
      )
    }
  }

  if (showMatchDialog) {
    FrameManualMatchDialog(
      media = movie,
      onDismiss = { showMatchDialog = false },
      onMatchSelected = { kind, id, season, episode ->
        scope.launch { manager.manualMatchMedia(movie.id, kind, id, season, episode) }
      },
      onClearMatch = { scope.launch { manager.manualMatchMedia(movie.id, LocalMediaKind.UNMATCHED, 0) } },
    )
  }
}

@Composable
private fun LibraryShowListRow(
  head: LibraryMediaEntity,
  series: SeriesEntity?,
  episodes: List<LibraryMediaEntity>,
  watchedEpisodeCount: Int,
  activeEpisodeProgress: Float?,
  reduceMotion: Boolean,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val manager = koinInject<SmartLibraryManager>()
  val scope = rememberCoroutineScope()
  val interaction = remember { MutableInteractionSource() }
  var showMenu by remember { mutableStateOf(false) }
  var showMatchDialog by remember { mutableStateOf(false) }

  val title = series?.title?.takeIf(String::isNotBlank) ?: head.title
  val posterPath = series?.posterPath ?: head.posterPath
  val overview = series?.overview?.takeIf(String::isNotBlank) ?: head.overview
  val seasonCount = episodes.mapNotNull { it.seasonNumber }.distinct().size.coerceAtLeast(1)
  val allWatched = episodes.isNotEmpty() && watchedEpisodeCount == episodes.size
  val ratingChip =
    remember(series?.imdbRating, series?.voteAverage, head.imdbRating, head.voteAverage) {
      val imdb = series?.imdbRating?.takeIf { it > 0.0 } ?: head.imdbRating?.takeIf { it > 0.0 }
      val fallback = series?.voteAverage?.takeIf { it > 0.1 } ?: head.voteAverage.takeIf { it > 0.1 }
      when {
        imdb != null -> "IMDb ${String.format(Locale.US, "%.1f", imdb)}"
        fallback != null -> "★ ${String.format(Locale.US, "%.1f", fallback)}"
        else -> null
      }
    }
  val genresText =
    remember(series?.genresCsv, head.genresCsv) {
      (series?.genresCsv?.takeIf(String::isNotBlank) ?: head.genresCsv)
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString(" · ")
        .takeIf { it.isNotEmpty() }
    }
  val countsText =
    "$seasonCount ${if (seasonCount == 1) "season" else "seasons"} · ${episodes.size} ${if (episodes.size == 1) "episode" else "episodes"}"

  Box(modifier = Modifier.fillMaxWidth()) {
    Surface(
      shape = FrameRadius.CardShape,
      color = frameColors.surfacePanel,
      border = BorderStroke(1.dp, frameColors.borderSubtle),
      modifier =
        Modifier
          .fillMaxWidth()
          .appPressFeedback(interaction, pressedScale = 0.985f, reduceMotion = reduceMotion)
          .clip(FrameRadius.CardShape)
          .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
            onLongClick = { showMenu = true },
            onLongClickLabel = "Series actions",
          ),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Box(
          modifier =
            Modifier
              .width(66.dp)
              .aspectRatio(2f / 3f)
              .clip(RoundedCornerShape(8.dp))
              .background(frameColors.surfaceSecondary),
        ) {
          FrameAsyncImage(
            url = FrameTmdbClient.posterUrl(posterPath, "w342"),
            localUri = head.documentUri,
            contentDescription = title,
            maxDimensionPx = 360,
            modifier = Modifier.fillMaxSize(),
            placeholderContent = { FrameMark(Modifier.size(22.dp)) },
          )
          if (allWatched) {
            Box(
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .padding(4.dp)
                  .size(18.dp)
                  .clip(CircleShape)
                  .background(frameColors.accent.copy(alpha = 0.94f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.RoundedFilled.Check, "All watched", Modifier.size(11.dp), tint = frameColors.onAccent)
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (ratingChip != null) {
              Text(
                text = ratingChip,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = frameColors.accent,
                maxLines = 1,
              )
            }
            Text(
              text = listOfNotNull(countsText, genresText).joinToString(" · ").let {
                if (ratingChip != null) "· $it" else it
              },
              style = MaterialTheme.typography.labelSmall,
              color = frameColors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (overview.isNotBlank()) {
            Text(
              text = overview,
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (watchedEpisodeCount > 0 || activeEpisodeProgress != null) {
            val seriesProgress =
              if (episodes.isNotEmpty()) {
                ((watchedEpisodeCount.toFloat() + (activeEpisodeProgress ?: 0f)) / episodes.size.toFloat()).coerceIn(0f, 1f)
              } else {
                activeEpisodeProgress ?: 0f
              }
            Column(
              modifier = Modifier.padding(top = 4.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              LinearProgressIndicator(
                progress = { seriesProgress },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = frameColors.progressActive,
                trackColor = frameColors.progressTrack,
              )
              Text(
                text = if (allWatched) "All episodes watched" else "$watchedEpisodeCount of ${episodes.size} watched",
                style = MaterialTheme.typography.labelSmall,
                color = if (allWatched) frameColors.accent else frameColors.textSecondary,
              )
            }
          }
        }
      }
    }

    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
      DropdownMenuItem(
        text = { Text("Open episodes") },
        onClick = {
          showMenu = false
          onClick()
        },
      )
      DropdownMenuItem(
        text = { Text("Correct episode match") },
        onClick = {
          showMenu = false
          showMatchDialog = true
        },
      )
    }
  }

  if (showMatchDialog) {
    FrameManualMatchDialog(
      media = head,
      onDismiss = { showMatchDialog = false },
      onMatchSelected = { kind, id, season, episode ->
        scope.launch { manager.manualMatchMedia(head.id, kind, id, season, episode) }
      },
      onClearMatch = { scope.launch { manager.manualMatchMedia(head.id, LocalMediaKind.UNMATCHED, 0) } },
    )
  }
}

@Composable
private fun LibrarySheetActionRow(
  icon: app.gyrolet.mpvrx.ui.icons.AppIcon,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
  }
}

@Composable
private fun LibraryFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  leadingIcon: app.gyrolet.mpvrx.ui.icons.AppIcon? = null,
) {
  val frameColors = FrameTheme.colors
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = if (selected) frameColors.accentContainer else frameColors.surfacePanel,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (selected) frameColors.accent.copy(alpha = 0.55f) else frameColors.borderSubtle,
      ),
  ) {
    Row(
      modifier = Modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = if (selected) frameColors.onAccentContainer else frameColors.textSecondary,
          modifier = Modifier.size(14.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) frameColors.onAccentContainer else frameColors.textSecondary,
        maxLines = 1,
      )
    }
  }
}

private data class LibraryCombinedState(
  val query: LibraryQuery = LibraryQuery(),
  val content: LibraryContent = LibraryContent(),
  val seriesById: Map<Int, SeriesEntity> = emptyMap(),
  val history: List<WatchProgressEntity> = emptyList(),
  val filteredHistory: List<WatchProgressEntity> = emptyList(),
  val progressByUri: Map<String, WatchProgressEntity> = emptyMap(),
  val progressByKey: Map<String, WatchProgressEntity> = emptyMap(),
)
