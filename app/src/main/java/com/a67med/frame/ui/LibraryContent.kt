// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups

enum class LibraryViewMode {
  GRID,
  LIST,
  ;

  companion object {
    fun fromPref(value: String?): LibraryViewMode =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: GRID
  }
}

enum class LibraryQuickFilter(val label: String) {
  ALL("All"),
  UNWATCHED("Unwatched"),
  RECENTLY_ADDED("Recently Added"),
  CONTINUE_WATCHING("Continue Watching"),
}

enum class LibrarySortCriterion(
  val label: String,
  val defaultAscending: Boolean,
  val ascendingHint: String,
  val descendingHint: String,
) {
  ADDED_DATE("Added Date", false, "Oldest added", "Recently added"),
  TITLE("Title", true, "A–Z", "Z–A"),
  RELEASE_DATE("Release Date", false, "Oldest first", "Newest first"),
  DURATION("Duration", false, "Shortest first", "Longest first"),
  IMDB_RATING("IMDb Rating", false, "Lowest first", "Highest first"),
  POPULARITY("Popularity", false, "Lowest first", "Most popular"),
  LAST_PLAYED("Last Played", false, "Oldest played", "Recently played"),
  WATCH_PROGRESS("Watch Progress", false, "Least watched", "Most watched"),
  FILE_SIZE("File Size", false, "Smallest first", "Largest first"),
  ;

  fun directionLabel(ascending: Boolean): String = if (ascending) ascendingHint else descendingHint

  companion object {
    fun fromPref(value: String?): LibrarySortCriterion =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ADDED_DATE
  }
}

data class LibrarySortSpec(
  val criterion: LibrarySortCriterion = LibrarySortCriterion.ADDED_DATE,
  val ascending: Boolean = false,
)

internal const val RECENTLY_ADDED_WINDOW_MS: Long = 30L * 24 * 60 * 60 * 1000L

internal data class LibraryContent(
  val movies: List<LibraryMediaEntity> = emptyList(),
  val shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>> = emptyList(),
  val totalMoviesCount: Int = 0,
  val totalShowsCount: Int = 0,
  val availableMovieCriteria: List<LibrarySortCriterion> = listOf(LibrarySortCriterion.ADDED_DATE, LibrarySortCriterion.TITLE),
  val availableShowCriteria: List<LibrarySortCriterion> = listOf(LibrarySortCriterion.ADDED_DATE, LibrarySortCriterion.TITLE),
)

