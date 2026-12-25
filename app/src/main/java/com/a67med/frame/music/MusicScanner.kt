/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.gyrolet.mpvrx.utils.device.runAtLowThreadPriority
import app.gyrolet.mpvrx.utils.storage.FileTypeUtils
import com.a67med.frame.core.searchKey
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.library.DocumentKey
import com.a67med.frame.library.LocalDocument
import com.a67med.frame.library.readDocuments
import com.a67med.frame.library.readableFolders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReferenceArray

/** What a check of the music folders found. */
internal class MusicScan(
  /** To remember, including the songs of folders that could not be read this time. */
  val index: MusicIndex,
  /** The songs that can be played now. */
  val songs: List<MusicSong>,
  /** The folders that could not be read, and why. */
  val unreadable: Map<String, FolderAccess>,
)

/** A file as its folder lists it, before its tags are read. */
internal class FoundSong(
  val document: LocalDocument,
  val folder: String,
  val folderPath: String,
  val folderName: String,
  /** An image in the same folder that shows the cover. */
  val coverUri: String?,
)

/**
 * Reads the folders the user chose for music, and nothing else. Only new and changed files are
 * opened; everything else is known from the [MusicIndex].
 */
internal class MusicScanner(
  private val context: Context,
) {
  private val resolver get() = context.contentResolver

  /**
   * [onProgress] gets the number of files read and to read. [onPart] gets the songs known so far while
   * new ones are read, and the last time when the check is stopped halfway, so nothing is read again.
   */
  suspend fun scan(
    folders: Set<String>,
    before: MusicIndex,
    now: Long,
    onProgress: (read: Int, total: Int) -> Unit,
    onPart: (MusicScan) -> Unit,
  ): MusicScan =
    withContext(Dispatchers.IO) {
      val granted = resolver.readableFolders()
      val unreadable = HashMap<String, FolderAccess>()
      val known = before.songs.associateBy { it.path }
      val found = LinkedHashMap<DocumentKey, FoundSong>()
      // Longer addresses last: a folder inside another chosen one adds nothing new.
      for (folder in folders.sortedBy { it.length }) {
        ensureActive()
        val tree = Uri.parse(folder)
        if (tree !in granted) {
          unreadable[folder] = FolderAccess.PERMISSION_LOST
          continue
        }
        try {
          val files = resolver.readDocuments(tree, emptySet()) { name, mimeType -> isMusicFile(name, mimeType) || coverRank(name) != null }
          for ((key, song) in foundSongs(folder, files)) {
            val other = found[key]
            // A song keeps the address that playlists already know.
            if (other == null || (song.document.uri in known && other.document.uri !in known)) found[key] = song
          }
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: SecurityException) {
          unreadable[folder] = FolderAccess.PERMISSION_LOST
        } catch (_: Exception) {
          unreadable[folder] = FolderAccess.UNREACHABLE
        }
      }

      val files = found.values.toList()
      val songs = AtomicReferenceArray<MusicSong>(files.size)
      val unread = ArrayList<Int>()
      files.forEachIndexed { place, file ->
        val song = known[file.document.uri]
        if (song != null && song.size == file.document.size && song.modifiedAt == file.document.modified) {
          songs.set(place, song.movedTo(file))
        } else {
          unread += place
        }
      }
      val kept = before.songs.filter { it.sourceTreeUri in unreadable }

      fun result(isComplete: Boolean): MusicScan {
        // A changed file keeps showing what it said before until it is read.
        val ready = files.indices.mapNotNull { place -> songs[place] ?: known[files[place].document.uri] }
        val read = if (isComplete) folders - unreadable.keys else emptySet()
        return MusicScan(MusicIndex(ready + kept, before.readFolders.intersect(folders) + read), ready, unreadable)
      }

      if (unread.isNotEmpty()) {
        onProgress(0, unread.size)
        val done = AtomicInteger()
        val next = AtomicInteger()
        var lastPart = System.nanoTime()
        try {
          coroutineScope {
            repeat(minOf(READERS, unread.size)) {
              launch {
                while (true) {
                  ensureActive()
                  val place = unread.getOrNull(next.getAndIncrement()) ?: break
                  val file = files[place]
                  songs.set(place, runAtLowThreadPriority { readSong(file, addedAt(file, known, before, now)) })
                  onProgress(done.incrementAndGet(), unread.size)
                  if (System.nanoTime() - lastPart > PART_INTERVAL_NS) {
                    lastPart = System.nanoTime()
                    onPart(result(isComplete = false))
                  }
                }
              }
            }
          }
        } catch (cancelled: CancellationException) {
          onPart(result(isComplete = false))
          throw cancelled
        }
      }
      result(isComplete = true)
    }

  /** The files of a folder, each with the cover image that lies beside it. */
  private fun foundSongs(
    folder: String,
    files: Map<DocumentKey, LocalDocument>,
  ): Map<DocumentKey, FoundSong> {
    val covers = HashMap<String, Pair<Int, String>>()
    for (file in files.values) {
      val rank = coverRank(file.name) ?: continue
      val best = covers[file.relativePath]
      if (best == null || rank < best.first) covers[file.relativePath] = rank to file.uri
    }
    val root = MusicFolders.name(folder)
    return files
      .filterValues { isMusicFile(it.name, it.mimeType) }
      .mapValues { (_, file) ->
        val path = file.relativePath
        val name = path.substringAfterLast('/').ifEmpty { root }
        // “CD 2” uses the cover of the album it is in.
        val cover = covers[path] ?: covers[path.substringBeforeLast('/', "")].takeIf { path.isNotEmpty() && DISC_FOLDER.matches(name) }
        FoundSong(
          document = file,
          folder = folder,
          folderPath = if (path.isEmpty()) root else "$root/$path",
          folderName = name,
          coverUri = cover?.second,
        )
      }
  }

  private fun readSong(
    file: FoundSong,
    addedAt: Long,
  ): MusicSong {
    val document = file.document
    val retriever = MediaMetadataRetriever()
    try {
      val readable = runCatching { retriever.setDataSource(context, Uri.parse(document.uri)) }.isSuccess

      fun tag(key: Int): String? = if (readable) runCatching { retriever.extractMetadata(key) }.getOrNull() else null
      val albumArtist = cleanTag(tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST))
      val year = yearTag(tag(MediaMetadataRetriever.METADATA_KEY_YEAR))
      // In an MP4 file this is when the file was made, elsewhere it is the release date.
      val date = if (year == 0 && !document.isMp4) yearTag(tag(MediaMetadataRetriever.METADATA_KEY_DATE)) else 0
      return songOf(
        file = file,
        title = cleanTag(tag(MediaMetadataRetriever.METADATA_KEY_TITLE)),
        artist = cleanTag(tag(MediaMetadataRetriever.METADATA_KEY_ARTIST)).ifEmpty { albumArtist },
        track = numberTag(tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),
        disc = numberTag(tag(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)),
        addedAt = addedAt,
      ).copy(
        album = cleanTag(tag(MediaMetadataRetriever.METADATA_KEY_ALBUM)),
        albumArtist = albumArtist,
        genre = genreTag(tag(MediaMetadataRetriever.METADATA_KEY_GENRE)),
        year = if (year > 0) year else date,
        isCompilation = tag(MediaMetadataRetriever.METADATA_KEY_COMPILATION)?.trim() in COMPILATION_TAGS,
        durationMs = tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
        hasPicture = readable && runCatching { retriever.embeddedPicture != null }.getOrDefault(false),
      )
    } finally {
      runCatching { retriever.release() }
    }
  }

  private companion object {
    const val READERS = 3
    const val PART_INTERVAL_NS = 2_000_000_000L
    val COMPILATION_TAGS = setOf("1", "true", "yes")
  }
}

