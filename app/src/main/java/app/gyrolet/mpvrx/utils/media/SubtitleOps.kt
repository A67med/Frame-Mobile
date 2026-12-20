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

  suspend fun autoloadSubtitles(
    videoFilePath: String,
    videoFileName: String,
    expectedGeneration: Long? = null,
    selectFirst: Boolean = true,
    sourceUri: String? = null,
    context: Context? = null,
  ) = withContext(Dispatchers.IO) {
    try {
      if (!isGenerationCurrent(expectedGeneration) ||
        MpvConfigOverridePolicy.ownsAny(MpvConfigControlledFeatures.SUBTITLE_DISCOVERY)
      ) {
        return@withContext
      }
      if (context != null) {
        val candidateUri = sourceUri?.takeIf { it.isNotBlank() } ?: videoFilePath
        if (candidateUri.startsWith("content://") || videoFilePath.startsWith('/')) {
          val safLoaded =
            autoloadSafSubtitles(
              context = context,
              sourceUri = candidateUri,
              videoFilePath = videoFilePath,
              videoFileName = videoFileName,
              expectedGeneration = expectedGeneration,
              selectFirst = selectFirst,
            )
          if (safLoaded) return@withContext
        }
      }
      if (videoFilePath.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*"))) return@withContext
      autoloadLocalSubtitles(videoFilePath, videoFileName, expectedGeneration, selectFirst)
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
    expectedGeneration: Long?,
    selectFirst: Boolean,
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
        isCurrent = { isGenerationCurrent(expectedGeneration) },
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
    var anyAdded = false
    for ((index, subtitle) in subtitles.withIndex()) {
      currentCoroutineContext().ensureActive()
      if (!isGenerationCurrent(expectedGeneration)) break
      val resolvedPath = Uri.parse(subtitle.path).resolveUri(context) ?: continue
      val added =
        withContext(Dispatchers.Main) {
          if (!isGenerationCurrent(expectedGeneration)) return@withContext false
          val loadedPaths =
            (0 until (PlaybackSession.getPropertyInt("track-list/count") ?: 0).coerceAtMost(512))
              .mapNotNullTo(hashSetOf()) { PlaybackSession.getPropertyString("track-list/$it/external-filename") }
          if (resolvedPath in loadedPaths) return@withContext false
          val flag = if (index == 0 && selectFirst) "select" else "auto"
          expectedGeneration?.let { generation ->
            PlaybackSession.commandForGeneration(generation, "sub-add", resolvedPath, flag, subtitle.name)
          } ?: run {
            PlaybackSession.command("sub-add", resolvedPath, flag, subtitle.name)
            true
          }
        }
      if (added) {
        anyAdded = true
        Log.d(TAG, "Loaded SAF subtitle: ${subtitle.name}")
      } else {
        closeDetachedFdUri(resolvedPath)
      }
    }
    return anyAdded
  }

  private suspend fun autoloadLocalSubtitles(
    videoFilePath: String,
    videoFileName: String,
    expectedGeneration: Long?,
    selectFirst: Boolean,
  ) {
    val videoFile = File(videoFilePath)
    val videoDirectory = videoFile.canonicalFile.parentFile ?: return

    val subtitles =
      SubtitleDiscovery.find(
        directoryPath = videoDirectory.path,
        videoFileName = videoFile.name.ifBlank { videoFileName },
        videoPath = videoFile.canonicalPath,
        isCurrent = { isGenerationCurrent(expectedGeneration) },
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

    if (subtitles.isNotEmpty()) {
      withContext(Dispatchers.Main) {
        if (!isGenerationCurrent(expectedGeneration)) return@withContext
        val loadedPaths =
          (0 until (PlaybackSession.getPropertyInt("track-list/count") ?: 0).coerceAtMost(512))
            .mapNotNullTo(hashSetOf()) { PlaybackSession.getPropertyString("track-list/$it/external-filename") }
        subtitles.forEachIndexed { index, subtitle ->
          currentCoroutineContext().ensureActive()
          if (!isGenerationCurrent(expectedGeneration)) return@forEachIndexed
          if (subtitle.path in loadedPaths) return@forEachIndexed
          // MPV command format: sub-add <url> [<flags> [<title>]]
          // Keep tracks available while respecting the user's current subtitle-off state.
          val flag = if (index == 0 && selectFirst) "select" else "auto"
          val added =
            expectedGeneration?.let { generation ->
              PlaybackSession.commandForGeneration(
                generation,
                "sub-add",
                subtitle.path,
                flag,
                subtitle.name,
              )
            } ?: run {
              PlaybackSession.command("sub-add", subtitle.path, flag, subtitle.name)
              true
            }
          if (!added) return@forEachIndexed
          Log.d(TAG, "Loaded local subtitle: ${subtitle.name} (flag=$flag)")
        }
      }
    }
  }

  private fun isGenerationCurrent(expectedGeneration: Long?): Boolean =
    expectedGeneration == null || PlaybackSession.isCurrentGeneration(expectedGeneration)
}
