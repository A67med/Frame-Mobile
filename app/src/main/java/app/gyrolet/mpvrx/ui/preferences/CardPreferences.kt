/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.liquidglass.playerGlassContainerColor
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.ConnectedLayout
import app.gyrolet.mpvrx.ui.theme.rememberConnectedShape
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import com.a67med.frame.theme.FramePanelTitle
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme

internal val LocalInsidePreferenceCard = staticCompositionLocalOf { false }
internal const val SELECTED_PREFERENCE_TILE = "mpvrx-settings-selected-tile"

private data class PreferenceRowBounds(
  val top: Int,
  val bottom: Int,
  val selected: Boolean,
)

/**
 * A group of settings on one panel, with a line between neighbors. It looks like
 * [com.a67med.frame.theme.FramePanel] and also takes rows that come and go: one without height gets no line.
 */
@Composable
fun PreferenceCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val playerPanel = LocalPlayerSettingsPanel.current
  val line = with(LocalDensity.current) { 1.dp.toPx() }
  var rows by remember { mutableStateOf(emptyList<PreferenceRowBounds>()) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = if (playerPanel) 12.dp else 16.dp)
        .animateContentSize(AppMotion.IntSizeSpring),
  ) {
    val columnScope = this
    Layout(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(FrameRadius.PanelShape)
          .background(colors.surfacePanel)
          .border(1.dp, colors.borderSubtle, FrameRadius.PanelShape)
          .drawBehind {
            rows.forEachIndexed { index, row ->
              val top = row.top.toFloat()
              if (row.selected) drawRect(colors.selectedCapsule, Offset(0f, top), Size(size.width, (row.bottom - row.top).toFloat()))
              if (index > 0) drawLine(colors.divider, Offset(0f, top), Offset(size.width, top), line)
            }
          },
      content = {
        CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
          content(columnScope)
        }
      },
    ) { measurables, constraints ->
      val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
      val positions = IntArray(placeables.size)
      val bounds = ArrayList<PreferenceRowBounds>(placeables.size)
      var y = 0
      placeables.forEachIndexed { index, placeable ->
        positions[index] = y
        if (placeable.height == 0) return@forEachIndexed
        bounds += PreferenceRowBounds(y, y + placeable.height, selected = measurables[index].layoutId == SELECTED_PREFERENCE_TILE)
        y += placeable.height
      }
      if (rows != bounds) rows = bounds
      layout(constraints.maxWidth, y.coerceIn(constraints.minHeight, constraints.maxHeight)) {
        placeables.forEachIndexed { index, placeable -> placeable.placeRelative(0, positions[index]) }
      }
    }
  }
}

/**
 * A Material 3 Expressive preference section made from individually connected tiles.
 *
 * Unlike [PreferenceCard], this does not draw one large container behind every setting. Each
 * child owns its complete row and uses [ExpressivePreferenceTile] or the connected parameters on
 * a preference component. This keeps selected states full-width while preserving a clear visual
 * relationship between adjacent settings.
 */
@Composable
fun ExpressivePreferenceGroup(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val lowEnd = rememberLowEndDevice()
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .then(Modifier.animateContentSize(AppMotion.IntSizeSpring))
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
  )
}

/** A full-width tile whose outer and inner corners follow its position in a vertical group. */
@Composable
fun ExpressivePreferenceTile(
  index: Int,
  itemCount: Int,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  content: @Composable () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val containerColor by animateColorAsState(
    targetValue =
      playerGlassContainerColor(
        if (selected) frameColors.selectedCapsule else frameColors.surfacePanel,
        selected = selected,
      ),
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "expressivePreferenceTileColor",
  )
  val shape =
    rememberConnectedShape(
      index = index,
      itemCount = itemCount,
      layout = ConnectedLayout.Vertical,
      selected = selected,
    )
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = containerColor,
  ) {
    // The tile already owns the row surface and the 16dp group inset. Nested
    // ComposePreference rows (especially sliders) must not add another inset.
    CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
      content()
    }
  }
}

/**
 * A neutral per-preference Material 3 container for ComposePreference-backed rows.
 *
 * The external preference library renders interactive content without its own surface;
 * wrapping its existing interaction preserves the click/slider callbacks while matching
 * SwitchPreference and the other Expressive tiles. The parent section stays transparent.
 */
@Composable
fun ExpressivePreferenceItem(
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  // Standalone keeps its content shape; grouped selection is drawn by PreferenceCard.
  standalone: Boolean = false,
  content: @Composable () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val insideGroup = LocalInsidePreferenceCard.current
  val shape = if (insideGroup && !standalone) RectangleShape else MaterialTheme.shapes.large

  val color by animateColorAsState(
    // PreferenceCard paints both selected and unselected tiles at their measured connected
    // corners; a child surface must not override that geometry.
    targetValue =
      playerGlassContainerColor(
        when {
          insideGroup -> androidx.compose.ui.graphics.Color.Transparent
          selected -> frameColors.selectedCapsule
          else -> frameColors.surfacePanel
        },
        selected = selected,
      ),
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "preferenceItemColor",
  )
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (insideGroup && selected) Modifier.layoutId(SELECTED_PREFERENCE_TILE) else Modifier)
        .then(if (insideGroup) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 2.dp)),
    shape = shape,
    color = color,
  ) {
    content()
  }
}

/** A line between settings outside of a [PreferenceCard], which draws its own. */
@Composable
fun PreferenceDivider(modifier: Modifier = Modifier) {
  if (!LocalPlayerSettingsPanel.current && !LocalInsidePreferenceCard.current) {
    HorizontalDivider(
      modifier = modifier.padding(horizontal = 16.dp),
      color = FrameTheme.colors.divider,
    )
  }
}

/** Where a section stands on its page. The first one follows the title closely. */
enum class PreferenceSectionPosition { First, Middle, Last, Single }

/** The name of a group of settings, above its panel. */
@Composable
fun PreferenceSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  position: PreferenceSectionPosition = PreferenceSectionPosition.Single,
  topPadding: Dp = if (position == PreferenceSectionPosition.First) 8.dp else 22.dp,
) {
  FramePanelTitle(title, modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = 8.dp))
}
