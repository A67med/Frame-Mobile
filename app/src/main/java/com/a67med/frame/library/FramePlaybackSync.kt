/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import android.util.Log
import app.gyrolet.mpvrx.domain.playbackstate.repository.PlaybackStateRepository
import app.gyrolet.mpvrx.utils.media.PlaybackStateEvents
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Bridges libmpv playback-state persistence events into Frame's active-profile watch history
 * and Continue Watching rows without modifying PlayerActivity's native playback loop.
 */
class FramePlaybackSync(
  private val playbackStateRepository: PlaybackStateRepository,
  private val libraryDao: LibraryDao,
  private val watchHistoryDao: WatchHistoryDao,
  private val preferences: FramePreferences,
) {
  fun start(scope: CoroutineScope) {
    scope.launch(Dispatchers.IO) {
      PlaybackStateEvents.changes.collect { mediaIdentifier ->
        runCatching { syncMediaIdentifier(mediaIdentifier) }
          .onFailure { Log.w(TAG, "Failed to sync playback state for $mediaIdentifier", it) }
      }
    }
  }

  private suspend fun syncMediaIdentifier(mediaIdentifier: String) {
    val state = playbackStateRepository.getVideoDataByTitle(mediaIdentifier) ?: return
    val profileId = preferences.activeProfileId.get()
    val positionMs = (state.lastPosition.coerceAtLeast(0)) * 1_000L
    val durationSec = (state.lastPosition + state.timeRemaining).coerceAtLeast(0)
    val durationMs = durationSec * 1_000L
    val watched = state.hasBeenWatched || (durationMs > 0L && positionMs.toFloat() / durationMs >= 0.90f)

    val libraryMedia =
      libraryDao.getMediaByUri(mediaIdentifier)
        ?: libraryDao.getMediaByFileName(mediaIdentifier)

    if (libraryMedia != null) {
      val mediaKey = SmartLibraryManager.mediaKeyFor(libraryMedia)
      val existing = watchHistoryDao.getProgress(profileId, mediaKey)
      watchHistoryDao.upsertProgress(
        WatchProgressEntity(
          profileId = profileId,
          mediaKey = mediaKey,
          documentUri = libraryMedia.documentUri,
          tmdbId = libraryMedia.tmdbId,
          seriesTmdbId = libraryMedia.seriesTmdbId,
          mediaKind = libraryMedia.mediaKind,
          title = libraryMedia.title,
          subtitle =
            if (libraryMedia.seasonNumber != null && libraryMedia.episodeNumber != null) {
              "S%02dE%02d%s".format(
                libraryMedia.seasonNumber,
                libraryMedia.episodeNumber,
                libraryMedia.episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
              )
            } else {
              libraryMedia.releaseDate?.take(4).orEmpty()
            },
          posterPath = libraryMedia.posterPath,
          backdropPath = libraryMedia.stillPath ?: libraryMedia.backdropPath,
          seasonNumber = libraryMedia.seasonNumber,
          episodeNumber = libraryMedia.episodeNumber,
          positionMs = positionMs,
          durationMs = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L),
          watched = watched,
          lastWatchedAt = System.currentTimeMillis(),
        ),
      )
      return
    }

    val existingByUri = watchHistoryDao.getProgressByDocumentUri(profileId, mediaIdentifier)
    if (existingByUri != null) {
      watchHistoryDao.upsertProgress(
        existingByUri.copy(
          positionMs = positionMs,
          durationMs = if (durationMs > 0L) durationMs else existingByUri.durationMs,
          watched = watched,
          lastWatchedAt = System.currentTimeMillis(),
        ),
      )
      return
    }

    // Record standalone directly opened files or network streams into active-profile history.
    val parsed = MediaFilenameParser.parse(mediaIdentifier)
    val mediaKey = "direct:${mediaIdentifier.hashCode()}"
    watchHistoryDao.upsertProgress(
      WatchProgressEntity(
        profileId = profileId,
        mediaKey = mediaKey,
        documentUri = mediaIdentifier,
        mediaKind = parsed.mediaKind.name,
        title = parsed.title.ifBlank { mediaIdentifier },
        subtitle =
          if (parsed.season != null && parsed.episode != null) {
            "S%02dE%02d".format(parsed.season, parsed.episode)
          } else {
            parsed.year?.toString().orEmpty()
          },
        seasonNumber = parsed.season,
        episodeNumber = parsed.episode,
        positionMs = positionMs,
        durationMs = durationMs,
        watched = watched,
        lastWatchedAt = System.currentTimeMillis(),
      ),
    )
  }

  companion object {
    private const val TAG = "FramePlaybackSync"
  }
}
