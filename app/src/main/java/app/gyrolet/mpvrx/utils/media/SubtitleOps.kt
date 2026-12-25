/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.utils.media

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.gyrolet.mpvrx.preferences.MpvConfigControlledFeatures
import app.gyrolet.mpvrx.preferences.MpvConfigOverridePolicy
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.SubtitleFileBrowser
import app.gyrolet.mpvrx.ui.player.closeDetachedFdUri
import app.gyrolet.mpvrx.ui.player.resolveUri
import app.gyrolet.mpvrx.utils.logging.Log
import com.a67med.frame.player.AttachedSubtitles
import com.a67med.frame.subtitles.SubtitleFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.attribute.BasicFileAttributes

/**
 * Simple utility for automatically loading subtitle files
 * Finds matching sidecars beside the video and up to two subdirectories below it.
 */
object SubtitleOps : KoinComponent {
  private const val TAG = "SubtitleOps"
  private val directoryCache = SubtitleDirectoryCache()

  /** Makes the subtitles beside a video available. The choice is made afterwards, so none of them is shown here. */
  suspend fun autoloadSubtitles(
    context: Context,
    /** A path, or a link for videos that cannot be reached by path. */
    videoFilePath: String,
    videoFileName: String,
    sourceUri: String,
    generation: Long,
  ) = withContext(Dispatchers.IO) {
    try {
      if (!PlaybackSession.isCurrentGeneration(generation) ||
        MpvConfigOverridePolicy.ownsAny(MpvConfigControlledFeatures.SUBTITLE_DISCOVERY)
      ) {
        return@withContext
      }
      val candidateUri = sourceUri.ifBlank { videoFilePath }
      if (candidateUri.startsWith("content://") || videoFilePath.startsWith('/')) {
        if (autoloadSafSubtitles(context, candidateUri, videoFilePath, videoFileName, generation)) return@withContext
      }
      if (videoFilePath.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*"))) return@withContext
      autoloadLocalSubtitles(videoFilePath, videoFileName, generation)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (e: Exception) {
      Log.e(TAG, "Error loading subtitles", e)
    }
  }

  private suspend fun autoloadSafSubtitles(
    context: Context,
    sourceUri: String,
    videoFilePath: String,
    videoFileName: String,
    generation: Long,
  ): Boolean {
    val item =
      PlaybackItem.fromUri(sourceUri).copy(
        playableUri = videoFilePath,
        title = videoFileName,
      )
    val startFolder =
      runCatching { SubtitleFileBrowser(context) { true }.locations(item).second }.getOrNull() ?: return false
    if (startFolder.uri.scheme != "content") return false
    val resolver = context.contentResolver
    val subtitles =
      SubtitleDiscovery.find(
        directoryPath = startFolder.uri.toString(),
        videoFileName = videoFileName,
        videoPath = sourceUri,
        isCurrent = { PlaybackSession.isCurrentGeneration(generation) },
      ) { folderUriString, limit, shouldContinue ->
        val folderUri = Uri.parse(folderUriString)
        val entries = mutableListOf<SubtitleDiscovery.Entry>()
        var complete = true
        try {
          val docId = DocumentsContract.getDocumentId(folderUri)
          val query = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, docId)
          val columns =
            arrayOf(
              DocumentsContract.Document.COLUMN_DOCUMENT_ID,
              DocumentsContract.Document.COLUMN_DISPLAY_NAME,
              DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
          resolver.query(query, columns, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            if (idIdx >= 0 && nameIdx >= 0) {
              while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                if (entries.size >= limit || !shouldContinue()) {
                  complete = false
                  break
                }
                val childId = cursor.getString(idIdx)?.takeIf { it.isNotBlank() } ?: continue
                val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: continue
                val isDir = mimeIdx >= 0 && cursor.getString(mimeIdx) == DocumentsContract.Document.MIME_TYPE_DIR
                val childUri = DocumentsContract.buildDocumentUriUsingTree(folderUri, childId)
                if (childUri != folderUri) {
                  entries.add(SubtitleDiscovery.Entry(name = name, path = childUri.toString(), isDirectory = isDir))
                }
              }
            }
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (error: Exception) {
          complete = false
          Log.d(TAG, "Cannot list SAF subtitle directory: $folderUriString", error)
        }
        SubtitleDiscovery.Listing(entries, complete)
      }
    if (subtitles.isEmpty()) return false
    subtitles.forEach { subtitle -> attach(subtitle, generation) { Uri.parse(subtitle.path).resolveUri(context) } }
    return true
  }

  private suspend fun attach(
    subtitle: SubtitleDiscovery.Entry,
    generation: Long,
    open: () -> String?,
  ) {
    currentCoroutineContext().ensureActive()
    if (AttachedSubtitles.trackOf(subtitle.path) != null) return
    val path = open() ?: return
    val language = SubtitleFileName.of(subtitle.name).language.orEmpty()
    val isAttached =
      AttachedSubtitles.trackOf(path) == null &&
        PlaybackSession.commandForGeneration(generation, "sub-add", path, "auto", subtitle.name, language) &&
        AttachedSubtitles.trackOf(path) != null
    if (isAttached) AttachedSubtitles.add(path, subtitle.path, isSaved = false) else closeDetachedFdUri(path)
  }

  private suspend fun autoloadLocalSubtitles(
    videoFilePath: String,
    videoFileName: String,
    generation: Long,
  ) {
    val videoFile = File(videoFilePath)
    val videoDirectory = videoFile.canonicalFile.parentFile ?: return

    val subtitles =
      SubtitleDiscovery.find(
        directoryPath = videoDirectory.path,
        videoFileName = videoFile.name.ifBlank { videoFileName },
        videoPath = videoFile.canonicalPath,
        isCurrent = { PlaybackSession.isCurrentGeneration(generation) },
      ) { path, limit, shouldContinue ->
        val stamp = File(path).lastModified()
        directoryCache.get(path, stamp, limit)?.let { return@find it }
        val entries = mutableListOf<SubtitleDiscovery.Entry>()
        var complete = true
        try {
          // DirectoryStream avoids allocating an unbounded File[] for large download folders.
          Files.newDirectoryStream(File(path).toPath()).use { children ->
            for (child in children) {
              currentCoroutineContext().ensureActive()
              if (entries.size >= limit || !shouldContinue()) {
                complete = false
                break
              }
              val attributes =
                runCatching { Files.readAttributes(child, BasicFileAttributes::class.java, NOFOLLOW_LINKS) }.getOrNull()
              // Count every directory entry against the budget, but never follow symlinks or
              // open special files. An empty name makes these entries ineligible for discovery.
              val name =
                if (attributes?.isRegularFile == true || attributes?.isDirectory == true) {
                  child.fileName.toString()
                } else {
                  ""
                }
              entries.add(
                SubtitleDiscovery.Entry(
                  name = name,
                  path = child.toString(),
                  isDirectory = attributes?.isDirectory == true,
                ),
              )
            }
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (error: Exception) {
          complete = false
          Log.d(TAG, "Cannot list subtitle directory: $path", error)
        }
        SubtitleDiscovery.Listing(entries, complete).also { directoryCache.put(path, stamp, it) }
      }

    subtitles.forEach { subtitle -> attach(subtitle, generation) { subtitle.path } }
  }
}
