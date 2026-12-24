/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icons

/** The frame of every screen opened from a tab: back, title, actions, messages and system bar space. */
@Composable
fun FrameScreen(
  title: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  /** Gives the bar its own ground once content scrolls under it. */
  isScrolled: Boolean = false,
  snackbar: SnackbarHostState? = null,
  selection: FrameSelection? = null,
  floatingAction: @Composable () -> Unit = {},
  actions: @Composable RowScope.() -> Unit = {},
  content: @Composable (PaddingValues) -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  Scaffold(
    modifier = modifier,
    containerColor = colors.background,
    contentColor = colors.textPrimary,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { if (snackbar != null) SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
    floatingActionButton = floatingAction,
    topBar = {
      val ground by animateColorAsState(
        if (isScrolled || selection != null) colors.surfaceSecondary else colors.background,
        motion.fade(),
        label = "topBarGround",
      )
      AnimatedContent(
        targetState = selection != null,
        transitionSpec = { motion.swap() },
        modifier = Modifier.background(ground),
        label = "topBar",
      ) { selecting ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
              .heightIn(min = FrameSizes.TopBarHeight)
              .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (selecting && selection != null) {
            FrameSelectionTools(selection, ground)
          } else {
            FrameIconButton(onBack, Icons.RoundedFilled.ArrowBack, "Back", containerColor = ground)
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
              Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
              )
              if (!subtitle.isNullOrBlank()) {
                Text(
                  subtitle,
                  style = MaterialTheme.typography.labelMedium,
                  color = colors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            actions()
          }
        }
      }
    },
    content = content,
  )
  if (selection != null) BackHandler(onBack = selection.onClear)
}

/** The inside of a bar while selecting: how many are chosen and what can be done with them. */
@Composable
fun RowScope.FrameSelectionTools(
  selection: FrameSelection,
  containerColor: Color,
) {
  FrameIconButton(selection.onClear, Icons.RoundedFilled.Close, "Stop selecting", containerColor = containerColor)
  Text(
    "${selection.count} selected",
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.SemiBold,
    color = FrameTheme.colors.textPrimary,
    modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
  )
  selection.actions(this)
}

/** Replaces the title with what can be done to the chosen items. Back leaves selecting first. */
class FrameSelection(
  val count: Int,
  val onClear: () -> Unit,
  val actions: @Composable RowScope.() -> Unit,
)

/** Space for a list between a [FrameScreen] bar and the system navigation. */
@Composable
fun frameListPadding(
  bars: PaddingValues,
  horizontal: Dp = 16.dp,
  top: Dp = 6.dp,
  bottom: Dp = 32.dp,
): PaddingValues =
  PaddingValues(
    start = horizontal,
    end = horizontal,
    top = bars.calculateTopPadding() + top,
    bottom = bottom + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
  )
