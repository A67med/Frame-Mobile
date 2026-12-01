/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "frame_profiles")
data class ProfileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val avatarColorHex: String = "#F3AE69",
  val avatarInitial: String = "F",
  val preferredSubtitleLang: String = "ar,en",
  val isDefault: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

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
)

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
  val genresCsv: String = "",
  val castJson: String = "[]",
  val available: Boolean = true,
  val matchedManually: Boolean = false,
  val addedAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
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
  val genresCsv: String = "",
  val castJson: String = "[]",
  val numberOfSeasons: Int = 1,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "frame_watch_progress",
  primaryKeys = ["profileId", "mediaKey"],
  indices = [Index(value = ["profileId", "lastWatchedAt"])],
)
data class WatchProgressEntity(
  val profileId: Long,
  val mediaKey: String,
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
)

@Entity(
  tableName = "frame_watchlist",
  primaryKeys = ["profileId", "mediaType", "tmdbId"],
  indices = [Index(value = ["profileId", "addedAt"])],
)
data class WatchlistItemEntity(
  val profileId: Long,
  val tmdbId: Int,
  val mediaType: String, // "movie" or "tv"
  val title: String,
  val posterPath: String? = null,
  val backdropPath: String? = null,
  val releaseDate: String? = null,
  val voteAverage: Double = 0.0,
  val overview: String = "",
  val addedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "frame_collections",
  indices = [Index(value = ["profileId"])],
)
data class CollectionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val profileId: Long,
  val name: String,
  val description: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "frame_collection_items",
  primaryKeys = ["collectionId", "itemKey"],
  foreignKeys = [
    ForeignKey(
      entity = CollectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["collectionId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class CollectionItemEntity(
  val collectionId: Long,
  val itemKey: String, // "local:<id>" or "tmdb:<type>:<id>"
  val tmdbId: Int? = null,
  val mediaType: String = "movie",
  val title: String,
  val posterPath: String? = null,
  val releaseDate: String? = null,
  val addedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "frame_followed_people",
  primaryKeys = ["profileId", "personId"],
  indices = [Index(value = ["profileId", "followedAt"])],
)
data class FollowedPersonEntity(
  val profileId: Long,
  val personId: Int,
  val name: String,
  val profilePath: String? = null,
  val roleFilter: String = "any", // "any" | "acting" | "directing"
  val knownForDepartment: String = "",
  val followedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "frame_radar_cache")
data class RadarCacheEntity(
  @PrimaryKey val cacheKey: String,
  val payloadJson: String,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "frame_custom_themes")
data class CustomThemeEntity(
  @PrimaryKey val id: String,
  val name: String,
  val framestyleText: String,
  val updatedAt: Long = System.currentTimeMillis(),
)
