/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unified Frame Design System Components.
 */

package com.a67med.frame.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appDialogEnter
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics

@Composable
fun FrameButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = FrameRadius.CapsuleShape,
  containerColor: Color = FrameTheme.colors.accent,
  contentColor: Color = FrameTheme.colors.onAccent,
  contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
  content: @Composable RowScope.() -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val bg = if (enabled) containerColor else FrameTheme.colors.surfacePanel
  val fg = if (enabled) contentColor else FrameTheme.colors.textTertiary
  Surface(
    modifier =
      modifier
        .heightIn(min = FrameSizes.ButtonHeight)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.97f, reduceMotion = reduceMotion)
        .clip(shape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = onClick,
        ),
    shape = shape,
    color = bg,
    contentColor = fg,
  ) {
    Row(
      modifier = Modifier.padding(contentPadding),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
      content = content,
    )
  }
}

@Composable
fun FrameSecondaryButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = FrameRadius.CapsuleShape,
  contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
  content: @Composable RowScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  Surface(
    modifier =
      modifier
        .heightIn(min = FrameSizes.ButtonHeight)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.97f, reduceMotion = reduceMotion)
        .clip(shape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = onClick,
        ),
    shape = shape,
    color = colors.surfacePanel,
    contentColor = if (enabled) colors.textPrimary else colors.textTertiary,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.padding(contentPadding),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
      content = content,
    )
  }
}

@Composable
fun FrameGhostButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  contentColor: Color = FrameTheme.colors.textPrimary,
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  content: @Composable RowScope.() -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val pressed by interactionSource.collectIsPressedAsState()
  val bg by animateColorAsState(
    targetValue = if (pressed && enabled) FrameTheme.colors.selectedCapsule else Color.Transparent,
    animationSpec = if (reduceMotion) snap() else tween(120),
    label = "frameGhostBg",
  )
  Surface(
    modifier =
      modifier
        .heightIn(min = 40.dp)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.97f, reduceMotion = reduceMotion)
        .clip(FrameRadius.CapsuleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = onClick,
        ),
    shape = FrameRadius.CapsuleShape,
    color = bg,
    contentColor = if (enabled) contentColor else FrameTheme.colors.textTertiary,
  ) {
    Row(
      modifier = Modifier.padding(contentPadding),
      horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
      content = content,
    )
  }
}

@Composable
fun FrameIconButton(
  onClick: () -> Unit,
  icon: AppIcon,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  selected: Boolean = false,
  size: Dp = 44.dp,
  iconSize: Dp = 20.dp,
  containerColor: Color = Color.Transparent,
  tint: Color = if (selected) FrameTheme.colors.iconActive else FrameTheme.colors.iconPrimary,
) {
  val colors = FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val bg by animateColorAsState(
    targetValue =
      when {
        selected -> colors.selectedCapsule
        else -> containerColor
      },
    animationSpec = if (reduceMotion) snap() else tween(160),
    label = "frameIconBtnBg",
  )
  Box(
    modifier =
      modifier
        .size(size)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.92f, reduceMotion = reduceMotion)
        .clip(CircleShape)
        .background(bg)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = onClick,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      modifier = Modifier.size(iconSize),
      tint = if (enabled) tint else colors.textTertiary,
    )
  }
}