internal fun libraryContent(
  allMedia: List<LibraryMediaEntity>,
  sortSpec: LibrarySortSpec,
  showUnmatchedOnly: Boolean,
  seriesById: Map<Int, SeriesEntity> = emptyMap(),
  progressByUri: Map<String, WatchProgressEntity> = emptyMap(),
  progressByKey: Map<String, WatchProgressEntity> = emptyMap(),
  hideWatchedMovies: Boolean = false,
  quickFilter: LibraryQuickFilter = LibraryQuickFilter.ALL,
  searchQuery: String = "",
  nowMs: Long = System.currentTimeMillis(),
): LibraryContent {
  fun progressFor(media: LibraryMediaEntity): WatchProgressEntity? =
    progressByUri[media.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(media)]

  val normalizedQuery = searchQuery.trim().lowercase()
  val recentThresholdMs = (nowMs - RECENTLY_ADDED_WINDOW_MS).coerceAtLeast(1L)

  val allIndexedMovies =
    allMedia.filter {
      it.mediaKind == LocalMediaKind.MOVIE.name || it.mediaKind == LocalMediaKind.UNMATCHED.name
    }

  val filteredMovies =
    allIndexedMovies.filter { movie ->
      val progress = progressFor(movie)
      // Strict scope: Hide Watched applies to fully completed movies ONLY.
      // Partially watched and unwatched movies remain visible.
      if (hideWatchedMovies && progress?.watched == true) return@filter false
      if (showUnmatchedOnly && movie.tmdbId != null) return@filter false
      if (!matchesMovieQuickFilter(movie, progress, quickFilter, recentThresholdMs)) return@filter false
      if (normalizedQuery.isNotEmpty() && !matchesMediaQuery(movie, normalizedQuery)) return@filter false
      true
    }

  val availableMovieCriteria = computeAvailableMovieCriteria(allIndexedMovies, ::progressFor)
  val effectiveMovieCriterion =
    if (sortSpec.criterion in availableMovieCriteria) sortSpec.criterion else LibrarySortCriterion.ADDED_DATE
  val sortedMovies =
    sortMovies(
      movies = filteredMovies,
      criterion = effectiveMovieCriterion,
      ascending = sortSpec.ascending,
      progressFor = ::progressFor,
    )

  val allIndexedShows =
    localShowGroups(allMedia)
      .entries
      .map { (key, episodes) ->
        Triple(key, episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first(), episodes)
      }

  // TV Shows are NEVER affected by hideWatchedMovies.
  val filteredShows =
    allIndexedShows.filter { (_, head, episodes) ->
      val series = seriesById[head.seriesTmdbId]
      if (!matchesShowQuickFilter(episodes, ::progressFor, quickFilter, recentThresholdMs)) return@filter false
      if (normalizedQuery.isNotEmpty() && !matchesShowQuery(head, series, episodes, normalizedQuery)) return@filter false
      true
    }

  val availableShowCriteria = computeAvailableShowCriteria(allIndexedShows, seriesById, ::progressFor)
  val effectiveShowCriterion =
    if (sortSpec.criterion in availableShowCriteria) sortSpec.criterion else LibrarySortCriterion.ADDED_DATE
  val sortedShows =
    sortShows(
      shows = filteredShows,
      criterion = effectiveShowCriterion,
      ascending = sortSpec.ascending,
      seriesById = seriesById,
      progressFor = ::progressFor,
    )

  return LibraryContent(
    movies = sortedMovies,
    shows = sortedShows,
    totalMoviesCount = allIndexedMovies.size,
    totalShowsCount = allIndexedShows.size,
    availableMovieCriteria = availableMovieCriteria,
    availableShowCriteria = availableShowCriteria,
  )
}

private fun matchesMovieQuickFilter(
  movie: LibraryMediaEntity,
  progress: WatchProgressEntity?,
  quickFilter: LibraryQuickFilter,
  recentThresholdMs: Long,
): Boolean =
  when (quickFilter) {
    LibraryQuickFilter.ALL -> true
    LibraryQuickFilter.UNWATCHED -> progress?.watched != true
    LibraryQuickFilter.RECENTLY_ADDED -> movie.addedAt >= recentThresholdMs
    LibraryQuickFilter.CONTINUE_WATCHING -> progress != null && ContinueWatchingEligibility.isUnfinished(progress)
  }

private fun matchesShowQuickFilter(
  episodes: List<LibraryMediaEntity>,
  progressFor: (LibraryMediaEntity) -> WatchProgressEntity?,
  quickFilter: LibraryQuickFilter,
  recentThresholdMs: Long,
): Boolean =
  when (quickFilter) {
    LibraryQuickFilter.ALL -> true
    LibraryQuickFilter.UNWATCHED -> episodes.any { progressFor(it)?.watched != true }
    LibraryQuickFilter.RECENTLY_ADDED -> (episodes.maxOfOrNull { it.addedAt } ?: 0L) >= recentThresholdMs
    LibraryQuickFilter.CONTINUE_WATCHING ->
      episodes.any { ep ->
        val progress = progressFor(ep)
        progress != null && ContinueWatchingEligibility.isUnfinished(progress)
      }
  }

private fun matchesMediaQuery(
  media: LibraryMediaEntity,
  normalizedQuery: String,
): Boolean =
  media.title.lowercase().contains(normalizedQuery) ||
    media.parsedTitle.lowercase().contains(normalizedQuery) ||
    media.fileName.lowercase().contains(normalizedQuery) ||
    media.genresCsv.lowercase().contains(normalizedQuery)

private fun matchesShowQuery(
  head: LibraryMediaEntity,
  series: SeriesEntity?,
  episodes: List<LibraryMediaEntity>,
  normalizedQuery: String,
): Boolean =
  (series?.title?.lowercase()?.contains(normalizedQuery) == true) ||
    (series?.genresCsv?.lowercase()?.contains(normalizedQuery) == true) ||
    matchesMediaQuery(head, normalizedQuery) ||
    episodes.any { it.episodeTitle?.lowercase()?.contains(normalizedQuery) == true }

