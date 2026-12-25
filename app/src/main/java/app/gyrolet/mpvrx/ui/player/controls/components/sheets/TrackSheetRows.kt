/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.liquidglass.LocalPlayerGlassSurfaceActive
import app.gyrolet.mpvrx.ui.liquidglass.playerGlassContainerColor
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.theme.FrameCheckbox
import com.a67med.frame.theme.FrameRadioButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone

/**
 * Shared Material 3 Expressive state colors for player selection sheets.
 * No background panel behind whole option groups; each selectable row owns its surface.
 * A frosted sheet keeps its existing transparency without stacking another blur layer.
 */
@Composable
internal fun playerSheetSelectionColor(
  selected: Boolean,
  frosted: Boolean = LocalPlayerGlassSurfaceActive.current,
): Color {
  val colors = MaterialTheme.colorScheme
  val color =
    when {
      selected -> colors.secondaryContainer
      frosted -> colors.surfaceContainerLow
      else -> colors.surfaceContainerHigh
    }
  return playerGlassContainerColor(color, selected = selected, frosted = frosted)
}

/** Every player option gets its own animated Material 3 state surface. */
@Composable
internal fun animatedPlayerSheetSelectionColorState(
  selected: Boolean,
  frosted: Boolean = LocalPlayerGlassSurfaceActive.current,
  label: String = "playerOptionSelection",
  pressed: Boolean = false,
  enabled: Boolean = true,
): State<Color> {
  val reduceMotion = AppMotion.playerReducedMotion()
  val baseColor = playerSheetSelectionColor(selected, frosted)
  return animateColorAsState(
    targetValue =
      if (pressed && enabled) {
        androidx.compose.ui.graphics
          .lerp(baseColor, MaterialTheme.colorScheme.primary, 0.10f)
      } else {
        baseColor
      },
    animationSpec = if (reduceMotion) snap() else AppMotion.Effect.Color,
    label = label,
  )
}

@Composable
internal fun animatedPlayerSheetSelectionColor(
  selected: Boolean,
  frosted: Boolean = LocalPlayerGlassSurfaceActive.current,
  label: String = "playerOptionSelection",
  pressed: Boolean = false,
  enabled: Boolean = true,
): Color = animatedPlayerSheetSelectionColorState(selected, frosted, label, pressed, enabled).value

/**
 * Draws the animated selection background directly in the draw phase,
 * avoiding recomposition of children during selection color animations.
 */
@Composable
internal fun Modifier.animatedPlayerSheetBackground(
  selected: Boolean,
  shape: Shape = MaterialTheme.shapes.medium,
  frosted: Boolean = LocalPlayerGlassSurfaceActive.current,
  label: String = "playerOptionSelection",
): Modifier {
  val colorState = animatedPlayerSheetSelectionColorState(selected, frosted, label)
  return this
    .clip(shape)
    .drawBehind {
      drawRect(colorState.value)
    }
}

/** One choice in a panel of the player: a track, a language or an output. */
@Composable
internal fun PanelChoiceRow(
  title: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  facts: String = "",
  /** Says more than that the row is selected, such as which of two subtitles is the main one. */
  label: String? = null,
  enabled: Boolean = true,
  /** Several rows can be chosen together. */
  isCheckbox: Boolean = false,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = FrameTheme.colors
  val haptics = rememberAppHaptics()
  val interactionSource = remember { MutableInteractionSource() }
  val choose = {
    haptics.selection(!selected || !isCheckbox)
    onClick()
  }
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.985f)
        .clip(FrameRadius.CardShape)
        .then(
          if (isCheckbox) {
            Modifier.toggleable(selected, interactionSource, indication = null, enabled = enabled, role = Role.Checkbox) { choose() }
          } else {
            Modifier.selectable(selected, interactionSource, indication = null, enabled = enabled, role = Role.RadioButton) { choose() }
          },
        ),
    shape = FrameRadius.CardShape,
    color = if (selected) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (selected) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      if (isCheckbox) FrameCheckbox(checked = selected, onCheckedChange = null, enabled = enabled) else FrameRadioButton(selected = selected, onClick = null, enabled = enabled)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
          Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color =
              when {
                !enabled -> colors.textTertiary
                selected -> colors.iconActive
                else -> colors.textPrimary
              },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (label != null) FrameStatusLabel(label, FrameTone.ACCENT)
        }
        if (facts.isNotEmpty()) {
          Text(
            text = facts,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) colors.textSecondary else colors.textTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      actions()
    }
  }
}

/** Something that is running, or that came to a stop, with what can be done about it. */
@Composable
internal fun PanelStateCard(
  title: String,
  detail: String,
  modifier: Modifier = Modifier,
  /** From 0 to 1, or null when there is no progress to show. */
  fraction: Float? = null,
  isProblem: Boolean = false,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = FrameTheme.colors
  val progress by animateFloatAsState(
    targetValue = fraction?.coerceIn(0f, 1f) ?: 0f,
    animationSpec = if (AppMotion.playerReducedMotion()) snap() else AppMotion.noBounce(420f),
    label = "panel_progress",
  )
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = FrameRadius.CardShape,
    color = if (isProblem) colors.surfacePanel else colors.selectedCapsule,
    border = BorderStroke(1.dp, if (isProblem) colors.error.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(PlayerPanelTokens.inset),
      verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
        Column(
          modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
          if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (isProblem) colors.error else colors.textSecondary)
          }
        }
        actions()
      }
      if (fraction != null) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
          color = colors.progressActive,
          trackColor = colors.progressTrack,
          drawStopIndicator = {},
        )
      }
    }
  }
}

@Composable
internal fun SidePanelQuickPill(
  icon: AppIcon,
  label: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  Surface(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = PlayerPanelTokens.pill)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.985f)
        .clip(FrameRadius.CapsuleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          onClick = onClick,
        ),
    shape = FrameRadius.CapsuleShape,
    color = colors.surfacePanel,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(PlayerPanelTokens.actionIcon),
        tint = if (enabled) colors.iconPrimary else colors.textTertiary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (enabled) colors.textPrimary else colors.textTertiary,
        maxLines = 1,
      )
    }
  }
}

@Composable
internal fun SidePanelFilterCapsule(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  enabled: Boolean = true,
  /** [Role.Checkbox] for one that is switched on and off by itself. */
  role: Role = Role.Tab,
) {
  val colors = FrameTheme.colors
  Surface(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = PlayerPanelTokens.pill)
        .clip(FrameRadius.CapsuleShape)
        .then(
          if (role == Role.Checkbox) {
            Modifier.toggleable(value = selected, enabled = enabled, role = role, onValueChange = { onClick() })
          } else {
            Modifier.selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
          },
        ),
    shape = FrameRadius.CapsuleShape,
    color = if (selected) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (selected) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle),
  ) {
    Box(
      modifier = Modifier.padding(PlayerPanelTokens.rowPadding),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        ),
        color =
          when {
            !enabled -> colors.textTertiary
            selected -> colors.iconActive
            else -> colors.textSecondary
          },
        maxLines = 1,
      )
    }
  }
}
