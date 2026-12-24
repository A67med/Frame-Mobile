/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.countOf
import com.a67med.frame.theme.ChartEntry
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How long everything takes to watch. What Frame has played is measured; the rest is TMDB's word. */
data class LibraryLength(
  val measuredMinutes: Long = 0,
  val estimatedMinutes: Long = 0,
  /** Titles whose length nobody told Frame. */
  val unknown: Int = 0,
) {
  val totalMinutes: Long get() = measuredMinutes + estimatedMinutes
}

data class FolderShare(
  val folder: LibraryFolderEntity,
  val files: Int,
  val bytes: Long,
)

data class QualityShare(
  /** Null when the file name does not say. */
  val quality: PictureQuality?,
  val files: Int,
  val bytes: Long,
)

/**
 * Numbers about the library, worked out on this device from what it already knows. Titles are counted
 * once however many files they have; storage counts every file.
 */
data class LibraryInsights(
  val movies: Int = 0,
  val shows: Int = 0,
  val episodes: Int = 0,
  val unidentified: Int = 0,
  val watchedMovies: Int = 0,
  val watchedEpisodes: Int = 0,
  val finishedShows: Int = 0,
  val started: Int = 0,
  val length: LibraryLength = LibraryLength(),
  val files: Int = 0,
  val bytes: Long = 0,
  val filesWithoutSize: Int = 0,
  /** The middle file size: half of the files are smaller. */
  val typicalBytes: Long = 0,
  val sizes: List<ChartEntry> = emptyList(),
  val folders: List<FolderShare> = emptyList(),
  val qualities: List<QualityShare> = emptyList(),
  val largest: List<LibraryMediaEntity> = emptyList(),
  /** Most common first. A title counts once for each of its genres. */
  val genres: List<Pair<String, Int>> = emptyList(),
  val decades: List<ChartEntry> = emptyList(),
  val ratings: List<ChartEntry> = emptyList(),
  /** Half of the rated titles are rated higher. */
  val middleRating: Double? = null,
  /** Videos added in each of the last twelve months, the current one last. */
  val added: List<ChartEntry> = emptyList(),
  val addedLately: Int = 0,
) {
  val isEmpty: Boolean get() = files == 0

  internal companion object {
    fun of(
      library: LibrarySnapshot,
      folders: List<LibraryFolderEntity>,
      now: Long = System.currentTimeMillis(),
      zone: ZoneId = ZoneId.systemDefault(),
    ): LibraryInsights {
      val movies = library.movies
      val episodes = library.shows.values.flatten()
      val titles = movies + episodes
      val files = library.media
      val facts =
        movies.map { movieFilterFacts(it, library.progressOf(it)) } +
          library.shows.map { (key, own) -> showFilterFacts(own, library.seriesOf(key), library::progressOf) }
      val knownSizes = files.map { it.fileSize }.filter { it > 0 }.sorted()
      val ratings = facts.map { it.rating }.filter { it > 0.0 }.sorted()
      return LibraryInsights(
        movies = movies.size,
        shows = library.shows.size,
        episodes = episodes.size,
        unidentified = movies.count { it.mediaKind == LocalMediaKind.UNMATCHED.name },
        watchedMovies = movies.count(library::isWatched),
        watchedEpisodes = episodes.count(library::isWatched),
        finishedShows = library.shows.values.count { own -> own.all(library::isWatched) },
        started = titles.count(library::isInProgress),
        length = lengthOf(titles, library),
        files = files.size,
        bytes = knownSizes.sum(),
        filesWithoutSize = files.size - knownSizes.size,
        typicalBytes = knownSizes.getOrElse(knownSizes.size / 2) { 0L },
        sizes = sizeClasses(knownSizes),
        folders =
          files
            .groupBy { it.folderId }
            .mapNotNull { (id, own) -> folders.firstOrNull { it.id == id }?.let { FolderShare(it, own.size, own.sumOf { file -> file.fileSize }) } }
            .sortedByDescending { it.bytes },
        qualities =
          files
            .groupBy { it.quality() }
            .map { (quality, own) -> QualityShare(quality, own.size, own.sumOf { it.fileSize }) }
            .sortedBy { it.quality?.ordinal ?: Int.MAX_VALUE },
        largest = files.filter { it.fileSize > 0 }.sortedByDescending { it.fileSize }.take(20),
        genres = FilterChoices.of(facts).genres,
        decades = decades(facts.mapNotNull { it.year }),
        ratings = ratingClasses(ratings),
        middleRating = ratings.getOrNull(ratings.size / 2),
        added = addedByMonth(titles, now, zone),
        addedLately = titles.count { now - it.addedAt in 0..30 * DAY_MS },
      )
    }
  }
}

