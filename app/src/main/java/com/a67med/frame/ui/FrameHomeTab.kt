/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.library.localShowNameKey
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FrameHomeTab(
  onNavigateToLibrary: (Int) -> Unit,
  onNavigateToRadar: () -> Unit,
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val library = koinInject<LibraryDao>()
  val manager = koinInject<SmartLibraryManager>()
  val history = koinInject<WatchHistoryDao>()
  val folders by library.observeFolders().collectAsState(initial = emptyList())
  val media by library.observeAvailableMedia().collectAsState(initial = emptyList())
  val unfinished by history.observeContinueWatching().collectAsState(initial = emptyList())
  val scan by manager.scanState.collectAsState()
  val spacing = rememberFrameSpacingScale()
  var streamDialog by remember { mutableStateOf(false) }

  val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) manager.launchDirectUri(context, uri)
  }

  val featured = remember(media) {
    media.firstOrNull { it.mediaKind != LocalMediaKind.EPISODE.name && !it.backdropPath.isNullOrBlank() }
  }
  val newTitles = remember(media, featured) {
    val shows = localShowGroups(media).values.map { eps ->
      val newest = eps.maxOf { it.addedAt }
      val poster = eps.firstOrNull { it.seriesTmdbId != null } ?: eps.first()
      newest to poster
    }
    (media.filter { it.mediaKind != LocalMediaKind.EPISODE.name && it.id != featured?.id }.map { it.addedAt to it } +
      shows).sortedByDescending { it.first }.take(12).map { it.second }
  }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "Frame",
        showBrandMark = true,
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding + 20.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp * spacing),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(onClick = { filePicker.launch(arrayOf("video/*")) }, modifier = Modifier.weight(1f)) {
            Icon(Icons.RoundedFilled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Open file", modifier = Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(onClick = { streamDialog = true }, modifier = Modifier.weight(1f)) {
            Icon(Icons.RoundedFilled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Stream URL", modifier = Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      if (scan.isScanning || scan.lastError != null) {
        item {
          Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (scan.isScanning) LinearProgressIndicator(Modifier.fillMaxWidth())
            scan.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
          }
        }
      }
      if (unfinished.isNotEmpty()) {
        item {
          FrameSectionHeader("Continue watching", actionLabel = "History", onActionClick = { onNavigateToLibrary(2) })
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(unfinished, key = { it.mediaKey }) { item ->
              FrameContinueWatchingCard(item = item, onClick = {
                scope.launch {
                  val local = library.getMediaByUri(item.documentUri)
                  when {
                    local?.available == true -> manager.launchPlayback(context, local)
                    local == null -> manager.launchDirectUri(context, item.documentUri.toUri(), item.title)
                  }
                }
              })
            }
          }
        }
      }
      if (media.isEmpty() && !scan.isScanning) {
        item {
          Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("Start your library", style = MaterialTheme.typography.headlineMedium)
            Text(
              if (folders.isEmpty()) "Choose the folders that hold your movies and TV shows."
              else "Frame hasn’t found any videos in your source folders.",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(onClick = { backStack.navigateTo(FrameSourceFoldersScreen) }) {
                Text(if (folders.isEmpty()) "Choose folders" else "Manage folders")
              }
              TextButton(onClick = onNavigateToRadar) { Text("Explore Radar") }
            }
          }
        }
      }

      if (featured != null) {
        item {
          val shape = RoundedCornerShape(rememberFrameCornerRadius())
          Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = { backStack.navigateTo(featured.detailsScreen()) },
          ) {
            Column {
              FrameAsyncImage(
                url = FrameTmdbClient.backdropUrl(featured.backdropPath),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(2.35f).clip(shape),
              )
              Column(Modifier.padding(16.dp)) {
                Text(featured.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val year = featured.releaseDate?.take(4) ?: featured.parsedYear?.toString()
                if (year != null) Text(year, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }

      if (newTitles.isNotEmpty()) {
        item {
          FrameSectionHeader("Recently added", actionLabel = "Library", onActionClick = { onNavigateToLibrary(0) })
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(newTitles, key = { it.id }) { item ->
              FrameLocalPosterCard(
                media = item,
                onClick = { backStack.navigateTo(item.detailsScreen()) },
                modifier = Modifier.width(118.dp),
              )
            }
          }
        }
      }
    }
  }

  if (streamDialog) {
    FrameDirectUrlDialog(
      onDismiss = { streamDialog = false },
      onPlayUrl = { url, title -> manager.launchDirectUri(context, url.toUri(), title) },
    )
  }
}

internal fun LibraryMediaEntity.detailsScreen() =
  if (mediaKind == LocalMediaKind.EPISODE.name) {
    FrameSeriesDetailScreen(seriesTmdbId = seriesTmdbId, localSeriesTitle = title, localSeriesKey = localShowKey())
  } else {
    FrameMovieDetailScreen(tmdbId = tmdbId, localMediaId = id)
  }

private fun LibraryMediaEntity.localShowKey(): String? =
  if (seriesTmdbId != null) null else "local:${localShowNameKey()}"
