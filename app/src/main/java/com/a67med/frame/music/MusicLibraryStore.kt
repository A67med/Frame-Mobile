/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import androidx.compose.runtime.Immutable
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.utils.history.RecentlyPlayedOps
import app.gyrolet.mpvrx.utils.logging.Log
import app.gyrolet.mpvrx.utils.media.MediaLibraryEvents
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.library.DocumentKey
import com.a67med.frame.library.dropFolderAccess
import com.a67med.frame.library.keepFolderAccess
import com.a67med.frame.library.readableFolders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileNotFoundException

@Immutable
data class MusicScanState(
  val isScanning: Boolean = false,
  /** Files read so far. */
  val read: Int = 0,
  /** New and changed files. 0 while the folders are still being listed. */
  val total: Int = 0,
  val wasStopped: Boolean = false,
  /** Whether the folders were looked through since Frame started. Until then, no songs only means not yet. */
  val hasLooked: Boolean = false,
) {
  val progress: Float? get() = if (isScanning && total > 0) read.toFloat() / total else null
}

/** A folder the user chose for music. */
@Immutable
data class MusicSource(
  val uri: String,
  val name: String,
  val location: String,
  val songCount: Int,
  val access: FolderAccess,
)

data class MusicDeletion(
  val deleted: List<MusicSong>,
  val failed: List<MusicSong>,
  /** Android lets Frame read these files but not delete them, until the folder is chosen again. */
  val needsAccess: Boolean,
)

/**
 * The one state of the music library for every screen. It is read from disk the first time something
 * needs it, checked against the folders in the background, and completed with what was found online.
 */
