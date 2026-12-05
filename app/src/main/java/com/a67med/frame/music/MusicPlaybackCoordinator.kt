/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.content.Intent
import app.gyrolet.mpvrx.ui.player.DeclaredPlaybackMediaKind
import app.gyrolet.mpvrx.ui.player.MediaPlaybackService
import app.gyrolet.mpvrx.ui.player.PlaybackPhase
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.declaredMediaKind
import app.gyrolet.mpvrx.utils.logging.Log
import com.a67med.frame.core.FramePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Coordinates coexistence between local Music playback and Video playback on the shared
 * [PlaybackSession] + [MediaPlaybackService] stack.
 *
 * - Starting a movie or TV episode while music is playing snapshots the exact music queue,
 *   active track, playback position, and playing state, then pauses music cleanly.
 * - Exiting video playback restores and resumes the previous music session ONLY when music
 *   was actively playing before the interruption (never if the user had paused or stopped it).
 * - Hiding the Music tab stops active music playback immediately without erasing user data.
 */
object MusicPlaybackCoordinator {
  private const val TAG = "MusicPlaybackCoordinator"

  data class SuspendedMusicSession(
    val queue: PlaybackQueueState,
    val positionSeconds: Double,
    val wasPlaying: Boolean,
    val capturedAtMs: Long = System.currentTimeMillis(),
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  @Volatile
  private var suspendedMusic: SuspendedMusicSession? = null

  /** True if a playing music session was suspended for video playback and should resume after video ends. */
  fun hasSuspendedMusic(): Boolean = suspendedMusic?.wasPlaying == true

  /** True if the active [PlaybackSession] currently holds an audio-only music item. */
  fun isMusicSessionActive(): Boolean {
    val state = PlaybackSession.state.value
    val item = state.currentItem ?: return false
    if (state.phase == PlaybackPhase.IDLE ||
      state.phase == PlaybackPhase.UNINITIALIZED ||
      state.phase == PlaybackPhase.STOPPING ||
      state.phase == PlaybackPhase.ERROR
    ) {
      return false
    }
    return item.declaredMediaKind() == DeclaredPlaybackMediaKind.AUDIO
  }

  /**
   * Call before loading a video into [PlaybackSession]. Snapshots an active music session
   * and pauses it cleanly so audio and video never play simultaneously.
   */
  fun onVideoPlaybackStarting() {
    if (!isMusicSessionActive()) return
    val state = PlaybackSession.state.value
    val queue = PlaybackSession.queue.value
    if (queue.items.isEmpty() || queue.currentItem == null) return

    val isCurrentlyPlaying = !state.paused && PlaybackSession.getPropertyBoolean("pause") != true
    val position = (PlaybackSession.getPropertyDouble("time-pos") ?: 0.0).coerceAtLeast(0.0)

    // Only keep a resume snapshot if music was actively playing before the video interrupted it.
    if (isCurrentlyPlaying) {
      suspendedMusic =
        SuspendedMusicSession(
          queue = queue,
          positionSeconds = position,
          wasPlaying = true,
        )
      Log.d(TAG, "Suspended active music '${queue.currentItem?.title}' at ${position}s for video playback")
    } else {
      suspendedMusic = null
      Log.d(TAG, "Music was already paused; will not auto-resume after video playback")
    }

    PlaybackSession.setPropertyBoolean("pause", true)
    MediaPlaybackService.stopBackground()
  }

  /**
   * Call when video playback ends or the user exits [app.gyrolet.mpvrx.ui.player.PlayerActivity]
   * without continuing video in the background or Picture-in-Picture.
   */
  fun onVideoPlaybackFinished(context: Context) {
    val snapshot = suspendedMusic ?: return
    suspendedMusic = null
    if (!snapshot.wasPlaying) return

    val showMusic =
      runCatching {
        GlobalContext.get().get<FramePreferences>().showMusicTab.get()
      }.getOrDefault(true)
    if (!showMusic) return

    val currentItem = snapshot.queue.currentItem ?: return
    val appContext = context.applicationContext
    Log.d(TAG, "Resuming suspended music '${currentItem.title}' at ${snapshot.positionSeconds}s")

    scope.launch {
      // Allow PlayerActivity teardown to settle before taking detached audio ownership.
      delay(180L)
      if (!PlaybackSession.isInitialized) return@launch
      PlaybackSession.replaceQueue(
        items = snapshot.queue.items,
        currentIndex = snapshot.queue.currentIndex,
        isExplicitQueue = snapshot.queue.isExplicitQueue,
        isM3u = snapshot.queue.isM3u,
      )
      PlaybackSession.setRepeatMode(snapshot.queue.repeatMode)
      if (snapshot.queue.shuffleEnabled) {
        PlaybackSession.setShuffleEnabled(true)
      }
      PlaybackSession.load(
        item = currentItem,
        restoreSavedPosition = false,
        initialPositionSeconds = snapshot.positionSeconds.takeIf { it > 1.0 },
      )
      PlaybackSession.setPropertyBoolean("pause", false)
      PlaybackSession.markBackground()
      app.gyrolet.mpvrx.ui.browser.NavigationBarState.isMiniPlayerVisible = true
      val intent =
        Intent(appContext, MediaPlaybackService::class.java).apply {
          putExtra("media_identifier", currentItem.stableId)
          putExtra("media_uri", currentItem.originalUri)
          putExtra("media_title", currentItem.title)
          putExtra("media_artist", currentItem.artist)
          putExtra("audio_background_playback", true)
          putExtra("is_audio", true)
        }
      MediaPlaybackService.startBackground(appContext, intent)
      MediaPlaybackService.takeAudioOwnershipForDetachedPlayback()
    }
  }

  /** Clears any pending music resume snapshot (e.g. when the user explicitly stops music). */
  fun clearSuspendedSession() {
    suspendedMusic = null
  }

  /**
   * Completely disables active Music playback & background service when the user hides the Music tab.
   * Preserves all stored music folders, playlists, favorites, and preferences.
   */
  fun disableActiveMusic(context: Context) {
    suspendedMusic = null
    if (isMusicSessionActive()) {
      Log.d(TAG, "Music tab hidden — stopping active music playback")
      PlaybackSession.setPropertyBoolean("pause", true)
      PlaybackSession.stop(clearQueue = true)
      MediaPlaybackService.stopBackground()
      runCatching {
        context.applicationContext.startService(
          Intent(context.applicationContext, MediaPlaybackService::class.java)
            .setAction(MediaPlaybackService.ACTION_NOTIFICATION_STOP),
        )
      }
    }
  }
}