internal fun filterHistoryEntries(
  history: List<WatchProgressEntity>,
  searchQuery: String,
): List<WatchProgressEntity> {
  val normalizedQuery = searchQuery.trim().lowercase()
  if (normalizedQuery.isEmpty()) return history
  return history.filter { entry ->
    entry.title.lowercase().contains(normalizedQuery) ||
      entry.subtitle.lowercase().contains(normalizedQuery)
  }
}

private fun computeAvailableMovieCriteria(
  movies: List<LibraryMediaEntity>,
  progressFor: (LibraryMediaEntity) -> WatchProgressEntity?,
): List<LibrarySortCriterion> =
  buildList {
    add(LibrarySortCriterion.ADDED_DATE)
    add(LibrarySortCriterion.TITLE)
    if (movies.any { movieReleaseSortKey(it) != null }) add(LibrarySortCriterion.RELEASE_DATE)
    if (movies.any { (it.runtimeMinutes ?: 0) > 0 }) add(LibrarySortCriterion.DURATION)
    if (movies.any { (it.imdbRating ?: 0.0) > 0.0 }) add(LibrarySortCriterion.IMDB_RATING)
    if (movies.any { it.popularity > 0.0 }) add(LibrarySortCriterion.POPULARITY)
    if (movies.any { (progressFor(it)?.lastWatchedAt ?: 0L) > 0L }) add(LibrarySortCriterion.LAST_PLAYED)
    if (movies.any { movieWatchProgressValue(progressFor(it)) != null }) add(LibrarySortCriterion.WATCH_PROGRESS)
    if (movies.any { it.fileSize > 0L }) add(LibrarySortCriterion.FILE_SIZE)
  }

private fun computeAvailableShowCriteria(
  shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>>,
  seriesById: Map<Int, SeriesEntity>,
  progressFor: (LibraryMediaEntity) -> WatchProgressEntity?,
): List<LibrarySortCriterion> =
  buildList {
    add(LibrarySortCriterion.ADDED_DATE)
    add(LibrarySortCriterion.TITLE)
    if (shows.any { (_, head, _) -> showReleaseSortKey(head, seriesById[head.seriesTmdbId]) != null }) {
      add(LibrarySortCriterion.RELEASE_DATE)
    }
    if (shows.any { (_, _, eps) -> eps.any { (it.runtimeMinutes ?: 0) > 0 } }) {
      add(LibrarySortCriterion.DURATION)
    }
    if (shows.any { (_, head, _) -> (seriesById[head.seriesTmdbId]?.imdbRating ?: head.imdbRating ?: 0.0) > 0.0 }) {
      add(LibrarySortCriterion.IMDB_RATING)
    }
    if (shows.any { (_, head, _) -> (seriesById[head.seriesTmdbId]?.popularity ?: head.popularity) > 0.0 }) {
      add(LibrarySortCriterion.POPULARITY)
    }
    if (shows.any { (_, _, eps) -> eps.any { (progressFor(it)?.lastWatchedAt ?: 0L) > 0L } }) {
      add(LibrarySortCriterion.LAST_PLAYED)
    }
    if (shows.any { (_, _, eps) -> showWatchProgressValue(eps, progressFor) != null }) {
      add(LibrarySortCriterion.WATCH_PROGRESS)
    }
    if (shows.any { (_, _, eps) -> eps.sumOf { it.fileSize.coerceAtLeast(0L) } > 0L }) {
      add(LibrarySortCriterion.FILE_SIZE)
    }
  }

