/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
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
import com.a67med.frame.core.TmdbSeasonDetail
import com.a67med.frame.core.TmdbTvDetail
import com.a67med.frame.data.CollectionDao
import com.a67med.frame.data.CollectionEntity
import com.a67med.frame.data.CollectionItemEntity
import com.a67med.frame.data.FollowedPersonEntity
import com.a67med.frame.data.FollowingDao
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchlistDao
import com.a67med.frame.data.WatchlistItemEntity
import com.a67med.frame.library.LocalCastSummary
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import java.util.Locale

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
    val watchlistDao = koinInject<WatchlistDao>()
    val collectionDao = koinInject<CollectionDao>()
    val watchHistoryDao = koinInject<WatchHistoryDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()
    val libraryManager = koinInject<SmartLibraryManager>()
    val prefs = koinInject<FramePreferences>()
    val activeProfileId by prefs.activeProfileId.collectAsState()

    var localMedia by remember { mutableStateOf<LibraryMediaEntity?>(null) }
    var tmdbDetail by remember { mutableStateOf<TmdbMovieDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var showMatchDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }

    val resolvedTmdbId = tmdbId ?: localMedia?.tmdbId

    LaunchedEffect(tmdbId, localMediaId) {
      isLoading = true
      localMedia =
        when {
          localMediaId != null -> libraryDao.getMediaById(localMediaId)
          tmdbId != null -> libraryDao.getMovieByTmdbId(tmdbId)
          else -> null
        }
      val idToLoad = tmdbId ?: localMedia?.tmdbId
      if (idToLoad != null && tmdbClient.hasApiKey()) {
        tmdbDetail = tmdbClient.getMovieDetails(idToLoad).getOrNull()
      }
      isLoading = false
    }

    val isInWatchlist by
      (if (resolvedTmdbId != null) {
        watchlistDao.observeIsInWatchlist(activeProfileId, "movie", resolvedTmdbId)
      } else {
        kotlinx.coroutines.flow.flowOf(false)
      }).collectAsState(initial = false)

    val title = tmdbDetail?.title?.ifBlank { null } ?: localMedia?.title ?: "Movie"
    val overview = tmdbDetail?.overview?.ifBlank { null } ?: localMedia?.overview.orEmpty()
    val posterPath = tmdbDetail?.posterPath ?: localMedia?.posterPath
    val backdropPath = tmdbDetail?.backdropPath ?: localMedia?.backdropPath
    val releaseDate = tmdbDetail?.releaseDate ?: localMedia?.releaseDate
    val parsedDate = CairoTime.parseReleaseDate(releaseDate)
    val runtime = tmdbDetail?.runtime ?: localMedia?.runtimeMinutes
    val rating = tmdbDetail?.voteAverage?.takeIf { it > 0 } ?: localMedia?.voteAverage ?: 0.0
    val genres =
      tmdbDetail?.genres?.map { it.name }
        ?: localMedia?.genresCsv?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    val cast: List<TmdbCastMember> =
      tmdbDetail?.credits?.cast?.take(15)
        ?: localMedia?.castJson?.let { raw ->
          runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<List<LocalCastSummary>>(raw) }
            .getOrNull()
            ?.map { TmdbCastMember(it.id, it.name, it.character, it.profilePath) }
        }.orEmpty()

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
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 40.dp),
      ) {
        item {
          Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            FrameAsyncImage(
              url = FrameTmdbClient.backdropUrl(backdropPath, "w780") ?: FrameTmdbClient.posterUrl(posterPath, "w500"),
              contentDescription = title,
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
              FrameAsyncImage(
                url = FrameTmdbClient.posterUrl(posterPath, "w342"),
                contentDescription = title,
                modifier = Modifier.width(88.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

        item {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val playable = localMedia
            if (playable != null) {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                  onClick = { scope.launch { libraryManager.launchPlayback(context, playable) } },
                  enabled = playable.available,
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(if (playable.available) "Play" else "File Unavailable")
                }
                FilledTonalButton(onClick = { showMatchDialog = true }) {
                  Text("Match")
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      watchHistoryDao.setWatched(activeProfileId, SmartLibraryManager.mediaKeyFor(playable), true)
                    }
                  },
                ) {
                  Text("Mark Watched")
                }
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      libraryManager.refreshMetadata(playable.id).onSuccess { localMedia = it }
                    }
                  },
                ) {
                  Text("Refresh")
                }
              }
            }

            if (resolvedTmdbId != null) {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                  onClick = {
                    scope.launch {
                      if (isInWatchlist) {
                        watchlistDao.remove(activeProfileId, "movie", resolvedTmdbId)
                      } else {
                        watchlistDao.upsert(
                          WatchlistItemEntity(
                            profileId = activeProfileId,
                            tmdbId = resolvedTmdbId,
                            mediaType = "movie",
                            title = title,
                            posterPath = posterPath,
                            backdropPath = backdropPath,
                            releaseDate = releaseDate,
                            voteAverage = rating,
                            overview = overview,
                          ),
                        )
                      }
                    }
                  },
                ) {
                  Icon(
                    if (isInWatchlist) Icons.RoundedFilled.Bookmark else Icons.RoundedFilled.Bookmarks,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(if (isInWatchlist) "In Watchlist" else "Watchlist")
                }
                OutlinedButton(onClick = { showCollectionDialog = true }) {
                  Text("Add to Collection")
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
            FrameSectionHeader(title = "Cast", eyebrow = "Credits")
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              items(cast, key = { "${it.id}_${it.character}" }) { member ->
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

        val recs = tmdbDetail?.recommendations?.results.orEmpty().take(12)
        if (recs.isNotEmpty()) {
          item {
            Spacer(Modifier.height(12.dp))
            FrameSectionHeader(title = "More Like This", eyebrow = "Related")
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

    if (showCollectionDialog && resolvedTmdbId != null) {
      AddToCollectionDialog(
        profileId = activeProfileId,
        collectionDao = collectionDao,
        item =
          CollectionItemEntity(
            collectionId = 0L,
            itemKey = "tmdb:movie:$resolvedTmdbId",
            tmdbId = resolvedTmdbId,
            mediaType = "movie",
            title = title,
            posterPath = posterPath,
            releaseDate = releaseDate,
          ),
        onDismiss = { showCollectionDialog = false },
      )
    }
  }
}

@Serializable
data class FrameSeriesDetailScreen(
  val seriesTmdbId: Int? = null,
  val localSeriesTitle: String? = null,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryDao = koinInject<LibraryDao>()
    val watchlistDao = koinInject<WatchlistDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()
    val libraryManager = koinInject<SmartLibraryManager>()
    val prefs = koinInject<FramePreferences>()
    val activeProfileId by prefs.activeProfileId.collectAsState()

    val localEpisodes by
      (if (seriesTmdbId != null) {
        libraryDao.observeEpisodesForSeries(seriesTmdbId)
      } else {
        libraryDao.observeAllMedia()
      }).collectAsState(initial = emptyList())

    val filteredLocal =
      remember(localEpisodes, seriesTmdbId, localSeriesTitle) {
        if (seriesTmdbId != null) {
          localEpisodes
        } else {
          localEpisodes.filter {
            it.mediaKind == LocalMediaKind.EPISODE.name &&
              it.title.equals(localSeriesTitle, ignoreCase = true)
          }
        }
      }

    var tvDetail by remember { mutableStateOf<TmdbTvDetail?>(null) }
    var selectedSeason by remember { mutableIntStateOf(filteredLocal.firstOrNull()?.seasonNumber ?: 1) }
    var seasonDetail by remember { mutableStateOf<TmdbSeasonDetail?>(null) }
    var matchTarget by remember { mutableStateOf<LibraryMediaEntity?>(null) }

    LaunchedEffect(seriesTmdbId) {
      if (seriesTmdbId != null && tmdbClient.hasApiKey()) {
        tvDetail = tmdbClient.getTvDetails(seriesTmdbId).getOrNull()
        val firstSeason =
          tvDetail?.seasons?.firstOrNull { it.seasonNumber > 0 }?.seasonNumber
            ?: filteredLocal.firstOrNull()?.seasonNumber
            ?: 1
        selectedSeason = firstSeason
      }
    }

    LaunchedEffect(seriesTmdbId, selectedSeason) {
      if (seriesTmdbId != null && tmdbClient.hasApiKey()) {
        seasonDetail = tmdbClient.getTvSeason(seriesTmdbId, selectedSeason).getOrNull()
      }
    }

    val isInWatchlist by
      (if (seriesTmdbId != null) {
        watchlistDao.observeIsInWatchlist(activeProfileId, "tv", seriesTmdbId)
      } else {
        kotlinx.coroutines.flow.flowOf(false)
      }).collectAsState(initial = false)

    val title = tvDetail?.name?.ifBlank { null } ?: localSeriesTitle ?: filteredLocal.firstOrNull()?.title ?: "TV Series"
    val seasonsList =
      remember(tvDetail, filteredLocal) {
        val fromTmdb = tvDetail?.seasons?.map { it.seasonNumber }?.filter { it > 0 }.orEmpty()
        val fromLocal = filteredLocal.mapNotNull { it.seasonNumber }.distinct()
        (fromTmdb + fromLocal).distinct().sorted().ifEmpty { listOf(1) }
      }
    val localBySeasonEp =
      remember(filteredLocal) {
        filteredLocal.associateBy { (it.seasonNumber ?: 1) to (it.episodeNumber ?: 0) }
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
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 40.dp),
      ) {
        item {
          Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            FrameAsyncImage(
              url = FrameTmdbClient.backdropUrl(tvDetail?.backdropPath ?: filteredLocal.firstOrNull()?.backdropPath),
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
              Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
              val meta =
                buildList {
                  tvDetail?.firstAirDate?.take(4)?.let { add(it) }
                  if (seasonsList.isNotEmpty()) add("${seasonsList.size} Season${if (seasonsList.size == 1) "" else "s"}")
                  if (filteredLocal.isNotEmpty()) add("${filteredLocal.count { it.available }} local")
                }
              if (meta.isNotEmpty()) {
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }

        item {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              val firstPlayable = filteredLocal.firstOrNull { it.available }
              if (firstPlayable != null) {
                Button(
                  onClick = {
                    scope.launch { libraryManager.launchPlayback(context, firstPlayable, filteredLocal.filter { it.available }) }
                  },
                ) {
                  Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Play S%02dE%02d".format(firstPlayable.seasonNumber ?: 1, firstPlayable.episodeNumber ?: 1))
                }
              }
              if (seriesTmdbId != null) {
                FilledTonalButton(
                  onClick = {
                    scope.launch {
                      if (isInWatchlist) {
                        watchlistDao.remove(activeProfileId, "tv", seriesTmdbId)
                      } else {
                        watchlistDao.upsert(
                          WatchlistItemEntity(
                            profileId = activeProfileId,
                            tmdbId = seriesTmdbId,
                            mediaType = "tv",
                            title = title,
                            posterPath = tvDetail?.posterPath,
                            backdropPath = tvDetail?.backdropPath,
                            releaseDate = tvDetail?.firstAirDate,
                            voteAverage = tvDetail?.voteAverage ?: 0.0,
                            overview = tvDetail?.overview.orEmpty(),
                          ),
                        )
                      }
                    }
                  },
                ) {
                  Text(if (isInWatchlist) "In Watchlist" else "Watchlist")
                }
              }
            }

            val overview = tvDetail?.overview?.ifBlank { null } ?: filteredLocal.firstOrNull()?.overview.orEmpty()
            if (overview.isNotBlank()) {
              Text(overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }

        item {
          FrameFilterChipsRow(
            options = seasonsList.map { it to "Season $it" },
            selected = selectedSeason,
            onSelected = { selectedSeason = it },
          )
        }

        val tmdbEpisodes = seasonDetail?.episodes.orEmpty()
        if (tmdbEpisodes.isNotEmpty()) {
          items(tmdbEpisodes, key = { "${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
            val localFile = localBySeasonEp[ep.seasonNumber to ep.episodeNumber]
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 5.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable(enabled = localFile?.available == true) {
                    if (localFile != null) {
                      scope.launch { libraryManager.launchPlayback(context, localFile, filteredLocal.filter { it.available }) }
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FrameAsyncImage(
                  url = FrameTmdbClient.stillUrl(ep.stillPath),
                  contentDescription = ep.name,
                  modifier = Modifier.width(104.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text("E${ep.episodeNumber} · ${ep.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  if (!ep.overview.isNullOrBlank()) {
                    Text(ep.overview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                  Text(
                    if (localFile?.available == true) "Available locally · Tap to play" else (CairoTime.parseReleaseDate(ep.airDate)?.formatDisplay() ?: "Not in local folder"),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (localFile?.available == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        } else {
          val localSeasonEps = filteredLocal.filter { (it.seasonNumber ?: 1) == selectedSeason }
          items(localSeasonEps, key = { it.id }) { ep ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 5.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable(enabled = ep.available) {
                    scope.launch { libraryManager.launchPlayback(context, ep, localSeasonEps.filter { it.available }) }
                  },
            ) {
              Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    "S%02dE%02d%s".format(ep.seasonNumber ?: 1, ep.episodeNumber ?: 0, ep.episodeTitle?.let { " · $it" }.orEmpty()),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(ep.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { matchTarget = ep }) { Text("Match") }
              }
            }
          }
        }

        val cast = tvDetail?.credits?.cast.orEmpty().take(12)
        if (cast.isNotEmpty()) {
          item {
            Spacer(Modifier.height(12.dp))
            FrameSectionHeader(title = "Series Cast", eyebrow = "Credits")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(cast, key = { it.id }) { member ->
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
    val followingDao = koinInject<FollowingDao>()
    val prefs = koinInject<FramePreferences>()
    val activeProfileId by prefs.activeProfileId.collectAsState()

    var person by remember { mutableStateOf<TmdbPersonDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var roleFilter by remember { mutableStateOf("any") }
    val isFollowing by followingDao.observeIsFollowing(activeProfileId, personId).collectAsState(initial = false)

    LaunchedEffect(personId) {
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
          com.a67med.frame.discovery.RadarAggregator.filterCreditsForFollow(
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
          message = errorText ?: "Configure your TMDB key in You > Metadata Services to view filmographies.",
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
                Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (!p.knownForDepartment.isNullOrBlank()) {
                  Text(p.knownForDepartment, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Button(
                  onClick = {
                    scope.launch {
                      if (isFollowing) {
                        followingDao.unfollow(activeProfileId, p.id)
                      } else {
                        followingDao.follow(
                          FollowedPersonEntity(
                            profileId = activeProfileId,
                            personId = p.id,
                            name = p.name,
                            profilePath = p.profilePath,
                            roleFilter = roleFilter,
                            knownForDepartment = p.knownForDepartment.orEmpty(),
                          ),
                        )
                      }
                    }
                  },
                ) {
                  Text(if (isFollowing) "Following" else "Follow")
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
                if (isFollowing) {
                  scope.launch { followingDao.updateRole(activeProfileId, p.id, newRole) }
                }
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
    val scope = rememberCoroutineScope()
    val libraryDao = koinInject<LibraryDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()

    var query by remember { mutableStateOf("") }
    var localHits by remember { mutableStateOf<List<LibraryMediaEntity>>(emptyList()) }
    var onlineHits by remember { mutableStateOf<List<TmdbMediaSummary>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
      val trimmed = query.trim()
      if (trimmed.length < 2) {
        localHits = emptyList()
        onlineHits = emptyList()
        return@LaunchedEffect
      }
      isSearching = true
      localHits = libraryDao.searchLocalMedia(trimmed)
      if (tmdbClient.hasApiKey()) {
        onlineHits = tmdbClient.searchMulti(trimmed).getOrNull()?.results.orEmpty().take(24)
      }
      isSearching = false
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            OutlinedTextField(
              value = query,
              onValueChange = { query = it },
              placeholder = { Text("Search library, movies, shows, people…") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
        )
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 32.dp),
      ) {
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
                      backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = media.seriesTmdbId, localSeriesTitle = media.title))
                    } else {
                      backStack.navigateTo(FrameMovieDetailScreen(tmdbId = media.tmdbId, localMediaId = media.id))
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FrameAsyncImage(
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
          item { FrameSectionHeader(title = "TMDB Results", eyebrow = "Cinema & People") }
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
private fun AddToCollectionDialog(
  profileId: Long,
  collectionDao: CollectionDao,
  item: CollectionItemEntity,
  onDismiss: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val collections by collectionDao.observeCollections(profileId).collectAsState(initial = emptyList())
  var newCollectionName by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add to Collection") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        collections.forEach { col ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  scope.launch {
                    collectionDao.upsertCollectionItem(item.copy(collectionId = col.id))
                    onDismiss()
                  }
                },
          ) {
            Text(col.name, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = newCollectionName,
            onValueChange = { newCollectionName = it },
            label = { Text("New collection") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              val trimmed = newCollectionName.trim()
              if (trimmed.isNotEmpty()) {
                scope.launch {
                  val id = collectionDao.insertCollection(CollectionEntity(profileId = profileId, name = trimmed))
                  collectionDao.upsertCollectionItem(item.copy(collectionId = id))
                  onDismiss()
                }
              }
            },
            enabled = newCollectionName.isNotBlank(),
          ) {
            Text("Create")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )
}

