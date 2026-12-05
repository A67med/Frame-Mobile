/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.browser.music

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import app.gyrolet.mpvrx.utils.device.runAtLowThreadPriority
import app.gyrolet.mpvrx.utils.logging.Log
import app.gyrolet.mpvrx.utils.storage.FileTypeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object MusicLibraryScanner {
  private const val TAG = "MusicLibraryScanner"
  private val ALBUM_ART_BASE_URI = Uri.parse("content://media/external/audio/albumart")
  private const val ALBUM_TAG_CACHE_FILE = "music_album_tags.bin"
  private const val ALBUM_TAG_CACHE_VERSION = 1
  private const val SAF_TAG_CACHE_FILE = "music_saf_tags_v1.bin"
  private const val SAF_TAG_CACHE_VERSION = 1
  private const val ALBUM_TAG_SAVE_INTERVAL = 64
  private const val ALBUM_TAG_MAX_STORED_LENGTH = 4096

  private val albumTagCache = ConcurrentHashMap<String, String>()
  private val albumTagCacheLock = Any()
  @Volatile private var albumTagCacheLoaded = false

  private data class SafTagEntry(
    val title: String,
    val artist: String,
    val album: String,
    val hasAlbumTag: Boolean,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
  )

  private val safTagCache = ConcurrentHashMap<String, SafTagEntry>()
  private val safTagCacheLock = Any()
  @Volatile private var safTagCacheLoaded = false

  private data class PendingAlbumTag(
    val songIndex: Int,
    val indexedAlbum: String?,
    val mediaStoreAlbumId: Long,
  )

  /**
   * Scans local audio files from user-selected SAF folders and (optionally) Android MediaStore.
   * Music indexing is completely isolated from Frame's Movie & TV library.
   */
  suspend fun scanSongs(
    context: Context,
    safFolderUris: Set<String> = emptySet(),
    includeMediaStore: Boolean = true,
    onSongsIndexed: (suspend (List<MusicSong>) -> Unit)? = null,
  ): List<MusicSong> =
    withContext(Dispatchers.IO) {
      val safSongs =
        if (safFolderUris.isNotEmpty()) {
          scanSafFolders(context, safFolderUris)
        } else {
          emptyList()
        }

      val mediaStoreSongs =
        if (includeMediaStore) {
          scanMediaStoreSongs(context) { indexed ->
            onSongsIndexed?.invoke(mergeAndDeduplicate(safSongs, indexed))
          }
        } else {
          emptyList()
        }

      mergeAndDeduplicate(safSongs, mediaStoreSongs)
    }

  private fun mergeAndDeduplicate(
    safSongs: List<MusicSong>,
    mediaStoreSongs: List<MusicSong>,
  ): List<MusicSong> {
    if (safSongs.isEmpty()) return mediaStoreSongs
    if (mediaStoreSongs.isEmpty()) return safSongs

    val result = ArrayList<MusicSong>(safSongs.size + mediaStoreSongs.size)
    val seenKeys = HashSet<String>(safSongs.size * 2)
    for (song in safSongs) {
      seenKeys.add(dedupKey(song))
      result.add(song)
    }
    for (song in mediaStoreSongs) {
      if (seenKeys.add(dedupKey(song))) {
        result.add(song)
      }
    }
    return result.sortedBy { it.title.lowercase(Locale.ROOT) }
  }

  private fun dedupKey(song: MusicSong): String {
    val fileName =
      song.path
        .substringAfterLast('/')
        .substringAfterLast("%2F")
        .lowercase(Locale.ROOT)
    val durSec = (song.durationMs / 1000L).coerceAtLeast(0L)
    return if (song.size > 0L) "$fileName|${song.size}|$durSec" else "${song.title.lowercase(Locale.ROOT)}|${song.artist.lowercase(Locale.ROOT)}|$durSec"
  }

  private suspend fun scanSafFolders(
    context: Context,
    folderUris: Set<String>,
  ): List<MusicSong> {
    ensureSafTagCacheLoaded(context)
    val resolver = context.contentResolver
    val songs = mutableListOf<MusicSong>()
    val usedKeys = HashSet<String>()
    var dirtyCount = 0
    var allRootsCompleted = true

    val projection =
      arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED,
      )

    for (rawTree in folderUris) {
      currentCoroutineContext().ensureActive()
      val treeUri = runCatching { Uri.parse(rawTree) }.getOrNull() ?: continue
      val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
      val pending = ArrayDeque<Pair<String, String>>()
      val visited = HashSet<String>()
      pending.add(rootId to "")

      try {
        while (pending.isNotEmpty()) {
          currentCoroutineContext().ensureActive()
          val (dirId, relPath) = pending.removeLast()
          if (!visited.add(dirId)) continue
          val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
          resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
              currentCoroutineContext().ensureActive()
              val docId = cursor.getString(0) ?: continue
              val name = cursor.getString(1) ?: continue
              if (name.startsWith(".")) continue
              val mime = cursor.getString(2).orEmpty()
              val size = cursor.getLong(3)
              val lastModified = cursor.getLong(4)

              if (mime == Document.MIME_TYPE_DIR) {
                pending.add(docId to if (relPath.isEmpty()) name else "$relPath/$name")
              } else if (isSupportedAudioFile(name, mime)) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val cacheKey = "$docUri:$lastModified:$size"
                usedKeys.add(cacheKey)
                val cached = safTagCache[cacheKey]
                val tags =
                  if (cached != null) {
                    cached
                  } else {
                    val extracted =
                      runAtLowThreadPriority {
                        extractSafTags(context, docUri, name)
                      }
                    safTagCache[cacheKey] = extracted
                    if (++dirtyCount >= ALBUM_TAG_SAVE_INTERVAL) {
                      saveSafTagCache(context)
                      dirtyCount = 0
                    }
                    extracted
                  }
                val folderPrefix = if (relPath.isNotEmpty()) "$relPath/" else ""
                val displayPath = "${docUri.toString()}"
                songs.add(
                  MusicSong(
                    id = docUri.toString().hashCode().toLong() and 0x7FFFFFFFL or 0x40000000L,
                    title = tags.title,
                    artist = tags.artist,
                    album = tags.album,
                    albumId = 0L,
                    durationMs = tags.durationMs,
                    path = displayPath,
                    uri = docUri,
                    dateAdded = lastModified / 1000L,
                    trackNumber = tags.trackNumber,
                    year = tags.year,
                    albumArtUri = null,
                    size = size,
                    hasAlbumTag = tags.hasAlbumTag,
                    dateModified = lastModified / 1000L,
                    mimeType = mime.ifBlank { "audio/*" },
                  ),
                )
              }
            }
          } ?: run { allRootsCompleted = false }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        allRootsCompleted = false
        Log.w(TAG, "Error scanning SAF music folder $rawTree: ${error.javaClass.simpleName}")
      }
    }

    if (allRootsCompleted) {
      val hadStale = safTagCache.keys.any { it !in usedKeys }
      if (dirtyCount > 0 || hadStale) {
        safTagCache.keys.retainAll(usedKeys)
        saveSafTagCache(context)
      }
    } else if (dirtyCount > 0) {
      saveSafTagCache(context)
    }

    return songs
  }

  private fun isSupportedAudioFile(
    fileName: String,
    mimeType: String,
  ): Boolean {
    if (mimeType.startsWith("audio/", ignoreCase = true)) return true
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in FileTypeUtils.AUDIO_EXTENSIONS
  }

  private fun extractSafTags(
    context: Context,
    uri: Uri,
    fileName: String,
  ): SafTagEntry {
    val fallbackTitle = fileName.substringBeforeLast('.').ifBlank { fileName }
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val title =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
          ?.trim()
          ?.takeIf { it.isNotBlank() && it != "<unknown>" }
          ?: fallbackTitle
      val artist =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
          ?.trim()
          ?.takeIf { it.isNotBlank() && it != "<unknown>" }
          ?: retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != "<unknown>" }
          ?: "Unknown Artist"
      val album =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
          ?.trim()
          ?.takeIf { it.isNotBlank() && it != "<unknown>" }
      val durationMs =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
          ?.toLongOrNull()
          ?.coerceAtLeast(0L) ?: 0L
      val rawTrack =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
          ?.substringBefore('/')
          ?.trim()
          ?.toIntOrNull() ?: 0
      val rawDisc =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
          ?.substringBefore('/')
          ?.trim()
          ?.toIntOrNull() ?: 0
      val combinedTrack = if (rawDisc > 1 && rawTrack > 0) rawDisc * 1000 + rawTrack else rawTrack
      val year =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
          ?.take(4)
          ?.toIntOrNull() ?: 0
      SafTagEntry(
        title = title,
        artist = artist,
        album = album ?: "Unknown Album",
        hasAlbumTag = album != null,
        durationMs = durationMs,
        trackNumber = combinedTrack,
        year = year,
      )
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      SafTagEntry(
        title = fallbackTitle,
        artist = "Unknown Artist",
        album = "Unknown Album",
        hasAlbumTag = false,
        durationMs = 0L,
        trackNumber = 0,
        year = 0,
      )
    } finally {
      runCatching { retriever.release() }
    }
  }

  private suspend fun scanMediaStoreSongs(
    context: Context,
    onSongsIndexed: (suspend (List<MusicSong>) -> Unit)? = null,
  ): List<MusicSong> {
    val songs = mutableListOf<MusicSong>()
    val pendingAlbumTags = mutableListOf<PendingAlbumTag>()
    ensureAlbumTagCacheLoaded(context)
    val usedAlbumTagKeys = HashSet<String>()
    var libraryQueryCompleted = false
    val projection =
      arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATA,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.DATE_MODIFIED,
        MediaStore.Audio.Media.TRACK,
        MediaStore.Audio.Media.YEAR,
        MediaStore.Audio.Media.SIZE,
        MediaStore.Audio.Media.MIME_TYPE,
      ).let { columns ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          columns + MediaStore.MediaColumns.RELATIVE_PATH
        } else {
          columns
        }
      }

    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 1000"
    val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

    try {
      context.contentResolver
        .query(
          MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
          projection,
          selection,
          null,
          sortOrder,
        )?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
          val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
          val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
          val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
          val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
          val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
          val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
          val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
          val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
          val relativePathCol =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
              -1
            }
          val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
          val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
          val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
          val mimeTypeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

          while (cursor.moveToNext()) {
            currentCoroutineContext().ensureActive()
            val id = cursor.getLong(idCol)
            val path = cursor.getString(dataCol)
            val size = cursor.getLong(sizeCol)
            val duration = cursor.getLong(durationCol)
            val dateModified = cursor.getLong(dateModifiedCol)

            val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            val effectivePath = path ?: contentUri.toString()
            val file = path?.let { File(it) }
            if (size <= 0L && duration <= 0L) {
              val fileExists = runCatching { file?.exists() == true }.getOrDefault(false)
              if (!fileExists) continue
            }

            val title =
              cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: (file?.nameWithoutExtension ?: id.toString())
            val artist =
              cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
            val indexedAlbum = cursor.getString(albumCol)?.trim()?.takeIf { it.isNotBlank() && it != "<unknown>" }
            val folderName =
              file?.parentFile?.name ?: relativePathCol.takeIf { it >= 0 }?.let { column ->
                cursor.getString(column)?.let { File(it).name }
              }
            val needsAlbumVerification =
              indexedAlbum == null || folderName == null || indexedAlbum.equals(folderName, ignoreCase = true)
            val cachedAlbumTag =
              if (needsAlbumVerification) {
                val albumTagKey = albumTagCacheKey(contentUri, indexedAlbum, dateModified, size)
                usedAlbumTagKeys.add(albumTagKey)
                albumTagCache[albumTagKey]
              } else {
                null
              }
            val album = if (needsAlbumVerification) cachedAlbumTag?.takeIf(String::isNotBlank) else indexedAlbum
            val mediaStoreAlbumId = cursor.getLong(albumIdCol)
            val albumId = if (album?.equals(indexedAlbum, ignoreCase = true) == true) mediaStoreAlbumId else 0L
            val dateAdded = cursor.getLong(dateAddedCol)
            val track = cursor.getInt(trackCol)
            val year = cursor.getInt(yearCol)

            if (needsAlbumVerification && cachedAlbumTag == null) {
              pendingAlbumTags.add(PendingAlbumTag(songs.size, indexedAlbum, mediaStoreAlbumId))
            }

            val albumArtUri =
              if (mediaStoreAlbumId > 0) ContentUris.withAppendedId(ALBUM_ART_BASE_URI, mediaStoreAlbumId) else null

            songs.add(
              MusicSong(
                id = id,
                title = title,
                artist = artist,
                album = album ?: "Unknown Album",
                albumId = albumId,
                durationMs = duration,
                path = effectivePath,
                uri = contentUri,
                dateAdded = dateAdded,
                trackNumber = track,
                year = year,
                albumArtUri = albumArtUri,
                size = size,
                hasAlbumTag = album != null,
                dateModified = dateModified,
                mimeType = mimeTypeCol.takeIf { it >= 0 }?.let(cursor::getString),
              ),
            )
          }
          libraryQueryCompleted = true
        }
    } catch (e: CancellationException) {
      throw e
    } catch (e: SecurityException) {
      Log.d(TAG, "Audio storage permission not granted for MediaStore scan")
    } catch (e: Exception) {
      Log.e(TAG, "Error scanning songs from MediaStore", e)
    }

    if (pendingAlbumTags.isNotEmpty()) {
      currentCoroutineContext().ensureActive()
      onSongsIndexed?.invoke(songs.toList())
      var probedSinceSave = 0
      for (pending in pendingAlbumTags) {
        currentCoroutineContext().ensureActive()
        val song = songs[pending.songIndex]
        val album =
          runAtLowThreadPriority {
            resolveAlbumTag(context, song.uri, pending.indexedAlbum, song.dateModified, song.size)
          }
        songs[pending.songIndex] =
          song.copy(
            album = album ?: "Unknown Album",
            albumId =
              if (album?.equals(pending.indexedAlbum, ignoreCase = true) == true) {
                pending.mediaStoreAlbumId
              } else {
                0L
              },
            hasAlbumTag = album != null,
          )
        if (++probedSinceSave >= ALBUM_TAG_SAVE_INTERVAL) {
          saveAlbumTagCache(context)
          probedSinceSave = 0
        }
      }
    }

    if (libraryQueryCompleted) {
      val hasStaleEntries = albumTagCache.keys.any { it !in usedAlbumTagKeys }
      if (pendingAlbumTags.isNotEmpty() || hasStaleEntries) {
        albumTagCache.keys.retainAll(usedAlbumTagKeys)
        saveAlbumTagCache(context)
      }
    } else if (pendingAlbumTags.isNotEmpty()) {
      saveAlbumTagCache(context)
    }

    return songs
  }

  private fun ensureAlbumTagCacheLoaded(context: Context) {
    if (albumTagCacheLoaded) return
    synchronized(albumTagCacheLock) {
      if (albumTagCacheLoaded) return
      runCatching {
        val file = File(context.applicationContext.noBackupFilesDir, ALBUM_TAG_CACHE_FILE)
        if (file.isFile) {
          DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            if (input.readInt() == ALBUM_TAG_CACHE_VERSION) {
              repeat(input.readInt()) {
                val key = input.readUTF()
                val album = input.readUTF()
                albumTagCache.putIfAbsent(key, album)
              }
            }
          }
        }
      }.onFailure { error -> Log.w(TAG, "Ignoring unreadable album tag cache", error) }
      albumTagCacheLoaded = true
    }
  }

  private fun saveAlbumTagCache(context: Context) {
    synchronized(albumTagCacheLock) {
      runCatching {
        val entries =
          albumTagCache.entries
            .map { it.key to it.value }
            .filter { (key, album) ->
              key.length <= ALBUM_TAG_MAX_STORED_LENGTH &&
                album.length <= ALBUM_TAG_MAX_STORED_LENGTH
            }
        val directory = context.applicationContext.noBackupFilesDir
        val target = File(directory, ALBUM_TAG_CACHE_FILE)
        val temporary = File(directory, "$ALBUM_TAG_CACHE_FILE.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { output ->
          output.writeInt(ALBUM_TAG_CACHE_VERSION)
          output.writeInt(entries.size)
          entries.forEach { (key, album) ->
            output.writeUTF(key)
            output.writeUTF(album)
          }
        }
        if (!temporary.renameTo(target)) {
          target.delete()
          check(temporary.renameTo(target)) { "Could not replace $target" }
        }
      }.onFailure { error -> Log.w(TAG, "Could not persist album tag cache", error) }
    }
  }

  private fun ensureSafTagCacheLoaded(context: Context) {
    if (safTagCacheLoaded) return
    synchronized(safTagCacheLock) {
      if (safTagCacheLoaded) return
      runCatching {
        val file = File(context.applicationContext.noBackupFilesDir, SAF_TAG_CACHE_FILE)
        if (file.isFile) {
          DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            if (input.readInt() == SAF_TAG_CACHE_VERSION) {
              repeat(input.readInt()) {
                val key = input.readUTF()
                val title = input.readUTF()
                val artist = input.readUTF()
                val album = input.readUTF()
                val hasAlbum = input.readBoolean()
                val durationMs = input.readLong()
                val track = input.readInt()
                val year = input.readInt()
                safTagCache.putIfAbsent(key, SafTagEntry(title, artist, album, hasAlbum, durationMs, track, year))
              }
            }
          }
        }
      }.onFailure { Log.w(TAG, "Ignoring unreadable SAF music tag cache", it) }
      safTagCacheLoaded = true
    }
  }

  private fun saveSafTagCache(context: Context) {
    synchronized(safTagCacheLock) {
      runCatching {
        val entries =
          safTagCache.entries
            .filter { (k, v) ->
              k.length <= ALBUM_TAG_MAX_STORED_LENGTH &&
                v.title.length <= ALBUM_TAG_MAX_STORED_LENGTH &&
                v.artist.length <= ALBUM_TAG_MAX_STORED_LENGTH &&
                v.album.length <= ALBUM_TAG_MAX_STORED_LENGTH
            }
        val dir = context.applicationContext.noBackupFilesDir
        val target = File(dir, SAF_TAG_CACHE_FILE)
        val tmp = File(dir, "$SAF_TAG_CACHE_FILE.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { output ->
          output.writeInt(SAF_TAG_CACHE_VERSION)
          output.writeInt(entries.size)
          entries.forEach { (k, v) ->
            output.writeUTF(k)
            output.writeUTF(v.title)
            output.writeUTF(v.artist)
            output.writeUTF(v.album)
            output.writeBoolean(v.hasAlbumTag)
            output.writeLong(v.durationMs)
            output.writeInt(v.trackNumber)
            output.writeInt(v.year)
          }
        }
        if (!tmp.renameTo(target)) {
          target.delete()
          tmp.renameTo(target)
        }
      }.onFailure { Log.w(TAG, "Could not persist SAF music tag cache", it) }
    }
  }

  private fun albumTagCacheKey(
    uri: Uri,
    indexedAlbum: String?,
    dateModified: Long,
    size: Long,
  ): String = "$uri:$dateModified:$size:${indexedAlbum.orEmpty()}"

  private fun resolveAlbumTag(
    context: Context,
    uri: Uri,
    indexedAlbum: String?,
    dateModified: Long,
    size: Long,
  ): String? {
    val cacheKey = albumTagCacheKey(uri, indexedAlbum, dateModified, size)
    albumTagCache[cacheKey]?.let { return it.takeIf(String::isNotBlank) }
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val album =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
          ?.trim()
          ?.takeIf { it.isNotBlank() && it != "<unknown>" }
      albumTagCache.put(cacheKey, album.orEmpty())
      album
    } catch (error: CancellationException) {
      throw error
    } catch (_: Exception) {
      null
    } finally {
      retriever.release()
    }
  }
}
