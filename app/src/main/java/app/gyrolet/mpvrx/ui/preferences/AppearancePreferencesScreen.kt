/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.preferences

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.ControlsAnimationStyle
import app.gyrolet.mpvrx.ui.player.NavigationAnimStyle
import app.gyrolet.mpvrx.ui.player.VideoOpenAnimation
import app.gyrolet.mpvrx.ui.preferences.components.PreferenceAction
import app.gyrolet.mpvrx.ui.preferences.components.RestartRequiredDialog
import app.gyrolet.mpvrx.ui.theme.CustomThemeDefinition
import app.gyrolet.mpvrx.ui.theme.WALLPAPER_DERIVED_THEME_NAME
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import app.gyrolet.mpvrx.ui.preferences.components.AppListPreference as ListPreference
import app.gyrolet.mpvrx.ui.preferences.components.AppPreference as Preference
import app.gyrolet.mpvrx.ui.preferences.components.AppSliderPreference as SliderPreference

@Serializable
object AppearancePreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val preferences = koinInject<AppearancePreferences>()
    val playerPreferences = koinInject<PlayerPreferences>()
    val backstack = LocalBackStack.current

    val darkMode by preferences.darkMode.collectAsState()
    val appTheme by preferences.appTheme.collectAsState()
    val customTheme by preferences.customTheme.collectAsState()
    val selectedCustomThemeName by preferences.selectedCustomThemeName.collectAsState()
    val customWallpaperUri by preferences.customWallpaperUri.collectAsState()
    var pendingAppUiScale by remember { mutableStateOf<Float?>(null) }
    var isThemeSectionExpanded by rememberSaveable { mutableStateOf(true) }
    val searchTarget by SettingsSearchNavigation.target.collectAsState()
    LaunchedEffect(searchTarget) {
      if (searchTarget?.screen == AppearancePreferencesScreen) isThemeSectionExpanded = true
    }
    var isAppFontSheetOpen by rememberSaveable { mutableStateOf(false) }
    val backgroundType by preferences.backgroundType.collectAsState()
    val customThemes = remember(customTheme) { CustomThemeDefinition.parseCollection(customTheme) }
    val selectedCustomTheme = customThemes.firstOrNull { it.name == selectedCustomThemeName }
    // The wallpaper-derived theme is managed from the wallpaper editor, so it's hidden from the picker.
    val selectedThemeLabel =
      if (selectedCustomTheme?.name == WALLPAPER_DERIVED_THEME_NAME) {
        stringResource(R.string.pref_appearance_custom_wallpaper_title)
      } else {
        selectedCustomTheme?.name ?: stringResource(appTheme.titleRes)
      }

    pendingAppUiScale?.let { scale ->
      RestartRequiredDialog(
        title = stringResource(R.string.pref_appearance_ui_scale_restart_title),
        message =
          stringResource(
            R.string.pref_appearance_ui_scale_restart_message,
            (scale * 100).roundToInt(),
          ),
        confirmLabel = stringResource(R.string.pref_appearance_ui_scale_restart_now),
        onDismiss = { pendingAppUiScale = null },
        onConfirm = {
          pendingAppUiScale = null
          preferences.appUiScale.set(scale)
          (context as? Activity)?.recreate()
        },
      )
    }

    if (isAppFontSheetOpen) {
      GoogleFontsSheet(
        preferences = preferences,
        onDismiss = { isAppFontSheetOpen = false },
      )
    }

    Scaffold(
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_appearance_title),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (settingsListState, settingsHighlight) =
          rememberSettingsSearchList(AppearancePreferencesScreen, MaterialTheme.colorScheme.primary)
        LazyColumn(
          state = settingsListState,
          contentPadding = settingsContentPadding(),
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding)
              .then(settingsHighlight),
        ) {
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.First,
              title = stringResource(id = R.string.pref_appearance_category_theme),
              modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_title),
            )
          }

          item {
            // Leave previews off a painted panel; only the actual preference controls
            // belong to the per-item connected background group.
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .settingsSearchTarget(R.string.pref_appearance_category_theme)
                    .clickable { isThemeSectionExpanded = !isThemeSectionExpanded }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = stringResource(id = R.string.pref_appearance_category_theme),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${stringResource(darkMode.titleRes)} · $selectedThemeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                  )
                }
                Icon(
                  imageVector =
                    if (isThemeSectionExpanded) {
                      Icons.RoundedFilled.ExpandLess
                    } else {
                      Icons.RoundedFilled.ExpandMore
                    },
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              AnimatedVisibility(visible = isThemeSectionExpanded) {
                Column {
                  PreferenceDivider()

                  WallpaperPreferenceCard(
                    modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_custom_wallpaper_title),
                    wallpaperUri = customWallpaperUri,
                    onClick = { backstack.navigateTo(WallpaperEditorScreen()) },
                  )

                  PreferenceCard {
                    ExpressivePreferenceItem {
                      Preference(
                        title = { Text(stringResource(R.string.bg_pref_title)) },
                        summary = {
                          Text(
                            stringResource(backgroundType.labelRes),
                            color = MaterialTheme.colorScheme.outline,
                          )
                        },
                        modifier = Modifier.settingsSearchTarget(R.string.bg_pref_title),
                        onClick = { backstack.navigateTo(BackgroundAnimationPreferencesScreen) },
                      )
                    }

                    PreferenceDivider()

                    val useSystemFont by preferences.useSystemFont.collectAsState()
                    val googleFontFamily by preferences.googleFontFamily.collectAsState()
                    val activeFontName =
                      when {
                        useSystemFont -> stringResource(R.string.pref_appearance_system_font_title)
                        googleFontFamily.isNotBlank() -> googleFontFamily
                        else -> stringResource(R.string.app_font_google_sans_flex)
                      }
                    ExpressivePreferenceItem {
                      Preference(
                        modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_app_font_title),
                        title = { Text(stringResource(R.string.pref_appearance_app_font_title)) },
                        summary = {
                          Text(
                            text = stringResource(R.string.pref_appearance_app_font_summary, activeFontName),
                            color = MaterialTheme.colorScheme.outline,
                          )
                        },
                        onClick = { isAppFontSheetOpen = true },
                        action = PreferenceAction.Dialog,
                      )
                    }

                    PreferenceDivider()

                    val appUiScale by preferences.appUiScale.collectAsState()
                    ExpressivePreferenceItem {
                      SliderPreference(
                        modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_ui_scale_title),
                        value = pendingAppUiScale ?: appUiScale,
                        onValueChange = { pendingAppUiScale = it },
                        title = {
                          Text(stringResource(R.string.pref_appearance_ui_scale_title))
                        },
                        valueRange = 0.5f..1.5f,
                        valueSteps = 19,
                        summary = {
                          Text(
                            stringResource(
                              R.string.pref_appearance_ui_scale_summary,
                              ((pendingAppUiScale ?: appUiScale) * 100).roundToInt(),
                            ),
                            color = MaterialTheme.colorScheme.outline,
                          )
                        },
                        onSliderValueChange = { pendingAppUiScale = it },
                        sliderValue = pendingAppUiScale ?: appUiScale,
                      )
                    }
                  }
                }
              }
            }
          }

          // ── Animations ────────────────────────────────────────
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Last,
              title = stringResource(R.string.pref_section_animations),
            )
          }

          item {
            ExpressivePreferenceGroup {
              val controlsAnimStyle by playerPreferences.controlsAnimStyle.collectAsState()
              ExpressivePreferenceTile(index = 0, itemCount = 4) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_controls_style_title),
                  value = controlsAnimStyle,
                  onValueChange = playerPreferences.controlsAnimStyle::set,
                  values = ControlsAnimationStyle.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_anim_controls_style_title)) },
                  summary = {
                    Text(
                      controlsAnimStyle.displayName,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }

              val videoOpenAnim by playerPreferences.videoOpenAnimation.collectAsState()
              ExpressivePreferenceTile(index = 1, itemCount = 4) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_video_open_title),
                  value = videoOpenAnim,
                  onValueChange = playerPreferences.videoOpenAnimation::set,
                  values = VideoOpenAnimation.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_anim_video_open_title)) },
                  summary = {
                    Text(
                      videoOpenAnim.displayName,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }

              val appNavStyle by playerPreferences.appNavStyle.collectAsState()
              ExpressivePreferenceTile(index = 2, itemCount = 4) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_screen_nav_style_title),
                  value = appNavStyle,
                  onValueChange = playerPreferences.appNavStyle::set,
                  values = NavigationAnimStyle.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_anim_screen_nav_style_title)) },
                  summary = {
                    Text(
                      appNavStyle.displayName,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }

              val animSpeed by playerPreferences.animationSpeed.collectAsState()
              ExpressivePreferenceTile(index = 3, itemCount = 4) {
                SliderPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_speed_title),
                  value = animSpeed,
                  onValueChange = { playerPreferences.animationSpeed.set(it) },
                  title = { Text(stringResource(R.string.pref_anim_speed_title)) },
                  valueRange = 0.25f..2.5f,
                  summary = {
                    val label =
                      when {
                        animSpeed < 0.6f ->
                          stringResource(
                            R.string.pref_anim_speed_very_fast,
                            animSpeed,
                          )
                        animSpeed < 0.9f -> stringResource(R.string.pref_anim_speed_fast, animSpeed)
                        animSpeed < 1.1f -> stringResource(R.string.pref_anim_speed_normal, animSpeed)
                        animSpeed < 1.6f -> stringResource(R.string.pref_anim_speed_slow, animSpeed)
                        else -> stringResource(R.string.pref_anim_speed_very_slow, animSpeed)
                      }
                    Text(label, color = MaterialTheme.colorScheme.outline)
                  },
                  onSliderValueChange = { playerPreferences.animationSpeed.set(it) },
                  sliderValue = animSpeed,
                )
              }
            }
          }
        }
      }
    }
  }
}
