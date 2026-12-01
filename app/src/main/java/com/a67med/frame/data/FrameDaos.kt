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
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
  @Query("SELECT * FROM frame_library_folders ORDER BY addedAt ASC")
  fun observeFolders(): Flow<List<LibraryFolderEntity>>

  @Query("SELECT * FROM frame_library_folders ORDER BY addedAt ASC")
  suspend fun getFolders(): List<LibraryFolderEntity>

  @Query("SELECT * FROM frame_library_folders WHERE treeUri = :treeUri LIMIT 1")
  suspend fun getFolderByUri(treeUri: String): LibraryFolderEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertFolder(folder: LibraryFolderEntity): Long

  @Update
  suspend fun updateFolder(folder: LibraryFolderEntity)

  @Query("DELETE FROM frame_library_folders WHERE id = :folderId")
  suspend fun deleteFolder(folderId: Long)

  @Query("SELECT * FROM frame_library_media ORDER BY addedAt DESC")
  fun observeAllMedia(): Flow<List<LibraryMediaEntity>>

  @Query("SELECT * FROM frame_library_media WHERE available = 1 ORDER BY addedAt DESC")
  fun observeAvailableMedia(): Flow<List<LibraryMediaEntity>>

  @Query("SELECT * FROM frame_library_media WHERE folderId = :folderId")
  suspend fun getMediaByFolder(folderId: Long): List<LibraryMediaEntity>

  @Query("SELECT * FROM frame_library_media WHERE documentUri = :uri LIMIT 1")
  suspend fun getMediaByUri(uri: String): LibraryMediaEntity?

  @Query("SELECT * FROM frame_library_media WHERE fileName = :fileName LIMIT 1")
  suspend fun getMediaByFileName(fileName: String): LibraryMediaEntity?

  @Query("SELECT * FROM frame_library_media WHERE id = :id LIMIT 1")
  suspend fun getMediaById(id: Long): LibraryMediaEntity?

  @Query("SELECT * FROM frame_library_media WHERE tmdbId = :tmdbId AND mediaKind = 'MOVIE' LIMIT 1")
  suspend fun getMovieByTmdbId(tmdbId: Int): LibraryMediaEntity?

  @Query(
    "SELECT * FROM frame_library_media WHERE seriesTmdbId = :seriesTmdbId " +
      "ORDER BY COALESCE(seasonNumber, 0) ASC, COALESCE(episodeNumber, 0) ASC, fileName ASC",
  )
  fun observeEpisodesForSeries(seriesTmdbId: Int): Flow<List<LibraryMediaEntity>>

  @Query(
    "SELECT * FROM frame_library_media WHERE seriesTmdbId = :seriesTmdbId " +
      "ORDER BY COALESCE(seasonNumber, 0) ASC, COALESCE(episodeNumber, 0) ASC, fileName ASC",
  )
  suspend fun getEpisodesForSeries(seriesTmdbId: Int): List<LibraryMediaEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMedia(item: LibraryMediaEntity): Long

  @Update
  suspend fun updateMedia(item: LibraryMediaEntity)

  @Query("UPDATE frame_library_media SET available = :available, updatedAt = :now WHERE id = :id")
  suspend fun setMediaAvailable(
    id: Long,
    available: Boolean,
    now: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE frame_library_media SET available = 0, updatedAt = :now WHERE folderId = :folderId")
  suspend fun markFolderMediaUnavailable(
    folderId: Long,
    now: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM frame_library_media WHERE id = :id")
  suspend fun deleteMedia(id: Long)

  @Query("SELECT * FROM frame_series ORDER BY title ASC")
  fun observeAllSeries(): Flow<List<SeriesEntity>>

  @Query("SELECT * FROM frame_series WHERE tmdbId = :tmdbId LIMIT 1")
  suspend fun getSeries(tmdbId: Int): SeriesEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSeries(series: SeriesEntity)

  @Query(
    "SELECT * FROM frame_library_media WHERE " +
      "(LOWER(title) LIKE '%' || LOWER(:query) || '%' OR LOWER(parsedTitle) LIKE '%' || LOWER(:query) || '%' OR LOWER(fileName) LIKE '%' || LOWER(:query) || '%') " +
      "ORDER BY available DESC, title ASC LIMIT 50",
  )
  suspend fun searchLocalMedia(query: String): List<LibraryMediaEntity>
}

@Dao
interface WatchHistoryDao {
  @Query(
    "SELECT * FROM frame_watch_progress WHERE " +
      "watched = 0 AND positionMs > 10000 ORDER BY lastWatchedAt DESC LIMIT 25",
  )
  fun observeContinueWatching(): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM frame_watch_progress ORDER BY lastWatchedAt DESC")
  fun observeHistory(): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM frame_watch_progress WHERE mediaKey = :mediaKey LIMIT 1")
  suspend fun getProgress(
    mediaKey: String,
  ): WatchProgressEntity?

  @Query("SELECT * FROM frame_watch_progress WHERE documentUri = :uri LIMIT 1")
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

  @Query("DELETE FROM frame_watch_progress")
  suspend fun clearHistory()
}

@Dao
interface RadarCacheDao {
  @Query("SELECT * FROM frame_radar_cache WHERE cacheKey = :cacheKey LIMIT 1")
  suspend fun get(cacheKey: String): RadarCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun put(entry: RadarCacheEntity)

  @Query("DELETE FROM frame_radar_cache")
  suspend fun clearAll()
}
