// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.core.content.ContextCompat
import app.gyrolet.mpvrx.R

internal enum class IconBackground(
  val key: String,
  @ColorRes val color: Int,
  @StringRes val label: Int,
) {
  Black("Black", R.color.icon_bg_black, R.string.app_icon_bg_black),
  White("White", R.color.icon_bg_white, R.string.app_icon_bg_white),
  Charcoal("Charcoal", R.color.icon_bg_charcoal, R.string.app_icon_bg_charcoal),
  Wallpaper("Wallpaper", R.color.icon_bg_wallpaper, R.string.app_icon_bg_wallpaper),
}

internal enum class IconMark(
  val key: String,
  @DrawableRes val layer: Int,
  @StringRes val label: Int,
) {
  Solid("Solid", R.drawable.ic_frame_launcher_foreground, R.string.app_icon_logo_solid),
}

internal class LauncherIcon(
  val background: IconBackground,
  val mark: IconMark,
  @DrawableRes val preview: Int,
  @StyleRes val splashTheme: Int,
) {
  val aliasName: String get() = "app.gyrolet.mpvrx.MainActivity"

  override fun equals(other: Any?) = other is LauncherIcon && other.background == background && other.mark == mark

  override fun hashCode() = background.hashCode() * 31 + mark.hashCode()

  companion object {
    val Default: LauncherIcon =
      LauncherIcon(
        background = IconBackground.Black,
        mark = IconMark.Solid,
        preview = R.mipmap.ic_launcher,
        splashTheme = R.style.Theme_mpvrx_Splash,
      )

    val entries: List<LauncherIcon> = listOf(Default)

    fun of(
      background: IconBackground,
      mark: IconMark,
    ): LauncherIcon = Default

    fun marksFor(background: IconBackground): List<IconMark> = listOf(IconMark.Solid)

    fun resolve(
      background: IconBackground,
      mark: IconMark,
    ): LauncherIcon = Default

    fun closest(
      context: Context,
      color: Int,
      mark: IconMark,
    ): LauncherIcon = Default
  }
}

/**
 * Frame uses the single original Frame brand icon across launcher, recents, and splash surfaces.
 */
internal object LauncherIconManager {
  private var cachedArtwork: Bitmap? = null

  fun current(context: Context): LauncherIcon = LauncherIcon.Default

  fun reconcile(context: Context) = Unit

  @Suppress("DEPRECATION")
  fun refreshTaskIcon(activity: Activity) {
    runCatching {
      val bitmap =
        cachedArtwork ?: run {
          val drawable: Drawable = ContextCompat.getDrawable(activity, R.mipmap.ic_launcher) ?: return@runCatching
          Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, it.width, it.height)
            drawable.draw(Canvas(it))
            cachedArtwork = it
          }
        }
      activity.setTaskDescription(ActivityManager.TaskDescription(activity.getString(R.string.app_name), bitmap))
    }
  }

  fun select(
    context: Context,
    icon: LauncherIcon,
  ) = Unit
}
