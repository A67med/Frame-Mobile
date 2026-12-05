/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.theme

import android.util.Base64
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import app.gyrolet.mpvrx.R
import java.nio.charset.StandardCharsets

data class CustomThemeDefinition(
  val name: String,
  val primaryLight: Color,
  val primaryDark: Color,
  val secondaryLight: Color,
  val secondaryDark: Color,
  val tertiaryLight: Color,
  val tertiaryDark: Color,
  val backgroundLight: Color,
  val backgroundDark: Color,
  val lightOverrides: Map<ThemeColorRole, Color> = emptyMap(),
  val darkOverrides: Map<ThemeColorRole, Color> = emptyMap(),
) {
  fun serialize(): String =
    listOf(
      name,
      primaryLight.toHex(),
      primaryDark.toHex(),
      secondaryLight.toHex(),
      secondaryDark.toHex(),
      tertiaryLight.toHex(),
      tertiaryDark.toHex(),
      backgroundLight.toHex(),
      backgroundDark.toHex(),
      serializeOverrides(lightOverrides),
      serializeOverrides(darkOverrides),
    ).joinToString("|")

  fun lightColorScheme(): ColorScheme = baseLightColorScheme().withOverrides(lightOverrides)

  fun darkColorScheme(amoledMode: Boolean = false): ColorScheme {
    val scheme = baseDarkColorScheme().withOverrides(darkOverrides)
    // AMOLED is a separate display option, so it wins over custom surface overrides.
    return if (amoledMode) scheme.withAmoledSurfaces() else scheme
  }

  private fun baseLightColorScheme(): ColorScheme {
    val softOnColor = Color(0xFFFFF9FC)
    val primaryContainer = primaryLight.copy(alpha = 0.22f).compositeOver(backgroundLight)
    val secondaryContainer = secondaryLight.copy(alpha = 0.22f).compositeOver(backgroundLight)
    val tertiaryContainer = tertiaryLight.copy(alpha = 0.22f).compositeOver(backgroundLight)
    val surfaceVariant = primaryLight.copy(alpha = 0.10f).compositeOver(backgroundLight.darken(0.035f))
    val surfaceDim = backgroundLight.darken(0.075f)
    val surfaceBright = backgroundLight.lighten(0.012f)
    val surfaceContainerLowest = backgroundLight.lighten(0.018f)
    val surfaceContainerLow = primaryLight.copy(alpha = 0.030f).compositeOver(backgroundLight)
    val surfaceContainer = primaryLight.copy(alpha = 0.050f).compositeOver(backgroundLight)
    val surfaceContainerHigh = primaryLight.copy(alpha = 0.075f).compositeOver(backgroundLight)
    val surfaceContainerHighest = primaryLight.copy(alpha = 0.105f).compositeOver(backgroundLight)
    val accentSurfaces =
      listOf(
        backgroundLight,
        surfaceVariant,
        surfaceDim,
        surfaceBright,
        surfaceContainerLowest,
        surfaceContainerLow,
        surfaceContainer,
        surfaceContainerHigh,
        surfaceContainerHighest,
      )
    val primary = primaryLight.withMinimumContrastAgainst(accentSurfaces)
    val secondary = secondaryLight.withMinimumContrastAgainst(accentSurfaces)
    val tertiary = tertiaryLight.withMinimumContrastAgainst(accentSurfaces)
    return lightColorScheme(
      primary = primary,
      surfaceTint = primary,
      scrim = Color.Black,
      primaryFixed = primaryLight.copy(alpha = 0.22f).compositeOver(Color(0xFFF7F5F8)),
      primaryFixedDim = primaryLight.copy(alpha = 0.40f).compositeOver(Color(0xFFF7F5F8)),
      onPrimaryFixed = Color(0xFF1C1B1F),
      onPrimaryFixedVariant = Color(0xFF313033),
      secondaryFixed = secondaryLight.copy(alpha = 0.22f).compositeOver(Color(0xFFF7F5F8)),
      secondaryFixedDim = secondaryLight.copy(alpha = 0.40f).compositeOver(Color(0xFFF7F5F8)),
      onSecondaryFixed = Color(0xFF1C1B1F),
      onSecondaryFixedVariant = Color(0xFF313033),
      tertiaryFixed = tertiaryLight.copy(alpha = 0.22f).compositeOver(Color(0xFFF7F5F8)),
      tertiaryFixedDim = tertiaryLight.copy(alpha = 0.40f).compositeOver(Color(0xFFF7F5F8)),
      onTertiaryFixed = Color(0xFF1C1B1F),
      onTertiaryFixedVariant = Color(0xFF313033),
      onPrimary = primary.accessibleContentColor(),
      primaryContainer = primaryContainer,
      onPrimaryContainer = primaryContainer.accessibleContentColor(),
      secondary = secondary,
      onSecondary = secondary.accessibleContentColor(),
      secondaryContainer = secondaryContainer,
      onSecondaryContainer = secondaryContainer.accessibleContentColor(),
      tertiary = tertiary,
      onTertiary = tertiary.accessibleContentColor(),
      tertiaryContainer = tertiaryContainer,
      onTertiaryContainer = tertiaryContainer.accessibleContentColor(),
      error = Color(0xFFBA1A1A),
      onError = softOnColor,
      errorContainer = Color(0xFFFFDAD6),
      onErrorContainer = Color(0xFF93000A),
      background = backgroundLight,
      onBackground = Color(0xFF1C1B1F).withMinimumContrastAgainst(backgroundLight),
      surface = backgroundLight,
      onSurface = Color(0xFF1C1B1F).withMinimumContrastAgainst(backgroundLight),
      surfaceVariant = surfaceVariant,
      onSurfaceVariant = Color(0xFF49454F).withMinimumContrastAgainst(surfaceVariant),
      outline = secondaryLight.copy(alpha = 0.6f).compositeOver(Color(0xFF79747E)),
      outlineVariant = primaryLight.copy(alpha = 0.20f).compositeOver(Color(0xFFCAC4D0)),
      inverseSurface = backgroundDark,
      inverseOnSurface = Color(0xFFF4EFF4),
      inversePrimary = primaryDark.withMinimumContrastAgainst(backgroundDark),
      surfaceDim = surfaceDim,
      surfaceBright = surfaceBright,
      surfaceContainerLowest = surfaceContainerLowest,
      surfaceContainerLow = surfaceContainerLow,
      surfaceContainer = surfaceContainer,
      surfaceContainerHigh = surfaceContainerHigh,
      surfaceContainerHighest = surfaceContainerHighest,
    )
  }

  private fun baseDarkColorScheme(): ColorScheme {
    val primaryContainer = primaryLight.darken(0.2f)
    val secondaryContainer = secondaryLight.darken(0.2f)
    val tertiaryContainer = tertiaryLight.darken(0.2f)
    val surfaceVariant = primaryDark.copy(alpha = 0.18f).compositeOver(Color(0xFF2A2A2A))
    val surfaceContainerLowest = backgroundDark.darken(0.2f)
    val surfaceContainerLow = primaryDark.copy(alpha = 0.08f).compositeOver(backgroundDark)
    val surfaceContainer = primaryDark.copy(alpha = 0.08f).compositeOver(backgroundDark)
    val surfaceContainerHigh = primaryDark.copy(alpha = 0.12f).compositeOver(backgroundDark)
    val surfaceContainerHighest = primaryDark.copy(alpha = 0.16f).compositeOver(backgroundDark)
    val accentSurfaces =
      listOf(
        backgroundDark,
        surfaceVariant,
        surfaceContainerLowest,
        surfaceContainerLow,
        surfaceContainer,
        surfaceContainerHigh,
        surfaceContainerHighest,
      )
    val primary = primaryDark.withMinimumContrastAgainst(accentSurfaces)
    val secondary = secondaryDark.withMinimumContrastAgainst(accentSurfaces)
    val tertiary = tertiaryDark.withMinimumContrastAgainst(accentSurfaces)
    return darkColorScheme(
      primary = primary,
      surfaceTint = primary,
      scrim = Color.Black,
      primaryFixed = primaryLight.copy(alpha = 0.22f).compositeOver(Color(0xFFF7F5F8)),
      primaryFixedDim = primaryLight.copy(alpha = 0.40f).compositeOver(Color(0xFFF7F5F8)),
      onPrimaryFixed = Color(0xFF1C1B1F),
      onPrimaryFixedVariant = Color(0xFF313033),
      secondaryFixed = secondaryLight.copy(alpha = 0.22f).compositeOver(Color(0xFFF7F5F8)),
      secondaryFixedDim = secondaryLight.copy(alpha = 0.40f).compositeOver(Color(0xFFF7F5F8)),
      onSecondaryFixed = Color(0xFF1C1B1F),
      onSecondaryFixedVariant = Color(0xFF313033),
      tertiaryFixed = tertiaryLight.copy(alpha = 0.22f).compositeOver(Color(0xFFF7F5F8)),
      tertiaryFixedDim = tertiaryLight.copy(alpha = 0.40f).compositeOver(Color(0xFFF7F5F8)),
      onTertiaryFixed = Color(0xFF1C1B1F),
      onTertiaryFixedVariant = Color(0xFF313033),
      onPrimary = primary.accessibleContentColor(),
      primaryContainer = primaryContainer,
      onPrimaryContainer = primaryContainer.accessibleContentColor(),
      secondary = secondary,
      onSecondary = secondary.accessibleContentColor(),
      secondaryContainer = secondaryContainer,
      onSecondaryContainer = secondaryContainer.accessibleContentColor(),
      tertiary = tertiary,
      onTertiary = tertiary.accessibleContentColor(),
      tertiaryContainer = tertiaryContainer,
      onTertiaryContainer = tertiaryContainer.accessibleContentColor(),
      error = Color(0xFFFFB4AB),
      onError = Color(0xFF690005),
      errorContainer = Color(0xFF93000A),
      onErrorContainer = Color(0xFFFFDAD6),
      background = backgroundDark,
      onBackground = Color(0xFFE6E1E5).withMinimumContrastAgainst(backgroundDark),
      surface = backgroundDark,
      onSurface = Color(0xFFE6E1E5).withMinimumContrastAgainst(backgroundDark),
      surfaceVariant = surfaceVariant,
      onSurfaceVariant = Color(0xFFCAC4D0).withMinimumContrastAgainst(surfaceVariant),
      outline = secondaryDark.copy(alpha = 0.5f).compositeOver(Color(0xFF938F99)),
      outlineVariant = primaryDark.copy(alpha = 0.22f).compositeOver(Color(0xFF49454F)),
      inverseSurface = backgroundLight,
      inverseOnSurface = Color(0xFF313033),
      inversePrimary = primaryLight.withMinimumContrastAgainst(backgroundLight),
      surfaceDim = backgroundDark,
      surfaceBright = primaryDark.copy(alpha = 0.20f).compositeOver(backgroundDark),
      surfaceContainerLowest = surfaceContainerLowest,
      surfaceContainerLow = surfaceContainerLow,
      surfaceContainer = surfaceContainer,
      surfaceContainerHigh = surfaceContainerHigh,
      surfaceContainerHighest = surfaceContainerHighest,
    )
  }

  companion object {
    /** Capture every role when copying a system-generated palette. */
    fun fromColorSchemes(
      name: String,
      light: ColorScheme,
      dark: ColorScheme,
    ): CustomThemeDefinition =
      CustomThemeDefinition(
        name = name,
        primaryLight = light.primary,
        primaryDark = dark.primary,
        secondaryLight = light.secondary,
        secondaryDark = dark.secondary,
        tertiaryLight = light.tertiary,
        tertiaryDark = dark.tertiary,
        backgroundLight = light.background,
        backgroundDark = dark.background,
        lightOverrides = ThemeColorRole.entries.associateWith { it.color(light) },
        darkOverrides = ThemeColorRole.entries.associateWith { it.color(dark) },
      )

    fun parse(serialized: String): CustomThemeDefinition? {
      val parts = serialized.split('|')
      if ((parts.size != 5 && parts.size != 9 && parts.size != 11) || parts[0].isBlank()) return null
      return runCatching {
        val primaryLight = Color(android.graphics.Color.parseColor(parts[1]))
        val primaryDark = Color(android.graphics.Color.parseColor(parts[2]))
        CustomThemeDefinition(
          name = parts[0],
          primaryLight = primaryLight,
          primaryDark = primaryDark,
          secondaryLight = if (parts.size >= 9) Color(android.graphics.Color.parseColor(parts[3])) else primaryLight,
          secondaryDark = if (parts.size >= 9) Color(android.graphics.Color.parseColor(parts[4])) else primaryDark,
          tertiaryLight = if (parts.size >= 9) Color(android.graphics.Color.parseColor(parts[5])) else primaryLight,
          tertiaryDark = if (parts.size >= 9) Color(android.graphics.Color.parseColor(parts[6])) else primaryDark,
          backgroundLight = Color(android.graphics.Color.parseColor(parts[if (parts.size >= 9) 7 else 3])),
          backgroundDark = Color(android.graphics.Color.parseColor(parts[if (parts.size >= 9) 8 else 4])),
          lightOverrides = parts.getOrNull(9)?.let(::parseOverrides).orEmpty(),
          darkOverrides = parts.getOrNull(10)?.let(::parseOverrides).orEmpty(),
        )
      }.getOrNull()
    }

    fun parseCollection(serialized: String): List<CustomThemeDefinition> {
      if (serialized.isBlank()) return emptyList()
      val decoded =
        serialized
          .split(',')
          .mapNotNull { record ->
            runCatching {
              val bytes = Base64.decode(record, Base64.NO_WRAP or Base64.URL_SAFE)
              parse(String(bytes, StandardCharsets.UTF_8))
            }.getOrNull()
          }
      return decoded.takeIf(List<CustomThemeDefinition>::isNotEmpty)
        ?: listOfNotNull(parse(serialized))
    }

    fun serializeCollection(themes: List<CustomThemeDefinition>): String =
      themes.joinToString(",") { theme ->
        Base64.encodeToString(
          theme.serialize().toByteArray(StandardCharsets.UTF_8),
          Base64.NO_WRAP or Base64.URL_SAFE,
        )
      }
  }
}

