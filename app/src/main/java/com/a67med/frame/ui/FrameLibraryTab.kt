/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.browser.networkstreaming.NetworkStreamingScreen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.CollectionDao
import com.a67med.frame.data.CollectionEntity
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchlistDao
import com.a67med.frame.library.SmartLibraryManager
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
  initialSection: Int = 0,
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val libraryDao = koinInject<LibraryDao>()
  val watchlistDao = koinInject<WatchlistDao>()
  val watchHistoryDao = koinInject<WatchHistoryDao>()
  val collectionDao = koinInject<CollectionDao>()
  val libraryManager = koinInject<SmartLibraryManager>()
  val framePrefs = koinInject<FramePreferences>()

  val activeProfileId by framePrefs.activeProfileId.collectAsState()
  val folders by libraryDao.observeFolders().collectAsState(initial = emptyList())
  val allMedia by libraryDao.observeAllMedia().collectAsState(initial = emptyList())
  val watchlist by watchlistDao.observeWatchlist(activeProfileId).collectAsState(initial = emptyList())
  val history by watchHistoryDao.observeHistory(activeProfileId).collectAsState(initial = emptyList())
  val collections by collectionDao.observeCollections(activeProfileId).collectAsState(initial = emptyList())
  val scanState by libraryManager.scanState.collectAsState()

  var selectedSection by rememberSaveable(initialSection) { mutableIntStateOf(initialSection) }
  var filterQuery by rememberSaveable { mutableStateOf("") }
  var sortMode by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
  var showUnmatchedOnly by rememberSaveable { mutableStateOf(false) }
  var showDirectUrlDialog by remember { mutableStateOf(false) }
  var showNewCollectionDialog by remember { mutableStateOf(false) }
  var manualMatchTarget by remember { mutableStateOf<LibraryMediaEntity?>(null) }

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
      if (uri != null) libraryManager.launchDirectUri(context, uri)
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
      val eps = allMedia.filter { it.mediaKind == LocalMediaKind.EPISODE.name }
      val groups =
        eps
          .groupBy { it.seriesTmdbId?.let { id -> "tmdb:$id" } ?: "local:${it.title.lowercase()}" }
          .values
          .mapNotNull { list -> list.firstOrNull()?.let { it to list } }
          .filter { (head, _) -> filterQuery.isBlank() || head.title.contains(filterQuery, ignoreCase = true) }
      when (sortMode) {
        LibrarySort.RECENT -> groups.sortedByDescending { (_, list) -> list.maxOf { it.addedAt } }
        LibrarySort.TITLE -> groups.sortedBy { (head, _) -> head.title.lowercase() }
        LibrarySort.YEAR -> groups.sortedByDescending { (head, _) -> head.releaseDate.orEmpty() }
        LibrarySort.RATING -> groups.sortedByDescending { (head, _) -> head.voteAverage }
      }
    }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "Library",
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
        actions = {
          IconButton(onClick = { addFolderLauncher.launch(null) }) {
            Icon(Icons.RoundedFilled.CreateNewFolder, contentDescription = "Add Media Folder")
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
            2 to "Watchlist",
            3 to "History",
            4 to "Collections",
            5 to "Folders & Network",
          ),
        selected = selectedSection,
        onSelected = { selectedSection = it },
      )

      if (selectedSection == 0 || selectedSection == 1) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = { Text("Filter library…") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          FilterChip(
            selected = true,
            onClick = {
              val all = LibrarySort.entries
              sortMode = all[(all.indexOf(sortMode) + 1) % all.size]
            },
            label = { Text(sortMode.label) },
          )
        }
        if (selectedSection == 0) {
          Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
            FilterChip(
              selected = showUnmatchedOnly,
              onClick = { showUnmatchedOnly = !showUnmatchedOnly },
              label = { Text("Unmatched only") },
            )
          }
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
              columns = GridCells.Adaptive(minSize = 114.dp),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(filteredMovies, key = { it.id }) { movie ->
                FramePosterCard(
                  title = movie.title,
                  subtitle = movie.releaseDate?.take(4) ?: movie.parsedYear?.toString() ?: if (movie.available) "Local" else "Offline",
                  posterUrl = FrameTmdbClient.posterUrl(movie.posterPath),
                  badgeText = if (!movie.available) "Unavailable" else if (movie.tmdbId == null) "Unmatched" else null,
                  rating = movie.voteAverage.takeIf { it > 0.1 },
                  onClick = { backStack.navigateTo(FrameMovieDetailScreen(tmdbId = movie.tmdbId, localMediaId = movie.id)) },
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
              columns = GridCells.Adaptive(minSize = 114.dp),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(groupedShows, key = { (head, _) -> head.seriesTmdbId ?: head.id }) { (head, eps) ->
                val seasonCount = eps.mapNotNull { it.seasonNumber }.distinct().size.coerceAtLeast(1)
                FramePosterCard(
                  title = head.title,
                  subtitle = "$seasonCount S · ${eps.size} Ep",
                  posterUrl = FrameTmdbClient.posterUrl(head.posterPath),
                  rating = head.voteAverage.takeIf { it > 0.1 },
                  onClick = { backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = head.seriesTmdbId, localSeriesTitle = head.title)) },
                )
              }
            }
          }
        }

        // 2: Watchlist
        2 -> {
          if (watchlist.isEmpty()) {
            FrameEmptyState(
              title = "Watchlist is empty",
              message = "Save movies and TV series from Radar, Search, or detail screens to keep track of what you want to watch.",
            )
          } else {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(minSize = 114.dp),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(watchlist, key = { "${it.mediaType}_${it.tmdbId}" }) { item ->
                FramePosterCard(
                  title = item.title,
                  subtitle = "${item.mediaType.uppercase()} · ${item.releaseDate?.take(4) ?: ""}".trimEnd(' ', '·'),
                  posterUrl = FrameTmdbClient.posterUrl(item.posterPath),
                  rating = item.voteAverage.takeIf { it > 0.1 },
                  onClick = {
                    if (item.mediaType == "tv") {
                      backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = item.tmdbId))
                    } else {
                      backStack.navigateTo(FrameMovieDetailScreen(tmdbId = item.tmdbId))
                    }
                  },
                )
              }
            }
          }
        }

        // 3: History
        3 -> {
          if (history.isEmpty()) {
            FrameEmptyState(
              title = "No watch history yet",
              message = "Movies and episodes you play in this profile appear here with resume positions preserved.",
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(history, key = { it.mediaKey }) { entry ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .clickable {
                        scope.launch {
                          val local = libraryDao.getMediaByUri(entry.documentUri)
                          if (local != null && local.available) {
                            libraryManager.launchPlayback(context, local)
                          } else {
                            libraryManager.launchDirectUri(context, entry.documentUri.toUri(), entry.title)
                          }
                        }
                      },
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
                        color = if (entry.watched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    TextButton(onClick = { scope.launch { watchHistoryDao.setWatched(activeProfileId, entry.mediaKey, !entry.watched) } }) {
                      Text(if (entry.watched) "Unwatch" else "Watched")
                    }
                  }
                }
              }
            }
          }
        }

        // 4: Collections
        4 -> {
          LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item {
              Button(onClick = { showNewCollectionDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Create Collection")
              }
            }
            if (collections.isEmpty()) {
              item {
                FrameEmptyState(
                  title = "No collections yet",
                  message = "Group favorite films, trilogies, or director retrospectives per profile.",
                )
              }
            } else {
              items(collections, key = { it.id }) { col ->
                val itemsInCol by collectionDao.observeCollectionItems(col.id).collectAsState(initial = emptyList())
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Column(Modifier.weight(1f)) {
                        Text(col.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("${itemsInCol.size} title${if (itemsInCol.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      }
                      TextButton(onClick = { scope.launch { collectionDao.deleteCollection(col.id) } }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                      }
                    }
                    itemsInCol.take(6).forEach { entry ->
                      Row(
                        modifier =
                          Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                              if (entry.tmdbId != null) {
                                if (entry.mediaType == "tv") {
                                  backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = entry.tmdbId))
                                } else {
                                  backStack.navigateTo(FrameMovieDetailScreen(tmdbId = entry.tmdbId))
                                }
                              }
                            }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { collectionDao.removeCollectionItem(col.id, entry.itemKey) } }) {
                          Text("Remove")
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // 5: Folders & Network
        5 -> {
          LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { addFolderLauncher.launch(null) }, modifier = Modifier.weight(1f)) {
                  Text("Add Folder (SAF)")
                }
                FilledTonalButton(onClick = { scope.launch { libraryManager.scanAllFolders(forceRematchUnmatched = true) } }, modifier = Modifier.weight(1f)) {
                  Text("Scan Now")
                }
              }
            }
            item {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { openFileLauncher.launch(arrayOf("video/*")) }, modifier = Modifier.weight(1f)) {
                  Text("Open Video File")
                }
                OutlinedButton(onClick = { showDirectUrlDialog = true }, modifier = Modifier.weight(1f)) {
                  Text("Direct Video URL")
                }
              }
            }
            item {
              OutlinedButton(
                onClick = { backStack.navigateTo(NetworkStreamingScreen) },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(Icons.RoundedFilled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Browse Local Network (SMB / WebDAV / FTP)")
              }
            }
            item {
              FrameSectionHeader(title = "Selected Media Folders (${folders.size})", eyebrow = "Scoped Storage")
            }
            if (folders.isEmpty()) {
              item {
                Text(
                  "No folders selected yet. Only folders you explicitly choose here are scanned into your Frame cinema library.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else {
              items(folders, key = { it.id }) { folder ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(folder.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                      Text(
                        "${folder.mediaCount} video${if (folder.mediaCount == 1) "" else "s"} · ${if (folder.isAvailable) "Accessible" else "Unavailable — re-select folder"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (folder.isAvailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                      )
                    }
                    TextButton(onClick = { scope.launch { libraryManager.removeFolder(folder.id) } }) {
                      Text("Remove", color = MaterialTheme.colorScheme.error)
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

  if (showDirectUrlDialog) {
    FrameDirectUrlDialog(
      onDismiss = { showDirectUrlDialog = false },
      onPlayUrl = { url, title -> libraryManager.launchDirectUri(context, url.toUri(), title) },
    )
  }

  if (showNewCollectionDialog) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showNewCollectionDialog = false },
      title = { Text("New Collection") },
      text = {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Collection name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty()) {
              scope.launch {
                collectionDao.insertCollection(CollectionEntity(profileId = activeProfileId, name = trimmed))
                showNewCollectionDialog = false
              }
            }
          },
          enabled = name.isNotBlank(),
        ) { Text("Create") }
      },
      dismissButton = { TextButton(onClick = { showNewCollectionDialog = false }) { Text("Cancel") } },
    )
  }

  val matchItem = manualMatchTarget
  if (matchItem != null) {
    FrameManualMatchDialog(
      media = matchItem,
      onDismiss = { manualMatchTarget = null },
      onMatchSelected = { kind, id, s, e -> scope.launch { libraryManager.manualMatchMedia(matchItem.id, kind, id, s, e) } },
      onClearMatch = { scope.launch { libraryManager.manualMatchMedia(matchItem.id, LocalMediaKind.UNMATCHED, 0) } },
    )
  }
}

