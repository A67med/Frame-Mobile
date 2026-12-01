/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    ProfileEntity::class,
    LibraryFolderEntity::class,
    LibraryMediaEntity::class,
    SeriesEntity::class,
    WatchProgressEntity::class,
    WatchlistItemEntity::class,
    CollectionEntity::class,
    CollectionItemEntity::class,
    FollowedPersonEntity::class,
    RadarCacheEntity::class,
    CustomThemeEntity::class,
  ],
  version = 1,
  exportSchema = true,
)
abstract class FrameDatabase : RoomDatabase() {
  abstract fun profileDao(): ProfileDao

  abstract fun libraryDao(): LibraryDao

  abstract fun watchHistoryDao(): WatchHistoryDao

  abstract fun watchlistDao(): WatchlistDao

  abstract fun collectionDao(): CollectionDao

  abstract fun followingDao(): FollowingDao

  abstract fun radarCacheDao(): RadarCacheDao

  abstract fun customThemeDao(): CustomThemeDao

  companion object {
    const val DB_NAME = "frame_cinema.db"

    fun create(context: Context): FrameDatabase =
      Room
        .databaseBuilder(context.applicationContext, FrameDatabase::class.java, DB_NAME)
        .build()
  }
}