private val LocalDocument.isMp4: Boolean
  get() = mimeType.contains("mp4") || name.substringAfterLast('.').lowercase(Locale.ROOT) in setOf("m4a", "m4b", "mp4", "aac")

private fun isMusicFile(
  name: String,
  mimeType: String,
): Boolean =
  mimeType.startsWith("audio/", ignoreCase = true) && !mimeType.endsWith("mpegurl", ignoreCase = true) ||
    name.substringAfterLast('.', "").lowercase(Locale.ROOT) in FileTypeUtils.AUDIO_EXTENSIONS

/** A song with what its tags say, completed from the file name where they say nothing. */
internal fun songOf(
  file: FoundSong,
  title: String,
  artist: String,
  track: Int,
  disc: Int,
  addedAt: Long,
): MusicSong {
  val document = file.document
  val fromName = songNameOf(document.name)
  val isTagged = title.isNotEmpty() || artist.isNotEmpty()
  return MusicSong(
    id = stableMusicId(document.uri),
    title =
      when {
        title.isNotEmpty() -> title
        // “Artist - Title.mp3” with an artist tag still names the artist twice.
        isTagged && fromName.artist.isNotEmpty() && searchKey(fromName.artist) != searchKey(artist) -> "${fromName.artist} - ${fromName.title}"
        else -> fromName.title
      },
    path = document.uri,
    artist = if (isTagged) artist else fromName.artist,
    track = if (track > 0) track else fromName.track,
    disc = if (disc > 0) disc else fromName.disc,
    size = document.size,
    addedAt = addedAt,
    modifiedAt = document.modified,
    mimeType = document.mimeType,
    fileName = document.name,
    folderName = file.folderName,
    folderPath = file.folderPath,
    sourceTreeUri = file.folder,
    artworkUri = file.coverUri,
  )
}

/** An unchanged file, whose folder or cover may have another name now. */
internal fun MusicSong.movedTo(file: FoundSong): MusicSong =
  if (sourceTreeUri == file.folder && folderPath == file.folderPath && artworkUri == file.coverUri) {
    this
  } else {
    copy(sourceTreeUri = file.folder, folderPath = file.folderPath, folderName = file.folderName, artworkUri = file.coverUri)
  }

/**
 * When a file came into the library. For the first look at a folder that is the age of the file,
 * because everything in it was there before. An edited file keeps its date.
 */
internal fun addedAt(
  file: FoundSong,
  known: Map<String, MusicSong>,
  before: MusicIndex,
  now: Long,
): Long =
  known[file.document.uri]?.addedAt
    ?: if (file.folder in before.readFolders) now else file.document.modified.takeIf { it > 0L } ?: now
