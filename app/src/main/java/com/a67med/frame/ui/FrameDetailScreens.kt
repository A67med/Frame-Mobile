/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.CairoTime
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCastMember
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.TmdbMovieDetail
import com.a67med.frame.core.TmdbPersonDetail
import com.a67med.frame.core.TmdbTvDetail
import com.a67med.frame.core.TmdbOfflineException
import com.a67med.frame.core.tmdbProblem
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.discovery.RadarAggregator
import com.a67med.frame.library.CinemaCollectionRepository
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.LocalCastSummary
import com.a67med.frame.library.LocalCredits
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.VersionTraits
import com.a67med.frame.library.countOf
import com.a67med.frame.library.creditsOf
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatRating
import com.a67med.frame.library.formatRuntime
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.genres
import com.a67med.frame.library.localShowNameKey
import com.a67med.frame.library.posterFacts
import com.a67med.frame.library.posterProgress
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameErrorState
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameLoadingState
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameProgressLine
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.PosterBadges
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject

private val detailJson = Json { ignoreUnknownKeys = true }

private val ImdbId = Regex("tt[0-9]{7,12}")

/** What a details page is about, whether or not a file of it is on this device. */
@Serializable
data class FrameMovieDetailScreen(
  val tmdbId: Int? = null,
  val localMediaId: Long? = null,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val libraryDao = koinInject<LibraryDao>()
    val store = koinInject<FrameLibraryStore>()
    val tmdb = koinInject<FrameTmdbClient>()
    val collectionRepository = koinInject<CinemaCollectionRepository>()
    val library by store.snapshot.collectAsState()
    val collections by collectionRepository.collections.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    val local = localMediaId?.let(library::mediaById) ?: tmdbId?.let(library::movieByTmdbId)
    val actions = rememberFrameMediaActions(snackbar, pageOf = local?.selectionKey)
    // A corrected match wins over the number this page was opened with.
    val movieId = if (local != null && localMediaId != null) local.tmdbId else local?.tmdbId ?: tmdbId
    var detail by remember(movieId) { mutableStateOf<TmdbMovieDetail?>(null) }
    var error by remember(movieId) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var isLoading by remember(movieId) { mutableStateOf(movieId != null) }
    LaunchedEffect(movieId, attempt) {
      if (movieId == null) return@LaunchedEffect
      isLoading = true
      error = null
      tmdb
        .getMovieDetails(movieId)
        .onSuccess { detail = it }
        .onFailure { error = tmdbProblem(it) }
      isLoading = false
    }
    LaunchedEffect(detail, local?.id) {
      val popularity = detail?.popularity ?: return@LaunchedEffect
      if (local != null && local.popularity <= 0.0 && popularity > 0.0) libraryDao.setPopularity(local.id, popularity)
    }

    val wikidata = detail?.externalIds?.wikidataId
    var tomatoes by remember(movieId, wikidata) { mutableStateOf<String?>(null) }
    LaunchedEffect(movieId, wikidata) {
      if (movieId != null && wikidata != null) tomatoes = tmdb.rottenTomatoesMovie(movieId, wikidata)
    }

    val shown = detail
    val isWaiting = !library.isLoaded || isLoading
    if (local == null && shown == null) {
      DetailPlaceholder(
        isWaiting = isWaiting,
        title = "Movie details unavailable",
        message = if (movieId == null) "This movie is no longer in your library." else error ?: tmdbProblem(null),
        onRetry = if (movieId != null) ({ attempt++ }) else null,
        onBack = { backStack.popSafely() },
      )
      return
    }

    val title = local?.title?.takeIf(String::isNotBlank) ?: shown?.title?.takeIf(String::isNotBlank) ?: "Movie"
    val posterPath = shown?.posterPath ?: local?.posterPath
    val backdropPath = shown?.backdropPath ?: local?.backdropPath
    val overview = shown?.overview?.takeIf(String::isNotBlank) ?: local?.overview.orEmpty()
    val genres = shown?.genres?.map { it.name }?.takeIf { it.isNotEmpty() } ?: local?.genres.orEmpty()
    val rating = local?.imdbRating?.takeIf { it > 0 } ?: shown?.voteAverage?.takeIf { it > 0 } ?: local?.voteAverage ?: 0.0
    val runtime = shown?.runtime?.takeIf { it > 0 } ?: local?.runtimeMinutes?.takeIf { it > 0 }
    val released = remember(shown?.releaseDate, local?.releaseDate) { CairoTime.parseReleaseDate(shown?.releaseDate ?: local?.releaseDate) }
    val facts =
      listOfNotNull(
        released?.formatDisplay() ?: local?.parsedYear?.toString(),
        runtime?.let(::formatRuntime),
        formatRating(rating)?.let { "★ $it" },
      )
    val cast =
      remember(shown, local?.castJson) {
        shown?.credits?.cast?.take(15) ?: local?.castJson?.let(::decodeCast).orEmpty()
      }
    val collection =
      remember(collections, local, movieId) {
        collections?.firstOrNull { group ->
          !group.hidden && group.entries.any { entry -> if (local != null) entry.media?.id == local.id else entry.tmdbId == movieId }
        }
      }

    DetailFrame(
      title = title,
      onBack = { backStack.popSafely() },
      imageUrl = FrameTmdbClient.backdropUrl(backdropPath, "w1280") ?: FrameTmdbClient.posterUrl(posterPath, "w500"),
      localUri = local?.documentUri,
      snackbar = snackbar,
      actions = {
        if (local != null) DetailTopButton(Icons.RoundedFilled.MoreVert, "More actions") { actions.show(local) }
      },
      heading = {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          FrameAsyncImage(
            url = FrameTmdbClient.posterUrl(posterPath, "w342"),
            localUri = local?.documentUri,
            contentDescription = null,
            modifier =
              Modifier
                .width(96.dp)
                .aspectRatio(2f / 3f)
                .posterSharedElement(local?.posterKey ?: movieId?.let { "poster-movie-$it" })
                .clip(FrameRadius.PosterShape),
          )
          DetailHeading(title, facts.joinToString(" · "), genres.take(3).joinToString(" · "), Modifier.weight(1f))
        }
      },
    ) {
      item(key = "actions", contentType = "actions") {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          if (local != null) {
            MovieActions(library, local, actions)
          } else {
            FrameStatusLabel("Not on this device", FrameTone.NEUTRAL)
          }
        }
      }
      if (overview.isNotBlank()) item(key = "overview", contentType = "text") { DetailText(overview, Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp)) }
      if (collection != null) {
        item(key = "collection", contentType = "panel") {
          FramePanel(Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp)) {
            FrameActionRow(
              title = collection.name,
              subtitle = "${countOf(collection.local.size, "movie")} in your library · ${collection.watchedCount} watched",
              icon = Icons.RoundedFilled.Collections,
              onClick = { backStack.navigateTo(FrameCollectionScreen(collection.id)) },
              trailing = { Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(20.dp), FrameTheme.colors.textSecondary) },
            )
          }
        }
      }
      if (cast.isNotEmpty()) castRow("Cast", cast) { backStack.navigateTo(FramePersonDetailScreen(it)) }
      if (local != null) item(key = "files", contentType = "panel") { FilesPanel(library, local, actions) }
      item(key = "about", contentType = "about") {
        val imdb = (shown?.externalIds?.imdbId ?: local?.imdbId)?.takeIf(ImdbId::matches)
        MovieLinks(imdb, movieId, tomatoes)
        DigitalRelease(shown)
      }
      val similar = shown?.recommendations?.results.orEmpty().distinctBy { it.id }.take(12)
      if (similar.isNotEmpty()) {
        item(key = "similar", contentType = "posters") {
          SimilarTitles(similar, library) { backStack.navigateTo(FrameMovieDetailScreen(tmdbId = it.id)) }
        }
      }
    }
  }
}

