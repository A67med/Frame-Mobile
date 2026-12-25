/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.toArgb
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.theme.resolveFrameColors
import com.a67med.frame.ui.FrameDestination
import okhttp3.OkHttpClient
import org.koin.java.KoinJavaComponent.get
import kotlin.math.roundToInt

/** The colors of the chosen theme, for the parts of a widget that are not on a picture. */
internal class WidgetPalette(
  @param:ColorInt val ground: Int,
  @param:ColorInt val tile: Int,
  @param:ColorInt val title: Int,
  @param:ColorInt val text: Int,
  @param:ColorInt val accent: Int,
  @param:ColorInt val onAccent: Int,
  @param:ColorInt val track: Int,
) {
  companion object {
    fun of(context: Context): WidgetPalette {
      val colors = resolveFrameColors(context, get<AppearancePreferences>(AppearancePreferences::class.java).appTheme.get())
      return WidgetPalette(
        ground = colors.background.toArgb(),
        tile = colors.surfacePanel.toArgb(),
        title = colors.textPrimary.toArgb(),
        text = colors.textSecondary.toArgb(),
        accent = colors.accent.toArgb(),
        onAccent = colors.onAccent.toArgb(),
        track = colors.progressTrack.toArgb(),
      )
    }
  }
}

/** Pictures from the same cache as the app, so widgets have them without a connection too. */
internal class WidgetPictures(
  private val context: Context,
) {
  private val client = get<OkHttpClient>(OkHttpClient::class.java)
  private val isOffline = get<FramePreferences>(FramePreferences::class.java).offlineModeOnly.get()

  /** For text to stand on: a scene first, a poster only when there is nothing else. */
  suspend fun wide(title: WidgetTitle): Bitmap? = load(title.backdropUrl) ?: still(title) ?: load(title.posterUrl)

  suspend fun poster(title: WidgetTitle): Bitmap? = load(title.posterUrl) ?: still(title) ?: load(title.backdropUrl)

  private suspend fun load(url: String?): Bitmap? = url?.let { FrameImageCache.load(context, client, it, isOffline, maxDimensionPx = 780) }

  private suspend fun still(title: WidgetTitle): Bitmap? = FrameImageCache.localStill(context, title.uri)
}

/**
 * Fills the shared parts of the widget layouts. Everything a theme can change is tinted here, because
 * layouts of widgets only follow the theme of an app since Android 12.
 */
internal open class WidgetPainter(
  val context: Context,
) {
  val palette = WidgetPalette.of(context)
  val fontScale: Float = context.resources.configuration.fontScale
  private val density = context.resources.displayMetrics.density

  fun views(layout: Int): RemoteViews = RemoteViews(context.packageName, layout).apply { tint(R.id.widget_ground, palette.ground) }

  /** The same height for everything that takes one row, but never more than the launcher gives. */
  fun bar(
    layout: Int,
    height: Int,
  ): RemoteViews =
    views(layout).apply {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && height in 1 until WidgetSizing.BAR_HEIGHT) {
        setViewLayoutHeight(R.id.widget_root, height.toFloat(), android.util.TypedValue.COMPLEX_UNIT_DIP)
      }
    }

  /** The picture, or the sign of what is missing. [size] is that of the picture itself. */
  fun RemoteViews.picture(
    art: Bitmap?,
    size: WidgetSize,
    radius: Int = R.dimen.frame_widget_corner_radius,
  ) {
    show(R.id.widget_art, art != null)
    show(R.id.widget_placeholder, art == null)
    tint(R.id.widget_placeholder, palette.text)
    if (art != null) setImageViewBitmap(R.id.widget_art, rounded(art, size, radius))
  }

  /** Android clips the pictures of widgets to round corners since version 12. Before that, the picture has to have them. */
  fun rounded(
    art: Bitmap,
    size: WidgetSize,
    radius: Int,
  ): Bitmap =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      art
    } else {
      art.cutTo(size, context.resources.getDimension(radius) / density, density)
    }

  /**
   * The part that was watched. It is drawn instead of using a progress bar, because the color of those
   * can only be chosen since Android 12, and some phones give them a shape of their own.
   */
  fun RemoteViews.progress(
    fraction: Float,
    width: Int,
    height: Int = 4,
    @ColorInt track: Int = ON_PICTURE_TRACK,
  ) {
    show(R.id.widget_progress, fraction > 0f)
    if (fraction > 0f) setImageViewBitmap(R.id.widget_progress, progressLine(fraction, width, height, palette.accent, track))
  }

  fun RemoteViews.play(label: String? = null) {
    tint(R.id.widget_play_ground, palette.accent)
    tint(R.id.widget_play_icon, palette.onAccent)
    if (label != null) write(R.id.widget_play_label, label, palette.onAccent)
  }

  /** Stands in for the content while there is none. */
  fun message(
    layout: Int,
    title: Int,
    text: Int,
    size: WidgetSize,
    opens: FrameDestination,
  ): RemoteViews =
    (if (WidgetSizing.isBar(size)) bar(layout, size.height) else views(layout)).apply {
      show(R.id.widget_content, false)
      show(R.id.widget_message, true)
      write(R.id.widget_message_title, context.getString(title), palette.title)
      write(R.id.widget_message_text, context.getString(text), palette.text)
      onTap(context, R.id.widget_root, FrameWidgetLaunchActivity.open(context, opens))
    }
}