@Composable
fun FrameSwitch(
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  val haptics = rememberAppHaptics()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val trackColor by animateColorAsState(
    targetValue =
      when {
        !enabled -> colors.surfacePanel
        checked -> colors.accent
        else -> colors.selectedCapsule
      },
    animationSpec = if (reduceMotion) snap() else tween(180),
    label = "frameSwitchTrack",
  )
  val thumbColor by animateColorAsState(
    targetValue =
      when {
        !enabled -> colors.textTertiary
        checked -> colors.onAccent
        else -> colors.textSecondary
      },
    animationSpec = if (reduceMotion) snap() else tween(180),
    label = "frameSwitchThumb",
  )
  val thumbOffset by animateDpAsState(
    targetValue = if (checked) 20.dp else 0.dp,
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.8f, stiffness = 700f),
    label = "frameSwitchOffset",
  )
  val baseModifier =
    modifier
      .size(width = 48.dp, height = 28.dp)
      .clip(CircleShape)
      .background(trackColor)
      .border(1.dp, if (checked) Color.Transparent else colors.borderSubtle, CircleShape)
      .then(
        if (onCheckedChange != null) {
          Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { next ->
              haptics.selection(next)
              onCheckedChange(next)
            },
          )
        } else {
          Modifier
        },
      )
      .padding(3.dp)
  Box(modifier = baseModifier, contentAlignment = Alignment.CenterStart) {
    Box(
      modifier =
        Modifier
          .offset(x = thumbOffset)
          .size(22.dp)
          .clip(CircleShape)
          .background(thumbColor),
    )
  }
}

@Composable
fun FrameCheckbox(
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  val reduceMotion = AppMotion.shouldReduceMotion()
  val bg by animateColorAsState(
    targetValue = if (checked) colors.accent else Color.Transparent,
    animationSpec = if (reduceMotion) snap() else tween(140),
    label = "frameCheckBg",
  )
  val border by animateColorAsState(
    targetValue = if (checked) colors.accent else colors.textSecondary.copy(alpha = 0.7f),
    animationSpec = if (reduceMotion) snap() else tween(140),
    label = "frameCheckBorder",
  )
  Box(
    modifier =
      modifier
        .size(22.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(bg)
        .border(1.5.dp, border, RoundedCornerShape(6.dp))
        .then(
          if (onCheckedChange != null) {
            Modifier.toggleable(
              value = checked,
              enabled = enabled,
              role = Role.Checkbox,
              onValueChange = onCheckedChange,
            )
          } else {
            Modifier
          },
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (checked) {
      Icon(
        imageVector = Icons.RoundedFilled.Check,
        contentDescription = null,
        modifier = Modifier.size(14.dp),
        tint = colors.onAccent,
      )
    }
  }
}

@Composable
fun FrameRadioButton(
  selected: Boolean,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  val reduceMotion = AppMotion.shouldReduceMotion()
  val ringColor by animateColorAsState(
    targetValue = if (selected) colors.accent else colors.textSecondary.copy(alpha = 0.7f),
    animationSpec = if (reduceMotion) snap() else tween(140),
    label = "frameRadioRing",
  )
  val dotScale by animateFloatAsState(
    targetValue = if (selected) 1f else 0f,
    animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
    label = "frameRadioDot",
  )
  Box(
    modifier =
      modifier
        .size(22.dp)
        .clip(CircleShape)
        .border(1.75.dp, ringColor, CircleShape)
        .then(
          if (onClick != null) {
            Modifier.selectable(
              selected = selected,
              enabled = enabled,
              role = Role.RadioButton,
              onClick = onClick,
            )
          } else {
            Modifier
          },
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (dotScale > 0.01f) {
      Box(
        modifier =
          Modifier
            .size(10.dp)
            .graphicsLayer {
              scaleX = dotScale
              scaleY = dotScale
            }
            .clip(CircleShape)
            .background(colors.accent),
      )
    }
  }
}

@Composable
fun FrameSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  steps: Int = 0,
  onValueChangeFinished: (() -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  Slider(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    enabled = enabled,
    valueRange = valueRange,
    steps = steps,
    onValueChangeFinished = onValueChangeFinished,
    colors =
      SliderDefaults.colors(
        thumbColor = colors.progressActive,
        activeTrackColor = colors.progressActive,
        inactiveTrackColor = colors.progressTrack,
        disabledThumbColor = colors.textTertiary,
        disabledActiveTrackColor = colors.textTertiary,
        disabledInactiveTrackColor = colors.surfacePanel,
      ),
  )
}

/** Two ends of one range, such as the years to show. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FrameRangeSlider(
  value: ClosedFloatingPointRange<Float>,
  onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
  valueRange: ClosedFloatingPointRange<Float>,
  modifier: Modifier = Modifier,
  steps: Int = 0,
  onValueChangeFinished: (() -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  androidx.compose.material3.RangeSlider(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    valueRange = valueRange,
    steps = steps,
    onValueChangeFinished = onValueChangeFinished,
    colors =
      SliderDefaults.colors(
        thumbColor = colors.progressActive,
        activeTrackColor = colors.progressActive,
        inactiveTrackColor = colors.progressTrack,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent,
      ),
  )
}

@Composable
fun <T> FrameSegmentedControl(
  options: List<Pair<T, String>>,
  selected: T,
  onSelected: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val haptics = rememberAppHaptics()
  val reduceMotion = AppMotion.shouldReduceMotion()
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(FrameRadius.CardShape)
        .background(colors.surfaceSecondary)
        .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
        .selectableGroup()
        .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    options.forEach { (value, label) ->
      val active = value == selected
      val bg by animateColorAsState(
        targetValue = if (active) colors.selectedCapsule else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "frameSegBg",
      )
      val fg by animateColorAsState(
        targetValue = if (active) colors.iconActive else colors.textSecondary,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "frameSegFg",
      )
      Box(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .selectable(
              selected = active,
              role = Role.Tab,
              onClick = {
                if (!active) {
                  haptics.selection(true)
                  onSelected(value)
                }
              },
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
          color = fg,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
fun FrameTextField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  label: String? = null,
  singleLine: Boolean = true,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  leadingIcon: AppIcon? = null,
  /** Goes on what is typed into, for example to give it the keyboard. */
  fieldModifier: Modifier = Modifier,
  trailingContent: (@Composable () -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (!label.isNullOrBlank()) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = colors.textSecondary,
      )
    }
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = FrameSizes.InputHeight)
          .clip(FrameRadius.CardShape)
          .background(colors.surfacePanel)
          .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
          .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
          tint = colors.textSecondary,
        )
      }
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) {
          Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = singleLine,
          visualTransformation = visualTransformation,
          keyboardOptions = keyboardOptions,
          keyboardActions = keyboardActions,
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
          cursorBrush = SolidColor(colors.accent),
          modifier = fieldModifier.fillMaxWidth().semantics { contentDescription = label?.ifBlank { null } ?: placeholder },
        )
      }
      trailingContent?.invoke()
    }
  }
}

