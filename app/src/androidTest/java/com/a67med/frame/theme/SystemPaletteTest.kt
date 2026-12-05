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
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.AndroidPreferenceStore
import app.gyrolet.mpvrx.ui.player.controls.components.playerButtonColorScheme
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.DarkMode
import app.gyrolet.mpvrx.ui.theme.MpvrxTheme
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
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
      val presets = AppTheme.entries.filterNot { it.isDynamic }
      assertEquals(listOf("Default", "La La Land", "Dracula", "Arctic Bloom", "Verdant Atelier"),
        presets.map { context.getString(it.titleRes) })
      for (obsolete in listOf("Dune", "LaLaLand", "Dracula", "Lavender", "Zodiac", "unknown")) {
        prefs.edit().putString("app_theme", obsolete).putInt("frame_theme_corner_radius_dp", 19).commit()
        assertEquals(AppTheme.Frame, AppearancePreferences(store, context).appTheme.get())
        assertEquals("Frame", prefs.getString("app_theme", null))
        assertEquals(19, prefs.getInt("frame_theme_corner_radius_dp", 0))
      }
      for (preset in presets) {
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
      val legacy = AppTheme.VerdantAtelier.toCustomTheme("Legacy")
      store.getString("custom_theme", "").set(legacy.serialize())
      val migrated = AppearancePreferences(store, context)
      assertEquals(legacy.name, migrated.selectedCustomThemeName.get())
      migrated.selectedCustomThemeName.set("")
      migrated.appTheme.set(AppTheme.Dynamic)
      assertEquals("", AppearancePreferences(store, context).selectedCustomThemeName.get())
    } finally {
      // Drain outstanding apply() writes before removing the isolated preference file.
      prefs.edit().clear().commit()
      context.deleteSharedPreferences(name)
    }
  }

  @Test fun appAndPlayerUseTheActiveSystemAccents() {
    val darkAccent = systemAccent(200)
    val lightAccent = systemAccent(600)
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      val prefs = GlobalContext.get().get<AppearancePreferences>()
      val previousTheme = prefs.appTheme.get()
      val previousCustom = prefs.selectedCustomThemeName.get()
      val previousMode = prefs.darkMode.get()
      val previousAmoled = prefs.amoledMode.get()
      val actual = AtomicReference<List<Int>>()
      try {
        prefs.selectedCustomThemeName.set("")
        prefs.appTheme.set(AppTheme.Dynamic)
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
        for ((mode, amoled) in listOf(DarkMode.Light to false, DarkMode.Dark to false, DarkMode.Dark to true)) {
          prefs.darkMode.set(mode)
          prefs.amoledMode.set(amoled)
          val accent = if (mode == DarkMode.Light) lightAccent else darkAccent
          val expected = listOf(accent, accent, darkAccent)
          val deadline = SystemClock.elapsedRealtime() + 6000
          do {
            val colors = actual.get()
            if (colors?.take(3) == expected && (!amoled || colors.last() == Color.BLACK)) break
            SystemClock.sleep(25)
          } while (SystemClock.elapsedRealtime() < deadline)
          assertEquals("System accents in $mode, AMOLED=$amoled", expected, actual.get()?.take(3))
          if (amoled) assertEquals(Color.BLACK, actual.get().last())
        }
      } finally {
        prefs.appTheme.set(previousTheme)
        prefs.selectedCustomThemeName.set(previousCustom)
        prefs.darkMode.set(previousMode)
        prefs.amoledMode.set(previousAmoled)
      }
    }
  }
}
