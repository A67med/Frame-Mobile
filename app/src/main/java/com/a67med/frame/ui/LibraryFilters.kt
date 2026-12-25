/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.VersionTraits
import com.a67med.frame.library.genres
import com.a67med.frame.library.rating
import com.a67med.frame.library.showRating
import com.a67med.frame.library.year
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal const val DAY_MS = 24L * 60 * 60 * 1000

@Serializable
enum class LengthRange(
  val label: String,
  val minutes: IntRange,
) {
  SHORT("Under 1h 30m", 1..89),
  MEDIUM("1h 30m to 2h", 90..120),
  LONG("Over 2 hours", 121..Int.MAX_VALUE),
}

@Serializable
enum class AddedPeriod(
  val label: String,
  val days: Int,
) {
  WEEK("Last 7 days", 7),
  MONTH("Last 30 days", 30),
  YEAR("Last 12 months", 365),
}

@Serializable
enum class PlayedPeriod(
  val label: String,
) {
  MONTH("Played in 30 days"),
  YEAR("Played in 12 months"),
  LONG_AGO("Not for over a year"),
  NEVER("Never played"),
}

@Serializable
enum class WatchState(
  val label: String,
) {
  NOT_STARTED("Not started"),
  STARTED("Started"),
  WATCHED("Watched"),
}

/** Read from the file name, like everything Frame says about picture quality in lists. */
@Serializable
enum class PictureQuality(
  val label: String,
  val lines: IntRange,
) {
  UHD("4K", 2160..Int.MAX_VALUE),
  FULL_HD("1080p", 1080..2159),
  HD("720p", 720..1079),
  SD("SD", 1..719),
}

/** One filter in use, and the filters without it. */
data class ActiveFilter(
  val key: String,
  val label: String,
  val removed: LibraryFilters,
)

/**
 * The filters of the Library. Different kinds narrow each other down; several values of one kind widen
 * it, so "Drama, Comedy" with "4K" shows 4K files that are either. A title without the information a
 * filter asks for is left out, because Frame cannot tell.
 */
@Serializable
data class LibraryFilters(
  val genres: Set<String> = emptySet(),
  val yearFrom: Int? = null,
  val yearTo: Int? = null,
  /** 0 for any. */
  val minRating: Int = 0,
  val lengths: Set<LengthRange> = emptySet(),
  val added: AddedPeriod? = null,
  val played: PlayedPeriod? = null,
  val states: Set<WatchState> = emptySet(),
  val folders: Set<Long> = emptySet(),
  val qualities: Set<PictureQuality> = emptySet(),
) {
  val isEmpty: Boolean get() = this == None

  /** Length means the length of a movie, so it does not apply to shows. */
  fun forShows(): LibraryFilters = if (lengths.isEmpty()) this else copy(lengths = emptySet())

  /** Drops folders that no longer exist, for example after restoring a backup on another device. */
  fun keepingFolders(known: Set<Long>): LibraryFilters = if (known.containsAll(folders)) this else copy(folders = folders intersect known)

  fun active(folderNames: Map<Long, String> = emptyMap()): List<ActiveFilter> =
    buildList {
      genres.sorted().forEach { add(ActiveFilter("genre:$it", it, copy(genres = genres - it))) }
      if (yearFrom != null || yearTo != null) {
        val label =
          when {
            yearFrom == yearTo -> "$yearFrom"
            yearFrom == null -> "Until $yearTo"
            yearTo == null -> "From $yearFrom"
            else -> "$yearFrom–$yearTo"
          }
        add(ActiveFilter("years", label, copy(yearFrom = null, yearTo = null)))
      }
      if (minRating > 0) add(ActiveFilter("rating", "★ $minRating and up", copy(minRating = 0)))
      lengths.sorted().forEach { add(ActiveFilter("length:$it", it.label, copy(lengths = lengths - it))) }
      added?.let { add(ActiveFilter("added", "Added: ${it.label.lowercase()}", copy(added = null))) }
      played?.let { add(ActiveFilter("played", it.label, copy(played = null))) }
      states.sorted().forEach { add(ActiveFilter("state:$it", it.label, copy(states = states - it))) }
      qualities.sorted().forEach { add(ActiveFilter("quality:$it", it.label, copy(qualities = qualities - it))) }
      folders.forEach { add(ActiveFilter("folder:$it", folderNames[it] ?: "Folder", copy(folders = folders - it))) }
    }

  fun encode(): String = if (isEmpty) "" else json.encodeToString(this)

  companion object {
    val None = LibraryFilters()
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(stored: String): LibraryFilters =
      if (stored.isBlank()) None else runCatching { json.decodeFromString<LibraryFilters>(stored) }.getOrDefault(None)
  }
}

/** What the filters look at, computed once per title. */
internal data class FilterFacts(
  val genres: List<String>,
  val year: Int?,
  val rating: Double,
  val minutes: Int?,
  val addedAt: Long,
  val lastPlayedAt: Long,
  val state: WatchState,
  val folders: Set<Long>,
  val qualities: Set<PictureQuality>,
)

