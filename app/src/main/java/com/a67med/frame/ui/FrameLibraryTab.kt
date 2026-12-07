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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import com.a67med.frame.library.ResumableCandidate
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameVideoWidgetSelector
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

  LaunchedEffect(resumableMovies.size, selecting, selectedSection) {
    if (resumableMovies.size <= 1 || selecting) {
      resumeChooserExpanded = false
    }
  }

  // Scroll-aware controls: minimize floating header & Quick Resume capsule while scrolling down.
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
  NavigationBackHandler(resumeChooserExpanded) { resumeChooserExpanded = false }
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
          Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val pills = listOf(0 to "Movies", 1 to "TV Shows", 2 to "History")
            pills.forEach { (sectionIndex, label) ->
              val isSelected = selectedSection == sectionIndex
              val pillBg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                animationSpec = tween(if (reduceMotion) 0 else 180),
                label = "lib_pill_bg",
              )
              val pillFg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(if (reduceMotion) 0 else 180),
                label = "lib_pill_fg",
              )
              FrameAdaptiveGlassSurface(
                shape = CircleShape,
                containerColor = pillBg,
                borderColor =
                  if (isSelected) {
                    Color.Transparent
                  } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                  },
                modifier =
                  Modifier
                    .selectable(
                      selected = isSelected,
                      role = Role.Tab,
                      onClick = {
                        if (!isSelected) haptics.selection(true)
                        selected = emptyList()
                        onSectionSelected(sectionIndex)
                      },
                    ),
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                  color = pillFg,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
              }
            }
          }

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

      // Dismiss scrim when Smart Resume selection surface is expanded
      AnimatedVisibility(
        visible = resumeChooserExpanded && showResume,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180)),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize(),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = 0.45f))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { resumeChooserExpanded = false },
              ),
        )
      }

      // Smart Resume button & morphing upward chooser — matches Music Shuffle FAB placement & tokens
      AnimatedVisibility(
        visible = showResume && (controlsVisible || resumeChooserExpanded),
        enter =
          if (reduceMotion) {
            EnterTransition.None
          } else {
            fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(200, easing = FastOutSlowInEasing))
          },
        exit =
          if (reduceMotion) {
            ExitTransition.None
          } else {
            fadeOut(tween(140)) + scaleOut(targetScale = 0.88f, animationSpec = tween(160))
          },
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = bottomContentPadding + 16.dp),
      ) {
        SmartResumeFloatingControl(
          candidates = resumableMovies,
          expanded = resumeChooserExpanded && resumableMovies.size > 1,
          reduceMotion = reduceMotion,
          onResumeButtonClick = {
            if (resumableMovies.size == 1) {
              haptics.confirm()
              scope.launch { libraryManager.resumeMovie(context, resumableMovies.first()) }
            } else if (resumableMovies.size > 1) {
              haptics.tick()
              resumeChooserExpanded = true
            }
          },
          onCollapse = { resumeChooserExpanded = false },
          onSelectCandidate = { candidate ->
            haptics.confirm()
            resumeChooserExpanded = false
            scope.launch { libraryManager.resumeMovie(context, candidate) }
          },
        )
      }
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
private fun SmartResumeFloatingControl(
  candidates: List<ResumableCandidate>,
  expanded: Boolean,
  reduceMotion: Boolean,
  onResumeButtonClick: () -> Unit,
  onCollapse: () -> Unit,
  onSelectCandidate: (ResumableCandidate) -> Unit,
) {
  val frameColors = FrameTheme.colors

  AnimatedContent(
    targetState = expanded,
    contentAlignment = Alignment.BottomEnd,
    transitionSpec = {
      val transition =
        if (reduceMotion) {
          EnterTransition.None togetherWith ExitTransition.None
        } else {
          (fadeIn(tween(180)) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.92f)) togetherWith
            (fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.95f))
        }
      transition.using(
        SizeTransform(
          clip = true,
          sizeAnimationSpec = { _, _ ->
            if (reduceMotion) {
              tween(0)
            } else {
              spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
              )
            }
          },
        ),
      )
    },
    label = "smart_resume_morph",
  ) { isExpanded ->
    if (!isExpanded) {
      val interactionSource = remember { MutableInteractionSource() }
      ExtendedFloatingActionButton(
        onClick = onResumeButtonClick,
        interactionSource = interactionSource,
        modifier =
          Modifier
            .appPressFeedback(interactionSource, enabled = true, pressedScale = 0.94f, reduceMotion = reduceMotion)
            .border(1.dp, frameColors.borderSubtle, CircleShape),
        shape = CircleShape,
        containerColor = frameColors.surfacePanel,
        contentColor = frameColors.textPrimary,
        icon = {
          Icon(
            imageVector = Icons.RoundedFilled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        },
        text = {
          Text(
            text = "Resume",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        },
      )
    } else {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = frameColors.surfacePanel,
        border = BorderStroke(1.dp, frameColors.borderSubtle),
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(min = 264.dp, max = 336.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.PlayArrow,
                contentDescription = null,
                tint = frameColors.accent,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Resume",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = frameColors.textPrimary,
              )
              Surface(
                shape = CircleShape,
                color = frameColors.selectedCapsule,
              ) {
                Text(
                  text = candidates.size.toString(),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.textSecondary,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
            }
            IconButton(
              onClick = onCollapse,
              modifier = Modifier.size(34.dp),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Close,
                contentDescription = "Close resume list",
                tint = frameColors.textSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
          }

          HorizontalDivider(color = frameColors.divider)

          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(candidates, key = { it.progress.mediaKey }) { candidate ->
              SmartResumeCandidateRow(
                candidate = candidate,
                onClick = { onSelectCandidate(candidate) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SmartResumeCandidateRow(
  candidate: ResumableCandidate,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val entry = candidate.progress
  val media = candidate.media
  val title = media?.title?.takeIf(String::isNotBlank) ?: entry.title
  val posterPath = media?.posterPath ?: entry.posterPath
  val progress = entry.posterProgress()
  val remainingText = FrameVideoWidgetSelector.formatRemainingTime(entry.positionMs, entry.durationMs)
  val progressPercent = FrameVideoWidgetSelector.computeProgressPercent(entry.positionMs, entry.durationMs)
  val subtitle =
    when {
      remainingText.isNotBlank() -> remainingText
      progressPercent > 0 -> "$progressPercent% watched"
      else -> "In progress"
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = frameColors.surfaceSecondary,
    border = BorderStroke(1.dp, frameColors.borderSubtle.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(posterPath, "w154") ?: FrameTmdbClient.backdropUrl(entry.backdropPath, "w300"),
        localUri = candidate.resolvedUri,
        contentDescription = title,
        modifier = Modifier.width(38.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(7.dp)),
        placeholderContent = { FrameMark(Modifier.size(18.dp)) },
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = frameColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = frameColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (progress != null && progress > 0f) {
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
            color = frameColors.progressActive,
            trackColor = frameColors.progressTrack,
          )
        }
      }
      Box(
        modifier =
          Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(frameColors.selectedCapsule),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PlayArrow,
          contentDescription = "Resume $title",
          tint = frameColors.accent,
          modifier = Modifier.size(16.dp),
        )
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
