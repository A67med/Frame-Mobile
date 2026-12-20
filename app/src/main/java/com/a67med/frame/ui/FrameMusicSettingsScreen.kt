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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.music.CoverArtArchiveRepository
import com.a67med.frame.music.MusicBrainzClient
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSlider
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Serializable
object FrameMusicSettingsScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val frameColors = FrameTheme.colors

    val audioPrefs = koinInject<AudioPreferences>()
    val framePrefs = koinInject<FramePreferences>()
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
    val dynamicAlbumColors by framePrefs.musicDynamicAlbumColors.collectAsState()
    val widgetShowArtwork by audioPrefs.musicWidgetShowArtwork.collectAsState()
    val notificationShowFavorite by audioPrefs.musicNotificationShowFavorite.collectAsState()

    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    val persistedReadTrees =
      remember(musicFolders) {
        runCatching {
          context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()
        }.getOrNull()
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
          scope.launch {
            snackbar.showSnackbar(
              if (granted) "Music folder added — rescanning library" else "Folder added (temporary access)",
            )
          }
        }
      }

    Scaffold(
      containerColor = frameColors.background,
      contentWindowInsets = WindowInsets(0),
      snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
      topBar = {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FrameIconButton(
            onClick = { backStack.popSafely() },
            icon = Icons.RoundedFilled.ArrowBack,
            contentDescription = "Back",
          )
          Text(
            text = "Music",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding =
          PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = 36.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
          ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        // 1. Source Folders & Library Scanning
        item(key = "sources") {
          MusicSettingsSection("Source folders") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Frame only scans and plays local music from the folders you choose here. Other device audio is never included.",
                style = MaterialTheme.typography.bodySmall,
                color = frameColors.textSecondary,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FrameButton(
                  onClick = { addFolderLauncher.launch(null) },
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.RoundedFilled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                  Text("Add folder", maxLines = 1)
                }
                FrameSecondaryButton(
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
                  Text("Rescan")
                }
              }

              if (musicFolders.isEmpty()) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = frameColors.surfaceSecondary,
                  border = BorderStroke(1.dp, frameColors.borderSubtle),
                ) {
                  Text(
                    text = "No music folders selected yet. Tap Add folder to include your local music collection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = frameColors.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                  )
                }
              } else {
                musicFolders.sorted().forEachIndexed { index, uriStr ->
                  if (index > 0) {
                    FrameDivider()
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
                  val accessLost = persistedReadTrees != null && uriStr !in persistedReadTrees
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      Icons.RoundedFilled.Folder,
                      contentDescription = null,
                      tint = if (accessLost) frameColors.error else frameColors.iconPrimary,
                      modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = frameColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = if (accessLost) "Folder access expired · remove and add again" else storagePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (accessLost) frameColors.error else frameColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    FrameIconButton(
                      onClick = {
                        runCatching {
                          context.contentResolver.releasePersistableUriPermission(
                            Uri.parse(uriStr),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                          )
                        }
                        audioPrefs.musicSourceFolders.set(musicFolders - uriStr)
                        scope.launch { snackbar.showSnackbar("Removed $label") }
                      },
                      icon = Icons.RoundedFilled.Delete,
                      contentDescription = "Remove $label",
                      size = 38.dp,
                      iconSize = 18.dp,
                      tint = frameColors.textSecondary,
                    )
                  }
                }
              }
            }
          }
        }

        // 2. Visible Music Sections
        item(key = "sections") {
          MusicSettingsSection("Visible sections") {
            Text(
              text = "Choose which tabs appear on the Music page. Hiding a section keeps all files and playlists intact.",
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textSecondary,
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
              if (index > 0) FrameDivider()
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

        // 3. Playback Behavior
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
            FrameDivider()
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Crossfade", style = MaterialTheme.typography.bodyLarge, color = frameColors.textPrimary)
                Text(
                  text = if (crossfadeSeconds == 0) "Off" else "${crossfadeSeconds}s",
                  style = MaterialTheme.typography.labelLarge,
                  color = frameColors.accent,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Text(
                text = "Smoothly blend track transitions (disables gapless while active)",
                style = MaterialTheme.typography.bodySmall,
                color = frameColors.textSecondary,
              )
              FrameSlider(
                value = crossfadeSeconds.toFloat(),
                onValueChange = { raw ->
                  val secs = raw.roundToInt().coerceIn(0, 12)
                  audioPrefs.musicCrossfadeSeconds.set(secs)
                },
                valueRange = 0f..12f,
                steps = 11,
              )
            }
            FrameDivider()
            MusicActionRow(
              title = "Equalizer & audio output",
              subtitle = if (equalizerEnabled) "Equalizer active · Configure bands & output" else "Configure audio engine, output and equalizer",
              onClick = { backStack.navigateTo(AudioPreferencesScreen) },
            )
          }
        }

        // 4. Now Playing Appearance
        item(key = "appearance") {
          MusicSettingsSection("Now Playing") {
            MusicSwitchRow(
              title = "Dynamic album colors",
              subtitle = "Tint full music player background with dark colors from album art (off uses AMOLED black)",
              checked = dynamicAlbumColors,
              onCheckedChange = { framePrefs.musicDynamicAlbumColors.set(it) },
            )
          }
        }

        // 5. Metadata & Artwork
        item(key = "metadata") {
          MusicSettingsSection("Metadata & artwork") {
            MusicSwitchRow(
              title = "MusicBrainz metadata enrichment",
              subtitle = "Fill missing album, year and track tags locally without altering audio files",
              checked = metadataEnrichment,
              onCheckedChange = { audioPrefs.musicMetadataEnrichment.set(it) },
            )
            FrameDivider()
            MusicSwitchRow(
              title = "Cover Art Archive artwork",
              subtitle = "Fetch missing album art when embedded artwork is unavailable",
              checked = coverArtEnabled,
              onCheckedChange = { audioPrefs.musicCoverArtArchive.set(it) },
            )
            FrameDivider()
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

        // 6. Lyrics Providers
        item(key = "lyrics") {
          MusicSettingsSection("Lyrics providers") {
            MusicSwitchRow(
              title = "Auto-fetch online lyrics",
              subtitle = "Search enabled providers when local or embedded lyrics are missing",
              checked = lyricsAutoFetch,
              onCheckedChange = { audioPrefs.lyricsAutoFetchOnline.set(it) },
            )
            LyricsProvider.entries.forEach { provider ->
              FrameDivider()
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

        // 7. Widgets & Notifications
        item(key = "widgets") {
          MusicSettingsSection("Widgets & notifications") {
            MusicSwitchRow(
              title = "Show artwork on music widgets",
              subtitle = "Display album artwork on home-screen music widgets",
              checked = widgetShowArtwork,
              onCheckedChange = { enabled ->
                audioPrefs.musicWidgetShowArtwork.set(enabled)
                MediaPlayerWidget.clearArtworkCache()
                MediaPlayerWidget.requestUpdate(context)
              },
            )
            FrameDivider()
            MusicSwitchRow(
              title = "Favorite button in media notification",
              subtitle = "Include a quick heart action on playback notifications",
              checked = notificationShowFavorite,
              onCheckedChange = { audioPrefs.musicNotificationShowFavorite.set(it) },
            )
          }
        }

        // 8. Section Reset
        item(key = "music_reset") {
          MusicSettingsSection("Defaults") {
            MusicActionRow(
              title = "Reset Music settings",
              subtitle = "Restore playback, lyrics, and appearance defaults (keeps folders & playlists)",
              onClick = { showResetDialog = true },
            )
          }
        }
      }
    }

    if (showResetDialog) {
      FrameDialog(
        onDismissRequest = { showResetDialog = false },
        title = "Reset Music settings?",
        subtitle =
          "Resets Music tabs, gapless, crossfade, dynamic album colors, lyrics providers, and widget preferences to defaults. Your selected music folders, audio files, favorites, and playlists are kept.",
        confirmLabel = "Reset",
        dismissLabel = "Cancel",
        onConfirm = {
          showResetDialog = false
          audioPrefs.enabledMusicTabs.set(MusicTab.entries.map { it.name }.toSet())
          audioPrefs.musicGaplessPlayback.set(true)
          audioPrefs.musicCrossfadeSeconds.set(0)
          audioPrefs.musicMetadataEnrichment.set(true)
          audioPrefs.musicCoverArtArchive.set(true)
          audioPrefs.lyricsAutoFetchOnline.set(true)
          audioPrefs.enabledLyricsProviders.set(LyricsProvider.entries.map { it.name }.toSet())
          audioPrefs.musicWidgetShowArtwork.set(true)
          audioPrefs.musicNotificationShowFavorite.set(true)
          framePrefs.musicDynamicAlbumColors.set(false)
          MediaPlayerWidget.requestUpdate(context)
          scope.launch { snackbar.showSnackbar("Music settings restored to defaults") }
        },
      )
    }
  }
}

@Composable
private fun MusicSettingsSection(
  title: String,
  content: @Composable () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = title,
      modifier = Modifier.padding(start = 4.dp),
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = frameColors.textSecondary,
    )
    Surface(
      shape = FrameRadius.CardShape,
      color = frameColors.surfacePanel,
      border = BorderStroke(1.dp, frameColors.borderSubtle),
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
  val frameColors = FrameTheme.colors
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
        .padding(horizontal = 14.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = frameColors.textPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = frameColors.textSecondary)
    }
    FrameSwitch(checked = checked, onCheckedChange = null)
  }
}

@Composable
private fun MusicActionRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = frameColors.textPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = frameColors.textSecondary)
    }
    Icon(
      Icons.RoundedFilled.ChevronRight,
      contentDescription = null,
      tint = frameColors.textSecondary,
      modifier = Modifier.size(18.dp),
    )
  }
}
