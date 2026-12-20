/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.ui.player.DeclaredPlaybackMediaKind
import app.gyrolet.mpvrx.ui.player.PlaybackPhase
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.declaredMediaKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates Gapless Audio and configurable Crossfade on the shared libmpv playback engine
 * without letting the two modes conflict.
 *
 * - When crossfade == 0 and gapless is enabled: sets `gapless-audio=yes`.
 * - When crossfade > 0: sets `gapless-audio=no` and smoothly ramps mpv volume out over the
 *   final N seconds of an audio track and smoothly ramps volume back in over the first N seconds
 *   of the next track, always restoring the user's baseline volume on seeks, pauses, stops, or
 *   switches to video playback.
 */
class MusicCrossfadeController(
  private val audioPreferences: AudioPreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var started = false

  @Synchronized
  fun start() {
    if (started) return
    started = true

    // Apply gapless-audio option reactively whenever preferences or core readiness change.
    scope.launch {
      combine(
        audioPreferences.musicGaplessPlayback.changes(),
        audioPreferences.musicCrossfadeSeconds.changes(),
        PlaybackSession.state,
      ) { gapless, crossfadeSec, state ->
        Triple(gapless, crossfadeSec.coerceIn(0, 12), state.phase)
      }.distinctUntilChanged()
        .collectLatest { (gapless, crossfadeSec, phase) ->
          if (phase == PlaybackPhase.UNINITIALIZED || phase == PlaybackPhase.INITIALIZING) return@collectLatest
          val enableGapless = gapless && crossfadeSec == 0
          PlaybackSession.setPropertyString("gapless-audio", if (enableGapless) "yes" else "no")
        }
    }

    // collectLatest joins the previous monitor (including its volume cleanup) before starting another.
    scope.launch {
      val fade = MusicFade()
      combine(
        audioPreferences.musicCrossfadeSeconds.changes(),
        PlaybackSession.state,
        PlaybackSession.queue,
      ) { seconds, state, queue ->
        Monitor(
          seconds.coerceIn(0, 12),
          state.generation,
          state.currentItem?.queueEntryId,
          state.currentItem?.declaredMediaKind() == DeclaredPlaybackMediaKind.AUDIO,
          state.phase,
          state.paused,
          queue,
        )
      }.distinctUntilChanged().collectLatest { monitor ->
        val (seconds, generation, entry, audio, phase, paused, queue) = monitor
        if (seconds == 0 || !audio || phase in setOf(PlaybackPhase.STOPPING, PlaybackPhase.ERROR, PlaybackPhase.UNINITIALIZED)) {
          fade.reset()
          PlaybackSession.setCrossfadeVolumeGain(1.0)
          return@collectLatest
        }
        if (phase == PlaybackPhase.IDLE) {
          // Natural EOF momentarily flips phase to IDLE before the next track loads; keep
          // expectedNext armed across that brief handoff while restoring crossfade gain.
          if (!fade.hasPendingTransition()) fade.reset()
          PlaybackSession.setCrossfadeVolumeGain(1.0)
          return@collectLatest
        }
        if (phase == PlaybackPhase.LOADING || entry != queue.currentItem?.queueEntryId) return@collectLatest
        if (paused || (phase != PlaybackPhase.READY && phase != PlaybackPhase.BACKGROUND)) {
          val eofReached = PlaybackSession.getPropertyBoolean("eof-reached") == true
          if (!eofReached || !fade.hasPendingTransition()) fade.reset()
          PlaybackSession.setCrossfadeVolumeGain(1.0)
          return@collectLatest
        }
        val next =
          if (queue.repeatMode == app.gyrolet.mpvrx.ui.player.RepeatMode.ONE) {
            null
          } else {
            PlaybackQueueReducer.peekNext(queue)?.queueEntryId
          }
        fade.begin(generation, entry)
        try {
          while (isActive && PlaybackSession.isCurrentGeneration(generation) && PlaybackSession.queue.value === queue) {
            val position = PlaybackSession.getPropertyDouble("time-pos") ?: 0.0
            val duration = PlaybackSession.getPropertyDouble("duration") ?: 0.0
            val seeking = PlaybackSession.getPropertyBoolean("seeking") == true
            val gain = fade.gain(seconds, position, duration, next, seeking)
            PlaybackSession.setCrossfadeVolumeGain(gain ?: 1.0)
            val sleepMs =
              when {
                gain != null -> 65L
                duration > seconds && position >= 0.0 -> {
                  val untilFadeMs = ((duration - seconds - position) * 1000.0).toLong()
                  if (untilFadeMs > 1_000L) (untilFadeMs - 500L).coerceIn(500L, 5_000L) else 250L
                }
                else -> 500L
              }
            delay(sleepMs)
          }
        } finally {
          PlaybackSession.setCrossfadeVolumeGain(1.0)
        }
      }
    }
  }

  private data class Monitor(
    val seconds: Int,
    val generation: Long,
    val entry: Long?,
    val audio: Boolean,
    val phase: PlaybackPhase,
    val paused: Boolean,
    val queue: PlaybackQueueState,
  )
}
