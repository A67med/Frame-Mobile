/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.ReorderFeedback
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableCollectionItemScope

/** The grip of a row that can be moved. Screen readers get "Move up" and "Move down" instead of dragging. */
@Composable
internal fun ReorderableCollectionItemScope.FrameDragHandle(
  label: String,
  feedback: ReorderFeedback,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onMove: (up: Boolean) -> Unit,
  onDropped: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier
      .size(48.dp)
      .draggableHandle(
        interactionSource = feedback.interactions,
        onDragStarted = { feedback.start() },
        onDragStopped = onDropped,
      ).clearAndSetSemantics {
        contentDescription = "Move $label"
        role = Role.Button
        customActions =
          buildList {
            if (canMoveUp) {
              add(
                CustomAccessibilityAction("Move up") {
                  onMove(true)
                  true
                },
              )
            }
            if (canMoveDown) {
              add(
                CustomAccessibilityAction("Move down") {
                  onMove(false)
                  true
                },
              )
            }
          }
      },
    contentAlignment = Alignment.Center,
  ) {
    Icon(Icons.RoundedFilled.DragHandle, contentDescription = null, tint = FrameTheme.colors.textSecondary, modifier = Modifier.size(21.dp))
  }
}

/** The list with the item at [from] placed at [to]. Positions outside of the list change nothing. */
fun <T> List<T>.moved(
  from: Int,
  to: Int,
): List<T> {
  if (from !in indices || to !in indices || from == to) return this
  return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * A row that can be swiped away to either side. [content] puts the modifier on the row itself, so that screen readers
 * find the action there. It also learns when the row is off its place and must cover what is behind it.
 */
@Composable
internal fun FrameSwipeToRemove(
  enabled: Boolean,
  label: String,
  icon: AppIcon,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable (row: Modifier, isMoving: Boolean) -> Unit,
) {
  val colors = FrameTheme.colors
  // Not saved: a row that comes back through “Undo” starts in its place.
  val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled) { distance -> distance * 0.4f } }
  val scope = rememberCoroutineScope()
  val latestOnRemove by rememberUpdatedState(onRemove)
  SwipeToDismissBox(
    state = state,
    modifier = modifier,
    gesturesEnabled = enabled,
    onDismiss = {
      latestOnRemove()
      // Only seen when the row stays after all.
      scope.launch { state.reset() }
    },
    backgroundContent = {
      if (state.dismissDirection == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
      Box(
        Modifier.fillMaxSize().clip(FrameRadius.CardShape).background(colors.errorContainer).padding(horizontal = 20.dp),
        contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
      ) {
        Icon(icon, contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(21.dp))
      }
    },
  ) {
    val row =
      if (enabled) {
        Modifier.semantics {
          customActions =
            listOf(
              CustomAccessibilityAction(label) {
                latestOnRemove()
                true
              },
            )
        }
      } else {
        Modifier
      }
    content(row, state.dismissDirection != SwipeToDismissBoxValue.Settled)
  }
}