@Composable
private fun ColumnScope.MovieActions(
  library: LibrarySnapshot,
  movie: LibraryMediaEntity,
  actions: FrameMediaActions,
) {
  val progress = library.progressOf(movie)
  val unfinished = progress?.takeIf(ContinueWatchingEligibility::isUnfinished)
  val versions = library.versions.of(movie)
  PlayButton(
    label = if (unfinished != null) "Resume" else if (progress?.watched == true) "Watch again" else "Play",
    timeLeft = unfinished?.takeIf { it.durationMs > 0 }?.let { formatTimeLeft(it.durationMs - it.positionMs) },
    fraction = unfinished?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs },
    onClick = { actions.play(movie) },
  )
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val watched = progress?.watched == true
    QuickAction(
      icon = if (watched) Icons.RoundedFilled.CheckCircle else Icons.RoundedFilled.Check,
      label = if (watched) "Watched" else "Mark watched",
      isOn = watched,
      onClick = { actions.setWatched(listOf(movie), !watched) },
    )
    if (versions.size > 1) QuickAction(Icons.RoundedFilled.Layers, "Versions", onClick = { actions.chooseVersion(movie) })
    QuickAction(Icons.RoundedFilled.Collections, "Collection", onClick = { actions.collect(listOf(movie)) })
    QuickAction(
      icon = Icons.RoundedFilled.Edit,
      label = if (movie.tmdbId == null) "Find details" else "Match",
      onClick = { actions.match(movie) },
    )
  }
}

/** The main button of a page. What is left to watch belongs to it, so it carries the progress too. */
@Composable
private fun PlayButton(
  label: String,
  timeLeft: String?,
  fraction: Float?,
  onClick: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FrameButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
      Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
      Text(
        listOfNotNull(label, timeLeft).joinToString(" · "),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (fraction != null && fraction > 0f) FrameProgressLine(fraction, Modifier.fillMaxWidth(), onArtwork = false)
  }
}

