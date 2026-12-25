// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.library.rating
import com.a67med.frame.library.showRating
import java.util.IdentityHashMap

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
  RECENTLY_ADDED("Recently added"),
  CONTINUE_WATCHING("Started"),
  ;

  companion object {
    fun fromPref(value: String?): LibraryQuickFilter = entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ALL
  }
}

enum class LibrarySortCriterion(
  val label: String,
  val defaultAscending: Boolean,
  val ascendingHint: String,
  val descendingHint: String,
) {
  ADDED_DATE("Date added", false, "Oldest first", "Newest first"),
  TITLE("Title", true, "A–Z", "Z–A"),
  RELEASE_DATE("Release date", false, "Oldest first", "Newest first"),
  DURATION("Duration", false, "Shortest first", "Longest first"),
  IMDB_RATING("Rating", false, "Lowest first", "Highest first"),
  POPULARITY("Popularity", false, "Least popular first", "Most popular first"),
  LAST_PLAYED("Last played", false, "Longest ago first", "Latest first"),
  WATCH_PROGRESS("Watch progress", false, "Least watched first", "Most watched first"),
  FILE_SIZE("File size", false, "Smallest first", "Largest first"),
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

/** Everything the user can choose on the Library screen. */
internal data class LibraryQuery(
  val sortSpec: LibrarySortSpec = LibrarySortSpec(),
  val showUnmatchedOnly: Boolean = false,
  val hideWatchedMovies: Boolean = false,
  val quickFilter: LibraryQuickFilter = LibraryQuickFilter.ALL,
  val searchQuery: String = "",
  val filters: LibraryFilters = LibraryFilters.None,
)

internal data class LibraryContent(
  val movies: List<LibraryMediaEntity> = emptyList(),
  val shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>> = emptyList(),
  val totalMoviesCount: Int = 0,
  val totalShowsCount: Int = 0,
  /** Movies that match the search and filters and are missing only because of Hide Watched. */
  val hiddenWatchedMatches: Int = 0,
  val availableMovieCriteria: List<LibrarySortCriterion> = listOf(LibrarySortCriterion.ADDED_DATE, LibrarySortCriterion.TITLE),
  val availableShowCriteria: List<LibrarySortCriterion> = listOf(LibrarySortCriterion.ADDED_DATE, LibrarySortCriterion.TITLE),
  val movieChoices: FilterChoices = FilterChoices(),
  val showChoices: FilterChoices = FilterChoices(),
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
): LibraryContent =
  LibraryIndex(allMedia, seriesById, progressByUri, progressByKey)
    .content(LibraryQuery(sortSpec, showUnmatchedOnly, hideWatchedMovies, quickFilter, searchQuery), nowMs)

/**
 * The library prepared once per database change. Typing in the search field or switching a filter
 * only walks these lists, so it needs no grouping, sorting or database access.
 *
 * Not thread-safe: one collector asks for content at a time.
 */
internal class LibraryIndex(
  /** One row per title. */
  allMedia: List<LibraryMediaEntity>,
  private val seriesById: Map<Int, SeriesEntity>,
  progressOf: (LibraryMediaEntity) -> WatchProgressEntity?,
  versionsOf: (LibraryMediaEntity) -> List<LibraryMediaEntity> = { listOf(it) },
) {
  constructor(
    allMedia: List<LibraryMediaEntity>,
    seriesById: Map<Int, SeriesEntity>,
    progressByUri: Map<String, WatchProgressEntity>,
    progressByKey: Map<String, WatchProgressEntity>,
  ) : this(allMedia, seriesById, { progressByUri[it.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(it)] })

  constructor(library: LibrarySnapshot) : this(library.titles, library.seriesById, library::progressOf, library.versions::of)

  private val progress = IdentityHashMap<LibraryMediaEntity, WatchProgressEntity>()
  private val movies =
    allMedia.filter { it.mediaKind == LocalMediaKind.MOVIE.name || it.mediaKind == LocalMediaKind.UNMATCHED.name }
  private val shows =
    localShowGroups(allMedia).map { (key, episodes) ->
      Triple(key, episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first(), episodes)
    }

  init {
    for (media in allMedia) progressOf(media)?.let { progress[media] = it }
  }

  private val movieFacts = movies.associateWithTo(IdentityHashMap()) { movieFilterFacts(it, progress[it], versionsOf(it)) }
  private val showFacts = shows.associate { (key, head, episodes) -> key to showFilterFacts(episodes, seriesById[head.seriesTmdbId], progress::get) }
  private val movieChoices = FilterChoices.of(movieFacts.values)
  private val showChoices = FilterChoices.of(showFacts.values)

  private val movieCriteria = computeAvailableMovieCriteria(movies, ::progressFor)
  private val showCriteria = computeAvailableShowCriteria(shows, seriesById, ::progressFor)
  private val movieText by lazy(LazyThreadSafetyMode.NONE) { movies.associateWithTo(IdentityHashMap(), ::searchText) }
  private val showText by lazy(LazyThreadSafetyMode.NONE) {
    shows.associate { (key, head, episodes) ->
      val series = seriesById[head.seriesTmdbId]
      val parts = listOfNotNull(series?.title, series?.genresCsv) + episodes.mapNotNull { it.episodeTitle }
      key to searchText(head) + " " + searchKey(parts.joinToString(" "))
    }
  }
  private var sortedBy: LibrarySortSpec? = null
  private var sortedMovies = movies
  private var sortedShows = shows

  private fun progressFor(media: LibraryMediaEntity): WatchProgressEntity? = progress[media]

  fun content(
    query: LibraryQuery,
    nowMs: Long = System.currentTimeMillis(),
  ): LibraryContent {
    sort(query.sortSpec)
    val words = searchWords(query.searchQuery)
    val recentThresholdMs = (nowMs - RECENTLY_ADDED_WINDOW_MS).coerceAtLeast(1L)
    val movieFilters = query.filters.takeUnless { it.isEmpty }
    val showFilters = query.filters.forShows().takeUnless { it.isEmpty }

    val matchingMovies =
      sortedMovies.filter { movie ->
        (!query.showUnmatchedOnly || movie.tmdbId == null) &&
          matchesMovieQuickFilter(movie, progressFor(movie), query.quickFilter, recentThresholdMs) &&
          (movieFilters == null || movieFilters.matches(movieFacts.getValue(movie), nowMs)) &&
          (words.isEmpty() || movieText.getValue(movie).let { text -> words.all { it in text } })
      }
    // Hide Watched covers finished movies only: started movies stay, and TV shows are never affected.
    val visibleMovies =
      if (query.hideWatchedMovies) matchingMovies.filter { progressFor(it)?.watched != true } else matchingMovies
    val visibleShows =
      sortedShows.filter { (key, _, episodes) ->
        matchesShowQuickFilter(episodes, ::progressFor, query.quickFilter, recentThresholdMs) &&
          (showFilters == null || showFilters.matches(showFacts.getValue(key), nowMs)) &&
          (words.isEmpty() || showText.getValue(key).let { text -> words.all { it in text } })
      }

    return LibraryContent(
      movies = visibleMovies,
      shows = visibleShows,
      totalMoviesCount = movies.size,
      totalShowsCount = shows.size,
      hiddenWatchedMatches = matchingMovies.size - visibleMovies.size,
      availableMovieCriteria = movieCriteria,
      availableShowCriteria = showCriteria,
      movieChoices = movieChoices,
      showChoices = showChoices,
    )
  }

  private fun sort(spec: LibrarySortSpec) {
    if (sortedBy == spec) return
    fun available(criteria: List<LibrarySortCriterion>) =
      if (spec.criterion in criteria) spec.criterion else LibrarySortCriterion.ADDED_DATE
    sortedMovies = sortMovies(movies, available(movieCriteria), spec.ascending, ::progressFor)
    sortedShows = sortShows(shows, available(showCriteria), spec.ascending, seriesById, ::progressFor)
    sortedBy = spec
  }

  private fun searchText(media: LibraryMediaEntity): String =
    searchKey("${media.title} ${media.parsedTitle} ${media.fileName} ${media.genresCsv}")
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
    if (movies.any { it.rating > 0.0 }) add(LibrarySortCriterion.IMDB_RATING)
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
    if (shows.any { (_, head, _) -> showRating(seriesById[head.seriesTmdbId], head) > 0.0 }) {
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
      movies.sortedWith(compareNullable(ascending, { it.rating.takeIf { r -> r > 0.0 } }, titleKey, idKey))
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
          { (_, head, _) -> showRating(seriesById[head.seriesTmdbId], head).takeIf { it > 0.0 } },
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
