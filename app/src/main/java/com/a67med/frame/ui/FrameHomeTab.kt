/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.movieFacts
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameProgressLine
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import org.koin.compose.koinInject

private val PageMargin = 20.dp
private val PosterWidth = 126.dp

@Composable
fun FrameHomeTab(
  onNavigateToLibrary: (Int) -> Unit,
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val feed = koinInject<FrameHomeFeed>()
  val manager = koinInject<SmartLibraryManager>()
  val preferences = koinInject<FramePreferences>()
  val libraryDao = koinInject<LibraryDao>()
  val tabs = koinInject<FrameTabRequests>()
  val folders by remember(libraryDao) { libraryDao.observeFolders() }.collectAsState(initial = null)
  val loaded by feed.model.collectAsState()
  val scan by manager.scanState.collectAsState()
  val storedOrder by preferences.homeSectionOrder.collectAsState()
  val storedHidden by preferences.homeHiddenSections.collectAsState()
  val sections =
    remember(storedOrder, storedHidden) {
      val hidden = HomeLayout.decodeHidden(storedHidden)
      HomeLayout.decode(storedOrder).filterNot { it in hidden }
    }
  val snackbar = remember { SnackbarHostState() }
  val actions = rememberFrameMediaActions(snackbar)
  val listState = rememberLazyListState()
  var openingLink by rememberSaveable { mutableStateOf(false) }
  val filePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) manager.launchPickedVideo(context, uri)
    }
  val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  LaunchedEffect(loaded?.hero) { loaded?.hero?.let(feed::rememberSuggestions) }

  Box(Modifier.fillMaxSize().background(colors.background)) {
    val model = loaded
    // The database answers within a moment. An empty Home in between would claim there is nothing.
    if (model != null) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomContentPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
      ) {
        item(key = "hero", contentType = "hero") {
          if (model.hero.isNotEmpty()) {
            HomeHero(
              items = model.hero,
              listState = listState,
              topInset = topInset,
              onPlay = { item ->
                when {
                  item.continueItem != null -> actions.resume(item.continueItem)
                  item.media != null -> actions.play(item.media)
                }
              },
              onDetails = { item ->
                when {
                  item.media == null -> item.continueItem?.let(actions::show)
                  item.showKey != null -> actions.openSeries(item.showKey, item.media)
                  else -> actions.open(item.media)
                }
              },
              onMenu = { item ->
                when {
                  item.continueItem != null -> actions.show(item.continueItem)
                  item.showKey != null -> actions.showSeries(item.showKey)
                  item.media != null -> actions.show(item.media)
                }
              },
            )
          } else {
            HomeWelcome(scan, hasFolders = !folders.isNullOrEmpty(), topInset = topInset, onManageFolders = { backStack.navigateTo(FrameSourceFoldersScreen) })
          }
        }
        for (section in sections) {
          if (!model.has(section)) continue
          item(key = section.name, contentType = section) {
            Column(Modifier.then(frameItemMotion())) {
              HomeSection(
                section = section,
                model = model,
                actions = actions,
                feed = feed,
                onOpenFile = { filePicker.launch(arrayOf("video/*")) },
                onOpenLink = { openingLink = true },
                onOpenLibrary = onNavigateToLibrary,
                onOpenGenre = { genre -> tabs.openLibrary(LIBRARY_MOVIES, LibraryFilters(genres = setOf(genre))) },
                navigate = { backStack.navigateTo(it) },
              )
            }
          }
        }
      }
    }

    val density = LocalDensity.current
    val solidAfter = with(density) { 150.dp.toPx() }
    val solid by remember(solidAfter) { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > solidAfter } }
    val ground by animateColorAsState(if (solid) colors.surfaceSecondary else colors.surfaceSecondary.copy(alpha = 0f), motion.fade(), label = "homeBar")
    Row(
      Modifier
        .fillMaxWidth()
        .background(ground)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        .heightIn(min = FrameSizes.TopBarHeight)
        .padding(start = PageMargin, end = 14.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FrameMark(Modifier.size(26.dp))
      Spacer(Modifier.weight(1f))
      val glass = if (solid) Color.Transparent else colors.background.copy(alpha = 0.5f)
      FrameIconButton({ backStack.navigateTo(FrameHomeLayoutScreen) }, Icons.RoundedFilled.LayoutEdit, "Edit Home", containerColor = glass, tint = colors.textPrimary)
      FrameIconButton(
        { backStack.navigateTo(FrameSearchScreen) },
        Icons.RoundedFilled.Search,
        "Search",
        modifier = Modifier.searchSurfaceTransition(),
        containerColor = glass,
        tint = colors.textPrimary,
      )
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomContentPadding))
  }

  if (openingLink) {
    FrameDirectUrlDialog(onDismiss = { openingLink = false }, onPlayUrl = { url, title -> manager.launchDirectUri(context, url.toUri(), title) })
  }
}

