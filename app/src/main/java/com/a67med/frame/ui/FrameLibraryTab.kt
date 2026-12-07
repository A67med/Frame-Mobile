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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.DeleteMovieResult
import com.a67med.frame.library.FramePlaybackSync
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.theme.FrameDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class LibrarySort(val label: String) {
  RECENT("Recently Added"),
  TITLE("Title A–Z"),
  YEAR("Release Year"),
  RATING("Rating"),
}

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

  val allMedia by libraryDao.observeAvailableMedia().collectAsState(initial = emptyList())
  val folders by libraryDao.observeFolders().collectAsState(initial = emptyList())
  val series by libraryDao.observeAllSeries().collectAsState(initial = emptyList())
  val seriesById = remember(series) { series.associateBy { it.tmdbId } }
  val history by watchHistoryDao.observeHistory().collectAsState(initial = emptyList())
  val scanState by libraryManager.scanState.collectAsState()
  val progressByUri = remember(history) { history.associateBy { it.documentUri } }

  var sortMode by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
  var showUnmatchedOnly by rememberSaveable { mutableStateOf(false) }

  val sync = koinInject<FramePlaybackSync>()
  val resumableMovies by remember(libraryManager) { libraryManager.observeResumableMovies() }.collectAsState(initial = emptyList())
  val snack = remember { SnackbarHostState() }
  var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
  var confirmClear by rememberSaveable { mutableStateOf(false) }
  var sortMenu by remember { mutableStateOf(false) }
  var showManageSheet by rememberSaveable { mutableStateOf(false) }
  var resumeChooserExpanded by rememberSaveable { mutableStateOf(false) }
  var pendingDeleteConfirm by remember { mutableStateOf<LibraryMediaEntity?>(null) }
  var pendingDeleteAuth by remember { mutableStateOf<DeleteMovieResult.NeedsAuthorization?>(null) }
  var isDeletingMovie by remember { mutableStateOf(false) }
  val selecting = selectedSection == 2 && selected.isNotEmpty()
  val isImeClosed = WindowInsets.ime.getBottom(LocalDensity.current) == 0
  val showResume = !selecting && resumableMovies.isNotEmpty() && isImeClosed

  val isPageActive = LocalNavigationPageActive.current
  val moviesGridState = rememberLazyGridState()
  val showsGridState = rememberLazyGridState()
  val historyListState = rememberLazyListState()
  val activeCanScrollBackward =
    when (selectedSection) {
      0 -> moviesGridState.canScrollBackward
      1 -> showsGridState.canScrollBackward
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

  // Scroll-aware top floating pills while scrolling down.
  var controlsVisible by remember { mutableStateOf(true) }
  var scrollDeltaAccum by remember { mutableFloatStateOf(0f) }
  val scrollConnection =
    remember {
      object : NestedScrollConnection {
        override fun onPreScroll(
          available: Offset,
          source: NestedScrollSource,
        ): Offset {
          val dy = available.y
          if ((dy < 0f && scrollDeltaAccum > 0f) || (dy > 0f && scrollDeltaAccum < 0f)) {
            scrollDeltaAccum = 0f
          }
          scrollDeltaAccum += dy
          if (scrollDeltaAccum < -44f) {
            controlsVisible = false
            scrollDeltaAccum = 0f
          } else if (scrollDeltaAccum > 28f) {
            controlsVisible = true
            scrollDeltaAccum = 0f
          }
          return Offset.Zero
        }
      }
    }
  LaunchedEffect(selectedSection) {
    controlsVisible = true
    scrollDeltaAccum = 0f
  }

  val listBottom = bottomContentPadding + if (showResume) 84.dp else 18.dp
  NavigationBackHandler(resumeChooserExpanded) { dismissResumeChooser(withHaptic = true) }
  NavigationBackHandler(selecting) { selected = emptyList() }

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

  val filteredMovies =
    remember(allMedia, sortMode, showUnmatchedOnly) {
      val base =
        allMedia
          .filter { it.mediaKind == LocalMediaKind.MOVIE.name || it.mediaKind == LocalMediaKind.UNMATCHED.name }
          .filter { !showUnmatchedOnly || it.tmdbId == null }
      when (sortMode) {
        LibrarySort.RECENT -> base.sortedByDescending { it.addedAt }
        LibrarySort.TITLE -> base.sortedBy { it.title.lowercase() }
        LibrarySort.YEAR -> base.sortedByDescending { it.releaseDate ?: it.parsedYear?.toString().orEmpty() }
        LibrarySort.RATING -> base.sortedByDescending { it.voteAverage }
      }
    }

  val groupedShows =
    remember(allMedia, sortMode) {
      val groups =
        localShowGroups(allMedia).entries
          .map { (key, episodes) -> Triple(key, episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first(), episodes) }
      when (sortMode) {
        LibrarySort.RECENT -> groups.sortedByDescending { (_, _, list) -> list.maxOf { it.addedAt } }
        LibrarySort.TITLE -> groups.sortedBy { (_, head, _) -> head.title.lowercase() }
        LibrarySort.YEAR -> groups.sortedByDescending { (_, head, _) -> head.releaseDate.orEmpty() }
        LibrarySort.RATING -> groups.sortedByDescending { (_, head, _) -> head.voteAverage }
      }
    }

  val topOverlayHeight = 56.dp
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
          .nestedScroll(scrollConnection),
    ) {
      // Main scrollable content starts cleanly right beneath the compact floating pills
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .windowInsetsPadding(statusTopPadding),
      ) {
        Spacer(Modifier.height(topOverlayHeight))

        if (scanState.isScanning) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
          )
        }

        // Compact secondary control row (count + active filter reset + lightweight sort)
        if (selectedSection == 0 || selectedSection == 1) {
          val itemCountLabel =
            if (selectedSection == 0) {
              val n = filteredMovies.size
              "$n ${if (n == 1) "movie" else "movies"}"
            } else {
              val n = groupedShows.size
              "$n ${if (n == 1) "show" else "shows"}"
            }
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (selectedSection == 0 && showUnmatchedOnly) {
                Surface(
                  onClick = { showUnmatchedOnly = false },
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "Unmatched",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      fontWeight = FontWeight.Medium,
                    )
                    Icon(
                      imageVector = Icons.RoundedFilled.Close,
                      contentDescription = "Clear unmatched filter",
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.size(13.dp),
                    )
                  }
                }
              }
            }

            Box {
              Row(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .clickable { sortMenu = true }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.SwapVert,
                  contentDescription = "Sort library",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = sortMode.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
              DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                LibrarySort.entries.forEach { mode ->
                  DropdownMenuItem(
                    text = {
                      Text(
                        mode.label,
                        color = if (mode == sortMode) MaterialTheme.colorScheme.primary else Color.Unspecified,
                        fontWeight = if (mode == sortMode) FontWeight.SemiBold else FontWeight.Normal,
                      )
                    },
                    onClick = {
                      sortMode = mode
                      sortMenu = false
                    },
                  )
                }
              }
            }
          }
        }

        when (selectedSection) {
          // 0: Local Movies
          0 -> {
            if (filteredMovies.isEmpty()) {
              FrameEmptyState(
                title =
                  when {
                    folders.isEmpty() -> "No media folders added"
                    showUnmatchedOnly -> "All movies are matched"
                    else -> "No movies found"
                  },
                message =
                  if (showUnmatchedOnly) {
                    "Every indexed movie in your library has a metadata match."
                  } else {
                    "Select a folder containing movie files. Unmatched videos remain playable and can be matched anytime."
                  },
                primaryActionLabel = if (showUnmatchedOnly) "Show all movies" else "Select Media Folder",
                onPrimaryAction = {
                  if (showUnmatchedOnly) showUnmatchedOnly = false else addFolderLauncher.launch(null)
                },
                secondaryActionLabel = if (showUnmatchedOnly) null else "Open Single Video",
                onSecondaryAction = if (showUnmatchedOnly) null else ({ openFileLauncher.launch(arrayOf("video/*")) }),
              )
            } else {
              LazyVerticalGrid(
                state = moviesGridState,
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(filteredMovies, key = { it.id }) { movie ->
                  val entry = progressByUri[movie.documentUri]
                  FrameLocalPosterCard(
                    media = movie,
                    progress = entry?.posterProgress(),
                    watched = entry?.watched == true,
                    sharedElementKey = "poster-movie-${movie.tmdbId ?: movie.id}",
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
            }
          }

          // 1: Local TV Shows
          1 -> {
            if (groupedShows.isEmpty()) {
              FrameEmptyState(
                title = "No TV series indexed",
                message = "Place episodes using standard S01E01 or Season folder naming inside your selected media folder.",
                primaryActionLabel = "Select Media Folder",
                onPrimaryAction = { addFolderLauncher.launch(null) },
              )
            } else {
              LazyVerticalGrid(
                state = showsGridState,
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(groupedShows, key = { it.first }) { (key, head, eps) ->
                  val seasonCount = eps.mapNotNull { it.seasonNumber }.distinct().size.coerceAtLeast(1)
                  val allWatched = eps.isNotEmpty() && eps.all { progressByUri[it.documentUri]?.watched == true }
                  FrameLocalPosterCard(
                    media = head,
                    progress = eps.firstNotNullOfOrNull { progressByUri[it.documentUri]?.posterProgress() },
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
            }
          }

          // 2: History
          2 -> {
            if (history.isEmpty()) {
              FrameEmptyState(
                title = "No watch history yet",
                message = "Your movies and episodes appear here after playback.",
              )
            } else {
              Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (selecting) {
                  Text("${selected.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                  TextButton(onClick = { selected = history.map { it.mediaKey } }) { Text("Select all") }
                  IconButton(onClick = { remove(selected.toSet()) }) { Icon(Icons.RoundedFilled.Delete, "Delete selected") }
                  IconButton(onClick = { selected = emptyList() }) { Icon(Icons.RoundedFilled.Close, "Cancel selection") }
                } else {
                  Text(
                    "${history.size} ${if (history.size == 1) "entry" else "entries"}",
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
                items(history, key = { it.mediaKey }) { entry ->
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
                        contentDescription = entry.title,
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

      // Headerless scroll-aware floating category pills + compact circular Library Management button
      AnimatedVisibility(
        visible = controlsVisible,
        enter =
          if (reduceMotion) fadeIn(tween(0)) else slideInVertically(tween(220, easing = FastOutSlowInEasing)) { -it } + fadeIn(tween(180)),
        exit =
          if (reduceMotion) fadeOut(tween(0)) else slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -it } + fadeOut(tween(150)),
        modifier =
          Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .windowInsetsPadding(statusTopPadding),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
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

          // Compact circular Library Management button
          val hasActiveFilter = showUnmatchedOnly && selectedSection == 0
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
                if (hasActiveFilter) {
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
                  if (hasActiveFilter) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                modifier = Modifier.size(20.dp),
              )
            }
            if (hasActiveFilter) {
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
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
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
              title = if (scanState.isScanning) "Scanning library…" else "Refresh & rescan library",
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
                      value = showUnmatchedOnly,
                      role = Role.Switch,
                      onValueChange = { showUnmatchedOnly = it },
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
                Switch(checked = showUnmatchedOnly, onCheckedChange = null)
              }
              if (showUnmatchedOnly) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                TextButton(
                  onClick = {
                    showUnmatchedOnly = false
                    showManageSheet = false
                  },
                  modifier = Modifier.align(Alignment.End).padding(horizontal = 8.dp),
                ) {
                  Text("Reset filter")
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
