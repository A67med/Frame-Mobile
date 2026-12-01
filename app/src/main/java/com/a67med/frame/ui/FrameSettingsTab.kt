/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.preferences.AboutScreen
import app.gyrolet.mpvrx.ui.preferences.AdvancedPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.DecoderPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.GesturePreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerControlsPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.SubtitlesPreferencesScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.RadarCacheDao
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FrameSettingsTab(
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val framePrefs = koinInject<FramePreferences>()
  val subPrefs = koinInject<SubtitlesPreferences>()
  val radarCacheDao = koinInject<RadarCacheDao>()

  val offlineOnly by framePrefs.offlineModeOnly.collectAsState()
  val autoScan by framePrefs.autoScanOnLaunch.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val osApiKey by framePrefs.openSubtitlesApiKey.collectAsState()
  val osV3Fallback by framePrefs.enableOpenSubtitlesV3Fallback.collectAsState()


  var showTmdbDialog by remember { mutableStateOf(false) }
  var showOpenSubtitlesDialog by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "Settings",
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (!statusToast.isNullOrBlank()) {
        item {
          Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
              statusToast!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
          }
        }
      }

      // 2. Appearance & Theme Studio
      item {
        SettingsSection(title = "Appearance & Theme Studio") {
          SettingsAction(
            icon = Icons.RoundedFilled.Palette,
            title = "Frame Theme Studio",
            subtitle = "Cinematic presets, AMOLED, Material You, and custom colors",
            onClick = { backStack.navigateTo(FrameThemeStudioScreen) },
          )
        }
      }

      // 3. Metadata & Subtitle Services
      item {
        SettingsSection(title = "Metadata & Subtitle Services") {
          SettingsAction(
            icon = Icons.RoundedFilled.Movie,
            title = "TMDB Metadata Service",
            subtitle = if (tmdbKey.isNotBlank()) "Configured · Powers library matching, Radar" else "Not configured · Tap to add your free TMDB key",
            onClick = { showTmdbDialog = true },
          )
          SettingsAction(
            icon = Icons.RoundedFilled.Subtitles,
            title = "OpenSubtitles & Online Subtitles",
            subtitle =
              if (osApiKey.isNotBlank()) {
                "OpenSubtitles REST API v1 configured · Combined with Wyzie & SubHub"
              } else {
                "Tap to add OpenSubtitles API key & optional account login"
              },
            onClick = { showOpenSubtitlesDialog = true },
          )
          SettingsAction(
            icon = Icons.RoundedFilled.Subtitles,
            title = "Subtitle Appearance, Dual Subs & Sync",
            subtitle = "Fonts, size, colors, position, Arabic/language defaults, and delay",
            onClick = { backStack.navigateTo(SubtitlesPreferencesScreen) },
          )
        }
      }

      // 4. Playback & Controls (Preserved mpvRx Player Settings)
      item {
        SettingsSection(title = "Playback & Player Engine") {
          SettingsAction(
            icon = Icons.RoundedFilled.Slideshow,
            title = "Player & Playback Behavior",
            subtitle = "Resume, PiP, chapters, background video playback, speed & orientation",
            onClick = { backStack.navigateTo(PlayerPreferencesScreen) },
          )
          SettingsAction(
            icon = Icons.RoundedFilled.DeveloperBoard,
            title = "Video Decoder, HDR & Shaders",
            subtitle = "Hardware/software decoding, Vulkan/OpenGL, tone mapping, Anime4K & thermals",
            onClick = { backStack.navigateTo(DecoderPreferencesScreen) },
          )
          SettingsAction(
            icon = Icons.RoundedFilled.Gesture,
            title = "Gestures & Player Controls",
            subtitle = "Double-tap seek, brightness/volume swipes, and customizable HUD layout",
            onClick = { backStack.navigateTo(GesturePreferencesScreen) },
          )
          SettingsAction(
            icon = Icons.RoundedFilled.GridView,
            title = "Customize Player Buttons",
            subtitle = "Arrange portrait and landscape player control bars",
            onClick = { backStack.navigateTo(PlayerControlsPreferencesScreen) },
          )
          SettingsAction(
            icon = Icons.RoundedFilled.Language,
            title = "Advanced Settings",
            subtitle = "Backup, restore and mpv configuration",
            onClick = { backStack.navigateTo(AdvancedPreferencesScreen) },
          )
        }
      }

      // 5. Privacy, Library & Cache Management
      item {
        SettingsSection(title = "Library & Storage") {
          SettingsAction(
            icon = Icons.RoundedFilled.FolderOpen,
            title = "Source and excluded folders",
            subtitle = "Choose where Frame looks for videos",
            onClick = { backStack.navigateTo(FrameSourceFoldersScreen) },
          )
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(Modifier.weight(1f)) {
              Text("Auto-scan folders on launch", style = MaterialTheme.typography.titleSmall)
              Text("Incrementally check selected folders for added or removed videos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = autoScan, onCheckedChange = { framePrefs.autoScanOnLaunch.set(it) })
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(Modifier.weight(1f)) {
              Text("Offline Mode Only", style = MaterialTheme.typography.titleSmall)
              Text("Block all online TMDB/subtitle/artwork requests and use cached data only", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = offlineOnly, onCheckedChange = { framePrefs.offlineModeOnly.set(it) })
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                scope.launch {
                  FrameImageCache.clearCache(context)
                  radarCacheDao.clearAll()
                  statusToast = "Cleared image and offline Radar caches"
                }
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("Clear Caches")
            }
            OutlinedButton(
              onClick = { backStack.navigateTo(AdvancedPreferencesScreen) },
              modifier = Modifier.weight(1f),
            ) {
              Text("Backup / Restore")
            }
          }
        }
      }

      // 6. About & Updates
      item {
        SettingsSection(title = "About & Updates") {
          SettingsAction(
            icon = Icons.RoundedFilled.Info,
            title = "About Frame",
            subtitle = "Version v0.1.0 · AGPL-3.0 licensing, upstream mpvRx attribution & updates",
            onClick = { backStack.navigateTo(AboutScreen) },
          )
        }
      }
    }
  }

  if (showTmdbDialog) {
    var keyDraft by remember { mutableStateOf(tmdbKey) }
    AlertDialog(
      onDismissRequest = { showTmdbDialog = false },
      title = { Text("TMDB Metadata Service") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Paste your free TMDB v3 API key or v4 Read Access Token. Stored locally on your device only.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            label = { Text("TMDB API Key / Bearer Token") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(onClick = {
          framePrefs.tmdbApiKey.set(keyDraft.trim())
          statusToast = if (keyDraft.isBlank()) "Cleared TMDB key" else "Saved TMDB credentials"
          showTmdbDialog = false
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showTmdbDialog = false }) { Text("Cancel") } },
    )
  }

  if (showOpenSubtitlesDialog) {
    var apiKeyDraft by remember { mutableStateOf(framePrefs.openSubtitlesApiKey.get()) }
    var userDraft by remember { mutableStateOf(framePrefs.openSubtitlesUsername.get()) }
    var passDraft by remember { mutableStateOf(framePrefs.openSubtitlesPassword.get()) }
    var langsDraft by remember { mutableStateOf(subPrefs.subtitleSearchLanguages.get().joinToString(",")) }
    var v3Draft by remember { mutableStateOf(osV3Fallback) }

    AlertDialog(
      onDismissRequest = { showOpenSubtitlesDialog = false },
      title = { Text("OpenSubtitles Provider") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Configure your OpenSubtitles.com REST API v1 key (and optional account login for higher daily download quota). Credentials stay local.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = apiKeyDraft,
            onValueChange = { apiKeyDraft = it },
            label = { Text("OpenSubtitles API Key") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = userDraft,
            onValueChange = { userDraft = it },
            label = { Text("Username (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = passDraft,
            onValueChange = { passDraft = it },
            label = { Text("Password (optional)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = langsDraft,
            onValueChange = { langsDraft = it },
            label = { Text("Preferred languages (e.g. ar,en)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Enable public V3 IMDb fallback", style = MaterialTheme.typography.bodySmall)
            Switch(checked = v3Draft, onCheckedChange = { v3Draft = it })
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          framePrefs.openSubtitlesApiKey.set(apiKeyDraft.trim())
          framePrefs.openSubtitlesUsername.set(userDraft.trim())
          framePrefs.openSubtitlesPassword.set(passDraft)
          framePrefs.openSubtitlesToken.set("") // Refresh JWT on next request
          framePrefs.enableOpenSubtitlesV3Fallback.set(v3Draft)
          val langs = langsDraft.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().ifEmpty { setOf("ar", "en") }
          subPrefs.subtitleSearchLanguages.set(langs)
          statusToast = "Saved OpenSubtitles settings"
          showOpenSubtitlesDialog = false
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showOpenSubtitlesDialog = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun SettingsSection(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 4.dp),
    )
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column { content() }
    }
  }
}

@Composable
private fun SettingsAction(
  icon: AppIcon,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      modifier = Modifier.size(38.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
  }
}

