/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.database.repository

import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import app.gyrolet.mpvrx.domain.playbackstate.repository.PlaybackStateRepository
import com.a67med.frame.data.WatchHistoryDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlaybackStateRepositoryImpl(
  private val database: MpvRxDatabase,
  private val history: WatchHistoryDao,
) : PlaybackStateRepository {
  private val mutex = Mutex()
  private val dao get() = database.videoDataDao()
  private var checkedPending = false

  private suspend fun drainPending() {
    history.pendingResets().chunked(500).forEach { identities ->
      dao.resetProgress(identities)
      history.finishResets(identities)
    }
    checkedPending = true
  }

  override suspend fun applyPendingResets() = mutex.withLock {
    checkedPending = false
    drainPending()
  }

  private suspend fun <T> access(block: suspend () -> T): T = mutex.withLock {
    if (!checkedPending) drainPending()
    block()
  }

  override suspend fun upsert(playbackState: PlaybackStateEntity) = access { dao.upsert(playbackState) }
  override suspend fun getVideoDataByTitle(mediaTitle: String) = access { dao.getVideoDataByTitle(mediaTitle) }
  override suspend fun getAllPlaybackStates() = access { dao.getAllPlaybackStates() }
  override suspend fun clearAllPlaybackStates() = access { dao.clearAllPlaybackStates() }
  override suspend fun deleteByTitle(mediaTitle: String) = access { dao.deleteByTitle(mediaTitle) }
  override suspend fun updateMediaTitle(oldTitle: String, newTitle: String) = access { dao.updateMediaTitle(oldTitle, newTitle) }
}