internal fun movieFilterFacts(
  movie: LibraryMediaEntity,
  progress: WatchProgressEntity?,
  versions: List<LibraryMediaEntity> = listOf(movie),
): FilterFacts =
  FilterFacts(
    genres = movie.genres,
    year = movie.year,
    rating = movie.rating,
    minutes = movie.runtimeMinutes?.takeIf { it > 0 } ?: progress?.durationMs?.takeIf { it > 0 }?.let { (it / 60_000).toInt() },
    addedAt = movie.addedAt,
    lastPlayedAt = progress?.lastWatchedAt ?: 0L,
    state = watchState(progress),
    folders = versions.mapTo(hashSetOf()) { it.folderId },
    qualities = versions.mapNotNullTo(hashSetOf()) { it.quality() },
  )

internal fun showFilterFacts(
  episodes: List<LibraryMediaEntity>,
  series: SeriesEntity?,
  progressOf: (LibraryMediaEntity) -> WatchProgressEntity?,
): FilterFacts {
  val head = episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first()
  val progress = episodes.map(progressOf)
  val states = progress.map(::watchState)
  return FilterFacts(
    genres = series?.genresCsv?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)?.takeIf { it.isNotEmpty() } ?: head.genres,
    year = series?.firstAirDate?.take(4)?.toIntOrNull() ?: head.parsedYear,
    rating = showRating(series, head),
    minutes = null,
    addedAt = episodes.maxOf { it.addedAt },
    lastPlayedAt = progress.maxOf { it?.lastWatchedAt ?: 0L },
    state =
      when {
        states.all { it == WatchState.WATCHED } -> WatchState.WATCHED
        states.all { it == WatchState.NOT_STARTED } -> WatchState.NOT_STARTED
        else -> WatchState.STARTED
      },
    folders = episodes.mapTo(hashSetOf()) { it.folderId },
    qualities = episodes.mapNotNullTo(hashSetOf()) { it.quality() },
  )
}

private fun watchState(progress: WatchProgressEntity?): WatchState =
  when {
    progress == null -> WatchState.NOT_STARTED
    progress.watched -> WatchState.WATCHED
    ContinueWatchingEligibility.isUnfinished(progress) -> WatchState.STARTED
    else -> WatchState.NOT_STARTED
  }

internal fun LibraryMediaEntity.quality(): PictureQuality? {
  val lines = VersionTraits.of(fileName).lines
  return PictureQuality.entries.firstOrNull { lines in it.lines }
}

internal fun LibraryFilters.matches(
  facts: FilterFacts,
  nowMs: Long,
): Boolean {
  if (genres.isNotEmpty() && facts.genres.none { own -> genres.any { it.equals(own, ignoreCase = true) } }) return false
  if (yearFrom != null || yearTo != null) {
    val year = facts.year ?: return false
    if (year < (yearFrom ?: Int.MIN_VALUE) || year > (yearTo ?: Int.MAX_VALUE)) return false
  }
  if (minRating > 0 && facts.rating < minRating) return false
  if (lengths.isNotEmpty() && lengths.none { facts.minutes != null && facts.minutes in it.minutes }) return false
  if (added != null && facts.addedAt < nowMs - added.days * DAY_MS) return false
  when (played) {
    null -> {}
    PlayedPeriod.NEVER -> if (facts.lastPlayedAt > 0L) return false
    PlayedPeriod.MONTH -> if (facts.lastPlayedAt < nowMs - 30 * DAY_MS) return false
    PlayedPeriod.YEAR -> if (facts.lastPlayedAt < nowMs - 365 * DAY_MS) return false
    PlayedPeriod.LONG_AGO -> if (facts.lastPlayedAt <= 0L || facts.lastPlayedAt >= nowMs - 365 * DAY_MS) return false
  }
  if (states.isNotEmpty() && facts.state !in states) return false
  if (folders.isNotEmpty() && facts.folders.none { it in folders }) return false
  if (qualities.isNotEmpty() && facts.qualities.none { it in qualities }) return false
  return true
}

/** The values that exist in this library, so the filter sheet never offers a dead end. */
internal data class FilterChoices(
  /** Most common first. */
  val genres: List<Pair<String, Int>> = emptyList(),
  val years: IntRange? = null,
  val hasRatings: Boolean = false,
  val lengths: List<LengthRange> = emptyList(),
  val qualities: List<PictureQuality> = emptyList(),
  val folders: List<Long> = emptyList(),
) {
  companion object {
    fun of(facts: Collection<FilterFacts>): FilterChoices {
      val years = facts.mapNotNull { it.year }
      return FilterChoices(
        genres =
          facts
            .flatMap { it.genres.distinct() }
            .groupingBy { it }
            .eachCount()
            .toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }),
        years = if (years.isEmpty() || years.min() == years.max()) null else years.min()..years.max(),
        hasRatings = facts.any { it.rating > 0.0 },
        lengths = LengthRange.entries.filter { range -> facts.any { it.minutes != null && it.minutes in range.minutes } },
        qualities = PictureQuality.entries.filter { quality -> facts.any { quality in it.qualities } },
        folders = facts.flatMap { it.folders }.distinct(),
      )
    }
  }
}
