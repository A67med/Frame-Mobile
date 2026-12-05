/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.util.Locale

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