private fun lengthOf(
  titles: List<LibraryMediaEntity>,
  library: LibrarySnapshot,
): LibraryLength {
  var measured = 0L
  var estimated = 0L
  var unknown = 0
  for (title in titles) {
    val played = library.progressOf(title)?.durationMs ?: 0L
    val runtime = title.runtimeMinutes ?: 0
    when {
      played > 0L -> measured += played / 60_000
      runtime > 0 -> estimated += runtime
      else -> unknown++
    }
  }
  return LibraryLength(measured, estimated, unknown)
}

private const val GB = 1_000_000_000L

private fun sizeClasses(sizes: List<Long>): List<ChartEntry> {
  if (sizes.isEmpty()) return emptyList()
  val classes =
    listOf(
      Triple("<0.5", "under 500 MB", 0L until GB / 2),
      Triple("0.5–1", "500 MB to 1 GB", GB / 2 until GB),
      Triple("1–2", "1 to 2 GB", GB until 2 * GB),
      Triple("2–5", "2 to 5 GB", 2 * GB until 5 * GB),
      Triple("5–10", "5 to 10 GB", 5 * GB until 10 * GB),
      Triple("10+", "over 10 GB", 10 * GB..Long.MAX_VALUE),
    )
  return classes.map { (label, words, range) ->
    val count = sizes.count { it in range }
    ChartEntry(label, count.toFloat(), "${countOf(count, "file")} $words")
  }
}

/** One column per decade without holes, so a gap in the collection shows as one. */
private fun decades(years: List<Int>): List<ChartEntry> {
  if (years.isEmpty()) return emptyList()
  val counts = years.groupingBy { it / 10 * 10 }.eachCount()
  val last = counts.keys.max()
  val first = maxOf(counts.keys.min(), last - 90)
  val older = counts.filterKeys { it < first }.values.sum()
  return (first..last step 10).map { decade ->
    val holdsOlder = decade == first && older > 0
    val count = (counts[decade] ?: 0) + if (holdsOlder) older else 0
    ChartEntry("${decade}s", count.toFloat(), "${countOf(count, "title")} from the ${decade}s" + if (holdsOlder) " or before" else "")
  }
}

private fun ratingClasses(ratings: List<Double>): List<ChartEntry> {
  if (ratings.isEmpty()) return emptyList()
  val counts = ratings.groupingBy { it.toInt().coerceIn(1, 9) }.eachCount()
  return (minOf(counts.keys.min(), 4)..9).map { point ->
    val count = counts[point] ?: 0
    ChartEntry("$point", count.toFloat(), "${countOf(count, "title")} rated $point" + if (point == 9) " or higher" else " to ${point + 1}")
  }
}

private fun addedByMonth(
  titles: List<LibraryMediaEntity>,
  now: Long,
  zone: ZoneId,
): List<ChartEntry> {
  if (titles.isEmpty()) return emptyList()
  fun monthOf(time: Long) = YearMonth.from(Instant.ofEpochMilli(time).atZone(zone))
  val current = monthOf(now)
  val counts = titles.groupingBy { monthOf(it.addedAt) }.eachCount()
  val short = DateTimeFormatter.ofPattern("MMM", Locale.US)
  val long = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
  return (11L downTo 0L).map { back ->
    val month = current.minusMonths(back)
    val count = counts[month] ?: 0
    ChartEntry(month.format(short), count.toFloat(), "${countOf(count, "video")} added in ${month.format(long)}")
  }
}
