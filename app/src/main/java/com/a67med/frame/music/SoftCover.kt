/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.graphics.Bitmap

/** Blurs a few pixels instead of the whole picture. This works on every version of Android and costs next to nothing. */
internal fun softened(cover: Bitmap): Bitmap {
  val side = 24
  val small = Bitmap.createScaledBitmap(cover, side, side, true).copy(Bitmap.Config.ARGB_8888, true)
  val pixels = IntArray(side * side)
  small.getPixels(pixels, 0, side, 0, 0, side, side)
  repeat(3) { softenPixels(pixels, side) }
  small.setPixels(pixels, 0, side, 0, 0, side, side)
  return small
}

/** Every pixel becomes the average of those around it. The edge repeats itself. */
internal fun softenPixels(
  pixels: IntArray,
  side: Int,
  reach: Int = 2,
) {
  val count = (2 * reach + 1) * (2 * reach + 1)
  val source = pixels.copyOf()
  for (y in 0 until side) {
    for (x in 0 until side) {
      var red = 0
      var green = 0
      var blue = 0
      for (dy in -reach..reach) {
        for (dx in -reach..reach) {
          val pixel = source[(y + dy).coerceIn(0, side - 1) * side + (x + dx).coerceIn(0, side - 1)]
          red += pixel shr 16 and 0xFF
          green += pixel shr 8 and 0xFF
          blue += pixel and 0xFF
        }
      }
      pixels[y * side + x] = 0xFF shl 24 or (red / count shl 16) or (green / count shl 8) or (blue / count)
    }
  }
}
