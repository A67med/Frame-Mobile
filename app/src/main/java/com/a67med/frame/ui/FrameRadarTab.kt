/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.discovery.RadarTitleItem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.koin.compose.koinInject
import kotlin.math.abs

private enum class RadarCategory(val label: String) {
  TRENDING("Trending"),
  DIGITAL("Digital"),
  UPCOMING("Upcoming"),
}

@Composable
fun FrameRadarTab(
  onOpenMetadataSettings: () -> Unit,
  bottomContentPadding: Dp,
) {
  val backStack = LocalBackStack.current
  val radar = koinInject<RadarRepository>()
  val prefs = koinInject<FramePreferences>()
  val haptics = rememberAppHaptics()
  val reduceMotion = AppMotion.shouldReduceMotion()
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
  var isStaleFallback by remember(query, tmdbKey, offline) { mutableStateOf(false) }
  var error by remember(query, tmdbKey, offline) { mutableStateOf<String?>(null) }

  LaunchedEffect(query, tmdbKey, offline, page, retry) {
    loading = true
    error = null
    val result =
      when (category) {
        RadarCategory.TRENDING -> radar.fetchTrending(mediaFilter, page, forceRefresh = retry > 0)
        RadarCategory.DIGITAL -> radar.fetchGlobalDigitalReleases(upcoming = digitalUpcoming, page = page, forceRefresh = retry > 0)
        RadarCategory.UPCOMING -> radar.fetchUpcoming(mediaFilter = mediaFilter, page = page, forceRefresh = retry > 0)
      }
    currentCoroutineContext().ensureActive()
    result
      .onSuccess {
        titles = (if (page > 1) titles + it.items else it.items).distinctBy(RadarTitleItem::uniqueKey)
        totalPages = it.totalPages
        isStaleFallback = it.isStaleFallback
      }.onFailure { error = it.message ?: "Couldn’t load titles" }
    loading = false
  }

  val featuredItems =
    remember(titles) {
      val withBackdrops = titles.filter { !it.backdropPath.isNullOrBlank() }
      (if (withBackdrops.isNotEmpty()) withBackdrops else titles).take(6)
    }
  val featuredKeys = remember(featuredItems) { featuredItems.map { it.uniqueKey }.toSet() }
  val gridItems = remember(titles, featuredKeys) { titles.filterNot { it.uniqueKey in featuredKeys } }
  val hasHeroBackdrop = featuredItems.isNotEmpty()
  val hasCustomFilter =
    (category == RadarCategory.DIGITAL && digitalUpcoming) ||
      (category != RadarCategory.DIGITAL && mediaFilter != "all")

  val sectionHeading =
    when (category) {
      RadarCategory.TRENDING -> "Trending Now"
      RadarCategory.DIGITAL -> if (digitalUpcoming) "Upcoming Digital Releases" else "New Digital Releases"
      RadarCategory.UPCOMING -> "Coming Soon"
    }

  val statusTopInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)

  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
  ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
      if (loading && titles.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      } else if (tmdbKey.isBlank() && titles.isEmpty()) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .windowInsetsPadding(statusTopInsets)
              .padding(top = 64.dp),
        ) {
          FrameEmptyState(
            icon = Icons.RoundedFilled.Explore,
            title = "Explore Radar",
            message = "Connect TMDB to discover trending films, global digital releases, and upcoming premieres.",
            primaryActionLabel = "Connect TMDB",
            onPrimaryAction = onOpenMetadataSettings,
          )
        }
      } else if (titles.isEmpty()) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .windowInsetsPadding(statusTopInsets)
              .padding(top = 64.dp),
        ) {
          FrameEmptyState(
            icon = if (error != null) Icons.RoundedFilled.Warning else Icons.RoundedFilled.Explore,
            title = if (error != null) "Radar couldn’t refresh" else "No titles in this view",
            message = error ?: "Try a different filter or check again later.",
            primaryActionLabel = "Refresh",
            onPrimaryAction = { retry++ },
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(106.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = bottomContentPadding + 22.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          // Edge-to-edge swipeable Featured Movie Carousel extending behind status bar
          item(key = "featured_carousel", span = { GridItemSpan(maxLineSpan) }) {
            RadarFeaturedCarousel(
              items = featuredItems,
              category = category,
              onOpenDetails = { item ->
                backStack.navigateTo(
                  if (item.mediaType == "tv") {
                    FrameSeriesDetailScreen(seriesTmdbId = item.tmdbId)
                  } else {
                    FrameMovieDetailScreen(tmdbId = item.tmdbId)
                  },
                )
              },
            )
          }

          // Contextual section heading + subtle offline/stale chip ONLY when offline or stale fallback
          item(key = "section_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = sectionHeading,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (offline || isStaleFallback) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                  Text(
                    text = if (offline) "Offline" else "Saved copy",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }

          items(
            items = if (gridItems.isNotEmpty()) gridItems else titles,
            key = RadarTitleItem::uniqueKey,
          ) { title ->
            Box(modifier = Modifier.padding(horizontal = 0.dp)) {
              // Grid padding applied cleanly per item via horizontal margins is avoided by wrapping in outer row?
              // Use direct padding only on outer edges? No: LazyVerticalGrid has horizontal spacing, so add horizontal padding
              // cleanly on the card container!
              FramePosterCard(
                title = title.title,
                subtitle =
                  if (category == RadarCategory.TRENDING) {
                    title.releaseDateIso?.take(4).orEmpty()
                  } else {
                    title.displayDate.ifBlank { title.releaseDateIso.orEmpty() }
                  },
                posterUrl = FrameTmdbClient.posterUrl(title.posterPath, "w342"),
                rating = title.voteAverage.takeIf { it > 0.1 },
                sharedElementKey = "poster-${title.mediaType}-${title.tmdbId}",
                onClick = {
                  backStack.navigateTo(
                    if (title.mediaType == "tv") {
                      FrameSeriesDetailScreen(seriesTmdbId = title.tmdbId)
                    } else {
                      FrameMovieDetailScreen(tmdbId = title.tmdbId)
                    },
                  )
                },
                modifier = Modifier.padding(horizontal = 6.dp),
              )
            }
          }

          if (error != null || page < totalPages || loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              Box(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                if (loading) {
                  CircularProgressIndicator(modifier = Modifier.size(28.dp))
                } else {
                  TextButton(onClick = { if (error == null) page++ else retry++ }) {
                    Text(if (error == null) "Load more" else "Retry")
                  }
                }
              }
            }
          }
        }
      }

      // Floating Adaptive Glass category pills + circular glass Filters button overlaid at top
      Row(
        modifier =
          Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .windowInsetsPadding(statusTopInsets)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          RadarCategory.entries.forEach { cat ->
            val selected = category == cat
            val pillBg by animateColorAsState(
              targetValue =
                when {
                  selected -> MaterialTheme.colorScheme.primary
                  hasHeroBackdrop -> Color.Black.copy(alpha = 0.42f)
                  else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
              animationSpec = tween(if (reduceMotion) 0 else 180),
              label = "radar_pill_bg",
            )
            val pillFg by animateColorAsState(
              targetValue =
                when {
                  selected -> MaterialTheme.colorScheme.onPrimary
                  hasHeroBackdrop -> Color.White
                  else -> MaterialTheme.colorScheme.onSurface
                },
              animationSpec = tween(if (reduceMotion) 0 else 180),
              label = "radar_pill_fg",
            )
            FrameAdaptiveGlassSurface(
              shape = CircleShape,
              containerColor = pillBg,
              onDarkBackdrop = !selected && hasHeroBackdrop,
              borderColor = if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
              modifier =
                Modifier.selectable(
                  selected = selected,
                  role = Role.Tab,
                  onClick = {
                    if (!selected) haptics.selection(true)
                    category = cat
                  },
                ),
            ) {
              Text(
                text = cat.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = pillFg,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
              )
            }
          }
        }

        // Circular Adaptive Glass Filters button
        Box {
          val filterInteraction = remember { MutableInteractionSource() }
          Box(
            modifier =
              Modifier
                .size(44.dp)
                .appPressFeedback(filterInteraction, enabled = true, pressedScale = 0.92f, reduceMotion = reduceMotion),
            contentAlignment = Alignment.Center,
          ) {
            FrameAdaptiveGlassSurface(
              shape = CircleShape,
              containerColor =
                if (hasCustomFilter) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHigh
                },
              onDarkBackdrop = !hasCustomFilter && hasHeroBackdrop,
              modifier =
                Modifier
                  .size(40.dp)
                  .clickable(
                    interactionSource = filterInteraction,
                    indication = null,
                    onClick = {
                      haptics.tick()
                      filterOpen = true
                    },
                  ),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Tune,
                contentDescription = "Filter Radar",
                tint =
                  when {
                    hasCustomFilter -> MaterialTheme.colorScheme.onPrimary
                    hasHeroBackdrop -> Color.White
                    else -> MaterialTheme.colorScheme.onSurface
                  },
                modifier = Modifier.size(20.dp),
              )
            }
          }

          DropdownMenu(expanded = filterOpen, onDismissRequest = { filterOpen = false }) {
            if (category == RadarCategory.DIGITAL) {
              for ((upcoming, label) in listOf(false to "Recent digital dates", true to "Upcoming digital dates")) {
                DropdownMenuItem(
                  text = {
                    Text(
                      label,
                      color = if (upcoming == digitalUpcoming) MaterialTheme.colorScheme.primary else Color.Unspecified,
                      fontWeight = if (upcoming == digitalUpcoming) FontWeight.SemiBold else FontWeight.Normal,
                    )
                  },
                  onClick = {
                    digitalUpcoming = upcoming
                    filterOpen = false
                  },
                )
              }
            } else {
              for ((type, label) in listOf("all" to "All titles", "movie" to "Movies", "tv" to "TV shows")) {
                DropdownMenuItem(
                  text = {
                    Text(
                      label,
                      color = if (mediaFilter == type) MaterialTheme.colorScheme.primary else Color.Unspecified,
                      fontWeight = if (mediaFilter == type) FontWeight.SemiBold else FontWeight.Normal,
                    )
                  },
                  onClick = {
                    mediaFilter = type
                    filterOpen = false
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RadarFeaturedCarousel(
  items: List<RadarTitleItem>,
  category: RadarCategory,
  onOpenDetails: (RadarTitleItem) -> Unit,
) {
  if (items.isEmpty()) return
  val pagerState = rememberPagerState(initialPage = 0) { items.size }
  val colors = MaterialTheme.colorScheme
  val reduceMotion = AppMotion.shouldReduceMotion()
  val heroHeight = 420.dp

  Column(modifier = Modifier.fillMaxWidth()) {
    Box(modifier = Modifier.fillMaxWidth().height(heroHeight)) {
      HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        userScrollEnabled = items.size > 1,
        key = { index -> items[index].uniqueKey },
        modifier = Modifier.fillMaxSize(),
      ) { index ->
        val item = items[index]
        val imageUrl =
          FrameTmdbClient.backdropUrl(item.backdropPath, "w1280")
            ?: FrameTmdbClient.posterUrl(item.posterPath, "w780")
        val date = item.displayDate.ifBlank { item.releaseDateIso.orEmpty() }
        val meta =
          remember(item, category) {
            listOfNotNull(
              item.releaseKindLabel.takeIf { it.isNotBlank() } ?: category.label,
              date.takeIf { it.isNotBlank() },
              item.voteAverage.takeIf { it > 0.1 }?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)}" },
            ).joinToString(" · ")
          }

        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .clickable { onOpenDetails(item) },
        ) {
          FrameAsyncImage(
            url = imageUrl,
            contentDescription = item.title,
            placeholderColor = colors.surfaceContainerHigh,
            modifier =
              Modifier
                .fillMaxSize()
                .graphicsLayer {
                  if (!reduceMotion) {
                    val pageOffset = abs((pagerState.currentPage - index) + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    alpha = 1f - pageOffset * 0.35f
                  }
                },
          )

          // Top contrast scrim so floating Adaptive Glass pills remain crisp on bright scenes
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                  Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.56f),
                    0.55f to Color.Black.copy(alpha = 0.24f),
                    1f to Color.Transparent,
                  ),
                ),
          )

          // Bottom editorial gradient smoothly melting into page background
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.38f to Color.Transparent,
                    0.70f to colors.background.copy(alpha = 0.78f),
                    0.90f to colors.background.copy(alpha = 0.96f),
                    1f to colors.background,
                  ),
                ),
          )

          Column(
            modifier =
              Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp)
                .graphicsLayer {
                  if (!reduceMotion) {
                    val pageOffset = abs((pagerState.currentPage - index) + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    alpha = 1f - pageOffset * 0.65f
                  }
                },
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (meta.isNotBlank()) {
              Text(
                text = meta,
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text = item.title,
              style = MaterialTheme.typography.headlineLarge,
              fontFamily = app.gyrolet.mpvrx.ui.theme.fontFamilyForText(item.title),
              fontWeight = FontWeight.Medium,
              color = colors.onBackground,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (item.overview.isNotBlank()) {
              Text(
                text = item.overview,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackground.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.height(4.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Button(
                onClick = { onOpenDetails(item) },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                  ),
              ) {
                Text(
                  text = if (item.mediaType == "tv") "Explore Series" else "Explore Film",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
      }

      if (items.size > 1) {
        Row(
          modifier =
            Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 18.dp, bottom = 36.dp),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(items.size) { dotIndex ->
            val active = pagerState.currentPage == dotIndex
            val dotWidth by animateDpAsState(
              targetValue = if (active) 18.dp else 6.dp,
              animationSpec = tween(if (reduceMotion) 0 else 200),
              label = "carousel_dot_w",
            )
            Box(
              modifier =
                Modifier
                  .height(6.dp)
                  .width(dotWidth)
                  .clip(CircleShape)
                  .background(
                    if (active) colors.primary else colors.onBackground.copy(alpha = 0.28f),
                  ),
            )
          }
        }
      }
    }
  }
}