@Composable
private fun HomeSection(
  section: HomeSectionId,
  model: HomeModel,
  actions: FrameMediaActions,
  feed: FrameHomeFeed,
  onOpenFile: () -> Unit,
  onOpenLink: () -> Unit,
  onOpenLibrary: (Int) -> Unit,
  onOpenGenre: (String) -> Unit,
  navigate: (app.gyrolet.mpvrx.presentation.Screen) -> Unit,
) {
  val rowPadding = PaddingValues(horizontal = PageMargin)
  val rowGap = Arrangement.spacedBy(12.dp)
  when (section) {
    HomeSectionId.QUICK_ACCESS ->
      Row(Modifier.fillMaxWidth().padding(rowPadding), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickAccess(Icons.RoundedFilled.FolderOpen, "Open file", onOpenFile)
        QuickAccess(Icons.RoundedFilled.Link, "Play link", onOpenLink)
      }

    HomeSectionId.CONTINUE_WATCHING -> {
      FrameSectionHeader(section.title, actionLabel = "History", onActionClick = { onOpenLibrary(2) })
      LazyRow(contentPadding = rowPadding, horizontalArrangement = rowGap) {
        items(model.continueWatching, key = { it.key }) { item ->
          FrameContinueCard(item, { actions.resume(item) }, { actions.show(item) }, Modifier.then(frameItemMotion()))
        }
      }
    }

    HomeSectionId.YOUR_NEXT_WATCH -> {
      SectionHeaderWithButton(section.title, Icons.RoundedFilled.Shuffle, "Shuffle suggestions", model.canShuffleNextWatch, feed::shuffleNextWatch)
      NextWatchList(model.nextWatch, actions)
    }

    HomeSectionId.RECENTLY_ADDED -> {
      FrameSectionHeader(section.title, actionLabel = "Library", onActionClick = { onOpenLibrary(0) })
      LazyRow(contentPadding = rowPadding, horizontalArrangement = rowGap) {
        items(model.recentlyAdded, key = { it.key }) { item ->
          FramePosterCard(
            title = item.title,
            subtitle = item.subtitle,
            posterUrl = FrameTmdbClient.posterUrl(item.posterPath),
            localUri = item.media.documentUri,
            badges = item.badges,
            progress = item.progress,
            sharedElementKey = item.media.posterKey,
            onClick = { if (item.showKey != null) actions.openSeries(item.showKey, item.media) else actions.open(item.media) },
            onLongClick = { if (item.showKey != null) actions.showSeries(item.showKey) else actions.show(item.media) },
            modifier = Modifier.width(PosterWidth).then(frameItemMotion()),
          )
        }
      }
    }

    HomeSectionId.COLLECTIONS -> {
      FrameSectionHeader(section.title, actionLabel = "All", onActionClick = { navigate(FrameCollectionsScreen) })
      LazyRow(contentPadding = rowPadding, horizontalArrangement = rowGap) {
        items(model.collections.take(10), key = { it.id }) { collection ->
          CollectionCard(collection, { navigate(FrameCollectionScreen(collection.id)) }, Modifier.width(284.dp).then(frameItemMotion()))
        }
      }
    }

    HomeSectionId.GENRES -> {
      FrameSectionHeader(section.title)
      LazyRow(contentPadding = rowPadding, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(model.genres, key = { it.name }) { genre -> GenreTile(genre) { onOpenGenre(genre.name) } }
      }
    }

    HomeSectionId.RECENTLY_WATCHED -> {
      FrameSectionHeader(section.title, actionLabel = "History", onActionClick = { onOpenLibrary(2) })
      LazyRow(contentPadding = rowPadding, horizontalArrangement = rowGap) {
        items(model.recentlyWatched, key = { it.key }) { item ->
          FramePosterCard(
            title = item.title,
            subtitle = item.subtitle,
            posterUrl = FrameTmdbClient.posterUrl(item.posterPath),
            localUri = item.media?.documentUri,
            onClick = { openFinished(item, actions, navigate) },
            onLongClick =
              item.media?.let { media ->
                { if (item.showKey != null) actions.showSeries(item.showKey) else actions.show(media) }
              },
            modifier = Modifier.width(108.dp).then(frameItemMotion()),
          )
        }
      }
    }

    HomeSectionId.SURPRISE_ME -> {
      SectionHeaderWithButton(section.title, Icons.RoundedFilled.Dice, "Another movie", model.surpriseChoices > 1, feed::rerollSurprise)
      model.surprise?.let { SurpriseCard(it, actions) }
    }

    HomeSectionId.YOUR_LIBRARY -> {
      FrameSectionHeader(section.title, actionLabel = "Insights", onActionClick = { navigate(FrameInsightsScreen) })
      LibraryTotals(model.stats, onOpenLibrary)
    }
  }
}

