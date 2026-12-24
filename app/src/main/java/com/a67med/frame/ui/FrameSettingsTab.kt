/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.lifecycle.viewmodel.compose.viewModel
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.SettingsManager
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.Preference
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.MediaPlayerWidget
import app.gyrolet.mpvrx.ui.preferences.AboutScreen
import app.gyrolet.mpvrx.ui.preferences.AdvancedPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.AiIntegrationScreen
import app.gyrolet.mpvrx.ui.preferences.AudioPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.DecoderPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.GesturePreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerControlsPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.SearchablePreferences
import app.gyrolet.mpvrx.ui.preferences.SettingsSearchNavigation
import app.gyrolet.mpvrx.ui.preferences.SubtitlesPreferencesScreen
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.update.UpdateViewModel
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.RadarCacheDao
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameVideoWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private data class SettingsRowModel(
  val icon: AppIcon,
  val title: String,
  val subtitle: String,
  val checked: Boolean? = null,
  val action: () -> Unit,
)

/**
 * Everything a Settings entry can do, shared by the tab and its search so both always show the same
 * state and run the same code. [dialog] is the open dialog, if any; [FrameSettingsDialogs] shows it.
 */
private class FrameSettingsController(
  private val framePrefs: FramePreferences,
  private val open: (Screen) -> Unit,
  private val checkForUpdates: () -> Unit,
  private val dialogState: MutableState<FrameSettingsSearchAction?>,
) {
  var dialog by dialogState
  var status by mutableStateOf<String?>(null)
  var cacheVersion by mutableIntStateOf(0)

  @Composable
  fun checked(action: FrameSettingsSearchAction): Boolean? = toggle(action)?.collectAsState()?.value

  private fun toggle(action: FrameSettingsSearchAction): Preference<Boolean>? =
    when (action) {
      FrameSettingsSearchAction.TOGGLE_SCROLL_AWARE_NAV -> framePrefs.scrollAwareNavigation
      FrameSettingsSearchAction.TOGGLE_MUSIC_TAB -> framePrefs.showMusicTab
      FrameSettingsSearchAction.TOGGLE_RADAR_TAB -> framePrefs.showRadarTab
      FrameSettingsSearchAction.TOGGLE_DYNAMIC_ALBUM_COLORS -> framePrefs.musicDynamicAlbumColors
      FrameSettingsSearchAction.TOGGLE_AUTO_SCAN -> framePrefs.autoScanOnLaunch
      FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE -> framePrefs.offlineModeOnly
      else -> null
    }

  fun perform(action: FrameSettingsSearchAction) {
    val screen =
      when (action) {
        FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS -> FrameGeneralSettingsScreen
        FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS -> FrameMusicSettingsScreen
        FrameSettingsSearchAction.OPEN_AUDIO_PREFS -> AudioPreferencesScreen
        FrameSettingsSearchAction.OPEN_VIDEO_FOLDERS -> FrameSourceFoldersScreen
        FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES -> FrameHiddenMoviesScreen
        FrameSettingsSearchAction.OPEN_PLAYER_PREFS -> PlayerPreferencesScreen
        FrameSettingsSearchAction.OPEN_DECODER_PREFS -> DecoderPreferencesScreen
        FrameSettingsSearchAction.OPEN_GESTURE_PREFS -> GesturePreferencesScreen
        FrameSettingsSearchAction.OPEN_PLAYER_CONTROLS -> PlayerControlsPreferencesScreen
        FrameSettingsSearchAction.OPEN_SUBTITLES_PREFS -> SubtitlesPreferencesScreen
        FrameSettingsSearchAction.OPEN_AI_SUBTITLES -> AiIntegrationScreen
        FrameSettingsSearchAction.OPEN_ADVANCED_PREFS -> AdvancedPreferencesScreen
        FrameSettingsSearchAction.OPEN_ABOUT -> AboutScreen
        FrameSettingsSearchAction.CHECK_FOR_UPDATES -> return checkForUpdates()
        FrameSettingsSearchAction.TOGGLE_SCROLL_AWARE_NAV,
        FrameSettingsSearchAction.TOGGLE_MUSIC_TAB,
        FrameSettingsSearchAction.TOGGLE_RADAR_TAB,
        FrameSettingsSearchAction.TOGGLE_DYNAMIC_ALBUM_COLORS,
        FrameSettingsSearchAction.TOGGLE_AUTO_SCAN,
        FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE,
        -> {
          toggle(action)?.let { it.set(!it.get()) }
          return
        }
        FrameSettingsSearchAction.DIALOG_TMDB,
        FrameSettingsSearchAction.DIALOG_OPENSUBTITLES,
        FrameSettingsSearchAction.DIALOG_CLEAR_CACHE,
        FrameSettingsSearchAction.DIALOG_RESET_SETTINGS,
        -> {
          dialog = action
          return
        }
      }
    open(screen)
  }
}

