/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.theme.AppMotion

/** Which style to use when player controls appear/disappear. */
enum class ControlsAnimationStyle(
  val displayName: String,
) {
  Default("Default"),
  Cinematic("Cinematic Scale"),
  FluidExpand("Fluid Expand"),
  SpringBounce("Gentle Bounce"),
  Minimal("Minimal Fade"),
  None("None"),
}

/** Animation style when the video first opens. */
enum class VideoOpenAnimation(
  val displayName: String,
) {
  Default("Default"),
  FadeDark("Fade from Black"),
  ZoomBurst("Zoom Burst"),
  SlideUp("Slide Up"),
  CinemaBars("Cinema Bars"),
  None("None"),
}

/** Tracks whether the selected open animation should still cover the player while media loads. */
data class VideoOpenAnimationState(
  val loadToken: Long = 0L,
  val isWaitingForVideo: Boolean = true,
)

/** Animation style for tab / screen navigation. */
enum class NavigationAnimStyle(
  val displayName: String,
) {
  Default("Fluid"),
  Depth("Depth"),
  FlipFade("Fade through"),
  Minimal("Soft fade"),
  None("None"),
}

// ────────────────────────────────────────────────────────────────────────────
// Controls enter / exit helpers
// ────────────────────────────────────────────────────────────────────────────

/**
 * Build an [EnterTransition] for controls that have a *horizontal* natural direction.
 *
 * @param offsetX  lambda that returns the initial horizontal pixel offset (same convention as
 *                 [slideInHorizontally]).  Ignored for styles that don't slide horizontally.
 */
fun buildControlsEnterH(
  style: ControlsAnimationStyle,
  reduceMotion: Boolean,
  enterMs: Int,
  offsetX: (fullWidth: Int) -> Int,
): EnterTransition =
  when {
    reduceMotion || style == ControlsAnimationStyle.None -> EnterTransition.None

    style == ControlsAnimationStyle.Minimal ->
      fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    style == ControlsAnimationStyle.Cinematic ->
      scaleIn(
        tween(durationMillis = enterMs, easing = LinearOutSlowInEasing),
        initialScale = 0.96f,
      ) +
        fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    style == ControlsAnimationStyle.FluidExpand ->
      scaleIn(
        tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
        initialScale = 0.95f,
      ) + fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    style == ControlsAnimationStyle.SpringBounce ->
      slideInHorizontally(
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f),
      ) { offsetX(it) / 3 } + fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    !reduceMotion ->
      slideInHorizontally(
        tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
      ) { offsetX(it) / 3 } +
        fadeIn(
          tween(durationMillis = enterMs, easing = LinearOutSlowInEasing),
        )

    else -> fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))
  }

fun buildControlsExitH(
  style: ControlsAnimationStyle,
  reduceMotion: Boolean,
  exitMs: Int,
  offsetX: (fullWidth: Int) -> Int,
): ExitTransition =
  when {
    reduceMotion || style == ControlsAnimationStyle.None -> ExitTransition.None

    style == ControlsAnimationStyle.Minimal ->
      fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    style == ControlsAnimationStyle.Cinematic ->
      scaleOut(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
        targetScale = 0.96f,
      ) +
        fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    style == ControlsAnimationStyle.FluidExpand ->
      scaleOut(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
        targetScale = 0.95f,
      ) + fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    style == ControlsAnimationStyle.SpringBounce ->
      slideOutHorizontally(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
      ) { offsetX(it) / 3 } +
        fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    !reduceMotion ->
      slideOutHorizontally(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
      ) { offsetX(it) / 3 } +
        fadeOut(
          tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
        )

    else -> fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))
  }

/**
 * Build an [EnterTransition] for controls that have a *vertical* natural direction.
 *
 * @param offsetY  lambda returning the initial vertical pixel offset.
 */
fun buildControlsEnterV(
  style: ControlsAnimationStyle,
  reduceMotion: Boolean,
  enterMs: Int,
  offsetY: (fullHeight: Int) -> Int,
): EnterTransition =
  when {
    reduceMotion || style == ControlsAnimationStyle.None -> EnterTransition.None

    style == ControlsAnimationStyle.Minimal ->
      fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    style == ControlsAnimationStyle.Cinematic ->
      scaleIn(
        tween(durationMillis = enterMs, easing = LinearOutSlowInEasing),
        initialScale = 0.96f,
      ) +
        fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    style == ControlsAnimationStyle.FluidExpand ->
      scaleIn(
        tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
        initialScale = 0.95f,
      ) + fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    style == ControlsAnimationStyle.SpringBounce ->
      slideInVertically(
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f),
      ) { offsetY(it) / 3 } + fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))

    !reduceMotion ->
      slideInVertically(
        tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
      ) { offsetY(it) / 3 } +
        fadeIn(
          tween(durationMillis = enterMs, easing = LinearOutSlowInEasing),
        )

    else -> fadeIn(tween(durationMillis = enterMs, easing = LinearOutSlowInEasing))
  }

