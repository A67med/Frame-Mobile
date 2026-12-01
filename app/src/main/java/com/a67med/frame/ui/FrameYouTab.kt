/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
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
import app.gyrolet.mpvrx.ui.preferences.NetworkConfigurationPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerControlsPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.SubtitlesPreferencesScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.CollectionDao
import com.a67med.frame.data.FollowingDao
import com.a67med.frame.data.ProfileDao
import com.a67med.frame.data.ProfileEntity
import com.a67med.frame.data.RadarCacheDao
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchlistDao
import com.a67med.frame.theme.parseHexColor
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FrameYouTab(
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val framePrefs = koinInject<FramePreferences>()
  val subPrefs = koinInject<SubtitlesPreferences>()
  val profileDao = koinInject<ProfileDao>()
  val watchHistoryDao = koinInject<WatchHistoryDao>()
  val watchlistDao = koinInject<WatchlistDao>()
  val collectionDao = koinInject<CollectionDao>()
  val followingDao = koinInject<FollowingDao>()
  val radarCacheDao = koinInject<RadarCacheDao>()

  val activeProfileId by framePrefs.activeProfileId.collectAsState()
  val profiles by profileDao.observeAll().collectAsState(initial = emptyList())
  val offlineOnly by framePrefs.offlineModeOnly.collectAsState()
  val autoScan by framePrefs.autoScanOnLaunch.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val osApiKey by framePrefs.openSubtitlesApiKey.collectAsState()
  val osV3Fallback by framePrefs.enableOpenSubtitlesV3Fallback.collectAsState()

  val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()

  var showCreateProfileDialog by remember { mutableStateOf(false) }
  var showTmdbDialog by remember { mutableStateOf(false) }
  var showOpenSubtitlesDialog by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "You",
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

      // 1. Active Profile & Independent Local Profiles Switcher
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              val avatarColor = parseHexColor(activeProfile?.avatarColorHex) ?: MaterialTheme.colorScheme.primary
              Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(avatarColor),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = (activeProfile?.name?.take(1) ?: "F").uppercase(),
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFF0C1217),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(activeProfile?.name ?: "Main Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                  "Local profile · Isolated history, watchlist, collections & follows",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              profiles.forEach { profile ->
                val isCurrent = profile.id == activeProfile?.id
                Surface(
                  shape = RoundedCornerShape(20.dp),
                  color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(20.dp))
                      .clickable {
                        framePrefs.activeProfileId.set(profile.id)
                        statusToast = "Switched to profile '${profile.name}'"
                      },
                ) {
                  Text(
                    text = profile.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  )
                }
              }
              OutlinedButton(
                onClick = { showCreateProfileDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Text("+ New Profile")
              }
            }

            if (activeProfile != null && !activeProfile.isDefault) {
              TextButton(
                onClick = {
                  scope.launch {
                    val victimId = activeProfile.id
                    watchHistoryDao.clearProfileHistory(victimId)
                    watchlistDao.clearProfile(victimId)
                    collectionDao.clearProfile(victimId)
                    followingDao.clearProfile(victimId)
                    profileDao.deleteNonDefault(victimId)
                    val remaining = profileDao.getAll().firstOrNull()
                    if (remaining != null) framePrefs.activeProfileId.set(remaining.id)
                    statusToast = "Deleted profile '${activeProfile.name}'"
                  }
                },
              ) {
                Text("Delete Active Profile", color = MaterialTheme.colorScheme.error)
              }
            }
          }
        }
      }

      // 2. Appearance & Theme Studio
      item {
        YouSectionCard(title = "Appearance & Theme Studio") {
          YouActionRow(
            icon = Icons.RoundedFilled.Palette,
            title = "Frame Theme Studio",
            subtitle = "Cinematic presets, AMOLED, Material You, custom colors & .framestyle import/export",
            onClick = { backStack.navigateTo(FrameThemeStudioScreen) },
          )
        }
      }

      // 3. Metadata & Subtitle Services
      item {
        YouSectionCard(title = "Metadata & Subtitle Services") {
          YouActionRow(
            icon = Icons.RoundedFilled.Movie,
            title = "TMDB Metadata Service",
            subtitle = if (tmdbKey.isNotBlank()) "Configured · Powers library matching, Radar & Following" else "Not configured · Tap to add your free TMDB key",
            onClick = { showTmdbDialog = true },
          )
          YouActionRow(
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
          YouActionRow(
            icon = Icons.RoundedFilled.Subtitles,
            title = "Subtitle Appearance, Dual Subs & Sync",
            subtitle = "Fonts, size, colors, position, Arabic/language defaults, and delay",
            onClick = { backStack.navigateTo(SubtitlesPreferencesScreen) },
          )
        }
      }

      // 4. Playback & Controls (Preserved mpvRx Player Settings)
      item {
        YouSectionCard(title = "Playback & Player Engine") {
          YouActionRow(
            icon = Icons.RoundedFilled.Slideshow,
            title = "Player & Playback Behavior",
            subtitle = "Resume, PiP, chapters, background video playback, speed & orientation",
            onClick = { backStack.navigateTo(PlayerPreferencesScreen) },
          )
          YouActionRow(
            icon = Icons.RoundedFilled.DeveloperBoard,
            title = "Video Decoder, HDR & Shaders",
            subtitle = "Hardware/software decoding, Vulkan/OpenGL, tone mapping, Anime4K & thermals",
            onClick = { backStack.navigateTo(DecoderPreferencesScreen) },
          )
          YouActionRow(
            icon = Icons.RoundedFilled.Gesture,
            title = "Gestures & Player Controls",
            subtitle = "Double-tap seek, brightness/volume swipes, and customizable HUD layout",
            onClick = { backStack.navigateTo(GesturePreferencesScreen) },
          )
          YouActionRow(
            icon = Icons.RoundedFilled.GridView,
            title = "Customize Player Buttons",
            subtitle = "Arrange portrait and landscape player control bars",
            onClick = { backStack.navigateTo(PlayerControlsPreferencesScreen) },
          )
          YouActionRow(
            icon = Icons.RoundedFilled.Language,
            title = "Network & All Settings",
            subtitle = "SMB/WebDAV, backup/restore, mpv.conf, and complete settings",
            onClick = { backStack.navigateTo(PreferencesScreen) },
          )
        }
      }

      // 5. Privacy, Library & Cache Management
      item {
        YouSectionCard(title = "Library, Privacy & Data") {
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
        YouSectionCard(title = "About & Updates") {
          YouActionRow(
            icon = Icons.RoundedFilled.Info,
            title = "About Frame",
            subtitle = "Version v0.1.0 · AGPL-3.0 licensing, upstream mpvRx attribution & updates",
            onClick = { backStack.navigateTo(AboutScreen) },
          )
        }
      }
    }
  }

  if (showCreateProfileDialog) {
    var name by remember { mutableStateOf("") }
    var colorHex by remember { mutableStateOf("#F3AE69") }
    AlertDialog(
      onDismissRequest = { showCreateProfileDialog = false },
      title = { Text("Create Local Profile") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Each profile keeps independent watch history, progress, watchlist, collections, and followed people while sharing your indexed local folders.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Profile name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("#F3AE69", "#9CC9CF", "#E06C75", "#7BD88F", "#C99BFF").forEach { hex ->
              Box(
                modifier =
                  Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(parseHexColor(hex) ?: Color.Gray)
                    .clickable { colorHex = hex },
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty()) {
              scope.launch {
                val id =
                  profileDao.insert(
                    ProfileEntity(
                      name = trimmed,
                      avatarColorHex = colorHex,
                      avatarInitial = trimmed.take(1).uppercase(),
                      isDefault = false,
                    ),
                  )
                framePrefs.activeProfileId.set(id)
                statusToast = "Created and switched to '$trimmed'"
                showCreateProfileDialog = false
              }
            }
          },
          enabled = name.isNotBlank(),
        ) { Text("Create") }
      },
      dismissButton = { TextButton(onClick = { showCreateProfileDialog = false }) { Text("Cancel") } },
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
private fun YouSectionCard(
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
private fun YouActionRow(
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