class MusicLibraryStore(
  private val context: Context,
  private val audioPreferences: AudioPreferences,
  browserPreferences: BrowserPreferences,
  private val framePreferences: FramePreferences,
  private val libraryDao: LibraryDao,
  private val musicBrainz: MusicBrainzClient,
  private val coverArt: CoverArtArchiveRepository,
  private val playlists: PlaylistRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val scanner = MusicScanner(context)
  private val indexFile = File(context.noBackupFilesDir, "music_index_v2.bin")
  private val scanMutex = Mutex()

  /** What is known about the files, with those of folders that cannot be read at the moment. */
  @Volatile private var index = MusicIndex.Empty

  /** The files that can be played. Null until the index was read. */
  private val songs = MutableStateFlow<List<MusicSong>?>(null)
  private val unreadable = MutableStateFlow<Map<String, FolderAccess>>(emptyMap())

  /** Counts up when something new was found online. */
  private val foundOnline = MutableStateFlow(0)
  private val _scan = MutableStateFlow(MusicScanState())
  private var scanJob: Job? = null
  private var isStopping = false
  private var lastScan = 0L
  private var lastSave = 0L

  val scan: StateFlow<MusicScanState> = _scan.asStateFlow()

  private val opening =
    scope.async(Dispatchers.IO, CoroutineStart.LAZY) {
      index = MusicIndex.readFrom(indexFile)
      val granted = context.contentResolver.readableFolders()
      val (readable, others) = index.songs.partition { Uri.parse(it.sourceTreeUri) in granted }
      unreadable.value = others.mapTo(hashSetOf()) { it.sourceTreeUri }.associateWith { FolderAccess.PERMISSION_LOST }
      songs.value = readable
      // The first time, and after an update from a version that kept no list, everything has to be read.
      if (index.songs.isEmpty() && audioPreferences.musicSourceFolders.get().isNotEmpty()) rescan()
    }

  /** Null until the library was read, which starts when the first screen or search asks for it. */
  val library: StateFlow<MusicLibrary?> =
    combine(
      songs.onStart { opening.start() }.filterNotNull(),
      audioPreferences.musicSourceFolders.changes().distinctUntilChanged(),
      browserPreferences.minimumAudioDurationSeconds.changes().distinctUntilChanged(),
      combine(audioPreferences.musicMetadataEnrichment.changes(), audioPreferences.musicCoverArtArchive.changes(), ::Pair).distinctUntilChanged(),
      foundOnline,
    ) { files, folders, minimumSeconds, (withDetails, withArtwork), _ ->
      { MusicLibrary.of(completed(files.filter { it.sourceTreeUri in folders }, withDetails, withArtwork), minimumSeconds) }
    }.conflate()
      .map { build -> build() }
      .stateIn(scope, SharingStarted.Lazily, null)

  val sources: Flow<List<MusicSource>> =
    combine(audioPreferences.musicSourceFolders.changes(), library.filterNotNull(), unreadable) { folders, library, unreadable ->
      val counts = library.files.groupingBy { it.sourceTreeUri }.eachCount()
      MusicFolders
        .clean(folders)
        .map { uri ->
          MusicSource(uri, MusicFolders.name(uri), MusicFolders.location(uri), counts[uri] ?: 0, unreadable[uri] ?: FolderAccess.AVAILABLE)
        }.sortedBy { it.name.lowercase() }
    }

  init {
    scope.launch {
      audioPreferences.musicSourceFolders.changes().distinctUntilChanged().drop(1).collect { if (opening.isCompleted) rescan() }
    }
    scope.launch {
      @OptIn(FlowPreview::class)
      MediaLibraryEvents.changes.debounce(EVENT_PAUSE_MS).collect { if (opening.isCompleted && !_scan.value.isScanning) rescan() }
    }
  }

  /** The library as soon as it is known. Checks the folders if that was not done for a while. */
  suspend fun current(): MusicLibrary {
    opening.await()
    return library.filterNotNull().first()
  }

  /**
   * Keeps the library up to date for as long as a music screen is shown: looks at the folders now and
   * then, and asks for missing details online. Leaving the screen stops the lookups.
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  suspend fun keepFresh() {
    opening.await()
    val isDue = lastScan == 0L || SystemClock.elapsedRealtime() - lastScan > SCAN_INTERVAL_MS
    if (isDue && !_scan.value.isScanning) rescan()
    combine(
      _scan.map { it.isScanning }.distinctUntilChanged(),
      audioPreferences.musicMetadataEnrichment.changes(),
      audioPreferences.musicCoverArtArchive.changes(),
    ) { isScanning, withDetails, withArtwork -> Triple(isScanning, withDetails, withArtwork) }
      .distinctUntilChanged()
      .collectLatest { (isScanning, withDetails, withArtwork) ->
        if (isScanning || !withDetails) return@collectLatest
        while (!findDetails(withArtwork)) delay(LOOKUP_RETRY_MS)
      }
  }

  /** Looks for new, changed and removed files. A check that is under way starts over with the current folders. */
  @Synchronized
  fun rescan() {
    val previous = scanJob
    isStopping = false
    previous?.cancel()
    scanJob = scope.launch { scanMutex.withLock { readFolders() } }
  }

  /** Looks for changes and returns when that is done. */
  suspend fun refresh() {
    rescan()
    scanJob?.join()
  }

  /** What was read so far stays and is not read again. */
  @Synchronized
  fun stopScan() {
    isStopping = true
    scanJob?.cancel()
  }

  private suspend fun readFolders() {
    opening.await()
    _scan.value = MusicScanState(isScanning = true)
    try {
      val folders = MusicFolders.clean(audioPreferences.musicSourceFolders.get())
      val result =
        scanner.scan(
          folders = folders,
          before = index,
          now = System.currentTimeMillis(),
          onProgress = { read, total -> _scan.update { if (read >= it.read || total != it.total) it.copy(read = read, total = total) else it } },
          onPart = { part -> take(part, isLast = false) },
        )
      take(result, isLast = true)
      lastScan = SystemClock.elapsedRealtime()
      // The list for the screens is made after this. Without waiting they would say for a moment that there are no songs.
      if (result.songs.isNotEmpty()) withTimeoutOrNull(LIST_WAIT_MS) { library.first { it?.isEmpty == false } }
      _scan.value = MusicScanState(hasLooked = true)
      if (result.index.songs.isNotEmpty()) playlists.relinkAudioItems(SongFinder(result.index.songs)::newPathOf)
    } catch (cancelled: CancellationException) {
      _scan.value = MusicScanState(wasStopped = isStopping, hasLooked = isStopping)
      throw cancelled
    } catch (error: Exception) {
      Log.w(TAG, "Could not check the music folders", error)
      _scan.value = MusicScanState(hasLooked = true)
    }
  }

  /** Parts come from several readers at once. */
  @Synchronized
  private fun take(
    result: MusicScan,
    isLast: Boolean,
  ) {
    val isUnchanged = result.index.songs == index.songs && result.index.readFolders == index.readFolders
    index = result.index
    songs.value = result.songs
    unreadable.value = result.unreadable
    val now = SystemClock.elapsedRealtime()
    if (isUnchanged || (!isLast && now - lastSave < SAVE_INTERVAL_MS)) return
    lastSave = now
    save()
  }

  private fun save() {
    runCatching { index.writeTo(indexFile) }
      .onSuccess { OLD_CACHES.forEach { File(context.noBackupFilesDir, it).delete() } }
      .onFailure { Log.w(TAG, "Could not save the music index", it) }
  }

  private fun completed(
    files: List<MusicSong>,
    withDetails: Boolean,
    withArtwork: Boolean,
  ): List<MusicSong> {
    if (!withDetails) return files
    val completed = HashMap<Long, MusicSong>()
    for (missing in MissingDetails.of(files, withArtwork)) {
      val found = missing.about.run { musicBrainz.getCached(title, artist, album.ifBlank { null }, durationMs) } ?: continue
      val artwork = if (withArtwork) coverArt.cachedArtworkUriForMbids(found.releaseMbid, found.releaseGroupMbid)?.toString() else null
      missing.completed(found, artwork).forEach { completed[it.id] = it }
    }
    return if (completed.isEmpty()) files else files.map { completed[it.id] ?: it }
  }

  /** How much room the details and covers take that were found online. */
  fun detailsSize(): Long = musicBrainz.cacheSizeBytes()

  fun coversSize(): Long = coverArt.cacheSizeBytes()

  /** What is forgotten is looked up again the next time Music is opened. */
  suspend fun forgetDetails() {
    musicBrainz.clearCache()
    foundOnline.update { it + 1 }
  }

  suspend fun forgetCovers() {
    coverArt.clearCache()
    foundOnline.update { it + 1 }
  }

  /** Returns false when the service cannot be reached, so that the rest is worth another try. */
  private suspend fun findDetails(withArtwork: Boolean): Boolean {
    if (framePreferences.offlineModeOnly.get()) return true
    var failures = 0
    var news = 0
    try {
      for (missing in MissingDetails.of(songs.value.orEmpty(), withArtwork)) {
        val song = missing.about
        val wasKnown = musicBrainz.getCached(song.title, song.artist, song.album.ifBlank { null }, song.durationMs) != null
        when (val answer = musicBrainz.lookup(song.title, song.artist, song.album.ifBlank { null }, song.durationMs)) {
          MusicLookup.Unavailable -> if (++failures == MAX_FAILURES) return false
          MusicLookup.Unknown -> failures = 0
          is MusicLookup.Found -> {
            failures = 0
            val details = answer.details
            val needsArtwork = withArtwork && missing.songs.any { !it.hasArtwork }
            val hadArtwork = coverArt.cachedArtworkUriForMbids(details.releaseMbid, details.releaseGroupMbid) != null
            val gotArtwork =
              needsArtwork && !hadArtwork &&
                coverArt.resolveArtworkFile(
                  title = song.title,
                  artist = song.artist,
                  releaseMbid = details.releaseMbid,
                  releaseGroupMbid = details.releaseGroupMbid,
                ) != null
            if (!wasKnown || gotArtwork) news++
          }
        }
        // Showing every single answer would rebuild the library again and again.
        if (news >= NEWS_AT_ONCE) {
          news = 0
          foundOnline.update { it + 1 }
        }
      }
      return true
    } finally {
      if (news > 0) foundOnline.update { it + 1 }
    }
  }

  /** Adds a folder, or gives Frame access again to one it lost. */
  fun addFolder(tree: Uri): Result<Unit> =
    runCatching {
      context.contentResolver.keepFolderAccess(tree)
      val folders = audioPreferences.musicSourceFolders.get()
      val key = DocumentKey.from(tree)
      val same = folders.filter { it != tree.toString() && DocumentKey.from(Uri.parse(it)) == key }
      val updated = folders - same.toSet() + tree.toString()
      if (updated == folders) rescan() else audioPreferences.musicSourceFolders.set(updated)
      if (!opening.isCompleted) rescan()
    }

  /** Leaves the files alone, and the access too while the video library or an exclusion uses the same folder. */
  suspend fun removeFolder(uri: String) {
    audioPreferences.musicSourceFolders.set(audioPreferences.musicSourceFolders.get() - uri)
    val isUsedForVideos = libraryDao.getFolders().any { it.enabled && it.treeUri == uri }
    if (!isUsedForVideos && uri !in framePreferences.excludedFolders.get()) {
      context.contentResolver.dropFolderAccess(Uri.parse(uri))
    }
  }

  /** Lets Frame delete files in the folder of [song]. False when the user chose another folder than that. */
  fun allowDeleting(
    tree: Uri,
    song: MusicSong,
  ): Boolean {
    val chosen = DocumentKey.from(tree) ?: return false
    val wanted = DocumentKey.from(Uri.parse(song.sourceTreeUri))
    if (chosen != wanted) return false
    return addFolder(tree).isSuccess && context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
  }

  /** Deletes the files of these songs from the device, and takes them out of the playlists. */
  suspend fun delete(unwanted: Collection<MusicSong>): MusicDeletion =
    withContext(Dispatchers.IO) {
      val gone = HashSet<String>()
      var needsAccess = false
      for (song in unwanted) {
        val isGone =
          try {
            DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(song.path))
          } catch (_: FileNotFoundException) {
            true
          } catch (_: SecurityException) {
            needsAccess = true
            false
          } catch (error: Exception) {
            Log.w(TAG, "Could not delete a song", error)
            false
          }
        if (isGone) {
          gone += song.path
          RecentlyPlayedOps.onVideoDeleted(song.path)
        }
      }
      if (gone.isNotEmpty()) {
        forget(gone)
        playlists.removeAudioItems(gone)
      }
      val (deleted, failed) = unwanted.partition { it.path in gone }
      MusicDeletion(deleted, failed, needsAccess)
    }

  @Synchronized
  private fun forget(paths: Set<String>) {
    index = MusicIndex(index.songs.filterNot { it.path in paths }, index.readFolders)
    songs.update { files -> files?.filterNot { it.path in paths } }
    save()
  }

  private companion object {
    const val TAG = "FrameMusic"
    const val SCAN_INTERVAL_MS = 10 * 60_000L
    const val SAVE_INTERVAL_MS = 15_000L
    const val EVENT_PAUSE_MS = 2_000L
    const val LOOKUP_RETRY_MS = 5 * 60_000L
    const val MAX_FAILURES = 3
    const val NEWS_AT_ONCE = 5
    const val LIST_WAIT_MS = 3_000L

    /** Tag caches of versions before 1.2.0. */
    val OLD_CACHES = listOf("music_saf_tags_v1.bin", "music_album_tags.bin")
  }
}