private fun Color.toHex(): String = "#%08X".format(toArgb())

/**
 * App themes inspired by Aniyomi design
 * Each theme has light and dark color schemes with unique backgrounds
 */
enum class AppTheme(
  @StringRes val titleRes: Int,
  val primaryLight: Color,
  val primaryDark: Color,
  val secondaryLight: Color,
  val secondaryDark: Color,
  val tertiaryLight: Color,
  val tertiaryDark: Color,
  // Background colors - tinted with theme color
  val backgroundLight: Color,
  val backgroundDark: Color,
  val darkRoles: Map<ThemeColorRole, Color> = emptyMap(),
  val isDynamic: Boolean = false,
) {
  Frame(
    titleRes = R.string.theme_frame,
    primaryLight = Color(0xFFB56E25),
    primaryDark = Color(0xFFF3AE69),
    secondaryLight = Color(0xFF455A68),
    secondaryDark = Color(0xFFA9BAC5),
    tertiaryLight = Color(0xFF2B4657),
    tertiaryDark = Color(0xFF7FA6BE),
    backgroundLight = Color(0xFFF5F7F9),
    backgroundDark = Color(0xFF0C1217),
  ),
  CinemaLaLaLand(
    titleRes = R.string.theme_la_la_land,
    primaryLight = Color(0xFF805700),
    primaryDark = Color(0xFFFFD36E),
    secondaryLight = Color(0xFF334BA1),
    secondaryDark = Color(0xFFA6BAFF),
    tertiaryLight = Color(0xFF674F81),
    tertiaryDark = Color(0xFFC7A8E4),
    backgroundLight = Color(0xFFFBF6EF),
    backgroundDark = Color(0xFF0C132A),
    darkRoles = mapOf(
      ThemeColorRole.SurfaceContainerLow to Color(0xFF182347),
      ThemeColorRole.SurfaceContainer to Color(0xFF182347),
      ThemeColorRole.SurfaceContainerHigh to Color(0xFF263665),
      ThemeColorRole.SurfaceContainerHighest to Color(0xFF263665),
      ThemeColorRole.OnSurface to Color(0xFFF5F1FF),
      ThemeColorRole.OnBackground to Color(0xFFF5F1FF),
      ThemeColorRole.Outline to Color(0xFFBCE0FF),
      ThemeColorRole.Error to Color(0xFFFFADB1),
      ThemeColorRole.OnError to Color(0xFF1E1316),
    ),
  ),
  ClassicDracula(
    titleRes = R.string.theme_dracula,
    primaryLight = Color(0xFF563688),
    primaryDark = Color(0xFFBD93F9),
    secondaryLight = Color(0xFF812061),
    secondaryDark = Color(0xFFFF79C6),
    tertiaryLight = Color(0xFF005964),
    tertiaryDark = Color(0xFF8BE9FD),
    backgroundLight = Color(0xFFF8F8F2),
    backgroundDark = Color(0xFF282A36),
    darkRoles = mapOf(
      ThemeColorRole.SurfaceContainerLow to Color(0xFF303240),
      ThemeColorRole.SurfaceContainer to Color(0xFF303240),
      ThemeColorRole.SurfaceContainerHigh to Color(0xFF44475A),
      ThemeColorRole.SurfaceContainerHighest to Color(0xFF44475A),
      ThemeColorRole.OnSurface to Color(0xFFF8F8F2),
      ThemeColorRole.OnBackground to Color(0xFFF8F8F2),
      ThemeColorRole.Outline to Color(0xFF6272A4),
      ThemeColorRole.Error to Color(0xFFFF5555),
      ThemeColorRole.OnError to Color(0xFF1E1316),
    ),
  ),
  ArcticBloom(
    titleRes = R.string.theme_arctic_bloom,
    primaryLight = Color(0xFF07597B),
    primaryDark = Color(0xFFA3DEFF),
    secondaryLight = Color(0xFF006268),
    secondaryDark = Color(0xFF76DBDE),
    tertiaryLight = Color(0xFF445565),
    tertiaryDark = Color(0xFFC4D1DE),
    backgroundLight = Color(0xFFF1F8FB),
    backgroundDark = Color(0xFF0C202E),
    darkRoles = mapOf(
      ThemeColorRole.SurfaceContainerLow to Color(0xFF152F3D),
      ThemeColorRole.SurfaceContainer to Color(0xFF152F3D),
      ThemeColorRole.SurfaceContainerHigh to Color(0xFF234657),
      ThemeColorRole.SurfaceContainerHighest to Color(0xFF234657),
      ThemeColorRole.OnSurface to Color(0xFFE4F7FF),
      ThemeColorRole.OnBackground to Color(0xFFE4F7FF),
      ThemeColorRole.Outline to Color(0xFF89ABBA),
      ThemeColorRole.Error to Color(0xFFFFB5AA),
      ThemeColorRole.OnError to Color(0xFF1E1316),
    ),
  ),
  VerdantAtelier(
    titleRes = R.string.theme_verdant_atelier,
    primaryLight = Color(0xFF006441),
    primaryDark = Color(0xFF66DDAC),
    secondaryLight = Color(0xFF465E42),
    secondaryDark = Color(0xFFB0C7A5),
    tertiaryLight = Color(0xFF775333),
    tertiaryDark = Color(0xFFE7BC91),
    backgroundLight = Color(0xFFFAF6E9),
    backgroundDark = Color(0xFF10221A),
    darkRoles = mapOf(
      ThemeColorRole.SurfaceContainerLow to Color(0xFF1B3025),
      ThemeColorRole.SurfaceContainer to Color(0xFF1B3025),
      ThemeColorRole.SurfaceContainerHigh to Color(0xFF304638),
      ThemeColorRole.SurfaceContainerHighest to Color(0xFF304638),
      ThemeColorRole.OnSurface to Color(0xFFF6F0DB),
      ThemeColorRole.OnBackground to Color(0xFFF6F0DB),
      ThemeColorRole.Outline to Color(0xFF92AA90),
      ThemeColorRole.Error to Color(0xFFF3A49B),
      ThemeColorRole.OnError to Color(0xFF1E1316),
    ),
  ),
  Dynamic(
    titleRes = R.string.theme_dynamic,
    primaryLight = Color(0xFF6750A4),
    primaryDark = Color(0xFFD0BCFF),
    secondaryLight = Color(0xFF625B71),
    secondaryDark = Color(0xFFCCC2DC),
    tertiaryLight = Color(0xFF7D5260),
    tertiaryDark = Color(0xFFEFB8C8),
    backgroundLight = Color(0xFFFFFBFF),
    backgroundDark = Color(0xFF1C1B1F),
    isDynamic = true,
  ),
  ;

  fun toCustomTheme(name: String): CustomThemeDefinition =
    CustomThemeDefinition(
      name = name,
      primaryLight = primaryLight,
      primaryDark = primaryDark,
      secondaryLight = secondaryLight,
      secondaryDark = secondaryDark,
      tertiaryLight = tertiaryLight,
      tertiaryDark = tertiaryDark,
      backgroundLight = backgroundLight,
      backgroundDark = backgroundDark,
      darkOverrides = darkRoles,
    )

  fun getLightColorScheme(): ColorScheme = toCustomTheme(name).lightColorScheme()

  fun getDarkColorScheme(): ColorScheme = toCustomTheme(name).darkColorScheme()

  fun getAmoledColorScheme(): ColorScheme = toCustomTheme(name).darkColorScheme(amoledMode = true)
}

