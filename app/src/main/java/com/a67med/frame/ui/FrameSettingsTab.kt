/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.text.format.Formatter
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.preferences.AboutScreen
import app.gyrolet.mpvrx.ui.preferences.AdvancedPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.AiIntegrationScreen
import app.gyrolet.mpvrx.ui.preferences.AudioPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.DecoderPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.GesturePreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.LiquidGlassPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerControlsPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.SearchablePreferences
import app.gyrolet.mpvrx.ui.preferences.SettingsSearchNavigation
import app.gyrolet.mpvrx.ui.preferences.SubtitlesPreferencesScreen
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.RadarCacheDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private data class SettingsRowModel(
  val id: String,
  val icon: AppIcon,
  val title: String,
  val subtitle: String,
  val checked: Boolean? = null,
  val action: () -> Unit,
)

private data class SettingsSectionModel(
  val title: String,
  val rows: List<SettingsRowModel>,
)

@Composable
fun FrameSettingsTab(
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val framePrefs = koinInject<FramePreferences>()
  val radarCacheDao = koinInject<RadarCacheDao>()
  val settingsManager = koinInject<app.gyrolet.mpvrx.preferences.SettingsManager>()
  val recovery = koinInject<app.gyrolet.mpvrx.database.repository.SecureFolderRepository>()

  val offlineOnly by framePrefs.offlineModeOnly.collectAsState()
  val autoScan by framePrefs.autoScanOnLaunch.collectAsState()
  val showMusicTab by framePrefs.showMusicTab.collectAsState()
  val showRadarTab by framePrefs.showRadarTab.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val osApiKey by framePrefs.openSubtitlesApiKey.collectAsState()
  val headingScale by framePrefs.headingScale.collectAsState()

  var showTmdbDialog by rememberSaveable { mutableStateOf(false) }
  var showOpenSubtitlesDialog by rememberSaveable { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }
  var artworkSize by remember { mutableStateOf<Long?>(null) }
  var radarSize by remember { mutableStateOf<Long?>(null) }
  var showResetDialog by rememberSaveable { mutableStateOf(false) }
  var showClearCacheDialog by remember { mutableStateOf(false) }
  var pendingRecovery by remember { mutableStateOf(0) }
  var showRecoveryDialog by remember { mutableStateOf(false) }

  suspend fun updateCacheSize() {
    artworkSize = withContext(Dispatchers.IO) { FrameImageCache.sizeBytes(context) }
    radarSize = radarCacheDao.sizeBytes()
  }
  LaunchedEffect(Unit) { updateCacheSize() }
  LaunchedEffect(recovery) { pendingRecovery = recovery.pending(context) }

  val cacheSubtitle =
    artworkSize?.let {
      "Artwork ${Formatter.formatShortFileSize(context, it)} · Radar ${Formatter.formatShortFileSize(context, radarSize ?: 0L)}"
    } ?: "Measuring cached storage…"

  val sections =
    listOf(
      SettingsSectionModel(
        title = "Navigation",
        rows =
          listOf(
            SettingsRowModel(
              id = "show_music_tab",
              icon = Icons.RoundedFilled.Audiotrack,
              title = "Show Music tab",
              subtitle = "Show Music in the navigation island and allow audio playback",
              checked = showMusicTab,
              action = { framePrefs.showMusicTab.set(!showMusicTab) },
            ),
            SettingsRowModel(
              id = "show_radar_tab",
              icon = Icons.RoundedFilled.Explore,
              title = "Show Radar tab",
              subtitle = "Show Radar discovery in the navigation island",
              checked = showRadarTab,
              action = { framePrefs.showRadarTab.set(!showRadarTab) },
            ),
          ),
      ),
      SettingsSectionModel(
        title = "Music",
        rows =
          listOf(
            SettingsRowModel(
              id = "music_hub",
              icon = Icons.RoundedFilled.Audiotrack,
              title = "Music library & player",
              subtitle = "Source folders, visible sections, crossfade, gapless, lyrics and theme",
              action = { backStack.navigateTo(FrameMusicSettingsScreen) },
            ),
            SettingsRowModel(
              id = "audio_engine",
              icon = Icons.RoundedFilled.VolumeUp,
              title = "Audio engine & equalizer",
              subtitle = "Track languages, output driver, spatial audio and equalizer",
              action = { backStack.navigateTo(AudioPreferencesScreen) },
            ),
          ),
      ),
      SettingsSectionModel(
        title = "Video library",
        rows =
          listOf(
            SettingsRowModel(
              id = "video_folders",
              icon = Icons.RoundedFilled.FolderOpen,
              title = "Video source folders",
              subtitle = "Choose and exclude folders for movies and TV shows",
              action = { backStack.navigateTo(FrameSourceFoldersScreen) },
            ),
            SettingsRowModel(
              id = "auto_scan",
              icon = Icons.RoundedFilled.Refresh,
              title = "Auto-refresh library",
              subtitle = "Check video source folders when returning to Frame",
              checked = autoScan,
              action = { framePrefs.autoScanOnLaunch.set(!autoScan) },
            ),
          ),
      ),
      SettingsSectionModel(
        title = "Playback & controls",
        rows =
          listOf(
            SettingsRowModel(
              id = "player_behavior",
              icon = Icons.RoundedFilled.Slideshow,
              title = "Player behavior",
              subtitle = "Resume, next episode, speed and picture-in-picture",
              action = { backStack.navigateTo(PlayerPreferencesScreen) },
            ),
            SettingsRowModel(
              id = "video_decoding",
              icon = Icons.RoundedFilled.DeveloperBoard,
              title = "Video & decoding",
              subtitle = "Hardware decoding, HDR and shaders",
              action = { backStack.navigateTo(DecoderPreferencesScreen) },
            ),
            SettingsRowModel(
              id = "gestures",
              icon = Icons.RoundedFilled.Gesture,
              title = "Gestures",
              subtitle = "Page swipes, seeking, volume and brightness",
              action = { backStack.navigateTo(GesturePreferencesScreen) },
            ),
            SettingsRowModel(
              id = "player_controls",
              icon = Icons.RoundedFilled.GridView,
              title = "Player controls",
              subtitle = "Portrait and landscape overlay buttons",
              action = { backStack.navigateTo(PlayerControlsPreferencesScreen) },
            ),
          ),
      ),
      SettingsSectionModel(
        title = "Subtitles & metadata",
        rows =
          listOf(
            SettingsRowModel(
              id = "subtitles",
              icon = Icons.RoundedFilled.Subtitles,
              title = "Subtitles",
              subtitle = "Font, language, styling, position and timing",
              action = { backStack.navigateTo(SubtitlesPreferencesScreen) },
            ),
            SettingsRowModel(
              id = "ai_subtitles",
              icon = Icons.RoundedFilled.Subtitles,
              title = "AI subtitles",
              subtitle = "Speech recognition and subtitle translation",
              action = { backStack.navigateTo(AiIntegrationScreen) },
            ),
            SettingsRowModel(
              id = "tmdb",
              icon = Icons.RoundedFilled.Movie,
              title = "TMDB",
              subtitle = if (tmdbKey.isBlank()) "Connect API key for metadata and Radar" else "API key saved",
              action = { showTmdbDialog = true },
            ),
            SettingsRowModel(
              id = "opensubtitles",
              icon = Icons.RoundedFilled.Subtitles,
              title = "OpenSubtitles",
              subtitle = if (osApiKey.isBlank()) "Add an API key or account" else "API key saved",
              action = { showOpenSubtitlesDialog = true },
            ),
            SettingsRowModel(
              id = "offline_mode",
              icon = Icons.RoundedFilled.LinkOff,
              title = "Offline mode",
              subtitle = "Use cached artwork and metadata only",
              checked = offlineOnly,
              action = { framePrefs.offlineModeOnly.set(!offlineOnly) },
            ),
          ),
      ),
      SettingsSectionModel(
        title = "Storage, backup & about",
        rows =
          buildList {
            if (pendingRecovery > 0) {
              add(
                SettingsRowModel(
                  id = "recover_private",
                  icon = Icons.RoundedFilled.Refresh,
                  title = "Recover private media",
                  subtitle = "$pendingRecovery remaining from a previous version",
                  action = { showRecoveryDialog = true },
                ),
              )
            }
            add(
              SettingsRowModel(
                id = "cache",
                icon = Icons.RoundedFilled.Delete,
                title = "Cache & storage",
                subtitle = cacheSubtitle,
                action = { showClearCacheDialog = true },
              ),
            )
            add(
              SettingsRowModel(
                id = "advanced",
                icon = Icons.RoundedFilled.Tune,
                title = "Backup & mpv configuration",
                subtitle = "Export/import settings, mpv.conf and Lua scripts",
                action = { backStack.navigateTo(AdvancedPreferencesScreen) },
              ),
            )
            add(
              SettingsRowModel(
                id = "reset",
                icon = Icons.RoundedFilled.Refresh,
                title = "Reset settings",
                subtitle = "Restore default playback and appearance settings",
                action = { showResetDialog = true },
              ),
            )
            add(
              SettingsRowModel(
                id = "about",
                icon = Icons.RoundedFilled.Info,
                title = "About Frame",
                subtitle = "Version, software updates and open-source licenses",
                action = { backStack.navigateTo(AboutScreen) },
              ),
            )
          },
      ),
    )

  val reduceMotion = AppMotion.shouldReduceMotion()
  val searchInteractions = remember { MutableInteractionSource() }

  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    topBar = {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Settings",
          style = MaterialTheme.typography.headlineSmall.let { it.copy(fontSize = it.fontSize * headingScale) },
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        IconButton(
          onClick = { backStack.navigateTo(FrameSettingsSearchScreen) },
          interactionSource = searchInteractions,
          modifier =
            Modifier
              .size(48.dp)
              .settingsSearchSurfaceTransition()
              .appPressFeedback(searchInteractions, pressedScale = 0.92f, reduceMotion = reduceMotion),
          shape = CircleShape,
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
          Icon(Icons.RoundedFilled.Search, contentDescription = "Search settings", modifier = Modifier.size(22.dp))
        }
      }
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomContentPadding + 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (!statusToast.isNullOrBlank()) {
        item(key = "status_toast") {
          Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
              statusToast!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            )
          }
        }
      }

      // Featured Appearance Hero Card
      item(key = "theme_studio_hero") {
        Surface(
          onClick = { backStack.navigateTo(FrameThemeStudioScreen) },
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(20.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(44.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.RoundedFilled.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp),
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Theme Studio",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text = "Presets, Material You, typography and navigation island",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
              )
            }
            Icon(
              Icons.RoundedFilled.ChevronRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      sections.forEach { section ->
        item(key = section.title) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = section.title,
              modifier = Modifier.padding(start = 6.dp),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
              Column {
                section.rows.forEachIndexed { index, item ->
                  if (index > 0) {
                    HorizontalDivider(
                      modifier = Modifier.padding(start = 62.dp, end = 14.dp),
                      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                  }
                  SettingsItemRow(item = item)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showRecoveryDialog) {
    LegacyRecoveryDialog(recovery, pendingRecovery) {
      showRecoveryDialog = false
      scope.launch { pendingRecovery = recovery.pending(context) }
    }
  }

  if (showResetDialog) {
    ResetSettingsDialog(
      onDismiss = { showResetDialog = false },
      onConfirm = {
        showResetDialog = false
        scope.launch {
          statusToast =
            withContext(Dispatchers.IO) {
              runCatching { settingsManager.resetSettings() }.fold({ "Settings reset to defaults" }, { "Could not reset settings" })
            }
        }
      },
    )
  }

  if (showClearCacheDialog) {
    ClearCacheDialog(
      onDismiss = { showClearCacheDialog = false },
      onConfirm = {
        showClearCacheDialog = false
        scope.launch {
          withContext(Dispatchers.IO) {
            FrameImageCache.clearCache(context)
            radarCacheDao.clearAll()
          }
          updateCacheSize()
          statusToast = "Cleared artwork and Radar caches"
        }
      },
    )
  }

  if (showTmdbDialog) TmdbDialog { showTmdbDialog = false }
  if (showOpenSubtitlesDialog) OpenSubtitlesDialog { showOpenSubtitlesDialog = false }
}

@Composable
private fun SettingsItemRow(item: SettingsRowModel) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .then(
          if (item.checked != null) {
            Modifier.toggleable(item.checked, role = Role.Switch, onValueChange = { item.action() })
          } else {
            Modifier.clickable(onClick = item.action)
          },
        ).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(colors.primaryContainer.copy(alpha = 0.55f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        item.icon,
        contentDescription = null,
        modifier = Modifier.size(19.dp),
        tint = colors.primary,
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = item.title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = colors.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = item.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (item.checked != null) {
      Switch(checked = item.checked, onCheckedChange = null)
    } else {
      Icon(
        Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        tint = colors.onSurfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

internal enum class FrameSettingsSearchAction {
  OPEN_THEME_STUDIO,
  OPEN_MUSIC_SETTINGS,
  OPEN_AUDIO_PREFS,
  OPEN_VIDEO_FOLDERS,
  OPEN_PLAYER_PREFS,
  OPEN_DECODER_PREFS,
  OPEN_GESTURE_PREFS,
  OPEN_PLAYER_CONTROLS,
  OPEN_SUBTITLES_PREFS,
  OPEN_AI_SUBTITLES,
  OPEN_ADVANCED_PREFS,
  OPEN_ABOUT,
  TOGGLE_MUSIC_TAB,
  TOGGLE_RADAR_TAB,
  TOGGLE_AUTO_SCAN,
  TOGGLE_OFFLINE_MODE,
  DIALOG_TMDB,
  DIALOG_OPENSUBTITLES,
  DIALOG_CLEAR_CACHE,
  DIALOG_RESET_SETTINGS,
}

internal data class FrameSettingsCatalogEntry(
  val id: String,
  val title: String,
  val subtitle: String,
  val section: String,
  val keywords: List<String>,
  val action: FrameSettingsSearchAction,
)

internal object FrameSettingsSearchCatalog {
  val quickSuggestions: List<String> =
    listOf(
      "Music folders",
      "Visible sections",
      "Theme Studio",
      "Equalizer",
      "Subtitles",
      "Gestures",
      "Hardware decoding",
      "Backup",
      "TMDB",
    )

  val entries: List<FrameSettingsCatalogEntry> =
    listOf(
      FrameSettingsCatalogEntry(
        id = "theme_studio",
        title = "Theme Studio",
        subtitle = "Presets, Material You, colors, typography and navigation island",
        section = "Appearance",
        keywords = listOf("theme", "dark", "light", "amoled", "material you", "accent", "color", "font", "corners", "island", "liquid glass", "preset"),
        action = FrameSettingsSearchAction.OPEN_THEME_STUDIO,
      ),
      FrameSettingsCatalogEntry(
        id = "show_music_tab",
        title = "Show Music tab",
        subtitle = "Show Music in the navigation island and allow audio playback",
        section = "Navigation",
        keywords = listOf("music", "tab", "navigation", "hide", "show"),
        action = FrameSettingsSearchAction.TOGGLE_MUSIC_TAB,
      ),
      FrameSettingsCatalogEntry(
        id = "show_radar_tab",
        title = "Show Radar tab",
        subtitle = "Show Radar discovery in the navigation island",
        section = "Navigation",
        keywords = listOf("radar", "discover", "tab", "navigation", "hide", "show"),
        action = FrameSettingsSearchAction.TOGGLE_RADAR_TAB,
      ),
      FrameSettingsCatalogEntry(
        id = "music_source_folders",
        title = "Music source folders",
        subtitle = "Choose which folders Frame scans and plays local music from",
        section = "Music",
        keywords = listOf("music", "folders", "source", "library", "scan", "rescan", "local", "songs"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_visible_sections",
        title = "Visible Music sections",
        subtitle = "Show or hide Songs, Albums, Artists, Playlists and Folders tabs",
        section = "Music",
        keywords = listOf("music", "sections", "tabs", "songs", "albums", "artists", "playlists", "folders", "hide", "visibility"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_playback_extras",
        title = "Crossfade, gapless, lyrics & music theme",
        subtitle = "Gapless playback, crossfade, MusicBrainz, cover art, lyrics and widgets",
        section = "Music",
        keywords = listOf("music", "crossfade", "gapless", "lyrics", "musicbrainz", "cover art", "widget", "ambient", "artwork"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "audio_engine",
        title = "Audio engine & equalizer",
        subtitle = "Track languages, output driver, spatial audio and equalizer",
        section = "Music",
        keywords = listOf("audio", "equalizer", "eq", "autoeq", "passthrough", "spatial", "output", "volume", "normalization"),
        action = FrameSettingsSearchAction.OPEN_AUDIO_PREFS,
      ),
      FrameSettingsCatalogEntry(
        id = "video_folders",
        title = "Video source folders",
        subtitle = "Choose and exclude folders for movies and TV shows",
        section = "Video library",
        keywords = listOf("video", "folders", "movies", "shows", "exclude", "library", "storage"),
        action = FrameSettingsSearchAction.OPEN_VIDEO_FOLDERS,
      ),
      FrameSettingsCatalogEntry(
        id = "auto_scan",
        title = "Auto-refresh library",
        subtitle = "Check video source folders when returning to Frame",
        section = "Video library",
        keywords = listOf("scan", "refresh", "auto", "library", "launch"),
        action = FrameSettingsSearchAction.TOGGLE_AUTO_SCAN,
      ),
      FrameSettingsCatalogEntry(
        id = "player_behavior",
        title = "Player behavior",
        subtitle = "Resume, next episode, speed and picture-in-picture",
        section = "Playback & controls",
        keywords = listOf("player", "resume", "pip", "picture in picture", "speed", "autoplay", "orientation", "background"),
        action = FrameSettingsSearchAction.OPEN_PLAYER_PREFS,
      ),
      FrameSettingsCatalogEntry(
        id = "video_decoding",
        title = "Video & decoding",
        subtitle = "Hardware decoding, HDR and shaders",
        section = "Playback & controls",
        keywords = listOf("decoder", "hardware", "hwdec", "hdr", "vulkan", "gpu", "shader", "anime4k", "deband"),
        action = FrameSettingsSearchAction.OPEN_DECODER_PREFS,
      ),
      FrameSettingsCatalogEntry(
        id = "gestures",
        title = "Gestures",
        subtitle = "Page swipes, seeking, volume and brightness",
        section = "Playback & controls",
        keywords = listOf("gestures", "swipe", "double tap", "seek", "brightness", "volume", "haptics"),
        action = FrameSettingsSearchAction.OPEN_GESTURE_PREFS,
      ),
      FrameSettingsCatalogEntry(
        id = "player_controls",
        title = "Player controls",
        subtitle = "Portrait and landscape overlay buttons",
        section = "Playback & controls",
        keywords = listOf("controls", "buttons", "layout", "overlay", "portrait", "landscape"),
        action = FrameSettingsSearchAction.OPEN_PLAYER_CONTROLS,
      ),
      FrameSettingsCatalogEntry(
        id = "subtitles",
        title = "Subtitles",
        subtitle = "Font, language, styling, position and timing",
        section = "Subtitles & metadata",
        keywords = listOf("subtitles", "captions", "font", "language", "delay", "ass", "srt"),
        action = FrameSettingsSearchAction.OPEN_SUBTITLES_PREFS,
      ),
      FrameSettingsCatalogEntry(
        id = "ai_subtitles",
        title = "AI subtitles",
        subtitle = "Speech recognition and subtitle translation",
        section = "Subtitles & metadata",
        keywords = listOf("ai", "translate", "translation", "speech", "stt", "whisper", "subtitles"),
        action = FrameSettingsSearchAction.OPEN_AI_SUBTITLES,
      ),
      FrameSettingsCatalogEntry(
        id = "tmdb",
        title = "TMDB",
        subtitle = "Connect API key for movie/TV metadata and Radar",
        section = "Subtitles & metadata",
        keywords = listOf("tmdb", "api", "key", "metadata", "posters", "radar"),
        action = FrameSettingsSearchAction.DIALOG_TMDB,
      ),
      FrameSettingsCatalogEntry(
        id = "opensubtitles",
        title = "OpenSubtitles",
        subtitle = "Add an API key or account for subtitle search",
        section = "Subtitles & metadata",
        keywords = listOf("opensubtitles", "subtitles", "api", "key", "account"),
        action = FrameSettingsSearchAction.DIALOG_OPENSUBTITLES,
      ),
      FrameSettingsCatalogEntry(
        id = "offline_mode",
        title = "Offline mode",
        subtitle = "Use cached artwork and metadata only",
        section = "Subtitles & metadata",
        keywords = listOf("offline", "network", "privacy", "cache"),
        action = FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE,
      ),
      FrameSettingsCatalogEntry(
        id = "cache",
        title = "Cache & storage",
        subtitle = "Clear cached artwork, movie details and Radar data",
        section = "Storage, backup & about",
        keywords = listOf("cache", "storage", "clear", "delete", "artwork", "space"),
        action = FrameSettingsSearchAction.DIALOG_CLEAR_CACHE,
      ),
      FrameSettingsCatalogEntry(
        id = "advanced",
        title = "Backup & mpv configuration",
        subtitle = "Export/import settings, mpv.conf and Lua scripts",
        section = "Storage, backup & about",
        keywords = listOf("backup", "export", "import", "restore", "mpv.conf", "input.conf", "lua", "logs", "advanced"),
        action = FrameSettingsSearchAction.OPEN_ADVANCED_PREFS,
      ),
      FrameSettingsCatalogEntry(
        id = "reset",
        title = "Reset settings",
        subtitle = "Restore default playback and appearance settings",
        section = "Storage, backup & about",
        keywords = listOf("reset", "defaults", "restore", "factory"),
        action = FrameSettingsSearchAction.DIALOG_RESET_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "about",
        title = "About Frame",
        subtitle = "Version, software updates and open-source licenses",
        section = "Storage, backup & about",
        keywords = listOf("about", "version", "update", "updates", "licenses", "github"),
        action = FrameSettingsSearchAction.OPEN_ABOUT,
      ),
    )

  fun search(rawQuery: String): List<FrameSettingsCatalogEntry> {
    val q = rawQuery.trim()
    if (q.isEmpty()) return emptyList()
    val tokens = q.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return entries
      .mapNotNull { entry ->
        val titleLower = entry.title.lowercase()
        val subtitleLower = entry.subtitle.lowercase()
        val sectionLower = entry.section.lowercase()
        val keywordsLower = entry.keywords.map { it.lowercase() }
        val allTokensMatch =
          tokens.all { token ->
            titleLower.contains(token) ||
              subtitleLower.contains(token) ||
              sectionLower.contains(token) ||
              keywordsLower.any { it.contains(token) }
          }
        if (!allTokensMatch) return@mapNotNull null
        val score =
          when {
            titleLower == q.lowercase() -> 100
            titleLower.startsWith(q.lowercase()) -> 80
            titleLower.contains(q.lowercase()) -> 60
            keywordsLower.any { it == q.lowercase() } -> 50
            sectionLower.contains(q.lowercase()) -> 30
            else -> 20
          }
        entry to score
      }.sortedByDescending { it.second }
      .map { it.first }
  }
}

private val ReachablePlayerSettingsScreens: Set<Screen> =
  setOf(
    PlayerPreferencesScreen,
    DecoderPreferencesScreen,
    AudioPreferencesScreen,
    GesturePreferencesScreen,
    PlayerControlsPreferencesScreen,
    SubtitlesPreferencesScreen,
    AiIntegrationScreen,
    LiquidGlassPreferencesScreen,
    AdvancedPreferencesScreen,
  )

@Serializable
object FrameSettingsSearchScreen : Screen {
  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val transition = LocalNavAnimatedContentScope.current.transition
    var requestedFocus by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(transition) {
      if (!requestedFocus) {
        snapshotFlow { transition.currentState }.first { it == EnterExitState.Visible }
        runCatching { focusRequester.requestFocus() }
        requestedFocus = true
      }
    }

    val framePrefs = koinInject<FramePreferences>()
    val radarCacheDao = koinInject<RadarCacheDao>()
    val settingsManager = koinInject<app.gyrolet.mpvrx.preferences.SettingsManager>()
    val showMusicTab by framePrefs.showMusicTab.collectAsState()
    val showRadarTab by framePrefs.showRadarTab.collectAsState()
    val autoScan by framePrefs.autoScanOnLaunch.collectAsState()
    val offlineOnly by framePrefs.offlineModeOnly.collectAsState()

    var query by rememberSaveable { mutableStateOf("") }
    var showTmdbDialog by rememberSaveable { mutableStateOf(false) }
    var showOpenSubtitlesDialog by rememberSaveable { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val frameMatches = remember(query) { FrameSettingsSearchCatalog.search(query) }
    val engineMatches =
      remember(query, resources) {
        if (query.trim().length < 2) {
          emptyList()
        } else {
          SearchablePreferences
            .search(
              query = query.trim(),
              screens = ReachablePlayerSettingsScreens,
              getStringRes = resources::getString,
            ).take(24)
        }
      }

    fun checkedStateFor(action: FrameSettingsSearchAction): Boolean? =
      when (action) {
        FrameSettingsSearchAction.TOGGLE_MUSIC_TAB -> showMusicTab
        FrameSettingsSearchAction.TOGGLE_RADAR_TAB -> showRadarTab
        FrameSettingsSearchAction.TOGGLE_AUTO_SCAN -> autoScan
        FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE -> offlineOnly
        else -> null
      }

    fun handleFrameAction(action: FrameSettingsSearchAction) {
      when (action) {
        FrameSettingsSearchAction.OPEN_THEME_STUDIO -> {
          keyboard?.hide()
          backStack.navigateTo(FrameThemeStudioScreen)
        }
        FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS -> {
          keyboard?.hide()
          backStack.navigateTo(FrameMusicSettingsScreen)
        }
        FrameSettingsSearchAction.OPEN_AUDIO_PREFS -> {
          keyboard?.hide()
          backStack.navigateTo(AudioPreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_VIDEO_FOLDERS -> {
          keyboard?.hide()
          backStack.navigateTo(FrameSourceFoldersScreen)
        }
        FrameSettingsSearchAction.OPEN_PLAYER_PREFS -> {
          keyboard?.hide()
          backStack.navigateTo(PlayerPreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_DECODER_PREFS -> {
          keyboard?.hide()
          backStack.navigateTo(DecoderPreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_GESTURE_PREFS -> {
          keyboard?.hide()
          backStack.navigateTo(GesturePreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_PLAYER_CONTROLS -> {
          keyboard?.hide()
          backStack.navigateTo(PlayerControlsPreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_SUBTITLES_PREFS -> {
          keyboard?.hide()
          backStack.navigateTo(SubtitlesPreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_AI_SUBTITLES -> {
          keyboard?.hide()
          backStack.navigateTo(AiIntegrationScreen)
        }
        FrameSettingsSearchAction.OPEN_ADVANCED_PREFS -> {
          keyboard?.hide()
          backStack.navigateTo(AdvancedPreferencesScreen)
        }
        FrameSettingsSearchAction.OPEN_ABOUT -> {
          keyboard?.hide()
          backStack.navigateTo(AboutScreen)
        }
        FrameSettingsSearchAction.TOGGLE_MUSIC_TAB -> framePrefs.showMusicTab.set(!showMusicTab)
        FrameSettingsSearchAction.TOGGLE_RADAR_TAB -> framePrefs.showRadarTab.set(!showRadarTab)
        FrameSettingsSearchAction.TOGGLE_AUTO_SCAN -> framePrefs.autoScanOnLaunch.set(!autoScan)
        FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE -> framePrefs.offlineModeOnly.set(!offlineOnly)
        FrameSettingsSearchAction.DIALOG_TMDB -> {
          keyboard?.hide()
          showTmdbDialog = true
        }
        FrameSettingsSearchAction.DIALOG_OPENSUBTITLES -> {
          keyboard?.hide()
          showOpenSubtitlesDialog = true
        }
        FrameSettingsSearchAction.DIALOG_CLEAR_CACHE -> {
          keyboard?.hide()
          showClearCacheDialog = true
        }
        FrameSettingsSearchAction.DIALOG_RESET_SETTINGS -> {
          keyboard?.hide()
          showResetDialog = true
        }
      }
    }

    val colors = MaterialTheme.colorScheme
    Scaffold(
      topBar = {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
              .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = {
              keyboard?.hide()
              backStack.popSafely()
            },
          ) {
            Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
          }
          Surface(
            modifier = Modifier.weight(1f).height(48.dp).settingsSearchSurfaceTransition(),
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
          ) {
            Row(
              modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.RoundedFilled.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
              BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = "Search settings" },
                singleLine = true,
                cursorBrush = SolidColor(colors.primary),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                  Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                      Text(
                        text = "Search settings",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    inner()
                  }
                },
              )
              if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.RoundedFilled.Close, contentDescription = "Clear search", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!statusMessage.isNullOrBlank()) {
          item(key = "search_status") {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.primaryContainer) {
              Text(
                text = statusMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
              )
            }
          }
        }

        if (query.isBlank()) {
          item(key = "suggestions_header") {
            Text(
              text = "Common settings",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = colors.primary,
              modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
          }
          item(key = "suggestions_chips") {
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FrameSettingsSearchCatalog.quickSuggestions.forEach { suggestion ->
                Surface(
                  onClick = { query = suggestion },
                  shape = CircleShape,
                  color = colors.surfaceContainerHigh,
                ) {
                  Text(
                    text = suggestion,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                  )
                }
              }
            }
          }
        } else if (frameMatches.isEmpty() && engineMatches.isEmpty()) {
          item(key = "no_matches") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.RoundedFilled.Search,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(40.dp),
              )
              Text(
                text = "No settings found for \"${query.trim()}\"",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
              )
              Text(
                text = "Try searching for folders, sections, equalizer, subtitles, gestures, or theme.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
              )
            }
          }
        } else {
          if (frameMatches.isNotEmpty()) {
            item(key = "frame_results_header") {
              Text(
                text = "Frame settings",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
              )
            }
            items(frameMatches, key = { "frame_${it.id}" }) { entry ->
              val checked = checkedStateFor(entry.action)
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainerLow,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                      if (checked != null) {
                        Modifier.toggleable(checked, role = Role.Switch, onValueChange = { handleFrameAction(entry.action) })
                      } else {
                        Modifier.clickable { handleFrameAction(entry.action) }
                      },
                    ),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = entry.title,
                      style = MaterialTheme.typography.bodyLarge,
                      fontWeight = FontWeight.Medium,
                      color = colors.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = entry.subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = colors.onSurfaceVariant,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = entry.section,
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.primary,
                    )
                  }
                  if (checked != null) {
                    Switch(checked = checked, onCheckedChange = null)
                  } else {
                    Icon(
                      Icons.RoundedFilled.ChevronRight,
                      contentDescription = null,
                      tint = colors.onSurfaceVariant.copy(alpha = 0.72f),
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }

          if (engineMatches.isNotEmpty()) {
            item(key = "player_results_header") {
              Text(
                text = "Player & engine options",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                modifier = Modifier.padding(start = 4.dp, top = if (frameMatches.isNotEmpty()) 8.dp else 2.dp),
              )
            }
            itemsIndexed(
              items = engineMatches,
              key = { index, result ->
                "engine_${index}_${result.preference.screen}_${result.preference.titleRes ?: result.preference.title}"
              },
            ) { _, result ->
              val pref = result.preference
              val title = pref.titleRes?.let(resources::getString) ?: pref.title.orEmpty()
              val summary = pref.summaryRes?.let(resources::getString) ?: pref.summary
              Surface(
                onClick = {
                  keyboard?.hide()
                  SettingsSearchNavigation.open(pref)
                  backStack.navigateTo(pref.screen)
                },
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainerLow,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = title,
                      style = MaterialTheme.typography.bodyLarge,
                      fontWeight = FontWeight.Medium,
                      color = colors.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (!summary.isNullOrBlank()) {
                      Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = pref.category,
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.primary,
                    )
                  }
                  Icon(
                    Icons.RoundedFilled.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    if (showTmdbDialog) TmdbDialog { showTmdbDialog = false }
    if (showOpenSubtitlesDialog) OpenSubtitlesDialog { showOpenSubtitlesDialog = false }
    if (showClearCacheDialog) {
      ClearCacheDialog(
        onDismiss = { showClearCacheDialog = false },
        onConfirm = {
          showClearCacheDialog = false
          scope.launch {
            withContext(Dispatchers.IO) {
              FrameImageCache.clearCache(context)
              radarCacheDao.clearAll()
            }
            statusMessage = "Cleared artwork and Radar caches"
          }
        },
      )
    }
    if (showResetDialog) {
      ResetSettingsDialog(
        onDismiss = { showResetDialog = false },
        onConfirm = {
          showResetDialog = false
          scope.launch {
            statusMessage =
              withContext(Dispatchers.IO) {
                runCatching { settingsManager.resetSettings() }.fold({ "Settings reset to defaults" }, { "Could not reset settings" })
              }
          }
        },
      )
    }
  }
}

@Composable
private fun ResetSettingsDialog(
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Reset settings?") },
    text = { Text("Restore default playback and appearance settings. Your library, history, service credentials and player configuration files are kept.") },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = { TextButton(onClick = onConfirm) { Text("Reset") } },
  )
}

@Composable
private fun ClearCacheDialog(
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Clear cache?") },
    text = { Text("Remove cached artwork, movie and series details, and Radar pages. Frame can fetch them again when online.") },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = { TextButton(onClick = onConfirm) { Text("Clear") } },
  )
}

@Composable
internal fun TmdbDialog(onClose: () -> Unit) {
  val framePrefs = koinInject<FramePreferences>()
  var keyDraft by rememberSaveable { mutableStateOf(framePrefs.tmdbApiKey.get()) }
  AlertDialog(
    onDismissRequest = { onClose() },
    title = { Text("TMDB Metadata Service") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Enter your TMDB v3 API key or v4 Read Access Token. Stored locally on your device only.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ApiKeyGuide(tmdb = true)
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
        onClose()
      }) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = { onClose() }) { Text("Cancel") } },
  )
}

@Composable
internal fun OpenSubtitlesDialog(onClose: () -> Unit) {
  val framePrefs = koinInject<FramePreferences>()
  val subPrefs = koinInject<SubtitlesPreferences>()
  var apiKeyDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesApiKey.get()) }
  var userDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesUsername.get()) }
  var passDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesPassword.get()) }
  var langsDraft by rememberSaveable { mutableStateOf(subPrefs.subtitleSearchLanguages.get().joinToString(",")) }
  var v3Draft by rememberSaveable { mutableStateOf(framePrefs.enableOpenSubtitlesV3Fallback.get()) }

  AlertDialog(
    onDismissRequest = { onClose() },
    title = { Text("OpenSubtitles Provider") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Enter your OpenSubtitles.com API key. You can also sign in with your account.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ApiKeyGuide(tmdb = false)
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
        onClose()
      }) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = { onClose() }) { Text("Cancel") } },
  )
}

@Composable
private fun ApiKeyGuide(tmdb: Boolean) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  TextButton(onClick = { expanded = !expanded }) { Text("How to get an API key?") }
  if (expanded) {
    val context = LocalContext.current
    val links =
      if (tmdb) {
        listOf(
          "Create a TMDB account" to "https://www.themoviedb.org/signup",
          "Open API settings" to "https://www.themoviedb.org/settings/api",
        )
      } else {
        listOf(
          "Create an OpenSubtitles account" to "https://www.opensubtitles.com/en/users/sign_up",
          "Manage API consumers" to "https://www.opensubtitles.com/en/consumers",
          "API documentation" to "https://opensubtitles.stoplight.io/docs/opensubtitles-api",
        )
      }
    for ((label, url) in links) TextButton(onClick = { context.openFrameLink(url) }) { Text(label) }
    Text(
      if (tmdb) {
        "Request API access in your account settings. Copy the v3 API key or v4 Read Access Token here."
      } else {
        "Create an API consumer if needed, then copy its API key here. Username and password are optional account credentials."
      },
      style = MaterialTheme.typography.bodySmall,
    )
  }
}

internal fun android.content.Context.openFrameLink(url: String) {
  try {
    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
  } catch (_: android.content.ActivityNotFoundException) {
    android.widget.Toast.makeText(this, "No browser available", android.widget.Toast.LENGTH_SHORT).show()
  } catch (_: SecurityException) {
    android.widget.Toast.makeText(this, "Could not open this link", android.widget.Toast.LENGTH_SHORT).show()
  }
}
