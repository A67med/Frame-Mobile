/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import app.gyrolet.mpvrx.preferences.preference.PreferenceStore

/**
 * Persistent Frame-specific preferences (profiles, metadata credentials, OpenSubtitles credentials,
 * Theme Studio layout tokens, and smart-library scan behavior).
 *
 * No API keys or personal secrets are hardcoded; all credentials remain user-configured and local.
 */
class FramePreferences(
  preferenceStore: PreferenceStore,
) {
  // Active local profile
  val activeProfileId = preferenceStore.getLong("frame_active_profile_id", 1L)

  // Metadata service (TMDB v3 API key or v4 Read Access Bearer Token)
  val tmdbApiKey = preferenceStore.getString("frame_tmdb_api_key", "")
  val tmdbLanguage = preferenceStore.getString("frame_tmdb_language", "en-US")

  // OpenSubtitles REST API v1 authentication (optional user-configured credentials)
  val openSubtitlesApiKey = preferenceStore.getString("frame_opensubtitles_api_key", "")
  val openSubtitlesUsername = preferenceStore.getString("frame_opensubtitles_username", "")
  val openSubtitlesPassword = preferenceStore.getString("frame_opensubtitles_password", "")
  val openSubtitlesToken = preferenceStore.getString("frame_opensubtitles_jwt", "")
  val openSubtitlesBaseUrl = preferenceStore.getString("frame_opensubtitles_base_url", "https://api.opensubtitles.com/api/v1")
  val enableOpenSubtitlesV3Fallback = preferenceStore.getBoolean("frame_opensubtitles_v3_fallback", true)

  // Smart library preferences
  val autoScanOnLaunch = preferenceStore.getBoolean("frame_library_auto_scan", true)
  val autoMatchWithTmdb = preferenceStore.getBoolean("frame_library_auto_match_tmdb", true)

  // Frame Theme Studio tokens (bounded mobile-native extensions over mpvRx AppearancePreferences)
  val cornerRadiusDp = preferenceStore.getInt("frame_theme_corner_radius_dp", 12)
  val spacingScale = preferenceStore.getFloat("frame_theme_spacing_scale", 1.0f)
  val headingScale = preferenceStore.getFloat("frame_theme_heading_scale", 1.0f)
  val surfaceStyle = preferenceStore.getString("frame_theme_surface_style", "solid")
  val backgroundDim = preferenceStore.getFloat("frame_theme_bg_dim", 0.35f)
  val activeFrameThemeId = preferenceStore.getString("frame_theme_active_id", "frame")

  // Privacy & network
  val offlineModeOnly = preferenceStore.getBoolean("frame_offline_mode", false)
}
