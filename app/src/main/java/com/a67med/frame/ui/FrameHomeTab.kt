/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import com.a67med.frame.library.localShowNameKey
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FrameHomeTab(
  onNavigateToLibrary: (Int) -> Unit,
  onNavigateToRadar: () -> Unit,
  bottomContentPadding: Dp,
  showRadarTab: Boolean = true,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val library = koinInject<LibraryDao>()
  val manager = koinInject<SmartLibraryManager>()
  val folders by remember(library) { library.observeFolders() }.collectAsState(initial = emptyList())
  val allSeries by remember(library) { library.observeAllSeries() }.collectAsState(initial = emptyList())
  val seriesByTmdb = remember(allSeries) { allSeries.associateBy { it.tmdbId } }
  val mediaState by remember(library) {
    library.observeAvailableMedia().map(::homeContent).flowOn(Dispatchers.Default)
  }.collectAsState(initial = null)
  val unfinished by remember(manager) { manager.observeContinueWatching() }.collectAsState(initial = emptyList())
  val unfinishedByUri = remember(unfinished) { unfinished.associateBy { it.documentUri } }
  val scan = manager.scanState.collectAsState()
  val scanning by remember(scan) { derivedStateOf { scan.value.isScanning } }
  val scanError by remember(scan) { derivedStateOf { scan.value.lastError } }
  val spacing = rememberFrameSpacingScale()
  val reduceMotion = app.gyrolet.mpvrx.ui.theme.AppMotion.shouldReduceMotion()
  var streamDialog by remember { mutableStateOf(false) }

  val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) manager.launchPickedVideo(context, uri)
  }

  val newTitles = mediaState?.newest.orEmpty()
  val featured = remember(mediaState, unfinished) {
    val resume = unfinished.mapNotNull { entry -> mediaState?.byUri?.get(entry.documentUri) }
    (resume + newTitles.sortedByDescending { it.backdropPath != null }).distinctBy { it.id }.take(5)
  }

  val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding + 20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp * spacing),
  ) {
    item(key = "feature", contentType = "feature") {
      Box(Modifier.fillMaxWidth()) {
        if (featured.isNotEmpty()) {
          Column {
            val pages = rememberPagerState { featured.size }
            HorizontalPager(pages, key = { featured[it].id }, userScrollEnabled = featured.size > 1) { index ->
              val movie = featured[index]
              val resume = unfinishedByUri[movie.documentUri]
              val playable by produceState(movie.available, movie.documentUri) { value = manager.canPlayIndexed(movie.documentUri) }
              val meta =
                remember(movie) {
                  listOfNotNull(
                    movie.releaseDate?.take(4) ?: movie.parsedYear?.toString(),
                    movie.episodeNumber?.let { "Episode $it" },
                    movie.runtimeMinutes?.takeIf { it > 0 }?.let { "$it min" },
                    movie.genresCsv.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
                  ).joinToString(" · ")
                }
              FrameFeature(movie.title, meta, movie.overview,
                FrameTmdbClient.backdropUrl(movie.stillPath ?: movie.backdropPath) ?: FrameTmdbClient.posterUrl(movie.posterPath), movie.documentUri,
                minHeight = topInset + 300.dp, contentTop = topInset + 88.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (playable) Button(onClick = { scope.launch {
                    if (resume != null) manager.launchHistory(context, resume) else manager.launchPlayback(context, movie)
                  } }) {
                    Icon(Icons.RoundedFilled.PlayArrow, null, Modifier.size(18.dp))
                    Text(if (resume != null) "Resume" else "Play", Modifier.padding(start = 4.dp))
                  }
                  TextButton(onClick = { backStack.navigateTo(movie.detailsScreen()) }) { Text("Details") }
                }
              }
            }
            if (featured.size > 1) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
              repeat(featured.size) { index ->
                val active = index == pages.currentPage
                val dotWidth by androidx.compose.animation.core.animateDpAsState(
                  targetValue = if (active) 16.dp else 5.dp,
                  animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(180),
                  label = "home_hero_dot",
                )
                Box(Modifier.size(dotWidth, 5.dp).background(
                  if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
              }
            }
          }
        } else {
          Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 20.dp, end = 20.dp, top = topInset + 80.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mediaState == null || scanning) {
              Text("Scanning your library…", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
              Text("Start your library", style = MaterialTheme.typography.headlineMedium)
              Text(if (folders.isEmpty()) "Choose the folders that hold your movies and TV shows."
                else "Frame hasn’t found videos in your source folders.", color = MaterialTheme.colorScheme.onSurfaceVariant)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { backStack.navigateTo(FrameSourceFoldersScreen) }) {
                  Text(if (folders.isEmpty()) "Choose folders" else "Manage folders")
                }
                if (showRadarTab) {
                  TextButton(onClick = onNavigateToRadar) { Text("Explore Radar") }
                }
              }
            }
          }
        }
        HomeOverlay(topInset = topInset, onSearch = { backStack.navigateTo(FrameSearchScreen) })
      }
    }
    item(key = "quick_actions", contentType = "quick_actions") {
      val frameColors = com.a67med.frame.theme.FrameTheme.colors
      Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (file in listOf(true, false)) {
          val cardInteraction = remember { MutableInteractionSource() }
          Surface(
            onClick = { if (file) filePicker.launch(arrayOf("video/*")) else streamDialog = true },
            interactionSource = cardInteraction,
            modifier = Modifier.weight(1f).appPressFeedback(cardInteraction, pressedScale = 0.97f, reduceMotion = reduceMotion),
            shape = com.a67med.frame.theme.FrameRadius.CardShape,
            color = frameColors.surfacePanel,
            border = androidx.compose.foundation.BorderStroke(1.dp, frameColors.borderSubtle),
          ) {
            Row(
              Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                if (file) Icons.RoundedFilled.FolderOpen else Icons.RoundedFilled.Link,
                null,
                Modifier.size(18.dp),
                tint = frameColors.iconPrimary,
              )
              Text(
                if (file) "Open file" else "Stream URL",
                style = MaterialTheme.typography.labelLarge,
                color = frameColors.textPrimary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
    val showScanBanner = (scanning && featured.isNotEmpty()) || scanError != null
    if (showScanBanner) {
      item(key = "scan_status", contentType = "scan_status") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (scanning && featured.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
          scanError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      }
    }
    if (unfinished.isNotEmpty()) {
      item(key = "continue_watching", contentType = "continue_watching") {
        FrameSectionHeader("Continue watching", actionLabel = "History", onActionClick = { onNavigateToLibrary(2) })
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(unfinished, key = { it.mediaKey }, contentType = { "continue_card" }) { item ->
            FrameContinueWatchingCard(item = item, onClick = {
              scope.launch { manager.launchHistory(context, item) }
            })
          }
        }
      }
    }
    if (newTitles.isNotEmpty()) {
      item(key = "recently_added", contentType = "recently_added") {
        FrameSectionHeader("Recently added", actionLabel = "Library", onActionClick = { onNavigateToLibrary(0) })
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(newTitles, key = { it.id }, contentType = { "poster_card" }) { item ->
            val isEpisode = item.mediaKind == LocalMediaKind.EPISODE.name
            val series = if (isEpisode) item.seriesTmdbId?.let(seriesByTmdb::get) else null
            val saved = unfinishedByUri[item.documentUri]
            val sharedKey =
              if (!isEpisode) "poster-movie-${item.tmdbId?.takeIf { it > 0 } ?: item.id}" else null
            FrameLocalPosterCard(
              media = item,
              title = series?.title ?: item.title,
              posterPath = series?.posterPath ?: item.posterPath,
              progress = saved?.posterProgress(),
              sharedElementKey = sharedKey,
              onClick = { backStack.navigateTo(item.detailsScreen()) },
              modifier = Modifier.width(118.dp),
            )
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

@Composable
private fun HomeOverlay(
  topInset: Dp,
  onSearch: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val interactions = remember { MutableInteractionSource() }
  Box(Modifier.fillMaxWidth()) {
    // Fade the artwork behind the status icons and the two controls.
    Spacer(Modifier.fillMaxWidth()
      .height(topInset + 76.dp)
      .background(Brush.verticalGradient(listOf(colors.background.copy(alpha = 0.78f), Color.Transparent))))
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
      .padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically) {
      FrameMark(Modifier.size(38.dp).semantics { contentDescription = "Frame" })
      IconButton(onClick = onSearch, interactionSource = interactions,
        modifier = Modifier.size(48.dp).searchSurfaceTransition().appPressFeedback(interactions, pressedScale = 0.92f),
        shape = CircleShape, colors = IconButtonDefaults.iconButtonColors(
          containerColor = colors.surfaceContainerHigh.copy(alpha = 0.94f), contentColor = colors.onSurface,
        )) { Icon(Icons.RoundedFilled.Search, "Search", Modifier.size(22.dp)) }
    }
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
