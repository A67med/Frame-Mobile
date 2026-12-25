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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.SettingsManager
import app.gyrolet.mpvrx.preferences.preference.Preference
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
import app.gyrolet.mpvrx.ui.preferences.PlayerControlsPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.SubtitlesPreferencesScreen
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.update.UpdateViewModel
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameStorage
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.library.countOf
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameSwitchRow
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * Everything a Settings entry can do, shared by the tab and its search so both always show the same
 * state and run the same code. [dialog] is the open dialog, if any; [FrameSettingsDialogs] shows it.
 */
internal class FrameSettingsController(
  private val framePrefs: FramePreferences,
  private val open: (Screen) -> Unit,
  private val checkForUpdates: () -> Unit,
  private val dialogState: MutableState<FrameSettingsSearchAction?>,
) {
  var dialog by dialogState
  var status by mutableStateOf<String?>(null)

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
      FrameSettingsSearchAction.TOGGLE_RECENT_SEARCHES -> framePrefs.keepSearchHistory
      else -> null
    }

  /** The page an entry leads to, if it is on one. */
  fun pageOf(action: FrameSettingsSearchAction): Screen? =
    when (action) {
      FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS -> FrameGeneralSettingsScreen
      FrameSettingsSearchAction.OPEN_HOME_LAYOUT -> FrameHomeLayoutScreen
      FrameSettingsSearchAction.OPEN_WIDGETS -> FrameWidgetsScreen
      FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS -> FrameMusicSettingsScreen
      FrameSettingsSearchAction.OPEN_AUDIO_PREFS -> AudioPreferencesScreen
      FrameSettingsSearchAction.OPEN_VIDEO_FOLDERS -> FrameSourceFoldersScreen
      FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES -> FrameHiddenMoviesScreen
      FrameSettingsSearchAction.OPEN_UNIDENTIFIED -> FrameUnidentifiedScreen
      FrameSettingsSearchAction.OPEN_DUPLICATES -> FrameDuplicatesScreen
      FrameSettingsSearchAction.OPEN_MISSING_FILES -> FrameMissingFilesScreen
      FrameSettingsSearchAction.OPEN_PLAYER_PREFS -> PlayerPreferencesScreen
      FrameSettingsSearchAction.OPEN_DECODER_PREFS -> DecoderPreferencesScreen
      FrameSettingsSearchAction.OPEN_GESTURE_PREFS -> GesturePreferencesScreen
      FrameSettingsSearchAction.OPEN_PLAYER_CONTROLS -> PlayerControlsPreferencesScreen
      FrameSettingsSearchAction.OPEN_SUBTITLES_PREFS -> SubtitlesPreferencesScreen
      FrameSettingsSearchAction.OPEN_AI_SUBTITLES -> AiIntegrationScreen
      FrameSettingsSearchAction.OPEN_STORAGE -> FrameStorageScreen
      FrameSettingsSearchAction.OPEN_ADVANCED_PREFS -> AdvancedPreferencesScreen
      FrameSettingsSearchAction.OPEN_ABOUT -> AboutScreen
      else -> null
    }

  fun perform(action: FrameSettingsSearchAction) {
    val page = pageOf(action)
    val switch = toggle(action)
    when {
      page != null -> open(page)
      switch != null -> {
        switch.set(!switch.get())
        // What must not be kept any longer goes at once.
        if (switch == framePrefs.keepSearchHistory && !switch.get()) framePrefs.searchHistory.set("")
      }
      action == FrameSettingsSearchAction.CHECK_FOR_UPDATES -> checkForUpdates()
      else -> dialog = action
    }
  }
}

/** Says once what a setting has just done. */
@Composable
internal fun ShowSettingsStatus(
  controller: FrameSettingsController,
  snackbar: SnackbarHostState,
) {
  val status = controller.status
  LaunchedEffect(status) {
    if (status == null) return@LaunchedEffect
    snackbar.say(status)
    controller.status = null
  }
}

