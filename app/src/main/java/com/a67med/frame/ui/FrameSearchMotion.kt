/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame.ui

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.gyrolet.mpvrx.ui.theme.AppMotion

private val LocalSearchTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }

@Composable
internal fun FrameSearchTransition(content: @Composable () -> Unit) {
  SharedTransitionLayout {
    CompositionLocalProvider(LocalSearchTransition provides this) { content() }
  }
}

@Composable
internal fun Modifier.searchSurfaceTransition(): Modifier {
  val shared = LocalSearchTransition.current ?: return this
  if (AppMotion.shouldReduceMotion()) return this
  val entry = LocalNavAnimatedContentScope.current
  return with(shared) {
    this@searchSurfaceTransition.sharedBounds(
      sharedContentState = rememberSharedContentState(key = "frame-home-search"),
      animatedVisibilityScope = entry,
      boundsTransform = { _, _ -> tween(210, easing = FastOutSlowInEasing) },
    )
  }
}

@Composable
internal fun Modifier.posterSharedElement(key: String?): Modifier {
  if (key.isNullOrBlank()) return this
  val shared = LocalSearchTransition.current ?: return this
  if (AppMotion.shouldReduceMotion()) return this
  val entry = LocalNavAnimatedContentScope.current
  return with(shared) {
    this@posterSharedElement.sharedBounds(
      sharedContentState = rememberSharedContentState(key = key),
      animatedVisibilityScope = entry,
      boundsTransform = { _, _ -> tween(260, easing = FastOutSlowInEasing) },
    )
  }
}
