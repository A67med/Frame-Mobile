/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt

/**
 * A header that moves with the finger: scrolling down folds it away before the list moves, and
 * scrolling up brings it back first. Its layout height really shrinks, so the list gets the space.
 *
 * A list that already fits on the screen never folds the header.
 */
@Stable
internal class CollapsingHeaderState(
  private val listCanScroll: () -> Boolean,
) {
  private var heightPx = 0

  /** From 0 (fully shown) down to minus the header height (folded away). */
  var offsetPx by mutableFloatStateOf(0f)
    private set

  fun onMeasured(height: Int) {
    heightPx = height
    if (offsetPx < -height) offsetPx = -height.toFloat()
  }

  fun expand() {
    offsetPx = 0f
  }

  /** Moves the header by a vertical scroll and returns the part of it that was used. */
  fun scrollBy(deltaY: Float): Float {
    // Folding gives the list room, which can make it fit. A header that started moving may finish.
    if (deltaY < 0f && offsetPx == 0f && !listCanScroll()) return 0f
    val previous = offsetPx
    offsetPx = (previous + deltaY).coerceIn(-heightPx.toFloat(), 0f)
    return offsetPx - previous
  }

  /** The resting position after the finger is lifted: never half a header. */
  fun restingOffset(): Float = if (offsetPx < -heightPx / 2f) -heightPx.toFloat() else 0f

  fun nestedScrollConnection(animate: Boolean): NestedScrollConnection =
    object : NestedScrollConnection {
      override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
      ): Offset = Offset(0f, scrollBy(available.y))

      override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
      ): Velocity {
        val target = restingOffset()
        if (animate && target != offsetPx) {
          AnimationState(offsetPx).animateTo(target) { offsetPx = value }
        }
        offsetPx = target
        return Velocity.Zero
      }
    }
}

internal fun ScrollableState.canScroll(): Boolean = canScrollForward || canScrollBackward

internal fun Modifier.collapsingHeader(state: CollapsingHeaderState): Modifier =
  clipToBounds().layout { measurable, constraints ->
    val header = measurable.measure(constraints)
    state.onMeasured(header.height)
    val offset = state.offsetPx.roundToInt()
    layout(header.width, header.height + offset) { header.place(0, offset) }
  }
