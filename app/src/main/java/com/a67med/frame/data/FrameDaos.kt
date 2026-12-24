/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val ACTIVE_MEDIA =
  "available = 1 AND hidden = 0 AND folderId IN (SELECT id FROM frame_library_folders WHERE enabled = 1 AND isAvailable = 1)"

@Dao
interface LibraryDao {
  @Query("SELECT * FROM frame_library_folders WHERE enabled = 1 ORDER BY addedAt ASC")
  fun observeFolders(): Flow<List<LibraryFolderEntity>>

  @Query("SELECT * FROM frame_library_folders ORDER BY addedAt ASC")
  suspend fun getFolders(): List<LibraryFolderEntity>

  @Query("SELECT * FROM frame_library_folders ORDER BY addedAt ASC")
  fun observeAllFolders(): Flow<List<LibraryFolderEntity>>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertFolder(folder: LibraryFolderEntity): Long

  @Update
  suspend fun updateFolder(folder: LibraryFolderEntity)

  @Query("SELECT * FROM frame_library_media ORDER BY addedAt DESC")
  suspend fun getAllMedia(): List<LibraryMediaEntity>

  @Query("SELECT * FROM frame_library_media WHERE " + ACTIVE_MEDIA + " ORDER BY addedAt DESC")
  fun observeAvailableMedia(): Flow<List<LibraryMediaEntity>>

