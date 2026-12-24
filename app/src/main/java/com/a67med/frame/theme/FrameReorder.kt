/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.ReorderFeedback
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
