/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.browser.components.ExpressiveScrollBar
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRemovableChip
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** How much there is, in which order, and in which view. Library and Music begin their lists with it. */
@Composable
internal fun FrameListTools(
  text: String,
  sortLabel: String,
  isAscending: Boolean,
  onSort: () -> Unit,
  modifier: Modifier = Modifier,
  /** Null where there is only one view. */
  isGrid: Boolean? = null,
  onSwitchView: () -> Unit = {},
) {
  val colors = FrameTheme.colors
  Row(modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(
      text,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    FrameGhostButton(onClick = onSort) {
      Icon(
        if (isAscending) Icons.RoundedFilled.ArrowUp else Icons.RoundedFilled.ArrowDown,
        contentDescription = "Sorted by",
        modifier = Modifier.size(15.dp),
      )
      Text(sortLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
    if (isGrid != null) {
      FrameIconButton(
        onClick = onSwitchView,
        icon = if (isGrid) Icons.RoundedFilled.ViewList else Icons.RoundedFilled.GridView,
        contentDescription = if (isGrid) "Show as a list" else "Show as a grid",
        containerColor = Color.Transparent,
        iconSize = 19.dp,
      )
    }
  }
}

internal fun frameGridPadding(bottom: Dp) = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = bottom)

/** A filter in use, as it is shown to the user. */
@Immutable
internal data class ShownFilter(
  val key: String,
  val label: String,
)

/** The filters in use. Each one says what it does and can be taken away on its own. */
@Composable
internal fun FrameActiveFilters(
  filters: List<ShownFilter>,
  onRemove: (String) -> Unit,
  onClear: () -> Unit,
) {
  val motion = frameMotion()
  // The last ones stay in place while the row closes.
  val kept = remember { arrayOf(filters) }
  if (filters.isNotEmpty()) kept[0] = filters
  val shown = kept[0]
  AnimatedVisibility(filters.isNotEmpty(), enter = motion.expand(), exit = motion.collapse()) {
    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items(shown, key = { it.key }) { FrameRemovableChip(it.label, { onRemove(it.key) }, frameItemMotion()) }
      if (shown.size > 1) {
        item(key = "clear") {
          FrameGhostButton(onClick = onClear, modifier = frameItemMotion()) { Text("Clear all", style = MaterialTheme.typography.labelLarge) }
        }
      }
    }
  }
}

/**
 * The bar at the edge of a long list. It shows while the list moves. Pulled, it runs through the whole
 * list and says where it is.
 */
@Composable
internal fun BoxScope.FrameScrollBar(
  bottom: Dp,
  /** Items before the first one that has a label. */
  firstItems: Int,
  listState: LazyListState? = null,
  gridState: LazyGridState? = null,
  label: (Int) -> String?,
) {
  val state: ScrollableState = listState ?: gridState ?: return
  if (!state.canScroll()) return
  ExpressiveScrollBar(
    listState = listState,
    gridState = gridState,
    dragLabelProvider = { label((it - firstItems).coerceAtLeast(0)) },
    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp, top = 6.dp, bottom = bottom + 6.dp),
  )
}

private val MONTHS: DateTimeFormatter = DateTimeFormatter.ofPattern("LLL yyyy")

/** The month of a time, as a [FrameScrollBar] shows it. */
internal fun monthOf(time: Long): String? = time.takeIf { it > 0 }?.let { MONTHS.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