@Composable
private fun RowScope.QuickAction(
  icon: AppIcon,
  label: String,
  isOn: Boolean = false,
  onClick: () -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val interaction = remember { MutableInteractionSource() }
  val tint by animateColorAsState(if (isOn) colors.accent else colors.textPrimary, motion.fade(), label = "quickAction")
  Column(
    Modifier
      .weight(1f)
      .appPressFeedback(interaction, pressedScale = 0.95f, reduceMotion = motion.reduced)
      .clip(FrameRadius.CardShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
      .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
      .heightIn(min = 60.dp)
      .padding(horizontal = 6.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
  ) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun FilesPanel(
  library: LibrarySnapshot,
  movie: LibraryMediaEntity,
  actions: FrameMediaActions,
) {
  val context = LocalContext.current
  val versions = library.versions.of(movie)
  FramePanel(Modifier.padding(20.dp, 22.dp, 20.dp, 0.dp), title = if (versions.size > 1) "Files" else "File") {
    for (file in versions) {
      FrameActionRow(
        title = file.fileName,
        subtitle =
          (VersionTraits.of(file.fileName).labels + Formatter.formatShortFileSize(context, file.fileSize)).joinToString(" · "),
        icon = if (versions.size > 1 && file.id == versions.first().id) Icons.RoundedFilled.CheckCircle else Icons.RoundedFilled.Movie,
        onClick = if (versions.size > 1) ({ actions.chooseVersion(movie) }) else null,
      )
    }
  }
}

@Composable
private fun MovieLinks(
  imdb: String?,
  tmdbId: Int?,
  tomatoes: String?,
) {
  val links =
    buildList {
      if (imdb != null) add(Triple("IMDb", app.gyrolet.mpvrx.R.drawable.ic_site_imdb, "https://www.imdb.com/title/$imdb/"))
      if (tmdbId != null && tmdbId > 0) {
        add(Triple("Letterboxd", app.gyrolet.mpvrx.R.drawable.ic_site_letterboxd, "https://letterboxd.com/tmdb/$tmdbId/"))
      }
      if (!tomatoes.isNullOrBlank()) add(Triple("Rotten Tomatoes", app.gyrolet.mpvrx.R.drawable.ic_site_rottentomatoes, tomatoes))
    }
  if (links.isEmpty()) return
  Row(Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    links.forEach { (name, logo, url) -> MovieSiteLink(name, logo, url) }
  }
}

@Composable
private fun DigitalRelease(detail: TmdbMovieDetail?) {
  val dates =
    remember(detail) {
      detail
        ?.releaseDates
        ?.results
        .orEmpty()
        .flatMap { country -> country.releaseDates.filter { it.type == 4 }.map { country.countryCode to it } }
        .mapNotNull { (country, entry) -> CairoTime.parseReleaseDate(entry.releaseDate)?.let { Triple(country, it, entry.note) } }
        .sortedBy { it.second.calendarDate }
    }
  val first = dates.firstOrNull() ?: return
  val markets = dates.map { it.first }.distinct().size
  val notes = dates.mapNotNull { it.third?.takeIf(String::isNotBlank) }.distinct().take(3)
  FramePanel(Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp)) {
    FrameActionRow(
      title = "Digital release ${first.second.formatDisplay()}",
      subtitle = (listOf("Reported in ${countOf(markets, "market")}") + notes).joinToString(" · "),
      icon = Icons.RoundedFilled.CalendarToday,
      onClick = null,
    )
  }
}

/** TMDB's suggestions. The ones on this device say so; the others can only be read about. */
@Composable
private fun SimilarTitles(
  titles: List<TmdbMediaSummary>,
  library: LibrarySnapshot,
  onOpen: (TmdbMediaSummary) -> Unit,
) {
  Column(Modifier.padding(top = 12.dp)) {
    FrameSectionHeader(title = "More like this")
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      items(titles, key = { it.id }) { hit ->
        val local = library.movieByTmdbId(hit.id)
        FramePosterCard(
          title = hit.displayTitle,
          subtitle = if (local != null) "In your library" else hit.displayDate?.take(4).orEmpty(),
          posterUrl = FrameTmdbClient.posterUrl(hit.posterPath),
          badges = if (local != null && library.isWatched(local)) PosterBadges(PosterBadges.State.Watched) else PosterBadges.None,
          onClick = { onOpen(hit) },
          modifier = Modifier.width(118.dp),
        )
      }
    }
  }
}

@Serializable
data class FrameSeriesDetailScreen(
  val seriesTmdbId: Int? = null,
  val localSeriesTitle: String? = null,
  val localSeriesKey: String? = null,
  /** The season to show first. Without it, that of the next episode. */
  val season: Int? = null,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val store = koinInject<FrameLibraryStore>()
    val manager = koinInject<SmartLibraryManager>()
    val tmdb = koinInject<FrameTmdbClient>()
    val library by store.snapshot.collectAsState()
    val continueItems by manager.continueWatching.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    // Matching a show gives it another key, so the page holds on to one of its episodes as well.
    var anchor by rememberSaveable { mutableLongStateOf(0L) }
    val showKey = remember(library, anchor) { resolveShowKey(library, anchor) }
    val actions = rememberFrameMediaActions(snackbar, pageOf = showKey)
    val episodes = showKey?.let { library.shows[it] }.orEmpty()
    LaunchedEffect(showKey) { episodes.firstOrNull()?.let { anchor = it.id } }

    val seriesId = episodes.firstNotNullOfOrNull { it.seriesTmdbId } ?: seriesTmdbId.takeIf { episodes.isEmpty() || localSeriesKey == null }
    var detail by remember(seriesId) { mutableStateOf<TmdbTvDetail?>(null) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var isLoading by remember(seriesId) { mutableStateOf(seriesId != null) }
    LaunchedEffect(seriesId, attempt) {
      if (seriesId == null) return@LaunchedEffect
      isLoading = true
      error = null
      tmdb
        .getTvDetails(seriesId)
        .onSuccess { detail = it }
        .onFailure { error = tmdbProblem(it) }
      isLoading = false
    }

    val stored = seriesId?.let(library.seriesById::get)
    val shown = detail
    if (episodes.isEmpty() && shown == null && stored == null) {
      DetailPlaceholder(
        isWaiting = !library.isLoaded || isLoading,
        title = "Show details unavailable",
        message = if (seriesId == null) "This show is no longer in your library." else error ?: tmdbProblem(null),
        onRetry = if (seriesId != null) ({ attempt++ }) else null,
        onBack = { backStack.popSafely() },
      )
      return
    }

    val title = stored?.title?.takeIf(String::isNotBlank) ?: shown?.name?.takeIf(String::isNotBlank) ?: episodes.firstOrNull()?.title ?: localSeriesTitle ?: "TV show"
    val overview = shown?.overview?.takeIf(String::isNotBlank) ?: stored?.overview.orEmpty()
    val rating = stored?.imdbRating?.takeIf { it > 0 } ?: shown?.voteAverage?.takeIf { it > 0 } ?: stored?.voteAverage ?: 0.0
    val genres = shown?.genres?.map { it.name }?.takeIf { it.isNotEmpty() } ?: stored?.genresCsv?.split(',')?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()
    val seasonLengths =
      remember(shown, stored?.seasonEpisodeCountsJson) {
        shown?.seasons?.associate { it.seasonNumber to it.episodeCount }?.takeIf { it.isNotEmpty() }
          ?: runCatching { detailJson.decodeFromString<Map<Int, Int>>(stored?.seasonEpisodeCountsJson ?: "{}") }.getOrDefault(emptyMap())
      }
    val seasons =
      remember(episodes) {
        episodes.groupBy { it.seasonNumber }.toList().sortedBy { (season, _) ->
          when (season) {
            null -> Int.MAX_VALUE
            0 -> Int.MAX_VALUE - 1
            else -> season
          }
        }
      }
    val next =
      continueItems?.firstOrNull { it.showKey == showKey && it.media != null }?.media
        ?: episodes.filter { library.isInProgress(it) }.maxByOrNull { library.progressOf(it)?.lastWatchedAt ?: 0L }
        ?: episodes.firstOrNull { !library.isWatched(it) }
        ?: episodes.firstOrNull()
    var chosenSeason by rememberSaveable(showKey) { mutableStateOf(this.season?.toString()) }
    val season = seasons.firstOrNull { it.first.toString() == chosenSeason } ?: seasons.firstOrNull { it.first == next?.seasonNumber } ?: seasons.firstOrNull()

    DetailFrame(
      title = title,
      onBack = { backStack.popSafely() },
      imageUrl =
        FrameTmdbClient.backdropUrl(shown?.backdropPath ?: stored?.backdropPath ?: episodes.firstOrNull()?.backdropPath, "w1280")
          ?: FrameTmdbClient.posterUrl(stored?.posterPath ?: shown?.posterPath, "w500"),
      localUri = episodes.firstOrNull()?.documentUri,
      snackbar = snackbar,
      actions = {
        if (showKey != null) DetailTopButton(Icons.RoundedFilled.MoreVert, "More actions") { actions.showSeries(showKey) }
      },
      heading = {
        DetailHeading(
          title = title,
          facts =
            listOfNotNull(
              (shown?.firstAirDate ?: stored?.firstAirDate)?.take(4)?.takeIf(String::isNotBlank),
              if (episodes.isNotEmpty()) "${countOf(episodes.size, "episode")} here" else null,
              formatRating(rating)?.let { "★ $it" },
            ).joinToString(" · "),
          genres = genres.take(3).joinToString(" · "),
        )
      },
    ) {
      item(key = "actions", contentType = "actions") {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          if (next == null) {
            FrameStatusLabel("Not on this device", FrameTone.NEUTRAL)
          } else {
            val progress = library.progressOf(next)
            val unfinished = progress?.takeIf(ContinueWatchingEligibility::isUnfinished)
            val verb = if (unfinished != null) "Resume" else if (progress?.watched == true) "Watch again" else "Play"
            PlayButton(
              label = listOfNotNull(verb, next.episodeCode()).joinToString(" "),
              timeLeft = unfinished?.takeIf { it.durationMs > 0 }?.let { formatTimeLeft(it.durationMs - it.positionMs) },
              fraction = unfinished?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs },
              onClick = { actions.play(next) },
            )
          }
        }
      }
      if (overview.isNotBlank()) item(key = "overview", contentType = "text") { DetailText(overview, Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp)) }
      if (season != null) {
        item(key = "seasons", contentType = "seasons") {
          SeasonHeader(
            seasons = seasons.map { it.first },
            selected = season.first,
            onSelect = { chosenSeason = it.toString() },
            episodes = season.second,
            watched = season.second.count(library::isWatched),
            aired = season.first?.let(seasonLengths::get),
            onSetWatched = { actions.setWatched(season.second, it) },
          )
        }
        items(season.second, key = { "episode-${it.id}" }, contentType = { "episode" }) { episode ->
          EpisodeRow(library, episode, actions, Modifier.padding(horizontal = 16.dp, vertical = 5.dp))
        }
      }
      val cast = shown?.credits?.cast?.take(15) ?: stored?.castJson?.let(::decodeCast).orEmpty()
      if (cast.isNotEmpty()) castRow("Cast", cast) { backStack.navigateTo(FramePersonDetailScreen(it)) }
    }
  }

  private fun resolveShowKey(
    library: LibrarySnapshot,
    anchor: Long,
  ): String? {
    val key = localSeriesKey ?: seriesTmdbId?.let { "tmdb:$it" }
    if (key != null && key in library.shows) return key
    library.mediaById(anchor)?.let(library::showKeyOf)?.let { return it }
    return library.shows.entries
      .firstOrNull { (_, episodes) ->
        episodes.any { key == "local:${it.localShowNameKey()}" || key == null && it.title.equals(localSeriesTitle, ignoreCase = true) }
      }?.key
  }
}

