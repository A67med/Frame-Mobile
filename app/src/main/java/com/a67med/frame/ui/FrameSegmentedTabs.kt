/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Animated Segmented Tab Selector for Library & Music.
 */

package com.a67med.frame.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.theme.AppMotion
import com.a67med.frame.theme.FrameTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/**
 * Segmented pill tab selector with a smoothly sliding and width-interpolating active indicator.
 *
 * Supports both discrete tab clicks (Library: Movies, TV Shows, History) and continuous
 * swipe synchronization (Music: Songs, Albums, Playlists, ...), while preserving exact
 * Frame typography, pill geometry, accessibility roles, and theme compatibility across
 * Frame, Frame Black, and Material You.
 */
@Composable
fun <T> FrameSegmentedTabsRow(
  items: List<T>,
  selectedIndex: Int,
  labelSelector: @Composable (T) -> String,
  onSelect: (Int, T) -> Unit,
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  continuousPosition: Float? = null,
  isSwiping: Boolean = false,
) {
  if (items.isEmpty()) return

  val frameColors = FrameTheme.colors
  val materialColors = MaterialTheme.colorScheme
  val reduceMotion = AppMotion.shouldReduceMotion()
  val density = LocalDensity.current
  val scrollState = rememberScrollState()
  val safeSelected = selectedIndex.coerceIn(0, items.lastIndex)
  val spacingPx = with(density) { 8.dp.roundToPx() }
  val direction = LocalLayoutDirection.current
  val paddingPx = with(density) { (contentPadding.calculateStartPadding(direction) + contentPadding.calculateEndPadding(direction)).roundToPx() }

  val animatedDiscretePos by animateFloatAsState(
    targetValue = safeSelected.toFloat(),
    animationSpec =
      if (reduceMotion) {
        snap()
      } else {
        spring(dampingRatio = 0.86f, stiffness = 520f)
      },
    label = "frame_segmented_tab_pos",
  )

  val activePosition =
    when {
      reduceMotion -> safeSelected.toFloat()
      continuousPosition != null && isSwiping -> continuousPosition.coerceIn(0f, items.lastIndex.toFloat())
      continuousPosition != null -> {
        // When pager animates programmatically (e.g. tab click), continuousPosition moves smoothly;
        // if pager snapped immediately (e.g. NavigationAnimStyle.None), animatedDiscretePos still glides.
        val clamped = continuousPosition.coerceIn(0f, items.lastIndex.toFloat())
        if (kotlin.math.abs(clamped - safeSelected.toFloat()) > 0.005f) clamped else animatedDiscretePos
      }
      else -> animatedDiscretePos
    }

  val measuredBoundsHolder = remember(items.size) { arrayOfNulls<Pair<Int, Int>>(items.size) }
  val drawMetrics = remember(items.size) { FloatArray(2 + items.size) }

  // The chosen tab comes into view together with the margin beside it, once the row has been measured.
  LaunchedEffect(safeSelected, items.size, paddingPx) {
    val viewport = snapshotFlow { scrollState.viewportSize }.first { it > 0 }
    val (tabStart, tabWidth) = measuredBoundsHolder.getOrNull(safeSelected) ?: return@LaunchedEffect
    val tabEnd = tabStart + tabWidth + paddingPx
    val currentScroll = scrollState.value
    val targetScroll =
      when {
        tabStart < currentScroll -> tabStart
        tabEnd > currentScroll + viewport -> tabEnd - viewport
        else -> currentScroll
      }.coerceIn(0, scrollState.maxValue)
    if (targetScroll != currentScroll) {
      if (reduceMotion) scrollState.scrollTo(targetScroll) else scrollState.animateScrollTo(targetScroll)
    }
  }

  val labels = items.map { labelSelector(it) }

  Box(
    modifier =
      modifier
        .horizontalScroll(scrollState)
        .padding(contentPadding)
        .selectableGroup(),
  ) {
    Layout(
      content = {
        // 0..N-1: Unselected pill backgrounds (clickable + Tab semantics)
        items.forEachIndexed { index, item ->
          val isSelected = index == safeSelected
          val interactionSource = remember(index) { MutableInteractionSource() }
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(frameColors.surfacePanel)
                .border(1.dp, frameColors.borderSubtle, CircleShape)
                .selectable(
                  selected = isSelected,
                  interactionSource = interactionSource,
                  indication = null,
                  role = Role.Tab,
                  onClick = { onSelect(index, item) },
                ),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = labels[index],
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = frameColors.textPrimary,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            )
          }
        }

        // N: Sliding selected capsule indicator
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(materialColors.primary),
        )

        // N+1..2N: Crisp onPrimary foreground text clipped to the sliding indicator bounds
        items.forEachIndexed { index, _ ->
          Box(
            modifier =
              Modifier
                .clearAndSetSemantics {}
                .drawWithContent {
                  val indLeft = drawMetrics[0]
                  val indWidth = drawMetrics[1]
                  val tabLeft = drawMetrics[2 + index]
                  val (left, right) =
                    if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                      val indRightFromEnd = indLeft + indWidth
                      val rtlLeft = (size.width - (indRightFromEnd - tabLeft)).coerceAtLeast(0f)
                      val rtlRight = (size.width - (indLeft - tabLeft)).coerceAtMost(size.width)
                      rtlLeft to rtlRight
                    } else {
                      (indLeft - tabLeft).coerceAtLeast(0f) to (indLeft + indWidth - tabLeft).coerceAtMost(size.width)
                    }
                  if (right > left) {
                    clipRect(left = left, top = 0f, right = right, bottom = size.height) {
                      this@drawWithContent.drawContent()
                    }
                  }
                },
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = labels[index],
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = materialColors.onPrimary,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            )
          }
        }
      },
    ) { measurables, constraints ->
      val count = items.size
      val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = constraints.maxHeight)
      val basePlaceables = (0 until count).map { i -> measurables[i].measure(loose) }

      val bounds = ArrayList<Pair<Int, Int>>(count)
      var cursorX = 0
      var maxH = 0
      for (i in 0 until count) {
        val p = basePlaceables[i]
        val entry = cursorX to p.width
        bounds.add(entry)
        measuredBoundsHolder[i] = entry
        drawMetrics[2 + i] = cursorX.toFloat()
        cursorX += p.width
        if (i < count - 1) cursorX += spacingPx
        if (p.height > maxH) maxH = p.height
      }

      val i0 = floor(activePosition).toInt().coerceIn(0, count - 1)
      val i1 = ceil(activePosition).toInt().coerceIn(0, count - 1)
      val frac = (activePosition - i0).coerceIn(0f, 1f)
      val left0 = bounds[i0].first.toFloat()
      val width0 = bounds[i0].second.toFloat()
      val left1 = bounds[i1].first.toFloat()
      val width1 = bounds[i1].second.toFloat()
      val indLeft = left0 + (left1 - left0) * frac
      val indWidth = (width0 + (width1 - width0) * frac).coerceAtLeast(1f)
      drawMetrics[0] = indLeft
      drawMetrics[1] = indWidth

      val indicatorPlaceable =
        measurables[count].measure(
          Constraints.fixed(indWidth.roundToInt().coerceAtLeast(1), maxH.coerceAtLeast(1)),
        )
      val overlayPlaceables =
        (0 until count).map { i ->
          measurables[count + 1 + i].measure(
            Constraints.fixed(bounds[i].second, maxH),
          )
        }

      layout(cursorX.coerceAtLeast(constraints.minWidth), maxH.coerceAtLeast(constraints.minHeight)) {
        for (i in 0 until count) {
          val p = basePlaceables[i]
          p.placeRelative(x = bounds[i].first, y = (maxH - p.height) / 2)
        }
        indicatorPlaceable.placeRelative(x = indLeft.roundToInt(), y = 0)
        for (i in 0 until count) {
          overlayPlaceables[i].placeRelative(x = bounds[i].first, y = 0)
        }
      }
    }
  }
}
