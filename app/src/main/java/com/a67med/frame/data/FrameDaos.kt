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
interface ProfileDao {
  @Query("SELECT * FROM frame_profiles ORDER BY isDefault DESC, createdAt ASC")
  fun observeAll(): Flow<List<ProfileEntity>>

  @Query("SELECT * FROM frame_profiles ORDER BY isDefault DESC, createdAt ASC")
  suspend fun getAll(): List<ProfileEntity>

  @Query("SELECT * FROM frame_profiles WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): ProfileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(profile: ProfileEntity): Long

  @Update
  suspend fun update(profile: ProfileEntity)

  @Query("DELETE FROM frame_profiles WHERE id = :id AND isDefault = 0")
  suspend fun deleteNonDefault(id: Long)
}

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
    "SELECT * FROM frame_watch_progress WHERE profileId = :profileId " +
      "AND watched = 0 AND positionMs > 10000 ORDER BY lastWatchedAt DESC LIMIT 25",
  )
  fun observeContinueWatching(profileId: Long): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM frame_watch_progress WHERE profileId = :profileId ORDER BY lastWatchedAt DESC")
  fun observeHistory(profileId: Long): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM frame_watch_progress WHERE profileId = :profileId AND mediaKey = :mediaKey LIMIT 1")
  suspend fun getProgress(
    profileId: Long,
    mediaKey: String,
  ): WatchProgressEntity?

  @Query("SELECT * FROM frame_watch_progress WHERE profileId = :profileId AND documentUri = :uri LIMIT 1")
  suspend fun getProgressByDocumentUri(
    profileId: Long,
    uri: String,
  ): WatchProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProgress(progress: WatchProgressEntity)

  @Query("UPDATE frame_watch_progress SET watched = :watched, lastWatchedAt = :now WHERE profileId = :profileId AND mediaKey = :mediaKey")
  suspend fun setWatched(
    profileId: Long,
    mediaKey: String,
    watched: Boolean,
    now: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM frame_watch_progress WHERE profileId = :profileId AND mediaKey = :mediaKey")
  suspend fun removeProgress(
    profileId: Long,
    mediaKey: String,
  )

  @Query("DELETE FROM frame_watch_progress WHERE profileId = :profileId")
  suspend fun clearProfileHistory(profileId: Long)
}

@Dao
interface WatchlistDao {
  @Query("SELECT * FROM frame_watchlist WHERE profileId = :profileId ORDER BY addedAt DESC")
  fun observeWatchlist(profileId: Long): Flow<List<WatchlistItemEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM frame_watchlist WHERE profileId = :profileId AND mediaType = :mediaType AND tmdbId = :tmdbId)")
  fun observeIsInWatchlist(
    profileId: Long,
    mediaType: String,
    tmdbId: Int,
  ): Flow<Boolean>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: WatchlistItemEntity)

  @Query("DELETE FROM frame_watchlist WHERE profileId = :profileId AND mediaType = :mediaType AND tmdbId = :tmdbId")
  suspend fun remove(
    profileId: Long,
    mediaType: String,
    tmdbId: Int,
  )

  @Query("DELETE FROM frame_watchlist WHERE profileId = :profileId")
  suspend fun clearProfile(profileId: Long)
}

@Dao
interface CollectionDao {
  @Query("SELECT * FROM frame_collections WHERE profileId = :profileId ORDER BY updatedAt DESC")
  fun observeCollections(profileId: Long): Flow<List<CollectionEntity>>

  @Query("SELECT * FROM frame_collection_items WHERE collectionId = :collectionId ORDER BY addedAt DESC")
  fun observeCollectionItems(collectionId: Long): Flow<List<CollectionItemEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCollection(collection: CollectionEntity): Long

  @Update
  suspend fun updateCollection(collection: CollectionEntity)

  @Query("DELETE FROM frame_collections WHERE id = :collectionId")
  suspend fun deleteCollection(collectionId: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCollectionItem(item: CollectionItemEntity)

  @Query("DELETE FROM frame_collection_items WHERE collectionId = :collectionId AND itemKey = :itemKey")
  suspend fun removeCollectionItem(
    collectionId: Long,
    itemKey: String,
  )

  @Query("DELETE FROM frame_collections WHERE profileId = :profileId")
  suspend fun clearProfile(profileId: Long)
}

@Dao
interface FollowingDao {
  @Query("SELECT * FROM frame_followed_people WHERE profileId = :profileId ORDER BY followedAt DESC")
  fun observeFollowed(profileId: Long): Flow<List<FollowedPersonEntity>>

  @Query("SELECT * FROM frame_followed_people WHERE profileId = :profileId ORDER BY followedAt DESC")
  suspend fun getFollowed(profileId: Long): List<FollowedPersonEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM frame_followed_people WHERE profileId = :profileId AND personId = :personId)")
  fun observeIsFollowing(
    profileId: Long,
    personId: Int,
  ): Flow<Boolean>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun follow(person: FollowedPersonEntity)

  @Query("DELETE FROM frame_followed_people WHERE profileId = :profileId AND personId = :personId")
  suspend fun unfollow(
    profileId: Long,
    personId: Int,
  )

  @Query("UPDATE frame_followed_people SET roleFilter = :roleFilter WHERE profileId = :profileId AND personId = :personId")
  suspend fun updateRole(
    profileId: Long,
    personId: Int,
    roleFilter: String,
  )

  @Query("DELETE FROM frame_followed_people WHERE profileId = :profileId")
  suspend fun clearProfile(profileId: Long)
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

@Dao
interface CustomThemeDao {
  @Query("SELECT * FROM frame_custom_themes ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<CustomThemeEntity>>

  @Query("SELECT * FROM frame_custom_themes ORDER BY updatedAt DESC")
  suspend fun getAll(): List<CustomThemeEntity>

  @Query("SELECT * FROM frame_custom_themes WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): CustomThemeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(theme: CustomThemeEntity)

  @Query("DELETE FROM frame_custom_themes WHERE id = :id")
  suspend fun delete(id: String)
}
