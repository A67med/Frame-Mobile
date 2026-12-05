/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import app.gyrolet.mpvrx.domain.lyrics.LyricsProvider
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.MusicAppearanceMode
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.browser.music.MusicLibraryScanner
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.MediaPlayerWidget
import app.gyrolet.mpvrx.ui.preferences.AudioPreferencesScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.utils.media.MediaLibraryEvents
import com.a67med.frame.music.CoverArtArchiveRepository
import com.a67med.frame.music.MusicBrainzClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Serializable
object FrameMusicSettingsScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val audioPrefs = koinInject<AudioPreferences>()
    val musicBrainz = koinInject<MusicBrainzClient>()
    val coverArtArchive = koinInject<CoverArtArchiveRepository>()

    val musicFolders by audioPrefs.musicSourceFolders.collectAsState()
    val enabledMusicTabs by audioPrefs.enabledMusicTabs.collectAsState()
    val gaplessPlayback by audioPrefs.musicGaplessPlayback.collectAsState()
    val crossfadeSeconds by audioPrefs.musicCrossfadeSeconds.collectAsState()
    val equalizerEnabled by audioPrefs.equalizerEnabled.collectAsState()
    val metadataEnrichment by audioPrefs.musicMetadataEnrichment.collectAsState()
    val coverArtEnabled by audioPrefs.musicCoverArtArchive.collectAsState()
    val lyricsAutoFetch by audioPrefs.lyricsAutoFetchOnline.collectAsState()
    val enabledLyricsProviders by audioPrefs.enabledLyricsProviders.collectAsState()
    val musicAppearance by audioPrefs.musicAppearanceMode.collectAsState()
    val ambientMode by audioPrefs.audioAmbientMode.collectAsState()
    val immersiveArtwork by audioPrefs.immersiveArtwork.collectAsState()
    val widgetShowArtwork by audioPrefs.musicWidgetShowArtwork.collectAsState()
    val notificationShowFavorite by audioPrefs.musicNotificationShowFavorite.collectAsState()

    val persistedReadTrees =
      remember(musicFolders) {
        runCatching {
          context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()
        }.getOrDefault(emptySet())
      }

    val addFolderLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
          val granted =
            runCatching {
              context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
              )
              true
            }.getOrDefault(false)
          val normalized = MusicLibraryScanner.SourceFolderPolicy.normalizeFolders(musicFolders + uri.toString())
          audioPrefs.musicSourceFolders.set(normalized)
          MediaLibraryEvents.notifyChanged()
          scope.launch {
            snackbar.showSnackbar(
              if (granted) "Music folder added — rescanning library" else "Folder added (temporary access)",
            )
          }
        }
      }

    Scaffold(
      snackbarHost = { SnackbarHost(snackbar) },
      topBar = {
        TopAppBar(
          title = { Text("Music") },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
        )
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 1. Source Folders & Library Scanning
        item(key = "sources") {
          MusicSettingsSection("Music source folders") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Frame only scans and plays local music from the folders you choose here. Other device audio is never included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { addFolderLauncher.launch(null) },
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.RoundedFilled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                  Text(" Add folder", maxLines = 1)
                }
                FilledTonalButton(
                  onClick = {
                    MediaLibraryEvents.notifyChanged()
                    scope.launch {
                      snackbar.showSnackbar(
                        if (musicFolders.isEmpty()) "Add a music folder first" else "Rescanning music folders",
                      )
                    }
                  },
                  enabled = musicFolders.isNotEmpty(),
                ) {
                  Icon(Icons.RoundedFilled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Text(" Rescan")
                }
              }

              if (musicFolders.isEmpty()) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                  Text(
                    text = "No music folders selected yet. Tap Add folder to include your local music collection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                  )
                }
              } else {
                musicFolders.sorted().forEachIndexed { index, uriStr ->
                  if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                  }
                  val label =
                    remember(uriStr) {
                      runCatching {
                        DocumentFile.fromTreeUri(context, Uri.parse(uriStr))?.name
                      }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: MusicLibraryScanner.SourceFolderPolicy.fallbackDisplayName(uriStr)
                    }
                  val storagePath =
                    remember(uriStr) {
                      MusicLibraryScanner.SourceFolderPolicy.readableStoragePath(uriStr)
                    }
                  val accessLost = persistedReadTrees.isNotEmpty() && uriStr !in persistedReadTrees
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      Icons.RoundedFilled.Folder,
                      contentDescription = null,
                      tint = if (accessLost) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = if (accessLost) "Folder access expired · remove and add again" else storagePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (accessLost) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    IconButton(
                      onClick = {
                        runCatching {
                          context.contentResolver.releasePersistableUriPermission(
                            Uri.parse(uriStr),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                          )
                        }
                        audioPrefs.musicSourceFolders.set(musicFolders - uriStr)
                        MediaLibraryEvents.notifyChanged()
                        scope.launch { snackbar.showSnackbar("Removed $label") }
                      },
                    ) {
                      Icon(Icons.RoundedFilled.Delete, contentDescription = "Remove $label", modifier = Modifier.size(20.dp))
                    }
                  }
                }
              }
            }
          }
        }

        // 2. Visible Music Sections
        item(key = "sections") {
          MusicSettingsSection("Visible Music sections") {
            Text(
              text = "Choose which tabs appear on the Music page. Hiding a section keeps all your files and playlists intact.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
            )
            val sectionSpecs =
              listOf(
                Triple(MusicTab.SONGS, "Songs", "All tracks from your selected music folders"),
                Triple(MusicTab.ALBUMS, "Albums", "Tracks grouped by album artwork and tags"),
                Triple(MusicTab.ARTISTS, "Artists", "Browse your music collection by artist"),
                Triple(MusicTab.PLAYLISTS, "Playlists", "Favorites and custom audio playlists"),
                Triple(MusicTab.FOLDERS, "Folders", "Browse subfolders inside your music sources"),
              )
            sectionSpecs.forEachIndexed { index, (tab, title, subtitle) ->
              if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
              }
              val isEnabled = tab.name in enabledMusicTabs
              MusicSwitchRow(
                title = title,
                subtitle = subtitle,
                checked = isEnabled,
                onCheckedChange = { checked ->
                  val updated =
                    if (checked) {
                      enabledMusicTabs + tab.name
                    } else {
                      enabledMusicTabs - tab.name
                    }
                  if (updated.isEmpty()) {
                    scope.launch { snackbar.showSnackbar("Keep at least one Music section visible") }
                  } else {
                    audioPrefs.enabledMusicTabs.set(updated)
                  }
                },
              )
            }
          }
        }

        // 2. Playback Behavior (Gapless, Crossfade, Equalizer)
        item(key = "playback") {
          MusicSettingsSection("Playback") {
            MusicSwitchRow(
              title = "Gapless playback",
              subtitle =
                if (crossfadeSeconds > 0) {
                  "Paused automatically while Crossfade is active"
                } else {
                  "Eliminate silence between consecutive tracks"
                },
              checked = gaplessPlayback && crossfadeSeconds == 0,
              onCheckedChange = { enabled ->
                audioPrefs.musicGaplessPlayback.set(enabled)
                if (enabled && crossfadeSeconds > 0) {
                  audioPrefs.musicCrossfadeSeconds.set(0)
                }
              },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Crossfade", style = MaterialTheme.typography.bodyLarge)
                Text(
                  text = if (crossfadeSeconds == 0) "Off" else "${crossfadeSeconds}s",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Text(
                text = "Smoothly blend track transitions (disables gapless while active)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Slider(
                value = crossfadeSeconds.toFloat(),
                onValueChange = { raw ->
                  val secs = raw.roundToInt().coerceIn(0, 12)
                  audioPrefs.musicCrossfadeSeconds.set(secs)
                },
                valueRange = 0f..12f,
                steps = 11,
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MusicActionRow(
              title = "Equalizer & audio output",
              subtitle = if (equalizerEnabled) "Equalizer active · Configure bands & output" else "Configure audio engine, output and equalizer",
              onClick = { backStack.navigateTo(AudioPreferencesScreen) },
            )
          }
        }

        // 3. Metadata & Artwork (MusicBrainz + Cover Art Archive)
        item(key = "metadata") {
          MusicSettingsSection("Metadata & artwork") {
            MusicSwitchRow(
              title = "MusicBrainz metadata enrichment",
              subtitle = "Fill missing album, year and track tags locally without altering audio files",
              checked = metadataEnrichment,
              onCheckedChange = { audioPrefs.musicMetadataEnrichment.set(it) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MusicSwitchRow(
              title = "Cover Art Archive artwork",
              subtitle = "Fetch missing album art when embedded artwork is unavailable",
              checked = coverArtEnabled,
              onCheckedChange = { audioPrefs.musicCoverArtArchive.set(it) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MusicActionRow(
              title = "Clear music metadata & artwork cache",
              subtitle = "Remove cached MusicBrainz lookups and downloaded covers",
              onClick = {
                scope.launch {
                  withContext(Dispatchers.IO) {
                    musicBrainz.clearCache()
                    coverArtArchive.clearCache()
                  }
                  MediaPlayerWidget.clearArtworkCache()
                  MediaPlayerWidget.requestUpdate(context)
                  snackbar.showSnackbar("Cleared music metadata and artwork cache")
                }
              },
            )
          }
        }

        // 4. Lyrics Providers (Audited & Live Only)
        item(key = "lyrics") {
          MusicSettingsSection("Lyrics providers") {
            MusicSwitchRow(
              title = "Auto-fetch online lyrics",
              subtitle = "Search enabled providers when local or embedded lyrics are missing",
              checked = lyricsAutoFetch,
              onCheckedChange = { audioPrefs.lyricsAutoFetchOnline.set(it) },
            )
            LyricsProvider.entries.forEach { provider ->
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
              val isEnabled = provider.name in enabledLyricsProviders
              MusicSwitchRow(
                title = provider.label,
                subtitle = provider.detail,
                checked = isEnabled,
                onCheckedChange = { checked ->
                  val updated =
                    if (checked) {
                      enabledLyricsProviders + provider.name
                    } else {
                      enabledLyricsProviders - provider.name
                    }
                  audioPrefs.enabledLyricsProviders.set(updated)
                },
              )
            }
          }
        }

        // 5. Music Appearance
        item(key = "appearance") {
          MusicSettingsSection("Music appearance") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("Music theme", style = MaterialTheme.typography.bodyLarge)
              Text(
                text = "Override light or dark mode for the Music library and player",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes =
                  listOf(
                    MusicAppearanceMode.FollowFrame to "Frame",
                    MusicAppearanceMode.Light to "Light",
                    MusicAppearanceMode.Dark to "Dark",
                  )
                modes.forEachIndexed { index, (mode, label) ->
                  SegmentedButton(
                    selected = musicAppearance == mode,
                    onClick = { audioPrefs.musicAppearanceMode.set(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                  ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MusicSwitchRow(
              title = "Ambient artwork glow",
              subtitle = "Tint player backdrop with colors from current album art",
              checked = ambientMode,
              onCheckedChange = { audioPrefs.audioAmbientMode.set(it) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MusicSwitchRow(
              title = "Immersive artwork header",
              subtitle = "Extend album cover to the top edge in full-screen player",
              checked = immersiveArtwork,
              onCheckedChange = { audioPrefs.immersiveArtwork.set(it) },
            )
          }
        }

        // 6. Widgets & Notifications
        item(key = "widgets") {
          MusicSettingsSection("Widgets & notifications") {
            MusicSwitchRow(
              title = "Show artwork on music widgets",
              subtitle = "Display album artwork on home-screen player widgets",
              checked = widgetShowArtwork,
              onCheckedChange = { enabled ->
                audioPrefs.musicWidgetShowArtwork.set(enabled)
                MediaPlayerWidget.clearArtworkCache()
                MediaPlayerWidget.requestUpdate(context)
              },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MusicSwitchRow(
              title = "Favorite button in media notification",
              subtitle = "Include a quick heart action on playback notifications",
              checked = notificationShowFavorite,
              onCheckedChange = { audioPrefs.musicNotificationShowFavorite.set(it) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MusicSettingsSection(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = title,
      modifier = Modifier.padding(start = 4.dp),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        content()
      }
    }
  }
}

@Composable
private fun MusicSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = null)
  }
}

@Composable
private fun MusicActionRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
  }
}
