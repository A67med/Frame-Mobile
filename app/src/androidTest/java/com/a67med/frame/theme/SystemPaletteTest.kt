// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.theme

import android.content.Context
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.AndroidPreferenceStore
import app.gyrolet.mpvrx.ui.player.controls.components.playerButtonColorScheme
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.MpvrxTheme
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.core.context.GlobalContext

@SdkSuppress(minSdkVersion = 31)
class SystemPaletteTest {
  // Ask Android's overlay manager independently of Frame's resource context.
  private fun systemAccent(shade: Int): Int {
    val command = "cmd overlay lookup android android:color/system_accent1_$shade"
    val fd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().use { Color.parseColor(it.readText().trim()) }
  }

  @Test fun builtInPresetSelectionSurvivesRestartAndRetiredNamesFallBackToDefault() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val name = "frame-preset-test"
    val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    val store = AndroidPreferenceStore(context, prefs)
    try {
      // Fresh install defaults to the branded Frame theme.
      assertEquals(AppTheme.FrameBrand, AppearancePreferences(store, context).appTheme.get())

      val presets = AppTheme.entries.filterNot { it.isDynamic }
      assertEquals(listOf("Frame", "Frame Black"), presets.map { context.getString(it.titleRes) })

      // Existing persisted Frame Black ("Frame") selection is preserved across upgrade/restart.
      prefs.edit().putString("app_theme", AppTheme.Frame.name).commit()
      assertEquals(AppTheme.Frame, AppearancePreferences(AndroidPreferenceStore(context, prefs), context).appTheme.get())

      for (obsolete in listOf("CinemaLaLaLand", "ClassicDracula", "ArcticBloom", "VerdantAtelier", "Dune", "unknown")) {
        prefs.edit().putString("app_theme", obsolete).putInt("frame_theme_corner_radius_dp", 19).commit()
        assertEquals(AppTheme.FrameBrand, AppearancePreferences(store, context).appTheme.get())
        assertEquals(AppTheme.FrameBrand.name, prefs.getString("app_theme", null))
        assertEquals(19, prefs.getInt("frame_theme_corner_radius_dp", 0))
      }
      for (preset in AppTheme.entries) {
        AppearancePreferences(store, context).appTheme.set(preset)
        assertEquals(preset, AppearancePreferences(AndroidPreferenceStore(context, prefs), context).appTheme.get())
      }
    } finally {
      prefs.edit().clear().commit()
      context.deleteSharedPreferences(name)
    }
  }

  @Test fun clearingALegacyThemeSurvivesReopeningPreferences() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val name = "palette-migration-test-" + System.nanoTime()
    val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    val store = AndroidPreferenceStore(context, prefs)
    try {
      val legacy = AppTheme.Frame.toCustomTheme("Legacy")
      store.getString("custom_theme", "").set(legacy.serialize())
      store.getString("selected_custom_theme_name", "").set(legacy.name)
      val migrated = AppearancePreferences(store, context)
      assertEquals("", migrated.selectedCustomThemeName.get())
      migrated.appTheme.set(AppTheme.Dynamic)
      assertEquals("", AppearancePreferences(store, context).selectedCustomThemeName.get())
    } finally {
      // Drain outstanding apply() writes before removing the isolated preference file.
      prefs.edit().clear().commit()
      context.deleteSharedPreferences(name)
    }
  }

  @Test fun appAndPlayerUseTheActiveSystemAccents() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val darkSystemAccent = systemAccent(200)
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      val prefs = GlobalContext.get().get<AppearancePreferences>()
      val previousTheme = prefs.appTheme.get()
      val previousCustom = prefs.selectedCustomThemeName.get()
      val actual = AtomicReference<List<Int>>()
      try {
        prefs.selectedCustomThemeName.set("")
        scenario.onActivity { activity ->
          val probe = ComposeView(activity).apply {
            setContent {
              MpvrxTheme(loadDownloadedFonts = false, hostToasts = false) {
                val app = MaterialTheme.colorScheme
                val player = playerButtonColorScheme(forceDark = false)
                val darkPlayer = playerButtonColorScheme(forceDark = true)
                SideEffect {
                  actual.set(listOf(app.primary.toArgb(), player.primary.toArgb(), darkPlayer.primary.toArgb(), app.surface.toArgb()))
                }
              }
            }
          }
          activity.addContentView(probe, ViewGroup.LayoutParams(1, 1))
        }

        // 1. Frame (branded default): warm amber accent on deep cinema slate background.
        // 2. Frame Black: pure white accent on AMOLED black background.
        // 3. Material You: system dynamic dark accent (contrast-ensured) on AMOLED black background.
        val cases =
          listOf(
            Triple(AppTheme.FrameBrand, FrameBrandTokens.Accent.toArgb(), FrameBrandTokens.Background.toArgb()),
            Triple(AppTheme.Frame, FrameBlackTokens.TextPrimary.toArgb(), Color.BLACK),
            Triple(AppTheme.Dynamic, resolveFrameColors(context, AppTheme.Dynamic).accent.toArgb(), Color.BLACK),
          )

        for ((theme, expectedAccent, expectedSurface) in cases) {
          prefs.appTheme.set(theme)
          val expected = listOf(expectedAccent, expectedAccent, expectedAccent, expectedSurface)
          val deadline = SystemClock.elapsedRealtime() + 6000
          do {
            if (actual.get() == expected) break
            SystemClock.sleep(25)
          } while (SystemClock.elapsedRealtime() < deadline)
          assertEquals("Resolved palette for $theme", expected, actual.get())
        }

        // Verify Material You accent and navigation active capsule meet contrast >= 4.5:1 and stand out from the island surface.
        val resolvedDynamicColors = resolveFrameColors(context, AppTheme.Dynamic)
        val resolvedDynamic = resolvedDynamicColors.accent.toArgb()
        val panelArgb = FrameBlackTokens.SurfacePanel.toArgb()
        assertTrue(
          "Dynamic accent must meet 4.5:1 contrast against SurfacePanel",
          ColorUtils.calculateContrast(resolvedDynamic, panelArgb) >= 4.5,
        )
        assertTrue(
          "Dynamic active capsule must differ from island surfaceSecondary",
          resolvedDynamicColors.navActiveCapsule != resolvedDynamicColors.surfaceSecondary,
        )
        assertTrue(
          "Dynamic active icon must meet 4.5:1 contrast against navActiveCapsule",
          ColorUtils.calculateContrast(
            resolvedDynamicColors.iconActive.toArgb(),
            resolvedDynamicColors.navActiveCapsule.toArgb(),
          ) >= 4.5,
        )
        if (ColorUtils.calculateContrast(darkSystemAccent, panelArgb) >= 4.5) {
          assertEquals("Material You uses system_accent1_200 directly when contrast is sufficient", darkSystemAccent, resolvedDynamic)
        }
      } finally {
        prefs.appTheme.set(previousTheme)
        prefs.selectedCustomThemeName.set(previousCustom)
      }
    }
  }
}