  @Query("SELECT * FROM frame_library_media WHERE " + ACTIVE_MEDIA)
  suspend fun getAvailableMedia(): List<LibraryMediaEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM frame_library_media WHERE documentUri = :uri AND " + ACTIVE_MEDIA + ")")
  suspend fun isIndexedAndAvailable(uri: String): Boolean

  @Query("SELECT * FROM frame_library_media WHERE documentUri = :uri LIMIT 1")
  suspend fun getMediaByUri(uri: String): LibraryMediaEntity?

  @Query("SELECT * FROM frame_library_media WHERE fileName = :fileName LIMIT 1")
  suspend fun getMediaByFileName(fileName: String): LibraryMediaEntity?

  @Query("SELECT * FROM frame_library_media WHERE id = :id LIMIT 1")
  suspend fun getMediaById(id: Long): LibraryMediaEntity?

  @Query("SELECT * FROM frame_library_media WHERE tmdbId = :tmdbId AND mediaKind = 'MOVIE' AND " + ACTIVE_MEDIA + " LIMIT 1")
  suspend fun getMovieByTmdbId(tmdbId: Int): LibraryMediaEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMedia(item: LibraryMediaEntity): Long

  @Query("UPDATE frame_watch_progress SET documentUri = :newUri WHERE documentUri = :oldUri")
  suspend fun moveProgressToUri(oldUri: String, newUri: String)

  @Transaction
  suspend fun replaceMediaUri(item: LibraryMediaEntity, oldUri: String) {
    check(getMediaById(item.id)?.documentUri == oldUri)
    updateMedia(item)
    moveProgressToUri(oldUri, item.documentUri)
    moveUriKey("uri:$oldUri", "uri:" + item.documentUri)
  }

  @Query("UPDATE OR IGNORE frame_watch_progress SET mediaKey = :newKey WHERE mediaKey = :oldKey")
  suspend fun moveUriKey(oldKey: String, newKey: String)

  @Query(
    "UPDATE frame_library_media SET available = 0, missingSince = COALESCE(missingSince, :now), updatedAt = :now " +
      "WHERE id IN (:ids)",
  )
  suspend fun markMissing(ids: List<Long>, now: Long = System.currentTimeMillis())

  /** Files a completed scan no longer found, in folders Frame can still read. */
  @Query(
    "SELECT * FROM frame_library_media WHERE available = 0 AND hidden = 0 AND missingSince IS NOT NULL " +
      "AND folderId IN (SELECT id FROM frame_library_folders WHERE enabled = 1 AND isAvailable = 1) " +
      "ORDER BY missingSince DESC, title ASC",
  )
  fun observeMissingMedia(): Flow<List<LibraryMediaEntity>>

  @Query("DELETE FROM frame_library_media WHERE id IN (:ids) AND available = 0")
  suspend fun forgetMissing(ids: List<Long>)

  @Query(
    "SELECT * FROM frame_library_media WHERE " + ACTIVE_MEDIA +
      " AND mediaKind = 'MOVIE' AND tmdbId IS NOT NULL AND collectionCheckedAt = 0 ORDER BY addedAt DESC LIMIT :limit",
  )
  suspend fun moviesWithoutCollectionLookup(limit: Int): List<LibraryMediaEntity>

  @Query(
    "UPDATE frame_library_media SET collectionTmdbId = :collectionId, collectionName = :name, " +
      "collectionCheckedAt = :now WHERE tmdbId = :tmdbId AND mediaKind = 'MOVIE'",
  )
  suspend fun setMovieCollection(
    tmdbId: Int,
    collectionId: Int?,
    name: String?,
    now: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE frame_library_media SET preferredVersion = (id = :preferredId) WHERE id IN (:versionIds)")
  suspend fun setPreferredVersion(
    preferredId: Long,
    versionIds: List<Long>,
  )

  @Transaction
  suspend fun removeIndexedMovie(id: Long, folder: LibraryFolderEntity?) {
    deleteMediaById(id)
    if (folder != null) updateFolder(folder.copy(mediaCount = countAvailableInFolder(folder.id)))
  }

  @Update
  suspend fun updateMedia(item: LibraryMediaEntity)

  @Query("UPDATE frame_library_media SET popularity = :popularity WHERE id = :id")
  suspend fun setPopularity(
    id: Long,
    popularity: Double,
  )

  @Query("UPDATE frame_library_media SET available = :available, updatedAt = :now WHERE id = :id")
  suspend fun setMediaAvailable(
    id: Long,
    available: Boolean,
    now: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE frame_library_media SET hidden = :hidden, updatedAt = :now WHERE id = :id")
  suspend fun setMediaHidden(
    id: Long,
    hidden: Boolean,
    now: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE frame_library_media SET hidden = 0, updatedAt = :now WHERE documentUri IN (:uris)")
  suspend fun unhideAliases(uris: List<String>, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM frame_library_media WHERE id = :id")
  suspend fun deleteMediaById(id: Long)

  @Query(
    "SELECT * FROM frame_library_media WHERE hidden = 1 AND available = 1 AND mediaKind != 'EPISODE' " +
      "AND folderId IN (SELECT id FROM frame_library_folders WHERE enabled = 1) ORDER BY updatedAt DESC, title ASC",
  )
  fun observeHiddenMovies(): Flow<List<LibraryMediaEntity>>

  @Query("SELECT documentUri FROM frame_library_media WHERE hidden = 1")
  fun observeHiddenDocumentUris(): Flow<List<String>>

  @Query("SELECT documentUri FROM frame_library_media WHERE hidden = 1")
  suspend fun getHiddenDocumentUris(): List<String>

  @Query(
    "SELECT COUNT(*) FROM frame_library_media WHERE hidden = 1 AND available = 1 AND mediaKind != 'EPISODE' " +
      "AND folderId IN (SELECT id FROM frame_library_folders WHERE enabled = 1)",
  )
  fun observeHiddenMovieCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM frame_library_media WHERE folderId = :folderId AND available = 1")
  suspend fun countAvailableInFolder(folderId: Long): Int

  @Query("SELECT * FROM frame_series ORDER BY title ASC")
  fun observeAllSeries(): Flow<List<SeriesEntity>>

  @Query("SELECT * FROM frame_series WHERE tmdbId = :tmdbId LIMIT 1")
  suspend fun getSeries(tmdbId: Int): SeriesEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSeries(series: SeriesEntity)

  @Query(
    "SELECT * FROM frame_library_media WHERE " + ACTIVE_MEDIA + " AND " +
      "(LOWER(title) LIKE '%' || LOWER(:query) || '%' OR LOWER(parsedTitle) LIKE '%' || LOWER(:query) || '%' OR LOWER(fileName) LIKE '%' || LOWER(:query) || '%') " +
      "ORDER BY available DESC, title ASC LIMIT 50",
  )
  suspend fun searchLocalMedia(query: String): List<LibraryMediaEntity>
}

@Dao
interface WatchHistoryDao {
  @Query(
    "SELECT * FROM frame_watch_progress WHERE " +
      "watched = 0 AND positionMs >= 10000 ORDER BY lastWatchedAt DESC",
  )
  fun observeContinueWatching(): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM frame_watch_progress ORDER BY lastWatchedAt DESC")
  fun observeHistory(): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM frame_watch_progress WHERE mediaKey = :mediaKey LIMIT 1")
  suspend fun getProgress(
    mediaKey: String,
  ): WatchProgressEntity?

  @Query("SELECT * FROM frame_watch_progress WHERE documentUri = :uri ORDER BY lastWatchedAt DESC LIMIT 1")
  suspend fun getProgressByDocumentUri(
    uri: String,
  ): WatchProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProgress(progress: WatchProgressEntity)

  @Query("UPDATE frame_watch_progress SET watched = :watched, lastWatchedAt = :now WHERE mediaKey = :mediaKey")
  suspend fun setWatched(
    mediaKey: String,
    watched: Boolean,
    now: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM frame_watch_progress WHERE mediaKey = :mediaKey")
  suspend fun removeProgress(
    mediaKey: String,
  )

  @Query("SELECT * FROM frame_watch_progress")
  suspend fun allHistory(): List<WatchProgressEntity>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun enqueueResets(resets: List<PendingPlaybackReset>)

  @Query("SELECT identity FROM frame_pending_playback_reset")
  suspend fun pendingResets(): List<String>

  @Query("DELETE FROM frame_pending_playback_reset WHERE identity IN (:identities)")
  suspend fun finishResets(identities: List<String>)

  @Query("DELETE FROM frame_watch_progress WHERE mediaKey IN (:keys)")
  suspend fun removeSelected(keys: List<String>)

  @Query("DELETE FROM frame_watch_progress")
  suspend fun clearHistory()
}

@Dao
interface CinemaCollectionDao {
  @Query("SELECT * FROM frame_cinema_collections ORDER BY name COLLATE NOCASE ASC")
  fun observeCollections(): Flow<List<CinemaCollectionEntity>>

  @Query("SELECT * FROM frame_cinema_collection_items ORDER BY collectionId ASC, position ASC, addedAt ASC")
  fun observeItems(): Flow<List<CinemaCollectionItemEntity>>

  @Query("SELECT * FROM frame_cinema_collections WHERE id = :id LIMIT 1")
  suspend fun getCollection(id: Long): CinemaCollectionEntity?

  @Query("SELECT * FROM frame_cinema_collections WHERE tmdbCollectionId = :tmdbId LIMIT 1")
  suspend fun getByTmdbId(tmdbId: Int): CinemaCollectionEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCollection(collection: CinemaCollectionEntity): Long

  @Update
  suspend fun updateCollection(collection: CinemaCollectionEntity)

  @Query("DELETE FROM frame_cinema_collections WHERE id = :id")
  suspend fun deleteCollection(id: Long)

  @Query("SELECT * FROM frame_cinema_collection_items WHERE collectionId = :collectionId ORDER BY position ASC, addedAt ASC")
  suspend fun getItems(collectionId: Long): List<CinemaCollectionItemEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertItems(items: List<CinemaCollectionItemEntity>)

  @Query("DELETE FROM frame_cinema_collection_items WHERE collectionId = :collectionId AND itemKey = :itemKey")
  suspend fun deleteItem(
    collectionId: Long,
    itemKey: String,
  )

  @Query("DELETE FROM frame_cinema_collection_items WHERE collectionId = :collectionId")
  suspend fun deleteItems(collectionId: Long)

  @Transaction
  suspend fun replaceItems(
    collectionId: Long,
    items: List<CinemaCollectionItemEntity>,
  ) {
    deleteItems(collectionId)
    upsertItems(items)
  }
}

@Dao
interface RadarCacheDao {
  @Query("SELECT * FROM frame_radar_cache WHERE cacheKey = :cacheKey LIMIT 1")
  suspend fun get(cacheKey: String): RadarCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun put(entry: RadarCacheEntity)

  @Query("SELECT * FROM frame_radar_cache WHERE substr(cacheKey, 1, length(:prefix)) = :prefix AND updatedAt >= :since ORDER BY updatedAt DESC LIMIT 1")
  suspend fun latest(prefix: String, since: Long): RadarCacheEntity?

  @Query("DELETE FROM frame_radar_cache WHERE updatedAt < :since")
  suspend fun prune(since: Long)

  @Query("DELETE FROM frame_radar_cache WHERE cacheKey IN (SELECT cacheKey FROM frame_radar_cache WHERE cacheKey LIKE 'detail:%' ORDER BY updatedAt DESC LIMIT -1 OFFSET 300)")
  suspend fun trimDetails()

  @Query("DELETE FROM frame_radar_cache")
  suspend fun clearAll()

  @Query("SELECT COALESCE(SUM(length(CAST(payloadJson AS BLOB))), 0) FROM frame_radar_cache")
  suspend fun sizeBytes(): Long
}
