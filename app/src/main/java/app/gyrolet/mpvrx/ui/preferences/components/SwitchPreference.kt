/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.preferences.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.components.LocalCompactSheetControls
import app.gyrolet.mpvrx.ui.components.IconSwitch
import app.gyrolet.mpvrx.ui.preferences.LocalInsidePreferenceCard
import app.gyrolet.mpvrx.ui.preferences.LocalPlayerSettingsPanel
import app.gyrolet.mpvrx.ui.preferences.playerSettingAvailability
import app.gyrolet.mpvrx.ui.preferences.playerSettingSummary
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.ConnectedLayout
import app.gyrolet.mpvrx.ui.theme.animatedConnectedContainerColor
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.theme.rememberConnectedShape
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.theme.FrameTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SwitchPreference(
  value: Boolean,
  onValueChange: (Boolean) -> Unit,
  title: @Composable () -> Unit,
  summary: @Composable (() -> Unit)? = null,
  icon: @Composable (() -> Unit)? = null,
  enabled: Boolean = true,
  titleStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
  summaryStyle: TextStyle = MaterialTheme.typography.bodySmall,
  switchModifier: Modifier = Modifier,
  modifier: Modifier = Modifier,
  groupIndex: Int? = null,
  groupSize: Int? = null,
  compact: Boolean = LocalPlayerSettingsPanel.current || LocalCompactSheetControls.current,
) {
  val availability = playerSettingAvailability(modifier)
  if (!availability.visible) return
  val canChange = enabled && availability.enabled
  val effectiveSummary = playerSettingSummary(availability, enabled, summary)
  require((groupIndex == null) == (groupSize == null)) {
    "groupIndex and groupSize must either both be set or both be null"
  }
  if (groupIndex != null && groupSize != null) {
    require(groupSize > 0 && groupIndex in 0 until groupSize) {
      "groupIndex ($groupIndex) must be within groupSize ($groupSize)"
    }
  }
  val lowEnd = rememberLowEndDevice()
  val haptics = rememberAppHaptics()
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val updateValue: (Boolean) -> Unit = { checked ->
    if (canChange && checked != value) {
      onValueChange(checked)
      haptics.selection(checked)
    }
  }
  val frameColors = FrameTheme.colors
  val insideConnectedCard = LocalInsidePreferenceCard.current
  val shape =
    when {
      insideConnectedCard -> RectangleShape
      groupIndex != null && groupSize != null ->
        rememberConnectedShape(
          index = groupIndex,
          itemCount = groupSize,
          layout = ConnectedLayout.Vertical,
          pressed = pressed && canChange,
          selected = false,
          reduceMotion = lowEnd || AppMotion.shouldReduceMotion(),
        )
      else -> MaterialTheme.shapes.large
    }
  // Keep every switch row on Frame's consistent panel surface so ON/OFF states never create a checkerboard.
  val containerColor =
    animatedConnectedContainerColor(
      selected = false,
      pressed = pressed && !insideConnectedCard && canChange,
      enabled = canChange,
      containerColor =
        when {
          insideConnectedCard -> Color.Transparent
          else -> frameColors.surfacePanel
        },
      selectedContainerColor =
        when {
          insideConnectedCard -> Color.Transparent
          else -> frameColors.selectedCapsule
        },
      reduceMotion = lowEnd || AppMotion.shouldReduceMotion(),
    )
  val titleColor = if (canChange) frameColors.textPrimary else frameColors.textPrimary.copy(alpha = 0.56f)
  val summaryColor = if (canChange) frameColors.textSecondary else frameColors.textSecondary.copy(alpha = 0.62f)
  val iconColor = if (canChange) frameColors.textSecondary else frameColors.textTertiary
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape),
    shape = shape,
    color = containerColor,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .then(
            if (lowEnd) {
              Modifier
            } else {
              Modifier.appPressFeedback(
                interactionSource,
                enabled = canChange,
                pressedScale = 0.99f,
              )
            },
          ).clip(shape)
          .toggleable(
            value = value,
            enabled = canChange,
            role = Role.Switch,
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onValueChange = updateValue,
          ).heightIn(min = if (compact) 48.dp else 56.dp)
          .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 8.dp else 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Box(
          modifier = Modifier.padding(end = if (compact) 12.dp else 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          CompositionLocalProvider(LocalContentColor provides iconColor) {
            icon()
          }
        }
      }

      Column(
        modifier =
          Modifier
            .weight(1f)
            .padding(end = if (compact) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        CompositionLocalProvider(LocalContentColor provides titleColor) {
          ProvideTextStyle(value = titleStyle.copy(color = titleColor)) {
            title()
          }
        }
        if (effectiveSummary != null) {
          CompositionLocalProvider(LocalContentColor provides summaryColor) {
            ProvideTextStyle(value = summaryStyle.copy(color = summaryColor)) {
              effectiveSummary()
            }
          }
        }
      }

      IconSwitch(
        checked = value,
        onCheckedChange = null,
        enabled = canChange,
        modifier = switchModifier,
      )
    }
  }
}