@Composable
fun FrameSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  onSearch: () -> Unit = {},
  focus: FocusRequester? = null,
  /** For a field that appears when someone asks to search: it can be typed in at once. */
  opensForTyping: Boolean = false,
) {
  val requester = focus ?: remember { FocusRequester() }
  // A field that comes back with its text, such as after a rotation, leaves the keyboard alone.
  LaunchedEffect(requester) { if (opensForTyping && query.isEmpty()) runCatching { requester.requestFocus() } }
  FrameTextField(
    value = query,
    onValueChange = onQueryChange,
    placeholder = placeholder,
    modifier = modifier,
    singleLine = true,
    leadingIcon = Icons.RoundedFilled.Search,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    fieldModifier = Modifier.focusRequester(requester),
    trailingContent =
      if (query.isNotEmpty()) {
        {
          Box(
            modifier =
              Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable { onQueryChange("") },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription = "Clear search",
              modifier = Modifier.size(16.dp),
              tint = FrameTheme.colors.textSecondary,
            )
          }
        }
      } else {
        null
      },
  )
}

@Composable
fun FrameCard(
  modifier: Modifier = Modifier,
  shape: Shape = FrameRadius.CardShape,
  containerColor: Color = FrameTheme.colors.surfacePanel,
  borderColor: Color? = FrameTheme.colors.borderSubtle,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  Surface(
    modifier =
      modifier
        .then(
          if (onClick != null) {
            Modifier
              .appPressFeedback(interactionSource, pressedScale = 0.985f, reduceMotion = reduceMotion)
              .clip(shape)
              .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
              )
          } else {
            Modifier
          },
        ),
    shape = shape,
    color = containerColor,
    contentColor = FrameTheme.colors.textPrimary,
    border = borderColor?.let { BorderStroke(1.dp, it) },
  ) {
    Column(content = content)
  }
}