@Composable
internal fun rememberFrameSettingsController(): FrameSettingsController {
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
internal fun FrameSettingsDialogs(controller: FrameSettingsController) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val settingsManager = koinInject<SettingsManager>()

  val close = { controller.dialog = null }
  when (controller.dialog) {
    FrameSettingsSearchAction.DIALOG_TMDB -> TmdbDialog(onClose = close)
    FrameSettingsSearchAction.DIALOG_OPENSUBTITLES -> OpenSubtitlesDialog(onClose = close)
    FrameSettingsSearchAction.DIALOG_RESET_SETTINGS ->
      ResetSettingsDialog(
        onDismiss = close,
        onConfirm = {
          close()
          scope.launch {
            controller.status =
              withContext(Dispatchers.IO) { runCatching { settingsManager.resetSettings() } }
                .fold({ "Settings reset to defaults" }, { "Could not reset settings" })
            FrameWidgets.refreshAll(context)
          }
        },
      )
    else -> Unit
  }
}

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
  val storage = koinInject<FrameStorage>()
  val recovery = koinInject<app.gyrolet.mpvrx.database.repository.SecureFolderRepository>()
  val controller = rememberFrameSettingsController()
  val snackbar = remember { SnackbarHostState() }

  val appTheme by appearancePrefs.appTheme.collectAsState()
  val hiddenMovieCount by remember(libraryDao) { libraryDao.observeHiddenMovieCount() }.collectAsState(initial = 0)
  val navBarStyle by framePrefs.navBarStyle.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val osApiKey by framePrefs.openSubtitlesApiKey.collectAsState()
  val headingScale by framePrefs.headingScale.collectAsState()

  var keptBytes by rememberSaveable { mutableStateOf<Long?>(null) }
  var pendingRecovery by remember { mutableStateOf(0) }
  var showRecoveryDialog by remember { mutableStateOf(false) }

  LaunchedEffect(storage) { keptBytes = storage.sizes().values.sum() }
  LaunchedEffect(recovery) { pendingRecovery = recovery.pending(context) }
  ShowSettingsStatus(controller, snackbar)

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
        "$theme · $navigation"
      }
      FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES -> if (hiddenMovieCount == 0) null else countOf(hiddenMovieCount, "movie")
      FrameSettingsSearchAction.DIALOG_TMDB -> if (tmdbKey.isBlank()) null else "API key saved"
      FrameSettingsSearchAction.DIALOG_OPENSUBTITLES -> if (osApiKey.isBlank()) null else "API key saved"
      FrameSettingsSearchAction.OPEN_STORAGE -> keptBytes?.let { "Frame keeps ${Formatter.formatShortFileSize(context, it)} besides your library" }
      FrameSettingsSearchAction.CHECK_FOR_UPDATES -> "Frame ${BuildConfig.VERSION_NAME} is installed"
      else -> null
    }

  val searchInteractions = remember { MutableInteractionSource() }

  Scaffold(
    containerColor = frameColors.background,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = bottomContentPadding)) },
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
          modifier = Modifier.semantics { heading() },
        )
        Surface(
          onClick = { backStack.navigateTo(FrameSettingsSearchScreen) },
          interactionSource = searchInteractions,
          modifier =
            Modifier
              .size(44.dp)
              .settingsSearchSurfaceTransition()
              .appPressFeedback(searchInteractions, pressedScale = 0.92f, reduceMotion = AppMotion.shouldReduceMotion()),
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
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      FrameSettingsSearchCatalog.sections.forEach { (title, entries) ->
        item(key = title) {
          FramePanel(title = title) {
            if (title == FrameSettingsSearchCatalog.STORAGE && pendingRecovery > 0) {
              FrameActionRow(
                title = "Recover private media",
                subtitle = "$pendingRecovery remaining from a previous version",
                icon = Icons.RoundedFilled.Restore,
                onClick = { showRecoveryDialog = true },
              )
              FrameDivider()
            }
            entries.forEachIndexed { index, entry ->
              if (index > 0) FrameDivider()
              SettingsEntryRow(entry, currentValue(entry.action), controller)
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
private fun SettingsEntryRow(
  entry: FrameSettingsCatalogEntry,
  value: String?,
  controller: FrameSettingsController,
) {
  val checked = controller.checked(entry.action)
  if (checked != null) {
    FrameSwitchRow(entry.title, checked, { controller.perform(entry.action) }, subtitle = entry.subtitle, icon = entry.icon)
  } else {
    FrameActionRow(
      title = entry.title,
      subtitle = value ?: entry.subtitle,
      icon = entry.icon,
      onClick = { controller.perform(entry.action) },
      trailing =
        if (controller.pageOf(entry.action) != null) {
          { Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, tint = FrameTheme.colors.textTertiary, modifier = Modifier.size(18.dp)) }
        } else {
          null
        },
    )
  }
}

internal enum class FrameSettingsSearchAction {
  OPEN_GENERAL_SETTINGS,
  OPEN_HOME_LAYOUT,
  OPEN_WIDGETS,
  OPEN_MUSIC_SETTINGS,
  OPEN_AUDIO_PREFS,
  OPEN_VIDEO_FOLDERS,
  OPEN_HIDDEN_MOVIES,
  OPEN_UNIDENTIFIED,
  OPEN_DUPLICATES,
  OPEN_MISSING_FILES,
  OPEN_PLAYER_PREFS,
  OPEN_DECODER_PREFS,
  OPEN_GESTURE_PREFS,
  OPEN_PLAYER_CONTROLS,
  OPEN_SUBTITLES_PREFS,
  OPEN_AI_SUBTITLES,
  OPEN_STORAGE,
  OPEN_ADVANCED_PREFS,
  OPEN_ABOUT,
  CHECK_FOR_UPDATES,
  TOGGLE_SCROLL_AWARE_NAV,
  TOGGLE_MUSIC_TAB,
  TOGGLE_RADAR_TAB,
  TOGGLE_DYNAMIC_ALBUM_COLORS,
  TOGGLE_AUTO_SCAN,
  TOGGLE_OFFLINE_MODE,
  TOGGLE_RECENT_SEARCHES,
  DIALOG_TMDB,
  DIALOG_OPENSUBTITLES,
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
      "Home sections",
      "Navigation",
      "AI subtitles",
      "Music folders",
      "Volume boost",
      "Storage",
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
        subtitle = "Theme, navigation, tabs and interface scale",
        section = GENERAL,
        keywords = listOf("display", "look"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
        icon = Icons.RoundedFilled.Palette,
      ),
      FrameSettingsCatalogEntry(
        id = "appearance_mode",
        title = "Theme",
        subtitle = "Frame, Frame Black or Material You",
        section = "General · Appearance & navigation",
        keywords = listOf("appearance", "theme", "frame", "frame black", "amber", "amoled", "dark", "material you", "dynamic", "color", "accent"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "navigation_style",
        title = "Navigation bar or island",
        subtitle = "Along the bottom edge, or floating above the page",
        section = "General · Appearance & navigation",
        keywords = listOf("navigation", "bar", "island", "bottom", "tabs", "style", "preview"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "navigation_indicator_style",
        title = "Mark of the open tab",
        subtitle = "A capsule, a larger icon, a dot, a line, or only the icon",
        section = "General · Appearance & navigation",
        keywords = listOf("navigation", "indicator", "active", "capsule", "highlight", "dot", "underline", "minimal", "bar", "island"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "scroll_aware_nav",
        title = "Hide while scrolling",
        subtitle = "Scrolling down makes room by hiding the tabs and the mini player",
        section = "General · Appearance & navigation",
        keywords = listOf("scroll", "hide", "navigation", "mini player", "auto hide", "scroll-aware"),
        action = FrameSettingsSearchAction.TOGGLE_SCROLL_AWARE_NAV,
      ),
      FrameSettingsCatalogEntry(
        id = "show_music_tab",
        title = "Show Music tab",
        subtitle = "In the navigation",
        section = "General · Appearance & navigation",
        keywords = listOf("music", "tab", "navigation", "hide", "show"),
        action = FrameSettingsSearchAction.TOGGLE_MUSIC_TAB,
      ),
      FrameSettingsCatalogEntry(
        id = "show_radar_tab",
        title = "Show Radar tab",
        subtitle = "In the navigation",
        section = "General · Appearance & navigation",
        keywords = listOf("radar", "discover", "tab", "navigation", "hide", "show"),
        action = FrameSettingsSearchAction.TOGGLE_RADAR_TAB,
      ),
      FrameSettingsCatalogEntry(
        id = "interface_scale",
        title = "Interface scale",
        subtitle = "Text and spacing in all of Frame",
        section = "General · Appearance & navigation",
        keywords = listOf("scale", "size", "font", "zoom", "display", "density"),
        action = FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "home_layout",
        title = "Home sections",
        subtitle = "What Home shows, and in which order",
        section = GENERAL,
        keywords = listOf("home", "layout", "sections", "rows", "order", "hide", "arrange", "edit home", "continue watching"),
        action = FrameSettingsSearchAction.OPEN_HOME_LAYOUT,
        icon = Icons.RoundedFilled.LayoutEdit,
      ),
      FrameSettingsCatalogEntry(
        id = "widgets",
        title = "Home screen widgets",
        subtitle = "See every widget in its sizes and add it",
        section = GENERAL,
        keywords = listOf("widget", "home screen", "launcher", "continue watching", "next episode", "surprise me", "music player", "preview"),
        action = FrameSettingsSearchAction.OPEN_WIDGETS,
        icon = Icons.RoundedFilled.GridView,
      ),
      FrameSettingsCatalogEntry(
        id = "recent_searches",
        title = "Keep recent searches",
        subtitle = "On this device only. Turning this off forgets them.",
        section = GENERAL,
        keywords = listOf("search", "history", "recent", "privacy", "forget"),
        action = FrameSettingsSearchAction.TOGGLE_RECENT_SEARCHES,
        icon = Icons.RoundedFilled.History,
      ),
      FrameSettingsCatalogEntry(
        id = "offline_mode",
        title = "Offline mode",
        subtitle = "Nothing is looked up online: no artwork, details, subtitles or lyrics",
        section = GENERAL,
        keywords = listOf("internet", "online", "offline", "network", "privacy", "cache"),
        action = FrameSettingsSearchAction.TOGGLE_OFFLINE_MODE,
        icon = Icons.RoundedFilled.LinkOff,
      ),
      FrameSettingsCatalogEntry(
        id = "video_folders",
        title = "Video folders",
        subtitle = "Where your movies and shows are",
        section = LIBRARY,
        keywords = listOf("source", "movies", "shows", "exclude", "library", "storage"),
        action = FrameSettingsSearchAction.OPEN_VIDEO_FOLDERS,
        icon = Icons.RoundedFilled.FolderOpen,
      ),
      FrameSettingsCatalogEntry(
        id = "music",
        title = "Music",
        subtitle = "Folders, sections, playback, missing details and lyrics",
        section = LIBRARY,
        keywords = listOf("songs", "audio", "library", "player"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
        icon = Icons.RoundedFilled.Audiotrack,
      ),
      FrameSettingsCatalogEntry(
        id = "music_source_folders",
        title = "Music folders",
        subtitle = "Where Frame looks for songs",
        section = "Library · Music",
        keywords = listOf("source", "scan", "rescan", "local", "songs"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_short_files",
        title = "Leave out short files",
        subtitle = "Keeps ringtones and voice notes out of Music",
        section = "Library · Music",
        keywords = listOf("music", "ringtone", "voice", "minimum", "duration", "length"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_visible_sections",
        title = "Music sections",
        subtitle = "Which sections Music shows, and in which order",
        section = "Library · Music",
        keywords = listOf("tabs", "songs", "albums", "artists", "playlists", "folders", "hide", "visible", "order"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_transitions",
        title = "Gapless playback and crossfade",
        subtitle = "How one song follows another",
        section = "Library · Music",
        keywords = listOf("music", "gapless", "crossfade", "fade", "pause", "transition"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_dynamic_album_colors",
        title = "Album colors in the player",
        subtitle = "Colors the full player like the cover of the song",
        section = "Library · Music",
        keywords = listOf("music", "dynamic", "gradient", "background", "now playing", "artwork"),
        action = FrameSettingsSearchAction.TOGGLE_DYNAMIC_ALBUM_COLORS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_details",
        title = "Missing song details and covers",
        subtitle = "From MusicBrainz and the Cover Art Archive",
        section = "Library · Music",
        keywords = listOf("music", "metadata", "tags", "album", "year", "artwork", "cover art", "online"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_lyrics",
        title = "Lyrics",
        subtitle = "Find them online, and from which sources",
        section = "Library · Music",
        keywords = listOf("music", "synced", "karaoke", "words", "lrc"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "music_outside",
        title = "Music widgets and notification",
        subtitle = "Covers on widgets and the favorite button",
        section = "Library · Music",
        keywords = listOf("widget", "notification", "favorite", "cover"),
        action = FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS,
      ),
      FrameSettingsCatalogEntry(
        id = "tmdb",
        title = "TMDB",
        subtitle = "Posters, details and Radar. Needs a free key.",
        section = LIBRARY,
        keywords = listOf("api", "key", "token", "metadata", "movie", "tv", "posters", "radar"),
        action = FrameSettingsSearchAction.DIALOG_TMDB,
        icon = Icons.RoundedFilled.Movie,
      ),
      FrameSettingsCatalogEntry(
        id = "auto_scan",
        title = "Look for new videos",
        subtitle = "Each time you come back to Frame",
        section = LIBRARY,
        keywords = listOf("scan", "refresh", "auto-refresh", "automatic", "library", "launch"),
        action = FrameSettingsSearchAction.TOGGLE_AUTO_SCAN,
        icon = Icons.RoundedFilled.Refresh,
      ),
      FrameSettingsCatalogEntry(
        id = "hidden_movies",
        title = "Hidden movies",
        subtitle = "Movies you hid from the library",
        section = LIBRARY,
        keywords = listOf("hidden", "hide", "unhide", "restore", "movies", "library"),
        action = FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES,
        icon = Icons.RoundedFilled.VisibilityOff,
      ),
      FrameSettingsCatalogEntry(
        id = "unidentified",
        title = "Not identified",
        subtitle = "Videos without details. Tell Frame what they are.",
        section = "Library · Manage library",
        keywords = listOf("unidentified", "unmatched", "match", "identify", "wrong", "metadata"),
        action = FrameSettingsSearchAction.OPEN_UNIDENTIFIED,
      ),
      FrameSettingsCatalogEntry(
        id = "duplicates",
        title = "Duplicates",
        subtitle = "Movies and episodes you have more than once",
        section = "Library · Manage library",
        keywords = listOf("duplicate", "copies", "versions", "twice", "space", "storage"),
        action = FrameSettingsSearchAction.OPEN_DUPLICATES,
      ),
      FrameSettingsCatalogEntry(
        id = "missing_files",
        title = "Missing files",
        subtitle = "Videos in your library whose file is gone",
        section = "Library · Manage library",
        keywords = listOf("missing", "deleted", "moved", "broken", "unavailable", "files"),
        action = FrameSettingsSearchAction.OPEN_MISSING_FILES,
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
        title = "Audio",
        subtitle = "Languages, output, volume boost and spatial audio. The equalizer is in the player.",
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
        title = "OpenSubtitles",
        subtitle = "A free key and an account to find subtitles online",
        section = SUBTITLES,
        keywords = listOf("opensubtitles", "subtitles", "api", "key", "account"),
        action = FrameSettingsSearchAction.DIALOG_OPENSUBTITLES,
        icon = Icons.RoundedFilled.Search,
      ),
      FrameSettingsCatalogEntry(
        id = "ai_subtitles",
        title = "AI subtitle translation",
        subtitle = "Provider, target languages and live captions",
        section = SUBTITLES,
        keywords = listOf("ai", "translate", "translation", "speech", "stt", "whisper", "live captions", "subtitles", "openai", "anthropic", "groq", "openrouter"),
        action = FrameSettingsSearchAction.OPEN_AI_SUBTITLES,
        icon = Icons.RoundedFilled.Translate,
      ),
      FrameSettingsCatalogEntry(
        id = "storage",
        title = "Storage",
        subtitle = "Artwork, details, lyrics and subtitles that Frame keeps",
        section = STORAGE,
        keywords = listOf("cache", "storage", "clear", "delete", "artwork", "thumbnails", "covers", "lyrics", "subtitles", "translations", "space", "free up"),
        action = FrameSettingsSearchAction.OPEN_STORAGE,
        icon = Icons.RoundedFilled.SdCard,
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
        subtitle = "Your media, library, history and API keys are kept",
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
internal fun TmdbDialog(onClose: () -> Unit) {
  val framePrefs = koinInject<FramePreferences>()
  var keyDraft by rememberSaveable { mutableStateOf(framePrefs.tmdbApiKey.get()) }
  FrameDialog(
    onDismissRequest = onClose,
    title = "TMDB",
    subtitle = "Posters, details and Radar come from The Movie Database. It asks for a free key of your own, which stays on this device.",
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
        label = "API key or read access token",
        placeholder = "Paste it here",
        singleLine = true,
      )
    }
  }
}

@Composable
internal fun OpenSubtitlesDialog(onClose: () -> Unit) {
  val framePrefs = koinInject<FramePreferences>()
  var apiKeyDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesApiKey.get()) }
  var userDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesUsername.get()) }
  var passDraft by rememberSaveable { mutableStateOf(framePrefs.openSubtitlesPassword.get()) }
  var v3Draft by rememberSaveable { mutableStateOf(framePrefs.enableOpenSubtitlesV3Fallback.get()) }

  FrameDialog(
    onDismissRequest = onClose,
    title = "OpenSubtitles",
    subtitle = "Searching by name asks for a free API key of your own. With an account you can download more each day. Both stay on this device.",
    confirmLabel = "Save",
    dismissLabel = "Cancel",
    onConfirm = {
      framePrefs.openSubtitlesApiKey.set(apiKeyDraft.trim())
      framePrefs.openSubtitlesUsername.set(userDraft.trim())
      framePrefs.openSubtitlesPassword.set(passDraft)
      framePrefs.openSubtitlesToken.set("")
      framePrefs.enableOpenSubtitlesV3Fallback.set(v3Draft)
      onClose()
    },
  ) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ApiKeyGuide(tmdb = false)
      FrameTextField(
        value = apiKeyDraft,
        onValueChange = { apiKeyDraft = it },
        label = "API key",
        placeholder = "Paste it here",
        singleLine = true,
      )
      FrameTextField(
        value = userDraft,
        onValueChange = { userDraft = it },
        label = "Username (optional)",
        placeholder = "Your name on OpenSubtitles.com",
        singleLine = true,
      )
      FrameTextField(
        value = passDraft,
        onValueChange = { passDraft = it },
        label = "Password (optional)",
        placeholder = "Your password there",
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
      )
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .toggleable(v3Draft, role = Role.Switch, onValueChange = { v3Draft = it })
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Also use the open search", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
          Text("Needs no key, but only knows titles that TMDB identified", style = MaterialTheme.typography.bodySmall, color = FrameTheme.colors.textSecondary)
        }
        FrameSwitch(checked = v3Draft, onCheckedChange = null)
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
    Text(if (expanded) "Hide the steps" else "How to get a key", style = MaterialTheme.typography.labelMedium)
  }
  if (expanded) {
    val context = LocalContext.current
    val links =
      if (tmdb) {
        listOf(
          "Create an account" to "https://www.themoviedb.org/signup",
          "Open API settings" to "https://www.themoviedb.org/settings/api",
        )
      } else {
        listOf(
          "Create an account" to "https://www.opensubtitles.com/en/users/sign_up",
          "Open your API consumers" to "https://www.opensubtitles.com/en/consumers",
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
          "Ask for access in your account settings there. Then copy the API key or the read access token."
        } else {
          "Create an API consumer there and copy its key."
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
