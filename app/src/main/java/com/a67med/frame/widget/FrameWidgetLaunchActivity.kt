/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.net.toUri
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.utils.logging.Log
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.ui.FrameDestination
import com.a67med.frame.ui.FrameTabRequests
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.java.KoinJavaComponent.get

/**
 * Has no screen of its own. It looks up what is true at the moment a widget is touched, because that
 * widget may have been drawn hours ago, and opens the player right away instead of the app before it.
 */
class FrameWidgetLaunchActivity : Activity() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    scope.launch {
      val isPlaying =
        try {
          if (intent.action == ACTION_RESUME_MUSIC) resumeMusic() else playTitle()
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (error: Exception) {
          Log.w("FrameWidgets", "Could not start playback from a widget", error)
          false
        }
      if (!isPlaying) openApp()
      finish()
    }
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private fun openApp() {
    val destination = FrameDestination.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_DESTINATION) }
    if (destination != null) {
      get<FrameTabRequests>(FrameTabRequests::class.java).open(destination)
    } else {
      Toast.makeText(this, R.string.frame_widget_unavailable, Toast.LENGTH_SHORT).show()
      FrameWidgets.refreshAll(applicationContext)
    }
    startActivity(
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    )
  }

  private suspend fun resumeMusic(): Boolean {
    val playback = get<MusicPlayback>(MusicPlayback::class.java)
    val queue = playback.readLeftOff() ?: return false
    playback.resume(this, queue)
    return true
  }

  private suspend fun playTitle(): Boolean {
    val uri = intent.getStringExtra(EXTRA_URI) ?: return false
    val manager = get<SmartLibraryManager>(SmartLibraryManager::class.java)
    val library = get<LibraryDao>(LibraryDao::class.java)
    val history = get<WatchHistoryDao>(WatchHistoryDao::class.java)
    val (media, progress) =
      withContext(Dispatchers.IO) {
        val media = intent.getLongExtra(EXTRA_MEDIA_ID, -1L).takeIf { it > 0 }?.let { library.getMediaById(it) } ?: library.getMediaByUri(uri)
        media to (intent.getStringExtra(EXTRA_MEDIA_KEY)?.let { history.getProgress(it) } ?: history.getProgressByDocumentUri(uri))
      }
    if (media != null && manager.canPlayIndexed(media.documentUri)) {
      return manager.launchPlayback(this, media, resumeMs = progress?.resumePosition, reportMissing = false)
    }
    // A file that was opened from another app is not in the library, but it has a history.
    val direct = progress?.takeIf { it.mediaKey.startsWith("direct:") } ?: return false
    val canOpen = withContext(Dispatchers.IO) { direct.documentUri !in library.getHiddenDocumentUris() && manager.canRead(direct.documentUri) }
    if (canOpen) manager.launchDirectUri(this, direct.documentUri.toUri(), direct.title, direct.resumePosition)
    return canOpen
  }

  private val WatchProgressEntity.resumePosition: Long?
    get() = positionMs.takeIf { !watched && it >= ContinueWatchingEligibility.MIN_RESUME_POSITION_MS }

  companion object {
    private const val ACTION = "com.a67med.frame.widget"
    private const val ACTION_RESUME_MUSIC = "$ACTION.RESUME_MUSIC"
    private const val EXTRA_MEDIA_KEY = "frame_widget_media_key"
    private const val EXTRA_MEDIA_ID = "frame_widget_media_id"
    private const val EXTRA_URI = "frame_widget_document_uri"
    private const val EXTRA_DESTINATION = "frame_widget_destination"

    // Two intents are the same to Android when only their extras differ, so the action tells them apart.
    private fun intent(
      context: Context,
      action: String,
    ): Intent = Intent(context, FrameWidgetLaunchActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    internal fun play(
      context: Context,
      title: WidgetTitle,
    ): Intent =
      intent(context, "$ACTION.PLAY_${title.uri.hashCode()}")
        .putExtra(EXTRA_MEDIA_KEY, title.mediaKey)
        .putExtra(EXTRA_MEDIA_ID, title.mediaId ?: -1L)
        .putExtra(EXTRA_URI, title.uri)

    internal fun resumeMusic(context: Context): Intent = intent(context, ACTION_RESUME_MUSIC)

    internal fun open(
      context: Context,
      destination: FrameDestination,
    ): Intent = intent(context, "$ACTION.OPEN_${destination.name}").putExtra(EXTRA_DESTINATION, destination.name)
  }
}