private fun openFinished(
  item: FinishedItem,
  actions: FrameMediaActions,
  navigate: (app.gyrolet.mpvrx.presentation.Screen) -> Unit,
) {
  val media = item.media
  when {
    media != null && item.showKey != null -> actions.openSeries(item.showKey, media)
    media != null -> actions.open(media)
    item.record.seriesTmdbId != null -> navigate(FrameSeriesDetailScreen(seriesTmdbId = item.record.seriesTmdbId))
    item.record.tmdbId != null -> navigate(FrameMovieDetailScreen(tmdbId = item.record.tmdbId))
  }
}

@Composable
private fun SectionHeaderWithButton(
  title: String,
  icon: AppIcon,
  description: String,
  isEnabled: Boolean,
  onClick: () -> Unit,
) {
  Row(Modifier.fillMaxWidth().padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    FrameSectionHeader(title, Modifier.weight(1f))
    if (isEnabled) FrameIconButton(onClick, icon, description, containerColor = Color.Transparent, tint = FrameTheme.colors.textSecondary)
  }
}

@Composable
private fun RowScope.QuickAccess(
  icon: AppIcon,
  label: String,
  onClick: () -> Unit,
) {
  val colors = FrameTheme.colors
  FrameSecondaryButton(onClick = onClick, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
    Icon(icon, null, Modifier.size(17.dp), tint = colors.textSecondary)
    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** Suggestions with the facts one chooses by, three above each other. */
@Composable
private fun NextWatchList(
  movies: List<LibraryMediaEntity>,
  actions: FrameMediaActions,
) {
  val rows = movies.size.coerceAtMost(3)
  // Rows grow with the user's text size instead of cutting their second line.
  val rowHeight = with(LocalDensity.current) { 78.dp + (18.dp.toPx() * (fontScale - 1f).coerceAtLeast(0f) * 2).toDp() }
  LazyHorizontalGrid(
    rows = GridCells.Fixed(rows),
    contentPadding = PaddingValues(horizontal = PageMargin - 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth().height(rowHeight * rows),
  ) {
    items(movies, key = { it.id }) { movie ->
      Box(Modifier.width(312.dp).fillMaxHeight().then(frameItemMotion()), contentAlignment = Alignment.CenterStart) {
        NextWatchRow(movie, actions)
      }
    }
  }
}

@Composable
private fun NextWatchRow(
  movie: LibraryMediaEntity,
  actions: FrameMediaActions,
) {
  val colors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  val flight = rememberPictureFlight(movie.posterKey)
  Row(
    flight.card
      .fillMaxWidth()
      .appPressFeedback(interaction, pressedScale = 0.98f, reduceMotion = frameMotion().reduced)
      .combinedClickable(interaction, indication = null, onClick = { actions.open(movie) }, onLongClickLabel = "Actions", onLongClick = { actions.show(movie) })
      .padding(horizontal = 6.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    FrameAsyncImage(
      url = FrameTmdbClient.posterUrl(movie.posterPath, "w185"),
      localUri = movie.documentUri,
      contentDescription = null,
      maxDimensionPx = 320,
      modifier = Modifier.width(45.dp).height(67.dp).then(flight.picture).clip(FrameRadius.PosterShape),
      placeholderContent = { FrameMark(Modifier.size(18.dp)) },
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(movie.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(movie.movieFacts(withGenre = true).ifBlank { movie.fileName }, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    FramePlayDot({ actions.play(movie) }, "Play ${movie.title}")
  }
}

@Composable
internal fun GenreTile(
  genre: HomeGenre,
  modifier: Modifier = Modifier.width(164.dp),
  onClick: () -> Unit,
) {
  val colors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  Box(
    modifier
      .appPressFeedback(interaction, pressedScale = 0.97f, reduceMotion = frameMotion().reduced)
      .height(84.dp)
      .clip(FrameRadius.CardShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
      .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
  ) {
    FrameAsyncImage(
      url = FrameTmdbClient.posterUrl(genre.posterPath, "w185"),
      contentDescription = null,
      maxDimensionPx = 320,
      modifier = Modifier.align(Alignment.CenterEnd).width(74.dp).fillMaxHeight(),
    )
    Box(
      Modifier.align(Alignment.CenterEnd).width(74.dp).fillMaxHeight().background(
        Brush.horizontalGradient(listOf(colors.surfacePanel, colors.surfacePanel.copy(alpha = 0.12f))),
      ),
    )
    Column(Modifier.align(Alignment.CenterStart).padding(start = 14.dp).widthIn(max = 112.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(genre.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      Text(countOf(genre.count, "movie"), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
  }
}

@Composable
private fun SurpriseCard(
  movie: LibraryMediaEntity,
  actions: FrameMediaActions,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  Box(
    Modifier
      .padding(horizontal = PageMargin)
      .fillMaxWidth()
      .clip(FrameRadius.PanelShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.PanelShape),
  ) {
    AnimatedContent(targetState = movie, transitionSpec = { motion.swap() }, contentKey = { it.id }, label = "surprise") { shown ->
      Row(
        Modifier
          .fillMaxWidth()
          .combinedClickable(
            remember { MutableInteractionSource() },
            indication = null,
            onClickLabel = "Details",
            onClick = { actions.open(shown) },
            onLongClickLabel = "Actions",
            onLongClick = { actions.show(shown) },
          ).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FrameAsyncImage(
          url = FrameTmdbClient.posterUrl(shown.posterPath),
          localUri = shown.documentUri,
          contentDescription = null,
          modifier = Modifier.width(98.dp).height(147.dp).clip(FrameRadius.PosterShape),
          placeholderContent = { FrameMark(Modifier.size(28.dp)) },
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          Text(shown.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(shown.movieFacts(withGenre = true).ifBlank { shown.fileName }, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (shown.overview.isNotBlank()) {
            Text(shown.overview, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
          FrameButton(onClick = { actions.play(shown) }, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.RoundedFilled.PlayArrow, null, Modifier.size(15.dp))
            Text("Play", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}

@Composable
private fun LibraryTotals(
  stats: HomeStats,
  onOpenLibrary: (Int) -> Unit,
) {
  val colors = FrameTheme.colors
  Column(
    Modifier
      .padding(horizontal = PageMargin)
      .fillMaxWidth()
      .clip(FrameRadius.PanelShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.PanelShape)
      .padding(vertical = 6.dp),
  ) {
    Row(Modifier.fillMaxWidth()) {
      Total(stats.movies, if (stats.movies == 1) "movie" else "movies") { onOpenLibrary(0) }
      Total(stats.shows, if (stats.shows == 1) "show" else "shows") { onOpenLibrary(1) }
      Total(stats.episodes, if (stats.episodes == 1) "episode" else "episodes") { onOpenLibrary(1) }
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      FrameProgressLine(stats.watchedFraction, Modifier.fillMaxWidth(), onArtwork = false)
      val seen =
        listOfNotNull(
          stats.watchedMovies.takeIf { stats.movies > 0 }?.let { countOf(it, "movie") },
          stats.watchedEpisodes.takeIf { stats.episodes > 0 }?.let { countOf(it, "episode") },
        ).joinToString(" and ")
      Text("$seen watched", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
  }
}

@Composable
private fun RowScope.Total(
  count: Int,
  label: String,
  onClick: () -> Unit,
) {
  val colors = FrameTheme.colors
  Column(
    Modifier.weight(1f).clip(FrameRadius.CardShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
  ) {
    Text(count.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
    Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
  }
}
