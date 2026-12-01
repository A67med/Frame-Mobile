/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.gyrolet.mpvrx.ui.theme.CustomThemeDefinition
import app.gyrolet.mpvrx.ui.theme.ThemeColorRole
import java.util.Locale

data class FrameThemeDesign(
  val radius: Int = 12, // 0..24 dp
  val density: Float = 1.0f, // 0.85..1.20
  val headingScale: Float = 1.0f, // 0.85..1.20
  val surface: String = "solid", // "solid" | "glass" | "gradient"
) {
  fun normalized(): FrameThemeDesign =
    copy(
      radius = radius.coerceIn(0, 24),
      density = density.coerceIn(0.85f, 1.20f),
      headingScale = headingScale.coerceIn(0.85f, 1.20f),
      surface = surface.takeIf { it in setOf("solid", "glass", "gradient") } ?: "solid",
    )
}

data class FrameStyleTheme(
  val id: String,
  val name: String,
  val blurb: String = "",
  val canvasHex: String,
  val surfaceHex: String,
  val elevatedHex: String,
  val raisedHex: String,
  val inkHex: String,
  val inkMutedHex: String,
  val inkSubtleHex: String,
  val edgeHex: String,
  val edgeSoftHex: String,
  val accentHex: String,
  val accentSoftHex: String,
  val dangerHex: String,
  val fontPair: String = "general-sans",
  val design: FrameThemeDesign = FrameThemeDesign(),
  val backgroundDim: Float = 0.35f,
  val isBuiltIn: Boolean = false,
) {
  val swatchHexes: Triple<String, String, String> get() = Triple(canvasHex, surfaceHex, accentHex)

  fun toCustomThemeDefinition(): CustomThemeDefinition {
    val accent = parseHexColor(accentHex) ?: Color(0xFFF3AE69)
    val surface = parseHexColor(surfaceHex) ?: Color(0xFF151F27)
    val canvas = parseHexColor(canvasHex) ?: Color(0xFF0C1217)
    val secondary = parseHexColor(inkMutedHex) ?: Color(0xFFA9BAC5)
    val tertiary = parseHexColor(elevatedHex) ?: Color(0xFF22323D)
    val lightCanvas = Color(0xFFF5F7F9)
    val lightPrimary = darkenForLight(accent)

    return CustomThemeDefinition(
      name = name,
      primaryLight = lightPrimary,
      primaryDark = accent,
      secondaryLight = Color(0xFF4B5E6C),
      secondaryDark = secondary,
      tertiaryLight = Color(0xFF5D6D7A),
      tertiaryDark = tertiary,
      backgroundLight = lightCanvas,
      backgroundDark = canvas,
      darkOverrides = mapOf(ThemeColorRole.Surface to surface, ThemeColorRole.SurfaceContainerLow to surface),
    )
  }

  private fun darkenForLight(color: Color): Color =
    Color(
      red = (color.red * 0.62f).coerceIn(0f, 1f),
      green = (color.green * 0.56f).coerceIn(0f, 1f),
      blue = (color.blue * 0.50f).coerceIn(0f, 1f),
      alpha = 1f,
    )
}