fun buildControlsExitV(
  style: ControlsAnimationStyle,
  reduceMotion: Boolean,
  exitMs: Int,
  offsetY: (fullHeight: Int) -> Int,
): ExitTransition =
  when {
    reduceMotion || style == ControlsAnimationStyle.None -> ExitTransition.None

    style == ControlsAnimationStyle.Minimal ->
      fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    style == ControlsAnimationStyle.Cinematic ->
      scaleOut(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
        targetScale = 0.96f,
      ) +
        fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    style == ControlsAnimationStyle.FluidExpand ->
      scaleOut(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
        targetScale = 0.95f,
      ) + fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    style == ControlsAnimationStyle.SpringBounce ->
      slideOutVertically(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
      ) { offsetY(it) / 3 } +
        fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))

    !reduceMotion ->
      slideOutVertically(
        tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
      ) { offsetY(it) / 3 } +
        fadeOut(
          tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
        )

    else -> fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing))
  }

// ────────────────────────────────────────────────────────────────────────────
// Video-open animation overlay
// ────────────────────────────────────────────────────────────────────────────

/**
 * Draws a full-screen overlay that stays in place while media is loading, then plays the selected
 * [VideoOpenAnimation] once the video is ready. No-op when [style] is
 * [VideoOpenAnimation.Default] or [VideoOpenAnimation.None].
 */
@Composable
fun VideoOpenAnimationOverlay(
  style: VideoOpenAnimation,
  speedMultiplier: Float,
  animationState: VideoOpenAnimationState,
) {
  if (style == VideoOpenAnimation.Default || style == VideoOpenAnimation.None || AppMotion.playerReducedMotion()) return

  val durationMs = (220 * speedMultiplier).toInt().coerceIn(80, 320)

  key(animationState.loadToken) {
    var overlayVisible by remember { mutableStateOf(true) }

    LaunchedEffect(animationState.isWaitingForVideo) {
      overlayVisible = animationState.isWaitingForVideo
    }

    when (style) {
      VideoOpenAnimation.FadeDark -> {
        AnimatedVisibility(
          visible = overlayVisible,
          enter = EnterTransition.None,
          exit = fadeOut(tween(durationMillis = durationMs, easing = FastOutSlowInEasing)),
        ) {
          Box(
            Modifier
              .fillMaxSize()
              .background(Color.Black),
          )
        }
      }

      VideoOpenAnimation.ZoomBurst -> {
        AnimatedVisibility(
          visible = overlayVisible,
          enter = EnterTransition.None,
          exit =
            scaleOut(
              tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
              targetScale = 1.08f,
            ) + fadeOut(tween(durationMillis = durationMs, easing = FastOutSlowInEasing)),
        ) {
          Box(
            Modifier
              .fillMaxSize()
              .background(Color.Black),
          )
        }
      }

      VideoOpenAnimation.SlideUp -> {
        AnimatedVisibility(
          visible = overlayVisible,
          enter = EnterTransition.None,
          exit =
            slideOutVertically(
              tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
            ) { -it } + fadeOut(tween(durationMillis = durationMs, easing = FastOutSlowInEasing)),
        ) {
          Box(
            Modifier
              .fillMaxSize()
              .background(Color.Black),
          )
        }
      }

      VideoOpenAnimation.CinemaBars -> {
        // Two black bars that hold while loading, then shrink away once the video is ready.
        val barHeight by animateDpAsState(
          targetValue = if (overlayVisible) 96.dp else 0.dp,
          animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
          label = "cinema_bars",
        )
        if (overlayVisible || barHeight > 0.dp) {
          Box(Modifier.fillMaxSize()) {
            Box(
              Modifier
                .fillMaxWidth()
                .height(barHeight)
                .background(Color.Black)
                .align(Alignment.TopCenter),
            )
            Box(
              Modifier
                .fillMaxWidth()
                .height(barHeight)
                .background(Color.Black)
                .align(Alignment.BottomCenter),
            )
          }
        }
      }
    }
  }
}
