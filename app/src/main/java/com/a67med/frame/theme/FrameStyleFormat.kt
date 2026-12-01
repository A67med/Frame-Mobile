/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.gyrolet.mpvrx.ui.theme.CustomThemeDefinition
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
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

/**
 * Portable Frame Theme Studio theme model compatible with Frame Desktop's `.framestyle`
 * manifest and `@tokens` color palette specification.
 *
 * Note: Desktop-only `@css`, `@html`, and `@js` DOM hooks are preserved passively on import/export
 * when present, while Android renders native Material 3 Expressive color/typography/shape tokens.
 */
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

object FrameStyleFormat {
  private val json = Json { ignoreUnknownKeys = true }

  val REQUIRED_TOKEN_KEYS =
    listOf(
      "--color-canvas",
      "--color-surface",
      "--color-elevated",
      "--color-raised",
      "--color-ink",
      "--color-ink-muted",
      "--color-ink-subtle",
      "--color-edge",
      "--color-edge-soft",
      "--color-accent",
      "--color-accent-soft",
      "--color-danger",
    )

  /**
   * Built-in Frame cinematic presets matching Frame Desktop's exact hex palettes.
   */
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

  fun serialize(theme: FrameStyleTheme): String {
    val designJson = json.encodeToString(theme.design.normalized())
    return buildString {
      appendLine("# Frame Style")
      appendLine("name: ${theme.name.take(60)}")
      appendLine("swatch: ${theme.canvasHex}, ${theme.surfaceHex}, ${theme.accentHex}")
      if (theme.blurb.isNotBlank()) appendLine("blurb: ${theme.blurb.take(160)}")
      appendLine("font: ${theme.fontPair}")
      appendLine("design: $designJson")
      appendLine("bg-dim: ${"%.2f".format(Locale.US, theme.backgroundDim.coerceIn(0f, 1f))}")
      appendLine()
      appendLine("@tokens")
      appendLine("--color-canvas: ${theme.canvasHex}")
      appendLine("--color-surface: ${theme.surfaceHex}")
      appendLine("--color-elevated: ${theme.elevatedHex}")
      appendLine("--color-raised: ${theme.raisedHex}")
      appendLine("--color-ink: ${theme.inkHex}")
      appendLine("--color-ink-muted: ${theme.inkMutedHex}")
      appendLine("--color-ink-subtle: ${theme.inkSubtleHex}")
      appendLine("--color-edge: ${theme.edgeHex}")
      appendLine("--color-edge-soft: ${theme.edgeSoftHex}")
      appendLine("--color-accent: ${theme.accentHex}")
      appendLine("--color-accent-soft: ${theme.accentSoftHex}")
      appendLine("--color-danger: ${theme.dangerHex}")
    }
  }

  /**
   * Parses a `.framestyle` (or `.harborstyle`) text file into a validated [FrameStyleTheme].
   */
  fun parse(
    rawText: String,
    idOverride: String? = null,
  ): Result<FrameStyleTheme> =
    runCatching {
      val normalized = rawText.removePrefix("\uFEFF").replace("\r\n", "\n")
      val headers = mutableMapOf<String, String>()
      val tokens = mutableMapOf<String, String>()
      var currentBlock: String? = null

      for (rawLine in normalized.split('\n')) {
        val line = rawLine.trim()
        if (line.isEmpty() || (currentBlock == null && line.startsWith("#")) || (currentBlock == "tokens" && line.startsWith("#"))) {
          continue
        }
        val blockMatch = Regex("^@(tokens|css|html|js)$", RegexOption.IGNORE_CASE).matchEntire(line)
        if (blockMatch != null) {
          currentBlock = blockMatch.groupValues[1].lowercase(Locale.US)
          continue
        }
        when (currentBlock) {
          null -> {
            val sep = line.indexOf(':')
            if (sep > 0) {
              val key = line.substring(0, sep).trim().lowercase(Locale.US)
              val value = line.substring(sep + 1).trim()
              headers[key] = value
            }
          }
          "tokens" -> {
            val sep = line.indexOf(':')
            if (sep > 0) {
              val key = line.substring(0, sep).trim().lowercase(Locale.US)
              val value = line.substring(sep + 1).trim().removeSuffix(";").trim()
              tokens[key] = value
            }
          }
          else -> Unit // Preserve compatibility by safely ignoring desktop-only @css/@html/@js blocks
        }
      }

      val name = headers["name"]?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
        ?: throw IllegalArgumentException("Missing required 'name' header in .framestyle file.")

      val missing = REQUIRED_TOKEN_KEYS.filter { tokens[it].isNullOrBlank() }
      if (missing.isNotEmpty()) {
        throw IllegalArgumentException("Missing required @tokens keys: ${missing.joinToString(", ")}")
      }

      val parsedDesign =
        headers["design"]
          ?.let { runCatching { json.decodeFromString<FrameThemeDesign>(it).normalized() }.getOrNull() }
          ?: FrameThemeDesign()

      val slug = name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "custom" }
      val id = idOverride ?: "user:$slug-${System.currentTimeMillis().toString(36)}"

      FrameStyleTheme(
        id = id,
        name = name,
        blurb = headers["blurb"].orEmpty().take(160),
        canvasHex = tokens.getValue("--color-canvas"),
        surfaceHex = tokens.getValue("--color-surface"),
        elevatedHex = tokens.getValue("--color-elevated"),
        raisedHex = tokens.getValue("--color-raised"),
        inkHex = tokens.getValue("--color-ink"),
        inkMutedHex = tokens.getValue("--color-ink-muted"),
        inkSubtleHex = tokens.getValue("--color-ink-subtle"),
        edgeHex = tokens.getValue("--color-edge"),
        edgeSoftHex = tokens.getValue("--color-edge-soft"),
        accentHex = tokens.getValue("--color-accent"),
        accentSoftHex = tokens.getValue("--color-accent-soft"),
        dangerHex = tokens.getValue("--color-danger"),
        fontPair = headers["font"]?.takeIf { it.isNotBlank() } ?: "general-sans",
        design = parsedDesign,
        backgroundDim = headers["bg-dim"]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.35f,
        isBuiltIn = false,
      )
    }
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
