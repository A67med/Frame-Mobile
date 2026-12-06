/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unified Frame Design System.
 */

package com.a67med.frame.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.theme.accessibleContentColor
import app.gyrolet.mpvrx.ui.theme.systemColorScheme

/**
 * Appearance mode for Frame Mobile.
 *
 * - [FRAME_BLACK]: True AMOLED black default with pure white primary text/icons and neutral charcoal surfaces.
 * - [MATERIAL_YOU]: Preserves AMOLED black canvas, neutral dark surfaces, and white inactive icons,
 *   while applying system dynamic color to active icons, selected capsules, progress indicators, and accents.
 */
enum class FrameAppearanceMode(val label: String) {
  FRAME_BLACK("Frame Black"),
  MATERIAL_YOU("Material You"),
}

/**
 * Primary navigation presentation style.
 *
 * - [STANDARD_BAR]: Minimal AMOLED black bottom bar (default).
 * - [NAVIGATION_ISLAND]: Opaque dark floating rounded container (optional).
 */
enum class FrameNavBarStyle(val label: String) {
  STANDARD_BAR("Navigation Bar"),
  NAVIGATION_ISLAND("Navigation Island"),
}

/**
 * Exact baseline palette tokens for Frame Black.
 */
object FrameBlackTokens {
  val Background = Color(0xFF000000)
  val SurfaceSecondary = Color(0xFF101010)
  val SurfacePanel = Color(0xFF181818)
  val SelectedCapsule = Color(0xFF242424)
  val SurfaceElevated = Color(0xFF2C2C2C)
  val TextPrimary = Color(0xFFFFFFFF)
  val TextSecondary = Color(0xFF929292)
  val TextTertiary = Color(0xFF6B6B6B)
  val BorderSubtle = Color(0xFF262626)
  val Divider = Color(0xFF1C1C1C)
  val Error = Color(0xFFFF5C5C)
  val ErrorContainer = Color(0xFF3A1214)
  val OnErrorContainer = Color(0xFFFFD6D6)
  val Success = Color(0xFF34D399)
  val Warning = Color(0xFFFBBF24)
}

@Immutable
data class FrameColors(
  val isMaterialYou: Boolean,
  val background: Color,
  val surfaceSecondary: Color,
  val surfacePanel: Color,
  val selectedCapsule: Color,
  val surfaceElevated: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textTertiary: Color,
  val iconPrimary: Color,
  val iconInactive: Color,
  val iconActive: Color,
  val accent: Color,
  val onAccent: Color,
  val accentContainer: Color,
  val onAccentContainer: Color,
  val progressActive: Color,
  val progressTrack: Color,
  val borderSubtle: Color,
  val divider: Color,
  val error: Color,
  val onError: Color,
  val errorContainer: Color,
  val onErrorContainer: Color,
  val success: Color,
  val warning: Color,
  val scrim: Color,
)

val DefaultFrameBlackColors =
  FrameColors(
    isMaterialYou = false,
    background = FrameBlackTokens.Background,
    surfaceSecondary = FrameBlackTokens.SurfaceSecondary,
    surfacePanel = FrameBlackTokens.SurfacePanel,
    selectedCapsule = FrameBlackTokens.SelectedCapsule,
    surfaceElevated = FrameBlackTokens.SurfaceElevated,
    textPrimary = FrameBlackTokens.TextPrimary,
    textSecondary = FrameBlackTokens.TextSecondary,
    textTertiary = FrameBlackTokens.TextTertiary,
    iconPrimary = FrameBlackTokens.TextPrimary,
    iconInactive = FrameBlackTokens.TextPrimary,
    iconActive = FrameBlackTokens.TextPrimary,
    accent = FrameBlackTokens.TextPrimary,
    onAccent = FrameBlackTokens.Background,
    accentContainer = FrameBlackTokens.SelectedCapsule,
    onAccentContainer = FrameBlackTokens.TextPrimary,
    progressActive = FrameBlackTokens.TextPrimary,
    progressTrack = Color(0xFF2E2E2E),
    borderSubtle = FrameBlackTokens.BorderSubtle,
    divider = FrameBlackTokens.Divider,
    error = FrameBlackTokens.Error,
    onError = FrameBlackTokens.Background,
    errorContainer = FrameBlackTokens.ErrorContainer,
    onErrorContainer = FrameBlackTokens.OnErrorContainer,
    success = FrameBlackTokens.Success,
    warning = FrameBlackTokens.Warning,
    scrim = FrameBlackTokens.Background,
  )

/**
 * Single shared resolver for Frame Black and Material You colors across the entire app,
 * players, settings, and home-screen widgets.
 */
fun resolveFrameColors(
  context: Context,
  useMaterialYou: Boolean,
): FrameColors {
  if (!useMaterialYou || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
    return DefaultFrameBlackColors
  }
  val dynamic = systemColorScheme(context, dark = true) ?: return DefaultFrameBlackColors
  val rawAccent = dynamic.primary
  // Ensure the active dynamic accent is readable against both #000000 and #181818.
  val safeAccent = ensureContrast(rawAccent, FrameBlackTokens.SurfacePanel, minRatio = 4.5f)
  // Tonal dark capsule behind selected items: subtle dark blend of accent over #181818.
  val rawCapsule = safeAccent.copy(alpha = 0.22f).compositeOver(FrameBlackTokens.SurfacePanel)
  val activeOnCapsule = ensureContrast(safeAccent, rawCapsule, minRatio = 4.5f)
  return DefaultFrameBlackColors.copy(
    isMaterialYou = true,
    selectedCapsule = rawCapsule,
    iconActive = activeOnCapsule,
    accent = safeAccent,
    onAccent = safeAccent.accessibleContentColor(),
    accentContainer = rawCapsule,
    onAccentContainer = activeOnCapsule,
    progressActive = safeAccent,
    progressTrack = safeAccent.copy(alpha = 0.18f).compositeOver(FrameBlackTokens.SurfacePanel),
  )
}

