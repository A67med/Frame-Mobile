/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import app.gyrolet.mpvrx.ui.theme.LocalMediaStatusColors
import app.gyrolet.mpvrx.ui.utils.NavigationBackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.platform.LocalDensity
import com.a67med.frame.library.FramePlaybackSync
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class LibrarySort(val label: String) {
  RECENT("Recently Added"),
  TITLE("Title A–Z"),
  YEAR("Release Year"),
  RATING("Rating"),
}

@Composable
fun FrameLibraryTab(
  selectedSection: Int,
  onSectionSelected: (Int) -> Unit,
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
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

  var filterQuery by rememberSaveable { mutableStateOf("") }
  var sortMode by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
  var showUnmatchedOnly by rememberSaveable { mutableStateOf(false) }

  val sync = koinInject<FramePlaybackSync>()
  val resumable by remember(libraryManager) { libraryManager.observeContinueWatching() }.collectAsState(initial = emptyList())
  val snack = remember { SnackbarHostState() }
  var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
  var confirmClear by rememberSaveable { mutableStateOf(false) }
  var sortMenu by remember { mutableStateOf(false) }
  var searching by rememberSaveable { mutableStateOf(false) }
  val selecting = selectedSection == 2 && selected.isNotEmpty()
  val showResume = !selecting && resumable.isNotEmpty() && WindowInsets.ime.getBottom(LocalDensity.current) == 0
  val listBottom = bottomContentPadding + if (showResume) 84.dp else 16.dp
  NavigationBackHandler(selecting) { selected = emptyList() }

  fun toggle(key: String) {
    selected = if (key in selected) selected - key else selected + key
  }

  fun remove(keys: Set<String>?) {
    scope.launch {
      try {
        val undo = sync.remove(keys)
        selected = emptyList()
        if (undo != null && snack.showSnackbar("Removed from history", "Undo", withDismissAction = true,
            duration = androidx.compose.material3.SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
          if (!sync.undo(undo)) snack.showSnackbar("Playback history changed since removal")
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        snack.showSnackbar("Couldn’t finish updating playback history")
      }
    }
  }

  if (confirmClear) AlertDialog(
    onDismissRequest = { confirmClear = false },
    title = { Text("Clear playback history?") },
    text = { Text("This resets playback history, watched status and saved positions. Your media files, library entries and source folders are kept.") },
    confirmButton = { TextButton(onClick = { confirmClear = false; remove(null) }) { Text("Clear history") } },
    dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
  )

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

  val filteredMovies =
    remember(allMedia, filterQuery, sortMode, showUnmatchedOnly) {
      val base =
        allMedia
          .filter { it.mediaKind == LocalMediaKind.MOVIE.name || it.mediaKind == LocalMediaKind.UNMATCHED.name }
          .filter { !showUnmatchedOnly || it.tmdbId == null }
          .filter {
            filterQuery.isBlank() ||
              it.title.contains(filterQuery, ignoreCase = true) ||
              it.fileName.contains(filterQuery, ignoreCase = true)
          }
      when (sortMode) {
        LibrarySort.RECENT -> base.sortedByDescending { it.addedAt }
        LibrarySort.TITLE -> base.sortedBy { it.title.lowercase() }
        LibrarySort.YEAR -> base.sortedByDescending { it.releaseDate ?: it.parsedYear?.toString().orEmpty() }
        LibrarySort.RATING -> base.sortedByDescending { it.voteAverage }
      }
    }

  val groupedShows =
    remember(allMedia, filterQuery, sortMode) {
      val groups = localShowGroups(allMedia).entries
        .map { (key, episodes) -> Triple(key, episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first(), episodes) }
        .filter { (_, head, _) -> filterQuery.isBlank() || head.title.contains(filterQuery, ignoreCase = true) }
      when (sortMode) {
        LibrarySort.RECENT -> groups.sortedByDescending { (_, _, list) -> list.maxOf { it.addedAt } }
        LibrarySort.TITLE -> groups.sortedBy { (_, head, _) -> head.title.lowercase() }
        LibrarySort.YEAR -> groups.sortedByDescending { (_, head, _) -> head.releaseDate.orEmpty() }
        LibrarySort.RATING -> groups.sortedByDescending { (_, head, _) -> head.voteAverage }
      }
    }

  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = bottomContentPadding)) },
    floatingActionButton = {
      if (showResume) FloatingActionButton(
        onClick = { scope.launch { libraryManager.quickResume(context) } },
        modifier = Modifier.padding(bottom = bottomContentPadding),
        shape = CircleShape, containerColor = MaterialTheme.colorScheme.primary,
      ) { Icon(Icons.RoundedFilled.PlayArrow, contentDescription = "Resume ${resumable.first().title}") }
    },
    topBar = {
      FrameBrandTopBar(
        title = "Library",
        onSearchClick = if (selectedSection < 2) ({ searching = !searching; filterQuery = "" }) else null,
        actions = {
          IconButton(onClick = { backStack.navigateTo(FrameSourceFoldersScreen) }) {
            Icon(Icons.RoundedFilled.CreateNewFolder, contentDescription = "Manage source folders")
          }
          IconButton(onClick = { scope.launch { libraryManager.scanAllFolders(forceRematchUnmatched = true) } }) {
            Icon(Icons.RoundedFilled.Refresh, contentDescription = "Rescan Folders")
          }
        },
      )
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      if (scanState.isScanning) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
      }

      FrameFilterChipsRow(
        options =
          listOf(
            0 to "Movies",
            1 to "TV Shows",
            2 to "History",
          ),
        selected = selectedSection,
        onSelected = { selected = emptyList(); onSectionSelected(it) },
      )

      if (selectedSection == 0 || selectedSection == 1) {
        if (searching) OutlinedTextField(
          value = filterQuery, onValueChange = { filterQuery = it },
          label = { Text("Search your library") }, singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically) {
          Box {
            TextButton(onClick = { sortMenu = true }) {
              Text(sortMode.label)
              Icon(Icons.RoundedFilled.KeyboardArrowDown, null, Modifier.size(18.dp))
            }
            DropdownMenu(sortMenu, { sortMenu = false }) {
              LibrarySort.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(mode.label) }, onClick = { sortMode = mode; sortMenu = false })
              }
            }
          }
          if (selectedSection == 0) FilterChip(selected = showUnmatchedOnly,
            onClick = { showUnmatchedOnly = !showUnmatchedOnly }, label = { Text("Unmatched only") })
        }
      }

      when (selectedSection) {
        // 0: Local Movies
        0 -> {
          if (filteredMovies.isEmpty()) {
            FrameEmptyState(
              title = if (folders.isEmpty()) "No media folders added" else "No matching movies",
              message = "Select a folder containing movie files. Unmatched videos remain playable and can be matched to TMDB anytime.",
              primaryActionLabel = "Select Media Folder",
              onPrimaryAction = { addFolderLauncher.launch(null) },
              secondaryActionLabel = "Open Single Video",
              onSecondaryAction = { openFileLauncher.launch(arrayOf("video/*")) },
            )
          } else {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(minSize = 100.dp),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = listBottom),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(filteredMovies, key = { it.id }) { movie ->
                FrameLocalPosterCard(
                  media = movie,
                  progress = progressByUri[movie.documentUri]?.posterProgress(),
                  onClick = { backStack.navigateTo(movie.detailsScreen()) },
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
              columns = GridCells.Adaptive(minSize = 100.dp),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = listBottom),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(groupedShows, key = { it.first }) { (key, head, eps) ->
                val seasonCount = eps.mapNotNull { it.seasonNumber }.distinct().size.coerceAtLeast(1)
                FrameLocalPosterCard(
                  media = head,
                  progress = eps.firstNotNullOfOrNull { progressByUri[it.documentUri]?.posterProgress() },
                  title = seriesById[head.seriesTmdbId]?.title ?: head.title,
                  subtitle = "$seasonCount seasons · ${eps.size} episodes",
                  posterPath = seriesById[head.seriesTmdbId]?.posterPath ?: head.posterPath,
                  onClick = { backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = head.seriesTmdbId, localSeriesTitle = head.title, localSeriesKey = key)) },
                )
              }
            }
          }
        }

        // History
        2 -> {
          if (history.isEmpty()) {
            FrameEmptyState(
              title = "No watch history yet",
              message = "Your movies and episodes appear here after playback.",
            )
          } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
              if (selecting) {
                Text("${selected.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { selected = history.map { it.mediaKey } }) { Text("Select all") }
                IconButton(onClick = { remove(selected.toSet()) }) { Icon(Icons.RoundedFilled.Delete, "Delete selected") }
                IconButton(onClick = { selected = emptyList() }) { Icon(Icons.RoundedFilled.Close, "Cancel selection") }
              } else {
                Text("${history.size} entries", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { confirmClear = true }) { Text("Clear history") }
              }
            }
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = listBottom),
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
                        onLongClickLabel = "Select entry", onLongClick = { toggle(entry.mediaKey) },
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
                        color = if (entry.watched) LocalMediaStatusColors.current?.watched ?: MaterialTheme.colorScheme.primary
                        else LocalMediaStatusColors.current?.inProgress ?: MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (selecting) Checkbox(entry.mediaKey in selected, onCheckedChange = null)
                    else Box {
                      var menu by remember { mutableStateOf(false) }
                      IconButton(onClick = { menu = true }) { Icon(Icons.RoundedFilled.MoreVert, "Actions for ${entry.title}") }
                      DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(if (entry.watched) "Mark unwatched" else "Mark watched") },
                          onClick = { menu = false; scope.launch { libraryManager.setWatched(entry, !entry.watched) } })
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



}