@Composable
private fun rememberFrameSettingsController(): FrameSettingsController {
  val activity = LocalActivity.current as? ComponentActivity
  val backStack = LocalBackStack.current
  val framePrefs = koinInject<FramePreferences>()
  // The update sheet belongs to the activity and opens over whatever screen is showing.
  val updates: UpdateViewModel? =
    if (BuildConfig.ENABLE_UPDATE_FEATURE && activity != null) viewModel(activity) else null
  val dialog = rememberSaveable { mutableStateOf<FrameSettingsSearchAction?>(null) }
  return remember(framePrefs, backStack, updates) {
    FrameSettingsController(
      framePrefs = framePrefs,
      open = { backStack.navigateTo(it) },
      checkForUpdates = { updates?.checkForUpdate(manual = true) },
      dialogState = dialog,
    )
  }
}

@Composable
private fun FrameSettingsDialogs(controller: FrameSettingsController) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val radarCacheDao = koinInject<RadarCacheDao>()
  val settingsManager = koinInject<SettingsManager>()

  LaunchedEffect(controller.status) {
    if (controller.status != null) {
      delay(SETTINGS_STATUS_MS)
      controller.status = null
    }
  }

  val close = { controller.dialog = null }
  when (controller.dialog) {
    FrameSettingsSearchAction.DIALOG_TMDB -> TmdbDialog(onClose = close)
    FrameSettingsSearchAction.DIALOG_OPENSUBTITLES -> OpenSubtitlesDialog(onClose = close)
    FrameSettingsSearchAction.DIALOG_CLEAR_CACHE ->
      ClearCacheDialog(
        onDismiss = close,
        onConfirm = {
          close()
          scope.launch {
            withContext(Dispatchers.IO) {
              FrameImageCache.clearCache(context)
              radarCacheDao.clearAll()
            }
            controller.cacheVersion++
            controller.status = "Cleared artwork and Radar caches"
          }
        },
      )
    FrameSettingsSearchAction.DIALOG_RESET_SETTINGS ->
      ResetSettingsDialog(
        onDismiss = close,
        onConfirm = {
          close()
          scope.launch {
            controller.status =
              withContext(Dispatchers.IO) { runCatching { settingsManager.resetSettings() } }
                .fold({ "Settings reset to defaults" }, { "Could not reset settings" })
            FrameVideoWidgetUpdater.requestUpdateAll(context)
            MediaPlayerWidget.requestUpdate(context)
          }
        },
      )
    else -> Unit
  }
}

private const val SETTINGS_STATUS_MS = 4_000L