@Composable
fun FrameDivider(
  modifier: Modifier = Modifier,
  thickness: Dp = 1.dp,
) {
  HorizontalDivider(
    modifier = modifier,
    thickness = thickness,
    color = FrameTheme.colors.divider,
  )
}

@Composable
fun FrameBadge(
  text: String,
  modifier: Modifier = Modifier,
  emphasized: Boolean = false,
) {
  val colors = FrameTheme.colors
  Surface(
    modifier = modifier,
    shape = FrameRadius.Xs.let(::RoundedCornerShape),
    color = if (emphasized) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = if (emphasized) colors.iconActive else colors.textSecondary,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      maxLines = 1,
    )
  }
}

@Composable
fun FrameDialog(
  onDismissRequest: () -> Unit,
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  confirmLabel: String? = null,
  onConfirm: (() -> Unit)? = null,
  confirmEnabled: Boolean = true,
  confirmDestructive: Boolean = false,
  dismissLabel: String? = "Cancel",
  properties: DialogProperties = DialogProperties(),
  content: @Composable ColumnScope.() -> Unit = {},
) {
  val colors = FrameTheme.colors
  Dialog(onDismissRequest = onDismissRequest, properties = properties) {
    Surface(
      modifier =
        modifier
          .widthIn(min = 280.dp, max = 440.dp)
          .fillMaxWidth()
          .appDialogEnter(),
      shape = FrameRadius.DialogShape,
      color = colors.surfacePanel,
      contentColor = colors.textPrimary,
      border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() },
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
            )
          }
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
          content()
        }
        if (confirmLabel != null || dismissLabel != null) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (dismissLabel != null) {
              FrameGhostButton(
                onClick = onDismissRequest,
                contentColor = colors.textSecondary,
              ) {
                Text(dismissLabel, style = MaterialTheme.typography.labelLarge)
              }
            }
            if (confirmLabel != null && onConfirm != null) {
              FrameButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                containerColor = if (confirmDestructive) colors.error else colors.accent,
                contentColor = if (confirmDestructive) colors.onError else colors.onAccent,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
              ) {
                Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun FrameDropdownMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    modifier = modifier.widthIn(min = 180.dp),
    shape = FrameRadius.CardShape,
    containerColor = colors.surfacePanel,
    border = BorderStroke(1.dp, colors.borderSubtle),
    content = content,
  )
}

@Composable
fun FrameDropdownMenuItem(
  text: String,
  onClick: () -> Unit,
  icon: AppIcon? = null,
  destructive: Boolean = false,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  val fg =
    when {
      !enabled -> colors.textTertiary
      destructive -> colors.error
      else -> colors.textPrimary
    }
  DropdownMenuItem(
    text = {
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon =
      icon?.let {
        {
          Icon(
            imageVector = it,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = fg,
          )
        }
      },
    onClick = onClick,
    enabled = enabled,
  )
}

@Composable
fun FrameLoadingState(
  message: String? = null,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Column(
    modifier = modifier.fillMaxWidth().padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CircularProgressIndicator(
      modifier = Modifier.size(28.dp),
      strokeWidth = 2.5.dp,
      color = colors.accent,
      trackColor = colors.progressTrack,
    )
    if (!message.isNullOrBlank()) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun FrameErrorState(
  title: String,
  message: String,
  retryLabel: String = "Try again",
  onRetry: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(colors.errorContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.ErrorOutline,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
        tint = colors.error,
      )
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = colors.textPrimary,
      textAlign = TextAlign.Center,
    )
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.textSecondary,
      textAlign = TextAlign.Center,
    )
    if (onRetry != null) {
      Spacer(Modifier.height(4.dp))
      FrameSecondaryButton(onClick = onRetry) {
        Text(retryLabel, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
