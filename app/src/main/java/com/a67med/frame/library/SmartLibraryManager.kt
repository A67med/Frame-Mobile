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
import android.widget.Toast
import app.gyrolet.mpvrx.domain.playbackstate.repository.PlaybackStateRepository
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.ui.player.PlaybackIdentity
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.ui.player.PreparedPlaybackLaunchStore
import app.gyrolet.mpvrx.utils.media.MediaLibraryEvents
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCastMember
import com.a67med.frame.core.TmdbSeasonDetail
import com.a67med.frame.core.TmdbTvDetail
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
  private val nativeHistory: PlaybackStateRepository,
  private val playerPreferences: PlayerPreferences,
  private val sync: FramePlaybackSync,
) {
  private val resumeMutex = Mutex()
  private var lastResumeLaunch = -2_000L
  private val deletingIdsLock = Any()
  private val deletingMediaIds = HashSet<Long>()
  private val deletionExecutor = MovieDeletionExecutor(context)
  private val accessibilityChange = MutableStateFlow(0L)
  private val scanMutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }

  private val _scanState = MutableStateFlow(LibraryScanState())
  val scanState: StateFlow<LibraryScanState> = _scanState.asStateFlow()


  private var lastScanFinished = 0L
  private val resolver get() = context.contentResolver
  private val readGrant = Intent.FLAG_GRANT_READ_URI_PERMISSION
  private val readWriteGrant = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

  private fun takeBestPersistableFolderGrant(treeUri: Uri) {
    val persistedWrite =
      runCatching {
        resolver.takePersistableUriPermission(treeUri, readWriteGrant)
        true
      }.getOrDefault(false)
    if (!persistedWrite) {
      resolver.takePersistableUriPermission(treeUri, readGrant)
    }
  }

  suspend fun addSelectedFolder(treeUri: Uri): Result<LibraryFolderEntity> =
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        runCatching {
          val key = requireNotNull(DocumentKey.from(treeUri))
          takeBestPersistableFolderGrant(treeUri)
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

  suspend fun upgradeFolderWritePermission(
    expectedTreeUri: Uri?,
    grantedTreeUri: Uri,
  ): Result<Boolean> =
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        runCatching {
          val grantedKey = requireNotNull(DocumentKey.from(grantedTreeUri))
          val expectedKey = expectedTreeUri?.let(DocumentKey::from)
          if (expectedKey != null && grantedKey != expectedKey && !expectedKey.isIn(grantedKey)) {
            return@runCatching false
          }
          takeBestPersistableFolderGrant(grantedTreeUri)
          val hasWrite = resolver.persistedUriPermissions.any { it.uri == grantedTreeUri && it.isWritePermission }
          if (hasWrite) {
            val existing = libraryDao.getFolders().firstOrNull { DocumentKey.from(it.treeUri.toUri()) == grantedKey }
            if (existing != null && existing.treeUri != grantedTreeUri.toString()) {
              libraryDao.updateFolder(existing.copy(treeUri = grantedTreeUri.toString()))
            }
          }
          hasWrite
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
      accessibilityChange.value++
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

          val seriesCache = TvScanCache()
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
              hidden = candidates.any { it.hidden },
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
            if (item != previous) {
              val updated = item.copy(updatedAt = System.currentTimeMillis())
              if (previous != null && previous.documentUri != updated.documentUri) {
                libraryDao.replaceMediaUri(updated, previous.documentUri)
              } else {
                libraryDao.upsertMedia(updated)
              }
            }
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
          com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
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
            val enriched = enrichWithTmdb(item.copy(matchedManually = false), TvScanCache())
            libraryDao.updateMedia(enriched)
            enriched
          }
        }
    }
  }

  private suspend fun progressFor(media: LibraryMediaEntity): WatchProgressEntity? =
    watchHistoryDao.getProgressByDocumentUri(media.documentUri) ?: watchHistoryDao.getProgress(mediaKeyFor(media))

  suspend fun markWatched(media: LibraryMediaEntity) {
    val record = progressFor(media) ?: media.watchRecord()
    setWatched(record, true)
  }

  suspend fun setWatched(record: WatchProgressEntity, watched: Boolean) = sync.setWatched(record, watched)

  suspend fun hideMovie(mediaId: Long): Boolean =
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        val media = libraryDao.getMediaById(mediaId) ?: return@withLock false
        if (media.mediaKind == LocalMediaKind.EPISODE.name || media.hidden) return@withLock false
        libraryDao.setMediaHidden(mediaId, hidden = true)
        accessibilityChange.value++
        com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
        true
      }
    }

  suspend fun unhideMovie(mediaId: Long): Boolean =
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        val media = libraryDao.getMediaById(mediaId) ?: return@withLock false
        if (!media.hidden) return@withLock false
        libraryDao.setMediaHidden(mediaId, hidden = false)
        accessibilityChange.value++
        com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
        true
      }
    }

  suspend fun deleteMovieFromDevice(mediaId: Long): DeleteMovieResult {
    val acquired = synchronized(deletingIdsLock) { deletingMediaIds.add(mediaId) }
    if (!acquired) return DeleteMovieResult.Failed("Deletion is already in progress")
    return try {
      withContext(Dispatchers.IO) {
        scanMutex.withLock {
          val media = libraryDao.getMediaById(mediaId)
            ?: return@withLock DeleteMovieResult.Failed("Movie is no longer in your library")
          val folder = libraryDao.getFolders().firstOrNull { it.id == media.folderId }
          val result = deletionExecutor.deleteSingleMovie(media, folder)
          if (result is DeleteMovieResult.Deleted) {
            finalizeDeletedMovieLocked(media, folder)
          }
          result
        }
      }
    } finally {
      synchronized(deletingIdsLock) { deletingMediaIds.remove(mediaId) }
    }
  }

  /**
   * Called only after an OS-confirmed deletion (e.g. MediaStore.createDeleteRequest returned RESULT_OK).
   * Verifies the physical file is actually gone before removing the movie from Library.
   */
  suspend fun completeAuthorizedMovieDeletion(mediaId: Long): DeleteMovieResult {
    val acquired = synchronized(deletingIdsLock) { deletingMediaIds.add(mediaId) }
    if (!acquired) return DeleteMovieResult.Failed("Deletion is already in progress")
    return try {
      withContext(Dispatchers.IO) {
        scanMutex.withLock {
          val media = libraryDao.getMediaById(mediaId)
            ?: return@withLock DeleteMovieResult.Failed("Movie is no longer in your library")
          if (!deletionExecutor.isFileGone(media.documentUri)) {
            return@withLock DeleteMovieResult.Failed("Movie file was not deleted from storage")
          }
          val folder = libraryDao.getFolders().firstOrNull { it.id == media.folderId }
          finalizeDeletedMovieLocked(media, folder)
          DeleteMovieResult.Deleted
        }
      }
    } finally {
      synchronized(deletingIdsLock) { deletingMediaIds.remove(mediaId) }
    }
  }

  private suspend fun finalizeDeletedMovieLocked(
    media: LibraryMediaEntity,
    folder: LibraryFolderEntity?,
  ) {
    // Remove ONLY the library index row; preserve historical watch records in frame_watch_progress.
    libraryDao.deleteMediaById(media.id)
    if (folder != null) {
      val remaining = libraryDao.countAvailableInFolder(folder.id)
      if (folder.mediaCount != remaining) {
        libraryDao.updateFolder(folder.copy(mediaCount = remaining))
      }
    }
    accessibilityChange.value++
    com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
  }

  fun observeContinueWatching() = combine(
    watchHistoryDao.observeContinueWatching(),
    libraryDao.observeAvailableMedia(),
    libraryDao.observeHiddenDocumentUris(),
    accessibilityChange,
  ) { history, media, hiddenUris, _ ->
    ContinueWatchingEligibility
      .resolveCandidates(
        history = history,
        media = media,
        hiddenUris = hiddenUris.toSet(),
        limit = 25,
        moviesOnly = false,
        canRead = ::canRead,
      ).map { it.progress }
  }.flowOn(Dispatchers.IO)

  fun observeResumableMovies() = combine(
    watchHistoryDao.observeContinueWatching(),
    libraryDao.observeAvailableMedia(),
    libraryDao.observeHiddenDocumentUris(),
    accessibilityChange,
  ) { history, media, hiddenUris, _ ->
    ContinueWatchingEligibility.resolveCandidates(
      history = history,
      media = media,
      hiddenUris = hiddenUris.toSet(),
      limit = 25,
      moviesOnly = true,
      canRead = ::canRead,
    )
  }.flowOn(Dispatchers.IO)

  suspend fun resumeMovie(
    activityContext: Context,
    candidate: ResumableCandidate,
  ): Boolean {
    if (!resumeMutex.tryLock()) return false
    try {
      if (SystemClock.elapsedRealtime() - lastResumeLaunch < 1_000) return false
      if (launchRecord(activityContext, candidate.progress, unfinishedOnly = true)) {
        lastResumeLaunch = SystemClock.elapsedRealtime()
        return true
      }
      accessibilityChange.value++
      Toast.makeText(activityContext, "This movie is no longer accessible", Toast.LENGTH_SHORT).show()
      return false
    } finally {
      resumeMutex.unlock()
    }
  }

  suspend fun quickResume(activityContext: Context): Boolean {
    if (!resumeMutex.tryLock()) return false
    try {
      if (SystemClock.elapsedRealtime() - lastResumeLaunch < 1_000) return false
      val candidates = observeContinueWatching().first()
      for (record in candidates) {
        if (launchRecord(activityContext, record, unfinishedOnly = true)) {
          lastResumeLaunch = SystemClock.elapsedRealtime()
          return true
        }
      }
      accessibilityChange.value++
      Toast.makeText(activityContext, "No accessible unfinished videos", Toast.LENGTH_SHORT).show()
      return false
    } finally {
      resumeMutex.unlock()
    }
  }

  private fun canRead(uri: String): Boolean {
    val parsed = uri.toUri()
    return when (parsed.scheme) {
      "content" -> runCatching { resolver.openAssetFileDescriptor(parsed, "r")?.use { true } == true }.getOrDefault(false)
      "file" -> parsed.path?.let { java.io.File(it).canRead() } == true
      else -> false
    }
  }

  suspend fun canPlayIndexed(uri: String): Boolean =
    withContext(Dispatchers.IO) { libraryDao.isIndexedAndAvailable(uri) && canRead(uri) }

  suspend fun launchHistory(activityContext: Context, record: WatchProgressEntity) {
    if (!launchRecord(activityContext, record)) {
      accessibilityChange.value++
      Toast.makeText(activityContext, "This video is no longer accessible", Toast.LENGTH_SHORT).show()
    }
  }

  private suspend fun launchRecord(context: Context, record: WatchProgressEntity, unfinishedOnly: Boolean = false): Boolean {
    val fresh = watchHistoryDao.getProgress(record.mediaKey) ?: return false
    if (unfinishedOnly && !ContinueWatchingEligibility.isUnfinished(fresh)) return false
    val available = libraryDao.getAvailableMedia()
    val local = available.firstOrNull { it.documentUri == fresh.documentUri }
      ?: available.firstOrNull { mediaKeyFor(it) == fresh.mediaKey }
    val position = fresh.positionMs.takeIf { !fresh.watched && it >= ContinueWatchingEligibility.MIN_RESUME_POSITION_MS }
    if (local != null) return launchPlayback(context, local, position, reportMissing = false)
    val hiddenUris = libraryDao.getHiddenDocumentUris().toSet()
    if (fresh.documentUri in hiddenUris) return false
    if (!fresh.mediaKey.startsWith("direct:") || !withContext(Dispatchers.IO) { canRead(fresh.documentUri) }) return false
    launchDirectUri(context, fresh.documentUri.toUri(), fresh.title, position)
    return true
  }

  suspend fun launchPlayback(activityContext: Context, media: LibraryMediaEntity, resumeMs: Long? = null, reportMissing: Boolean = true): Boolean {
    if (!canPlayIndexed(media.documentUri)) {
      if (reportMissing) Toast.makeText(activityContext, "This video is no longer accessible", Toast.LENGTH_SHORT).show()
      return false
    }
    val lineup = withContext(Dispatchers.IO) {
      if (media.mediaKind != LocalMediaKind.EPISODE.name) return@withContext listOf(media)
      val episodes = localShowGroups(libraryDao.getAvailableMedia()).values.firstOrNull { entries -> entries.any { it.id == media.id } }.orEmpty()
      val series = media.seriesTmdbId?.let { libraryDao.getSeries(it) }
      val lengths = runCatching { json.decodeFromString<Map<Int, Int>>(series?.seasonEpisodeCountsJson ?: "{}") }.getOrDefault(emptyMap())
      buildList {
        var next: LibraryMediaEntity? = media
        while (next != null) {
          add(next)
          next = nextLocalEpisode(next, episodes, lengths)
        }
      }
    }
    val items = lineup.map { entry ->
      PlaybackItem.fromUri(
        uri = entry.documentUri,
        title = entry.episodeCode()?.let { "${entry.title} — $it" } ?: entry.title,
        mimeType = "video/*",
      ).copy(frameLibrary = true)
    }
    val initialPosition = resumeMs ?:
      if (playerPreferences.savePositionOnQuit.get() &&
        nativeHistory.getVideoDataByTitle(PlaybackIdentity.forUri(media.documentUri)) == null
      ) {
        progressFor(media)?.takeIf { !it.watched && it.positionMs >= 10_000L }?.positionMs
      } else {
        null
      }

    val token = PreparedPlaybackLaunchStore.stage(items, currentIndex = 0)
    val intent =
      Intent(activityContext, PlayerActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        setDataAndType(media.documentUri.toUri(), "video/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra("title", items.first().title)
        putExtra("internal_launch", true)
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_QUEUE, true)
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_TOKEN, token)
        initialPosition?.let { putExtra("position", it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }
        putExtra("introdb_title", media.title)
        putExtra("introdb_media_type", if (media.mediaKind == LocalMediaKind.EPISODE.name) "tv" else "movie")
        (media.seriesTmdbId ?: media.tmdbId)?.let {
          putExtra("frame_tmdb_id", it)
          putExtra("introdb_tmdb_id", it)
        }
        media.imdbId?.let {
          putExtra("frame_imdb_id", it)
          putExtra("introdb_imdb_id", it)
        }
        media.seasonNumber?.let {
          putExtra("frame_season", it)
          putExtra("introdb_season", it)
        }
        media.episodeNumber?.let {
          putExtra("frame_episode", it)
          putExtra("introdb_episode", it)
        }
      }
    activityContext.startActivity(intent)
    return true
  }

  private fun LibraryMediaEntity.episodeCode(): String? =
    if (seasonNumber != null && episodeNumber != null) {
      "S%02dE%02d%s".format(seasonNumber, episodeNumber, episodeTitle?.let { " · $it" }.orEmpty())
    } else {
      null
    }

  /**
   * Launches a direct video URI or direct video stream URL in PlayerActivity.
   */
  fun launchDirectUri(
    activityContext: Context,
    uri: Uri,
    title: String? = null,
    positionMs: Long? = null,
  ) {
    val intent =
      Intent(activityContext, PlayerActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        setDataAndType(uri, "video/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        positionMs?.let { putExtra("position", it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }
        if (!title.isNullOrBlank()) putExtra("title", title)
      }
    activityContext.startActivity(intent)
  }

  fun launchPickedVideo(activityContext: Context, uri: Uri) {
    runCatching { resolver.takePersistableUriPermission(uri, readGrant) }
    launchDirectUri(activityContext, uri)
  }

  private class TvScanCache {
    val ids = mutableMapOf<String, Int?>()
    val shows = mutableMapOf<Int, TmdbTvDetail?>()
    val seasons = mutableMapOf<Pair<Int, Int>, TmdbSeasonDetail?>()
  }

  private suspend fun enrichWithTmdb(
    item: LibraryMediaEntity,
    seriesCache: TvScanCache,
  ): LibraryMediaEntity {
    val kind = runCatching { LocalMediaKind.valueOf(item.mediaKind) }.getOrDefault(LocalMediaKind.MOVIE)
    return if (kind == LocalMediaKind.EPISODE) {
      val cacheKey = "${item.parsedTitle.lowercase()}|${item.parsedYear ?: ""}"
      val seriesId =
        if (cacheKey in seriesCache.ids) {
          seriesCache.ids[cacheKey]
        } else {
          val match =
            tmdbClient.searchTv(item.parsedTitle, item.parsedYear).getOrNull()?.results?.firstOrNull()
              ?: tmdbClient.searchTv(item.parsedTitle, null).getOrNull()?.results?.firstOrNull()
          val id = match?.id
          seriesCache.ids[cacheKey] = id
          id
        }

      if (seriesId == null) return item
      if (seriesId !in seriesCache.shows) {
        seriesCache.shows[seriesId] = tmdbClient.getTvDetails(seriesId).getOrNull()?.also { upsertSeriesRecord(it) }
      }
      val series = seriesCache.shows[seriesId] ?: return item

      val sNum = item.seasonNumber ?: 1
      val eNum = item.episodeNumber ?: 1
      val seasonKey = seriesId to sNum
      if (seasonKey !in seriesCache.seasons) {
        seriesCache.seasons[seasonKey] = tmdbClient.getTvSeason(seriesId, sNum).getOrNull()
      }
      val season = seriesCache.seasons[seasonKey]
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
        seasonEpisodeCountsJson = json.encodeToString(
          series.seasons.filter { it.episodeCount > 0 }.associate { it.seasonNumber to it.episodeCount },
        ),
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

internal fun playableHistory(
  history: List<WatchProgressEntity>,
  media: List<LibraryMediaEntity>,
  canRead: (String) -> Boolean,
): List<WatchProgressEntity> =
  ContinueWatchingEligibility
    .resolveCandidates(
      history = history,
      media = media,
      limit = 25,
      moviesOnly = false,
      canRead = canRead,
    ).map { it.progress }
