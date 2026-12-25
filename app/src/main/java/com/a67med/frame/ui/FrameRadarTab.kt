/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.discovery.RadarTitleItem
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameDropdownMenu
import com.a67med.frame.theme.FrameDropdownMenuItem
import com.a67med.frame.theme.FrameErrorState
import com.a67med.frame.theme.FrameLoadingState
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameToolButton
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.PosterBadges
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.koin.compose.koinInject
import java.util.Locale

private val PageMargin = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameRadarTab(
  onOpenMetadataSettings: () -> Unit,
  bottomContentPadding: Dp,
) {
  val backStack = LocalBackStack.current
  val feed = koinInject<FrameRadarFeed>()
  val preferences = koinInject<FramePreferences>()
  val state by feed.state.collectAsState()
  val library by koinInject<FrameLibraryStore>().snapshot.collectAsState()
  val key by preferences.tmdbApiKey.collectAsState()
  val offline by preferences.offlineModeOnly.collectAsState()
  val snackbar = remember { SnackbarHostState() }
  val actions = rememberFrameMediaActions(snackbar)
  val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val query = state.query
  val gridState = rememberLazyGridState()
  var shownQuery by remember { mutableStateOf(query) }

  LaunchedEffect(feed) { feed.onShown() }
  LaunchedEffect(query) {
    if (shownQuery != query) gridState.scrollToItem(0)
    shownQuery = query
  }
  LaunchedEffect(gridState, feed) {
    snapshotFlow { gridState.layoutInfo.let { it.totalItemsCount > 0 && (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 9 } }
      .distinctUntilChanged()
      .filter { it }
      .collect { feed.loadMore() }
  }
  // A page that adds nothing new leaves the end in view, so the next one has to be asked for here.
  LaunchedEffect(state.page) {
    if ((gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= gridState.layoutInfo.totalItemsCount - 9 && state.page in 1..8) feed.loadMore()
  }

  fun open(item: RadarTitleItem) {
    backStack.navigateTo(if (item.mediaType == "tv") FrameSeriesDetailScreen(seriesTmdbId = item.tmdbId) else FrameMovieDetailScreen(tmdbId = item.tmdbId))
  }

  val featured = remember(state.titles) { state.titles.filter { !it.backdropPath.isNullOrBlank() }.take(6) }
  val rest = remember(state.titles, featured) { state.titles.filterNot { it in featured } }

  Box(Modifier.fillMaxSize().background(FrameTheme.colors.background)) {
    when {
      state.titles.isEmpty() ->
        Box(Modifier.fillMaxSize().padding(top = topInset + FrameSizes.TopBarHeight, bottom = bottomContentPadding), contentAlignment = Alignment.Center) {
          when {
            state.isLoading -> FrameLoadingState()
            key.isBlank() ->
              FrameEmptyState(
                icon = Icons.RoundedFilled.Explore,
                title = "See what’s new",
                message = "Radar lists trending films and shows, new digital releases and what is coming. It needs a free TMDB key.",
                primaryActionLabel = "Set up TMDB",
                onPrimaryAction = onOpenMetadataSettings,
              )
            state.error != null -> FrameErrorState("Radar couldn’t refresh", state.error.orEmpty(), onRetry = feed::retry)
            else -> FrameEmptyState(icon = Icons.RoundedFilled.Explore, title = "Nothing here right now", message = "TMDB lists no titles for this view. Try another one.")
          }
        }
      else -> {
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
          isRefreshing = state.isLoading && state.page > 0 && !gridState.canScrollBackward,
          onRefresh = feed::refresh,
          state = pull,
          indicator = {
            PullToRefreshDefaults.Indicator(
              state = pull,
              isRefreshing = state.isLoading && state.page > 0 && !gridState.canScrollBackward,
              containerColor = FrameTheme.colors.surfaceElevated,
              color = FrameTheme.colors.accent,
              modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset + FrameSizes.TopBarHeight),
            )
          },
        ) {
          RadarGrid(
            state = state,
            featured = featured,
            rest = rest,
            library = library,
            gridState = gridState,
            isOffline = offline,
            topInset = topInset,
            bottomPadding = bottomContentPadding,
            onOpen = ::open,
            onPlay = { actions.play(it) },
            onRetry = feed::retry,
          )
        }
      }
    }
    RadarBar(query, gridState, hasHero = featured.isNotEmpty(), onSelect = feed::select)
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomContentPadding))
  }
}

