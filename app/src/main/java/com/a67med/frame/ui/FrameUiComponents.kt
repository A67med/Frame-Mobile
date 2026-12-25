/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import org.koin.compose.koinInject

private val markPaths = listOf(
  "M12,46V24A12,12 0 0,1 24,12H62V26H26V46Z",
  "M88,54V76A12,12 0 0,1 76,88H38V74H74V54Z",
  "M41,36.6C41,34.4 43.4,33 45.3,34.2L66.2,47.4C68,48.5 68,51.2 66.2,52.3L45.3,65.8C43.4,67 41,65.6 41,63.4Z",
).map { PathParser().parsePathString(it).toPath() }

@Composable
internal fun FrameMark(modifier: Modifier = Modifier) {
  val foreground = MaterialTheme.colorScheme.onSurface
  val accent = MaterialTheme.colorScheme.primary
  Canvas(modifier) {
    scale(size.width / 100f, size.height / 100f, Offset.Zero) {
      markPaths.forEachIndexed { index, path -> drawPath(path, if (index == 2) accent else foreground) }
    }
  }
}

/**
 * Music-specific variation of the Frame logo (Variant A — Equalizer Pulse):
 * keeps the exact original Frame corner brackets and adapts only the center glyph into
 * three rounded vertical audio pulse bars in the active theme accent color.
 */
@Composable
fun FrameMusicMark(modifier: Modifier = Modifier) {
  val foreground = MaterialTheme.colorScheme.onSurface
  val accent = MaterialTheme.colorScheme.primary
  Canvas(modifier) {
    scale(size.width / 100f, size.height / 100f, Offset.Zero) {
      drawPath(markPaths[0], foreground)
      drawPath(markPaths[1], foreground)
      val barRadius = CornerRadius(3.5f, 3.5f)
      drawRoundRect(
        color = accent,
        topLeft = Offset(35.5f, 42f),
        size = Size(7f, 16f),
        cornerRadius = barRadius,
      )
      drawRoundRect(
        color = accent,
        topLeft = Offset(46.5f, 31f),
        size = Size(7f, 38f),
        cornerRadius = barRadius,
      )
      drawRoundRect(
        color = accent,
        topLeft = Offset(57.5f, 38f),
        size = Size(7f, 24f),
        cornerRadius = barRadius,
      )
    }
  }
}

/** The heading of a section, with an optional way to see all of it. */
@Composable
fun FrameSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
  horizontalPadding: Dp = 20.dp,
  /** False for an action that stays on the page. */
  leadsAway: Boolean = true,
) {
  val headingScale by koinInject<FramePreferences>().headingScale.collectAsState()
  val colors = FrameTheme.colors
  // The action has room of its own around it, so that its text ends at the margin.
  val end = if (actionLabel == null) horizontalPadding else (horizontalPadding - 10.dp).coerceAtLeast(0.dp)
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(start = horizontalPadding, end = end)
        .heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.let { it.copy(fontSize = it.fontSize * headingScale) },
        fontWeight = FontWeight.SemiBold,
        color = colors.textPrimary,
        modifier = Modifier.semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (!actionLabel.isNullOrBlank() && onActionClick != null) {
      Row(
        modifier =
          Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onActionClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        if (leadsAway) Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
      }
    }
  }
}

@Composable
fun FrameEmptyState(
  title: String,
  message: String,
  primaryActionLabel: String? = null,
  onPrimaryAction: (() -> Unit)? = null,
  secondaryActionLabel: String? = null,
  onSecondaryAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
) {
  val frameColors = FrameTheme.colors
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 28.dp, vertical = 36.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = frameColors.surfacePanel,
      border = BorderStroke(1.dp, frameColors.borderSubtle),
      modifier = Modifier.size(64.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        if (icon != null) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = frameColors.accent,
            modifier = Modifier.size(28.dp),
          )
        } else {
          FrameMark(Modifier.size(34.dp))
        }
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = frameColors.textPrimary,
      textAlign = TextAlign.Center,
    )
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = frameColors.textSecondary,
      textAlign = TextAlign.Center,
    )
    if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
      Spacer(Modifier.height(4.dp))
      FrameButton(
        onClick = onPrimaryAction,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
      ) {
        Text(primaryActionLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
      }
    }
    if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
      FrameSecondaryButton(
        onClick = onSecondaryAction,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
      ) {
        Text(secondaryActionLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
      }
    }
  }
}
