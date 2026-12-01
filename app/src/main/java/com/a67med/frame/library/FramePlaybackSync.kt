/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import android.util.Log
import androidx.core.net.toUri
import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import kotlinx.coroutines.CancellationException

internal fun LibraryMediaEntity.watchRecord() = WatchProgressEntity(
  mediaKey = SmartLibraryManager.mediaKeyFor(this),
  documentUri = documentUri,
  tmdbId = tmdbId,
  seriesTmdbId = seriesTmdbId,
  mediaKind = mediaKind,
  title = title,
  subtitle = if (seasonNumber != null && episodeNumber != null) {
    "S%02dE%02d%s".format(seasonNumber, episodeNumber, episodeTitle?.let { " · $it" }.orEmpty())
  } else {
    releaseDate?.take(4) ?: parsedYear?.toString().orEmpty()
  },
  posterPath = posterPath,
  backdropPath = stillPath ?: backdropPath,
  seasonNumber = seasonNumber,
  episodeNumber = episodeNumber,
)

class FramePlaybackSync(
  private val library: LibraryDao,
  private val history: WatchHistoryDao,
) {
  suspend fun record(sourceUri: String?, title: String, state: PlaybackStateEntity, isAudio: Boolean) {
    if (isAudio || sourceUri == null || sourceUri.toUri().scheme !in setOf("content", "file")) return
    try {
      val local = library.getMediaByUri(sourceUri)
      val existing = history.getProgressByDocumentUri(sourceUri)
        ?: local?.let { history.getProgress(SmartLibraryManager.mediaKeyFor(it)) }
      val parsed = MediaFilenameParser.parse(title)
      val record = local?.watchRecord()?.let { if (existing == null) it else it.copy(mediaKey = existing.mediaKey) }
        ?: existing
        ?: WatchProgressEntity(
          mediaKey = "direct:" + state.mediaTitle,
          documentUri = sourceUri,
          title = parsed.title.ifBlank { title },
          subtitle = parsed.year?.toString().orEmpty(),
          mediaKind = parsed.mediaKind.name,
          seasonNumber = parsed.season,
          episodeNumber = parsed.episode,
        )
      val watched = state.hasBeenWatched || existing?.watched == true
      val position = if (watched) 0L else state.lastPosition.coerceAtLeast(0) * 1_000L
      val duration = (state.lastPosition.toLong() + state.timeRemaining) * 1_000
      if (existing == null && !watched && position == 0L && duration <= 0L) return

      history.upsertProgress(record.copy(
        watched = watched,
        positionMs = position,
        durationMs = duration.takeIf { it > 0 } ?: existing?.durationMs ?: 0,
        lastWatchedAt = System.currentTimeMillis(),
      ))
    } catch (error: CancellationException) {
      throw error
    } catch (error: Exception) {
      Log.w("FramePlayback", "Couldn’t update watch history", error)
    }
  }
}