private fun sortMovies(
  movies: List<LibraryMediaEntity>,
  criterion: LibrarySortCriterion,
  ascending: Boolean,
  progressFor: (LibraryMediaEntity) -> WatchProgressEntity?,
): List<LibraryMediaEntity> {
  val titleKey: (LibraryMediaEntity) -> String = { it.title.trim().lowercase() }
  val idKey: (LibraryMediaEntity) -> Long = { it.id }

  return when (criterion) {
    LibrarySortCriterion.ADDED_DATE ->
      movies.sortedWith(compareNullable(ascending, { it.addedAt.takeIf { ts -> ts > 0L } }, titleKey, idKey))
    LibrarySortCriterion.TITLE ->
      movies.sortedWith(
        Comparator { a, b ->
          val cmp = if (ascending) titleKey(a).compareTo(titleKey(b)) else titleKey(b).compareTo(titleKey(a))
          if (cmp != 0) cmp else idKey(a).compareTo(idKey(b))
        },
      )
    LibrarySortCriterion.RELEASE_DATE ->
      movies.sortedWith(compareNullable(ascending, ::movieReleaseSortKey, titleKey, idKey))
    LibrarySortCriterion.DURATION ->
      movies.sortedWith(compareNullable(ascending, { it.runtimeMinutes?.takeIf { m -> m > 0 } }, titleKey, idKey))
    LibrarySortCriterion.IMDB_RATING ->
      movies.sortedWith(compareNullable(ascending, { it.imdbRating?.takeIf { r -> r > 0.0 } }, titleKey, idKey))
    LibrarySortCriterion.POPULARITY ->
      movies.sortedWith(compareNullable(ascending, { it.popularity.takeIf { p -> p > 0.0 } }, titleKey, idKey))
    LibrarySortCriterion.LAST_PLAYED ->
      movies.sortedWith(compareNullable(ascending, { progressFor(it)?.lastWatchedAt?.takeIf { ts -> ts > 0L } }, titleKey, idKey))
    LibrarySortCriterion.WATCH_PROGRESS ->
      movies.sortedWith(compareNullable(ascending, { movieWatchProgressValue(progressFor(it)) }, titleKey, idKey))
    LibrarySortCriterion.FILE_SIZE ->
      movies.sortedWith(compareNullable(ascending, { it.fileSize.takeIf { sz -> sz > 0L } }, titleKey, idKey))
  }
}

private fun sortShows(
  shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>>,
  criterion: LibrarySortCriterion,
  ascending: Boolean,
  seriesById: Map<Int, SeriesEntity>,
  progressFor: (LibraryMediaEntity) -> WatchProgressEntity?,
): List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>> {
  fun titleOf(triple: Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>): String =
    (seriesById[triple.second.seriesTmdbId]?.title ?: triple.second.title).trim().lowercase()

  fun keyOf(triple: Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>): String = triple.first

  return when (criterion) {
    LibrarySortCriterion.ADDED_DATE ->
      shows.sortedWith(compareNullable(ascending, { (_, _, eps) -> eps.maxOfOrNull { it.addedAt }?.takeIf { it > 0L } }, ::titleOf, ::keyOf))
    LibrarySortCriterion.TITLE ->
      shows.sortedWith(
        Comparator { a, b ->
          val cmp = if (ascending) titleOf(a).compareTo(titleOf(b)) else titleOf(b).compareTo(titleOf(a))
          if (cmp != 0) cmp else keyOf(a).compareTo(keyOf(b))
        },
      )
    LibrarySortCriterion.RELEASE_DATE ->
      shows.sortedWith(compareNullable(ascending, { (_, head, _) -> showReleaseSortKey(head, seriesById[head.seriesTmdbId]) }, ::titleOf, ::keyOf))
    LibrarySortCriterion.DURATION ->
      shows.sortedWith(
        compareNullable(
          ascending,
          { (_, _, eps) ->
            val runtimes = eps.mapNotNull { it.runtimeMinutes?.takeIf { m -> m > 0 } }
            if (runtimes.isEmpty()) null else runtimes.average()
          },
          ::titleOf,
          ::keyOf,
        ),
      )
    LibrarySortCriterion.IMDB_RATING ->
      shows.sortedWith(
        compareNullable(
          ascending,
          { (_, head, _) -> (seriesById[head.seriesTmdbId]?.imdbRating ?: head.imdbRating)?.takeIf { it > 0.0 } },
          ::titleOf,
          ::keyOf,
        ),
      )
    LibrarySortCriterion.POPULARITY ->
      shows.sortedWith(
        compareNullable(
          ascending,
          { (_, head, _) -> (seriesById[head.seriesTmdbId]?.popularity ?: head.popularity).takeIf { it > 0.0 } },
          ::titleOf,
          ::keyOf,
        ),
      )
    LibrarySortCriterion.LAST_PLAYED ->
      shows.sortedWith(
        compareNullable(
          ascending,
          { (_, _, eps) -> eps.mapNotNull { progressFor(it)?.lastWatchedAt?.takeIf { ts -> ts > 0L } }.maxOrNull() },
          ::titleOf,
          ::keyOf,
        ),
      )
    LibrarySortCriterion.WATCH_PROGRESS ->
      shows.sortedWith(compareNullable(ascending, { (_, _, eps) -> showWatchProgressValue(eps, progressFor) }, ::titleOf, ::keyOf))
    LibrarySortCriterion.FILE_SIZE ->
      shows.sortedWith(
        compareNullable(
          ascending,
          { (_, _, eps) -> eps.sumOf { it.fileSize.coerceAtLeast(0L) }.takeIf { it > 0L } },
          ::titleOf,
          ::keyOf,
        ),
      )
  }
}

