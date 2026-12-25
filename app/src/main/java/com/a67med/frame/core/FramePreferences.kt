/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FrameNavIndicatorStyle
import com.a67med.frame.theme.NavigationStyle
import app.gyrolet.mpvrx.preferences.preference.PreferenceStore
import app.gyrolet.mpvrx.preferences.preference.getEnum

/**
 * Persistent Frame-specific preferences (metadata credentials, OpenSubtitles credentials,
 * Theme Studio layout tokens, and smart-library scan behavior).
 *
 * No API keys or personal secrets are hardcoded; all credentials remain user-configured and local.
 */
class FramePreferences(
  preferenceStore: PreferenceStore,
) {
  // Metadata service (TMDB v3 API key or v4 Read Access Bearer Token)
  val tmdbApiKey = preferenceStore.getString("frame_tmdb_api_key", "")
  val tmdbLanguage = preferenceStore.getString("frame_tmdb_language", "en-US")

  // OpenSubtitles REST API v1 authentication (optional user-configured credentials)
  val openSubtitlesApiKey = preferenceStore.getString("frame_opensubtitles_api_key", "")
  val openSubtitlesUsername = preferenceStore.getString("frame_opensubtitles_username", "")
  val openSubtitlesPassword = preferenceStore.getString("frame_opensubtitles_password", "")
  val openSubtitlesToken = preferenceStore.getString("frame_opensubtitles_jwt", "")
  val enableOpenSubtitlesV3Fallback = preferenceStore.getBoolean("frame_opensubtitles_v3_fallback", true)

  // Smart library preferences
  val excludedFolders = preferenceStore.getStringSet("frame_library_excluded_folders", emptySet())
  val autoScanOnLaunch = preferenceStore.getBoolean("frame_library_auto_scan", true)
  val autoMatchWithTmdb = preferenceStore.getBoolean("frame_library_auto_match_tmdb", true)

  /** When a scan of every folder last finished. Describes this device, so backups leave it out. */
  val libraryLastScanAt = preferenceStore.getLong("frame_library_last_scan_at", 0L)

  // Frame Design System & Navigation preferences
  val navBarStyle = preferenceStore.getEnum("frame_nav_bar_style", FrameNavBarStyle.STANDARD_BAR)
  val navIndicatorStyle = preferenceStore.getEnum("frame_nav_indicator_style", FrameNavIndicatorStyle.MOVING_CAPSULE)
  val scrollAwareNavigation = preferenceStore.getBoolean("frame_scroll_aware_navigation", false)
  val musicDynamicAlbumColors = preferenceStore.getBoolean("frame_music_dynamic_album_colors", false)

  // Legacy Theme Studio tokens retained only as safe read-only fallbacks during migration
  val cornerRadiusDp = preferenceStore.getInt("frame_theme_corner_radius_dp", 10)
  val spacingScale = preferenceStore.getFloat("frame_theme_spacing_scale", 1.0f)
  val headingScale = preferenceStore.getFloat("frame_theme_heading_scale", 1.0f)
  val surfaceStyle = preferenceStore.getString("frame_theme_surface_style", "solid")
  val backgroundDim = preferenceStore.getFloat("frame_theme_bg_dim", 0.35f)

  val navigation = preferenceStore.getObject("frame_navigation_island", NavigationStyle(), NavigationStyle::encode, NavigationStyle::decode)

  // Navigation destination visibility
  val showMusicTab = preferenceStore.getBoolean("frame_nav_show_music", true)
  val showRadarTab = preferenceStore.getBoolean("frame_nav_show_radar", true)

  // Home 2.0 personalization
  val homeSectionOrder = preferenceStore.getString("frame_home_section_order", "")
  val homeHiddenSections = preferenceStore.getStringSet("frame_home_hidden_sections", emptySet())
  val homeRecentHeroIds = preferenceStore.getString("frame_home_recent_hero_ids", "")

  /** Continue Watching items the user removed. Each returns by itself once it is played again. */
  val continueDismissed = preferenceStore.getStringSet("frame_continue_dismissed", emptySet())

  // Library presentation, filtering & sorting
  val libraryViewMode = preferenceStore.getString("frame_library_view_mode", "GRID")
  val librarySortCriterion = preferenceStore.getString("frame_library_sort_criterion", "ADDED_DATE")
  val librarySortAscending = preferenceStore.getBoolean("frame_library_sort_ascending", false)
  val libraryHideWatchedMovies = preferenceStore.getBoolean("frame_library_hide_watched_movies", false)
  val libraryQuickFilter = preferenceStore.getString("frame_library_quick_filter", "ALL")
  val libraryUnmatchedOnly = preferenceStore.getBoolean("frame_library_unmatched_only", false)

  /** The filters in use, as written by [com.a67med.frame.ui.LibraryFilters.encode]. */
  val libraryFilters = preferenceStore.getString("frame_library_filters", "")

  // Music
  /** The order of each section, as written by [com.a67med.frame.music.MusicSorts.encode]. */
  val musicSorts = preferenceStore.getString("frame_music_sorts", "")

  /** The filters of the Songs section, as written by [com.a67med.frame.music.SongRules.encode]. */
  val songRules = preferenceStore.getString("frame_music_song_rules", "")

  /** The smart playlists the user made, as written by [com.a67med.frame.music.SmartPlaylists.encode]. */
  val smartPlaylists = preferenceStore.getString("frame_music_smart_playlists", "")
  val hiddenSmartPlaylists = preferenceStore.getStringSet("frame_music_hidden_smart_playlists", emptySet())

  // Search
  /** The latest searches, newest first, one on each line. */
  val searchHistory = preferenceStore.getString("frame_search_history", "")
  val keepSearchHistory = preferenceStore.getBoolean("frame_search_keep_history", true)

  // Privacy & network
  val offlineModeOnly = preferenceStore.getBoolean("frame_offline_mode", false)
}
