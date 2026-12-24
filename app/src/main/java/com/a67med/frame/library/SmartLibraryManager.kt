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
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.ui.player.PlaybackIdentity
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.ui.player.PreparedPlaybackLaunchStore
import app.gyrolet.mpvrx.utils.media.MediaLibraryEvents
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCastMember
import com.a67med.frame.core.TmdbMovieDetail
import com.a67med.frame.core.TmdbSeasonDetail
import com.a67med.frame.core.TmdbTvDetail
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicInteger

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
  /** Files found so far. 0 while folders are still being listed. */
  val totalCount: Int = 0,
  val wasStopped: Boolean = false,
) {
  /** Null until every folder is listed, because the amount of work is not known before that. */
  val progress: Float?
    get() = if (isScanning && totalCount > 0) (scannedCount.toFloat() / totalCount).coerceIn(0f, 1f) else null
}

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
  private val collections: CinemaCollectionRepository,
  private val store: FrameLibraryStore,
  private val audioPreferences: AudioPreferences,
) {
  /** Scans belong to the app, not to the screen that asked for one, so leaving a screen keeps them going. */
  private val scanScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val sharingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val resumeMutex = Mutex()
  private var lastResumeLaunch = -2_000L
  private val deletingIdsLock = Any()
  private val deletingMediaIds = HashSet<Long>()
  private val deletionExecutor = MovieDeletionExecutor(context)
  private val accessibilityChange = MutableStateFlow(0L)
  private val scanExecutionMutex = Mutex()
  private val scanMutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }

  private val _scanState = MutableStateFlow(LibraryScanState())
  val scanState: StateFlow<LibraryScanState> = _scanState.asStateFlow()

  /** Continue Watching for every screen. Null until the library and its files were checked. */
  val continueWatching: StateFlow<List<ContinueItem>?> by lazy {
    observeContinueWatching().stateIn(sharingScope, SharingStarted.WhileSubscribed(15_000), null)
  }

  private val matchMisses = java.util.concurrent.ConcurrentHashMap<ScanQuery, Long>()
  private var lastScanFinished = 0L
  private val resolver get() = context.contentResolver
  private val readGrant = Intent.FLAG_GRANT_READ_URI_PERMISSION

  suspend fun addSelectedFolder(treeUri: Uri): Result<LibraryFolderEntity> =
    withContext(Dispatchers.IO) {
      scanMutex.withLock {
        runCatching {
          val key = requireNotNull(DocumentKey.from(treeUri))
          resolver.keepFolderAccess(treeUri)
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
          resolver.keepFolderAccess(grantedTreeUri)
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
        // Music may read the same folder, and an exclusion needs it to recognise its subfolders.
        val otherUses = preferences.excludedFolders.get() + audioPreferences.musicSourceFolders.get()
        if (target.treeUri !in otherUses) resolver.dropFolderAccess(target.treeUri.toUri())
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
    val now = SystemClock.elapsedRealtime()
    val shouldRunResumeCheck = lastScanFinished == 0L || (now - lastScanFinished) >= FOREGROUND_RESUME_COOLDOWN_MS
    if (shouldRunResumeCheck) {
      accessibilityChange.value++
      if (preferences.autoScanOnLaunch.get()) scanAllFolders(automatic = true)
    }
    MediaLibraryEvents.changes.conflate().collect {
      accessibilityChange.value++
      if (preferences.autoScanOnLaunch.get()) scanAllFolders(automatic = true)
    }
  }

  /** Scans and waits for the result. A scan the user stops returns normally with what it had done. */
  suspend fun scanAllFolders(
    forceRematchUnmatched: Boolean = false,
    automatic: Boolean = false,
  ): LibraryScanState =
    try {
      startScan(forceRematchUnmatched, automatic).await()
    } catch (e: CancellationException) {
      currentCoroutineContext().ensureActive()
      _scanState.value
    }

  /** Starts a scan of every enabled folder, or only of [folderIds]. Scans run one after another. */
  fun startScan(
    forceRematchUnmatched: Boolean = false,
    automatic: Boolean = false,
    folderIds: Set<Long>? = null,
  ): Deferred<LibraryScanState> = scanScope.async { runScan(forceRematchUnmatched, automatic, folderIds) }

  /**
   * Stops the running scan and any that wait. Every finished batch is already saved, so the next
   * scan skips those files, and nothing is marked missing by a scan that did not finish.
   */
  fun stopScan() {
    scanScope.coroutineContext.cancelChildren()
  }

  private suspend fun runScan(
    forceRematchUnmatched: Boolean,
    automatic: Boolean,
    folderIds: Set<Long>?,
  ): LibraryScanState =
    withContext(Dispatchers.IO) {
      if (automatic && lastScanFinished != 0L) {
        val remainingCooldown = (3_000L - (SystemClock.elapsedRealtime() - lastScanFinished)).coerceAtLeast(0L)
        if (remainingCooldown > 0L) delay(remainingCooldown)
      }
      scanExecutionMutex.withLock {
        val enabledFolders = scanMutex.withLock { libraryDao.getFolders().filter { it.enabled } }
        val folders = if (folderIds == null) enabledFolders else enabledFolders.filter { it.id in folderIds }
        if (folders.isEmpty()) {
          com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
          return@withLock LibraryScanState(statusMessage = "No source folders").also { _scanState.value = it }
        }
        _scanState.value = LibraryScanState(isScanning = true, statusMessage = "Looking through your folders")
        var matched = 0
        val failed = mutableListOf<String>()
        try {
          val existing =
            scanMutex.withLock {
              libraryDao.getAllMedia().groupBy { DocumentKey.from(it.documentUri.toUri()) }
            }
          val index = ScanIndex(existing, enabledFolders.mapTo(hashSetOf()) { it.id })
          val discovered = index.discovered
          val exclusions = preferences.excludedFolders.get()
          val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()

          // Slow storage answers slowly, not with a busy processor, so a few folders are read at once.
          val listers = Semaphore(FOLDERS_LISTED_AT_ONCE)
          val listed = AtomicInteger()
          val listings =
            coroutineScope {
              folders.map { folder ->
                async {
                  listers.withPermit {
                    listFolder(folder, grants, exclusions).also {
                      _scanState.value =
                        LibraryScanState(true, "Checked ${listed.incrementAndGet()} of ${folders.size} folders")
                    }
                  }
                }
              }.awaitAll()
            }
          for ((folder, listing) in folders.zip(listings)) {
            when (listing) {
              is FolderListing.Failed -> {
                failed.add(folder.displayName)
                if (folder.isAvailable || folder.accessState != listing.access.name) {
                  scanMutex.withLock {
                    libraryDao.getFolders().firstOrNull { it.id == folder.id }?.let {
                      libraryDao.updateFolder(it.copy(isAvailable = false, accessState = listing.access.name))
                    }
                  }
                }
              }
              is FolderListing.Read -> {
                index.include(folder, listing.files)
                if (!folder.isAvailable || folder.mediaCount != listing.files.size || folder.lastScannedAt == 0L) {
                  scanMutex.withLock {
                    libraryDao.getFolders().firstOrNull { it.id == folder.id }?.let { currentFolder ->
                      libraryDao.updateFolder(
                        currentFolder.copy(
                          isAvailable = true,
                          accessState = FolderAccess.AVAILABLE.name,
                          lastScannedAt = System.currentTimeMillis(),
                          mediaCount = listing.files.size,
                        ),
                      )
                    }
                  }
                }
              }
            }
          }
          if (folderIds != null) {
            // Folders can overlap. A partial scan leaves files alone that another folder already holds.
            val others = enabledFolders.filter { it.isAvailable && it.id !in folderIds }.mapTo(hashSetOf()) { it.id }
            discovered.keys.removeAll { key -> existing[key]?.any { it.available && it.folderId in others } == true }
          }

          val renamed = index.renames().let { it + index.moves(it) }
          val retained = renamed.values.mapTo(hashSetOf()) { it.id }
          val cache = ScanCache()
          val canMatch = preferences.autoMatchWithTmdb.get() && tmdbClient.hasApiKey() && !preferences.offlineModeOnly.get()
          val workers = Semaphore(3)
          val now = SystemClock.elapsedRealtime()
          if (forceRematchUnmatched || matchMisses.size > 4096) matchMisses.clear()
          matchMisses.entries.removeIf { it.value <= now }
          var processed = 0
          for (batch in discovered.entries.asSequence().chunked(24)) {
            val changes = coroutineScope {
              batch.map { entry ->
                async {
                  val (key, source) = entry
                  val (folder, file) = source
                  val candidates = existing[key] ?: listOfNotNull(renamed[key])
                  val (previous, local) = prepareScanItem(key, folder, file, candidates)
                  var item = local
                  if (canMatch && item.tmdbId == null && !item.matchedManually && !item.hidden) {
                    item = workers.withPermit { enrichWithTmdb(item, cache) }
                  }
                  Triple(previous, item, candidates)
                }
              }.awaitAll()
            }
            scanMutex.withLock {
              for ((previous, item, candidates) in changes) {
                currentCoroutineContext().ensureActive()
                val live = previous?.let { libraryDao.getMediaById(it.id) }
                if (previous != null && live == null) {
                  // Row was explicitly deleted by the user while this scan batch was in flight.
                  continue
                }
                val mergedItem =
                  if (live != null) {
                    if (live.matchedManually && !previous.matchedManually) {
                      live.copy(
                        documentUri = item.documentUri,
                        fileName = item.fileName,
                        relativePath = item.relativePath,
                        fileSize = item.fileSize,
                        lastModified = item.lastModified,
                        available = item.available,
                        missingSince = item.missingSince,
                      )
                    } else {
                      item.keepUserChoicesFrom(live)
                    }
                  } else {
                    item
                  }
                if (mergedItem.tmdbId != null) matched++
                val baseline = live ?: previous
                if (mergedItem != baseline) {
                  val updated = mergedItem.copy(updatedAt = System.currentTimeMillis())
                  if (baseline != null && baseline.documentUri != updated.documentUri) {
                    sync.moveMedia(updated, baseline.documentUri)
                  } else {
                    libraryDao.upsertMedia(updated)
                  }
                }
                candidates.filter { it.available && it.id != previous?.id }
                  .forEach { libraryDao.setMediaAvailable(it.id, false) }
              }
            }
            processed += changes.size
            _scanState.value =
              LibraryScanState(
                isScanning = true,
                statusMessage = "$processed of ${countOf(discovered.size, "video")}",
                scannedCount = processed,
                matchedCount = matched,
                totalCount = discovered.size,
              )
          }

          scanMutex.withLock {
            index.missing().filterNot { it.id in retained }.map { it.id }.chunked(500).forEach {
              libraryDao.markMissing(it)
            }
          }
          lastScanFinished = SystemClock.elapsedRealtime()
          if (folderIds == null && index.successful.isNotEmpty()) {
            preferences.libraryLastScanAt.set(System.currentTimeMillis())
          }
          _scanState.value = LibraryScanState(
            statusMessage = if (index.successful.isEmpty()) "No readable source folders" else "Indexed ${discovered.size} videos",
            scannedCount = discovered.size,
            matchedCount = matched,
            lastError = failed.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Couldn’t read "),
            totalCount = discovered.size,
          )
          com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
          syncCollections()
        } catch (e: CancellationException) {
          _scanState.value =
            _scanState.value.copy(isScanning = false, statusMessage = "Scan stopped", wasStopped = true)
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

  private sealed interface FolderListing {
    class Read(val files: Map<DocumentKey, LocalDocument>) : FolderListing

    class Failed(val access: FolderAccess) : FolderListing
  }

  private suspend fun listFolder(
    folder: LibraryFolderEntity,
    grants: Set<Uri>,
    exclusions: Set<String>,
  ): FolderListing {
    val uri = folder.treeUri.toUri()
    if (uri !in grants) return FolderListing.Failed(FolderAccess.PERMISSION_LOST)
    return try {
      FolderListing.Read(resolver.readVideos(uri, exclusions))
    } catch (e: CancellationException) {
      throw e
    } catch (_: SecurityException) {
      FolderListing.Failed(FolderAccess.PERMISSION_LOST)
    } catch (_: Exception) {
      FolderListing.Failed(FolderAccess.UNREACHABLE)
    }
  }

  /** Looks up franchises after a scan. It has its own job, so a slow network never holds up the library. */
  private fun syncCollections() {
    scanScope.launch { collections.sync() }
  }

  /**
   * Drops records of files that are gone. Watch history is kept, and the files themselves were
   * already missing, so nothing on the device changes.
   */
  suspend fun forgetMissing(mediaIds: Collection<Long>) {
    withContext(Dispatchers.IO) {
      scanMutex.withLock { mediaIds.toList().chunked(500).forEach { libraryDao.forgetMissing(it) } }
    }
    com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
  }

  /** Remembers which copy of a title to play when several files hold it. */
  suspend fun setPreferredVersion(
    preferredId: Long,
    versionIds: List<Long>,
  ) {
    withContext(Dispatchers.IO) {
      scanMutex.withLock { libraryDao.setPreferredVersion(preferredId, versionIds) }
    }
    com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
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
      scanMutex.withLock {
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
                  popularity = detail.popularity,
                  genresCsv = detail.genres.joinToString(", ") { it.name },
                  castJson = encodeCast(detail.credits?.cast.orEmpty()),
                  seasonNumber = null,
                  episodeNumber = null,
                  episodeTitle = null,
                  matchedManually = true,
                  updatedAt = System.currentTimeMillis(),
                  preferredVersion = current.preferredVersion && current.tmdbId == detail.id,
                ).withCollection(detail)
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
                  popularity = series.popularity,
                  genresCsv = series.genres.joinToString(", ") { it.name },
                  castJson = encodeCast(series.credits?.cast.orEmpty()),
                  seasonNumber = sNum,
                  episodeNumber = eNum,
                  matchedManually = true,
                  updatedAt = System.currentTimeMillis(),
                  preferredVersion = false,
                ).withoutCollection()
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
                  releaseDate = null,
                  runtimeMinutes = null,
                  voteAverage = 0.0,
                  popularity = 0.0,
                  imdbRating = null,
                  genresCsv = "",
                  castJson = "[]",
                  seasonNumber = null,
                  episodeNumber = null,
                  episodeTitle = null,
                  matchedManually = true,
                  updatedAt = System.currentTimeMillis(),
                  preferredVersion = false,
                ).withoutCollection()
              }
            }
          libraryDao.updateMedia(updated)
          com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
          if (updated.collectionTmdbId != null) syncCollections()
          updated
        }.onFailure { if (it is CancellationException) throw it }
      }
    }

  /**
   * Matches every given episode file to one show, each to the episode its name says. Returns how many
   * could be matched; the others keep what they had.
   */
  suspend fun matchEpisodes(
    episodes: List<LibraryMediaEntity>,
    seriesTmdbId: Int,
    onProgress: (Int) -> Unit = {},
  ): Int {
    var matched = 0
    episodes.forEachIndexed { index, episode ->
      if (episode.seasonNumber != null && episode.episodeNumber != null) {
        if (manualMatchMedia(episode.id, LocalMediaKind.EPISODE, seriesTmdbId, episode.seasonNumber, episode.episodeNumber).isSuccess) matched++
      }
      onProgress(index + 1)
    }
    return matched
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
          scanMutex.withLock {
            runCatching {
              val current = requireNotNull(libraryDao.getMediaById(mediaId))
              if (current.matchedManually || current.tmdbId != null) return@runCatching current
              matchMisses.remove(current.scanQuery())
              val enriched = enrichWithTmdb(current, ScanCache())
              libraryDao.updateMedia(enriched)
              com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
              enriched
            }.onFailure { if (it is CancellationException) throw it }
          }
        }
    }
  }

  private suspend fun progressFor(media: LibraryMediaEntity): WatchProgressEntity? =
    watchHistoryDao.getProgressByDocumentUri(media.documentUri) ?: watchHistoryDao.getProgress(mediaKeyFor(media))

  /** Marks whole titles, whichever of their files was played, in the order given. */
  suspend fun setWatched(
    titles: List<LibraryMediaEntity>,
    watched: Boolean,
  ) {
    withContext(Dispatchers.IO) {
      val library = store.current()
      for (title in titles) {
        for (file in library.versions.of(title)) {
          val record = progressFor(file)
          if (watched && record?.watched != true && (record != null || file.id == title.id)) {
            sync.setWatched(record ?: file.watchRecord(), true)
          } else if (!watched && record?.watched == true) {
            sync.setWatched(record, false)
          }
        }
      }
    }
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
        val key = DocumentKey.from(media.documentUri.toUri())
        val aliases = if (key == null) emptyList() else libraryDao.getHiddenDocumentUris().filter {
          DocumentKey.from(it.toUri()) == key
        }
        libraryDao.unhideAliases(aliases.ifEmpty { listOf(media.documentUri) })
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
    libraryDao.removeIndexedMovie(media.id, folder)
    accessibilityChange.value++
    com.a67med.frame.widget.FrameVideoWidgetUpdater.requestUpdateAll(context)
  }

  fun observeContinueWatching(): Flow<List<ContinueItem>> =
    combine(store.changes, preferences.continueDismissed.changes(), accessibilityChange) { library, dismissed, _ ->
      buildContinueWatching(library, dismissed, canRead = ::canRead)
    }.flowOn(Dispatchers.IO)

  /** Takes an item off Continue Watching until it is played again. Its history stays. */
  fun dismissFromContinueWatching(item: ContinueItem) {
    val kept = preferences.continueDismissed.get().filterNot { it.substringBeforeLast('@') == item.key }
    preferences.continueDismissed.set(kept.takeLast(MAX_DISMISSED - 1).toSet() + item.dismissalToken)
  }

  fun undoDismissal(item: ContinueItem) {
    preferences.continueDismissed.set(preferences.continueDismissed.get() - item.dismissalToken)
  }

  /** Opens [item] where it was left, or a next episode from its start. */
  suspend fun resume(
    activityContext: Context,
    item: ContinueItem,
  ): Boolean {
    if (!resumeMutex.tryLock()) return false
    try {
      if (SystemClock.elapsedRealtime() - lastResumeLaunch < 1_000) return false
      if (launchItem(activityContext, item)) {
        lastResumeLaunch = SystemClock.elapsedRealtime()
        return true
      }
      accessibilityChange.value++
      Toast.makeText(activityContext, "This video is no longer accessible", Toast.LENGTH_SHORT).show()
      return false
    } finally {
      resumeMutex.unlock()
    }
  }

  private suspend fun launchItem(
    context: Context,
    item: ContinueItem,
  ): Boolean =
    if (item.progress != null) {
      launchRecord(context, item.progress, unfinishedOnly = true)
    } else {
      item.media != null && launchPlayback(context, item.media, reportMissing = false)
    }

  suspend fun quickResume(activityContext: Context): Boolean {
    if (!resumeMutex.tryLock()) return false
    try {
      if (SystemClock.elapsedRealtime() - lastResumeLaunch < 1_000) return false
      val candidates = observeContinueWatching().first()
      for (item in candidates) {
        if (launchItem(activityContext, item)) {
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
      val versions = MediaVersions.resolve(libraryDao.getAvailableMedia())
      val main = versions.mainOf(media)
      val episodes = localShowGroups(versions.titles).values.firstOrNull { entries -> entries.any { it.id == main.id } }.orEmpty()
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

  private class ScanCache {
    val ids = ScanMemo<ScanQuery, Int?>()
    val movies = ScanMemo<Int, com.a67med.frame.core.TmdbMovieDetail?>()
    val shows = ScanMemo<Int, TmdbTvDetail?>()
    val seasons = ScanMemo<Pair<Int, Int>, TmdbSeasonDetail?>()
    val pacer = ScanPacer()
  }

  private suspend fun enrichWithTmdb(
    item: LibraryMediaEntity,
    cache: ScanCache,
  ): LibraryMediaEntity {
    val query = item.scanQuery()
    if (query.title.isBlank()) return item
    val id = cache.ids.get(query) {
      if (query in matchMisses.keys) return@get null
      val response = cache.pacer.request {
        if (query.tv) tmdbClient.searchTv(item.parsedTitle, query.year)
        else tmdbClient.searchMovies(item.parsedTitle, query.year)
      }
      val match = response.getOrNull()?.let { query.choose(it.results) }
      if (match == null) {
        val ttl = if (response.isSuccess) 6 * 60 * 60_000L else 60_000L
        matchMisses[query] = SystemClock.elapsedRealtime() + ttl
      }
      match
    } ?: return item
    return if (query.tv) {
      val sNum = item.seasonNumber ?: return item
      val eNum = item.episodeNumber ?: return item
      val series = cache.shows.get(id) {
        cache.pacer.request { tmdbClient.getTvDetails(id) }.getOrNull()?.takeIf { it.id == id }
          ?.also { upsertSeriesRecord(it) }
      } ?: return item
      val season = cache.seasons.get(id to sNum) {
        cache.pacer.request { tmdbClient.getTvSeason(id, sNum) }.getOrNull()
      } ?: return item
      val ep = season.episodes.singleOrNull {
        it.seasonNumber == sNum && it.episodeNumber == eNum && it.id > 0
      } ?: return item

      item.copy(
        mediaKind = LocalMediaKind.EPISODE.name,
        tmdbId = ep.id,
        seriesTmdbId = series.id,
        imdbId = series.externalIds?.imdbId,
        title = series.name.ifBlank { item.parsedTitle },
        episodeTitle = ep.name,
        overview = ep.overview?.takeIf { it.isNotBlank() } ?: series.overview.orEmpty(),
        posterPath = season.posterPath ?: series.posterPath,
        backdropPath = series.backdropPath,
        stillPath = ep.stillPath,
        releaseDate = ep.airDate ?: series.firstAirDate,
        runtimeMinutes = ep.runtime,
        voteAverage = ep.voteAverage?.takeIf { it > 0.0 } ?: series.voteAverage,
        popularity = series.popularity,
        genresCsv = series.genres.joinToString(", ") { it.name },
        castJson = encodeCast(series.credits?.cast.orEmpty()),
        updatedAt = System.currentTimeMillis(),
      )
    } else {
      val detail = cache.movies.get(id) {
        cache.pacer.request { tmdbClient.getMovieDetails(id) }.getOrNull()?.takeIf { it.id == id }
      } ?: return item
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
        popularity = detail.popularity,
        genresCsv = detail.genres.joinToString(", ") { it.name },
        castJson = encodeCast(detail.credits?.cast.orEmpty()),
        updatedAt = System.currentTimeMillis(),
      ).withCollection(detail)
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
        popularity = series.popularity,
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
    private const val FOREGROUND_RESUME_COOLDOWN_MS = 60_000L
    private const val FOLDERS_LISTED_AT_ONCE = 3
    private const val MAX_DISMISSED = 60

    // TMDB describes a work, not a particular copy. Existing history keeps its original
    // key and is resolved by document URI. New records follow the stable Room row.
    fun mediaKeyFor(media: LibraryMediaEntity): String =
      if (media.id > 0) "local:" + media.id else "uri:" + media.documentUri
  }
}

private fun LibraryMediaEntity.withCollection(detail: TmdbMovieDetail): LibraryMediaEntity =
  copy(
    collectionTmdbId = detail.collection?.id,
    collectionName = detail.collection?.name?.takeIf(String::isNotBlank),
    collectionCheckedAt = if (detail.knowsCollection) System.currentTimeMillis() else 0L,
  )

private fun LibraryMediaEntity.withoutCollection(): LibraryMediaEntity =
  copy(collectionTmdbId = null, collectionName = null, collectionCheckedAt = 0L)

/** A scan works on a snapshot, so what changed in the row meanwhile wins over the snapshot. */
internal fun LibraryMediaEntity.keepUserChoicesFrom(live: LibraryMediaEntity): LibraryMediaEntity {
  val kept = copy(hidden = live.hidden, preferredVersion = live.preferredVersion)
  return if (kept.tmdbId == live.tmdbId) {
    kept.copy(
      collectionTmdbId = live.collectionTmdbId,
      collectionName = live.collectionName,
      collectionCheckedAt = live.collectionCheckedAt,
    )
  } else {
    kept
  }
}