/**
 * Sorts items with a valid key in ascending or descending order while ALWAYS placing items
 * with missing metadata (`null`) consistently at the end, breaking ties deterministically by
 * title and stable item identity.
 */
private fun <T, K : Comparable<K>, ID : Comparable<ID>> compareNullable(
  ascending: Boolean,
  keySelector: (T) -> K?,
  tieBreaker: (T) -> String,
  idTieBreaker: (T) -> ID,
): Comparator<T> =
  Comparator { a, b ->
    val ka = keySelector(a)
    val kb = keySelector(b)
    when {
      ka == null && kb == null -> {
        val t = tieBreaker(a).compareTo(tieBreaker(b))
        if (t != 0) t else idTieBreaker(a).compareTo(idTieBreaker(b))
      }
      ka == null -> 1
      kb == null -> -1
      else -> {
        val cmp = if (ascending) ka.compareTo(kb) else kb.compareTo(ka)
        if (cmp != 0) {
          cmp
        } else {
          val t = tieBreaker(a).compareTo(tieBreaker(b))
          if (t != 0) t else idTieBreaker(a).compareTo(idTieBreaker(b))
        }
      }
    }
  }

private fun movieReleaseSortKey(movie: LibraryMediaEntity): String? {
  val date = movie.releaseDate?.trim()?.takeIf { it.isNotEmpty() }
  if (date != null) return date
  val year = movie.parsedYear?.takeIf { it in 1880..2200 } ?: return null
  return "$year-00-00"
}

private fun showReleaseSortKey(
  head: LibraryMediaEntity,
  series: SeriesEntity?,
): String? =
  series?.firstAirDate?.trim()?.takeIf { it.isNotEmpty() }
    ?: movieReleaseSortKey(head)

private fun movieWatchProgressValue(progress: WatchProgressEntity?): Double? {
  if (progress == null) return null
  if (progress.watched) return 1.0
  if (progress.durationMs > 0L && progress.positionMs > 0L) {
    return (progress.positionMs.toDouble() / progress.durationMs.toDouble()).coerceIn(0.001, 0.999)
  }
  return null
}

private fun showWatchProgressValue(
  episodes: List<LibraryMediaEntity>,
  progressFor: (LibraryMediaEntity) -> WatchProgressEntity?,
): Double? {
  if (episodes.isEmpty()) return null
  var anyProgress = false
  var total = 0.0
  for (ep in episodes) {
    val p = movieWatchProgressValue(progressFor(ep))
    if (p != null) {
      anyProgress = true
      total += p
    }
  }
  return if (anyProgress) total / episodes.size.toDouble() else null
}

internal data class HomeContent(
  val newest: List<LibraryMediaEntity>,
  val byUri: Map<String, LibraryMediaEntity>,
)

internal fun homeContent(media: List<LibraryMediaEntity>): HomeContent {
  val shows = localShowGroups(media).values.map { episodes -> episodes.maxBy { it.addedAt } }
  val movies =
    media
      .asSequence()
      .filter { it.mediaKind != LocalMediaKind.EPISODE.name }
      .take(16)
      .toList()
  val newest = (movies + shows).sortedByDescending { it.addedAt }.take(16)
  return HomeContent(newest, media.associateBy { it.documentUri })
}
