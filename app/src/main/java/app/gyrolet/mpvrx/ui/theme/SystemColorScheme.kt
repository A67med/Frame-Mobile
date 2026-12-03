// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.theme

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.abs

/** Read the framework's active overlays. App-scoped resources can contain unoverlaid swatches. */
@RequiresApi(Build.VERSION_CODES.S)
internal fun systemColorScheme(context: Context, dark: Boolean): ColorScheme? {
  return try {
    val framework = context.createPackageContext("android", 0)
    val native = if (dark) dynamicDarkColorScheme(framework) else dynamicLightColorScheme(framework)
    if (Build.VERSION.SDK_INT < 34) return native
    val palette = { group: Int -> SystemTones(framework, toneResources[group]) }
    val primary = palette(0)
    val secondary = palette(1)
    val tertiary = palette(2)
    val accentTone = if (dark) 80 else 40
    // Android 14 added semantic roles. Some overlays update the tonal swatches independently.
    if (sameHue(native.primary, primary[accentTone]) &&
      sameHue(native.secondary, secondary[accentTone]) &&
      sameHue(native.tertiary, tertiary[accentTone])
    ) return native

    val neutral = palette(3)
    val variant = palette(4)
    val foreground = if (dark) 20 else 100
    val container = if (dark) 30 else 90
    val onContainer = if (dark) 90 else 10
    val surface = neutral[if (dark) 6 else 98]
    val onSurface = neutral[if (dark) 90 else 10]
    native.copy(
      primary = primary[accentTone],
      onPrimary = primary[foreground],
      primaryContainer = primary[container],
      onPrimaryContainer = primary[onContainer],
      primaryFixed = primary[90],
      primaryFixedDim = primary[80],
      onPrimaryFixed = primary[10],
      onPrimaryFixedVariant = primary[30],
      secondary = secondary[accentTone],
      onSecondary = secondary[foreground],
      secondaryContainer = secondary[container],
      onSecondaryContainer = secondary[onContainer],
      secondaryFixed = secondary[90],
      secondaryFixedDim = secondary[80],
      onSecondaryFixed = secondary[10],
      onSecondaryFixedVariant = secondary[30],
      tertiary = tertiary[accentTone],
      onTertiary = tertiary[foreground],
      tertiaryContainer = tertiary[container],
      onTertiaryContainer = tertiary[onContainer],
      tertiaryFixed = tertiary[90],
      tertiaryFixedDim = tertiary[80],
      onTertiaryFixed = tertiary[10],
      onTertiaryFixedVariant = tertiary[30],
      inversePrimary = primary[if (dark) 40 else 80],
      surfaceTint = primary[accentTone],
      background = surface,
      onBackground = onSurface,
      surface = surface,
      onSurface = onSurface,
      surfaceDim = neutral[if (dark) 6 else 87],
      surfaceBright = neutral[if (dark) 24 else 98],
      surfaceContainerLowest = neutral[if (dark) 4 else 100],
      surfaceContainerLow = neutral[if (dark) 10 else 96],
      surfaceContainer = neutral[if (dark) 12 else 94],
      surfaceContainerHigh = neutral[if (dark) 17 else 92],
      surfaceContainerHighest = neutral[if (dark) 22 else 90],
      surfaceVariant = variant[if (dark) 30 else 90],
      onSurfaceVariant = variant[if (dark) 80 else 30],
      inverseSurface = neutral[if (dark) 90 else 20],
      inverseOnSurface = neutral[if (dark) 20 else 95],
      outline = variant[if (dark) 60 else 50],
      outlineVariant = variant[if (dark) 30 else 80],
    )
  } catch (_: Resources.NotFoundException) {
    null
  } catch (_: PackageManager.NameNotFoundException) {
    null
  }
}

