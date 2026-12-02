/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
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
import app.gyrolet.mpvrx.ui.preferences.SearchablePreferences
import app.gyrolet.mpvrx.ui.preferences.SettingsSearchNavigation
import app.gyrolet.mpvrx.ui.preferences.LiquidGlassPreferencesScreen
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

private data class Setting(
  val section: String, val icon: AppIcon, val title: String, val detail: String,
  val checked: Boolean? = null, val action: () -> Unit,
)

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

  var query by rememberSaveable { mutableStateOf("") }
  var searching by rememberSaveable { mutableStateOf(false) }
  val rows = listOf(
    Setting("Appearance", Icons.RoundedFilled.Palette, "Theme Studio", "Colors, typography and navigation island") { backStack.navigateTo(FrameThemeStudioScreen) },
    Setting("Library and storage", Icons.RoundedFilled.FolderOpen, "Source and excluded folders", "Choose where Frame looks for videos") { backStack.navigateTo(FrameSourceFoldersScreen) },
    Setting("Library and storage", Icons.RoundedFilled.Refresh, "Automatically refresh library", "Check sources when you return", autoScan) { framePrefs.autoScanOnLaunch.set(!autoScan) },
    Setting("Playback", Icons.RoundedFilled.Slideshow, "Player behavior", "Resume, next episode, speed and picture-in-picture") { backStack.navigateTo(PlayerPreferencesScreen) },
    Setting("Playback", Icons.RoundedFilled.DeveloperBoard, "Video and decoding", "Hardware decoding, HDR and shaders") { backStack.navigateTo(DecoderPreferencesScreen) },
    Setting("Playback", Icons.RoundedFilled.VolumeUp, "Audio", "Track languages, output and equalizer") { backStack.navigateTo(AudioPreferencesScreen) },
    Setting("Playback", Icons.RoundedFilled.Gesture, "Gestures", "Seek, volume and brightness") { backStack.navigateTo(GesturePreferencesScreen) },
    Setting("Playback", Icons.RoundedFilled.GridView, "Player controls", "Portrait and landscape buttons") { backStack.navigateTo(PlayerControlsPreferencesScreen) },
    Setting("Subtitles", Icons.RoundedFilled.Subtitles, "Subtitle appearance and timing", "Font, language, position and delay") { backStack.navigateTo(SubtitlesPreferencesScreen) },
    Setting("Subtitles", Icons.RoundedFilled.Subtitles, "OpenSubtitles", if (osApiKey.isBlank()) "Add an API key or account" else "Connected") { showOpenSubtitlesDialog = true },
    Setting("Metadata services", Icons.RoundedFilled.Movie, "TMDB", if (tmdbKey.isBlank()) "Connect for metadata and Radar" else "Connected") { showTmdbDialog = true },
    Setting("Metadata services", Icons.RoundedFilled.LinkOff, "Offline mode", "Use cached artwork and metadata", offlineOnly) { framePrefs.offlineModeOnly.set(!offlineOnly) },
    Setting("Application", Icons.RoundedFilled.Delete, "Cache management", artworkSize?.let { "Artwork " + Formatter.formatShortFileSize(context, it) +
      " · Radar " + Formatter.formatShortFileSize(context, radarSize ?: 0L) } ?: "Measuring cache…") { clearCache = true },
    Setting("Application", Icons.RoundedFilled.Tune, "Advanced settings", "Backup, restore and mpv configuration") { backStack.navigateTo(AdvancedPreferencesScreen) },
    Setting("Application", Icons.RoundedFilled.Info, "About Frame", "Version and licenses") { backStack.navigateTo(AboutScreen) },
  )
  val matches = rows.filter { row -> listOf(row.section, row.title, row.detail).any { it.contains(query.trim(), ignoreCase = true) } }
  val resources = androidx.compose.ui.platform.LocalResources.current
  val details = remember(query, resources) {
    SearchablePreferences.search(query, includeSecureFolder = false, screens = setOf(
      PlayerPreferencesScreen, DecoderPreferencesScreen, AudioPreferencesScreen, GesturePreferencesScreen,
      PlayerControlsPreferencesScreen, SubtitlesPreferencesScreen, LiquidGlassPreferencesScreen,
    ), getStringRes = resources::getString)
  }
  Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0), topBar = {
    FrameBrandTopBar(title = "Settings", onSearchClick = { searching = !searching; query = "" })
  }) { padding ->
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding + 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)) {
      if (searching) item {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search settings") }, singleLine = true)
      }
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

      if (matches.isEmpty() && details.isEmpty()) item { Text("No matching settings", Modifier.padding(16.dp)) }
      matches.groupBy { it.section }.forEach { (section, entries) ->
        item(key = section) {
          if (section == "Appearance") {
            val item = entries.single()
            Surface(onClick = item.action, color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(18.dp)) {
              Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(item.icon, null, Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                  Text(item.title, style = MaterialTheme.typography.titleLarge)
                  Text(item.detail, style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.RoundedFilled.ChevronRight, null)
              }
            }
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(section, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                  entries.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(Modifier.padding(start = 54.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(Modifier.fillMaxWidth().then(if (item.checked != null) Modifier.toggleable(item.checked, role = Role.Switch, onValueChange = { item.action() })
                      else Modifier.clickable(onClick = item.action)).padding(horizontal = 14.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                      Icon(item.icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
                      Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      }
                      if (item.checked != null) Switch(item.checked, onCheckedChange = null)
                      else Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(16.dp))
                    }
                  }
                }
              }
            }
          }
        }
      }
      if (details.isNotEmpty()) {
        item { Text("Player settings", style = MaterialTheme.typography.titleSmall) }
        items(details.size) { index ->
          val pref = details[index].preference
          val title = pref.titleRes?.let(resources::getString) ?: pref.title.orEmpty()
          Surface(onClick = { SettingsSearchNavigation.open(pref); backStack.navigateTo(pref.screen) },
            color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
              Text(title, style = MaterialTheme.typography.bodyLarge)
              Text(pref.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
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
