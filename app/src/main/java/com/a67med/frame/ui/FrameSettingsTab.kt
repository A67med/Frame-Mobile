/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.text.format.Formatter
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.preferences.AboutScreen
import app.gyrolet.mpvrx.ui.preferences.AdvancedPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.AudioPreferencesScreen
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
  var artworkSize by remember { mutableStateOf<Long?>(null) }
  var radarSize by remember { mutableStateOf<Long?>(null) }
  var clearCache by remember { mutableStateOf(false) }

  suspend fun updateCacheSize() {
    artworkSize = withContext(Dispatchers.IO) { FrameImageCache.sizeBytes(context) }
    radarSize = radarCacheDao.sizeBytes()
  }
  LaunchedEffect(Unit) { updateCacheSize() }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(title = "Settings")
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding + 20.dp),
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

      item {
        SettingsSection("Appearance & themes") {
          SettingsAction(Icons.RoundedFilled.Palette, "Theme Studio", "Theme, colors, and layout", onClick = {
            backStack.navigateTo(FrameThemeStudioScreen)
          })
        }
      }

      item {
        SettingsSection("Library & storage") {
          SettingsAction(Icons.RoundedFilled.FolderOpen, "Source and excluded folders", "Manage where Frame looks for videos", onClick = {
            backStack.navigateTo(FrameSourceFoldersScreen)
          })
          SettingsSwitch("Automatically refresh library", "Check sources when you return to Frame", autoScan) {
            framePrefs.autoScanOnLaunch.set(it)
          }
        }
      }

      item {
        SettingsSection("Playback") {
          SettingsAction(Icons.RoundedFilled.Slideshow, "Player behavior", "Resume, next video, speed, and picture-in-picture", onClick = {
            backStack.navigateTo(PlayerPreferencesScreen)
          })
          SettingsAction(Icons.RoundedFilled.DeveloperBoard, "Video and decoding", "Hardware decoding, HDR, and shaders", onClick = {
            backStack.navigateTo(DecoderPreferencesScreen)
          })
          SettingsAction(Icons.RoundedFilled.VolumeUp, "Audio", "Track languages, output, and equalizer", onClick = {
            backStack.navigateTo(AudioPreferencesScreen)
          })
          SettingsAction(Icons.RoundedFilled.Gesture, "Gestures", "Seeking, volume, and brightness", onClick = {
            backStack.navigateTo(GesturePreferencesScreen)
          })
          SettingsAction(Icons.RoundedFilled.GridView, "Player controls", "Choose portrait and landscape buttons", onClick = {
            backStack.navigateTo(PlayerControlsPreferencesScreen)
          })
        }
      }

      item {
        SettingsSection("Subtitles") {
          SettingsAction(Icons.RoundedFilled.Subtitles, "Subtitle appearance and timing", "Font, language, position, and delay", onClick = {
            backStack.navigateTo(SubtitlesPreferencesScreen)
          })
          SettingsAction(
            Icons.RoundedFilled.Subtitles,
            "OpenSubtitles",
            if (osApiKey.isNotBlank()) "Connected" else "Add an API key or account",
            onClick = { showOpenSubtitlesDialog = true },
          )
        }
      }

      item {
        SettingsSection("Metadata services") {
          SettingsAction(
            Icons.RoundedFilled.Movie,
            "TMDB",
            if (tmdbKey.isNotBlank()) "Connected" else "Connect for metadata and Radar",
            onClick = { showTmdbDialog = true },
          )
          SettingsSwitch("Offline mode", "Use cached metadata and artwork", offlineOnly) {
            framePrefs.offlineModeOnly.set(it)
          }
        }
      }

      item {
        SettingsSection("Application & cache") {
          SettingsAction(
            Icons.RoundedFilled.Delete,
            "Cache management",
            artworkSize?.let { artwork ->
              "Artwork " + Formatter.formatShortFileSize(context, artwork) +
                " · Radar " + Formatter.formatShortFileSize(context, radarSize ?: 0)
            } ?: "Measuring cache…",
            onClick = { clearCache = true },
          )
          SettingsAction(Icons.RoundedFilled.Tune, "Advanced settings", "Backup, restore, and mpv configuration", onClick = {
            backStack.navigateTo(AdvancedPreferencesScreen)
          })
          SettingsAction(Icons.RoundedFilled.Info, "About Frame", "Version and licenses", onClick = {
            backStack.navigateTo(AboutScreen)
          })
        }
      }
    }
  }

  if (clearCache) {
    AlertDialog(
      onDismissRequest = { clearCache = false },
      title = { Text("Clear cache?") },
      text = { Text("Remove cached artwork and Radar data. Frame can fetch them again when online.") },
      dismissButton = { TextButton(onClick = { clearCache = false }) { Text("Cancel") } },
      confirmButton = {
        TextButton(onClick = {
          clearCache = false
          scope.launch {
            withContext(Dispatchers.IO) {
              FrameImageCache.clearCache(context)
              radarCacheDao.clearAll()
            }
            updateCacheSize()
            statusToast = "Cleared artwork and Radar caches"
          }
        }) { Text("Clear") }
      },
    )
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
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
  Column {
    Text(
      text = title,
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    content()
  }
}

@Composable
private fun SettingsAction(icon: AppIcon, title: String, subtitle: String, onClick: () -> Unit) {
  ListItem(
    modifier = Modifier.clickable(onClick = onClick),
    headlineContent = { Text(title) },
    supportingContent = { Text(subtitle) },
    leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    trailingContent = { Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
  )
}

@Composable
private fun SettingsSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  ListItem(
    headlineContent = { Text(title) },
    supportingContent = { Text(subtitle) },
    trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
  )
}
