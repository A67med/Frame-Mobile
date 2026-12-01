/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.FollowingDao
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.discovery.RadarTitleItem
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class RadarSubTab(val label: String) {
  TRENDING("Trending"),
  GLOBAL_DIGITAL("Global Digital"),
  RECENT("Recent"),
  UPCOMING("Upcoming"),
  FOLLOWED("From Followed"),
}

@Composable
fun FrameRadarTab(
  onOpenMetadataSettings: () -> Unit,
  bottomContentPadding: Dp,
) {
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val radarRepo = koinInject<RadarRepository>()
  val tmdbClient = koinInject<FrameTmdbClient>()
  val followingDao = koinInject<FollowingDao>()
  val framePrefs = koinInject<FramePreferences>()

  val activeProfileId by framePrefs.activeProfileId.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val followedPeople by followingDao.observeFollowed(activeProfileId).collectAsState(initial = emptyList())

  var selectedSubTab by rememberSaveable { mutableStateOf(RadarSubTab.TRENDING) }
  var mediaFilter by rememberSaveable { mutableStateOf("all") } // "all" | "movie" | "tv"
  var digitalUpcoming by rememberSaveable { mutableStateOf(false) }

  var itemsList by remember { mutableStateOf<List<RadarTitleItem>>(emptyList()) }
  var currentPage by remember { mutableIntStateOf(1) }
  var totalPages by remember { mutableIntStateOf(1) }
  var isLoading by remember { mutableStateOf(false) }
  var isLoadingMore by remember { mutableStateOf(false) }
  var fromCache by remember { mutableStateOf(false) }
  var coverageNote by remember { mutableStateOf<String?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  suspend fun loadPage(
    page: Int,
    append: Boolean,
  ) {
    if (append) isLoadingMore = true else isLoading = true
    errorText = null
    if (selectedSubTab == RadarSubTab.FOLLOWED) {
      val res = radarRepo.fetchFollowingFeed(activeProfileId, followedPeople)
      res
        .onSuccess { feed ->
          itemsList = feed.upcoming + feed.recent
          currentPage = 1
          totalPages = 1
          fromCache = feed.fromCache
          coverageNote = null
        }.onFailure { err -> errorText = err.message }
    } else {
      val res =
        when (selectedSubTab) {
          RadarSubTab.TRENDING -> radarRepo.fetchTrending(mediaFilter, page)
          RadarSubTab.GLOBAL_DIGITAL -> radarRepo.fetchGlobalDigitalReleases(upcoming = digitalUpcoming, page = page)
          RadarSubTab.RECENT -> radarRepo.fetchReleases(upcoming = false, mediaFilter = mediaFilter, page = page)
          RadarSubTab.UPCOMING -> radarRepo.fetchReleases(upcoming = true, mediaFilter = mediaFilter, page = page)
          RadarSubTab.FOLLOWED -> error("Handled above")
        }
      res
        .onSuccess { result ->
          val merged =
            if (append) {
              (itemsList + result.items).distinctBy { it.uniqueKey }
            } else {
              result.items.distinctBy { it.uniqueKey }
            }
          itemsList = merged
          currentPage = result.page
          totalPages = result.totalPages
          fromCache = result.fromCache
          coverageNote = result.coverageNote
        }.onFailure { err -> errorText = err.message }
    }
    isLoading = false
    isLoadingMore = false
  }

  LaunchedEffect(selectedSubTab, mediaFilter, digitalUpcoming, tmdbKey, followedPeople.size) {
    loadPage(page = 1, append = false)
  }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "Radar",
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
        actions = {
          IconButton(onClick = { scope.launch { loadPage(1, append = false) } }) {
            Icon(Icons.RoundedFilled.Refresh, contentDescription = "Refresh Radar")
          }
        },
      )
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      FrameFilterChipsRow(
        options = RadarSubTab.entries.map { it to it.label },
        selected = selectedSubTab,
        onSelected = { selectedSubTab = it },
      )

      when (selectedSubTab) {
        RadarSubTab.GLOBAL_DIGITAL -> {
          // Worldwide Digital Releases — intentionally NO region/country selector
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilterChip(
              selected = !digitalUpcoming,
              onClick = { digitalUpcoming = false },
              label = { Text("Recent Worldwide") },
            )
            FilterChip(
              selected = digitalUpcoming,
              onClick = { digitalUpcoming = true },
              label = { Text("Upcoming Worldwide") },
            )
          }
        }
        RadarSubTab.TRENDING, RadarSubTab.RECENT, RadarSubTab.UPCOMING -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf("all" to "All", "movie" to "Movies", "tv" to "TV").forEach { (key, label) ->
              FilterChip(
                selected = mediaFilter == key,
                onClick = { mediaFilter = key },
                label = { Text(label) },
              )
            }
          }
        }
        RadarSubTab.FOLLOWED -> Unit
      }

      if (fromCache) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
          Text(
            "Showing cached offline Radar data",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      if (isLoading && itemsList.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else if (!tmdbClient.hasApiKey() && itemsList.isEmpty()) {
        FrameEmptyState(
          title = "Connect TMDB to power Radar",
          message = "Add your free TMDB API key or Read Access Token in You > Metadata Services to explore trending cinema, worldwide digital releases, and upcoming films.",
          primaryActionLabel = "Open Metadata Settings",
          onPrimaryAction = onOpenMetadataSettings,
        )
      } else if (errorText != null && itemsList.isEmpty()) {
        FrameEmptyState(
          title = "Couldn't refresh Radar",
          message = errorText ?: "Network error",
          primaryActionLabel = "Retry",
          onPrimaryAction = { scope.launch { loadPage(1, append = false) } },
        )
      } else if (itemsList.isEmpty()) {
        FrameEmptyState(
          title =
            if (selectedSubTab == RadarSubTab.FOLLOWED) {
              "No followed activity yet"
            } else {
              "No verified releases in this window"
            },
          message =
            if (selectedSubTab == RadarSubTab.FOLLOWED) {
              "Follow actors, directors, and filmmakers in the Following tab to track their releases here."
            } else {
              "Try switching between Recent and Upcoming or refreshing later."
            },
        )
      } else if (selectedSubTab == RadarSubTab.GLOBAL_DIGITAL || selectedSubTab == RadarSubTab.RECENT || selectedSubTab == RadarSubTab.UPCOMING) {
        // Date-oriented list layout for Global Digital, Recent, and Upcoming releases
        LazyColumn(
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (!coverageNote.isNullOrBlank()) {
            item {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
              ) {
                Text(
                  text = coverageNote!!,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }
          }

          items(itemsList, key = { it.uniqueKey }) { item ->
            RadarReleaseRowCard(
              item = item,
              onClick = {
                if (item.mediaType == "tv") {
                  backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = item.tmdbId))
                } else {
                  backStack.navigateTo(FrameMovieDetailScreen(tmdbId = item.tmdbId))
                }
              },
            )
          }

          if (currentPage < totalPages) {
            item {
              Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (isLoadingMore) {
                  CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                  OutlinedButton(onClick = { scope.launch { loadPage(currentPage + 1, append = true) } }) {
                    Text("Load More (Page ${currentPage + 1} of $totalPages)")
                  }
                }
              }
            }
          }
        }
      } else {
        // Poster grid for Trending and Followed highlights
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 114.dp),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 24.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(itemsList, key = { it.uniqueKey }) { item ->
            val sub =
              if (item.followedPeople.isNotEmpty()) {
                item.followedPeople.joinToString(", ") { it.name }
              } else {
                item.displayDate.ifBlank { item.releaseKindLabel }
              }
            FramePosterCard(
              title = item.title,
              subtitle = sub,
              posterUrl = FrameTmdbClient.posterUrl(item.posterPath),
              badgeText = if (item.mediaType == "tv") "TV" else null,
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

          if (currentPage < totalPages) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (isLoadingMore) {
                  CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                  OutlinedButton(onClick = { scope.launch { loadPage(currentPage + 1, append = true) } }) {
                    Text("Load More")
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

@Composable
private fun RadarReleaseRowCard(
  item: RadarTitleItem,
  onClick: () -> Unit,
) {
  val radius = rememberFrameCornerRadius()
  Surface(
    shape = RoundedCornerShape(radius),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(item.posterPath, "w185"),
        contentDescription = item.title,
        modifier = Modifier.width(58.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
          buildString {
            append(item.displayDate.ifBlank { "Date TBA" })
            if (item.relativeDate.isNotBlank() && item.relativeDate != item.displayDate) {
              append(" · ")
              append(item.relativeDate)
            }
          },
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        val details =
          buildList {
            if (item.releaseKindLabel.isNotBlank()) add(item.releaseKindLabel)
            if (item.marketsCount > 0) add("${item.marketsCount} market${if (item.marketsCount == 1) "" else "s"}")
            if (item.sourceNotes.isNotEmpty()) add(item.sourceNotes.joinToString(", "))
          }
        if (details.isNotEmpty()) {
          Text(
            details.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (item.overview.isNotBlank()) {
          Text(
            item.overview,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

