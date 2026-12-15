/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.ui.icons.LocalAppIconSize
import app.gyrolet.mpvrx.ui.theme.LocalEmphasizedTypography
import app.gyrolet.mpvrx.ui.theme.LocalSpacing
import app.gyrolet.mpvrx.ui.theme.Spacing
import app.gyrolet.mpvrx.ui.theme.emphasizedTypography
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameSpacing
import com.a67med.frame.theme.FrameTheme

internal object PlayerPanelTokens {
  const val duration = 220
  val inset = FrameSpacing.Sm
  val gap = FrameSpacing.Xs
  val row = FrameSizes.TouchTarget
  val icon = 20.dp
  val actionIcon = FrameSizes.IconSm
  val pill = 38.dp
  val contentPadding = PaddingValues(horizontal = inset, vertical = 10.dp)
  val rowPadding = PaddingValues(horizontal = inset, vertical = gap)
  val spacing = Spacing(extraSmall = FrameSpacing.Xxs, smaller = gap, small = gap, medium = inset, large = inset)
}

/** Keep the selected font family and Android font scaling across controls, panels and their popups. */
@Composable
internal fun VideoControlStyle(panel: Boolean = false, content: @Composable () -> Unit) {
  val base = MaterialTheme.typography
  val type = remember(base) {
    val heading = base.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val section = base.titleSmall.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
    val body = base.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)
    val secondary = base.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp)
    val action = base.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val caption = base.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val badge = base.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
    base.copy(
      titleLarge = heading, titleMedium = heading, titleSmall = section,
      titleLargeEmphasized = heading, titleMediumEmphasized = heading, titleSmallEmphasized = section,
      bodyLarge = body, bodyMedium = body, bodySmall = secondary,
      bodyLargeEmphasized = section, bodyMediumEmphasized = body.copy(fontWeight = FontWeight.Medium),
      bodySmallEmphasized = caption,
      labelLarge = action, labelMedium = caption, labelSmall = badge,
      labelLargeEmphasized = action.copy(fontWeight = FontWeight.SemiBold),
      labelMediumEmphasized = caption.copy(fontWeight = FontWeight.SemiBold),
      labelSmallEmphasized = badge.copy(fontWeight = FontWeight.SemiBold),
    )
  }
  val palette = MaterialTheme.colorScheme
  val colors = FrameTheme.colors
  val scheme = remember(palette, colors, panel) {
    if (!panel) palette else palette.copy(
      surface = colors.surfaceSecondary,
      surfaceContainer = colors.surfacePanel,
      surfaceContainerHigh = colors.surfaceElevated,
      onSurface = colors.textPrimary,
      onSurfaceVariant = colors.textSecondary,
      outlineVariant = colors.borderSubtle,
    )
  }
  CompositionLocalProvider(
    LocalSpacing provides if (panel) PlayerPanelTokens.spacing else LocalSpacing.current,
    LocalEmphasizedTypography provides remember(type) { emphasizedTypography(type) },
    LocalAppIconSize provides if (panel) PlayerPanelTokens.icon else FrameSizes.IconMd,
  ) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
  }
}