/** Keep accents and text while lifting cards above an independently black canvas. */
internal fun ColorScheme.withAmoledSurfaces(): ColorScheme =
  copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = primary.copy(alpha = 0.08f).compositeOver(Color(0xFF1A1A1A)),
    surfaceContainer = primary.copy(alpha = 0.05f).compositeOver(Color(0xFF151515)),
    surfaceContainerLow = primary.copy(alpha = 0.05f).compositeOver(Color(0xFF151515)),
    surfaceContainerLowest = Color.Black,
    surfaceContainerHigh = primary.copy(alpha = 0.05f).compositeOver(Color(0xFF151515)),
    surfaceContainerHighest = primary.copy(alpha = 0.08f).compositeOver(Color(0xFF1F1F1F)),
    surfaceDim = Color.Black,
    surfaceBright = primary.copy(alpha = 0.06f).compositeOver(Color(0xFF2A2A2A)),
  )

// Extension functions for color manipulation
private const val MINIMUM_TEXT_CONTRAST = 4.5f

internal fun Color.accessibleContentColor(): Color {
  val blackContrast = contrastRatio(Color.Black)
  val whiteContrast = contrastRatio(Color.White)
  return if (blackContrast >= whiteContrast) Color.Black else Color.White
}

private fun Color.withMinimumContrastAgainst(background: Color): Color = withMinimumContrastAgainst(listOf(background))

