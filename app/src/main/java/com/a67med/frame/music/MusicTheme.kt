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
  // Frame uses a single unified resolved theme (Frame Black or Material You) across the main app,
  // music library, full music player, mini-player, video player, settings, and widgets.
  content()
}
