/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.ui.theme.AppTheme
import com.a67med.frame.ui.FrameDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.java.KoinJavaComponent.get

/** All widgets, laid out the way a launcher does it, in every theme and at every size they can take. */
class FrameWidgetsInstrumentationTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext
  private val density = context.resources.displayMetrics.density

  @Test
  fun everyWidgetIsOfferedWithPreviewAndSizes() {
    val offered = AppWidgetManager.getInstance(context).getInstalledProvidersForPackage(context.packageName, null)
    assertEquals(FrameWidget.entries.size, offered.size)
    for (widget in FrameWidget.entries) {
      val info = checkNotNull(offered.firstOrNull { it.provider == widget.component(context) }) { "$widget is not offered" }
      assertTrue("$widget has no preview picture", info.previewImage != 0)
      assertTrue("$widget has no first layout", info.initialLayout != 0)
      assertEquals(context.getString(widget.title), info.loadLabel(context.packageManager))
      // Widgets of one row have to fit the shortest rows of home screens.
      if (widget.cells.first().second == 1) assertTrue("$widget needs ${info.minHeight / density} dp", info.minHeight / density <= 60)
      assertTrue(info.minResizeWidth <= info.minWidth && info.minResizeHeight <= info.minHeight)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        assertTrue("$widget has no preview layout", info.previewLayout != 0)
        assertEquals("$widget", widget.cells.first(), info.targetCellWidth to info.targetCellHeight)
        assertNotNull(LayoutInflater.from(context).inflate(info.previewLayout, FrameLayout(context), false))
      }
    }
  }

  @Test
  fun nothingIsCutOffAtAnySize() {
    for (fontScale in listOf(1f, 1.3f)) {
      val scaled = context.withFontScale(fontScale)
      for (widget in FrameWidget.entries) {
        val face = sampleFace(scaled, widget)
        for (size in sizesOf(widget)) lay(scaled, face, size).check("$widget at ${size.width} × ${size.height}, text × $fontScale")
      }
    }
  }

  @Test
  fun widgetsWithoutTitlesSayWhatToDo() {
    val painter = WidgetPainter(context)
    for (layout in listOf(R.layout.frame_widget_card, R.layout.frame_widget_bar, R.layout.frame_widget_shelf)) {
      val size = if (layout == R.layout.frame_widget_bar) WidgetSize(300, 72) else WidgetSize(164, 176)
      val face =
        WidgetFace(hasContent = false) {
          painter.message(layout, R.string.frame_widget_empty_continue, R.string.frame_widget_empty_continue_text, size, FrameDestination.LIBRARY)
        }
      val root = lay(context, face, size)
      root.check("Message in ${context.resources.getResourceEntryName(layout)}")
      assertTrue(root.findViewById<View>(R.id.widget_message).isShownIn(root))
      assertFalse(root.findViewById<View>(R.id.widget_content).isShownIn(root))
    }
    for (widget in FrameWidget.entries.filter { it.isMusic }) {
      val face = emptyMusicFace(context, isBar = widget == FrameWidget.MUSIC_BAR)
      assertFalse(face.hasContent)
      for (size in sizesOf(widget)) {
        val root = lay(context, face, size)
        root.check("Empty $widget at ${size.width} × ${size.height}")
        assertFalse(root.findViewById<View>(R.id.widget_controls).isShownIn(root))
      }
    }
  }

  @Test
  fun widgetsFollowTheTheme() {
    val theme = get<AppearancePreferences>(AppearancePreferences::class.java).appTheme
    val before = theme.get()
    try {
      val grounds =
        AppTheme.entries.associateWith {
          theme.set(it)
          val size = WidgetSize(368, 72)
          val root = lay(context, sampleFace(context, FrameWidget.CONTINUE_WATCHING), size)
          root.check("$it")
          // Between the picture and the edge there is nothing but the ground.
          root.draw().getPixel((5 * density).toInt(), root.height / 2)
        }
      assertEquals("Frame", FRAME_GROUND, grounds.getValue(AppTheme.FrameBrand))
      assertEquals("Frame Black", Color.BLACK, grounds.getValue(AppTheme.Frame))
      assertEquals("Material You", Color.BLACK, grounds.getValue(AppTheme.Dynamic))
    } finally {
      theme.set(before)
    }
  }

  @Test
  fun picturesGetRoundCornersOnOlderPhones() {
    val picture = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    val cut = picture.cutTo(WidgetSize(100, 100), radius = 20f, density = 2f)
    assertEquals(200, cut.width)
    assertEquals(200, cut.height)
    for (corner in listOf(0 to 0, 199 to 0, 0 to 199, 199 to 199)) assertEquals("$corner", 0, Color.alpha(cut.getPixel(corner.first, corner.second)))
    assertEquals(Color.RED, cut.getPixel(100, 100))
    assertEquals(Color.RED, cut.getPixel(100, 0))
    // Pictures of large widgets stay small enough for the launcher.
    assertTrue(picture.cutTo(WidgetSize(520, 420), radius = 20f, density = 3f).width <= 720)
  }

  @Test
  fun everyTitleOpensItself() {
    val first = FrameWidgetLaunchActivity.play(context, sampleTitle(1))
    val second = FrameWidgetLaunchActivity.play(context, sampleTitle(2))
    // Android keeps one pending action for all intents it cannot tell apart.
    assertFalse(first.filterEquals(second))
    assertFalse(first.filterEquals(FrameWidgetLaunchActivity.resumeMusic(context)))
    val tabs = FrameDestination.entries.map { FrameWidgetLaunchActivity.open(context, it) }
    for (a in tabs.indices) for (b in 0 until a) assertFalse(tabs[a].filterEquals(tabs[b]))
  }

  private fun sampleTitle(id: Long) =
    WidgetTitle(
      mediaKey = "movie:$id",
      mediaId = id,
      uri = "content://frame/file/$id",
      title = "Movie $id",
      isEpisode = false,
      code = "2020",
      facts = "2020",
      state = null,
      fraction = 0f,
      positionMs = 0L,
      backdropUrl = null,
      posterUrl = null,
    )

  /** The sizes on offer, the smallest one a launcher can choose, and unusual ones. */
  private fun sizesOf(widget: FrameWidget): List<WidgetSize> {
    val info = AppWidgetManager.getInstance(context).getInstalledProvidersForPackage(context.packageName, null).first { it.provider == widget.component(context) }
    val smallest = WidgetSize((info.minResizeWidth / density).toInt(), (info.minResizeHeight / density).toInt())
    val usual = widget.cells.map { (columns, rows) -> WidgetSize(92 * columns - 8, listOf(72, 176, 272)[rows - 1]) }
    val unusual = listOf(WidgetSize(250, 72), WidgetSize(200, 130), WidgetSize(164, 176), WidgetSize(276, 272), WidgetSize(600, 118), WidgetSize(480, 400))
    return (usual + smallest + unusual).filter { it.width >= smallest.width && it.height >= smallest.height && (widget != FrameWidget.MUSIC_BAR || it.height < 118) }
  }

  private fun lay(
    context: Context,
    face: WidgetFace,
    size: WidgetSize,
  ): View {
    lateinit var root: View
    instrumentation.runOnMainSync {
      val parent = FrameLayout(context)
      root = face.views(size).apply(context, parent)
      parent.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
      val width = (size.width * density).toInt()
      val height = (size.height * density).toInt()
      parent.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
      parent.layout(0, 0, width, height)
    }
    return root
  }

  private fun View.check(where: String) {
    val bounds = Rect(0, 0, width, height)
    val texts = mutableListOf<Pair<TextView, Rect>>()
    val buttons = mutableListOf<Pair<View, Rect>>()

    fun visit(view: View) {
      if (view.visibility != View.VISIBLE) return
      val area = Rect(0, 0, view.width, view.height)
      if (view !== this) (this as ViewGroup).offsetDescendantRectToMyCoords(view, area)
      if (view is TextView && view.text.isNotBlank()) {
        assertTrue("$where: “${view.text}” has no room", area.width() > 0 && area.height() > 0)
        assertTrue("$where: “${view.text}” is cut off", view.layout.height + view.compoundPaddingTop + view.compoundPaddingBottom <= view.height + density)
        texts += view to area
      }
      // The ground can be tapped as well, and the buttons lie on it.
      if (view.hasOnClickListeners() && view !== this && view.id != R.id.widget_root) {
        assertTrue("$where: ${view.name} is ${area.width() / density} × ${area.height() / density} dp", minOf(area.width(), area.height()) >= 39 * density)
        buttons += view to area
      }
      if (view is TextView || view.hasOnClickListeners()) {
        assertTrue("$where: ${view.name} at $area leaves $bounds", bounds.contains(area))
      }
      if (view is ViewGroup) for (index in 0 until view.childCount) visit(view.getChildAt(index))
    }
    visit(this)

    // Only the lowest rows have no room for a title. The cover and the buttons are still there.
    assertTrue("$where: nothing to read", texts.isNotEmpty() || buttons.size >= 2 && height < 56 * density)
    for ((text, area) in texts) {
      for ((other, otherArea) in texts) if (other !== text) assertFalse("$where: “${text.text}” is on “${other.text}”", Rect.intersects(area, otherArea))
    }
    for ((button, area) in buttons) {
      for ((other, otherArea) in buttons) {
        if (other !== button) assertFalse("$where: ${button.name} is on ${other.name}", Rect.intersects(area, otherArea))
      }
    }
  }

  private val View.name: String get() = if (id == View.NO_ID) javaClass.simpleName else resources.getResourceEntryName(id)

  private fun View.isShownIn(root: View): Boolean {
    var view: View? = this
    while (view != null) {
      if (view.visibility != View.VISIBLE) return false
      if (view === root) return true
      view = view.parent as? View
    }
    return false
  }

  private fun View.draw(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

  private fun Context.withFontScale(scale: Float): Context = createConfigurationContext(Configuration(resources.configuration).apply { fontScale = scale })
}

private val FRAME_GROUND = Color.rgb(0x0C, 0x12, 0x17)