private fun Color.withMinimumContrastAgainst(backgrounds: List<Color>): Color {
  if (backgrounds.minOf { background -> contrastRatio(background) } >= MINIMUM_TEXT_CONTRAST) return this

  val blackContrast = backgrounds.minOf { background -> Color.Black.contrastRatio(background) }
  val whiteContrast = backgrounds.minOf { background -> Color.White.contrastRatio(background) }
  val target = if (blackContrast >= whiteContrast) Color.Black else Color.White
  var insufficientFraction = 0f
  var sufficientFraction = 1f
  repeat(12) {
    val fraction = (insufficientFraction + sufficientFraction) / 2f
    val candidate = blendToward(target, fraction)
    if (backgrounds.minOf { background -> candidate.contrastRatio(background) } >= MINIMUM_TEXT_CONTRAST) {
      sufficientFraction = fraction
    } else {
      insufficientFraction = fraction
    }
  }
  return blendToward(target, sufficientFraction)
}

private fun Color.contrastRatio(other: Color): Float {
  val relativeLuminance = luminance()
  val otherRelativeLuminance = other.luminance()
  val lighter = maxOf(relativeLuminance, otherRelativeLuminance)
  val darker = minOf(relativeLuminance, otherRelativeLuminance)
  return (lighter + 0.05f) / (darker + 0.05f)
}

