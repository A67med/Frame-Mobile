/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import android.content.Context
import androidx.room.withTransaction
import app.gyrolet.mpvrx.domain.playbackstate.repository.PlaybackStateRepository
import app.gyrolet.mpvrx.ui.player.PlaybackIdentity
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.resolveLocalPath
import app.gyrolet.mpvrx.utils.media.PlaybackStateEvents
import com.a67med.frame.data.FrameDatabase
import com.a67med.frame.data.PendingPlaybackReset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.core.net.toUri
import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity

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
  private val context: Context,
  private val db: FrameDatabase,
  private val native: PlaybackStateRepository,
  private val library: LibraryDao,
  private val history: WatchHistoryDao,
) {
  private val mutex = Mutex()
  private val removedThrough = mutableMapOf<String, Long>()
  private var revision = 0L

  private val movedUris = LinkedHashMap<String, Long>()

  internal suspend fun moveMedia(item: LibraryMediaEntity, oldUri: String) = mutex.withLock {
    library.replaceMediaUri(item, oldUri)
    movedUris[oldUri] = item.id
    if (movedUris.size > 512) movedUris.remove(movedUris.keys.first())
    revision++
  }

  internal data class Removal(
    val entries: List<WatchProgressEntity>,
    val states: List<PlaybackStateEntity>,
    val revision: Long,
  )

  internal suspend fun save(generation: Long, identity: String, uri: String?, title: String, audio: Boolean,
    build: suspend () -> PlaybackStateEntity,
  ) = mutex.withLock {
    if (generation <= (removedThrough[identity] ?: -1L)) return@withLock
    val state = build()
    native.upsert(state)
    if (!audio) db.withTransaction { record(uri, title, state, audio) }
    PlaybackStateEvents.notifyChanged(identity)
    revision++
    if (!audio) com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
  }

  private fun identities(entry: WatchProgressEntity): Set<String> = buildSet {
    add(PlaybackIdentity.forUri(entry.documentUri))
    entry.nativeIdentity?.let(::add)
    entry.mediaKey.removePrefix("direct:").takeIf { it.startsWith("media:v2:") }?.let(::add)
    entry.documentUri.toUri().resolveLocalPath(context)?.let { add(PlaybackIdentity.forLocalPath(it)) }
  }

  /** Null [keys] clear everything, which cannot be undone. */
  internal suspend fun remove(keys: Set<String>?): Removal? = withContext(Dispatchers.IO) {
    mutex.withLock {
      val records = history.allHistory().filter { keys == null || it.mediaKey in keys }
      val ids = records.flatMap(::identities).distinct()
      val canUndo = keys != null && records.isNotEmpty()
      val states = if (canUndo) ids.mapNotNull { native.getVideoDataByTitle(it) } else emptyList()
      withContext(NonCancellable) {
        db.withTransaction {
          history.enqueueResets(ids.map(::PendingPlaybackReset))
          if (keys == null) history.clearHistory()
          else records.map { it.mediaKey }.chunked(500).forEach { history.removeSelected(it) }
        }
        val generation = PlaybackSession.state.value.generation
        ids.forEach { removedThrough[it] = generation }
        revision++
        native.applyPendingResets()
        ids.forEach(PlaybackStateEvents::notifyChanged)
        com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
      }
      if (canUndo) Removal(records, states, revision) else null
    }
  }

  internal suspend fun undo(removal: Removal): Boolean = mutex.withLock {
    if (revision != removal.revision || removal.entries.any { history.getProgress(it.mediaKey) != null }) return@withLock false
    withContext(NonCancellable) {
      native.applyPendingResets()
      removal.states.forEach { native.upsert(it) }
      db.withTransaction { removal.entries.forEach { history.upsertProgress(it) } }
      revision++
      com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
    }
    true
  }

  suspend fun setWatched(entry: WatchProgressEntity, watched: Boolean) = mutex.withLock {
    history.upsertProgress(entry.copy(watched = watched, positionMs = if (watched) 0L else entry.positionMs))
    withContext(Dispatchers.IO) {
      for (id in identities(entry)) native.getVideoDataByTitle(id)?.let {
        native.upsert(it.copy(hasBeenWatched = watched, lastPosition = if (watched) 0 else it.lastPosition))
        PlaybackStateEvents.notifyChanged(id)
      }
    }
    revision++
    com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
    Unit
  }

  private suspend fun record(sourceUri: String?, title: String, state: PlaybackStateEntity, isAudio: Boolean) {
    if (isAudio || sourceUri == null || sourceUri.toUri().scheme !in setOf("content", "file")) return
    val local = library.getMediaByUri(sourceUri) ?: movedUris[sourceUri]?.let { library.getMediaById(it) }
    val existing = history.getProgressByDocumentUri(local?.documentUri ?: sourceUri)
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
      nativeIdentity = state.mediaTitle,
      watched = watched,
      positionMs = position,
      durationMs = duration.takeIf { it > 0 } ?: existing?.durationMs ?: 0,
      lastWatchedAt = System.currentTimeMillis(),
    ))
  }
}
