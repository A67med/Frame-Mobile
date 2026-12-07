/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Shared Continue Watching & Smart Resume eligibility rules.
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity

data class ResumableCandidate(
  val progress: WatchProgressEntity,
  val media: LibraryMediaEntity?,
  val resolvedUri: String,
  val isMovie: Boolean,
)

/**
 * Single source of truth for Continue Watching, Smart Resume, and widget eligibility.
 * Excludes completed, hidden, unavailable/deleted, and inaccessible items without mutating
 * historical watch records.
 */
object ContinueWatchingEligibility {
  const val MIN_RESUME_POSITION_MS: Long = 10_000L

  fun isUnfinished(entry: WatchProgressEntity): Boolean =
    !entry.watched &&
      entry.positionMs >= MIN_RESUME_POSITION_MS &&
      (entry.durationMs <= 0L || entry.positionMs < entry.durationMs)

  fun isEligibleMedia(media: LibraryMediaEntity): Boolean = media.available && !media.hidden

  fun isMovieCandidate(
    entry: WatchProgressEntity,
    media: LibraryMediaEntity?,
  ): Boolean =
    if (media != null) {
      media.mediaKind != LocalMediaKind.EPISODE.name
    } else {
      entry.mediaKind != LocalMediaKind.EPISODE.name &&
        entry.seasonNumber == null &&
        entry.episodeNumber == null
    }

  fun resolveCandidates(
    history: List<WatchProgressEntity>,
    media: List<LibraryMediaEntity>,
    hiddenUris: Set<String> = emptySet(),
    limit: Int = 25,
    moviesOnly: Boolean = false,
    canRead: (String) -> Boolean = { true },
  ): List<ResumableCandidate> {
    if (limit <= 0) return emptyList()
    val allHiddenUris =
      buildSet {
        addAll(hiddenUris)
        media.forEach { if (it.hidden) add(it.documentUri) }
      }
    val eligibleMedia = media.filter(::isEligibleMedia)
    val byUri = eligibleMedia.associateBy { it.documentUri }
    val byKey = eligibleMedia.associateBy(SmartLibraryManager::mediaKeyFor)
    val seenUris = HashSet<String>()
    val seenKeys = HashSet<String>()
    val result = ArrayList<ResumableCandidate>(minOf(limit, history.size))

    val unfinished =
      history
        .asSequence()
        .filter(::isUnfinished)
        .sortedByDescending { it.lastWatchedAt }

    for (entry in unfinished) {
      val local = byUri[entry.documentUri] ?: byKey[entry.mediaKey]
      val uri =
        when {
          local != null -> local.documentUri
          entry.mediaKey.startsWith("direct:") -> entry.documentUri
          else -> null
        } ?: continue
      if (uri in allHiddenUris || entry.documentUri in allHiddenUris) continue
      val isMovie = isMovieCandidate(entry, local)
      if (moviesOnly && !isMovie) continue
      if (!canRead(uri)) continue
      if (!seenUris.add(uri) || !seenKeys.add(entry.mediaKey)) continue

      result.add(
        ResumableCandidate(
          progress = entry,
          media = local,
          resolvedUri = uri,
          isMovie = isMovie,
        ),
      )
      if (result.size >= limit) break
    }
    return result
  }
}