private fun Color.blendToward(
  target: Color,
  fraction: Float,
): Color =
  Color(
    red = red + (target.red - red) * fraction,
    green = green + (target.green - green) * fraction,
    blue = blue + (target.blue - blue) * fraction,
    alpha = alpha + (target.alpha - alpha) * fraction,
  )

private fun Color.darken(factor: Float): Color =
  Color(
    red = (red * (1 - factor)).coerceIn(0f, 1f),
    green = (green * (1 - factor)).coerceIn(0f, 1f),
    blue = (blue * (1 - factor)).coerceIn(0f, 1f),
    alpha = alpha,
  )

private fun Color.lighten(factor: Float): Color =
  Color(
    red = (red + (1 - red) * factor).coerceIn(0f, 1f),
    green = (green + (1 - green) * factor).coerceIn(0f, 1f),
    blue = (blue + (1 - blue) * factor).coerceIn(0f, 1f),
    alpha = alpha,
  )

private fun Color.compositeOver(background: Color): Color {
  val bgAlpha = background.alpha
  val fgAlpha = alpha
  val a = fgAlpha + bgAlpha * (1f - fgAlpha)
  return if (a == 0f) {
    Color.Transparent
  } else {
    Color(
      red = (red * fgAlpha + background.red * bgAlpha * (1f - fgAlpha)) / a,
      green = (green * fgAlpha + background.green * bgAlpha * (1f - fgAlpha)) / a,
      blue = (blue * fgAlpha + background.blue * bgAlpha * (1f - fgAlpha)) / a,
      alpha = a,
    )
  }
}