@Composable
private fun SeasonHeader(
  seasons: List<Int?>,
  selected: Int?,
  onSelect: (Int?) -> Unit,
  episodes: List<LibraryMediaEntity>,
  watched: Int,
  aired: Int?,
  onSetWatched: (Boolean) -> Unit,
) {
  Column(Modifier.padding(top = 22.dp, bottom = 4.dp)) {
    if (seasons.size > 1) {
      LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(seasons) { season -> FrameChip(seasonName(season), season == selected, { onSelect(season) }) }
      }
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        if (seasons.size <= 1) {
          Text(
            seasonName(selected),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = FrameTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
          )
        }
        val here = if (aired != null && aired > episodes.size) "${episodes.size} of $aired episodes here" else countOf(episodes.size, "episode")
        Text("$here · $watched watched", style = MaterialTheme.typography.bodySmall, color = FrameTheme.colors.textSecondary)
      }
      val allWatched = watched >= episodes.size
      FrameGhostButton(onClick = { onSetWatched(!allWatched) }) {
        Text(if (allWatched) "Mark not watched" else "Mark watched", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

private fun seasonName(season: Int?): String =
  when (season) {
    null -> "Episodes"
    0 -> "Specials"
    else -> "Season $season"
  }

@Composable
private fun EpisodeRow(
  library: LibrarySnapshot,
  episode: LibraryMediaEntity,
  actions: FrameMediaActions,
  modifier: Modifier,
) {
  val progress = library.progressOf(episode)
  val unfinished = progress?.takeIf(ContinueWatchingEligibility::isUnfinished)
  FrameMediaRow(
    title = listOfNotNull(episode.episodeNumber?.toString(), episode.episodeTitle?.takeIf(String::isNotBlank) ?: "Episode".takeIf { episode.episodeNumber != null } ?: episode.fileName).joinToString(" · "),
    subtitle =
      unfinished?.takeIf { it.durationMs > 0 }?.let { formatTimeLeft(it.durationMs - it.positionMs) }
        ?: episode.runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntime)
        ?: progress?.durationMs?.takeIf { it > 0 }?.let { formatRuntime((it / 60_000).toInt().coerceAtLeast(1)) },
    supporting = episode.overview.ifBlank { episode.fileName },
    imageUrl = FrameTmdbClient.stillUrl(episode.stillPath),
    localUri = episode.documentUri,
    artwork = RowArtwork.STILL,
    watched = progress?.watched == true,
    progress = unfinished?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs },
    onClick = { actions.play(episode) },
    onClickLabel = if (unfinished != null) "Resume" else "Play",
    onLongClick = { actions.show(episode) },
    modifier = modifier,
    trailing = {
      FrameIconButton({ actions.show(episode) }, Icons.RoundedFilled.MoreVert, "Actions for ${episode.episodeCode() ?: "this episode"}", containerColor = Color.Transparent, tint = FrameTheme.colors.textSecondary)
    },
  )
}

@Serializable
data class FramePersonDetailScreen(
  val personId: Int,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val tmdb = koinInject<FrameTmdbClient>()
    val library by koinInject<FrameLibraryStore>().snapshot.collectAsState()
    var person by remember { mutableStateOf<TmdbPersonDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var role by rememberSaveable { mutableStateOf("any") }
    var attempt by remember { mutableIntStateOf(0) }
    // Known without a connection, because the cast of every title in the library is stored with it.
    var isOffline by remember { mutableStateOf(false) }
    val local by produceState<LocalCredits?>(null, library) {
      value = withContext(Dispatchers.Default) { library.creditsOf(personId) }
    }
    LaunchedEffect(personId, attempt) {
      isLoading = true
      error = null
      tmdb
        .getPersonDetails(personId)
        .onSuccess { person = it }
        .onFailure {
          error = tmdbProblem(it)
          isOffline = it is TmdbOfflineException
        }
      isLoading = false
    }
    val listState = rememberLazyListState()
    val name = person?.name ?: local?.person?.name
    // The name is large in the page, so the bar only says it once that is gone.
    val isHeadingGone by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    FrameScreen(if (name == null) "Person" else if (isHeadingGone) name else "", { backStack.popSafely() }, isScrolled = rememberIsScrolled(listState)) { bars ->
      val shown = person
      if (name == null) {
        Box(Modifier.fillMaxSize().padding(bars), contentAlignment = Alignment.Center) {
          if (isLoading) {
            FrameLoadingState()
          } else {
            FrameErrorState("Couldn’t load this person", error ?: tmdbProblem(null), onRetry = { attempt++ })
          }
        }
        return@FrameScreen
      }
      val credits =
        remember(shown, role) {
          RadarAggregator
            .filterFilmography(shown?.combinedCredits?.cast.orEmpty(), shown?.combinedCredits?.crew.orEmpty(), role)
            .distinctBy { "${it.first.mediaType}:${it.first.id}" }
            .sortedByDescending { it.first.displayDate ?: "0000-00-00" }
        }
      LazyColumn(state = listState, contentPadding = frameListPadding(bars, horizontal = 0.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "person", contentType = "person") { PersonHeading(name, shown?.profilePath ?: local?.person?.profilePath, shown?.knownForDepartment) }
        val biography = shown?.biography
        if (!biography.isNullOrBlank()) item(key = "biography", contentType = "text") { DetailText(biography, Modifier.padding(20.dp, 12.dp, 20.dp, 0.dp)) }
        local?.let { credit ->
          item(key = "local", contentType = "shelf") { LocalCreditsShelf(credit, library, { backStack.navigateTo(it) }, Modifier.padding(top = 16.dp)) }
        }
        if (shown == null) {
          item(key = "filmography", contentType = "state") {
            if (isLoading) {
              FrameLoadingState(modifier = Modifier.padding(vertical = 32.dp))
            } else if (isOffline) {
              // Chosen that way, so it is no error.
              DetailText("Offline mode is on. Turn it off in Settings to see everything $name was part of.", Modifier.padding(20.dp, 24.dp, 20.dp, 0.dp))
            } else {
              FrameErrorState("The full filmography couldn’t be loaded", error ?: tmdbProblem(null), onRetry = { attempt++ })
            }
          }
          return@LazyColumn
        }
        item(key = "roles", contentType = "roles") {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
          ) {
            items(listOf("any" to "All credits", "acting" to "Acting", "directing" to "Directing")) { (value, label) ->
              FrameChip(label, role == value, { role = value }, count = credits.size.takeIf { role == value })
            }
          }
        }
        items(credits, key = { "${it.first.mediaType}:${it.first.id}" }, contentType = { "credit" }) { (credit, part) ->
          val isShow = credit.mediaType == "tv"
          val isLocal = if (isShow) "tmdb:${credit.id}" in library.shows else library.movieByTmdbId(credit.id) != null
          FrameMediaRow(
            title = credit.displayTitle,
            subtitle = listOf(CairoTime.parseReleaseDate(credit.displayDate)?.formatDisplay() ?: "No date yet", if (isShow) "TV show" else "Movie").joinToString(" · "),
            supporting = part,
            supportingLines = 1,
            imageUrl = FrameTmdbClient.posterUrl(credit.posterPath, "w185"),
            status = if (isLocal) "In your library" to FrameTone.GOOD else null,
            onClick = { backStack.navigateTo(if (isShow) FrameSeriesDetailScreen(seriesTmdbId = credit.id) else FrameMovieDetailScreen(tmdbId = credit.id)) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PersonHeading(
  name: String,
  profilePath: String?,
  department: String?,
) {
  Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    FrameAsyncImage(
      FrameTmdbClient.profileUrl(profilePath, "w342"),
      null,
      Modifier.size(92.dp).clip(CircleShape),
      placeholderContent = { Text(initialsOf(name), style = MaterialTheme.typography.titleLarge, color = FrameTheme.colors.textTertiary) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        name,
        style = MaterialTheme.typography.headlineSmall,
        fontFamily = fontFamilyForText(name),
        fontWeight = FontWeight.SemiBold,
        color = FrameTheme.colors.textPrimary,
      )
      if (!department.isNullOrBlank()) Text(department, style = MaterialTheme.typography.bodyMedium, color = FrameTheme.colors.textSecondary)
    }
  }
}

/** What can be watched right away comes before the filmography. */
@Composable
private fun LocalCreditsShelf(
  credits: LocalCredits,
  library: LibrarySnapshot,
  onOpen: (Screen) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier) {
    FrameSectionHeader(title = "In your library")
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      items(credits.movies, key = { it.id }, contentType = { "poster" }) { movie ->
        val progress = library.progressOf(movie)
        FramePosterCard(
          title = movie.title,
          subtitle = movie.posterFacts(),
          posterUrl = FrameTmdbClient.posterUrl(movie.posterPath),
          localUri = movie.documentUri,
          badges = if (progress?.watched == true) PosterBadges(PosterBadges.State.Watched) else PosterBadges.None,
          progress = progress?.posterProgress(),
          onClick = { onOpen(movie.detailsScreen()) },
          modifier = Modifier.width(118.dp),
        )
      }
      items(credits.shows, key = { it.key }, contentType = { "poster" }) { show ->
        FramePosterCard(
          title = show.title,
          subtitle = countOf(show.episodes.size, "episode"),
          posterUrl = FrameTmdbClient.posterUrl(show.series?.posterPath ?: show.head.posterPath),
          localUri = show.head.documentUri,
          onClick = { onOpen(FrameSeriesDetailScreen(show.head.seriesTmdbId, show.title, show.key)) },
          modifier = Modifier.width(118.dp),
        )
      }
    }
  }
}

/** The page frame of a title: artwork up to the status bar, which moves slower than the text over it. */
@Composable
internal fun DetailFrame(
  title: String,
  onBack: () -> Unit,
  imageUrl: String?,
  localUri: String?,
  snackbar: SnackbarHostState,
  listState: LazyListState = rememberLazyListState(),
  actions: @Composable RowScope.() -> Unit = {},
  heading: @Composable ColumnScope.() -> Unit,
  content: LazyListScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val density = LocalDensity.current
  val window = LocalWindowInfo.current.containerSize
  val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val heroHeight =
    with(density) {
      val width = window.width.toDp()
      val height = window.height.toDp()
      minOf(width * 0.82f, height * 0.62f, 440.dp).coerceAtLeast(220.dp) + statusBar
    }
  val barSolid by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > with(density) { (heroHeight - 120.dp).toPx() } }
  }
  Box(Modifier.fillMaxSize().background(colors.background)) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 36.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
      item(key = "hero", contentType = "hero") {
        // The artwork moves slower than its frame, so it must not reach past the end of the fade.
        Box(Modifier.fillMaxWidth().height(heroHeight).clipToBounds()) {
          FrameAsyncImage(
            url = imageUrl,
            localUri = localUri,
            contentDescription = null,
            modifier =
              // A hair shorter than the fade over it, or its last row of pixels stays visible as a line.
              Modifier.fillMaxSize().padding(bottom = 1.dp).graphicsLayer {
                if (!motion.reduced && listState.firstVisibleItemIndex == 0) translationY = listState.firstVisibleItemScrollOffset * 0.35f
              },
          )
          Box(
            Modifier.fillMaxSize().background(
              Brush.verticalGradient(
                0f to colors.background.copy(alpha = 0.46f),
                0.28f to Color.Transparent,
                0.52f to colors.background.copy(alpha = 0.22f),
                1f to colors.background,
              ),
            ),
          )
          Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp).padding(top = statusBar + 60.dp),
            verticalArrangement = Arrangement.Bottom,
            content = heading,
          )
        }
      }
      content()
    }
    DetailBar(barSolid) {
      DetailTopButton(Icons.RoundedFilled.ArrowBack, "Back", onBack)
      DetailBarTitle(title, barSolid)
      actions()
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
  }
}

