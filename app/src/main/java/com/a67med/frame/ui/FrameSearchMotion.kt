/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame.ui

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.gyrolet.mpvrx.ui.theme.AppMotion
import java.util.UUID

private val LocalSearchTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** For every picture the place that was touched last, as only that one flies to the page it opens. */
private val LocalPictureOwners = staticCompositionLocalOf<SnapshotStateMap<String, String>?> { null }

@Composable
internal fun FrameSearchTransition(content: @Composable () -> Unit) {
  val owners = remember { mutableStateMapOf<String, String>() }
  SharedTransitionLayout {
    CompositionLocalProvider(LocalSearchTransition provides this, LocalPictureOwners provides owners) { content() }
  }
}

@Composable
internal fun Modifier.searchSurfaceTransition(): Modifier = sharedPicture("frame-home-search", 210)

@Composable
internal fun Modifier.settingsSearchSurfaceTransition(): Modifier = sharedPicture("frame-settings-search", 210)

/** The picture at the head of a page. A picture in a list uses [rememberPictureFlight] instead. */
@Composable
internal fun Modifier.posterSharedElement(key: String?): Modifier = if (key.isNullOrBlank()) this else sharedPicture(key, 260)

/**
 * Lets the picture of a card or row fly to the page that it opens, and back again.
 *
 * The same movie can be in several rows and on two tabs at once. If all of them took part, they would pull at the same
 * picture and the screen would never stop drawing. So a place joins in only once it was touched.
 */
@Composable
internal fun rememberPictureFlight(key: String?): PictureFlight {
  val owners = LocalPictureOwners.current
  if (key.isNullOrBlank() || owners == null || AppMotion.shouldReduceMotion()) return PictureFlight.None
  val place = rememberSaveable(key) { UUID.randomUUID().toString() }
  val flies by remember(owners, key, place) { derivedStateOf { owners[key] == place } }
  val card =
    Modifier.pointerInput(owners, key, place) {
      awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        owners[key] = place
      }
    }
  return PictureFlight(card, if (flies) Modifier.posterSharedElement(key) else Modifier)
}

/** [card] belongs on all that can be touched, [picture] on the artwork in it. */
internal class PictureFlight(
  val card: Modifier,
  val picture: Modifier,
) {
  companion object {
    val None = PictureFlight(Modifier, Modifier)
  }
}

@Composable
private fun Modifier.sharedPicture(
  key: String,
  millis: Int,
): Modifier {
  val shared = LocalSearchTransition.current ?: return this
  if (AppMotion.shouldReduceMotion()) return this
  val entry = LocalNavAnimatedContentScope.current
  return with(shared) {
    this@sharedPicture.sharedBounds(
      sharedContentState = rememberSharedContentState(key = key),
      animatedVisibilityScope = entry,
      boundsTransform = { _, _ -> tween(millis, easing = FastOutSlowInEasing) },
    )
  }
}
