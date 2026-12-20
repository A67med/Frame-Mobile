/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unified Floating Action Button & Adaptive Positioning System.
 */

package com.a67med.frame.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared visual & spacing tokens for Frame's primary floating action controls
 * (Music Shuffle / New Playlist and Library Smart Resume).
 */
object FrameFloatingButtonDefaults {
  val Height: Dp = 52.dp
  val CornerRadius: Dp = 26.dp
  val IconSize: Dp = 20.dp
  val IconTextSpacing: Dp = 10.dp

  // (Height 52.dp - IconSize 20.dp) / 2 == 16.dp, keeping the icon completely stationary
  // while the pill collapses smoothly into a 52x52 circle.
  val ExtendedStartPadding: Dp = 16.dp
  val ExtendedEndPadding: Dp = 20.dp
  val EndMargin: Dp = 16.dp
  val BottomMargin: Dp = 16.dp
  val ShadowElevation: Dp = 6.dp
  val CollapseThreshold: Dp = 44.dp
  val FlingCollapseThreshold: Dp = 72.dp
  val ExpandThreshold: Dp = 28.dp
  val TopPullExpandThreshold: Dp = 12.dp
}

/**
 * Pure calculation for the resting bottom clearance of Frame's floating action buttons
 * above the bottom Navigation Bar / Navigation Island and optional Music Mini Player.
 */
internal fun computeFrameFloatingButtonBottomOffset(
  safeBottomInset: Dp,
  isStandardNavBar: Boolean,
  isMiniPlayerVisible: Boolean,
  miniPlayerHeight: Dp,
  isMiniPlayerBesideNavigation: Boolean,
): Dp {
  val navTop =
    if (isStandardNavBar) {
      FrameSizes.NavBarHeight
    } else {
      FrameSizes.NavIslandHeight + FrameSizes.NavIslandBottom
    }
  val effectiveMiniHeight = miniPlayerHeight.coerceAtLeast(FrameSizes.MiniPlayerHeight)
  val miniTop =
    when {
      !isMiniPlayerVisible -> 0.dp
      isMiniPlayerBesideNavigation -> 12.dp + effectiveMiniHeight
      isStandardNavBar -> FrameSizes.NavBarHeight + effectiveMiniHeight
      else -> FrameSizes.NavIslandClearance + effectiveMiniHeight
    }
  return safeBottomInset + maxOf(navTop, miniTop) + FrameFloatingButtonDefaults.BottomMargin
}

@Composable
fun rememberFrameFloatingButtonBottomOffset(): Dp {
  val density = LocalDensity.current
  val reduceMotion = AppMotion.shouldReduceMotion()
  val safeBottomInset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
  val targetBottom =
    computeFrameFloatingButtonBottomOffset(
      safeBottomInset = safeBottomInset,
      isStandardNavBar = NavigationBarState.isStandardNavBar,
      isMiniPlayerVisible = NavigationBarState.isMiniPlayerVisible,
      miniPlayerHeight = NavigationBarState.miniPlayerHeight,
      isMiniPlayerBesideNavigation = NavigationBarState.isMiniPlayerBesideNavigation,
    )
  val animatedBottom by animateDpAsState(
    targetValue = targetBottom,
    animationSpec =
      if (reduceMotion) {
        snap()
      } else {
        spring(
          dampingRatio = Spring.DampingRatioNoBouncy,
          stiffness = 500f,
        )
      },
    label = "frame_fab_bottom_clearance",
  )
  return animatedBottom
}

/**
 * Shared bottom-end placement modifier used by both Music and Library floating controls
 * so they share identical bottom/end alignment, insets, and Mini Player adaptation.
 */
@Composable
fun Modifier.frameFloatingButtonPlacement(): Modifier =
  this
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
    .padding(
      end = FrameFloatingButtonDefaults.EndMargin,
      bottom = rememberFrameFloatingButtonBottomOffset(),
    )

/**
 * Pure scroll-direction hysteresis state machine for scroll-aware FAB collapse/expansion.
 * Uses only actually-consumed vertical scroll deltas so horizontal pager swipes and
 * non-scrollable short lists never flicker the button.
 */
@Stable
class ScrollAwareFabController(
  private val collapseThresholdPx: Float,
  private val flingCollapseThresholdPx: Float,
  private val expandThresholdPx: Float,
  private val topPullExpandThresholdPx: Float,
) {
  var extended by mutableStateOf(true)
    internal set

  private var accumulatedDeltaPx: Float = 0f

  fun reset() {
    extended = true
    accumulatedDeltaPx = 0f
  }

  fun onAtTop() {
    if (!extended) {
      extended = true
    }
    accumulatedDeltaPx = 0f
  }

  fun onVerticalPostScroll(
    consumedY: Float,
    availableY: Float,
    isUserInput: Boolean,
  ) {
    // Pulling down while already at top ensures the extended pill is restored.
    if (abs(consumedY) < 0.5f) {
      if (isUserInput && availableY > topPullExpandThresholdPx) {
        extended = true
        accumulatedDeltaPx = 0f
      }
      return
    }

    // Direction reversal restarts accumulation to avoid jitter.
    if ((consumedY < 0f && accumulatedDeltaPx > 0f) || (consumedY > 0f && accumulatedDeltaPx < 0f)) {
      accumulatedDeltaPx = 0f
    }
    accumulatedDeltaPx += consumedY

    val activeCollapseThreshold = if (isUserInput) collapseThresholdPx else flingCollapseThresholdPx
    if (accumulatedDeltaPx <= -activeCollapseThreshold && extended) {
      extended = false
      accumulatedDeltaPx = 0f
    } else if (accumulatedDeltaPx >= expandThresholdPx && !extended) {
      extended = true
      accumulatedDeltaPx = 0f
    }
  }

  val nestedScrollConnection: NestedScrollConnection =
    object : NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        onVerticalPostScroll(
          consumedY = consumed.y,
          availableY = available.y,
          isUserInput = source == NestedScrollSource.UserInput,
        )
        return Offset.Zero
      }
    }
}

