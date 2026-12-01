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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.browser.networkstreaming.NetworkStreamingScreen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FrameHomeTab(
  onNavigateToLibrary: (initialSection: Int) -> Unit,
  onNavigateToRadar: () -> Unit,
  onNavigateToYou: () -> Unit,
  bottomContentPadding: androidx.compose.ui.unit.Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val libraryDao = koinInject<LibraryDao>()
  val watchHistoryDao = koinInject<WatchHistoryDao>()
  val libraryManager = koinInject<SmartLibraryManager>()
  val framePrefs = koinInject<FramePreferences>()

  val activeProfileId by framePrefs.activeProfileId.collectAsState()
  val autoScan by framePrefs.autoScanOnLaunch.collectAsState()
  val folders by libraryDao.observeFolders().collectAsState(initial = emptyList())
  val allMedia by libraryDao.observeAvailableMedia().collectAsState(initial = emptyList())
  val continueWatching by watchHistoryDao.observeContinueWatching(activeProfileId).collectAsState(initial = emptyList())
  val scanState by libraryManager.scanState.collectAsState()

  var showDirectUrlDialog by remember { mutableStateOf(false) }

  // Incremental startup scan once per session when folders exist
  var initialScanTriggered by remember { mutableStateOf(false) }
  LaunchedEffect(folders.size, autoScan) {
    if (autoScan && folders.isNotEmpty() && !initialScanTriggered) {
      initialScanTriggered = true
      libraryManager.scanAllFolders()
    }
  }

  val addFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        scope.launch {
          libraryManager.addSelectedFolder(uri).onSuccess {
            libraryManager.scanAllFolders()
          }
        }
      }
    }

  val openSingleVideoLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        libraryManager.launchDirectUri(context, uri)
      }
    }

  val movies = remember(allMedia) { allMedia.filter { it.mediaKind == LocalMediaKind.MOVIE.name } }
  val episodes = remember(allMedia) { allMedia.filter { it.mediaKind == LocalMediaKind.EPISODE.name } }
  val seriesGroups =
    remember(episodes) {
      episodes
        .groupBy { it.seriesTmdbId?.toString() ?: it.title.lowercase() }
        .values
        .mapNotNull { eps -> eps.firstOrNull()?.let { it to eps.size } }
    }
  val topHighlights =
    remember(movies) {
      movies.filter { it.voteAverage >= 6.5 }.sortedByDescending { it.voteAverage }.take(12)
    }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "Frame",
        showBrandMark = true,
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
        actions = {
          IconButton(onClick = { scope.launch { libraryManager.scanAllFolders() } }) {
            Icon(Icons.RoundedFilled.Refresh, contentDescription = "Refresh Library")
          }
        },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(bottom = bottomContentPadding + 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (scanState.isScanning) {
        item {
          Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
              text = scanState.statusMessage,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      // Quick Entry Actions (Open Video, Play URL, Network Shares, Add Folder)
      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilledTonalButton(
            onClick = { openSingleVideoLauncher.launch(arrayOf("video/*")) },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
          ) {
            Icon(Icons.RoundedFilled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open File", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = { showDirectUrlDialog = true },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
          ) {
            Icon(Icons.RoundedFilled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Stream URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = { backStack.navigateTo(NetworkStreamingScreen) },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.RoundedFilled.Language, contentDescription = "Network Shares", modifier = Modifier.size(18.dp))
          }
        }
      }

      // Continue Watching
      if (continueWatching.isNotEmpty()) {
        item {
          FrameSectionHeader(
            title = "Continue Watching",
            eyebrow = "Resume",
            actionLabel = "History",
            onActionClick = { onNavigateToLibrary(3) },
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(continueWatching, key = { it.mediaKey }) { progress ->
              FrameContinueWatchingCard(
                item = progress,
                onClick = {
                  scope.launch {
                    val local = libraryDao.getMediaByUri(progress.documentUri)
                    if (local != null && local.available) {
                      libraryManager.launchPlayback(context, local)
                    } else {
                      libraryManager.launchDirectUri(context, progress.documentUri.toUri(), progress.title)
                    }
                  }
                },
              )
            }
          }
        }
      }

      // First-run meaningful empty state when no folders or media exist yet
      if (folders.isEmpty() && allMedia.isEmpty()) {
        item {
          FrameEmptyState(
            title = "Your private cinema, ready to watch",
            message = "Select a folder on your device containing movies or TV episodes. Frame organizes your library automatically with posters, seasons, and resume playback — keeping camera and personal videos untouched.",
            primaryActionLabel = "Select Media Folder",
            onPrimaryAction = { addFolderLauncher.launch(null) },
            secondaryActionLabel = "Explore Cinema Radar",
            onSecondaryAction = onNavigateToRadar,
          )
        }
      } else {
        // Quick Library Entry Tiles (Movies & TV Shows)
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            LibraryCounterTile(
              label = "Movies",
              count = movies.size,
              onClick = { onNavigateToLibrary(0) },
              modifier = Modifier.weight(1f),
            )
            LibraryCounterTile(
              label = "TV Shows",
              count = seriesGroups.size,
              onClick = { onNavigateToLibrary(1) },
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Recently Added
        if (allMedia.isNotEmpty()) {
          item {
            FrameSectionHeader(
              title = "Recently Added",
              eyebrow = "Local Library",
              actionLabel = "Library",
              onActionClick = { onNavigateToLibrary(0) },
            )
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              items(allMedia.take(15), key = { it.id }) { media ->
                val subtitle =
                  if (media.mediaKind == LocalMediaKind.EPISODE.name && media.seasonNumber != null && media.episodeNumber != null) {
                    "S%02dE%02d".format(media.seasonNumber, media.episodeNumber)
                  } else {
                    media.releaseDate?.take(4) ?: media.parsedYear?.toString() ?: "Local"
                  }
                FramePosterCard(
                  title = media.title,
                  subtitle = subtitle,
                  posterUrl = FrameTmdbClient.posterUrl(media.posterPath),
                  badgeText = if (media.tmdbId == null) "Local" else null,
                  rating = media.voteAverage.takeIf { it > 0.1 },
                  onClick = {
                    if (media.mediaKind == LocalMediaKind.EPISODE.name) {
                      backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = media.seriesTmdbId, localSeriesTitle = media.title))
                    } else {
                      backStack.navigateTo(FrameMovieDetailScreen(tmdbId = media.tmdbId, localMediaId = media.id))
                    }
                  },
                  modifier = Modifier.width(126.dp),
                )
              }
            }
          }
        }

        // Personalized Library Highlights (from locally available high-rated movies)
        if (topHighlights.isNotEmpty()) {
          item {
            FrameSectionHeader(
              title = "Top Rated in Your Library",
              eyebrow = "Highlights",
            )
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              items(topHighlights, key = { "hl_${it.id}" }) { movie ->
                FramePosterCard(
                  title = movie.title,
                  subtitle = movie.genresCsv.substringBefore(",").ifBlank { movie.releaseDate?.take(4).orEmpty() },
                  posterUrl = FrameTmdbClient.posterUrl(movie.posterPath),
                  rating = movie.voteAverage,
                  onClick = { backStack.navigateTo(FrameMovieDetailScreen(tmdbId = movie.tmdbId, localMediaId = movie.id)) },
                  modifier = Modifier.width(126.dp),
                )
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
}

@Composable
private fun LibraryCounterTile(
  label: String,
  count: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val radius = rememberFrameCornerRadius()
  Surface(
    shape = RoundedCornerShape(radius),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    modifier = modifier.clip(RoundedCornerShape(radius)).clickable(onClick = onClick),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
      Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.height(2.dp))
      Text(
        text = "$count",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