internal fun RemoteViews.show(
  id: Int,
  isShown: Boolean,
) = setViewVisibility(id, if (isShown) View.VISIBLE else View.GONE)

internal fun RemoteViews.tint(
  id: Int,
  @ColorInt color: Int,
) = setInt(id, "setColorFilter", color)

/** Takes the line away when there is nothing to write on it. */
internal fun RemoteViews.write(
  id: Int,
  text: CharSequence?,
  @ColorInt color: Int,
) {
  show(id, !text.isNullOrBlank())
  setTextViewText(id, text ?: "")
  setTextColor(id, color)
}

internal fun RemoteViews.onTap(
  context: Context,
  id: Int,
  intent: Intent,
) = setOnClickPendingIntent(
  id,
  PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
)

/** The middle of a cover, small enough for the memory a launcher gives to a widget. */
internal fun Bitmap.toSquare(maxSide: Int): Bitmap {
  val source = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
  val side = minOf(source.width, source.height)
  val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
  return if (side > maxSide) Bitmap.createScaledBitmap(square, maxSide, maxSide, true) else square
}

/** Cuts the middle out of a picture, in the shape of [size] and with round corners of [radius] dp. */
internal fun Bitmap.cutTo(
  size: WidgetSize,
  radius: Float,
  density: Float,
): Bitmap {
  // Half as many pixels are enough behind text, and the memory of a widget is limited.
  val scale = density * minOf(1f, 720f / (maxOf(size.width, size.height) * density))
  val width = (size.width * scale).roundToInt().coerceAtLeast(1)
  val height = (size.height * scale).roundToInt().coerceAtLeast(1)
  val source = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
  val zoom = maxOf(width.toFloat() / source.width, height.toFloat() / source.height)
  val placed =
    Matrix().apply {
      setScale(zoom, zoom)
      postTranslate((width - source.width * zoom) / 2, (height - source.height * zoom) / 2)
    }
  val cut = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  paint.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(placed) }
  Canvas(cut).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius * scale, radius * scale, paint)
  return cut
}

private fun progressLine(
  fraction: Float,
  width: Int,
  height: Int,
  @ColorInt color: Int,
  @ColorInt track: Int,
): Bitmap {
  val length = width.coerceIn(24, 480) * 2f
  val thickness = height * 2f
  val line = Bitmap.createBitmap(length.toInt(), thickness.toInt(), Bitmap.Config.ARGB_8888)
  val canvas = Canvas(line)
  val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  paint.color = track
  canvas.drawRoundRect(0f, 0f, length, thickness, thickness / 2, thickness / 2, paint)
  paint.color = color
  canvas.drawRoundRect(0f, 0f, (length * fraction.coerceIn(0f, 1f)).coerceAtLeast(thickness), thickness, thickness / 2, thickness / 2, paint)
  return line
}

/** For text and lines on pictures, whatever colors those have. */
@ColorInt internal const val ON_PICTURE_TRACK = 0x52FFFFFF
@ColorInt internal const val ON_PICTURE_TEXT = 0xD9FFFFFF.toInt()
@ColorInt internal const val ON_PICTURE_TITLE = Color.WHITE
