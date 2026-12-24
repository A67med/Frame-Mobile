/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "frame_library_folders",
  indices = [Index(value = ["treeUri"], unique = true)],
)
data class LibraryFolderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val treeUri: String,
  val displayName: String,
  val addedAt: Long = System.currentTimeMillis(),
  val lastScannedAt: Long = 0L,
  val isAvailable: Boolean = true,
  val mediaCount: Int = 0,
  @ColumnInfo(defaultValue = "1") val enabled: Boolean = true,
  @ColumnInfo(defaultValue = "'AVAILABLE'") val accessState: String = FolderAccess.AVAILABLE.name,
) {
  val access: FolderAccess get() = FolderAccess.fromStored(accessState, isAvailable)
}

/** Why a source folder can or cannot be read. The two failures need different help from the user. */
enum class FolderAccess {
  AVAILABLE,

  /** Android no longer grants Frame access, so the user has to select the folder again. */
  PERMISSION_LOST,

  /** Access is still granted, but the storage did not answer: an unplugged drive or a deleted folder. */
  UNREACHABLE,
  ;

  companion object {
    fun fromStored(
      value: String,
      isAvailable: Boolean,
    ): FolderAccess =
      if (isAvailable) {
        AVAILABLE
      } else {
        entries.firstOrNull { it.name == value && it != AVAILABLE } ?: UNREACHABLE
      }
  }
}

enum class LocalMediaKind {
  MOVIE,
  EPISODE,
  UNMATCHED,
}

@Entity(
  tableName = "frame_library_media",
  indices = [
    Index(value = ["documentUri"], unique = true),
    Index(value = ["folderId"]),
    Index(value = ["seriesTmdbId"]),
    Index(value = ["tmdbId"]),
  ],
  foreignKeys = [
    ForeignKey(
      entity = LibraryFolderEntity::class,
      parentColumns = ["id"],
      childColumns = ["folderId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class LibraryMediaEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val folderId: Long,
  val documentUri: String,
  val fileName: String,
  val relativePath: String,
  val fileSize: Long = 0L,
  val lastModified: Long = 0L,
  val mediaKind: String = LocalMediaKind.UNMATCHED.name,
  val parsedTitle: String,
  val parsedYear: Int? = null,
  val seasonNumber: Int? = null,
  val episodeNumber: Int? = null,
  val episodeTitle: String? = null,
  val tmdbId: Int? = null,
  val seriesTmdbId: Int? = null,
  val imdbId: String? = null,
  val title: String,
  val overview: String = "",
  val posterPath: String? = null,
  val backdropPath: String? = null,
  val stillPath: String? = null,
  val releaseDate: String? = null,
  val runtimeMinutes: Int? = null,
  val voteAverage: Double = 0.0,
  @ColumnInfo(defaultValue = "0.0") val popularity: Double = 0.0,
  val imdbRating: Double? = null,
  val genresCsv: String = "",
  val castJson: String = "[]",
  val available: Boolean = true,
  @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
  val matchedManually: Boolean = false,
  val addedAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  /** The TMDB franchise this movie belongs to. Null when it has none or was not looked up yet. */
  val collectionTmdbId: Int? = null,
  val collectionName: String? = null,
  /** When TMDB was last asked for the franchise; 0 means never. */
  @ColumnInfo(defaultValue = "0") val collectionCheckedAt: Long = 0L,
  /** The copy to play when several files hold the same title. */
  @ColumnInfo(defaultValue = "0") val preferredVersion: Boolean = false,
  /** When a scan first failed to find the file. Null while the file is present. */
  val missingSince: Long? = null,
)

@Entity(tableName = "frame_series")
data class SeriesEntity(
  @PrimaryKey val tmdbId: Int,
  val title: String,
  val overview: String = "",
  val posterPath: String? = null,
  val backdropPath: String? = null,
  val firstAirDate: String? = null,
  val voteAverage: Double = 0.0,
  @ColumnInfo(defaultValue = "0.0") val popularity: Double = 0.0,
  val imdbRating: Double? = null,
  val genresCsv: String = "",
  val castJson: String = "[]",
  val numberOfSeasons: Int = 1,
  val updatedAt: Long = System.currentTimeMillis(),
  @ColumnInfo(defaultValue = "'{}'") val seasonEpisodeCountsJson: String = "{}",
)

@Entity(
  tableName = "frame_watch_progress",
  indices = [Index(value = ["lastWatchedAt"]), Index(value = ["documentUri"])],
)
data class WatchProgressEntity(
  @PrimaryKey val mediaKey: String,
  val documentUri: String,
  val tmdbId: Int? = null,
  val seriesTmdbId: Int? = null,
  val mediaKind: String = LocalMediaKind.MOVIE.name,
  val title: String,
  val subtitle: String = "",
  val posterPath: String? = null,
  val backdropPath: String? = null,
  val seasonNumber: Int? = null,
  val episodeNumber: Int? = null,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val watched: Boolean = false,
  val lastWatchedAt: Long = System.currentTimeMillis(),
  val nativeIdentity: String? = null,
)

@Entity(tableName = "frame_radar_cache")
data class RadarCacheEntity(
  @PrimaryKey val cacheKey: String,
  val payloadJson: String,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "frame_pending_playback_reset")
data class PendingPlaybackReset(@PrimaryKey val identity: String)

/**
 * A group of movies: a TMDB franchise when [tmdbCollectionId] is set, otherwise one the user made.
 * The installments TMDB lists are cached in [partsJson] so the group works offline.
 */
@Entity(
  tableName = "frame_cinema_collections",
  indices = [Index(value = ["tmdbCollectionId"], unique = true)],
)
data class CinemaCollectionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val tmdbCollectionId: Int? = null,
  val name: String,
  @ColumnInfo(defaultValue = "''") val overview: String = "",
  val posterPath: String? = null,
  val backdropPath: String? = null,
  @ColumnInfo(defaultValue = "'[]'") val partsJson: String = "[]",
  @ColumnInfo(defaultValue = "'RELEASE'") val sortMode: String = CollectionSortMode.RELEASE.name,
  @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  /** When the installment list was last fetched; 0 for collections the user made. */
  @ColumnInfo(defaultValue = "0") val fetchedAt: Long = 0L,
) {
  val isManual: Boolean get() = tmdbCollectionId == null
}

enum class CollectionSortMode {
  RELEASE,
  CUSTOM,
  ;

  companion object {
    fun fromStored(value: String?): CollectionSortMode = entries.firstOrNull { it.name == value } ?: RELEASE
  }
}

/**
 * What the user changed about a collection. For a collection they made, one row per movie; for a
 * TMDB franchise, only the movies they added, moved or left out.
 */
@Entity(
  tableName = "frame_cinema_collection_items",
  primaryKeys = ["collectionId", "itemKey"],
  foreignKeys = [
    ForeignKey(
      entity = CinemaCollectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["collectionId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class CinemaCollectionItemEntity(
  val collectionId: Long,
  /** `tmdb:<id>` for a matched movie, so it survives a moved file, otherwise `local:<media id>`. */
  val itemKey: String,
  val position: Int = 0,
  @ColumnInfo(defaultValue = "0") val excluded: Boolean = false,
  val addedAt: Long = System.currentTimeMillis(),
)
