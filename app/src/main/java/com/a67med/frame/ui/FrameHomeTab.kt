/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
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
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowNameKey
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameVideoWidgetSelector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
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
  val haptics = rememberAppHaptics()
  val frameColors = FrameTheme.colors
  val reduceMotion = AppMotion.shouldReduceMotion()

  val library = koinInject<LibraryDao>()
  val watchHistoryDao = koinInject<WatchHistoryDao>()
  val manager = koinInject<SmartLibraryManager>()
  val framePrefs = koinInject<FramePreferences>()

  val folders by remember(library) { library.observeFolders() }.collectAsState(initial = emptyList())

  val savedOrderCsv by framePrefs.homeSectionOrder.collectAsState()
  val hiddenSectionNames by framePrefs.homeHiddenSections.collectAsState()
  val sectionOrder = remember(savedOrderCsv) { HomeDashboardLogic.resolveSectionOrder(savedOrderCsv) }
  val hiddenSections =
    remember(hiddenSectionNames) {
      hiddenSectionNames.mapNotNull { name -> HomeSectionId.entries.firstOrNull { it.name == name } }.toSet()
    }

  // Snapshot recent hero IDs once per composition so lead rotation happens across launches without jumping mid-session.
  val sessionRecentHeroIds = remember { HomeDashboardLogic.parseRecentHeroIds(framePrefs.homeRecentHeroIds.get()) }

  val homeBundle by remember(library, watchHistoryDao, manager, sessionRecentHeroIds) {
    combine(
      library.observeAvailableMedia(),
      library.observeAllSeries(),
      manager.observeContinueWatching(),
      watchHistoryDao.observeHistory(),
    ) { media, series, continueWatching, history ->
      val seriesMap = series.associateBy { it.tmdbId }
      val continueMap = continueWatching.associateBy { it.documentUri }
      val dashboard =
        HomeDashboardLogic.buildDashboard(
          media = media,
          seriesByTmdb = seriesMap,
          unfinished = continueWatching,
          allHistory = history,
          recentHeroIds = sessionRecentHeroIds,
        )
      HomeCombinedState(
        dashboard = dashboard,
        seriesByTmdb = seriesMap,
        unfinished = continueWatching,
        unfinishedByUri = continueMap,
        allHistory = history,
      )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
  }.collectAsState(initial = null)
  val dashboardState = homeBundle?.dashboard
  val seriesByTmdb = homeBundle?.seriesByTmdb.orEmpty()
  val unfinished = homeBundle?.unfinished.orEmpty()
  val unfinishedByUri = homeBundle?.unfinishedByUri.orEmpty()
  val allHistory = homeBundle?.allHistory.orEmpty()

  val scan = manager.scanState.collectAsState()
  val scanning by remember(scan) { derivedStateOf { scan.value.isScanning } }
  val scanError by remember(scan) { derivedStateOf { scan.value.lastError } }

  var streamDialog by remember { mutableStateOf(false) }
  var customizeSheet by rememberSaveable { mutableStateOf(false) }
  var recentlyAddedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Movies, 1 = TV Shows
  var nextWatchSeed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis() / (6L * 60L * 60L * 1000L)) }
  var surprisePickId by rememberSaveable { mutableLongStateOf(-1L) }
  var surpriseRollCounter by rememberSaveable { mutableIntStateOf(0) }

  val filePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) manager.launchPickedVideo(context, uri)
    }

  val dashboard = dashboardState ?: HomeDashboardData()
  val featured = dashboard.featured

  // Record the lead non-resume hero ID once per session so subsequent launches vary the hero when alternatives exist.
  var recordedLeadHero by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(featured) {
    if (!recordedLeadHero && featured.isNotEmpty()) {
      val lead = featured.firstOrNull { it.documentUri !in unfinishedByUri } ?: featured.first()
      recordedLeadHero = true
      val updated = HomeDashboardLogic.appendRecentHeroId(framePrefs.homeRecentHeroIds.get(), lead.id)
      framePrefs.homeRecentHeroIds.set(updated)
    }
  }

  // Keep Recently Added tab aligned if one media type is empty and the other has items.
  val effectiveRecentTab =
    when {
      recentlyAddedTab == 0 && dashboard.recentMovies.isEmpty() && dashboard.recentShows.isNotEmpty() -> 1
      recentlyAddedTab == 1 && dashboard.recentShows.isEmpty() && dashboard.recentMovies.isNotEmpty() -> 0
      else -> recentlyAddedTab
    }

  val nextWatchMovies =
    remember(dashboard.unwatchedMoviesPool, nextWatchSeed) {
      HomeDashboardLogic.selectYourNextWatch(dashboard.unwatchedMoviesPool, seed = nextWatchSeed, limit = 12)
    }

  // Resolve Surprise Me using the shared widget selection logic (excluding watched/hidden/unavailable movies).
  val surpriseMovie =
    remember(dashboard.unwatchedMoviesPool, allHistory, surprisePickId, surpriseRollCounter) {
      val pool = dashboard.unwatchedMoviesPool
      if (pool.isEmpty()) {
        null
      } else {
        pool.firstOrNull { it.id == surprisePickId }
          ?: FrameVideoWidgetSelector
            .selectSurpriseMeMovie(
              availableMedia = pool,
              history = allHistory,
              excludeMediaId = surprisePickId.takeIf { it > 0L },
              random = Random(nextWatchSeed xor (surpriseRollCounter.toLong() * 31L + 17L)),
            )?.mediaId
            ?.let { id -> pool.firstOrNull { it.id == id } }
          ?: pool.firstOrNull()
      }
    }

  LaunchedEffect(surpriseMovie?.id) {
    val id = surpriseMovie?.id ?: -1L
    if (id > 0L && surprisePickId <= 0L) {
      surprisePickId = id
    }
  }

  val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = bottomContentPadding + 22.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    // 4.1 Featured Hero (always anchored at top as the cinematic canvas)
    item(key = "hero", contentType = "hero") {
      Box(Modifier.fillMaxWidth()) {
        if (featured.isNotEmpty()) {
          FeaturedHeroCarousel(
            featured = featured,
            seriesByTmdb = seriesByTmdb,
            unfinishedByUri = unfinishedByUri,
            topInset = topInset,
            reduceMotion = reduceMotion,
            onPlayOrResume = { item, resume ->
              scope.launch {
                if (resume != null) manager.launchHistory(context, resume) else manager.launchPlayback(context, item)
              }
            },
            onOpenDetails = { item -> backStack.navigateTo(item.detailsScreen()) },
          )
        } else {
          HomeEmptyHero(
            isLoading = dashboardState == null || scanning,
            hasFolders = folders.isNotEmpty(),
            showRadarTab = showRadarTab,
            topInset = topInset,
            onManageFolders = { backStack.navigateTo(FrameSourceFoldersScreen) },
            onExploreRadar = onNavigateToRadar,
          )
        }

        HomeTopOverlay(
          topInset = topInset,
          reduceMotion = reduceMotion,
          onCustomize = {
            haptics.tick()
            customizeSheet = true
          },
          onSearch = { backStack.navigateTo(FrameSearchScreen) },
        )
      }
    }

    // Subtle scan progress / error banner (never duplicated with empty hero)
    val showScanBanner = (scanning && featured.isNotEmpty()) || scanError != null
    if (showScanBanner) {
      item(key = "scan_status", contentType = "scan_status") {
        Column(
          Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (scanning && featured.isNotEmpty()) {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().clip(CircleShape),
              color = frameColors.accent,
              trackColor = frameColors.progressTrack,
            )
          }
          scanError?.let {
            Text(it, color = frameColors.error, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }

    // Render personalized Home sections in the user's chosen order, hiding empty or disabled sections
    for (section in sectionOrder) {
      if (section in hiddenSections) continue
      when (section) {
        HomeSectionId.QUICK_ACCESS -> {
          item(key = "section_quick_access", contentType = "quick_access") {
            HomeQuickAccessRow(
              reduceMotion = reduceMotion,
              onOpenFile = { filePicker.launch(arrayOf("video/*")) },
              onStreamUrl = { streamDialog = true },
            )
          }
        }

        HomeSectionId.CONTINUE_WATCHING -> {
          if (unfinished.isNotEmpty()) {
            item(key = "section_continue_watching", contentType = "continue_watching") {
              Column {
                FrameSectionHeader(
                  title = "Continue watching",
                  actionLabel = "History",
                  onActionClick = { onNavigateToLibrary(2) },
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(unfinished, key = { it.mediaKey }, contentType = { "continue_card" }) { item ->
                    FrameContinueWatchingCard(
                      item = item,
                      onClick = { scope.launch { manager.launchHistory(context, item) } },
                    )
                  }
                }
              }
            }
          }
        }

        HomeSectionId.YOUR_NEXT_WATCH -> {
          if (nextWatchMovies.isNotEmpty()) {
            item(key = "section_next_watch", contentType = "next_watch") {
              Column {
                HomeActionSectionHeader(
                  title = "Your next watch",
                  actionContent = {
                    if (dashboard.unwatchedMoviesPool.size > 1) {
                      HomeHeaderPillAction(
                        label = "Shuffle",
                        icon = Icons.RoundedFilled.Shuffle,
                        onClick = {
                          haptics.tick()
                          nextWatchSeed = nextWatchSeed * 6364136223846793005L + System.nanoTime()
                        },
                      )
                    }
                  },
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(nextWatchMovies, key = { it.id }, contentType = { "next_watch_card" }) { movie ->
                    NextWatchMovieCard(
                      movie = movie,
                      reduceMotion = reduceMotion,
                      onOpenDetails = { backStack.navigateTo(movie.detailsScreen()) },
                      onPlay = { scope.launch { manager.launchPlayback(context, movie) } },
                    )
                  }
                }
              }
            }
          }
        }

        HomeSectionId.RECENTLY_ADDED -> {
          val hasMovies = dashboard.recentMovies.isNotEmpty()
          val hasShows = dashboard.recentShows.isNotEmpty()
          if (hasMovies || hasShows) {
            item(key = "section_recently_added", contentType = "recently_added") {
              val activeList = if (effectiveRecentTab == 0) dashboard.recentMovies else dashboard.recentShows
              val countText =
                if (effectiveRecentTab == 0) {
                  "${dashboard.stats.totalMovies}"
                } else {
                  "${dashboard.stats.totalShows}"
                }
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FrameSectionHeader(
                  title = "Recently added",
                  actionLabel = "Library ($countText)",
                  onActionClick = { onNavigateToLibrary(effectiveRecentTab) },
                )
                if (hasMovies && hasShows) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    HomeFilterPill(
                      label = "Movies",
                      selected = effectiveRecentTab == 0,
                      onClick = {
                        haptics.tick()
                        recentlyAddedTab = 0
                      },
                    )
                    HomeFilterPill(
                      label = "TV Shows",
                      selected = effectiveRecentTab == 1,
                      onClick = {
                        haptics.tick()
                        recentlyAddedTab = 1
                      },
                    )
                  }
                }
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(activeList, key = { "${effectiveRecentTab}-${it.id}" }, contentType = { "recent_poster" }) { item ->
                    val isEpisode = item.mediaKind == LocalMediaKind.EPISODE.name
                    val series = if (isEpisode) item.seriesTmdbId?.let(seriesByTmdb::get) else null
                    val saved = unfinishedByUri[item.documentUri]
                    val sharedKey =
                      if (!isEpisode) "poster-movie-${item.tmdbId?.takeIf { it > 0 } ?: item.id}" else null
                    val subtitle =
                      if (isEpisode) {
                        val s = item.seasonNumber
                        val e = item.episodeNumber
                        if (s != null && e != null) "S%02dE%02d".format(s, e) else series?.firstAirDate?.take(4).orEmpty()
                      } else {
                        item.releaseDate?.take(4) ?: item.parsedYear?.toString().orEmpty()
                      }
                    FrameLocalPosterCard(
                      media = item,
                      title = series?.title ?: item.title,
                      subtitle = subtitle,
                      posterPath = series?.posterPath ?: item.posterPath,
                      progress = saved?.posterProgress(),
                      sharedElementKey = sharedKey,
                      onClick = { backStack.navigateTo(item.detailsScreen()) },
                      modifier = Modifier.width(116.dp),
                    )
                  }
                }
              }
            }
          }
        }

        HomeSectionId.RECENTLY_WATCHED -> {
          if (dashboard.recentlyWatched.isNotEmpty()) {
            item(key = "section_recently_watched", contentType = "recently_watched") {
              Column {
                FrameSectionHeader(
                  title = "Recently watched",
                  actionLabel = "History",
                  onActionClick = { onNavigateToLibrary(2) },
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(dashboard.recentlyWatched, key = { it.mediaKey }, contentType = { "watched_card" }) { item ->
                    RecentlyWatchedCard(
                      item = item,
                      reduceMotion = reduceMotion,
                      onClick = {
                        if (item.isEpisode) {
                          backStack.navigateTo(
                            FrameSeriesDetailScreen(
                              seriesTmdbId = item.seriesTmdbId,
                              localSeriesTitle = item.title,
                              localSeriesKey = item.localSeriesKey,
                            ),
                          )
                        } else {
                          backStack.navigateTo(
                            FrameMovieDetailScreen(
                              tmdbId = item.tmdbId,
                              localMediaId = item.localMediaId,
                            ),
                          )
                        }
                      },
                    )
                  }
                }
              }
            }
          }
        }

        HomeSectionId.SURPRISE_ME -> {
          if (surpriseMovie != null) {
            item(key = "section_surprise_me", contentType = "surprise_me") {
              Column {
                FrameSectionHeader(title = "Surprise me")
                SurpriseMeHomeCard(
                  movie = surpriseMovie,
                  canReroll = dashboard.unwatchedMoviesPool.size > 1,
                  reduceMotion = reduceMotion,
                  onPlay = { scope.launch { manager.launchPlayback(context, surpriseMovie) } },
                  onDetails = { backStack.navigateTo(surpriseMovie.detailsScreen()) },
                  onReroll = {
                    haptics.tick()
                    surpriseRollCounter++
                    val nextPick =
                      FrameVideoWidgetSelector.selectSurpriseMeMovie(
                        availableMedia = dashboard.unwatchedMoviesPool,
                        history = allHistory,
                        excludeMediaId = surpriseMovie.id,
                        random = Random(System.nanoTime()),
                      )
                    nextPick?.mediaId?.let { surprisePickId = it }
                  },
                )
              }
            }
          }
        }

        HomeSectionId.YOUR_LIBRARY -> {
          if (dashboard.stats.hasAnyMedia) {
            item(key = "section_your_library", contentType = "your_library") {
              Column {
                FrameSectionHeader(
                  title = "Your library",
                  actionLabel = "Open",
                  onActionClick = { onNavigateToLibrary(0) },
                )
                YourLibraryOverviewCard(
                  stats = dashboard.stats,
                  reduceMotion = reduceMotion,
                  onOpenMovies = { onNavigateToLibrary(0) },
                  onOpenShows = { onNavigateToLibrary(1) },
                  onOpenHistory = { onNavigateToLibrary(2) },
                )
              }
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

  if (customizeSheet) {
    HomePersonalizationSheet(
      sectionOrder = sectionOrder,
      hiddenSections = hiddenSections,
      onToggleSection = { section, visible ->
        val next =
          if (visible) hiddenSections - section else hiddenSections + section
        framePrefs.homeHiddenSections.set(next.mapTo(HashSet()) { it.name })
      },
      onMoveSection = { section, delta ->
        haptics.tick()
        val updated = HomeDashboardLogic.moveSection(sectionOrder, section, delta)
        framePrefs.homeSectionOrder.set(HomeDashboardLogic.encodeSectionOrder(updated))
      },
      onResetDefaults = {
        haptics.tick()
        framePrefs.homeSectionOrder.set("")
        framePrefs.homeHiddenSections.set(emptySet())
      },
      onDismiss = { customizeSheet = false },
    )
  }
}

@Composable
private fun FeaturedHeroCarousel(
  featured: List<LibraryMediaEntity>,
  seriesByTmdb: Map<Int, SeriesEntity>,
  unfinishedByUri: Map<String, WatchProgressEntity>,
  topInset: Dp,
  reduceMotion: Boolean,
  onPlayOrResume: (LibraryMediaEntity, WatchProgressEntity?) -> Unit,
  onOpenDetails: (LibraryMediaEntity) -> Unit,
) {
  val frameColors = FrameTheme.colors
  val pages = rememberPagerState(pageCount = { featured.size })

  Column {
    HorizontalPager(
      state = pages,
      key = { featured[it].id },
      userScrollEnabled = featured.size > 1,
    ) { index ->
      val item = featured[index]
      val resume = unfinishedByUri[item.documentUri]
      val isEpisode = item.mediaKind == LocalMediaKind.EPISODE.name
      val series = if (isEpisode) item.seriesTmdbId?.let(seriesByTmdb::get) else null
      val displayTitle = if (isEpisode) (series?.title?.takeIf(String::isNotBlank) ?: item.title) else item.title
      val imageUrl =
        FrameTmdbClient.backdropUrl(item.stillPath ?: item.backdropPath ?: series?.backdropPath, "w1280")
          ?: FrameTmdbClient.posterUrl(series?.posterPath ?: item.posterPath, "w780")

      val ratingChip =
        remember(item.imdbRating, item.voteAverage, series?.imdbRating, series?.voteAverage) {
          val imdb = item.imdbRating?.takeIf { it > 0.0 } ?: series?.imdbRating?.takeIf { it > 0.0 }
          val fallbackVote = item.voteAverage.takeIf { it > 0.1 } ?: series?.voteAverage?.takeIf { it > 0.1 }
          when {
            imdb != null -> "IMDb ${String.format(Locale.US, "%.1f", imdb)}"
            fallbackVote != null -> "★ ${String.format(Locale.US, "%.1f", fallbackVote)}"
            else -> null
          }
        }

      val metaLine =
        remember(item, series, resume) {
          val year =
            item.releaseDate?.take(4)?.takeIf(String::isNotBlank)
              ?: series?.firstAirDate?.take(4)?.takeIf(String::isNotBlank)
              ?: item.parsedYear?.toString()
          val episodeLabel =
            if (isEpisode && item.seasonNumber != null && item.episodeNumber != null) {
              "S%02dE%02d".format(item.seasonNumber, item.episodeNumber)
            } else {
              null
            }
          val runtime = HomeDashboardLogic.formatRuntimeShort(item.runtimeMinutes)
          val genre =
            (item.genresCsv.ifBlank { series?.genresCsv.orEmpty() })
              .split(",")
              .firstOrNull()
              ?.trim()
              ?.takeIf(String::isNotBlank)
          val remaining =
            resume?.let { FrameVideoWidgetSelector.formatRemainingTime(it.positionMs, it.durationMs) }?.takeIf(String::isNotBlank)
          listOfNotNull(episodeLabel, year, runtime, genre, remaining).joinToString(" · ")
        }

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = topInset + 246.dp)
            .graphicsLayer {
              if (!reduceMotion) {
                val pageOffset =
                  ((pages.currentPage - index) + pages.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                alpha = 1f - (pageOffset * 0.22f)
                val scale = 1f - (pageOffset * 0.02f)
                scaleX = scale
                scaleY = scale
              }
            },
      ) {
        FrameAsyncImage(
          url = imageUrl,
          contentDescription = displayTitle,
          modifier = Modifier.matchParentSize(),
          localUri = item.documentUri,
          placeholderColor = frameColors.surfacePanel,
          placeholderContent = {
            Box(
              Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    listOf(frameColors.surfaceElevated.copy(alpha = 0.7f), frameColors.background),
                  ),
                ),
            )
          },
        )
        Box(
          Modifier
            .matchParentSize()
            .background(
              Brush.verticalGradient(
                0.0f to frameColors.background.copy(alpha = 0.34f),
                0.42f to frameColors.background.copy(alpha = 0.56f),
                0.78f to frameColors.background.copy(alpha = 0.90f),
                1.0f to frameColors.background,
              ),
            ),
        )
        Column(
          modifier =
            Modifier
              .align(Alignment.BottomStart)
              .fillMaxWidth()
              .padding(start = 18.dp, end = 18.dp, top = topInset + 64.dp, bottom = 10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (resume != null) {
              Surface(
                shape = FrameRadius.CapsuleShape,
                color = frameColors.accentContainer.copy(alpha = 0.92f),
              ) {
                Text(
                  text = "Continue watching",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.onAccentContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
            if (ratingChip != null) {
              Surface(
                shape = FrameRadius.CapsuleShape,
                color = frameColors.surfacePanel.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, frameColors.borderSubtle),
              ) {
                Text(
                  text = ratingChip,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.accent,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
          }

          Text(
            text = displayTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = frameColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
          )

          if (metaLine.isNotBlank()) {
            Text(
              text = metaLine,
              style = MaterialTheme.typography.labelMedium,
              color = frameColors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          val overviewText = item.overview.ifBlank { series?.overview.orEmpty() }
          if (overviewText.isNotBlank()) {
            Text(
              text = overviewText,
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(Modifier.height(2.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FrameButton(
              onClick = { onPlayOrResume(item, resume) },
              contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
              modifier = Modifier.heightIn(min = 42.dp),
            ) {
              Icon(Icons.RoundedFilled.PlayArrow, null, Modifier.size(18.dp))
              Text(
                text = if (resume != null) "Resume" else "Play",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }
            FrameSecondaryButton(
              onClick = { onOpenDetails(item) },
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
              modifier = Modifier.heightIn(min = 42.dp),
            ) {
              Text(
                text = "Details",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }
      }
    }

    if (featured.size > 1) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        repeat(featured.size) { index ->
          val active = index == pages.currentPage
          val dotWidth by animateDpAsState(
            targetValue = if (active) 18.dp else 5.dp,
            animationSpec = if (reduceMotion) snap() else tween(180),
            label = "home_hero_dot",
          )
          Box(
            Modifier
              .size(dotWidth, 5.dp)
              .clip(CircleShape)
              .background(if (active) frameColors.accent else frameColors.borderSubtle),
          )
        }
      }
    }
  }
}

@Composable
private fun HomeEmptyHero(
  isLoading: Boolean,
  hasFolders: Boolean,
  showRadarTab: Boolean,
  topInset: Dp,
  onManageFolders: () -> Unit,
  onExploreRadar: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(listOf(frameColors.surfaceSecondary, frameColors.background)),
        ).padding(start = 20.dp, end = 20.dp, top = topInset + 72.dp, bottom = 14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (isLoading) {
      Text(
        "Scanning your library…",
        style = MaterialTheme.typography.titleSmall,
        color = frameColors.textSecondary,
      )
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().clip(CircleShape),
        color = frameColors.accent,
        trackColor = frameColors.progressTrack,
      )
    } else {
      Text(
        "Your cinema, locally stored",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = frameColors.textPrimary,
      )
      Text(
        if (!hasFolders) {
          "Choose the folders holding your movies and TV shows to build your local library."
        } else {
          "No video files were found in your selected folders yet."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = frameColors.textSecondary,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FrameButton(
          onClick = onManageFolders,
          contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        ) {
          Text(if (!hasFolders) "Choose folders" else "Manage folders", fontWeight = FontWeight.SemiBold)
        }
        if (showRadarTab) {
          FrameSecondaryButton(
            onClick = onExploreRadar,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          ) {
            Text("Explore Radar")
          }
        }
      }
    }
  }
}

@Composable
private fun HomeTopOverlay(
  topInset: Dp,
  reduceMotion: Boolean,
  onCustomize: () -> Unit,
  onSearch: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val searchInteraction = remember { MutableInteractionSource() }
  val customizeInteraction = remember { MutableInteractionSource() }
  Box(Modifier.fillMaxWidth()) {
    Spacer(
      Modifier
        .fillMaxWidth()
        .height(topInset + 72.dp)
        .background(Brush.verticalGradient(listOf(frameColors.background.copy(alpha = 0.72f), Color.Transparent))),
    )
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
          .padding(start = 16.dp, end = 16.dp, top = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FrameMark(Modifier.size(34.dp).semantics { contentDescription = "Frame" })
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onCustomize,
          interactionSource = customizeInteraction,
          modifier = Modifier.size(42.dp).appPressFeedback(customizeInteraction, pressedScale = 0.92f, reduceMotion = reduceMotion),
          shape = CircleShape,
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = frameColors.surfacePanel.copy(alpha = 0.88f),
              contentColor = frameColors.textPrimary,
            ),
        ) {
          Icon(Icons.RoundedFilled.Tune, "Customize Home", Modifier.size(19.dp))
        }
        IconButton(
          onClick = onSearch,
          interactionSource = searchInteraction,
          modifier =
            Modifier
              .size(42.dp)
              .searchSurfaceTransition()
              .appPressFeedback(searchInteraction, pressedScale = 0.92f, reduceMotion = reduceMotion),
          shape = CircleShape,
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = frameColors.surfacePanel.copy(alpha = 0.88f),
              contentColor = frameColors.textPrimary,
            ),
        ) {
          Icon(Icons.RoundedFilled.Search, "Search", Modifier.size(20.dp))
        }
      }
    }
  }
}

@Composable
private fun HomeQuickAccessRow(
  reduceMotion: Boolean,
  onOpenFile: () -> Unit,
  onStreamUrl: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuickAccessChip(
      label = "Open file",
      icon = Icons.RoundedFilled.FolderOpen,
      reduceMotion = reduceMotion,
      onClick = onOpenFile,
      modifier = Modifier.weight(1f),
    )
    QuickAccessChip(
      label = "Stream URL",
      icon = Icons.RoundedFilled.Link,
      reduceMotion = reduceMotion,
      onClick = onStreamUrl,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun QuickAccessChip(
  label: String,
  icon: app.gyrolet.mpvrx.ui.icons.AppIcon,
  reduceMotion: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val frameColors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  Surface(
    onClick = onClick,
    interactionSource = interaction,
    modifier =
      modifier
        .heightIn(min = 42.dp)
        .appPressFeedback(interaction, pressedScale = 0.97f, reduceMotion = reduceMotion),
    shape = FrameRadius.CapsuleShape,
    color = frameColors.surfacePanel,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
      Icon(icon, null, Modifier.size(16.dp), tint = frameColors.accent)
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = frameColors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun HomeActionSectionHeader(
  title: String,
  actionContent: @Composable () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = frameColors.textPrimary,
      modifier = Modifier.weight(1f).semantics { heading() },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    actionContent()
  }
}

@Composable
private fun HomeHeaderPillAction(
  label: String,
  icon: app.gyrolet.mpvrx.ui.icons.AppIcon,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Surface(
    onClick = onClick,
    shape = FrameRadius.CapsuleShape,
    color = frameColors.surfacePanel,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.heightIn(min = 34.dp).padding(horizontal = 11.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, null, Modifier.size(14.dp), tint = frameColors.accent)
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = frameColors.textPrimary,
      )
    }
  }
}

@Composable
private fun HomeFilterPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Surface(
    onClick = onClick,
    shape = FrameRadius.CapsuleShape,
    color = if (selected) frameColors.selectedCapsule else frameColors.surfaceSecondary,
    border = BorderStroke(1.dp, if (selected) frameColors.accent.copy(alpha = 0.55f) else frameColors.borderSubtle),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      color = if (selected) frameColors.textPrimary else frameColors.textSecondary,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun NextWatchMovieCard(
  movie: LibraryMediaEntity,
  reduceMotion: Boolean,
  onOpenDetails: () -> Unit,
  onPlay: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  val shape = RoundedCornerShape(rememberFrameCornerRadius())
  val ratingLabel =
    remember(movie.imdbRating, movie.voteAverage) {
      movie.imdbRating?.takeIf { it > 0.0 }?.let { "IMDb ${String.format(Locale.US, "%.1f", it)}" }
        ?: movie.voteAverage.takeIf { it > 0.1 }?.let { String.format(Locale.US, "%.1f", it) }
    }
  val subtitle =
    remember(movie.releaseDate, movie.parsedYear, movie.runtimeMinutes) {
      listOfNotNull(
        movie.releaseDate?.take(4)?.takeIf(String::isNotBlank) ?: movie.parsedYear?.toString(),
        HomeDashboardLogic.formatRuntimeShort(movie.runtimeMinutes),
      ).joinToString(" · ")
    }

  Column(
    modifier =
      Modifier
        .width(122.dp)
        .appPressFeedback(interaction, pressedScale = 0.965f, reduceMotion = reduceMotion)
        .clickable(interactionSource = interaction, indication = null, onClick = onOpenDetails),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f)
          .posterSharedElement("poster-movie-${movie.tmdbId?.takeIf { it > 0 } ?: movie.id}")
          .clip(shape)
          .background(frameColors.surfacePanel),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(movie.posterPath),
        localUri = movie.documentUri,
        contentDescription = movie.title,
        modifier = Modifier.fillMaxSize(),
        placeholderContent = { FrameMark(Modifier.size(28.dp)) },
      )
      if (ratingLabel != null) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color.Black.copy(alpha = 0.72f),
          modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        ) {
          Text(
            text = ratingLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
            .size(32.dp)
            .clip(CircleShape)
            .background(frameColors.accent.copy(alpha = 0.94f))
            .clickable(role = Role.Button, onClickLabel = "Play ${movie.title}", onClick = onPlay),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PlayArrow,
          contentDescription = "Play ${movie.title}",
          tint = frameColors.onAccent,
          modifier = Modifier.size(16.dp),
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = movie.title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = frameColors.textPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (subtitle.isNotBlank()) {
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RecentlyWatchedCard(
  item: RecentlyWatchedItem,
  reduceMotion: Boolean,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  val shape = RoundedCornerShape(rememberFrameCornerRadius())
  Column(
    modifier =
      Modifier
        .width(114.dp)
        .appPressFeedback(interaction, pressedScale = 0.965f, reduceMotion = reduceMotion)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f)
          .clip(shape)
          .background(frameColors.surfacePanel),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(item.posterPath) ?: FrameTmdbClient.backdropUrl(item.backdropPath, "w500"),
        localUri = item.documentUri,
        contentDescription = item.title,
        modifier = Modifier.fillMaxSize(),
        placeholderContent = { FrameMark(Modifier.size(26.dp)) },
      )
      Box(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .size(20.dp)
            .clip(CircleShape)
            .background(frameColors.accent.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Check,
          contentDescription = "Watched",
          tint = frameColors.onAccent,
          modifier = Modifier.size(12.dp),
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = item.title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = frameColors.textPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (item.subtitle.isNotBlank()) {
      Text(
        text = item.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SurpriseMeHomeCard(
  movie: LibraryMediaEntity,
  canReroll: Boolean,
  reduceMotion: Boolean,
  onPlay: () -> Unit,
  onDetails: () -> Unit,
  onReroll: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Surface(
    shape = FrameRadius.PanelShape,
    color = frameColors.surfacePanel,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
  ) {
    AnimatedContent(
      targetState = movie,
      transitionSpec = {
        if (reduceMotion) {
          fadeIn(snap()) togetherWith fadeOut(snap())
        } else {
          fadeIn(tween(180)) togetherWith fadeOut(tween(140))
        }
      },
      label = "home_surprise_me",
    ) { current ->
      val ratingText =
        remember(current.imdbRating, current.voteAverage) {
          current.imdbRating?.takeIf { it > 0.0 }?.let { "IMDb ${String.format(Locale.US, "%.1f", it)}" }
            ?: current.voteAverage.takeIf { it > 0.1 }?.let { "★ ${String.format(Locale.US, "%.1f", it)}" }
        }
      val meta =
        remember(current) {
          listOfNotNull(
            current.releaseDate?.take(4)?.takeIf(String::isNotBlank) ?: current.parsedYear?.toString(),
            HomeDashboardLogic.formatRuntimeShort(current.runtimeMinutes),
            current.genresCsv.split(",").firstOrNull()?.trim()?.takeIf(String::isNotBlank),
          ).joinToString(" · ")
        }
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .width(74.dp)
              .aspectRatio(2f / 3f)
              .clip(FrameRadius.PosterShape)
              .background(frameColors.surfaceSecondary)
              .clickable(onClick = onDetails),
        ) {
          FrameAsyncImage(
            url = FrameTmdbClient.posterUrl(current.posterPath, "w342"),
            localUri = current.documentUri,
            contentDescription = current.title,
            modifier = Modifier.fillMaxSize(),
            placeholderContent = { FrameMark(Modifier.size(24.dp)) },
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.RoundedFilled.AutoAwesome, null, Modifier.size(14.dp), tint = frameColors.accent)
            Text(
              text = "Unwatched pick",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = frameColors.accent,
            )
            if (ratingText != null) {
              Text(
                text = "· $ratingText",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = frameColors.textSecondary,
              )
            }
          }
          Text(
            text = current.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (meta.isNotBlank()) {
            Text(
              text = meta,
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FrameButton(
              onClick = onPlay,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
              modifier = Modifier.heightIn(min = 38.dp),
            ) {
              Icon(Icons.RoundedFilled.PlayArrow, null, Modifier.size(16.dp))
              Text("Play", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            FrameSecondaryButton(
              onClick = onDetails,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              modifier = Modifier.heightIn(min = 38.dp),
            ) {
              Text("Details", style = MaterialTheme.typography.labelMedium)
            }
            if (canReroll) {
              FrameIconButton(
                onClick = onReroll,
                icon = Icons.RoundedFilled.Refresh,
                contentDescription = "Pick another movie",
                size = 38.dp,
                iconSize = 18.dp,
                containerColor = frameColors.surfaceSecondary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun YourLibraryOverviewCard(
  stats: HomeLibraryStats,
  reduceMotion: Boolean,
  onOpenMovies: () -> Unit,
  onOpenShows: () -> Unit,
  onOpenHistory: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Surface(
    shape = FrameRadius.PanelShape,
    color = frameColors.surfacePanel,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        LibraryStatTile(
          value = "${stats.totalMovies}",
          label = if (stats.totalMovies == 1) "Movie" else "Movies",
          icon = Icons.RoundedFilled.Movie,
          reduceMotion = reduceMotion,
          onClick = onOpenMovies,
          modifier = Modifier.weight(1f),
        )
        LibraryStatTile(
          value = "${stats.totalShows}",
          label = if (stats.totalShows == 1) "TV Show" else "TV Shows",
          icon = Icons.RoundedFilled.Tv,
          reduceMotion = reduceMotion,
          onClick = onOpenShows,
          modifier = Modifier.weight(1f),
        )
        LibraryStatTile(
          value = "${stats.watchedMovies}",
          label = "Watched",
          icon = Icons.RoundedFilled.CheckCircle,
          reduceMotion = reduceMotion,
          onClick = onOpenHistory,
          modifier = Modifier.weight(1f),
        )
      }
      if (stats.totalMovies > 0) {
        val ratio = (stats.watchedMovies.toFloat() / stats.totalMovies.toFloat()).coerceIn(0f, 1f)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${stats.watchedMovies} of ${stats.totalMovies} movies watched",
              style = MaterialTheme.typography.labelSmall,
              color = frameColors.textSecondary,
            )
            if (stats.totalEpisodes > 0) {
              Text(
                text = "${stats.totalEpisodes} local episodes",
                style = MaterialTheme.typography.labelSmall,
                color = frameColors.textSecondary,
              )
            }
          }
          LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = frameColors.accent,
            trackColor = frameColors.progressTrack,
          )
        }
      }
    }
  }
}

@Composable
private fun LibraryStatTile(
  value: String,
  label: String,
  icon: app.gyrolet.mpvrx.ui.icons.AppIcon,
  reduceMotion: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val frameColors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  Surface(
    onClick = onClick,
    interactionSource = interaction,
    shape = FrameRadius.CardShape,
    color = frameColors.surfaceSecondary,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    modifier = modifier.appPressFeedback(interaction, pressedScale = 0.96f, reduceMotion = reduceMotion),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(icon, null, Modifier.size(16.dp), tint = frameColors.accent)
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = frameColors.textPrimary,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = frameColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomePersonalizationSheet(
  sectionOrder: List<HomeSectionId>,
  hiddenSections: Set<HomeSectionId>,
  onToggleSection: (HomeSectionId, Boolean) -> Unit,
  onMoveSection: (HomeSectionId, Int) -> Unit,
  onResetDefaults: () -> Unit,
  onDismiss: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = frameColors.surfaceSecondary,
    contentColor = frameColors.textPrimary,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Customize Home",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
          )
          Text(
            text = "Show, hide, or reorder Home sections. Empty sections hide automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = frameColors.textSecondary,
          )
        }
      }

      Surface(
        shape = FrameRadius.PanelShape,
        color = frameColors.surfacePanel,
        border = BorderStroke(1.dp, frameColors.borderSubtle),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          sectionOrder.forEachIndexed { index, section ->
            val visible = section !in hiddenSections
            if (index > 0) {
              HorizontalDivider(color = frameColors.divider)
            }
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = section.title,
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                  color = if (visible) frameColors.textPrimary else frameColors.textSecondary,
                )
                Text(
                  text = section.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = frameColors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              FrameIconButton(
                onClick = { onMoveSection(section, -1) },
                icon = Icons.RoundedFilled.KeyboardArrowUp,
                contentDescription = "Move ${section.title} up",
                enabled = index > 0,
                size = 34.dp,
                iconSize = 18.dp,
              )
              FrameIconButton(
                onClick = { onMoveSection(section, 1) },
                icon = Icons.RoundedFilled.KeyboardArrowDown,
                contentDescription = "Move ${section.title} down",
                enabled = index < sectionOrder.lastIndex,
                size = 34.dp,
                iconSize = 18.dp,
              )
              FrameSwitch(
                checked = visible,
                onCheckedChange = { onToggleSection(section, it) },
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FrameGhostButton(
          onClick = onResetDefaults,
          contentColor = frameColors.textSecondary,
        ) {
          Text("Reset to default", style = MaterialTheme.typography.labelLarge)
        }
        FrameButton(
          onClick = onDismiss,
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        ) {
          Text("Done", fontWeight = FontWeight.SemiBold)
        }
      }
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

private data class HomeCombinedState(
  val dashboard: HomeDashboardData,
  val seriesByTmdb: Map<Int, SeriesEntity>,
  val unfinished: List<WatchProgressEntity>,
  val unfinishedByUri: Map<String, WatchProgressEntity>,
  val allHistory: List<WatchProgressEntity>,
)
