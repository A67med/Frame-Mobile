/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.MusicAppearanceMode
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.theme.CustomThemeDefinition
import app.gyrolet.mpvrx.ui.theme.DarkMode
import app.gyrolet.mpvrx.ui.theme.resolveAppColorScheme
import org.koin.compose.koinInject

/**
 * Applies the Music-specific Light / Dark / Follow Frame appearance override while preserving
 * Frame's active theme preset, Material You dynamic colors, and typography.
 */
@Composable
fun MusicAppearanceTheme(content: @Composable () -> Unit) {
  val audioPrefs = koinInject<AudioPreferences>()
  val appearancePrefs = koinInject<AppearancePreferences>()
  val musicMode by audioPrefs.musicAppearanceMode.collectAsState()
  if (musicMode == MusicAppearanceMode.FollowFrame) {
    content()
    return
  }
  val context = LocalContext.current
  val configuration = LocalConfiguration.current
  val appTheme by appearancePrefs.appTheme.collectAsState()
  val amoledMode by appearancePrefs.amoledMode.collectAsState()
  val customTheme by appearancePrefs.customTheme.collectAsState()
  val selectedCustomThemeName by appearancePrefs.selectedCustomThemeName.collectAsState()
  val darkMode by appearancePrefs.darkMode.collectAsState()
  val isSystemDark = isSystemInDarkTheme()
  val frameDark = darkMode == DarkMode.Dark || (darkMode == DarkMode.System && isSystemDark)
  val wantDark = musicMode == MusicAppearanceMode.Dark
  if (wantDark == frameDark) {
    content()
    return
  }
  val customDef =
    remember(customTheme, selectedCustomThemeName) {
      CustomThemeDefinition.parseCollection(customTheme).firstOrNull { it.name == selectedCustomThemeName }
    }
  val scheme =
    remember(context, configuration, appTheme, customDef, wantDark, amoledMode) {
      resolveAppColorScheme(
        context = context,
        appTheme = appTheme,
        customTheme = customDef,
        useDarkTheme = wantDark,
        amoledMode = wantDark && amoledMode,
      )
    }
  MaterialTheme(
    colorScheme = scheme,
    typography = MaterialTheme.typography,
    shapes = MaterialTheme.shapes,
    content = content,
  )
}
