/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.gyrolet.mpvrx.ui.theme.AppMotion

/**
 * The motion Frame's screens share. Anything that changes size or place uses a spring without
 * overshoot, so an interrupted change turns around from where it is; anything that only appears or
 * goes fades. With reduced motion, things change place at once and only short fades remain.
 */
@Immutable
class FrameMotion private constructor(
  val reduced: Boolean,
) {
  /** Swaps one content for another in the same place: a new filter result, a changed state. */
  fun swap(): ContentTransform =
    ContentTransform(
      targetContentEnter = if (reduced) fadeIn(tween(FAST)) else fadeIn(tween(NORMAL, delayMillis = 50)),
      initialContentExit = fadeOut(tween(FAST)),
      sizeTransform = SizeTransform(clip = false) { _, _ -> settle() },
    )

  /** Moves between neighbours in an order, such as two tabs. [forward] follows the reading direction. */
  fun slide(forward: Boolean): ContentTransform {
    if (reduced) return swap()
    val direction = if (forward) 1 else -1
    return ContentTransform(
      targetContentEnter = slideInHorizontally(tween(SLOW, easing = AppMotion.EnterEasing)) { direction * it / 8 } + fadeIn(tween(NORMAL)),
      initialContentExit = slideOutHorizontally(tween(NORMAL)) { -direction * it / 12 } + fadeOut(tween(FAST)),
      sizeTransform = SizeTransform(clip = false) { _, _ -> settle() },
    )
  }

  /** A block that opens under its heading and pushes the rest down. */
  fun expand(): EnterTransition =
    if (reduced) {
      fadeIn(tween(FAST)) + expandVertically(snap())
    } else {
      expandVertically(AppMotion.noBounce(520f), expandFrom = Alignment.Top) + fadeIn(tween(NORMAL))
    }

  fun collapse(): ExitTransition =
    if (reduced) {
      fadeOut(tween(FAST)) + shrinkVertically(snap())
    } else {
      shrinkVertically(AppMotion.noBounce(620f), shrinkTowards = Alignment.Top) + fadeOut(tween(FAST))
    }

  /** A chip or button joining a row. */
  fun join(): EnterTransition =
    if (reduced) {
      fadeIn(tween(FAST)) + expandHorizontally(snap())
    } else {
      expandHorizontally(AppMotion.noBounce(620f), expandFrom = Alignment.Start) + fadeIn(tween(NORMAL))
    }

  fun leave(): ExitTransition =
    if (reduced) {
      fadeOut(tween(FAST)) + shrinkHorizontally(snap())
    } else {
      shrinkHorizontally(AppMotion.noBounce(700f), shrinkTowards = Alignment.Start) + fadeOut(tween(FAST))
    }

  /** Something small that floats over content: a button, a badge. */
  fun appear(): EnterTransition =
    if (reduced) fadeIn(tween(FAST)) else fadeIn(tween(NORMAL)) + scaleIn(AppMotion.noBounce(620f), initialScale = 0.9f)

  fun disappear(): ExitTransition = if (reduced) fadeOut(tween(FAST)) else fadeOut(tween(FAST)) + scaleOut(tween(FAST), targetScale = 0.94f)

  /** A bar that rises from the edge it belongs to. */
  fun rise(): EnterTransition =
    if (reduced) fadeIn(tween(FAST)) else slideInVertically(AppMotion.noBounce(480f)) { it / 2 } + fadeIn(tween(NORMAL))

  fun sink(): ExitTransition =
    if (reduced) fadeOut(tween(FAST)) else slideOutVertically(AppMotion.noBounce(620f)) { it / 2 } + fadeOut(tween(FAST))

  fun <T> settle(): FiniteAnimationSpec<T> = if (reduced) snap() else AppMotion.noBounce(520f)

  fun <T> fade(): FiniteAnimationSpec<T> = tween(if (reduced) FAST else NORMAL)

  companion object {
    const val FAST = 120
    const val NORMAL = 220
    const val SLOW = 340

    private val Full = FrameMotion(reduced = false)
    private val Reduced = FrameMotion(reduced = true)

    fun of(reduced: Boolean): FrameMotion = if (reduced) Reduced else Full
  }
}

/** True inside the players when their own setting asks for less motion. */
val LocalLessMotion = staticCompositionLocalOf { false }

/** Follows the system setting and the app's own motion setting. */
@Composable
fun frameMotion(): FrameMotion = FrameMotion.of(LocalLessMotion.current || AppMotion.shouldReduceMotion())

/** Items of a list glide to their new place when it is sorted, filtered or edited. */
@Composable
fun LazyItemScope.frameItemMotion(): Modifier {
  val motion = frameMotion()
  if (motion.reduced) return Modifier
  return Modifier.animateItem(fadeInSpec = motion.fade(), placementSpec = AppMotion.noBounce(420f), fadeOutSpec = tween(FrameMotion.FAST))
}

@Composable
fun LazyGridItemScope.frameItemMotion(): Modifier {
  val motion = frameMotion()
  if (motion.reduced) return Modifier
  return Modifier.animateItem(fadeInSpec = motion.fade(), placementSpec = AppMotion.noBounce(420f), fadeOutSpec = tween(FrameMotion.FAST))
}
