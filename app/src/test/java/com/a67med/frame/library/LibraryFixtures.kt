// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity

const val HOUR_MS = 3_600_000L
const val DAY_MS = 24 * HOUR_MS

/** A fixed moment, so no test depends on when it runs. */
const val NOW = 1_760_000_000_000L

fun testMovie(
  id: Long,
  title: String = "Movie $id",
  tmdbId: Int? = id.toInt(),
  fileName: String = "$title.mkv",
  size: Long = 1_000_000_000L + id,
  addedAt: Long = NOW - id * DAY_MS,
) = LibraryMediaEntity(
  id = id,
  folderId = 1L,
  documentUri = "content://frame/file/$id",
  fileName = fileName,
  relativePath = fileName,
  fileSize = size,
  lastModified = id,
  // The scanner calls every file a movie whose name does not say otherwise, identified or not.
  mediaKind = LocalMediaKind.MOVIE.name,
  parsedTitle = title,
  title = title,
  tmdbId = tmdbId,
  addedAt = addedAt,
)

fun testEpisode(
  id: Long,
  season: Int,
  episode: Int,
  series: Int? = 7,
  fileName: String = "Show S${season}E$episode.mkv",
  addedAt: Long = NOW - id * DAY_MS,
) = LibraryMediaEntity(
  id = id,
  folderId = 1L,
  documentUri = "content://frame/file/$id",
  fileName = fileName,
  relativePath = "Show/$fileName",
  fileSize = 400_000_000L + id,
  lastModified = id,
  mediaKind = LocalMediaKind.EPISODE.name,
  parsedTitle = "Show",
  title = "Show",
  seriesTmdbId = series,
  seasonNumber = season,
  episodeNumber = episode,
  addedAt = addedAt,
)

fun testSeries(
  id: Int = 7,
  title: String = "The Show",
) = SeriesEntity(tmdbId = id, title = title, posterPath = "/s$id.jpg", genresCsv = "Drama, Mystery", firstAirDate = "2019-03-01", voteAverage = 8.0)

/** Marks [media] as played. Watching to the end stores no position, exactly as the app does. */
fun played(
  media: LibraryMediaEntity,
  at: Long,
  watched: Boolean = false,
  positionMs: Long = if (watched) 0L else 20 * 60_000L,
  durationMs: Long = 100 * 60_000L,
) = WatchProgressEntity(
  mediaKey = SmartLibraryManager.mediaKeyFor(media),
  documentUri = media.documentUri,
  tmdbId = media.tmdbId,
  seriesTmdbId = media.seriesTmdbId,
  mediaKind = media.mediaKind,
  title = media.title,
  seasonNumber = media.seasonNumber,
  episodeNumber = media.episodeNumber,
  positionMs = positionMs,
  durationMs = durationMs,
  watched = watched,
  lastWatchedAt = at,
)
