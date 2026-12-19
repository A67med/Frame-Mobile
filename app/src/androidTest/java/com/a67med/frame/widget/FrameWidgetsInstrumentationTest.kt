/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Instrumentation tests verifying all 6 Frame Mobile Android home-screen widgets
 * expose valid dimensions, resize bounds, visual previews, and inflatable layouts.
 */

package com.a67med.frame.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.player.MediaPlayerPillWidget
import app.gyrolet.mpvrx.ui.player.MediaPlayerWidget
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameWidgetsInstrumentationTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  @Test
  fun allSixWidgetsExposeValidPreviewsAndNormalizedBounds() {
    val manager = AppWidgetManager.getInstance(context)
    val providers =
      listOf(
        ComponentName(context, ContinueWatchingWidget::class.java),
        ComponentName(context, ContinueWatchingCollectionWidget::class.java),
        ComponentName(context, NextEpisodeWidget::class.java),
        ComponentName(context, SurpriseMeWidget::class.java),
        ComponentName(context, MediaPlayerWidget::class.java),
        ComponentName(context, MediaPlayerPillWidget::class.java),
      )

    val installed = manager.getInstalledProvidersForPackage(context.packageName, null)
    for (component in providers) {
      val info = installed.firstOrNull { it.provider == component }
      assertNotNull("Missing AppWidgetProviderInfo for $component", info)
      val nonNullInfo = requireNotNull(info)
      assertTrue("Missing previewImage for $component", nonNullInfo.previewImage != 0)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        assertTrue("Missing previewLayout for $component", nonNullInfo.previewLayout != 0)
      }
      assertTrue("Invalid initialLayout for $component", nonNullInfo.initialLayout != 0)
    }

    // Verify Continue Watching defaults to compact 1-row height so it doesn't tower over sibling widgets.
    val cwInfo = requireNotNull(installed.firstOrNull { it.provider.className == ContinueWatchingWidget::class.java.name })
    val density = context.resources.displayMetrics.density
    val minHeightDp = cwInfo.minHeight / density
    assertTrue("Continue Watching minHeightDp ($minHeightDp) should fit 1 row (<= 60dp)", minHeightDp <= 60f)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      assertTrue("Continue Watching targetCellHeight should be 1 row", cwInfo.targetCellHeight == 1)
    }
  }

  @Test
  fun allWidgetAndPreviewLayoutsInflateCleanly() {
    val inflater = LayoutInflater.from(context)
    val parent = FrameLayout(context)
    val layouts =
      listOf(
        R.layout.frame_widget_continue_watching_compact,
        R.layout.frame_widget_continue_watching,
        R.layout.frame_widget_continue_watching_preview,
        R.layout.frame_widget_collection,
        R.layout.frame_widget_collection_preview,
        R.layout.frame_widget_next_episode,
        R.layout.frame_widget_next_episode_preview,
        R.layout.frame_widget_surprise_me,
        R.layout.frame_widget_surprise_me_preview,
        R.layout.media_player_widget,
        R.layout.media_player_widget_wide,
        R.layout.media_player_widget_preview,
        R.layout.media_player_pill_widget,
        R.layout.media_player_pill_widget_preview,
      )
    for (layoutRes in layouts) {
      val view = inflater.inflate(layoutRes, parent, false)
      assertNotNull("Layout $layoutRes failed to inflate", view)
    }
  }
}
