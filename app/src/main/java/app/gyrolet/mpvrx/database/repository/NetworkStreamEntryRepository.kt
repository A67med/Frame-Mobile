/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.database.repository

import app.gyrolet.mpvrx.database.dao.NetworkStreamEntryDao
import app.gyrolet.mpvrx.database.entities.NetworkStreamEntryEntity
import app.gyrolet.mpvrx.database.entities.NetworkStreamEntryType
import kotlinx.coroutines.flow.Flow

class NetworkStreamEntryRepository(
  private val dao: NetworkStreamEntryDao,
) {
  fun observeRecentNormalEntries(): Flow<List<NetworkStreamEntryEntity>> =
    dao.observeRecentNormalEntries(NORMAL_ENTRY_LIMIT)


  suspend fun touchNormalEntry(
    stableKey: String,
    updatedAt: Long = System.currentTimeMillis(),
  ) {
    dao.touchNormalEntry(stableKey, updatedAt)
  }

  suspend fun saveNormalEntry(
    canonicalSourceUri: String,
    fileName: String,
    posterUrl: String? = null,
    backdropUrl: String? = null,
    updatedAt: Long = System.currentTimeMillis(),
  ) {
    val source =
      canonicalSourceUri.trim().also {
        require(it.isNotEmpty()) { "Source URI must not be blank" }
      }
    val displayName = fileName.trim().ifBlank { source }
    dao.upsertNormalAndTrim(
      entry =
        NetworkStreamEntryEntity(
          stableKey = normalStableKey(source),
          entryType = NetworkStreamEntryType.NORMAL,
          canonicalSourceUri = source,
          fileName = displayName,
          posterUrl = posterUrl,
          backdropUrl = backdropUrl,
          updatedAt = updatedAt,
        ),
      keepCount = NORMAL_ENTRY_LIMIT,
    )
  }

  suspend fun delete(stableKey: String) {
    if (stableKey.isNotBlank()) dao.deleteByStableKey(stableKey)
  }

  private fun normalStableKey(canonicalSourceUri: String): String = "normal:$canonicalSourceUri"

  companion object {
    const val NORMAL_ENTRY_LIMIT = 3
  }
}
