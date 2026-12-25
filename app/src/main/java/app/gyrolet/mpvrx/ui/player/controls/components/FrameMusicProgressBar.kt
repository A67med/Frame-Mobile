/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Custom Tactile Organic Music Progress Bar.
 */

package app.gyrolet.mpvrx.ui.player.controls.components

import `is`.xyz.mpv.Utils
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.theme.FrameTheme
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.isActive

/**
 * Custom Frame music progress bar:
 * - Minimal rounded inactive track
 * - Gently sculpted organic wave along the active progress segment while playing
 * - Distinctive vertical-pill interactive head that expands smoothly when pressed/dragged
 * - Supports tap-to-seek and smooth drag-to-seek with generous touch target & haptic feedback
 * - Automatically pauses wave animation when paused, backgrounded, or under reduced motion
 */
@Composable
fun FrameMusicProgressBar(
  positionSeconds: Float,
  durationSeconds: Float,
  isPlaying: Boolean,
  invertDuration: Boolean,
  onToggleInvertDuration: () -> Unit,
  onScrub: (Float) -> Unit,
  onSeekFinished: (Float) -> Unit,
  modifier: Modifier = Modifier,
  activeColor: Color = FrameTheme.colors.progressActive,
  inactiveColor: Color = FrameTheme.colors.progressTrack,
  timestampColor: Color = FrameTheme.colors.textSecondary,
) {
  val safeDuration = durationSeconds.coerceAtLeast(1f)
  val reduceMotion = AppMotion.playerReducedMotion()
  val haptics = rememberAppHaptics()
  val lifecycleOwner = LocalLifecycleOwner.current

  var isInteracting by remember { mutableStateOf(false) }
  var scrubFraction by remember { mutableFloatStateOf(0f) }

  val currentOnScrub by rememberUpdatedState(onScrub)
  val currentOnSeekFinished by rememberUpdatedState(onSeekFinished)
  val currentSafeDuration by rememberUpdatedState(safeDuration)

  val displayedFraction =
    if (isInteracting) {
      scrubFraction.coerceIn(0f, 1f)
    } else {
      (positionSeconds / safeDuration).coerceIn(0f, 1f)
    }
  val displayedSeconds = displayedFraction * safeDuration
  val remainingSeconds = (safeDuration - displayedSeconds).coerceAtLeast(0f)

  // Subtle organic wave amplitude: present only when actively playing, not scrubbing, and motion enabled.
  val targetWaveAmplitude = if (isPlaying && !isInteracting && !reduceMotion) 1f else 0f
  val waveAmplitude by animateFloatAsState(
    targetValue = targetWaveAmplitude,
    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 360),
    label = "music_bar_wave_amp",
  )

  var wavePhase by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(isPlaying, isInteracting, reduceMotion, lifecycleOwner) {
    if (!isPlaying || isInteracting || reduceMotion) return@LaunchedEffect
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
      var lastNanos = 0L
      while (isActive) {
        withFrameNanos { now ->
          if (lastNanos != 0L) {
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            wavePhase = (wavePhase + dt * 4.2f) % (2f * PI.toFloat())
          }
          lastNanos = now
        }
      }
    }
  }

  val activeStrokeDp by animateDpAsState(
    targetValue = if (isInteracting) 5.5.dp else 3.5.dp,
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.8f, stiffness = 520f),
    label = "music_bar_stroke",
  )
  val headWidthDp by animateDpAsState(
    targetValue = if (isInteracting) 6.dp else 4.dp,
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 520f),
    label = "music_bar_head_w",
  )
  val headHeightDp by animateDpAsState(
    targetValue = if (isInteracting) 22.dp else 15.dp,
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 520f),
    label = "music_bar_head_h",
  )

  val wavePath = remember { Path() }

  Column(modifier = modifier.fillMaxWidth()) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(36.dp)
          .semantics {
            stateDescription = "${Utils.prettyTime(displayedSeconds.toInt())} of ${Utils.prettyTime(safeDuration.toInt())}"
            progressBarRangeInfo = ProgressBarRangeInfo(displayedSeconds, 0f..safeDuration)
            setProgress { seconds ->
              currentOnSeekFinished(seconds.coerceIn(0f, currentSafeDuration))
              true
            }
          }
          .pointerInput(Unit) {
            awaitEachGesture {
              // The page scrolls behind this bar. Only a tap or a pull to the side is meant for it.
              val down = awaitFirstDown(requireUnconsumed = false)
              val width = size.width.toFloat().coerceAtLeast(1f)

              fun scrub(change: PointerInputChange) {
                change.consume()
                scrubFraction = (change.position.x / width).coerceIn(0f, 1f)
                currentOnScrub(scrubFraction * currentSafeDuration)
              }

              val pulled =
                awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                  isInteracting = true
                  haptics.tick()
                  scrub(change)
                }
              if (pulled != null) {
                horizontalDrag(pulled.id, ::scrub)
                isInteracting = false
                currentOnSeekFinished(scrubFraction * currentSafeDuration)
              } else {
                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                if (up != null && up.changedToUp()) {
                  up.consume()
                  scrubFraction = (up.position.x / width).coerceIn(0f, 1f)
                  haptics.tick()
                  currentOnSeekFinished(scrubFraction * currentSafeDuration)
                }
              }
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
        val centerY = size.height / 2f
        val headWidthPx = headWidthDp.toPx()
        val headHeightPx = headHeightDp.toPx()
        val halfHead = headWidthPx / 2f
        val trackStart = halfHead
        val trackEnd = (size.width - halfHead).coerceAtLeast(trackStart + 1f)
        val usableWidth = (trackEnd - trackStart).coerceAtLeast(1f)
        val thumbX = trackStart + usableWidth * displayedFraction
        val inactiveStrokePx = 3.dp.toPx()
        val activeStrokePx = activeStrokeDp.toPx()
        val gapPx = 4.dp.toPx()

        // 1. Minimal inactive track to the right of the interactive head
        val inactiveStart = (thumbX + halfHead + gapPx).coerceAtMost(trackEnd)
        if (trackEnd - inactiveStart > 1f) {
          drawLine(
            color = inactiveColor,
            start = Offset(inactiveStart, centerY),
            end = Offset(trackEnd, centerY),
            strokeWidth = inactiveStrokePx,
            cap = StrokeCap.Round,
          )
        }

        // 2. Active sculpted organic wave (or smooth rounded fill when paused/scrubbing)
        val activeEnd = (thumbX - halfHead - gapPx).coerceAtLeast(trackStart)
        if (activeEnd - trackStart > 1f) {
          val maxAmpPx = 2.4.dp.toPx() * waveAmplitude
          if (maxAmpPx < 0.15f) {
            drawLine(
              color = activeColor,
              start = Offset(trackStart, centerY),
              end = Offset(activeEnd, centerY),
              strokeWidth = activeStrokePx,
              cap = StrokeCap.Round,
            )
          } else {
            val wavelengthPx = 24.dp.toPx()
            val stepPx = 3.dp.toPx()
            val activeLen = activeEnd - trackStart
            val taperZone = 14.dp.toPx().coerceAtMost(activeLen * 0.4f)
            wavePath.reset()
            var x = trackStart
            var first = true
            while (x <= activeEnd) {
              val distFromStart = x - trackStart
              val distFromEnd = activeEnd - x
              val edgeFade =
                if (taperZone > 0f) {
                  minOf(distFromStart / taperZone, distFromEnd / taperZone, 1f).coerceIn(0f, 1f)
                } else {
                  1f
                }
              val angle = ((x - trackStart) / wavelengthPx) * (2f * PI.toFloat()) - wavePhase
              val y = centerY + sin(angle) * maxAmpPx * edgeFade
              if (first) {
                wavePath.moveTo(x, y)
                first = false
              } else {
                wavePath.lineTo(x, y)
              }
              x += stepPx
            }
            wavePath.lineTo(activeEnd, centerY)
            drawPath(
              path = wavePath,
              color = activeColor,
              style =
                Stroke(
                  width = activeStrokePx,
                  cap = StrokeCap.Round,
                  join = StrokeJoin.Round,
                ),
            )
          }
        }

        // 3. Distinctive restrained vertical-pill interactive head
        drawRoundRect(
          color = activeColor,
          topLeft = Offset(thumbX - halfHead, centerY - headHeightPx / 2f),
          size = Size(headWidthPx, headHeightPx),
          cornerRadius = CornerRadius(halfHead, halfHead),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = Utils.prettyTime(displayedSeconds.toInt()),
        style = MaterialTheme.typography.labelSmall.withTabularDigits(),
        color = timestampColor,
      )
      Text(
        text =
          if (invertDuration) {
            "-${Utils.prettyTime(remainingSeconds.toInt())}"
          } else {
            Utils.prettyTime(safeDuration.toInt())
          },
        style = MaterialTheme.typography.labelSmall.withTabularDigits(),
        color = timestampColor,
        modifier = Modifier.clickable(onClick = onToggleInvertDuration),
      )
    }
  }
}
