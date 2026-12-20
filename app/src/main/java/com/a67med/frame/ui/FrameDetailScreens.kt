/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.CairoTime
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCastMember
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.TmdbMovieDetail
import com.a67med.frame.core.TmdbPersonDetail
import com.a67med.frame.core.TmdbTvDetail
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.LocalCastSummary
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.library.localShowNameKey
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import java.util.Locale

private val castJson = Json { ignoreUnknownKeys = true }


@Serializable
data class FrameMovieDetailScreen(
  val tmdbId: Int? = null,
  val localMediaId: Long? = null,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryDao = koinInject<LibraryDao>()
    val watchHistoryDao = koinInject<WatchHistoryDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()
    val libraryManager = koinInject<SmartLibraryManager>()
    val prefs = koinInject<FramePreferences>()

    val watchHistory by remember(watchHistoryDao) { watchHistoryDao.observeHistory() }.collectAsState(initial = emptyList())
    var localMedia by remember { mutableStateOf<LibraryMediaEntity?>(null) }
    var tmdbDetail by remember { mutableStateOf<TmdbMovieDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showMatchDialog by remember { mutableStateOf(false) }

    val resolvedTmdbId = tmdbId ?: localMedia?.tmdbId

    LaunchedEffect(tmdbId, localMediaId, reloadKey) {
      isLoading = true
      loadError = null
      localMedia =
        when {
          localMediaId != null -> libraryDao.getMediaById(localMediaId)
          tmdbId != null -> libraryDao.getMovieByTmdbId(tmdbId)
          else -> null
        }
      val idToLoad = tmdbId ?: localMedia?.tmdbId
      if (idToLoad != null) {
        tmdbClient
          .getMovieDetails(idToLoad)
          .onSuccess { detail ->
            tmdbDetail = detail
            val currentLocal = localMedia
            if (currentLocal != null && currentLocal.popularity <= 0.0 && detail.popularity > 0.0) {
              val enriched = currentLocal.copy(popularity = detail.popularity)
              localMedia = enriched
              runCatching { libraryDao.updateMedia(enriched) }
            }
          }
          .onFailure { err -> if (localMedia == null) loadError = err.message ?: "Unable to load movie details" }
      }
      isLoading = false
    }


    val imdb = (tmdbDetail?.externalIds?.imdbId ?: localMedia?.imdbId)?.takeIf { it.matches(Regex("tt[0-9]{7,12}")) }
    val wikidata = tmdbDetail?.externalIds?.wikidataId
    var tomatoes by remember(resolvedTmdbId, wikidata) { mutableStateOf<String?>(null) }
    LaunchedEffect(resolvedTmdbId, wikidata) {
      if (resolvedTmdbId != null && wikidata != null) tomatoes = tmdbClient.rottenTomatoesMovie(resolvedTmdbId, wikidata)
    }

    val title = tmdbDetail?.title?.ifBlank { null } ?: localMedia?.title ?: "Movie"
    val overview = tmdbDetail?.overview?.ifBlank { null } ?: localMedia?.overview.orEmpty()
    val posterPath = tmdbDetail?.posterPath ?: localMedia?.posterPath
    val backdropPath = tmdbDetail?.backdropPath ?: localMedia?.backdropPath
    val releaseDate = tmdbDetail?.releaseDate ?: localMedia?.releaseDate
    val parsedDate = remember(releaseDate) { CairoTime.parseReleaseDate(releaseDate) }
    val runtime = tmdbDetail?.runtime ?: localMedia?.runtimeMinutes
    val rating = tmdbDetail?.voteAverage?.takeIf { it > 0 } ?: localMedia?.voteAverage ?: 0.0
    val genres =
      remember(tmdbDetail, localMedia?.genresCsv) {
        tmdbDetail?.genres?.map { it.name }
          ?: localMedia?.genresCsv?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
      }
    val progress =
      remember(watchHistory, localMedia?.documentUri) {
        val uri = localMedia?.documentUri ?: return@remember null
        watchHistory.firstOrNull { it.documentUri == uri }
      }
    val cast = remember(tmdbDetail, localMedia?.castJson) {
      tmdbDetail?.credits?.cast?.take(15)
        ?: localMedia?.castJson?.let { raw ->
          runCatching { castJson.decodeFromString<List<LocalCastSummary>>(raw) }
            .getOrNull()
            ?.map { TmdbCastMember(it.id, it.name, it.character, it.profilePath) }
        }.orEmpty()
    }

    val digitalDates =
      remember(tmdbDetail) {
        tmdbDetail?.releaseDates?.results
          .orEmpty()
          .flatMap { c -> c.releaseDates.filter { it.type == 4 }.map { c.countryCode to it } }
          .mapNotNull { (cc, entry) -> CairoTime.parseReleaseDate(entry.releaseDate)?.let { Triple(cc, it, entry.note) } }
          .sortedBy { it.second.calendarDate }
      }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
      },
    ) { padding ->
      when {
        isLoading && localMedia == null && tmdbDetail == null -> {
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        !isLoading && localMedia == null && tmdbDetail == null -> {
          Column(
            modifier = Modifier.fillMaxSize().padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            FrameEmptyState(
              title = "Movie details unavailable",
              message = loadError ?: "Check your connection or TMDB settings and try again.",
            )
            OutlinedButton(onClick = { reloadKey++ }) { Text("Retry") }
          }
        }
        else -> {
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 40.dp),
      ) {
        item(key = "movie_hero", contentType = "hero") {
          Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            FrameAsyncImage(
              url = FrameTmdbClient.backdropUrl(backdropPath, "w780") ?: FrameTmdbClient.posterUrl(posterPath, "w500"),
              contentDescription = title,
              localUri = localMedia?.documentUri,
              modifier = Modifier.fillMaxSize(),
            )
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      listOf(Color.Transparent, MaterialTheme.colorScheme.background),
                    ),
                  ),
            )
            Row(
              modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              val posterTransitionKey =
                (resolvedTmdbId?.takeIf { it > 0 } ?: localMediaId)?.let { "poster-movie-$it" }
              FrameAsyncImage(
                url = FrameTmdbClient.posterUrl(posterPath, "w342"),
                localUri = localMedia?.documentUri,
                contentDescription = title,
                modifier =
                  Modifier
                    .width(88.dp)
                    .aspectRatio(2f / 3f)
                    .posterSharedElement(posterTransitionKey)
                    .clip(RoundedCornerShape(10.dp)),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, fontFamily = app.gyrolet.mpvrx.ui.theme.fontFamilyForText(title), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val metaParts =
                  buildList {
                    parsedDate?.let { add(it.formatDisplay()) }
                    if (runtime != null && runtime > 0) add("${runtime}m")
                    if (rating > 0.1) add("★ ${String.format(Locale.US, "%.1f", rating)}")
                  }
                if (metaParts.isNotEmpty()) {
                  Text(
                    metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (genres.isNotEmpty()) {
                  Text(
                    genres.take(3).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }

        item(key = "movie_body", contentType = "body") {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val playable = localMedia
            if (playable != null) {
              val hasResume = progress?.posterProgress() != null
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                  onClick = {
                    scope.launch {
                      if (hasResume && progress != null) {
                        libraryManager.launchHistory(context, progress)
                      } else {
                        libraryManager.launchPlayback(context, playable)
                      }
                    }
                  },
                  enabled = playable.available,
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(if (!playable.available) "Unavailable" else if (hasResume) "Resume" else "Play")
                }
                FilledTonalButton(onClick = { showMatchDialog = true }) {
                  Text("Match")
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      if (progress != null) libraryManager.setWatched(progress, !progress.watched) else libraryManager.markWatched(playable)
                    }
                  },
                ) {
                  Text(if (progress?.watched == true) "Mark unwatched" else "Mark watched")
                }
                OutlinedButton(
                  enabled = !isRefreshing,
                  onClick = {
                    scope.launch {
                      isRefreshing = true
                      libraryManager
                        .refreshMetadata(playable.id)
                        .onSuccess {
                          localMedia = it
                          reloadKey++
                        }.onFailure { err ->
                          android.widget.Toast
                            .makeText(context, err.message ?: "Could not refresh metadata", android.widget.Toast.LENGTH_SHORT)
                            .show()
                        }
                      isRefreshing = false
                    }
                  },
                ) {
                  Text(if (isRefreshing) "Refreshing…" else "Refresh")
                }
              }
            }

            if (isLoading) {
              Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
              }
            }

            if (overview.isNotBlank()) {
              Text("Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Text(overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            val siteLinks =
              buildList {
                imdb?.let { add(Triple("IMDb", app.gyrolet.mpvrx.R.drawable.ic_site_imdb, "https://www.imdb.com/title/$it/")) }
                resolvedTmdbId?.takeIf { it > 0 }?.let {
                  add(Triple("Letterboxd", app.gyrolet.mpvrx.R.drawable.ic_site_letterboxd, "https://letterboxd.com/tmdb/$it/"))
                }
                tomatoes?.takeIf { it.isNotBlank() }?.let {
                  add(Triple("Rotten Tomatoes", app.gyrolet.mpvrx.R.drawable.ic_site_rottentomatoes, it))
                }
              }
            if (siteLinks.isNotEmpty()) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
              ) {
                siteLinks.forEach { (name, logo, url) ->
                  MovieSiteLink(name = name, logo = logo, url = url)
                }
              }
            }

            if (digitalDates.isNotEmpty()) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text("Global Digital Release", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                  val first = digitalDates.first()
                  val markets = digitalDates.map { it.first }.distinct().size
                  Text(
                    "${first.second.formatDisplay()} · Reported across $markets market${if (markets == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  val notes = digitalDates.mapNotNull { it.third?.takeIf { n -> n.isNotBlank() } }.distinct().take(3)
                  if (notes.isNotEmpty()) {
                    Text(notes.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
              }
            }
          }
        }

        if (cast.isNotEmpty()) {
          item {
            FrameSectionHeader(title = "Cast")
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              itemsIndexed(cast, key = { index, member -> "${member.id}_${member.character}_$index" }) { _, member ->
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier =
                    Modifier
                      .width(84.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { backStack.navigateTo(FramePersonDetailScreen(member.id)) }
                      .padding(4.dp),
                ) {
                  FrameAsyncImage(
                    url = FrameTmdbClient.profileUrl(member.profilePath, "w185"),
                    contentDescription = member.name,
                    modifier = Modifier.size(64.dp).clip(CircleShape),
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(member.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  if (!member.character.isNullOrBlank()) {
                    Text(member.character, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }

        val recs = tmdbDetail?.recommendations?.results.orEmpty().distinctBy { it.id }.take(12)
        if (recs.isNotEmpty()) {
          item {
            Spacer(Modifier.height(12.dp))
            FrameSectionHeader(title = "More like this")
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              items(recs, key = { it.id }) { rec ->
                FramePosterCard(
                  title = rec.displayTitle,
                  subtitle = rec.displayDate?.take(4).orEmpty(),
                  posterUrl = FrameTmdbClient.posterUrl(rec.posterPath),
                  rating = rec.voteAverage,
                  onClick = { backStack.navigateTo(FrameMovieDetailScreen(tmdbId = rec.id)) },
                  modifier = Modifier.width(124.dp),
                )
              }
            }
          }
        }
      }
        }
      }
    }

    val mediaToMatch = localMedia
    if (showMatchDialog && mediaToMatch != null) {
      FrameManualMatchDialog(
        media = mediaToMatch,
        onDismiss = { showMatchDialog = false },
        onMatchSelected = { kind, id, s, e ->
          scope.launch {
            libraryManager.manualMatchMedia(mediaToMatch.id, kind, id, s, e).onSuccess { updated ->
              localMedia = updated
              if (updated.tmdbId != null && kind == LocalMediaKind.MOVIE) {
                tmdbDetail = tmdbClient.getMovieDetails(updated.tmdbId).getOrNull()
              }
            }
          }
        },
        onClearMatch = {
          scope.launch {
            libraryManager.manualMatchMedia(mediaToMatch.id, LocalMediaKind.UNMATCHED, 0).onSuccess {
              localMedia = it
            }
          }
        },
      )
    }

  }
}

@Serializable
data class FrameSeriesDetailScreen(
  val seriesTmdbId: Int? = null,
  val localSeriesTitle: String? = null,
  val localSeriesKey: String? = null,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryDao = koinInject<LibraryDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()
    val libraryManager = koinInject<SmartLibraryManager>()
    val localMedia by remember(libraryDao) { libraryDao.observeAvailableMedia() }.collectAsState(initial = emptyList())
    val historyDao = koinInject<WatchHistoryDao>()
    val progress by remember(historyDao) { historyDao.observeHistory() }.collectAsState(initial = emptyList())
    val byUri = remember(progress) { progress.associateBy { it.documentUri } }
    val cachedSeries by remember(libraryDao) { libraryDao.observeAllSeries() }.collectAsState(initial = emptyList())
    val filteredLocal = remember(localMedia, seriesTmdbId, localSeriesKey, localSeriesTitle) {
      val groups = localShowGroups(localMedia)
      val key = localSeriesKey ?: seriesTmdbId?.let { "tmdb:$it" }
      key?.let(groups::get) ?: groups.values.firstOrNull { episodes ->
        episodes.any { episode ->
          key == "local:${episode.localShowNameKey()}" ||
            (key == null && episode.title.equals(localSeriesTitle, ignoreCase = true))
        }
      }.orEmpty()
    }
    val offlineSeries = cachedSeries.firstOrNull { it.tmdbId == seriesTmdbId }
    var tvDetail by remember { mutableStateOf<TmdbTvDetail?>(null) }
    var isLoading by remember { mutableStateOf(seriesTmdbId != null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var matchTarget by remember { mutableStateOf<LibraryMediaEntity?>(null) }

    LaunchedEffect(seriesTmdbId, reloadKey) {
      if (seriesTmdbId != null) {
        isLoading = true
        loadError = null
        tmdbClient
          .getTvDetails(seriesTmdbId)
          .onSuccess { tvDetail = it }
          .onFailure { err -> if (filteredLocal.isEmpty() && offlineSeries == null) loadError = err.message ?: "Unable to load series details" }
        isLoading = false
      } else {
        isLoading = false
      }
    }

    val title = tvDetail?.name?.ifBlank { null } ?: offlineSeries?.title ?: localSeriesTitle ?: filteredLocal.firstOrNull()?.title ?: "TV Series"
    val seasons =
      remember(filteredLocal) {
        filteredLocal
          .groupBy { it.seasonNumber }
          .entries
          .sortedBy { (season, _) ->
            when {
              season == null -> Int.MAX_VALUE
              season == 0 -> Int.MAX_VALUE - 1
              else -> season
            }
          }
      }
    val orderedAvailable =
      remember(seasons) {
        seasons.flatMap { (_, eps) -> eps.filter { it.available } }
      }
    val primaryEpisode =
      remember(orderedAvailable, byUri) {
        orderedAvailable
          .filter { byUri[it.documentUri]?.posterProgress() != null }
          .maxByOrNull { byUri[it.documentUri]?.lastWatchedAt ?: 0L }
          ?: orderedAvailable.firstOrNull { byUri[it.documentUri]?.watched != true }
          ?: orderedAvailable.firstOrNull()
      }
    val primaryEpisodeProgress = primaryEpisode?.let { byUri[it.documentUri] }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
      },
    ) { padding ->
      when {
        isLoading && filteredLocal.isEmpty() && offlineSeries == null && tvDetail == null -> {
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        !isLoading && filteredLocal.isEmpty() && offlineSeries == null && tvDetail == null -> {
          Column(
            modifier = Modifier.fillMaxSize().padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            FrameEmptyState(
              title = "Series details unavailable",
              message = loadError ?: "Check your connection or TMDB settings and try again.",
            )
            if (seriesTmdbId != null) {
              OutlinedButton(onClick = { reloadKey++ }) { Text("Retry") }
            }
          }
        }
        else -> {
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 40.dp),
      ) {
        item(key = "series_hero", contentType = "hero") {
          Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            FrameAsyncImage(
              localUri = filteredLocal.firstOrNull()?.documentUri,
              url = FrameTmdbClient.backdropUrl(tvDetail?.backdropPath ?: offlineSeries?.backdropPath ?: filteredLocal.firstOrNull()?.backdropPath),
              contentDescription = title,
              modifier = Modifier.fillMaxSize(),
            )
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)) {
              Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = app.gyrolet.mpvrx.ui.theme.fontFamilyForText(title),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              val meta =
                buildList {
                  (tvDetail?.firstAirDate ?: offlineSeries?.firstAirDate)?.take(4)?.let { add(it) }
                  val vote = tvDetail?.voteAverage?.takeIf { it > 0.1 }
                  if (vote != null) add("★ ${String.format(Locale.US, "%.1f", vote)}")
                  if (filteredLocal.isNotEmpty()) add("${filteredLocal.count { it.available }} local")
                }
              if (meta.isNotEmpty()) {
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }

        item(key = "series_body", contentType = "body") {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              if (primaryEpisode != null) {
                val resumingPrimary = primaryEpisodeProgress?.posterProgress() != null
                Button(
                  onClick = {
                    scope.launch {
                      if (resumingPrimary && primaryEpisodeProgress != null) {
                        libraryManager.launchHistory(context, primaryEpisodeProgress)
                      } else {
                        libraryManager.launchPlayback(context, primaryEpisode)
                      }
                    }
                  },
                ) {
                  Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(6.dp))
                  val verb = if (resumingPrimary) "Resume" else "Play"
                  Text("$verb S%02dE%02d".format(primaryEpisode.seasonNumber ?: 1, primaryEpisode.episodeNumber ?: 1))
                }
              }
            }

            val overview = tvDetail?.overview?.ifBlank { null } ?: offlineSeries?.overview.orEmpty()
            if (overview.isNotBlank()) {
              Text(overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }

        if (filteredLocal.isEmpty()) {
          item(key = "series_no_local", contentType = "empty") {
            Text(
              "No local episodes in your library",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
          }
        }
        for ((season, episodes) in seasons) {
          item(key = "season:$season", contentType = "season_header") {
            val label = when (season) {
              null -> "Episodes"
              0 -> "Specials"
              else -> "Season $season"
            }
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
          }
          items(episodes, key = { it.id }, contentType = { "episode" }) { ep ->
            val saved = byUri[ep.documentUri]
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 5.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    scope.launch {
                      if (saved?.posterProgress() != null) {
                        libraryManager.launchHistory(context, saved)
                      } else {
                        libraryManager.launchPlayback(context, ep)
                      }
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    "S%02dE%02d%s".format(ep.seasonNumber ?: 1, ep.episodeNumber ?: 0, ep.episodeTitle?.let { " · $it" }.orEmpty()),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  saved?.posterProgress()?.let { fraction ->
                    androidx.compose.material3.LinearProgressIndicator(
                      progress = { fraction },
                      modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                      color = com.a67med.frame.theme.FrameTheme.colors.progressActive,
                      trackColor = com.a67med.frame.theme.FrameTheme.colors.progressTrack,
                    )
                  }
                  Text(if (saved?.watched == true) "Watched · " + ep.fileName else ep.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { matchTarget = ep }) { Text("Match") }
              }
            }
          }
        }

        val cast = tvDetail?.credits?.cast.orEmpty().take(12)
        if (cast.isNotEmpty()) {
          item(key = "series_cast", contentType = "cast") {
            Spacer(Modifier.height(12.dp))
            FrameSectionHeader(title = "Series Cast")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              itemsIndexed(cast, key = { index, member -> "${member.id}_${member.character}_$index" }) { _, member ->
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier =
                    Modifier
                      .width(84.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { backStack.navigateTo(FramePersonDetailScreen(member.id)) }
                      .padding(4.dp),
                ) {
                  FrameAsyncImage(
                    url = FrameTmdbClient.profileUrl(member.profilePath, "w185"),
                    contentDescription = member.name,
                    modifier = Modifier.size(64.dp).clip(CircleShape),
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(member.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }
        }
      }
    }

    val editing = matchTarget
    if (editing != null) {
      FrameManualMatchDialog(
        media = editing,
        onDismiss = { matchTarget = null },
        onMatchSelected = { kind, id, s, e ->
          scope.launch { libraryManager.manualMatchMedia(editing.id, kind, id, s, e) }
        },
        onClearMatch = {
          scope.launch { libraryManager.manualMatchMedia(editing.id, LocalMediaKind.UNMATCHED, 0) }
        },
      )
    }
  }
}

@Serializable
data class FramePersonDetailScreen(
  val personId: Int,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val tmdbClient = koinInject<FrameTmdbClient>()
    val prefs = koinInject<FramePreferences>()

    var person by remember { mutableStateOf<TmdbPersonDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var roleFilter by remember { mutableStateOf("any") }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(personId, reloadKey) {
      isLoading = true
      errorText = null
      tmdbClient
        .getPersonDetails(personId)
        .onSuccess { person = it }
        .onFailure { errorText = it.message }
      isLoading = false
    }

    val credits =
      remember(person, roleFilter) {
        val p = person ?: return@remember emptyList()
        val combined =
          com.a67med.frame.discovery.RadarAggregator.filterFilmography(
            cast = p.combinedCredits?.cast.orEmpty(),
            crew = p.combinedCredits?.crew.orEmpty(),
            roleFilter = roleFilter,
          )
        combined
          .distinctBy { "${it.first.mediaType}:${it.first.id}" }
          .sortedByDescending { it.first.displayDate ?: "0000-00-00" }
      }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(person?.name ?: "Person", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
      },
    ) { padding ->
      if (isLoading) {
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else if (person == null) {
        FrameEmptyState(
          title = "Unable to load person",
          message = errorText ?: "Configure your TMDB key in Settings > Metadata Services to view filmographies.",
          primaryActionLabel = "Retry",
          onPrimaryAction = { reloadKey++ },
          modifier = Modifier.padding(padding),
        )
      } else {
        val p = person!!
        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(padding),
          contentPadding = PaddingValues(bottom = 40.dp),
        ) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              FrameAsyncImage(
                url = FrameTmdbClient.profileUrl(p.profilePath, "w342"),
                contentDescription = p.name,
                modifier = Modifier.size(96.dp).clip(CircleShape),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(p.name, style = MaterialTheme.typography.headlineMedium, fontFamily = app.gyrolet.mpvrx.ui.theme.fontFamilyForText(p.name), fontWeight = FontWeight.SemiBold)
                if (!p.knownForDepartment.isNullOrBlank()) {
                  Text(p.knownForDepartment, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
              }
            }
          }

          if (!p.biography.isNullOrBlank()) {
            item {
              Text(
                text = p.biography,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
              )
            }
          }

          item {
            FrameFilterChipsRow(
              options = listOf("any" to "All Credits", "acting" to "Acting", "directing" to "Directing"),
              selected = roleFilter,
              onSelected = { newRole ->
                roleFilter = newRole
              },
            )
            FrameSectionHeader(title = "Filmography (${credits.size})", eyebrow = "Credits")
          }

          items(credits, key = { "${it.first.mediaType}:${it.first.id}" }) { (credit, roleLabel) ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 5.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    if (credit.mediaType == "tv") {
                      backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = credit.id))
                    } else {
                      backStack.navigateTo(FrameMovieDetailScreen(tmdbId = credit.id))
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FrameAsyncImage(
                  url = FrameTmdbClient.posterUrl(credit.posterPath, "w154"),
                  contentDescription = credit.displayTitle,
                  modifier = Modifier.width(46.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(credit.displayTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(roleLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val dateStr = CairoTime.parseReleaseDate(credit.displayDate)?.formatDisplay() ?: "TBA"
                  Text("${credit.mediaType.uppercase(Locale.US)} · $dateStr", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Serializable
object FrameSearchScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val transition = LocalNavAnimatedContentScope.current.transition
    var requestedFocus by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(transition) {
      if (!requestedFocus) {
        snapshotFlow { transition.currentState }.first { it == EnterExitState.Visible }
        focus.requestFocus()
        requestedFocus = true
      }
    }
    val libraryDao = koinInject<LibraryDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()

    var query by rememberSaveable { mutableStateOf("") }
    var localHits by remember { mutableStateOf<List<LibraryMediaEntity>>(emptyList()) }
    var onlineHits by remember { mutableStateOf<List<TmdbMediaSummary>>(emptyList()) }
    var searchFailed by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(query.trim()) {
      searchFailed = false
      val trimmed = query.trim()
      if (trimmed.length < 2) {
        isSearching = false
        localHits = emptyList()
        onlineHits = emptyList()
        return@LaunchedEffect
      }
      isSearching = true
      onlineHits = emptyList()
      localHits = emptyList()
      kotlinx.coroutines.delay(100)
      localHits = libraryDao.searchLocalMedia(trimmed)
      if (tmdbClient.hasApiKey()) {
        kotlinx.coroutines.delay(200)
        onlineHits = tmdbClient.searchMulti(trimmed).onFailure { searchFailed = true }.getOrNull()
          ?.results.orEmpty().distinctBy { it.mediaType to it.id }.take(24)
      }
      isSearching = false
    }

    Scaffold(
      topBar = {
        Row(Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
          .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(onClick = { backStack.popSafely() }) { Icon(Icons.RoundedFilled.ArrowBack, "Back") }
          val colors = MaterialTheme.colorScheme
          Surface(Modifier.weight(1f).searchSurfaceTransition(), shape = CircleShape, color = colors.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Icon(Icons.RoundedFilled.Search, null, Modifier.size(20.dp))
              BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus)
                .semantics { contentDescription = "Search library and TMDB" },
                singleLine = true, cursorBrush = SolidColor(colors.primary),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                  Box {
                    if (query.isEmpty()) Text("Search films and shows", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    inner()
                  }
                })
              if (query.isNotEmpty()) {
                com.a67med.frame.theme.FrameIconButton(
                  onClick = { query = "" },
                  icon = Icons.RoundedFilled.Close,
                  contentDescription = "Clear search",
                  size = 34.dp,
                  iconSize = 18.dp,
                  tint = colors.onSurfaceVariant,
                )
              }
            }
          }
        }
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 32.dp),
      ) {
        if (searchFailed) {
          item {
            Text(
              "Online search unavailable",
              Modifier.padding(20.dp),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
        if (query.trim().length >= 2 && !searchFailed && !isSearching && localHits.isEmpty() && onlineHits.isEmpty()) {
          item {
            FrameEmptyState(
              icon = Icons.RoundedFilled.Search,
              title = "No matching titles",
              message = "Nothing matched \"${query.trim()}\" in your library or on TMDB.",
              primaryActionLabel = "Clear search",
              onPrimaryAction = { query = "" },
            )
          }
        }
        if (isSearching) {
          item {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
          }
        }
        if (localHits.isNotEmpty()) {
          item { FrameSectionHeader(title = "In Your Library", eyebrow = "Local") }
          items(localHits, key = { "local_${it.id}" }) { media ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 4.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    if (media.mediaKind == LocalMediaKind.EPISODE.name) {
                      backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = media.seriesTmdbId, localSeriesTitle = media.title, localSeriesKey = if (media.seriesTmdbId == null) "local:${media.localShowNameKey()}" else null))
                    } else {
                      backStack.navigateTo(FrameMovieDetailScreen(tmdbId = media.tmdbId, localMediaId = media.id))
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FrameAsyncImage(
                  localUri = media.documentUri,
                  url = FrameTmdbClient.posterUrl(media.posterPath, "w154"),
                  contentDescription = media.title,
                  modifier = Modifier.width(42.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(media.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(media.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
        if (onlineHits.isNotEmpty()) {
          item { FrameSectionHeader(title = "TMDB results") }
          items(onlineHits, key = { "${it.mediaType}_${it.id}" }) { hit ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 4.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    when (hit.mediaType) {
                      "person" -> backStack.navigateTo(FramePersonDetailScreen(hit.id))
                      "tv" -> backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = hit.id))
                      else -> backStack.navigateTo(FrameMovieDetailScreen(tmdbId = hit.id))
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val img =
                  if (hit.mediaType == "person") {
                    FrameTmdbClient.profileUrl(hit.profilePath, "w185")
                  } else {
                    FrameTmdbClient.posterUrl(hit.posterPath, "w154")
                  }
                FrameAsyncImage(
                  url = img,
                  contentDescription = hit.displayTitle,
                  modifier = Modifier.width(42.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(hit.displayTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val label =
                    when (hit.mediaType) {
                      "person" -> hit.knownForDepartment ?: "Person"
                      "tv" -> "TV Series · ${hit.displayDate?.take(4) ?: ""}"
                      else -> "Movie · ${hit.displayDate?.take(4) ?: ""}"
                    }
                  Text(label.trimEnd(' ', '·'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun MovieSiteLink(
  name: String,
  logo: Int,
  url: String,
) {
  val context = LocalContext.current
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  Box(
    modifier =
      Modifier
        .size(48.dp)
        .appPressFeedback(interactionSource, enabled = true, pressedScale = 0.92f, reduceMotion = reduceMotion)
        .clip(CircleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = androidx.compose.material3.ripple(bounded = true, radius = 24.dp),
          onClickLabel = "Open on $name",
          onClick = { context.openFrameLink(url) },
        ),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        painter = androidx.compose.ui.res.painterResource(logo),
        contentDescription = "Open on $name",
        modifier = Modifier.size(26.dp),
      )
    }
  }
}
