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
import android.os.SystemClock
import android.util.Log
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.utils.media.MediaLibraryEvents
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onStart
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


  private var lastScanFinished = 0L
  private val resolver get() = context.contentResolver
  private val readGrant = Intent.FLAG_GRANT_READ_URI_PERMISSION

  suspend fun addSelectedFolder(treeUri: Uri): Result<LibraryFolderEntity> =
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        runCatching {
          val key = requireNotNull(DocumentKey.from(treeUri))
          resolver.takePersistableUriPermission(treeUri, readGrant)
          val existing = libraryDao.getFolders().firstOrNull { DocumentKey.from(it.treeUri.toUri()) == key }
          if (existing != null) {
            val updated = existing.copy(treeUri = treeUri.toString(), enabled = true)
            if (existing != updated) libraryDao.updateFolder(updated)
            return@runCatching updated
          }
          val entity = LibraryFolderEntity(treeUri = treeUri.toString(), displayName = folderName(treeUri.toString()))
          entity.copy(id = libraryDao.insertFolder(entity))
        }
      }
    }

  suspend fun removeFolder(folderId: Long) {
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        val target = libraryDao.getFolders().firstOrNull { it.id == folderId } ?: return@withLock
        libraryDao.updateFolder(target.copy(enabled = false))
        if (target.treeUri !in preferences.excludedFolders.get()) {
          runCatching { resolver.releasePersistableUriPermission(target.treeUri.toUri(), readGrant) }
        }
      }
    }
    scanAllFolders()
  }

  suspend fun setFolderExcluded(uri: Uri, excluded: Boolean): Result<Unit> {
    val result = withContext(Dispatchers.IO) {
      scanMutex.withLock {
        runCatching {
          val key = requireNotNull(DocumentKey.from(uri))
          val previous = preferences.excludedFolders.get()
          val aliases = previous.filter { DocumentKey.from(it.toUri()) == key }
          if (excluded) {
            resolver.takePersistableUriPermission(uri, readGrant)
            preferences.excludedFolders.set(previous - aliases.toSet() + uri.toString())
          } else {
            preferences.excludedFolders.set(previous - aliases.toSet())
            val sources = libraryDao.getFolders().filter { it.enabled }.map { it.treeUri }.toSet()
            for (alias in aliases) {
              if (alias !in sources) runCatching { resolver.releasePersistableUriPermission(alias.toUri(), readGrant) }
            }
          }
        }
      }
    }
    if (result.isSuccess) scanAllFolders()
    return result
  }

  fun folderName(uri: String): String =
    DocumentKey.from(uri.toUri())?.id?.trimEnd('/')?.substringAfterLast('/')?.substringAfterLast(':')
      ?.ifBlank { uri.toUri().authority.orEmpty() } ?: uri

  suspend fun observeForegroundChanges() {
    MediaLibraryEvents.changes.onStart { emit(Unit) }.conflate().collect {
      if (preferences.autoScanOnLaunch.get()) scanAllFolders(automatic = true)
    }
  }

  suspend fun scanAllFolders(
    forceRematchUnmatched: Boolean = false,
    automatic: Boolean = false,
  ): LibraryScanState =
    scanMutex.withLock {
      withContext(Dispatchers.IO) {
        if (automatic && lastScanFinished != 0L) {
          delay((3_000L - (SystemClock.elapsedRealtime() - lastScanFinished)).coerceAtLeast(0L))
        }
        val folders = libraryDao.getFolders().filter { it.enabled }
        if (folders.isEmpty()) {
          return@withContext LibraryScanState(statusMessage = "No source folders").also { _scanState.value = it }
        }
        _scanState.value = LibraryScanState(isScanning = true, statusMessage = "Checking source folders…")
        var matched = 0
        val failed = mutableListOf<String>()
        try {
          val existing = libraryDao.getAllMedia().groupBy { DocumentKey.from(it.documentUri.toUri()) }
          val discovered = linkedMapOf<DocumentKey, Pair<LibraryFolderEntity, LocalDocument>>()
          val successful = mutableSetOf<Long>()
          val exclusions = preferences.excludedFolders.get()
          val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()

          for (folder in folders) {
            currentCoroutineContext().ensureActive()
            val uri = folder.treeUri.toUri()
            val files = try {
              check(uri in grants) { "Folder permission was revoked" }
              resolver.readVideos(uri, exclusions)
            } catch (e: CancellationException) {
              throw e
            } catch (_: Exception) {
              failed.add(folder.displayName)
              if (folder.isAvailable) libraryDao.updateFolder(folder.copy(isAvailable = false))
              continue
            }
            successful.add(folder.id)
            for ((key, file) in files) {
              if (key !in discovered || existing[key]?.any { it.documentUri == file.uri && it.available } == true) {
                discovered[key] = folder to file
              }
            }
            if (!folder.isAvailable || folder.mediaCount != files.size || folder.lastScannedAt == 0L) {
              libraryDao.updateFolder(folder.copy(isAvailable = true, lastScannedAt = System.currentTimeMillis(), mediaCount = files.size))
            }
          }

          val seriesCache = mutableMapOf<String, Int?>()
          val canMatch = preferences.autoMatchWithTmdb.get() && tmdbClient.hasApiKey() && !preferences.offlineModeOnly.get()
          for ((index, entry) in discovered.entries.withIndex()) {
            currentCoroutineContext().ensureActive()
            val (key, source) = entry
            val (folder, file) = source
            val candidates = existing[key].orEmpty()
            val previous = candidates.firstOrNull { it.documentUri == file.uri }
              ?: candidates.firstOrNull { it.available } ?: candidates.firstOrNull()
            val metadata = candidates.firstOrNull { it.matchedManually } ?: previous
            val path = key.takeIf { it.authority == "com.android.externalstorage.documents" }
              ?.id?.substringAfter(':')?.substringBeforeLast('/', "")
              ?: listOf(folder.displayName, file.relativePath).filter(String::isNotBlank).joinToString("/")
            val parsed = MediaFilenameParser.parse(file.name, path)
            var item = (metadata ?: LibraryMediaEntity(
              folderId = folder.id,
              documentUri = file.uri,
              fileName = file.name,
              relativePath = file.relativePath,
              parsedTitle = parsed.title,
              title = parsed.title,
            )).copy(
              id = previous?.id ?: 0,
              folderId = folder.id,
              documentUri = file.uri,
              fileName = file.name,
              relativePath = file.relativePath,
              fileSize = file.size,
              lastModified = file.modified,
              available = true,
              addedAt = previous?.addedAt ?: System.currentTimeMillis(),
            )
            if (metadata?.tmdbId == null && metadata?.matchedManually != true) {
              item = item.copy(
                mediaKind = parsed.mediaKind.name,
                parsedTitle = parsed.title,
                parsedYear = parsed.year,
                seasonNumber = parsed.season,
                episodeNumber = parsed.episode,
                title = parsed.title,
              )
              if (canMatch && (previous == null || forceRematchUnmatched || previous.fileSize != file.size ||
                  previous.lastModified != file.modified || previous.fileName != file.name)) {
                item = enrichWithTmdb(item, seriesCache)
                if (item.tmdbId != null) matched++
              }
            }
            if (item != previous) libraryDao.upsertMedia(item.copy(updatedAt = System.currentTimeMillis()))
            candidates.filter { it.available && it.id != previous?.id }.forEach { libraryDao.setMediaAvailable(it.id, false) }
            if (index % 50 == 49) _scanState.value = _scanState.value.copy(scannedCount = index + 1)
          }

          for ((key, entries) in existing) {
            if (key !in discovered) {
              entries.filter { it.available && it.folderId in successful }
                .forEach { libraryDao.setMediaAvailable(it.id, false) }
            }
          }
          lastScanFinished = SystemClock.elapsedRealtime()
          _scanState.value = LibraryScanState(
            statusMessage = "Indexed ${discovered.size} videos",
            scannedCount = discovered.size,
            matchedCount = matched,
            lastError = failed.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Couldn’t read "),
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w("FrameLibrary", "Could not refresh the library", e)
          _scanState.value = LibraryScanState(lastError = "Couldn’t refresh the library")
        } finally {
          if (_scanState.value.isScanning) _scanState.value = _scanState.value.copy(isScanning = false)
        }
        _scanState.value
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

  suspend fun markWatched(media: LibraryMediaEntity) {
    val key = mediaKeyFor(media)
    val record = watchHistoryDao.getProgress(key) ?: WatchProgressEntity(
      mediaKey = key,
      documentUri = media.documentUri,
      tmdbId = media.tmdbId,
      seriesTmdbId = media.seriesTmdbId,
      mediaKind = media.mediaKind,
      title = media.title,
      subtitle = media.releaseDate?.take(4).orEmpty(),
      posterPath = media.posterPath,
      backdropPath = media.backdropPath,
      seasonNumber = media.seasonNumber,
      episodeNumber = media.episodeNumber,
    )
    watchHistoryDao.upsertProgress(record.copy(watched = true, positionMs = 0, lastWatchedAt = System.currentTimeMillis()))
  }

  /**
   * Launches playback directly in the preserved mpvRx PlayerActivity, passing media title,
   * URI, and optional next-episode queue, and records initial play activity.
   */
  suspend fun launchPlayback(
    activityContext: Context,
    media: LibraryMediaEntity,
    episodeQueue: List<LibraryMediaEntity> = emptyList(),
  ) {
    val mediaKey = mediaKeyFor(media)
    val existingProgress = watchHistoryDao.getProgress(mediaKey)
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

      if (seriesId == null) return item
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
          ?: return item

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

  companion object {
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
