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
import kotlinx.coroutines.Job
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
  private var fadeMonitorJob: Job? = null
  private var started = false

  @Volatile private var baselineVolume: Double = 100.0
  @Volatile private var isAttenuated: Boolean = false
  @Volatile private var lastGeneration: Long = -1L
  @Volatile private var shouldFadeInNextTrack: Boolean = false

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
          if (crossfadeSec == 0) restoreVolumeIfNeeded()
        }
    }

    // Monitor active audio track timeline for smooth fade-out / fade-in transitions.
    fadeMonitorJob =
      scope.launch {
        combine(
          audioPreferences.musicCrossfadeSeconds.changes(),
          PlaybackSession.state,
        ) { crossfadeSec, state ->
          crossfadeSec.coerceIn(0, 12) to state
        }.collectLatest { (crossfadeSec, state) ->
          val item = state.currentItem
          val isAudio = item?.declaredMediaKind() == DeclaredPlaybackMediaKind.AUDIO
          val isPlaying =
            !state.paused &&
              (state.phase == PlaybackPhase.READY || state.phase == PlaybackPhase.BACKGROUND)

          if (crossfadeSec <= 0 || !isAudio || !isPlaying) {
            if (!isAudio || crossfadeSec <= 0) {
              shouldFadeInNextTrack = false
              restoreVolumeIfNeeded()
            }
            return@collectLatest
          }

          val isNewGeneration = state.generation != lastGeneration
          lastGeneration = state.generation
          if (isNewGeneration && shouldFadeInNextTrack) {
            shouldFadeInNextTrack = false
            runFadeIn(crossfadeSec.toDouble())
          } else if (isNewGeneration) {
            restoreVolumeIfNeeded()
          }

          while (isActive) {
            val duration = PlaybackSession.getPropertyDouble("duration") ?: 0.0
            val position = PlaybackSession.getPropertyDouble("time-pos") ?: 0.0
            val hasNext =
              PlaybackSession.hasNext() ||
                PlaybackSession.queue.value.repeatMode != app.gyrolet.mpvrx.ui.player.RepeatMode.OFF

            if (duration > crossfadeSec * 2.5 && position > 0.0 && hasNext) {
              val remaining = duration - position
              if (remaining in 0.05..crossfadeSec.toDouble()) {
                if (!isAttenuated) {
                  baselineVolume = (PlaybackSession.getPropertyDouble("volume") ?: 100.0).coerceAtLeast(10.0)
                  isAttenuated = true
                }
                val fraction = (remaining / crossfadeSec.toDouble()).coerceIn(0.02, 1.0)
                // Smooth equal-power-like curve (fraction^1.4)
                val targetVol = (baselineVolume * Math.pow(fraction, 1.4)).coerceIn(0.0, baselineVolume)
                PlaybackSession.setPropertyDouble("volume", targetVol)
                shouldFadeInNextTrack = true
                delay(65L)
                continue
              } else if (isAttenuated && remaining > crossfadeSec + 0.5) {
                // User scrubbed back out of the fade-out zone -> restore immediately.
                shouldFadeInNextTrack = false
                restoreVolumeIfNeeded()
              }
            } else if (isAttenuated) {
              restoreVolumeIfNeeded()
            }
            delay(250L)
          }
        }
      }
  }

  private suspend fun runFadeIn(fadeSeconds: Double) {
    val target = baselineVolume.coerceAtLeast(10.0)
    isAttenuated = true
    val steps = (fadeSeconds * 15).toInt().coerceIn(8, 120)
    val stepDelayMs = ((fadeSeconds * 1000.0) / steps).toLong().coerceAtLeast(40L)
    for (i in 1..steps) {
      val state = PlaybackSession.state.value
      if (state.paused || state.currentItem?.declaredMediaKind() != DeclaredPlaybackMediaKind.AUDIO) break
      val fraction = (i.toDouble() / steps.toDouble()).coerceIn(0.0, 1.0)
      PlaybackSession.setPropertyDouble("volume", target * Math.pow(fraction, 0.85))
      delay(stepDelayMs)
    }
    restoreVolumeIfNeeded()
  }

  private fun restoreVolumeIfNeeded() {
    if (!isAttenuated) return
    isAttenuated = false
    PlaybackSession.setPropertyDouble("volume", baselineVolume.coerceAtLeast(10.0))
  }
}
