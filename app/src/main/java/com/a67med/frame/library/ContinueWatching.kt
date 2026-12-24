/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity

/**
 * One place to pick up again: a video left unfinished, or the next episode of a show whose last played
 * episode was finished. Home, Library, details and the widgets all show these same items.
 */
data class ContinueItem(
  /** Stays the same while a show moves from one episode to the next. */
  val key: String,
  val uri: String,
  /** Null when this episode was not started yet. */
  val progress: WatchProgressEntity?,
  /** Null for a file the user opened directly, which is not in the library. */
  val media: LibraryMediaEntity?,
  val series: SeriesEntity?,
  /** The show this belongs to, as in [localShowGroups]. Null for movies and directly opened files. */
  val showKey: String?,
  val lastActivityAt: Long,
) {
  val isNextEpisode: Boolean get() = progress == null
  val isEpisode: Boolean get() = showKey != null || season != null && episode != null
  val season: Int? get() = media?.seasonNumber ?: progress?.seasonNumber
  val episode: Int? get() = media?.episodeNumber ?: progress?.episodeNumber
  val title: String
    get() =
      series?.title?.takeIf(String::isNotBlank)
        ?: media?.title?.takeIf(String::isNotBlank)
        ?: progress?.title.orEmpty()

  /** The episode, or the year of a movie. */
  val subtitle: String
    get() {
      val code = episodeCode(season, episode)
      if (code != null) return listOfNotNull(code, media?.episodeTitle?.takeIf(String::isNotBlank)).joinToString(" · ")
      return media?.releaseDate?.take(4)?.takeIf(String::isNotBlank)
        ?: media?.parsedYear?.toString()
        ?: progress?.subtitle.orEmpty()
    }

  val posterPath: String? get() = series?.posterPath ?: media?.posterPath ?: progress?.posterPath
  val backdropPath: String?
    get() = media?.stillPath ?: media?.backdropPath ?: series?.backdropPath ?: progress?.backdropPath

  /** Watched part from 0 to 1. 0 when the length is unknown or nothing was played. */
  val fraction: Float
    get() {
      val record = progress ?: return 0f
      return if (record.durationMs > 0) (record.positionMs.toFloat() / record.durationMs).coerceIn(0f, 1f) else 0f
    }

  /** Time left, or null when the length is unknown. */
  val remainingMs: Long?
    get() = progress?.takeIf { it.durationMs > 0 }?.let { (it.durationMs - it.positionMs).coerceAtLeast(0L) }

  /** Identifies this item until it is played again, so removing it from the row is not permanent. */
  val dismissalToken: String get() = "$key@$lastActivityAt"
}

/**
 * Builds Continue Watching, newest first. A show takes one place, decided by the last thing played in
 * it, and a movie takes one place however many files hold it. Items whose file cannot be read are left
 * out, and return when it can. History itself is never changed here.
 */
internal fun buildContinueWatching(
  snapshot: LibrarySnapshot,
  dismissed: Set<String> = emptySet(),
  limit: Int = 25,
  now: Long = System.currentTimeMillis(),
  canRead: (String) -> Boolean = { true },
): List<ContinueItem> {
  if (limit <= 0) return emptyList()
  val result = ArrayList<ContinueItem>()
  val seen = HashSet<String>()

  fun add(item: ContinueItem) {
    seen.add(item.key)
    if (item.dismissalToken !in dismissed) result.add(item)
  }

  for (record in snapshot.historyNewestFirst) {
    if (result.size >= limit) break
    if (record.documentUri in snapshot.hiddenUris) continue
    val local = snapshot.mediaOf(record)
    val showKey =
      local?.let(snapshot::showKeyOf)
        ?: record.seriesTmdbId?.let { "tmdb:$it" }?.takeIf { it in snapshot.shows }
    if (showKey != null) {
      if (showKey in seen) continue
      val series = snapshot.seriesOf(showKey)
      if (local != null && ContinueWatchingEligibility.isUnfinished(record)) {
        if (canRead(local.documentUri)) add(ContinueItem(showKey, local.documentUri, record, local, series, showKey, record.lastWatchedAt))
        continue
      }
      // Opened only for a moment: an older episode says more about where the show was left.
      if (local != null && !record.watched) continue
      // Finished, or its file is gone: the show moves on, unless nobody has watched it for months.
      seen.add(showKey)
      if (now - record.lastWatchedAt > NEXT_EPISODE_WINDOW_MS) continue
      val next =
        nextUnwatchedEpisode(
          season = local?.seasonNumber ?: record.seasonNumber ?: continue,
          episode = local?.episodeNumber ?: record.episodeNumber ?: continue,
          episodes = snapshot.shows.getValue(showKey),
          isWatched = { snapshot.progressOf(it)?.watched == true },
        ) ?: continue
      if (!canRead(next.documentUri)) continue
      val started = snapshot.progressOf(next)?.takeIf(ContinueWatchingEligibility::isUnfinished)
      add(ContinueItem(showKey, next.documentUri, started, next, series, showKey, record.lastWatchedAt))
      continue
    }

    if (!ContinueWatchingEligibility.isUnfinished(record)) {
      // A movie finished later than another copy was left is finished.
      if (record.watched && local != null) seen.add(movieKey(local))
      continue
    }
    val uri = local?.documentUri ?: record.documentUri.takeIf { record.mediaKey.startsWith("direct:") } ?: continue
    val key = local?.let(::movieKey) ?: record.mediaKey
    if (key in seen || uri in snapshot.hiddenUris || !canRead(uri)) continue
    add(ContinueItem(key, uri, record, local, null, null, record.lastWatchedAt))
  }
  return result
}

private fun movieKey(media: LibraryMediaEntity): String =
  if (media.mediaKind == LocalMediaKind.MOVIE.name && media.tmdbId != null) "movie:${media.tmdbId}" else "file:${media.id}"

/** The next episode on this device after the given one, past missing numbers and episodes already seen. */
internal fun nextUnwatchedEpisode(
  season: Int,
  episode: Int,
  episodes: List<LibraryMediaEntity>,
  isWatched: (LibraryMediaEntity) -> Boolean,
): LibraryMediaEntity? =
  episodes
    .filter { candidate ->
      val s = candidate.seasonNumber ?: return@filter false
      val e = candidate.episodeNumber ?: return@filter false
      ContinueWatchingEligibility.isEligibleMedia(candidate) && (s > season || s == season && e > episode)
    }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    .firstOrNull { !isWatched(it) }

/** A show nobody has played for about four months is no longer offered on its own. */
private const val NEXT_EPISODE_WINDOW_MS = 120L * 24 * 60 * 60 * 1000
