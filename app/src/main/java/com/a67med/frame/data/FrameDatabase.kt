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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    LibraryFolderEntity::class,
    LibraryMediaEntity::class,
    SeriesEntity::class,
    WatchProgressEntity::class,
    RadarCacheEntity::class,
    PendingPlaybackReset::class,
    CinemaCollectionEntity::class,
    CinemaCollectionItemEntity::class,
  ],
  version = 9,
  exportSchema = true,
)
abstract class FrameDatabase : RoomDatabase() {
  abstract fun libraryDao(): LibraryDao

  abstract fun watchHistoryDao(): WatchHistoryDao

  abstract fun radarCacheDao(): RadarCacheDao

  abstract fun cinemaCollectionDao(): CinemaCollectionDao

  companion object {
    const val DB_NAME = "frame_cinema.db"

    internal val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          val mainProfile = "COALESCE((SELECT id FROM frame_profiles ORDER BY isDefault DESC, createdAt, id LIMIT 1), 1)"
          db.execSQL("ALTER TABLE frame_watch_progress RENAME TO frame_legacy_watch_progress")
          db.execSQL(
            """
            CREATE TABLE frame_watch_progress (
              mediaKey TEXT NOT NULL PRIMARY KEY, documentUri TEXT NOT NULL, tmdbId INTEGER,
              seriesTmdbId INTEGER, mediaKind TEXT NOT NULL, title TEXT NOT NULL, subtitle TEXT NOT NULL,
              posterPath TEXT, backdropPath TEXT, seasonNumber INTEGER, episodeNumber INTEGER,
              positionMs INTEGER NOT NULL, durationMs INTEGER NOT NULL, watched INTEGER NOT NULL,
              lastWatchedAt INTEGER NOT NULL
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            INSERT INTO frame_watch_progress
            SELECT mediaKey, documentUri, tmdbId, seriesTmdbId, mediaKind, title, subtitle,
              posterPath, backdropPath, seasonNumber, episodeNumber, positionMs, durationMs, watched, lastWatchedAt
            FROM frame_legacy_watch_progress WHERE profileId = $mainProfile
            """.trimIndent(),
          )
          db.execSQL("DELETE FROM frame_legacy_watch_progress WHERE profileId = $mainProfile")
          db.execSQL("ALTER TABLE frame_profiles RENAME TO frame_legacy_profiles")
          db.execSQL("CREATE INDEX index_frame_watch_progress_lastWatchedAt ON frame_watch_progress(lastWatchedAt)")
          db.execSQL("ALTER TABLE frame_collections RENAME TO frame_legacy_collections")
          db.execSQL("ALTER TABLE frame_collection_items RENAME TO frame_legacy_collection_items")
          db.execSQL("ALTER TABLE frame_watchlist RENAME TO frame_legacy_watchlist")
          db.execSQL("ALTER TABLE frame_followed_people RENAME TO frame_legacy_followed_people")
          db.execSQL("ALTER TABLE frame_custom_themes RENAME TO frame_legacy_custom_themes")
          db.execSQL("DELETE FROM frame_radar_cache WHERE cacheKey LIKE 'following:%'")
        }
      }

    internal val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE frame_library_folders ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1")
        }
      }

    internal val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE frame_series ADD COLUMN seasonEpisodeCountsJson TEXT NOT NULL DEFAULT '{}'")
        }
      }

    internal val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE frame_watch_progress ADD COLUMN nativeIdentity TEXT")
        db.execSQL("CREATE TABLE frame_pending_playback_reset (identity TEXT NOT NULL PRIMARY KEY)")
      }
    }

    internal val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
        }
      }

    internal val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN popularity REAL NOT NULL DEFAULT 0.0")
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN imdbRating REAL")
          db.execSQL("ALTER TABLE frame_series ADD COLUMN popularity REAL NOT NULL DEFAULT 0.0")
          db.execSQL("ALTER TABLE frame_series ADD COLUMN imdbRating REAL")
        }
      }

    internal val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("CREATE INDEX IF NOT EXISTS index_frame_watch_progress_documentUri ON frame_watch_progress(documentUri)")
        }
      }

    /**
     * Adds franchises, preferred versions and the difference between a missing file, a folder Android
     * no longer lets Frame read and storage that is not there. Nothing existing is rewritten.
     */
    internal val MIGRATION_8_9 =
      object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE frame_library_folders ADD COLUMN accessState TEXT NOT NULL DEFAULT 'AVAILABLE'")
          db.execSQL("UPDATE frame_library_folders SET accessState = 'UNREACHABLE' WHERE isAvailable = 0")
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN collectionTmdbId INTEGER")
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN collectionName TEXT")
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN collectionCheckedAt INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN preferredVersion INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE frame_library_media ADD COLUMN missingSince INTEGER")
          db.execSQL("UPDATE frame_library_media SET missingSince = updatedAt WHERE available = 0")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS frame_cinema_collections (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, tmdbCollectionId INTEGER, name TEXT NOT NULL,
              overview TEXT NOT NULL DEFAULT '', posterPath TEXT, backdropPath TEXT,
              partsJson TEXT NOT NULL DEFAULT '[]', sortMode TEXT NOT NULL DEFAULT 'RELEASE',
              hidden INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL,
              fetchedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_frame_cinema_collections_tmdbCollectionId " +
              "ON frame_cinema_collections(tmdbCollectionId)",
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS frame_cinema_collection_items (
              collectionId INTEGER NOT NULL, itemKey TEXT NOT NULL, position INTEGER NOT NULL,
              excluded INTEGER NOT NULL DEFAULT 0, addedAt INTEGER NOT NULL,
              PRIMARY KEY(collectionId, itemKey),
              FOREIGN KEY(collectionId) REFERENCES frame_cinema_collections(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
          )
        }
      }

    /** The upgrade path the app ships. Tests use this list too, so a forgotten step fails there. */
    internal val MIGRATIONS =
      arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
      )

    fun create(context: Context): FrameDatabase =
      Room
        .databaseBuilder(context.applicationContext, FrameDatabase::class.java, DB_NAME)
        .addMigrations(*MIGRATIONS)
        .build()
  }
}
