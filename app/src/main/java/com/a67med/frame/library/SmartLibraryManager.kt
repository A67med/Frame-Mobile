/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCastMember
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LocalCastSummary(
  val id: Int,
  val name: String,
  val character: String? = null,
  val profilePath: String? = null,
)

data class LibraryScanState(
  val isScanning: Boolean = false,
  val statusMessage: String = "",
  val scannedCount: Int = 0,
  val matchedCount: Int = 0,
  val lastError: String? = null,
)

/**
 * Manages user-selected SAF folders, recursive incremental video scanning, TMDB metadata
 * identification/caching, manual matching, and launching playback in the preserved mpvRx player.
 */
class SmartLibraryManager(
  private val context: Context,
  private val libraryDao: LibraryDao,
  private val watchHistoryDao: WatchHistoryDao,
  private val tmdbClient: FrameTmdbClient,
  private val preferences: FramePreferences,
) {
  private val scanMutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }

  private val _scanState = MutableStateFlow(LibraryScanState())
  val scanState: StateFlow<LibraryScanState> = _scanState.asStateFlow()

  /**
   * Persists read permission for a SAF tree URI selected by the user and registers it as a
   * cinematic library root folder.
   */
  suspend fun addSelectedFolder(treeUri: Uri): Result<LibraryFolderEntity> =
    withContext(Dispatchers.IO) {
      runCatching {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }

        val uriStr = treeUri.toString()
        val existing = libraryDao.getFolderByUri(uriStr)
        if (existing != null) {
          val updated = existing.copy(isAvailable = true)
          libraryDao.updateFolder(updated)
          return@runCatching updated
        }

        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val displayName =
          doc?.name?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
            ?: "Media Folder"

        val entity =
          LibraryFolderEntity(
            treeUri = uriStr,
            displayName = displayName,
            isAvailable = doc?.canRead() == true,
          )
        val id = libraryDao.insertFolder(entity)
        entity.copy(id = id)
      }
    }

  suspend fun removeFolder(folderId: Long) =
    withContext(Dispatchers.IO) {
      val folders = libraryDao.getFolders()
      val target = folders.firstOrNull { it.id == folderId }
      if (target != null) {
        runCatching {
          context.contentResolver.releasePersistableUriPermission(
            target.treeUri.toUri(),
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
      }
      // Watch progress in frame_watch_progress is intentionally preserved across folder removal/re-add!
      libraryDao.deleteFolder(folderId)
    }

  /**
   * Incrementally scans all user-selected SAF folders.
   * - Unavailable / revoked folders mark their items `available = false` without wiping progress.
   * - Unchanged files (matching URI + fileSize + lastModified) are skipped without re-querying TMDB.
   * - Newly discovered or renamed files are parsed and matched against TMDB if a key is configured.
   */
  suspend fun scanAllFolders(forceRematchUnmatched: Boolean = false): LibraryScanState =
    scanMutex.withLock {
      withContext(Dispatchers.IO) {
        _scanState.value = LibraryScanState(isScanning = true, statusMessage = "Scanning selected folders…")
        var totalScanned = 0
        var totalMatched = 0
        var lastError: String? = null

        val folders = libraryDao.getFolders()
        val seriesCache = mutableMapOf<String, Int?>()
        val canQueryTmdb =
          preferences.autoMatchWithTmdb.get() &&
            tmdbClient.hasApiKey() &&
            !preferences.offlineModeOnly.get()

        for (folder in folders) {
          val treeUri = folder.treeUri.toUri()
          val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
          val readable = rootDoc != null && rootDoc.exists() && rootDoc.isDirectory && rootDoc.canRead()
          if (!readable) {
            libraryDao.updateFolder(folder.copy(isAvailable = false))
            libraryDao.markFolderMediaUnavailable(folder.id)
            continue
          }

          val existingItems = libraryDao.getMediaByFolder(folder.id).associateBy { it.documentUri }
          val seenUris = mutableSetOf<String>()
          val discovered = mutableListOf<DiscoveredVideoFile>()
          collectVideoFiles(rootDoc, "", discovered)

          for (file in discovered) {
            totalScanned++
            seenUris.add(file.uri)
            _scanState.value =
              _scanState.value.copy(
                statusMessage = "Indexing ${file.fileName}",
                scannedCount = totalScanned,
                matchedCount = totalMatched,
              )

            val prev = existingItems[file.uri]
            val unchanged =
              prev != null &&
                prev.fileSize == file.size &&
                prev.lastModified == file.lastModified &&
                prev.fileName == file.fileName

            if (unchanged && prev != null) {
              if (!prev.available) {
                libraryDao.setMediaAvailable(prev.id, true)
              }
              if (forceRematchUnmatched && prev.tmdbId == null && !prev.matchedManually && canQueryTmdb) {
                val enriched = enrichWithTmdb(prev, seriesCache)
                libraryDao.updateMedia(enriched)
                if (enriched.tmdbId != null) totalMatched++
              }
              continue
            }

            val parsed = MediaFilenameParser.parse(file.fileName, file.relativePath)
            val baseEntity =
              LibraryMediaEntity(
                id = prev?.id ?: 0L,
                folderId = folder.id,
                documentUri = file.uri,
                fileName = file.fileName,
                relativePath = file.relativePath,
                fileSize = file.size,
                lastModified = file.lastModified,
                mediaKind = parsed.mediaKind.name,
                parsedTitle = parsed.title,
                parsedYear = parsed.year,
                seasonNumber = parsed.season,
                episodeNumber = parsed.episode,
                title = prev?.takeIf { it.matchedManually }?.title ?: parsed.title,
                tmdbId = prev?.takeIf { it.matchedManually }?.tmdbId,
                seriesTmdbId = prev?.takeIf { it.matchedManually }?.seriesTmdbId,
                imdbId = prev?.takeIf { it.matchedManually }?.imdbId,
                overview = prev?.takeIf { it.matchedManually }?.overview.orEmpty(),
                posterPath = prev?.takeIf { it.matchedManually }?.posterPath,
                backdropPath = prev?.takeIf { it.matchedManually }?.backdropPath,
                stillPath = prev?.takeIf { it.matchedManually }?.stillPath,
                releaseDate = prev?.takeIf { it.matchedManually }?.releaseDate,
                runtimeMinutes = prev?.takeIf { it.matchedManually }?.runtimeMinutes,
                voteAverage = prev?.takeIf { it.matchedManually }?.voteAverage ?: 0.0,
                genresCsv = prev?.takeIf { it.matchedManually }?.genresCsv.orEmpty(),
                castJson = prev?.takeIf { it.matchedManually }?.castJson ?: "[]",
                available = true,
                matchedManually = prev?.matchedManually == true,
                addedAt = prev?.addedAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
              )

            val finalEntity =
              if (!baseEntity.matchedManually && canQueryTmdb) {
                runCatching { enrichWithTmdb(baseEntity, seriesCache) }
                  .onFailure { lastError = it.message }
                  .getOrDefault(baseEntity)
              } else {
                baseEntity
              }

            if (finalEntity.tmdbId != null) totalMatched++
            libraryDao.upsertMedia(finalEntity)
          }

          // Mark removed or temporarily missing files unavailable without deleting user watch progress
          existingItems.values
            .filter { it.documentUri !in seenUris && it.available }
            .forEach { missing -> libraryDao.setMediaAvailable(missing.id, false) }

          libraryDao.updateFolder(
            folder.copy(
              isAvailable = true,
              lastScannedAt = System.currentTimeMillis(),
              mediaCount = discovered.size,
            ),
          )
        }

        val doneState =
          LibraryScanState(
            isScanning = false,
            statusMessage =
              if (folders.isEmpty()) {
                "No library folders selected yet"
              } else {
                "Indexed $totalScanned video${if (totalScanned == 1) "" else "s"}"
              },
            scannedCount = totalScanned,
            matchedCount = totalMatched,
            lastError = lastError,
          )
        _scanState.value = doneState
        doneState
      }
    }

  /**
   * Manually matches or re-matches a local video file to a chosen TMDB Movie or TV Episode.
   */
  suspend fun manualMatchMedia(
    mediaId: Long,
    mediaKind: LocalMediaKind,
    tmdbId: Int,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
  ): Result<LibraryMediaEntity> =
    withContext(Dispatchers.IO) {
      runCatching {
        val current = libraryDao.getMediaById(mediaId) ?: error("Media item not found")
        val updated =
          when (mediaKind) {
            LocalMediaKind.MOVIE -> {
              val detail = tmdbClient.getMovieDetails(tmdbId).getOrThrow()
              current.copy(
                mediaKind = LocalMediaKind.MOVIE.name,
                tmdbId = detail.id,
                seriesTmdbId = null,
                imdbId = detail.externalIds?.imdbId,
                title = detail.title.ifBlank { current.parsedTitle },
                overview = detail.overview.orEmpty(),
                posterPath = detail.posterPath,
                backdropPath = detail.backdropPath,
                releaseDate = detail.releaseDate,
                runtimeMinutes = detail.runtime,
                voteAverage = detail.voteAverage,
                genresCsv = detail.genres.joinToString(", ") { it.name },
                castJson = encodeCast(detail.credits?.cast.orEmpty()),
                seasonNumber = null,
                episodeNumber = null,
                episodeTitle = null,
                matchedManually = true,
                updatedAt = System.currentTimeMillis(),
              )
            }
            LocalMediaKind.EPISODE -> {
              val sNum = seasonNumber ?: current.seasonNumber ?: 1
              val eNum = episodeNumber ?: current.episodeNumber ?: 1
              val series = tmdbClient.getTvDetails(tmdbId).getOrThrow()
              upsertSeriesRecord(series)
              val season = tmdbClient.getTvSeason(tmdbId, sNum).getOrNull()
              val ep = season?.episodes?.firstOrNull { it.episodeNumber == eNum }
              current.copy(
                mediaKind = LocalMediaKind.EPISODE.name,
                tmdbId = ep?.id ?: series.id,
                seriesTmdbId = series.id,
                imdbId = series.externalIds?.imdbId,
                title = series.name.ifBlank { current.parsedTitle },
                episodeTitle = ep?.name,
                overview = ep?.overview?.takeIf { it.isNotBlank() } ?: series.overview.orEmpty(),
                posterPath = season?.posterPath ?: series.posterPath,
                backdropPath = series.backdropPath,
                stillPath = ep?.stillPath,
                releaseDate = ep?.airDate ?: series.firstAirDate,
                runtimeMinutes = ep?.runtime,
                voteAverage = ep?.voteAverage?.takeIf { it > 0.0 } ?: series.voteAverage,
                genresCsv = series.genres.joinToString(", ") { it.name },
                castJson = encodeCast(series.credits?.cast.orEmpty()),
                seasonNumber = sNum,
                episodeNumber = eNum,
                matchedManually = true,
                updatedAt = System.currentTimeMillis(),
              )
            }
            LocalMediaKind.UNMATCHED -> {
              current.copy(
                mediaKind = LocalMediaKind.UNMATCHED.name,
                tmdbId = null,
                seriesTmdbId = null,
                imdbId = null,
                title = current.parsedTitle,
                overview = "",
                posterPath = null,
                backdropPath = null,
                stillPath = null,
                matchedManually = false,
                updatedAt = System.currentTimeMillis(),
              )
            }
          }
        libraryDao.updateMedia(updated)
        updated
      }
    }

  suspend fun refreshMetadata(mediaId: Long): Result<LibraryMediaEntity> {
    val item = libraryDao.getMediaById(mediaId) ?: return Result.failure(IllegalArgumentException("Not found"))
    val kind = runCatching { LocalMediaKind.valueOf(item.mediaKind) }.getOrDefault(LocalMediaKind.UNMATCHED)
    return when {
      kind == LocalMediaKind.MOVIE && item.tmdbId != null -> manualMatchMedia(mediaId, LocalMediaKind.MOVIE, item.tmdbId)
      kind == LocalMediaKind.EPISODE && item.seriesTmdbId != null ->
        manualMatchMedia(mediaId, LocalMediaKind.EPISODE, item.seriesTmdbId, item.seasonNumber, item.episodeNumber)
      else ->
        withContext(Dispatchers.IO) {
          runCatching {
            val enriched = enrichWithTmdb(item.copy(matchedManually = false), mutableMapOf())
            libraryDao.updateMedia(enriched)
            enriched
          }
        }
    }
  }

  /**
   * Launches playback directly in the preserved mpvRx PlayerActivity, passing media title,
   * URI, and optional next-episode queue, and records initial play activity for the active profile.
   */
  suspend fun launchPlayback(
    activityContext: Context,
    media: LibraryMediaEntity,
    episodeQueue: List<LibraryMediaEntity> = emptyList(),
  ) {
    val profileId = preferences.activeProfileId.get()
    val mediaKey = mediaKeyFor(media)
    val existingProgress = watchHistoryDao.getProgress(profileId, mediaKey)
    val displayTitle =
      if (media.mediaKind == LocalMediaKind.EPISODE.name && media.seasonNumber != null && media.episodeNumber != null) {
        val code = "S%02dE%02d".format(media.seasonNumber, media.episodeNumber)
        val epName = media.episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        "${media.title} — $code$epName"
      } else {
        media.title
      }

    watchHistoryDao.upsertProgress(
      WatchProgressEntity(
        profileId = profileId,
        mediaKey = mediaKey,
        documentUri = media.documentUri,
        tmdbId = media.tmdbId,
        seriesTmdbId = media.seriesTmdbId,
        mediaKind = media.mediaKind,
        title = media.title,
        subtitle =
          if (media.seasonNumber != null && media.episodeNumber != null) {
            "S%02dE%02d%s".format(
              media.seasonNumber,
              media.episodeNumber,
              media.episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
            )
          } else {
            media.releaseDate?.take(4).orEmpty()
          },
        posterPath = media.posterPath,
        backdropPath = media.stillPath ?: media.backdropPath,
        seasonNumber = media.seasonNumber,
        episodeNumber = media.episodeNumber,
        positionMs = existingProgress?.positionMs ?: 15_000L,
        durationMs = existingProgress?.durationMs ?: ((media.runtimeMinutes ?: 0) * 60_000L),
        watched = false,
        lastWatchedAt = System.currentTimeMillis(),
      ),
    )

    val intent =
      Intent(activityContext, PlayerActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        setDataAndType(media.documentUri.toUri(), "video/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra("title", displayTitle)
        putExtra("introdb_title", media.title)
        putExtra("introdb_media_type", if (media.mediaKind == LocalMediaKind.EPISODE.name) "tv" else "movie")
        val resolvedTmdbId = media.seriesTmdbId ?: media.tmdbId
        if (resolvedTmdbId != null) {
          putExtra("frame_tmdb_id", resolvedTmdbId)
          putExtra("introdb_tmdb_id", resolvedTmdbId)
        }
        if (!media.imdbId.isNullOrBlank()) {
          putExtra("frame_imdb_id", media.imdbId)
          putExtra("introdb_imdb_id", media.imdbId)
        }
        if (media.seasonNumber != null) {
          putExtra("frame_season", media.seasonNumber)
          putExtra("introdb_season", media.seasonNumber)
        }
        if (media.episodeNumber != null) {
          putExtra("frame_episode", media.episodeNumber)
          putExtra("introdb_episode", media.episodeNumber)
        }
        if (episodeQueue.size > 1) {
          val uris = ArrayList(episodeQueue.map { it.documentUri.toUri() })
          val idx = episodeQueue.indexOfFirst { it.id == media.id }.coerceAtLeast(0)
          putParcelableArrayListExtra("playlist", uris)
          putExtra("playlist_index", idx)
        }
      }
    activityContext.startActivity(intent)
  }

  /**
   * Launches a direct video URI or user-entered HTTP/HTTPS/SMB/WebDAV URL in PlayerActivity.
   */
  fun launchDirectUri(
    activityContext: Context,
    uri: Uri,
    title: String? = null,
  ) {
    val intent =
      Intent(activityContext, PlayerActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        setDataAndType(uri, "video/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!title.isNullOrBlank()) putExtra("title", title)
      }
    activityContext.startActivity(intent)
  }

  private suspend fun enrichWithTmdb(
    item: LibraryMediaEntity,
    seriesCache: MutableMap<String, Int?>,
  ): LibraryMediaEntity {
    val kind = runCatching { LocalMediaKind.valueOf(item.mediaKind) }.getOrDefault(LocalMediaKind.MOVIE)
    return if (kind == LocalMediaKind.EPISODE) {
      val cacheKey = "${item.parsedTitle.lowercase()}|${item.parsedYear ?: ""}"
      val seriesId =
        if (cacheKey in seriesCache) {
          seriesCache[cacheKey]
        } else {
          val match =
            tmdbClient.searchTv(item.parsedTitle, item.parsedYear).getOrNull()?.results?.firstOrNull()
              ?: tmdbClient.searchTv(item.parsedTitle, null).getOrNull()?.results?.firstOrNull()
          val id = match?.id
          seriesCache[cacheKey] = id
          id
        }

      if (seriesId == null) return item.copy(mediaKind = LocalMediaKind.UNMATCHED.name)
      val series = tmdbClient.getTvDetails(seriesId).getOrNull() ?: return item
      upsertSeriesRecord(series)

      val sNum = item.seasonNumber ?: 1
      val eNum = item.episodeNumber ?: 1
      val season = tmdbClient.getTvSeason(seriesId, sNum).getOrNull()
      val ep = season?.episodes?.firstOrNull { it.episodeNumber == eNum }

      item.copy(
        mediaKind = LocalMediaKind.EPISODE.name,
        tmdbId = ep?.id ?: series.id,
        seriesTmdbId = series.id,
        imdbId = series.externalIds?.imdbId,
        title = series.name.ifBlank { item.parsedTitle },
        episodeTitle = ep?.name,
        overview = ep?.overview?.takeIf { it.isNotBlank() } ?: series.overview.orEmpty(),
        posterPath = season?.posterPath ?: series.posterPath,
        backdropPath = series.backdropPath,
        stillPath = ep?.stillPath,
        releaseDate = ep?.airDate ?: series.firstAirDate,
        runtimeMinutes = ep?.runtime,
        voteAverage = ep?.voteAverage?.takeIf { it > 0.0 } ?: series.voteAverage,
        genresCsv = series.genres.joinToString(", ") { it.name },
        castJson = encodeCast(series.credits?.cast.orEmpty()),
        updatedAt = System.currentTimeMillis(),
      )
    } else {
      val match =
        tmdbClient.searchMovies(item.parsedTitle, item.parsedYear).getOrNull()?.results?.firstOrNull()
          ?: tmdbClient.searchMovies(item.parsedTitle, null).getOrNull()?.results?.firstOrNull()
          ?: return item.copy(mediaKind = LocalMediaKind.UNMATCHED.name)

      val detail = tmdbClient.getMovieDetails(match.id).getOrNull() ?: return item
      item.copy(
        mediaKind = LocalMediaKind.MOVIE.name,
        tmdbId = detail.id,
        imdbId = detail.externalIds?.imdbId,
        title = detail.title.ifBlank { item.parsedTitle },
        overview = detail.overview.orEmpty(),
        posterPath = detail.posterPath,
        backdropPath = detail.backdropPath,
        releaseDate = detail.releaseDate,
        runtimeMinutes = detail.runtime,
        voteAverage = detail.voteAverage,
        genresCsv = detail.genres.joinToString(", ") { it.name },
        castJson = encodeCast(detail.credits?.cast.orEmpty()),
        updatedAt = System.currentTimeMillis(),
      )
    }
  }

  private suspend fun upsertSeriesRecord(series: com.a67med.frame.core.TmdbTvDetail) {
    libraryDao.upsertSeries(
      SeriesEntity(
        tmdbId = series.id,
        title = series.name,
        overview = series.overview.orEmpty(),
        posterPath = series.posterPath,
        backdropPath = series.backdropPath,
        firstAirDate = series.firstAirDate,
        voteAverage = series.voteAverage,
        genresCsv = series.genres.joinToString(", ") { it.name },
        castJson = encodeCast(series.credits?.cast.orEmpty()),
        numberOfSeasons = series.numberOfSeasons,
        updatedAt = System.currentTimeMillis(),
      ),
    )
  }

  private fun encodeCast(cast: List<TmdbCastMember>): String =
    json.encodeToString(
      cast.take(12).map {
        LocalCastSummary(
          id = it.id,
          name = it.name,
          character = it.character,
          profilePath = it.profilePath,
        )
      },
    )

  private data class DiscoveredVideoFile(
    val uri: String,
    val fileName: String,
    val relativePath: String,
    val size: Long,
    val lastModified: Long,
  )

  private fun collectVideoFiles(
    dir: DocumentFile,
    relativePath: String,
    out: MutableList<DiscoveredVideoFile>,
    depth: Int = 0,
  ) {
    if (depth > MAX_SCAN_DEPTH) return
    val children = runCatching { dir.listFiles() }.getOrElse { return }
    for (child in children) {
      val name = child.name ?: continue
      if (name.startsWith(".")) continue
      if (child.isDirectory) {
        val nextPath = if (relativePath.isEmpty()) name else "$relativePath/$name"
        collectVideoFiles(child, nextPath, out, depth + 1)
      } else if (child.isFile && MediaFilenameParser.isSupportedVideoFile(name)) {
        out.add(
          DiscoveredVideoFile(
            uri = child.uri.toString(),
            fileName = name,
            relativePath = relativePath,
            size = child.length(),
            lastModified = child.lastModified(),
          ),
        )
      }
    }
  }

  companion object {
    private const val MAX_SCAN_DEPTH = 8

    fun mediaKeyFor(media: LibraryMediaEntity): String =
      when {
        media.mediaKind == LocalMediaKind.EPISODE.name && media.seriesTmdbId != null && media.seasonNumber != null && media.episodeNumber != null ->
          "tv:${media.seriesTmdbId}:s${media.seasonNumber}:e${media.episodeNumber}"
        media.mediaKind == LocalMediaKind.MOVIE.name && media.tmdbId != null ->
          "movie:${media.tmdbId}"
        else -> "uri:${media.documentUri}"
      }
  }
}
