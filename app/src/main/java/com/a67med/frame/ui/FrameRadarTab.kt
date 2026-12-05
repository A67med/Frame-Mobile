/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.gyrolet.mpvrx.ui.theme.LocalMediaStatusColors
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.discovery.RadarTitleItem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.koin.compose.koinInject

private enum class RadarCategory(val label: String) {
  TRENDING("Trending"),
  DIGITAL("Digital"),
  UPCOMING("Upcoming"),
}

@Composable
fun FrameRadarTab(onOpenMetadataSettings: () -> Unit, bottomContentPadding: Dp) {
  val backStack = LocalBackStack.current
  val radar = koinInject<RadarRepository>()
  val prefs = koinInject<FramePreferences>()
  val tmdbKey by prefs.tmdbApiKey.collectAsState()
  val offline by prefs.offlineModeOnly.collectAsState()
  var category by rememberSaveable { mutableStateOf(RadarCategory.TRENDING) }
  var mediaFilter by rememberSaveable { mutableStateOf("all") }
  var digitalUpcoming by rememberSaveable { mutableStateOf(false) }
  var filterOpen by remember { mutableStateOf(false) }

  val query = Triple(category, mediaFilter.takeUnless { category == RadarCategory.DIGITAL }, digitalUpcoming)
  var titles by remember(query, tmdbKey, offline) { mutableStateOf<List<RadarTitleItem>>(emptyList()) }
  var page by remember(query, tmdbKey, offline) { mutableIntStateOf(1) }
  var totalPages by remember(query, tmdbKey, offline) { mutableIntStateOf(1) }
  var retry by remember(query, tmdbKey, offline) { mutableIntStateOf(0) }
  var loading by remember(query, tmdbKey, offline) { mutableStateOf(true) }
  var cached by remember(query, tmdbKey, offline) { mutableStateOf(false) }
  var error by remember(query, tmdbKey, offline) { mutableStateOf<String?>(null) }

  LaunchedEffect(query, tmdbKey, offline, page, retry) {
    loading = true
    error = null
    val result = when (category) {
      RadarCategory.TRENDING -> radar.fetchTrending(mediaFilter, page, forceRefresh = retry > 0)
      RadarCategory.DIGITAL -> radar.fetchGlobalDigitalReleases(upcoming = digitalUpcoming, page = page, forceRefresh = retry > 0)
      RadarCategory.UPCOMING -> radar.fetchUpcoming(mediaFilter = mediaFilter, page = page, forceRefresh = retry > 0)
    }
    currentCoroutineContext().ensureActive()
    result.onSuccess {
      titles = (if (page > 1) titles + it.items else it.items).distinctBy(RadarTitleItem::uniqueKey)
      totalPages = it.totalPages
      cached = it.fromCache
    }.onFailure { error = it.message ?: "Couldn’t load titles" }
    loading = false
  }

  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    topBar = {
      FrameBrandTopBar(
        title = "Radar",
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
        actions = {
          Box {
            IconButton(onClick = { filterOpen = true }) {
              Icon(Icons.RoundedFilled.Tune, contentDescription = "Filter Radar")
            }
            DropdownMenu(expanded = filterOpen, onDismissRequest = { filterOpen = false }) {
              if (category == RadarCategory.DIGITAL) {
                for ((upcoming, label) in listOf(false to "Recent digital dates", true to "Upcoming digital dates")) {
                  DropdownMenuItem(
                    text = { Text(label, color = if (upcoming == digitalUpcoming) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                    onClick = {
                      digitalUpcoming = upcoming
                      filterOpen = false
                    },
                  )
                }
              } else {
                for ((type, label) in listOf("all" to "All titles", "movie" to "Movies", "tv" to "TV shows")) {
                  DropdownMenuItem(
                    text = { Text(label, color = if (mediaFilter == type) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                    onClick = {
                      mediaFilter = type
                      filterOpen = false
                    },
                  )
                }
              }
            }
          }
        },
      )
    },
  ) { padding ->
    Column(Modifier.fillMaxSize().padding(padding)) {
      FrameFilterChipsRow(RadarCategory.entries.map { it to it.label }, category, { category = it })
      if (loading && titles.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
      } else if (tmdbKey.isBlank() && titles.isEmpty() && !cached) {
        FrameEmptyState(
          title = "Explore Radar",
          message = "Connect TMDB to see trending, digital, and upcoming titles.",
          primaryActionLabel = "Connect TMDB",
          onPrimaryAction = onOpenMetadataSettings,
        )
      } else if (titles.isEmpty()) {
        FrameEmptyState(
          title = if (error != null) "Radar couldn’t refresh" else "No titles in this view",
          message = error ?: "Try a different filter or check again later.",
          primaryActionLabel = "Refresh",
          onPrimaryAction = { retry++ },
        )
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(106.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 20.dp),
        ) {
          val feature = titles.firstOrNull { it.backdropPath != null } ?: titles.first()
          item(key = "featured", span = { GridItemSpan(maxLineSpan) }) {
            val date = feature.displayDate.ifBlank { feature.releaseDateIso.orEmpty() }
            val meta = listOf(category.label, feature.releaseKindLabel, date).filter(String::isNotBlank).joinToString(" · ")
            FrameFeature(feature.title, meta, feature.overview,
              FrameTmdbClient.backdropUrl(feature.backdropPath) ?: FrameTmdbClient.posterUrl(feature.posterPath)) {
              TextButton(onClick = { backStack.navigateTo(if (feature.mediaType == "tv") FrameSeriesDetailScreen(seriesTmdbId = feature.tmdbId)
                else FrameMovieDetailScreen(tmdbId = feature.tmdbId)) }) { Text("Details") }
            }
          }
          if (cached) item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Cached results", color = LocalMediaStatusColors.current?.cached ?: MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
          }
          items(titles.filterNot { it.uniqueKey == feature.uniqueKey }, key = RadarTitleItem::uniqueKey) { title ->
            FramePosterCard(
              title = title.title,
              subtitle = if (category == RadarCategory.TRENDING) title.releaseDateIso?.take(4).orEmpty()
              else title.displayDate.ifBlank { title.releaseDateIso.orEmpty() },
              posterUrl = FrameTmdbClient.posterUrl(title.posterPath, "w342"),
              onClick = {
                backStack.navigateTo(
                  if (title.mediaType == "tv") FrameSeriesDetailScreen(seriesTmdbId = title.tmdbId)
                  else FrameMovieDetailScreen(tmdbId = title.tmdbId),
                )
              },
            )
          }
          if (error != null || page < totalPages || loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator()
                else TextButton(onClick = { if (error == null) page++ else retry++ }) {
                  Text(if (error == null) "Load more" else "Retry")
                }
              }
            }
          }
        }
      }
    }
  }
}
