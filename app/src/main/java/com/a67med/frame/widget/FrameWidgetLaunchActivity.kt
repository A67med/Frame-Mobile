/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Cold-Start-Safe Direct Playback Trampoline for Video Home-Screen Widgets.
 */

package com.a67med.frame.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.net.toUri
import app.gyrolet.mpvrx.MainActivity
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.java.KoinJavaComponent

/**
 * Handles widget clicks directly from cold starts without navigating through Home or Details.
 * Verifies local media availability, resolves saved playback position, stages episode lineups,
 * and launches PlayerActivity directly.
 */
class FrameWidgetLaunchActivity : Activity() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val mediaKey = intent.getStringExtra(EXTRA_MEDIA_KEY)
    val mediaId = intent.getLongExtra(EXTRA_MEDIA_ID, -1L).takeIf { it > 0L }
    val documentUri = intent.getStringExtra(EXTRA_DOCUMENT_URI)
    val resumePositionMs = intent.getLongExtra(EXTRA_RESUME_POSITION_MS, -1L).takeIf { it >= 0L }

    scope.launch {
      val launched =
        runCatching {
          launchTarget(
            mediaKey = mediaKey,
            mediaId = mediaId,
            documentUri = documentUri,
            resumePositionMs = resumePositionMs,
          )
        }.getOrDefault(false)

      if (!launched) {
        Toast.makeText(this@FrameWidgetLaunchActivity, "Video is no longer available", Toast.LENGTH_SHORT).show()
        FrameVideoWidgetUpdater.requestUpdateAll(applicationContext)
        startActivity(
          Intent(this@FrameWidgetLaunchActivity, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
          },
        )
      }
      finish()
    }
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private suspend fun launchTarget(
    mediaKey: String?,
    mediaId: Long?,
    documentUri: String?,
    resumePositionMs: Long?,
  ): Boolean {
    val manager = KoinJavaComponent.get<SmartLibraryManager>(SmartLibraryManager::class.java)
    val libraryDao = KoinJavaComponent.get<LibraryDao>(LibraryDao::class.java)
    val watchHistoryDao = KoinJavaComponent.get<WatchHistoryDao>(WatchHistoryDao::class.java)

    val media =
      withContext(Dispatchers.IO) {
        mediaId?.let { libraryDao.getMediaById(it) }
          ?: documentUri?.let { libraryDao.getMediaByUri(it) }
      }
    val history =
      withContext(Dispatchers.IO) {
        mediaKey?.let { watchHistoryDao.getProgress(it) }
          ?: documentUri?.let { watchHistoryDao.getProgressByDocumentUri(it) }
      }

    if (media != null && manager.canPlayIndexed(media.documentUri)) {
      // Prefer live Room watch progress over the snapshot timestamp baked into the widget intent.
      val pos =
        when {
          history != null -> history.positionMs.takeIf { !history.watched && it >= 10_000L }
          resumePositionMs != null && resumePositionMs > 0L -> resumePositionMs
          else -> null
        }
      return manager.launchPlayback(this, media, resumeMs = pos, reportMissing = false)
    }

    if (history != null && history.mediaKey.startsWith("direct:")) {
      val hiddenUris = withContext(Dispatchers.IO) { libraryDao.getHiddenDocumentUris().toSet() }
      if (history.documentUri in hiddenUris) return false
      val uri = history.documentUri.toUri()
      val canRead =
        withContext(Dispatchers.IO) {
          runCatching { contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false }.getOrDefault(false)
        }
      if (canRead) {
        val pos = history.positionMs.takeIf { !history.watched && it >= 10_000L }
        manager.launchDirectUri(this, uri, history.title, pos)
        return true
      }
    }
    return false
  }

  companion object {
    const val EXTRA_MEDIA_KEY = "frame_widget_media_key"
    const val EXTRA_MEDIA_ID = "frame_widget_media_id"
    const val EXTRA_DOCUMENT_URI = "frame_widget_document_uri"
    const val EXTRA_RESUME_POSITION_MS = "frame_widget_resume_position_ms"

    fun buildIntent(
      context: Context,
      item: WidgetMediaItem,
    ): Intent =
      Intent(context, FrameWidgetLaunchActivity::class.java).apply {
        action = "com.a67med.frame.widget.ACTION_PLAY_${item.documentUri.hashCode()}"
        putExtra(EXTRA_MEDIA_KEY, item.mediaKey)
        item.mediaId?.let { putExtra(EXTRA_MEDIA_ID, it) }
        putExtra(EXTRA_DOCUMENT_URI, item.documentUri)
        putExtra(EXTRA_RESUME_POSITION_MS, item.positionMs)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
  }
}