private fun sameHue(role: Color, swatch: Color): Boolean {
  val a = FloatArray(3)
  val b = FloatArray(3)
  ColorUtils.colorToHSL(role.toArgb(), a)
  ColorUtils.colorToHSL(swatch.toArgb(), b)
  // Ignore lightness (including system contrast adjustments) and hue noise in near-grays.
  if (minOf(a[1], b[1]) < 0.09f) return maxOf(a[1], b[1]) < 0.18f
  val delta = abs(a[0] - b[0])
  return minOf(delta, 360f - delta) <= 18f
}

private val toneValues = intArrayOf(100, 99, 95, 90, 80, 70, 60, 50, 40, 30, 20, 10, 0)

private class SystemTones(private val context: Context, private val ids: IntArray) {
  operator fun get(tone: Int): Color {
    val i = toneValues.indexOfFirst { it <= tone }
    val lower = Color(context.getColor(ids[i]))
    if (toneValues[i] == tone) return lower
    val higher = Color(context.getColor(ids[i - 1]))
    return lerp(lower, higher, (tone - toneValues[i]).toFloat() / (toneValues[i - 1] - toneValues[i]))
  }
}

@RequiresApi(Build.VERSION_CODES.S)
private val toneResources = arrayOf(
  intArrayOf(
    android.R.color.system_accent1_0,
    android.R.color.system_accent1_10,
    android.R.color.system_accent1_50,
    android.R.color.system_accent1_100,
    android.R.color.system_accent1_200,
    android.R.color.system_accent1_300,
    android.R.color.system_accent1_400,
    android.R.color.system_accent1_500,
    android.R.color.system_accent1_600,
    android.R.color.system_accent1_700,
    android.R.color.system_accent1_800,
    android.R.color.system_accent1_900,
    android.R.color.system_accent1_1000,
  ),
  intArrayOf(
    android.R.color.system_accent2_0,
    android.R.color.system_accent2_10,
    android.R.color.system_accent2_50,
    android.R.color.system_accent2_100,
    android.R.color.system_accent2_200,
    android.R.color.system_accent2_300,
    android.R.color.system_accent2_400,
    android.R.color.system_accent2_500,
    android.R.color.system_accent2_600,
    android.R.color.system_accent2_700,
    android.R.color.system_accent2_800,
    android.R.color.system_accent2_900,
    android.R.color.system_accent2_1000,
  ),
  intArrayOf(
    android.R.color.system_accent3_0,
    android.R.color.system_accent3_10,
    android.R.color.system_accent3_50,
    android.R.color.system_accent3_100,
    android.R.color.system_accent3_200,
    android.R.color.system_accent3_300,
    android.R.color.system_accent3_400,
    android.R.color.system_accent3_500,
    android.R.color.system_accent3_600,
    android.R.color.system_accent3_700,
    android.R.color.system_accent3_800,
    android.R.color.system_accent3_900,
    android.R.color.system_accent3_1000,
  ),
  intArrayOf(
    android.R.color.system_neutral1_0,
    android.R.color.system_neutral1_10,
    android.R.color.system_neutral1_50,
    android.R.color.system_neutral1_100,
    android.R.color.system_neutral1_200,
    android.R.color.system_neutral1_300,
    android.R.color.system_neutral1_400,
    android.R.color.system_neutral1_500,
    android.R.color.system_neutral1_600,
    android.R.color.system_neutral1_700,
    android.R.color.system_neutral1_800,
    android.R.color.system_neutral1_900,
    android.R.color.system_neutral1_1000,
  ),
  intArrayOf(
    android.R.color.system_neutral2_0,
    android.R.color.system_neutral2_10,
    android.R.color.system_neutral2_50,
    android.R.color.system_neutral2_100,
    android.R.color.system_neutral2_200,
    android.R.color.system_neutral2_300,
    android.R.color.system_neutral2_400,
    android.R.color.system_neutral2_500,
    android.R.color.system_neutral2_600,
    android.R.color.system_neutral2_700,
    android.R.color.system_neutral2_800,
    android.R.color.system_neutral2_900,
    android.R.color.system_neutral2_1000,
  ),
)