/** The bar over the artwork of a page. It gets a ground of its own once text scrolls under it. */
@Composable
internal fun DetailBar(
  isSolid: Boolean,
  content: @Composable RowScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val ground by animateColorAsState(if (isSolid) colors.surfaceSecondary else colors.surfaceSecondary.copy(alpha = 0f), frameMotion().fade(), label = "detailBar")
  Row(
    Modifier
      .fillMaxWidth()
      .background(ground)
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
      .heightIn(min = FrameSizes.TopBarHeight)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
  )
}

/** The title of the page, once the large one has left the screen. */
@Composable
internal fun RowScope.DetailBarTitle(
  title: String,
  isVisible: Boolean,
) {
  val motion = frameMotion()
  Box(Modifier.weight(1f)) {
    androidx.compose.animation.AnimatedVisibility(isVisible, enter = motion.rise(), exit = motion.sink()) {
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontFamily = fontFamilyForText(title),
        fontWeight = FontWeight.SemiBold,
        color = FrameTheme.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun DetailTopButton(
  icon: AppIcon,
  description: String,
  onClick: () -> Unit,
) {
  FrameIconButton(onClick, icon, description, containerColor = FrameTheme.colors.background.copy(alpha = 0.58f), tint = FrameTheme.colors.textPrimary)
}

@Composable
internal fun DetailHeading(
  title: String,
  facts: String,
  genres: String,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      title,
      style = MaterialTheme.typography.headlineMedium,
      fontFamily = fontFamilyForText(title),
      fontWeight = FontWeight.SemiBold,
      color = colors.textPrimary,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.semantics { heading() },
    )
    if (facts.isNotBlank()) Text(facts, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary.copy(alpha = 0.86f))
    if (genres.isNotBlank()) Text(genres, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
  }
}

/** A long text that opens in place when it does not fit. */
@Composable
internal fun DetailText(
  text: String,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  var expanded by rememberSaveable(text) { mutableStateOf(false) }
  var overflows by remember(text) { mutableStateOf(false) }
  Column(
    modifier
      .fillMaxWidth()
      .animateContentSize(motion.settle())
      .then(
        if (overflows || expanded) {
          Modifier.clickable(
            remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClickLabel = if (expanded) "Show less" else "Read more",
          ) { expanded = !expanded }
        } else {
          Modifier
        },
      ),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.textSecondary,
      maxLines = if (expanded) Int.MAX_VALUE else 4,
      overflow = TextOverflow.Ellipsis,
      onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
    )
    if (overflows || expanded) {
      Text(if (expanded) "Show less" else "Read more", style = MaterialTheme.typography.labelLarge, color = colors.accent)
    }
  }
}

@Composable
private fun DetailPlaceholder(
  isWaiting: Boolean,
  title: String,
  message: String,
  onRetry: (() -> Unit)?,
  onBack: () -> Unit,
) {
  FrameScreen("", onBack) { bars ->
    Box(Modifier.fillMaxSize().padding(bars), contentAlignment = Alignment.Center) {
      if (isWaiting) FrameLoadingState() else FrameErrorState(title, message, onRetry = onRetry)
    }
  }
}

private fun LazyListScope.castRow(
  title: String,
  cast: List<TmdbCastMember>,
  onOpen: (Int) -> Unit,
) {
  item(key = "cast", contentType = "cast") {
    val colors = FrameTheme.colors
    Column(Modifier.padding(top = 12.dp)) {
      FrameSectionHeader(title = title)
      LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(cast, key = { index, member -> "${member.id}_$index" }) { _, member ->
          Column(
            Modifier
              .width(92.dp)
              .clip(FrameRadius.CardShape)
              .clickable(role = Role.Button) { onOpen(member.id) }
              .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            FrameAsyncImage(
              FrameTmdbClient.profileUrl(member.profilePath, "w185"),
              null,
              Modifier.size(68.dp).clip(CircleShape),
              placeholderContent = { Icon(Icons.RoundedFilled.Person, null, Modifier.size(26.dp), colors.textTertiary) },
            )
            Text(
              member.name,
              style = MaterialTheme.typography.labelMedium,
              color = colors.textPrimary,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(top = 4.dp),
            )
            val character = member.character
            if (!character.isNullOrBlank()) {
              Text(character, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }
}

private fun decodeCast(stored: String): List<TmdbCastMember> =
  runCatching { detailJson.decodeFromString<List<LocalCastSummary>>(stored) }
    .getOrDefault(emptyList())
    .map { TmdbCastMember(it.id, it.name, it.character, it.profilePath) }

@Composable
private fun MovieSiteLink(
  name: String,
  logo: Int,
  url: String,
) {
  val context = LocalContext.current
  val interaction = remember { MutableInteractionSource() }
  Box(
    Modifier
      .size(48.dp)
      .appPressFeedback(interaction, pressedScale = 0.92f, reduceMotion = frameMotion().reduced)
      .clip(CircleShape)
      .background(FrameTheme.colors.surfacePanel)
      .border(1.dp, FrameTheme.colors.borderSubtle, CircleShape)
      .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Open") { context.openFrameLink(url) },
    contentAlignment = Alignment.Center,
  ) {
    Image(
      painter = androidx.compose.ui.res.painterResource(logo),
      contentDescription = "Open on $name",
      modifier = Modifier.size(26.dp),
    )
  }
}

/** The details page of anything in the library. */
internal fun LibraryMediaEntity.detailsScreen(): Screen =
  if (mediaKind == LocalMediaKind.EPISODE.name) {
    FrameSeriesDetailScreen(seriesTmdbId, title, if (seriesTmdbId != null) null else "local:${localShowNameKey()}", seasonNumber)
  } else {
    FrameMovieDetailScreen(tmdbId = tmdbId, localMediaId = id)
  }