@Composable
fun rememberScrollAwareFabState(
  resetKey: Any?,
  canScrollBackward: Boolean = true,
): ScrollAwareFabController {
  val density = LocalDensity.current
  val controller =
    remember(density) {
      with(density) {
        ScrollAwareFabController(
          collapseThresholdPx = FrameFloatingButtonDefaults.CollapseThreshold.toPx(),
          flingCollapseThresholdPx = FrameFloatingButtonDefaults.FlingCollapseThreshold.toPx(),
          expandThresholdPx = FrameFloatingButtonDefaults.ExpandThreshold.toPx(),
          topPullExpandThresholdPx = FrameFloatingButtonDefaults.TopPullExpandThreshold.toPx(),
        )
      }
    }

  LaunchedEffect(resetKey) {
    controller.reset()
  }

  LaunchedEffect(canScrollBackward) {
    if (!canScrollBackward) {
      controller.onAtTop()
    }
  }

  return controller
}

/**
 * Unified Frame floating action button supporting smooth scroll-aware transitions between
 * extended pill and compact circular icon modes while keeping the icon stationary and
 * preserving accessibility semantics in both states.
 */
@Composable
fun FrameFloatingActionButton(
  icon: AppIcon,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  contentDescription: String = label,
  extended: Boolean = true,
  iconTint: Color = FrameTheme.colors.textPrimary,
) {
  val frameColors = FrameTheme.colors
  val reduceMotion = AppMotion.shouldReduceMotion()
  val interactionSource = remember { MutableInteractionSource() }
  val expandFraction by animateFloatAsState(
    targetValue = if (extended) 1f else 0f,
    animationSpec =
      if (reduceMotion) {
        snap()
      } else {
        spring(
          dampingRatio = Spring.DampingRatioNoBouncy,
          stiffness = 520f,
        )
      },
    label = "frame_fab_expand_fraction",
  )

  Surface(
    modifier =
      modifier
        .height(FrameFloatingButtonDefaults.Height)
        .appPressFeedback(interactionSource, enabled = true, pressedScale = 0.94f, reduceMotion = reduceMotion)
        .semantics(mergeDescendants = true) {
          this.contentDescription = contentDescription
          role = Role.Button
        },
    shape = CircleShape,
    color = frameColors.surfacePanel,
    contentColor = frameColors.textPrimary,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    shadowElevation = FrameFloatingButtonDefaults.ShadowElevation,
  ) {
    Box(
      modifier =
        Modifier
          .clip(CircleShape)
          .clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = onClick,
          ),
      contentAlignment = Alignment.CenterStart,
    ) {
      FrameFloatingButtonInnerContent(
        icon = icon,
        label = label,
        expandFraction = expandFraction,
        iconTint = iconTint,
        textColor = frameColors.textPrimary,
      )
    }
  }
}

@Composable
internal fun FrameFloatingButtonInnerContent(
  icon: AppIcon,
  label: String,
  expandFraction: Float,
  iconTint: Color,
  textColor: Color,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val collapsedSizePx = with(density) { FrameFloatingButtonDefaults.Height.roundToPx() }
  val startPadPx = with(density) { FrameFloatingButtonDefaults.ExtendedStartPadding.roundToPx() }
  val endPadPx = with(density) { FrameFloatingButtonDefaults.ExtendedEndPadding.roundToPx() }
  val gapPx = with(density) { FrameFloatingButtonDefaults.IconTextSpacing.roundToPx() }
  val labelAlpha = ((expandFraction - 0.25f) / 0.75f).coerceIn(0f, 1f)

  Layout(
    modifier = modifier.height(FrameFloatingButtonDefaults.Height),
    content = {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(FrameFloatingButtonDefaults.IconSize).clearAndSetSemantics {},
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = textColor,
        maxLines = 1,
        softWrap = false,
        modifier =
          Modifier
            .graphicsLayer {
              alpha = labelAlpha
              translationX = -(1f - expandFraction) * 6.dp.toPx()
            }
            .clearAndSetSemantics {},
      )
    },
  ) { measurables, constraints ->
    val loose = Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = collapsedSizePx)
    val iconPlaceable = measurables[0].measure(loose)
    val textPlaceable = measurables[1].measure(loose)

    val extendedWidth = (startPadPx + iconPlaceable.width + gapPx + textPlaceable.width + endPadPx).coerceAtLeast(collapsedSizePx)
    val width =
      (collapsedSizePx + (extendedWidth - collapsedSizePx) * expandFraction)
        .roundToInt()
        .coerceIn(collapsedSizePx, constraints.maxWidth.coerceAtLeast(collapsedSizePx))

    layout(width, collapsedSizePx) {
      val iconY = (collapsedSizePx - iconPlaceable.height) / 2
      iconPlaceable.placeRelative(x = startPadPx, y = iconY)
      if (expandFraction > 0.01f) {
        val textX = startPadPx + iconPlaceable.width + gapPx
        val textY = (collapsedSizePx - textPlaceable.height) / 2
        textPlaceable.placeRelative(x = textX, y = textY)
      }
    }
  }
}