/**
 * Maps [FrameColors] onto a Material3 [ColorScheme] so internal Compose/Material3 widgets
 * (LazyLists, TopAppBars, TextFields, Dialogs) inherit the exact same Frame palette with
 * zero purple defaults or mismatched surfaces.
 */
fun FrameColors.toMaterialColorScheme(): ColorScheme =
  darkColorScheme(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = accentContainer,
    onPrimaryContainer = onAccentContainer,
    inversePrimary = accent,
    secondary = if (isMaterialYou) accent.copy(alpha = 0.85f).compositeOver(surfacePanel) else textPrimary,
    onSecondary = onAccent,
    secondaryContainer = selectedCapsule,
    onSecondaryContainer = if (isMaterialYou) iconActive else textPrimary,
    tertiary = if (isMaterialYou) accent else textSecondary,
    onTertiary = onAccent,
    tertiaryContainer = surfacePanel,
    onTertiaryContainer = textPrimary,
    background = background,
    onBackground = textPrimary,
    surface = background,
    onSurface = textPrimary,
    surfaceVariant = surfacePanel,
    onSurfaceVariant = textSecondary,
    surfaceTint = Color.Transparent,
    inverseSurface = textPrimary,
    inverseOnSurface = background,
    error = error,
    onError = onError,
    errorContainer = errorContainer,
    onErrorContainer = onErrorContainer,
    outline = borderSubtle,
    outlineVariant = divider,
    scrim = scrim,
    surfaceBright = surfaceElevated,
    surfaceDim = background,
    surfaceContainerLowest = background,
    surfaceContainerLow = surfaceSecondary,
    surfaceContainer = surfaceSecondary,
    surfaceContainerHigh = surfacePanel,
    surfaceContainerHighest = selectedCapsule,
  )

fun resolveFrameColorScheme(
  context: Context,
  useMaterialYou: Boolean,
): ColorScheme = resolveFrameColors(context, useMaterialYou).toMaterialColorScheme()

private fun ensureContrast(
  foreground: Color,
  background: Color,
  minRatio: Float,
): Color {
  if (contrastRatio(foreground, background) >= minRatio) return foreground
  var lo = 0f
  var hi = 1f
  repeat(12) {
    val mid = (lo + hi) * 0.5f
    val candidate =
      Color(
        red = foreground.red + (1f - foreground.red) * mid,
        green = foreground.green + (1f - foreground.green) * mid,
        blue = foreground.blue + (1f - foreground.blue) * mid,
        alpha = 1f,
      )
    if (contrastRatio(candidate, background) >= minRatio) {
      hi = mid
    } else {
      lo = mid
    }
  }
  return Color(
    red = foreground.red + (1f - foreground.red) * hi,
    green = foreground.green + (1f - foreground.green) * hi,
    blue = foreground.blue + (1f - foreground.blue) * hi,
    alpha = 1f,
  )
}

private fun contrastRatio(
  a: Color,
  b: Color,
): Float {
  val l1 = a.luminance()
  val l2 = b.luminance()
  val lighter = maxOf(l1, l2)
  val darker = minOf(l1, l2)
  return (lighter + 0.05f) / (darker + 0.05f)
}

object FrameRadius {
  val None = 0.dp
  val Xs = 6.dp
  val Sm = 10.dp
  val Md = 14.dp
  val Lg = 18.dp
  val Xl = 24.dp
  val Pill = 999.dp

  val CardShape = RoundedCornerShape(Md)
  val PanelShape = RoundedCornerShape(Lg)
  val DialogShape = RoundedCornerShape(Xl)
  val ButtonShape = RoundedCornerShape(Md)
  val CapsuleShape = RoundedCornerShape(Pill)
  val PosterShape = RoundedCornerShape(Sm)
}

object FrameSpacing {
  val Xxs = 4.dp
  val Xs = 8.dp
  val Sm = 12.dp
  val Md = 16.dp
  val Lg = 20.dp
  val Xl = 24.dp
  val Xxl = 32.dp
}

object FrameSizes {
  val TouchTarget = 48.dp
  val IconSm = 18.dp
  val IconMd = 22.dp
  val IconLg = 26.dp
  val NavBarHeight = 56.dp
  val NavIslandHeight = 56.dp
  val NavCapsuleWidth = 52.dp
  val NavCapsuleHeight = 36.dp
  val MiniPlayerHeight = 60.dp
  val ButtonHeight = 46.dp
  val InputHeight = 48.dp
  val TopBarHeight = 56.dp
}

val LocalFrameColors = staticCompositionLocalOf { DefaultFrameBlackColors }

object FrameTheme {
  val colors: FrameColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFrameColors.current
}

@OptIn(ExperimentalMaterial3Api::class)
fun frameRippleConfiguration(colors: FrameColors): RippleConfiguration =
  RippleConfiguration(
    color = if (colors.isMaterialYou) colors.accent else colors.textPrimary,
    rippleAlpha =
      RippleAlpha(
        draggedAlpha = 0.08f,
        focusedAlpha = 0.08f,
        hoveredAlpha = 0.06f,
        pressedAlpha = 0.10f,
      ),
  )
