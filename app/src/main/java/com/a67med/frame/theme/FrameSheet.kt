/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons

/**
 * The one bottom sheet of Frame's screens: a heading, scrolling content and, when there is something to
 * confirm, a [footer] that stays in reach.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameSheet(
  onDismiss: () -> Unit,
  title: String,
  subtitle: String? = null,
  headerAction: (@Composable () -> Unit)? = null,
  footer: (@Composable RowScope.() -> Unit)? = null,
  contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
  scrollable: Boolean = true,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = colors.surfaceSecondary,
    contentColor = colors.textPrimary,
    scrimColor = colors.scrim.copy(alpha = 0.62f),
  ) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
          )
          if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
          }
        }
        headerAction?.invoke()
      }
      Column(
        modifier =
          Modifier
            .weight(1f, fill = false)
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(contentPadding)
            .padding(bottom = if (footer == null) 24.dp else 12.dp),
        content = content,
      )
      if (footer != null) {
        FrameDivider()
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          content = footer,
        )
      }
    }
  }
}

/** One action or choice in a sheet, menu panel or settings group. */
@Composable
fun FrameActionRow(
  title: String,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  icon: AppIcon? = null,
  destructive: Boolean = false,
  enabled: Boolean = true,
  /** Null for an action; true or false for a choice, which then shows a check mark when chosen. */
  isSelected: Boolean? = null,
  /** A picture in place of the [icon]. */
  leading: (@Composable () -> Unit)? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  val content =
    when {
      !enabled -> colors.textTertiary
      destructive -> colors.error
      else -> colors.textPrimary
    }
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
        .then(if (isSelected != null) Modifier.semantics { selected = isSelected } else Modifier)
        .heightIn(min = 56.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (leading != null) {
      leading()
    } else if (icon != null) {
      Icon(
        icon,
        contentDescription = null,
        tint = if (isSelected == true) colors.accent else if (destructive || !enabled) content else colors.textSecondary,
        modifier = Modifier.size(21.dp),
      )
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = content)
      if (!subtitle.isNullOrBlank()) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
      }
    }
    if (trailing != null) {
      trailing()
    } else if (isSelected == true) {
      Icon(Icons.RoundedFilled.Check, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
    }
  }
}

/** A titled group of rows on one panel, with lines between them. */
@Composable
fun FramePanel(
  modifier: Modifier = Modifier,
  title: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (title != null) FramePanelTitle(title)
    FrameCard(shape = FrameRadius.PanelShape, containerColor = colors.surfacePanel, content = content)
  }
}

@Composable
fun FramePanelTitle(
  title: String,
  modifier: Modifier = Modifier,
) {
  Text(
    title,
    modifier = modifier.padding(horizontal = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.labelLarge,
    color = FrameTheme.colors.textSecondary,
  )
}

/** An icon on its own round ground, for the start of a row or an empty state. */
@Composable
fun FrameIconTile(
  icon: AppIcon,
  modifier: Modifier = Modifier,
  accent: Boolean = false,
) {
  val colors = FrameTheme.colors
  androidx.compose.material3.Surface(
    shape = FrameRadius.CardShape,
    color = if (accent) colors.accentContainer else colors.selectedCapsule,
    modifier = modifier.size(42.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(icon, contentDescription = null, tint = if (accent) colors.onAccentContainer else colors.textSecondary, modifier = Modifier.size(20.dp))
    }
  }
}
