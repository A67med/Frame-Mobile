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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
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

  private val pending = MusicSuspension<SuspendedMusicSession>()

  fun hasSuspendedMusic(): Boolean = pending.hasSnapshot()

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
    pending.supersede()
    // A second video may arrive after our pause but before the first video load.
    if (pending.hasSnapshot() || !isMusicSessionActive()) return
    val state = PlaybackSession.state.value
    val queue = PlaybackSession.queue.value
    if (queue.currentItem == null || queue.currentItem?.queueEntryId != state.currentItem?.queueEntryId) return

    val isCurrentlyPlaying = !state.paused && PlaybackSession.getPropertyBoolean("pause") != true
    val position = (PlaybackSession.getPropertyDouble("time-pos") ?: 0.0).coerceAtLeast(0.0)

    // Only keep a resume snapshot if music was actively playing before the video interrupted it.
    if (isCurrentlyPlaying) {
      pending.capture(
        SuspendedMusicSession(
          queue = queue,
          positionSeconds = position,
          wasPlaying = true,
        ),
      )
      Log.d(TAG, "Suspended active music '${queue.currentItem?.title}' at ${position}s for video playback")
    } else {
      pending.clear()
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
    val ticket = pending.ticket() ?: return
    val snapshot = ticket.snapshot
    val currentItem = snapshot.queue.currentItem ?: return
    val appContext = context.applicationContext
    val generation = PlaybackSession.state.value.generation
    val exitingQueue = PlaybackSession.queue.value
    val stopping = PlaybackSession.state.value.phase == PlaybackPhase.STOPPING
    scope.launch {
      var restoredSuccessfully = false
      try {
        if (!PlaybackSession.awaitStopCompletion() || !pending.valid(ticket)) return@launch
        val expected = if (stopping && PlaybackSession.queue.value.items.isEmpty()) PlaybackSession.queue.value else exitingQueue
        val restored = withContext(Dispatchers.IO) {
          PlaybackSession.restoreMusic(
            generation, expected, snapshot.queue, snapshot.positionSeconds,
          ) {
            pending.consume(ticket) && GlobalContext.get().get<FramePreferences>().showMusicTab.get()
          }
        }
        if (restored < 0 || !PlaybackSession.isCurrentGeneration(restored) ||
          app.gyrolet.mpvrx.ui.player.PlaybackActivityOwner.hasOwner.value
        ) return@launch
        PlaybackSession.markBackground()
        val intent =
          Intent(appContext, MediaPlaybackService::class.java).apply {
            putExtra("media_identifier", currentItem.stableId)
            putExtra("media_uri", currentItem.originalUri)
            putExtra("media_title", currentItem.title)
            putExtra("media_artist", currentItem.artist)
            putExtra("audio_background_playback", true)
            putExtra("is_audio", true)
            putExtra("reclaim_audio_focus", true)
          }
        if (MediaPlaybackService.startBackground(appContext, intent)) {
          app.gyrolet.mpvrx.ui.browser.NavigationBarState.isMiniPlayerVisible = true
          MediaPlaybackService.takeAudioOwnershipForDetachedPlayback()
          restoredSuccessfully = true
        } else if (PlaybackSession.isCurrentGeneration(restored)) {
          PlaybackSession.setPropertyBoolean("pause", true)
          PlaybackSession.stop(clearQueue = true)
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        Log.e(TAG, "Unable to restore suspended music", error)
      } finally {
        pending.consume(ticket)
        // If music restore was declined or failed while the exited video session is still sitting
        // in BACKGROUND with no foreground owner, tear it down cleanly so mute/queue never leak.
        if (!restoredSuccessfully &&
          PlaybackSession.isCurrentGeneration(generation) &&
          !app.gyrolet.mpvrx.ui.player.PlaybackActivityOwner.hasOwner.value
        ) {
          PlaybackSession.stop(clearQueue = true)
        }
      }
    }
  }

  /** Clears any pending music resume snapshot (e.g. when the user explicitly stops music). */
  fun clearSuspendedSession() {
    pending.clear()
  }

  /**
   * Completely disables active Music playback & background service when the user hides the Music tab.
   * Preserves all stored music folders, playlists, favorites, and preferences.
   */
  fun disableActiveMusic(context: Context) {
    pending.clear()
    if (isMusicSessionActive()) {
      Log.d(TAG, "Music tab hidden — stopping active music playback")
      PlaybackSession.setPropertyBoolean("pause", true)
      PlaybackSession.stop(clearQueue = true)
      MediaPlaybackService.stopBackground()
    }
  }
}