@Composable
fun FrameSettingsTab(
  bottomContentPadding: Dp,
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val frameColors = FrameTheme.colors
  val framePrefs = koinInject<FramePreferences>()
  val appearancePrefs = koinInject<AppearancePreferences>()
  val libraryDao = koinInject<LibraryDao>()
  val radarCacheDao = koinInject<RadarCacheDao>()
  val recovery = koinInject<app.gyrolet.mpvrx.database.repository.SecureFolderRepository>()
  val controller = rememberFrameSettingsController()

  val appTheme by appearancePrefs.appTheme.collectAsState()
  val hiddenMovieCount by remember(libraryDao) { libraryDao.observeHiddenMovieCount() }.collectAsState(initial = 0)
  val navBarStyle by framePrefs.navBarStyle.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val osApiKey by framePrefs.openSubtitlesApiKey.collectAsState()
  val headingScale by framePrefs.headingScale.collectAsState()

  var cacheSizes by remember { mutableStateOf<Pair<Long, Long>?>(null) }
  var pendingRecovery by remember { mutableStateOf(0) }
  var showRecoveryDialog by remember { mutableStateOf(false) }

  LaunchedEffect(controller.cacheVersion) {
    cacheSizes = withContext(Dispatchers.IO) { FrameImageCache.sizeBytes(context) } to radarCacheDao.sizeBytes()
  }
  LaunchedEffect(recovery) { pendingRecovery = recovery.pending(context) }

  /** What an entry is currently set to, where that says more than its fixed description. */
  fun currentValue(action: FrameSettingsSearchAction): String? =
    when (action) {
      FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS -> {
        val theme =
          when (appTheme) {
            AppTheme.FrameBrand -> "Frame"
            AppTheme.Frame -> "Frame Black"
            AppTheme.Dynamic -> "Material You"
          }
        val navigation = if (navBarStyle == FrameNavBarStyle.NAVIGATION_ISLAND) "Navigation Island" else "Navigation Bar"
        "$theme · $navigation · tabs and scale"
      }
      FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES ->
        when (hiddenMovieCount) {
          0 -> "No hidden movies"
          1 -> "1 hidden movie · restore anytime"
          else -> "$hiddenMovieCount hidden movies · restore anytime"
        }
      FrameSettingsSearchAction.DIALOG_TMDB -> if (tmdbKey.isBlank()) null else "API key saved"
      FrameSettingsSearchAction.DIALOG_OPENSUBTITLES -> if (osApiKey.isBlank()) null else "API key saved"
      FrameSettingsSearchAction.DIALOG_CLEAR_CACHE ->
        cacheSizes?.let { (artwork, radar) ->
          "Artwork ${Formatter.formatShortFileSize(context, artwork)} · Radar ${Formatter.formatShortFileSize(context, radar)}"
        }
      FrameSettingsSearchAction.CHECK_FOR_UPDATES -> "Frame ${BuildConfig.VERSION_NAME} is installed"
      else -> null
    }

  val sections =
    FrameSettingsSearchCatalog.sections.map { (title, entries) ->
      val rows =
        entries.map { entry ->
          SettingsRowModel(
            icon = requireNotNull(entry.icon),
            title = entry.title,
            subtitle = currentValue(entry.action) ?: entry.subtitle,
            checked = controller.checked(entry.action),
            action = { controller.perform(entry.action) },
          )
        }
      if (title == FrameSettingsSearchCatalog.STORAGE && pendingRecovery > 0) {
        title to (
          listOf(
            SettingsRowModel(
              icon = Icons.RoundedFilled.Refresh,
              title = "Recover private media",
              subtitle = "$pendingRecovery remaining from a previous version",
              action = { showRecoveryDialog = true },
            ),
          ) + rows
        )
      } else {
        title to rows
      }
    }

  val reduceMotion = AppMotion.shouldReduceMotion()
  val searchInteractions = remember { MutableInteractionSource() }

  Scaffold(
    containerColor = frameColors.background,
    contentWindowInsets = WindowInsets(0),
    topBar = {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Settings",
          style = MaterialTheme.typography.headlineSmall.let { it.copy(fontSize = it.fontSize * headingScale) },
          fontWeight = FontWeight.SemiBold,
          color = frameColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Surface(
          onClick = { backStack.navigateTo(FrameSettingsSearchScreen) },
          interactionSource = searchInteractions,
          modifier =
            Modifier
              .size(44.dp)
              .settingsSearchSurfaceTransition()
              .appPressFeedback(searchInteractions, pressedScale = 0.92f, reduceMotion = reduceMotion),
          shape = CircleShape,
          color = frameColors.surfacePanel,
          border = BorderStroke(1.dp, frameColors.borderSubtle),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.RoundedFilled.Search,
              contentDescription = "Search settings",
              tint = frameColors.iconPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomContentPadding + 20.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      controller.status?.let { status ->
        item(key = "status_toast") {
          Surface(
            shape = FrameRadius.CardShape,
            color = frameColors.selectedCapsule,
            border = BorderStroke(1.dp, frameColors.borderSubtle),
          ) {
            Text(
              status,
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textPrimary,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            )
          }
        }
      }

      sections.forEach { (title, rows) ->
        item(key = title) {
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
              Column {
                rows.forEachIndexed { index, item ->
                  if (index > 0) {
                    FrameDivider(modifier = Modifier.padding(start = 58.dp, end = 14.dp))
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

  FrameSettingsDialogs(controller)
}

@Composable
private fun SettingsItemRow(item: SettingsRowModel) {
  val frameColors = FrameTheme.colors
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
        ).padding(horizontal = 14.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(34.dp)
          .clip(RoundedCornerShape(9.dp))
          .background(frameColors.surfaceSecondary),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        item.icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = frameColors.iconPrimary,
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = item.title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = frameColors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = item.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (item.checked != null) {
      FrameSwitch(checked = item.checked, onCheckedChange = null)
    } else {
      Icon(
        Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        tint = frameColors.textSecondary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

internal enum class FrameSettingsSearchAction {
  OPEN_GENERAL_SETTINGS,
  OPEN_MUSIC_SETTINGS,
  OPEN_AUDIO_PREFS,
  OPEN_VIDEO_FOLDERS,
  OPEN_HIDDEN_MOVIES,
  OPEN_PLAYER_PREFS,
  OPEN_DECODER_PREFS,
  OPEN_GESTURE_PREFS,
  OPEN_PLAYER_CONTROLS,
  OPEN_SUBTITLES_PREFS,
  OPEN_AI_SUBTITLES,
  OPEN_ADVANCED_PREFS,
  OPEN_ABOUT,
  CHECK_FOR_UPDATES,
  TOGGLE_SCROLL_AWARE_NAV,
  TOGGLE_MUSIC_TAB,
  TOGGLE_RADAR_TAB,
  TOGGLE_DYNAMIC_ALBUM_COLORS,
  TOGGLE_AUTO_SCAN,
  TOGGLE_OFFLINE_MODE,
  DIALOG_TMDB,
  DIALOG_OPENSUBTITLES,
  DIALOG_CLEAR_CACHE,
  DIALOG_RESET_SETTINGS,
}

/** One setting. With an [icon] it is a row of the Settings tab; without, search leads to where it lives. */
internal data class FrameSettingsCatalogEntry(
  val id: String,
  val title: String,
  val subtitle: String,
  val section: String,
  val keywords: List<String>,
  val action: FrameSettingsSearchAction,
  val icon: AppIcon? = null,
)

internal object FrameSettingsSearchCatalog {
  val quickSuggestions: List<String> =
    listOf(
      "Frame",
      "Frame Black",
      "Material You",
      "Hidden Movies",
      "Navigation",
      "AI subtitles",
      "Music folders",
      "Equalizer",
      "TMDB",
    )

  private const val GENERAL = "General"
  private const val LIBRARY = "Library"
  private const val PLAYBACK = "Playback"
  private const val SUBTITLES = "Subtitles"
  const val STORAGE = "Storage & backup"
  private const val ABOUT = "About"

  // Sections, and the rows inside them, appear in the Settings tab in this order.
  val entries: List<FrameSettingsCatalogEntry> =
    listOf(
      FrameSettingsCatalogEntry(
        id = "general",
        title = "Appearance & navigation",
        subtitle = "Theme, navigation style, visible tabs and interface scale",
        section = GENERAL,
        keywords = listOf("display", "look"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
        icon = Icons.RoundedFilled.Palette,
      ),
      FrameSettingsCatalogEntry(
        id = "appearance_mode",
        title = "Appearance (Frame, Frame Black & Material You)",
        subtitle = "Switch between Frame, Frame Black AMOLED, and dynamic Material You accents",
        section = "General · Appearance & navigation",
        keywords = listOf("appearance", "theme", "frame", "frame black", "amber", "amoled", "dark", "material you", "dynamic", "color", "accent"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "navigation_style",
        title = "Navigation Bar & Navigation Island",
        subtitle = "Choose standard bottom bar or floating Navigation Island with live preview",
        section = "General · Appearance & navigation",
        keywords = listOf("navigation", "bar", "island", "bottom", "tabs", "style", "preview"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "navigation_indicator_style",
        title = "Active indicator style",
        subtitle = "Choose Moving Capsule, Icon Highlight, Dot, Underline, or Minimal indicator",
        section = "General · Appearance & navigation",
        keywords = listOf("navigation", "indicator", "active", "capsule", "highlight", "dot", "underline", "minimal", "bar", "island"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "scroll_aware_nav",
        title = "Scroll-aware navigation",
        subtitle = "Hide navigation and mini-player while scrolling down",
        section = "General · Appearance & navigation",
        keywords = listOf("scroll", "hide", "navigation", "mini player", "auto hide"),
        action = FrameSettingsSearchAction.TOGGLE_SCROLL_AWARE_NAV,
      ),
      FrameSettingsCatalogEntry(
        id = "show_music_tab",
        title = "Show Music tab",
        subtitle = "Keep the Music library accessible in navigation",
        section = "General · Appearance & navigation",
        keywords = listOf("music", "tab", "navigation", "hide", "show"),
        action = FrameSettingsSearchAction.TOGGLE_MUSIC_TAB,
      ),
      FrameSettingsCatalogEntry(
        id = "show_radar_tab",
        title = "Show Radar tab",
        subtitle = "Keep Radar discovery accessible in navigation",
        section = "General · Appearance & navigation",
        keywords = listOf("radar", "discover", "tab", "navigation", "hide", "show"),
        action = FrameSettingsSearchAction.TOGGLE_RADAR_TAB,
      ),
      FrameSettingsCatalogEntry(
        id = "interface_scale",
        title = "Interface scale",
        subtitle = "Adjust text and interface density across Frame",
        section = "General · Appearance & navigation",
        keywords = listOf("scale", "size", "font", "zoom", "display", "density"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "offline_mode",
        title = "Offline mode",
        subtitle = "Use only what is already downloaded: no artwork, details, subtitle or lyrics lookups",
        section = GENERAL,
        keywords = listOf("internet", "online", "offline", "network", "privacy", "cache"),
        action = FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE,
        icon = Icons.RoundedFilled.LinkOff,
      ),
      FrameSettingsCatalogEntry(
        id = "video_folders",
        title = "Video source folders",
        subtitle = "Choose and exclude folders for movies and TV shows",
        section = LIBRARY,
        keywords = listOf("video", "folders", "movies", "shows", "exclude", "library", "storage"),
        action = FrameSettingsSearchAction.OPEN_VIDEO_FOLDERS,
        icon = Icons.RoundedFilled.FolderOpen,
      ),
      FrameSettingsCatalogEntry(
        id = "music",
        title = "Music library & player",
        subtitle = "Source folders, visible sections, crossfade, lyrics and widgets",
        section = LIBRARY,
        keywords = listOf("songs", "audio"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
        icon = Icons.RoundedFilled.Audiotrack,
      ),
      FrameSettingsCatalogEntry(
        id = "music_source_folders",
        title = "Music source folders",
        subtitle = "Choose which folders Frame scans and plays local music from",
        section = "Library · Music",
        keywords = listOf("music", "folders", "source", "library", "scan", "rescan", "local", "songs"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_visible_sections",
        title = "Visible Music sections",
        subtitle = "Show or hide Songs, Albums, Artists, Playlists and Folders tabs",
        section = "Library · Music",
        keywords = listOf("music", "sections", "tabs", "songs", "albums", "artists", "playlists", "folders", "hide", "visibility"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_dynamic_album_colors",
        title = "Dynamic album colors",
        subtitle = "Tint full music player background with dark colors from album art",
        section = "Library · Music",
        keywords = listOf("music", "dynamic", "album", "colors", "gradient", "background", "now playing", "artwork"),
        action = FrameSettingsSearchAction.TOGGLE_DYNAMIC_ALBUM_COLORS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_playback_extras",
        title = "Crossfade, gapless, lyrics & music widgets",
        subtitle = "Gapless playback, crossfade, MusicBrainz, cover art, lyrics and widgets",
        section = "Library · Music",
        keywords = listOf("music", "crossfade", "gapless", "lyrics", "musicbrainz", "cover art", "widget"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "tmdb",
        title = "TMDB movie & TV details",
        subtitle = "Connect an API key for posters, details and Radar",
        section = LIBRARY,
        keywords = listOf("tmdb", "api", "key", "metadata", "posters", "radar"),
        action = FrameSettingsSearchAction.DIALOG_TMDB,
        icon = Icons.RoundedFilled.Movie,
      ),
      FrameSettingsCatalogEntry(
        id = "auto_scan",
        title = "Auto-refresh library",
        subtitle = "Check video source folders when returning to Frame",
        section = LIBRARY,
        keywords = listOf("scan", "refresh", "auto", "library", "launch"),
        action = FrameSettingsSearchAction.TOGGLE_AUTO_SCAN,
        icon = Icons.RoundedFilled.Refresh,
      ),
      FrameSettingsCatalogEntry(
        id = "hidden_movies",
        title = "Hidden movies",
        subtitle = "View and restore movies hidden from your Library",
        section = LIBRARY,
        keywords = listOf("hidden", "hide", "unhide", "restore", "movies", "library"),
        action = FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES,
        icon = Icons.RoundedFilled.VisibilityOff,
      ),
      FrameSettingsCatalogEntry(
        id = "player_behavior",
        title = "Player behavior",
        subtitle = "Resume, next episode, skipping, background play and picture-in-picture",
        section = PLAYBACK,
        keywords = listOf("skip intro", "next episode", "seek", "player", "resume", "pip", "picture in picture", "speed", "autoplay", "orientation", "background"),
        action = FrameSettingsSearchAction.OPEN_PLAYER_PREFS,
        icon = Icons.RoundedFilled.Slideshow,
      ),
      FrameSettingsCatalogEntry(
        id = "player_controls",
        title = "Player controls",
        subtitle = "Buttons, seekbar and status bar in portrait and landscape",
        section = PLAYBACK,
        keywords = listOf("seekbar", "status bar", "controls", "buttons", "layout", "overlay", "portrait", "landscape"),
        action = FrameSettingsSearchAction.OPEN_PLAYER_CONTROLS,
        icon = Icons.RoundedFilled.GridView,
      ),
      FrameSettingsCatalogEntry(
        id = "gestures",
        title = "Gestures",
        subtitle = "Seeking, volume, brightness and haptics",
        section = PLAYBACK,
        keywords = listOf("gestures", "swipe", "double tap", "seek", "brightness", "volume", "haptics"),
        action = FrameSettingsSearchAction.OPEN_GESTURE_PREFS,
        icon = Icons.RoundedFilled.Gesture,
      ),
      FrameSettingsCatalogEntry(
        id = "video_decoding",
        title = "Video & decoding",
        subtitle = "Hardware decoding, HDR, upscaling and motion interpolation",
        section = PLAYBACK,
        keywords = listOf("interpolation", "upscaling", "dolby vision", "decoder", "hardware", "hwdec", "hdr", "vulkan", "gpu", "shader", "anime4k", "deband"),
        action = FrameSettingsSearchAction.OPEN_DECODER_PREFS,
        icon = Icons.RoundedFilled.DeveloperBoard,
      ),
      FrameSettingsCatalogEntry(
        id = "audio_engine",
        title = "Audio & equalizer",
        subtitle = "Languages, output, volume boost, spatial audio and equalizer",
        section = PLAYBACK,
        keywords = listOf("audio", "equalizer", "eq", "autoeq", "passthrough", "spatial", "output", "volume", "normalization"),
        action = FrameSettingsSearchAction.OPEN_AUDIO_PREFS,
        icon = Icons.RoundedFilled.VolumeUp,
      ),
      FrameSettingsCatalogEntry(
        id = "subtitles",
        title = "Subtitles & styling",
        subtitle = "Font, language, size, position and timing",
        section = SUBTITLES,
        keywords = listOf("subtitles", "captions", "font", "language", "delay", "ass", "srt"),
        action = FrameSettingsSearchAction.OPEN_SUBTITLES_PREFS,
        icon = Icons.RoundedFilled.Subtitles,
      ),
      FrameSettingsCatalogEntry(
        id = "opensubtitles",
        title = "OpenSubtitles account",
        subtitle = "Add an API key or account to search subtitles online",
        section = SUBTITLES,
        keywords = listOf("opensubtitles", "subtitles", "api", "key", "account"),
        action = FrameSettingsSearchAction.DIALOG_OPENSUBTITLES,
        icon = Icons.RoundedFilled.Search,
      ),
      FrameSettingsCatalogEntry(
        id = "ai_subtitles",
        title = "AI subtitle translation",
        subtitle = "Provider setup, target language and speech recognition",
        section = SUBTITLES,
        keywords = listOf("ai", "translate", "translation", "speech", "stt", "whisper", "subtitles", "openai", "gemini", "deepl"),
        action = FrameSettingsSearchAction.OPEN_AI_SUBTITLES,
        icon = Icons.RoundedFilled.Translate,
      ),
      FrameSettingsCatalogEntry(
        id = "cache",
        title = "Clear cache",
        subtitle = "Clear cached artwork, movie details and Radar data",
        section = STORAGE,
        keywords = listOf("cache", "storage", "clear", "delete", "artwork", "space"),
        action = FrameSettingsSearchAction.DIALOG_CLEAR_CACHE,
        icon = Icons.RoundedFilled.Delete,
      ),
      FrameSettingsCatalogEntry(
        id = "advanced",
        title = "Backup & advanced",
        subtitle = "Export or import settings, mpv.conf, scripts, history and logs",
        section = STORAGE,
        keywords = listOf("history", "scripts", "custom buttons", "backup", "export", "import", "restore", "mpv.conf", "input.conf", "lua", "logs", "advanced"),
        action = FrameSettingsSearchAction.OPEN_ADVANCED_PREFS,
        icon = Icons.RoundedFilled.Tune,
      ),
      FrameSettingsCatalogEntry(
        id = "reset",
        title = "Reset all settings",
        subtitle = "Restore defaults; media, library, history and API keys are kept",
        section = STORAGE,
        keywords = listOf("reset", "defaults", "restore"),
        action = FrameSettingsSearchAction.DIALOG_RESET_SETTINGS,
        icon = Icons.RoundedFilled.Refresh,
      ),
      FrameSettingsCatalogEntry(
        id = "updates",
        title = "Software updates",
        subtitle = "Check for a new version of Frame",
        section = ABOUT,
        keywords = listOf("update", "upgrade", "version", "apk", "smart update", "download"),
        action = FrameSettingsSearchAction.CHECK_FOR_UPDATES,
        icon = Icons.RoundedFilled.SystemUpdate,
      ),
      FrameSettingsCatalogEntry(
        id = "about",
        title = "About Frame",
        subtitle = "Version, licenses, privacy policy and device details",
        section = ABOUT,
        keywords = listOf("privacy", "device", "about", "version", "licenses", "github"),
        action = FrameSettingsSearchAction.OPEN_ABOUT,
        icon = Icons.RoundedFilled.Info,
      ),
    ).filter { it.action != FrameSettingsSearchAction.CHECK_FOR_UPDATES || BuildConfig.ENABLE_UPDATE_FEATURE }

  /** The Settings tab: every entry that has a row, grouped by section. */
  val sections: List<Pair<String, List<FrameSettingsCatalogEntry>>> =
    entries.filter { it.icon != null }.groupBy { it.section }.toList()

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
    val frameColors = FrameTheme.colors

    val navTransition = androidx.navigation3.ui.LocalNavAnimatedContentScope.current.transition
    // Wait for the shared-bounds entry transition to settle before opening the IME to avoid layout jitter.
    LaunchedEffect(Unit) {
      snapshotFlow { navTransition.currentState }
        .first { it == androidx.compose.animation.EnterExitState.Visible }
      runCatching { focusRequester.requestFocus() }
      keyboard?.show()
    }

    val controller = rememberFrameSettingsController()

    var query by rememberSaveable { mutableStateOf("") }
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

    Scaffold(
      containerColor = frameColors.background,
      contentWindowInsets = WindowInsets(0),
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
            onClick = {
              keyboard?.hide()
              backStack.popSafely()
            },
            icon = Icons.RoundedFilled.ArrowBack,
            contentDescription = "Back",
          )
          Surface(
            modifier = Modifier.weight(1f).height(46.dp).settingsSearchSurfaceTransition(),
            shape = CircleShape,
            color = frameColors.surfacePanel,
            border = BorderStroke(1.dp, frameColors.borderSubtle),
          ) {
            Row(
              modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                Icons.RoundedFilled.Search,
                contentDescription = null,
                tint = frameColors.textSecondary,
                modifier = Modifier.size(18.dp),
              )
              BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = "Search settings" },
                singleLine = true,
                cursorBrush = SolidColor(frameColors.accent),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = frameColors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                  Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                      Text(
                        text = "Search settings",
                        color = frameColors.textSecondary,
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
                FrameIconButton(
                  onClick = { query = "" },
                  icon = Icons.RoundedFilled.Close,
                  contentDescription = "Clear search",
                  size = 34.dp,
                  iconSize = 16.dp,
                  tint = frameColors.textSecondary,
                )
              }
            }
          }
        }
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        contentPadding =
          PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 32.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
          ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        controller.status?.let { status ->
          item(key = "search_status") {
            Surface(
              shape = FrameRadius.CardShape,
              color = frameColors.selectedCapsule,
              border = BorderStroke(1.dp, frameColors.borderSubtle),
            ) {
              Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = frameColors.textPrimary,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
              )
            }
          }
        }

        if (query.isBlank()) {
          item(key = "suggestions_header") {
            Text(
              text = "Common settings",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = frameColors.textSecondary,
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
                  color = frameColors.surfacePanel,
                  border = BorderStroke(1.dp, frameColors.borderSubtle),
                ) {
                  Text(
                    text = suggestion,
                    style = MaterialTheme.typography.labelLarge,
                    color = frameColors.textPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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
                tint = frameColors.textSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(36.dp),
              )
              Text(
                text = "No settings found for \"${query.trim()}\"",
                style = MaterialTheme.typography.titleSmall,
                color = frameColors.textPrimary,
              )
              Text(
                text = "Try searching for Frame Black, navigation, subtitles, AI, music, or gestures.",
                style = MaterialTheme.typography.bodySmall,
                color = frameColors.textSecondary,
              )
            }
          }
        } else {
          if (frameMatches.isNotEmpty()) {
            item(key = "frame_results_header") {
              Text(
                text = "Frame settings",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = frameColors.textSecondary,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
              )
            }
            items(frameMatches, key = { "frame_${it.id}" }) { entry ->
              val checked = controller.checked(entry.action)
              val perform = {
                if (checked == null) keyboard?.hide()
                controller.perform(entry.action)
              }
              Surface(
                shape = FrameRadius.CardShape,
                color = frameColors.surfacePanel,
                border = BorderStroke(1.dp, frameColors.borderSubtle),
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(FrameRadius.CardShape)
                    .then(
                      if (checked != null) {
                        Modifier.toggleable(checked, role = Role.Switch, onValueChange = { perform() })
                      } else {
                        Modifier.clickable(onClick = perform)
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
                      color = frameColors.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = entry.subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = frameColors.textSecondary,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = entry.section,
                      style = MaterialTheme.typography.labelSmall,
                      color = frameColors.accent,
                    )
                  }
                  if (checked != null) {
                    FrameSwitch(checked = checked, onCheckedChange = null)
                  } else {
                    Icon(
                      Icons.RoundedFilled.ChevronRight,
                      contentDescription = null,
                      tint = frameColors.textSecondary,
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
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = frameColors.textSecondary,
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
                shape = FrameRadius.CardShape,
                color = frameColors.surfacePanel,
                border = BorderStroke(1.dp, frameColors.borderSubtle),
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
                      color = frameColors.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (!summary.isNullOrBlank()) {
                      Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = frameColors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = pref.category,
                      style = MaterialTheme.typography.labelSmall,
                      color = frameColors.accent,
                    )
                  }
                  Icon(
                    Icons.RoundedFilled.ChevronRight,
                    contentDescription = null,
                    tint = frameColors.textSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    FrameSettingsDialogs(controller)
  }
}

@Composable
private fun ResetSettingsDialog(
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  FrameDialog(
    onDismissRequest = onDismiss,
    title = "Reset all settings?",
    subtitle = "Every option goes back to its default, including the theme, player and music settings. Your media, library, source folders, watch history, API keys and mpv configuration files are kept.",
    confirmLabel = "Reset",
    dismissLabel = "Cancel",
    onConfirm = onConfirm,
  )
}

@Composable
private fun ClearCacheDialog(
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  FrameDialog(
    onDismissRequest = onDismiss,
    title = "Clear cache?",
    subtitle = "Remove cached artwork, movie and series details, and Radar pages. Frame can fetch them again when online.",
    confirmLabel = "Clear",
    dismissLabel = "Cancel",
    onConfirm = onConfirm,
  )
}

@Composable
internal fun TmdbDialog(onClose: () -> Unit) {
  val framePrefs = koinInject<FramePreferences>()
  var keyDraft by rememberSaveable { mutableStateOf(framePrefs.tmdbApiKey.get()) }
  FrameDialog(
    onDismissRequest = onClose,
    title = "TMDB Metadata Service",
    subtitle = "Enter your TMDB v3 API key or v4 Read Access Token. Stored locally on your device only.",
    confirmLabel = "Save",
    dismissLabel = "Cancel",
    onConfirm = {
      framePrefs.tmdbApiKey.set(keyDraft.trim())
      onClose()
    },
  ) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ApiKeyGuide(tmdb = true)
      FrameTextField(
        value = keyDraft,
        onValueChange = { keyDraft = it },
        label = "TMDB API Key / Bearer Token",
        placeholder = "Paste your key or token",
        singleLine = true,
      )
    }
  }
}

@Composable
internal fun OpenSubtitlesDialog(onClose: () -> Unit) {
  val framePrefs = koinInject<FramePreferences>()
  val subPrefs = koinInject<SubtitlesPreferences>()
  val frameColors = FrameTheme.colors
  var apiKeyDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesApiKey.get()) }
  var userDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesUsername.get()) }
  var passDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesPassword.get()) }
  var langsDraft by rememberSaveable { mutableStateOf(subPrefs.subtitleSearchLanguages.get().joinToString(",")) }
  var v3Draft by rememberSaveable { mutableStateOf(framePrefs.enableOpenSubtitlesV3Fallback.get()) }

  FrameDialog(
    onDismissRequest = onClose,
    title = "OpenSubtitles Provider",
    subtitle = "Enter your OpenSubtitles.com API key. You can also sign in with your account.",
    confirmLabel = "Save",
    dismissLabel = "Cancel",
    onConfirm = {
      framePrefs.openSubtitlesApiKey.set(apiKeyDraft.trim())
      framePrefs.openSubtitlesUsername.set(userDraft.trim())
      framePrefs.openSubtitlesPassword.set(passDraft)
      framePrefs.openSubtitlesToken.set("")
      framePrefs.enableOpenSubtitlesV3Fallback.set(v3Draft)
      val langs = langsDraft.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().ifEmpty { setOf("ar", "en") }
      subPrefs.subtitleSearchLanguages.set(langs)
      onClose()
    },
  ) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ApiKeyGuide(tmdb = false)
      FrameTextField(
        value = apiKeyDraft,
        onValueChange = { apiKeyDraft = it },
        label = "OpenSubtitles API Key",
        placeholder = "API key",
        singleLine = true,
      )
      FrameTextField(
        value = userDraft,
        onValueChange = { userDraft = it },
        label = "Username (optional)",
        placeholder = "Username",
        singleLine = true,
      )
      FrameTextField(
        value = passDraft,
        onValueChange = { passDraft = it },
        label = "Password (optional)",
        placeholder = "Password",
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
      )
      FrameTextField(
        value = langsDraft,
        onValueChange = { langsDraft = it },
        label = "Preferred languages (e.g. ar,en)",
        placeholder = "ar,en",
        singleLine = true,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      ) {
        Text("Enable public V3 IMDb fallback", style = MaterialTheme.typography.bodySmall, color = frameColors.textSecondary)
        FrameSwitch(checked = v3Draft, onCheckedChange = { v3Draft = it })
      }
    }
  }
}

@Composable
private fun ApiKeyGuide(tmdb: Boolean) {
  val frameColors = FrameTheme.colors
  var expanded by rememberSaveable { mutableStateOf(false) }
  FrameGhostButton(
    onClick = { expanded = !expanded },
    contentColor = frameColors.accent,
    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
  ) {
    Text(if (expanded) "Hide API key guide" else "How to get an API key?", style = MaterialTheme.typography.labelMedium)
  }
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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      for ((label, url) in links) {
        FrameGhostButton(
          onClick = { context.openFrameLink(url) },
          contentColor = frameColors.accent,
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        ) {
          Text(label, style = MaterialTheme.typography.labelMedium)
        }
      }
      Text(
        if (tmdb) {
          "Request API access in your account settings. Copy the v3 API key or v4 Read Access Token here."
        } else {
          "Create an API consumer if needed, then copy its API key here. Username and password are optional account credentials."
        },
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
      )
    }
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
