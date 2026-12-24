/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics

/**
 * A choice in a row of choices. It looks like a 36 dp capsule and takes touches over 48 dp.
 * [role] tells accessibility services whether one or several may be chosen.
 */
@Composable
fun FrameChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
  count: Int? = null,
  enabled: Boolean = true,
  role: Role = Role.RadioButton,
  /** Over a picture the chosen chip is solid and the others bring their own dark ground. */
  onArtwork: Boolean = false,
) {
  val colors = FrameTheme.colors
  val haptics = rememberAppHaptics()
  val motion = frameMotion()
  val interaction = remember { MutableInteractionSource() }
  val background by animateColorAsState(
    when {
      selected && onArtwork -> colors.accent
      selected -> colors.accentContainer
      onArtwork -> colors.background.copy(alpha = 0.62f)
      else -> colors.surfacePanel
    },
    motion.fade(),
    label = "chipBackground",
  )
  val outline by animateColorAsState(
    if (selected) colors.accent.copy(alpha = 0.55f) else colors.borderSubtle,
    motion.fade(),
    label = "chipOutline",
  )
  val content by animateColorAsState(
    when {
      !enabled -> colors.textTertiary
      selected && onArtwork -> colors.onAccent
      selected -> colors.onAccentContainer
      else -> colors.textPrimary
    },
    motion.fade(),
    label = "chipContent",
  )
  Box(
    modifier =
      modifier
        .defaultMinSize(minHeight = FrameSizes.TouchTarget)
        .selectable(
          selected = selected,
          interactionSource = interaction,
          indication = null,
          enabled = enabled,
          role = role,
          onClick = {
            haptics.selection(!selected)
            onClick()
          },
        ),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier
          .appPressFeedback(interaction, enabled = enabled, pressedScale = 0.95f, reduceMotion = motion.reduced)
          .clip(FrameRadius.CapsuleShape)
          .background(background)
          .border(1.dp, outline, FrameRadius.CapsuleShape)
          .heightIn(min = 36.dp)
          .padding(horizontal = 14.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(15.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (count != null) {
        Text(
          text = count.toString(),
          style = MaterialTheme.typography.labelMedium,
          color = if (selected) content.copy(alpha = 0.8f) else colors.textSecondary,
          maxLines = 1,
        )
      }
    }
  }
}

/** A filter in use. Touching it anywhere takes it away, which is also what its label announces. */
@Composable
fun FrameRemovableChip(
  label: String,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  Box(
    modifier =
      modifier
        .defaultMinSize(minHeight = FrameSizes.TouchTarget)
        .clickable(
          interactionSource = interaction,
          indication = null,
          role = Role.Button,
          onClickLabel = "Remove filter",
          onClick = onRemove,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier
          .appPressFeedback(interaction, pressedScale = 0.95f)
          .clip(FrameRadius.CapsuleShape)
          .background(colors.accentContainer)
          .heightIn(min = 32.dp)
          .padding(start = 12.dp, end = 9.dp, top = 5.dp, bottom = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = colors.onAccentContainer,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      Icon(Icons.RoundedFilled.Close, contentDescription = null, tint = colors.onAccentContainer, modifier = Modifier.size(13.dp))
    }
  }
}

/** A round button that shows, with a count, that it holds choices in use: filters, sorting. */
@Composable
fun FrameToolButton(
  icon: AppIcon,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  activeCount: Int = 0,
  containerColor: Color = Color.Transparent,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  Box(modifier) {
    FrameIconButton(
      onClick = onClick,
      icon = icon,
      contentDescription = if (activeCount > 0) "$contentDescription, $activeCount active" else contentDescription,
      selected = activeCount > 0,
      containerColor = containerColor,
    )
    AnimatedVisibility(
      visible = activeCount > 0,
      enter = motion.appear(),
      exit = motion.disappear(),
      modifier = Modifier.align(Alignment.TopEnd),
    ) {
      Box(
        Modifier
          .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
          .clip(FrameRadius.CapsuleShape)
          .background(colors.accent)
          .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = activeCount.coerceAtLeast(1).toString(),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = colors.onAccent,
        )
      }
    }
  }
}