@Composable
private fun RadarGrid(
  state: RadarPage,
  featured: List<RadarTitleItem>,
  rest: List<RadarTitleItem>,
  library: LibrarySnapshot,
  gridState: LazyGridState,
  isOffline: Boolean,
  topInset: Dp,
  bottomPadding: Dp,
  onOpen: (RadarTitleItem) -> Unit,
  onPlay: (LibraryMediaEntity) -> Unit,
  onRetry: () -> Unit,
) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(106.dp),
    state = gridState,
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    contentPadding = PaddingValues(start = PageMargin, end = PageMargin, bottom = bottomPadding + 24.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    item(key = "hero", span = { GridItemSpan(maxLineSpan) }, contentType = "hero") {
      if (featured.isEmpty()) {
        Box(Modifier.padding(top = topInset + FrameSizes.TopBarHeight))
      } else {
        Box(Modifier.reachEdges(PageMargin)) {
          HeroPager(featured, { it.uniqueKey }, topInset) { item, offset ->
            val local = if (item.mediaType == "movie") library.movieByTmdbId(item.tmdbId) else null
            HeroStage(
              imageUrl = FrameTmdbClient.backdropUrl(item.backdropPath, "w1280") ?: FrameTmdbClient.posterUrl(item.posterPath, "w780"),
              // The heading of the list says what these are, so the large ones only add what is special about them.
              reason =
                when {
                  item.isIn(library) -> "In your library"
                  state.query.category == RadarCategory.TRENDING -> "No. ${state.titles.indexOf(item) + 1} this week"
                  else -> null
                },
              title = item.title,
              facts = listOfNotNull(if (item.mediaType == "tv") "TV show" else "Movie", item.dateLine(state.query), item.ratingLine()).joinToString(" · "),
              overview = item.overview,
              offset = offset,
              scrolled = { if (gridState.firstVisibleItemIndex == 0) gridState.firstVisibleItemScrollOffset else 0 },
              topInset = topInset,
              onClick = { onOpen(item) },
            ) {
              if (local != null) HeroPlayButton("Play") { onPlay(local) }
              HeroDetailsButton { onOpen(item) }
            }
          }
        }
      }
    }
    item(key = "heading", span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { FrameSectionHeader(state.query.heading, horizontalPadding = 0.dp) }
        if (isOffline || state.isSavedCopy) FrameStatusLabel(if (isOffline) "Offline" else "Saved copy", FrameTone.NEUTRAL)
      }
    }
    items(rest, key = RadarTitleItem::uniqueKey, contentType = { "title" }) { item ->
      FramePosterCard(
        title = item.title,
        subtitle = listOfNotNull(item.dateLine(state.query), item.ratingLine()).joinToString(" · "),
        posterUrl = FrameTmdbClient.posterUrl(item.posterPath, "w342"),
        badges = if (item.isIn(library)) PosterBadges(PosterBadges.State.Owned) else PosterBadges.None,
        sharedElementKey = "poster-${item.mediaType}-${item.tmdbId}",
        onClick = { onOpen(item) },
        modifier = frameItemMotion(),
      )
    }
    if (state.isLoading || state.error != null) {
      item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
        if (state.isLoading) {
          FrameLoadingState()
        } else {
          FrameErrorState("Couldn’t load more", state.error.orEmpty(), onRetry = onRetry)
        }
      }
    }
  }
}

private fun RadarTitleItem.isIn(library: LibrarySnapshot): Boolean =
  if (mediaType == "tv") library.shows.containsKey("tmdb:$tmdbId") else library.movieByTmdbId(tmdbId) != null

private fun RadarTitleItem.ratingLine(): String? = voteAverage.takeIf { it > 0.1 }?.let { "★ " + String.format(Locale.US, "%.1f", it) }

/** A year is enough for what is out already; a release still to come needs its day. */
private fun RadarTitleItem.dateLine(query: RadarQuery): String? =
  (if (query.category == RadarCategory.TRENDING) releaseDateIso?.take(4) else displayDate.ifBlank { releaseDateIso })?.ifBlank { null }

@Composable
private fun RadarBar(
  query: RadarQuery,
  gridState: LazyGridState,
  hasHero: Boolean,
  onSelect: (RadarQuery) -> Unit,
) {
  val colors = FrameTheme.colors
  val solidAfter = with(LocalDensity.current) { 150.dp.toPx() }
  // Over artwork the bar turns solid once that is out of the way, and otherwise as soon as titles run below it.
  val solid by remember(gridState, solidAfter, hasHero) {
    derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > (if (hasHero) solidAfter else 0f) }
  }
  val ground by animateColorAsState(if (solid) colors.surfaceSecondary else colors.surfaceSecondary.copy(alpha = 0f), frameMotion().fade(), label = "radarBar")
  var choosing by remember { mutableStateOf(false) }
  val onArtwork = hasHero && !solid
  Row(
    Modifier
      .fillMaxWidth()
      .background(ground)
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
      .heightIn(min = FrameSizes.TopBarHeight)
      .padding(start = PageMargin, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for (category in RadarCategory.entries) {
        FrameChip(category.label, query.category == category, { onSelect(query.copy(category = category)) }, onArtwork = onArtwork)
      }
    }
    Box {
      FrameToolButton(
        Icons.RoundedFilled.FilterList,
        "Filter Radar",
        { choosing = true },
        activeCount = if (query.isNarrowed) 1 else 0,
        containerColor = if (onArtwork) colors.background.copy(alpha = 0.62f) else Color.Transparent,
      )
      FrameDropdownMenu(choosing, { choosing = false }) {
        fun choose(next: RadarQuery) {
          choosing = false
          onSelect(next)
        }
        if (query.category == RadarCategory.DIGITAL) {
          FrameDropdownMenuItem("Out now", { choose(query.copy(isUpcoming = false)) }, icon = if (!query.isUpcoming) Icons.RoundedFilled.Check else null)
          FrameDropdownMenuItem("Still to come", { choose(query.copy(isUpcoming = true)) }, icon = if (query.isUpcoming) Icons.RoundedFilled.Check else null)
        } else {
          for (media in RadarMedia.entries) {
            FrameDropdownMenuItem(media.label, { choose(query.copy(media = media)) }, icon = if (query.media == media) Icons.RoundedFilled.Check else null)
          }
        }
      }
    }
  }
}

/** Lets one item of a padded grid reach the edges of the screen. */
private fun Modifier.reachEdges(margin: Dp) =
  layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra * 2, maxWidth = constraints.maxWidth + extra * 2))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
  }