object FrameThemes {
  val BUILT_IN_PRESETS: List<FrameStyleTheme> =
    listOf(
      FrameStyleTheme(
        id = "frame",
        name = "Frame",
        blurb = "Signature dark slate cinema canvas with warm amber accent.",
        canvasHex = "#0c1217",
        surfaceHex = "#151f27",
        elevatedHex = "#22323d",
        raisedHex = "#30434f",
        inkHex = "#e0e7eb",
        inkMutedHex = "#a9bac5",
        inkSubtleHex = "#8498a8",
        edgeHex = "#2939438c",
        edgeSoftHex = "#29394340",
        accentHex = "#f3ae69",
        accentSoftHex = "#f3ae692e",
        dangerHex = "#e06c75",
        fontPair = "general-sans",
        design = FrameThemeDesign(radius = 12, density = 1.0f, headingScale = 1.0f, surface = "solid"),
        isBuiltIn = true,
      ),
      FrameStyleTheme(
        id = "project-hail-mary",
        name = "Project Hail Mary",
        blurb = "Deep orbital slate with warm instrument-amber highlights.",
        canvasHex = "#0c1217",
        surfaceHex = "#151f27",
        elevatedHex = "#22323d",
        raisedHex = "#30434f",
        inkHex = "#e0e7eb",
        inkMutedHex = "#a9bac5",
        inkSubtleHex = "#8498a8",
        edgeHex = "#2939438c",
        edgeSoftHex = "#29394340",
        accentHex = "#f3ae69",
        accentSoftHex = "#f3ae692e",
        dangerHex = "#e06c75",
        fontPair = "general-sans",
        design = FrameThemeDesign(radius = 10, density = 1.0f, headingScale = 1.05f, surface = "gradient"),
        isBuiltIn = true,
      ),
      FrameStyleTheme(
        id = "la-la-land",
        name = "La La Land",
        blurb = "Twilight indigo stage with golden marquee warmth.",
        canvasHex = "#100f26",
        surfaceHex = "#1d1938",
        elevatedHex = "#2c254b",
        raisedHex = "#403560",
        inkHex = "#f4efff",
        inkMutedHex = "#c7bbdf",
        inkSubtleHex = "#aa9cc8",
        edgeHex = "#70618d8c",
        edgeSoftHex = "#70618d40",
        accentHex = "#f4d66e",
        accentSoftHex = "#f4d66e2e",
        dangerHex = "#ff8694",
        fontPair = "sentient-switzer",
        design = FrameThemeDesign(radius = 18, density = 1.1f, headingScale = 1.08f, surface = "gradient"),
        isBuiltIn = true,
      ),
      FrameStyleTheme(
        id = "dune",
        name = "Dune",
        blurb = "Arrakis sandstone shadows and muted spice gold.",
        canvasHex = "#171410",
        surfaceHex = "#252018",
        elevatedHex = "#342b20",
        raisedHex = "#493b2b",
        inkHex = "#f1e6ce",
        inkMutedHex = "#c9b99c",
        inkSubtleHex = "#ab997b",
        edgeHex = "#8570528c",
        edgeSoftHex = "#85705240",
        accentHex = "#dfb378",
        accentSoftHex = "#dfb3782e",
        dangerHex = "#ff8694",
        fontPair = "cabinet-switzer",
        design = FrameThemeDesign(radius = 4, density = 1.15f, headingScale = 1.1f, surface = "solid"),
        isBuiltIn = true,
      ),
      FrameStyleTheme(
        id = "doomsday",
        name = "Doomsday",
        blurb = "Deep emerald obsidian with tactical gold contrast.",
        canvasHex = "#080e0b",
        surfaceHex = "#142019",
        elevatedHex = "#233429",
        raisedHex = "#354737",
        inkHex = "#f0f2df",
        inkMutedHex = "#c0c9ac",
        inkSubtleHex = "#a0b18e",
        edgeHex = "#5868478c",
        edgeSoftHex = "#58684740",
        accentHex = "#d7c55c",
        accentSoftHex = "#d7c55c2e",
        dangerHex = "#ff8694",
        fontPair = "cabinet-switzer",
        design = FrameThemeDesign(radius = 6, density = 1.05f, headingScale = 1.12f, surface = "solid"),
        isBuiltIn = true,
      ),
      FrameStyleTheme(
        id = "zodiac",
        name = "Zodiac",
        blurb = "Cold newsroom teal-slate and crisp cyan ink.",
        canvasHex = "#080f13",
        surfaceHex = "#111e24",
        elevatedHex = "#1b2d35",
        raisedHex = "#2b414b",
        inkHex = "#e1ebed",
        inkMutedHex = "#b2c5cb",
        inkSubtleHex = "#91adb6",
        edgeHex = "#49636d8c",
        edgeSoftHex = "#49636d40",
        accentHex = "#9cc9cf",
        accentSoftHex = "#9cc9cf2e",
        dangerHex = "#ff8694",
        fontPair = "jura-inter",
        design = FrameThemeDesign(radius = 4, density = 1.1f, headingScale = 1.05f, surface = "solid"),
        isBuiltIn = true,
      ),
    )

  fun defaultTheme(): FrameStyleTheme = BUILT_IN_PRESETS.first()

}

fun parseHexColor(raw: String?): Color? {
  val clean = raw?.trim()?.removePrefix("#") ?: return null
  return when (clean.length) {
    6 -> runCatching { Color(("FF$clean").toLong(16)) }.getOrNull()
    8 -> {
      // CSS #RRGGBBAA -> Android 0xAARRGGBB
      runCatching {
        val rgb = clean.substring(0, 6)
        val alpha = clean.substring(6, 8)
        Color(("$alpha$rgb").toLong(16))
      }.getOrNull()
    }
    else -> null
  }
}

fun Color.toCssHex6(): String {
  val argb = toArgb()
  val r = (argb shr 16) and 0xFF
  val g = (argb shr 8) and 0xFF
  val b = argb and 0xFF
  return "#%02x%02x%02x".format(Locale.US, r, g, b)
}
