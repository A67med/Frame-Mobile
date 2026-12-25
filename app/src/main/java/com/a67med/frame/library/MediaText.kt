/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.SeriesEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The one way Frame writes an episode number. */
fun episodeCode(
  season: Int?,
  episode: Int?,
): String? = if (season != null && episode != null) "S$season E$episode" else null

fun LibraryMediaEntity.episodeCode(): String? = episodeCode(seasonNumber, episodeNumber)

/**
 * What the player and its notification call a video. Skip markers and online subtitles read the show and
 * the episode back from this text for every video after the first, so MediaInfoParser has to understand it.
 */
fun LibraryMediaEntity.playerTitle(): String =
  listOfNotNull(title, episodeCode(), episodeTitle?.trim()?.ifEmpty { null }?.takeIf { episodeCode() != null }).joinToString(" · ")

/** The year of release, or the one in the file name when nothing better is known. */
val LibraryMediaEntity.year: Int?
  get() = releaseDate?.take(4)?.toIntOrNull() ?: parsedYear

val LibraryMediaEntity.genres: List<String>
  get() = genresCsv.split(',').map(String::trim).filter(String::isNotEmpty)

/** IMDb's rating when Frame has it, otherwise TMDB's. */
val LibraryMediaEntity.rating: Double get() = imdbRating?.takeIf { it > 0.0 } ?: voteAverage

/** The same for a show. [episode] is any of its files, for shows nothing else is known about. */
fun showRating(
  series: SeriesEntity?,
  episode: LibraryMediaEntity,
): Double = series?.imdbRating?.takeIf { it > 0.0 } ?: series?.voteAverage?.takeIf { it > 0.0 } ?: episode.rating

/** Year, length and rating in one line: the text under a movie everywhere. */
fun LibraryMediaEntity.movieFacts(withGenre: Boolean = false): String =
  listOfNotNull(
    year?.toString(),
    runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntime),
    if (withGenre) genres.firstOrNull() else null,
    formatRating(rating)?.let { "★ $it" },
  ).joinToString(" · ")

/** The same, short enough to stand under a poster. */
fun LibraryMediaEntity.posterFacts(): String =
  listOfNotNull(year?.toString(), formatRating(rating)?.let { "★ $it" }).joinToString(" · ")

/** Time still to watch, rounded up so it never says that nothing is left. */
fun formatTimeLeft(remainingMs: Long): String {
  val minutes = ((remainingMs.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
  return if (minutes < 60) "$minutes min left" else "${formatRuntime(minutes)} left"
}

/** A length such as "2h 5m" or "48 min". */
fun formatRuntime(minutes: Int): String {
  val hours = minutes / 60
  val rest = minutes % 60
  return when {
    hours == 0 -> "$minutes min"
    rest == 0 -> "${hours}h"
    else -> "${hours}h ${rest}m"
  }
}

/** How long ago something happened, for lists: "just now", "3 hours ago", "Dec 12". */
fun formatAgo(
  time: Long,
  now: Long = System.currentTimeMillis(),
  zone: ZoneId = ZoneId.systemDefault(),
): String {
  val minutes = (now - time).coerceAtLeast(0L) / 60_000L
  if (minutes < 1) return "just now"
  if (minutes < 60) return "$minutes min ago"
  if (minutes < 12 * 60) return "${countOf((minutes / 60).toInt(), "hour")} ago"
  val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
  val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
  return when (val days = ChronoUnit.DAYS.between(day, today)) {
    0L -> "today"
    1L -> "yesterday"
    in 2L..13L -> "$days days ago"
    else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "MMM d" else "MMM d, yyyy", Locale.US))
  }
}

fun formatRating(value: Double): String? = if (value > 0.0) String.format(Locale.US, "%.1f", value) else null

fun countOf(
  count: Int,
  one: String,
  many: String = one + "s",
): String = "$count ${if (count == 1) one else many}"
