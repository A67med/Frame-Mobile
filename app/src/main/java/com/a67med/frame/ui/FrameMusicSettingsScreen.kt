/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.domain.lyrics.LyricsProvider
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.orderedMusicTabs
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.MediaPlayerWidget
import app.gyrolet.mpvrx.ui.preferences.AudioPreferencesScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.dragElevation
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.ui.utils.rememberReorderFeedback
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicSource
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.songCount
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameDragHandle
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FramePanelTitle
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSliderRow
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameSwitchRow
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.moved
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt

/** Where the music is, how Music is laid out, and how songs are played and completed. */
@Serializable
object FrameMusicSettingsScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val audio = koinInject<AudioPreferences>()
    val browser = koinInject<BrowserPreferences>()
    val frame = koinInject<FramePreferences>()
    val store = koinInject<MusicLibraryStore>()

    val sources by store.sources.collectAsState(null)
    val scan by store.scan.collectAsState()
    val storedOrder by audio.musicTabOrder.collectAsState()
    val visible by audio.enabledMusicTabs.collectAsState()
    val minimumSeconds by browser.minimumAudioDurationSeconds.collectAsState()
    val gapless by audio.musicGaplessPlayback.collectAsState()
    val crossfade by audio.musicCrossfadeSeconds.collectAsState()
    val equalizer by audio.equalizerEnabled.collectAsState()
    val details by audio.musicMetadataEnrichment.collectAsState()
    val artwork by audio.musicCoverArtArchive.collectAsState()
    val lyricsOnline by audio.lyricsAutoFetchOnline.collectAsState()
    val lyricsProviders by audio.enabledLyricsProviders.collectAsState()
    val albumColors by frame.musicDynamicAlbumColors.collectAsState()
    val widgetArtwork by audio.musicWidgetShowArtwork.collectAsState()
    val favoriteInNotification by audio.musicNotificationShowFavorite.collectAsState()
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var isResetting by rememberSaveable { mutableStateOf(false) }

    fun say(message: String) {
      scope.launch { snackbar.say(message) }
    }

    val addFolder =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) store.addFolder(uri).onFailure { say("Couldn’t save access to that folder") }
      }

    var order by remember { mutableStateOf(orderedMusicTabs(storedOrder)) }
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(storedOrder) { if (!isDragging) order = orderedMusicTabs(storedOrder) }

    fun saveOrder() {
      isDragging = false
      audio.musicTabOrder.set(order.map { it.name })
    }
    val listState = rememberLazyListState()
    val feedback = rememberReorderFeedback()
    val reorder =
      rememberReorderableLazyListState(listState) { from, to ->
        val start = order.indexOfFirst { it.name == from.key }
        val end = order.indexOfFirst { it.name == to.key }
        // The other groups of this page do not take part.
        if (start < 0 || end < 0) return@rememberReorderableLazyListState
        isDragging = true
        order = order.moved(start, end)
        feedback.move(from.index, to.index)
      }

    FrameScreen(title = "Music", onBack = { backStack.popSafely() }, isScrolled = rememberIsScrolled(listState), snackbar = snackbar) { bars ->
      LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "foldersTitle") { FramePanelTitle("Folders") }
        item(key = "folders") {
          val known = sources.orEmpty()
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (known.isNotEmpty()) MusicScanCard(scan, songs = known.sumOf { it.songCount }, hasFolders = true, onScan = store::rescan, onStop = store::stopScan)
            FramePanel {
              known.forEach { source ->
                SourceRow(source, onChooseAgain = { addFolder.launch(Uri.parse(source.uri)) }, onRemove = { removing = source.uri })
                FrameDivider()
              }
              FrameActionRow(
                title = "Add a folder",
                subtitle = if (sources?.isEmpty() == true) "Choose where your music is. Frame looks nowhere else." else null,
                icon = Icons.RoundedFilled.Add,
                onClick = { addFolder.launch(null) },
              )
              FrameDivider()
              FrameSliderRow(
                title = "Leave out short files",
                valueText = if (minimumSeconds == 0) "Off" else "Under $minimumSeconds s",
                subtitle = "Keeps ringtones and voice notes out of Music",
                value = minimumSeconds.coerceIn(0, 60).toFloat(),
                valueRange = 0f..60f,
                steps = 11,
                onValueChange = { browser.minimumAudioDurationSeconds.set((it / 5f).roundToInt() * 5) },
              )
            }
          }
        }

        item(key = "sectionsTitle") {
          Column(Modifier.padding(top = 12.dp)) {
            FramePanelTitle("Sections")
            CareText("Drag a grip to change the order. A hidden section keeps everything in it.")
          }
        }
        items(order, key = { it.name }, contentType = { "section" }) { tab ->
          ReorderableItem(reorder, key = tab.name) { dragging ->
            val index = order.indexOf(tab)
            SectionRow(
              tab = tab,
              isVisible = tab.name in visible,
              onVisibleChange = { show ->
                val next = if (show) visible + tab.name else visible - tab.name
                if (next.isEmpty()) say("Music needs at least one section") else audio.enabledMusicTabs.set(next)
              },
              modifier = Modifier.shadow(dragElevation(dragging), FrameRadius.CardShape),
            ) { name ->
              FrameDragHandle(
                label = name,
                feedback = feedback,
                canMoveUp = index > 0,
                canMoveDown = index < order.lastIndex,
                onMove = { up ->
                  order = order.moved(index, if (up) index - 1 else index + 1)
                  saveOrder()
                },
                onDropped = ::saveOrder,
              )
            }
          }
        }

        item(key = "playback") {
          FramePanel(Modifier.padding(top = 12.dp), title = "Playback") {
            FrameSwitchRow(
              title = "Gapless playback",
              subtitle = if (crossfade > 0) "Not used while songs fade into each other" else "Songs follow each other without a pause",
              checked = gapless && crossfade == 0,
              onCheckedChange = {
                audio.musicGaplessPlayback.set(it)
                if (it) audio.musicCrossfadeSeconds.set(0)
              },
            )
            FrameDivider()
            FrameSliderRow(
              title = "Crossfade",
              valueText = if (crossfade == 0) "Off" else "$crossfade s",
              subtitle = "How long one song fades into the next",
              value = crossfade.toFloat(),
              valueRange = 0f..12f,
              steps = 11,
              onValueChange = { audio.musicCrossfadeSeconds.set(it.roundToInt().coerceIn(0, 12)) },
            )
            FrameDivider()
            FrameActionRow(
              title = "Equalizer and audio output",
              subtitle = if (equalizer) "The equalizer is on" else "Sound, output and equalizer",
              onClick = { backStack.navigateTo(AudioPreferencesScreen) },
              trailing = { Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, tint = FrameTheme.colors.textTertiary) },
            )
            FrameDivider()
            FrameSwitchRow(
              title = "Album colors in the player",
              subtitle = "Colors the full player like the cover of the song",
              checked = albumColors,
              onCheckedChange = frame.musicDynamicAlbumColors::set,
            )
          }
        }

        item(key = "details") {
          FramePanel(Modifier.padding(top = 12.dp), title = "Missing details") {
            FrameSwitchRow(
              title = "Complete song details",
              subtitle = "Looks up a missing album, year or track number at MusicBrainz. Your files are never changed.",
              checked = details,
              onCheckedChange = audio.musicMetadataEnrichment::set,
            )
            FrameDivider()
            FrameSwitchRow(
              title = "Find missing covers",
              subtitle = "From the Cover Art Archive, for songs without a picture",
              checked = artwork && details,
              enabled = details,
              onCheckedChange = audio.musicCoverArtArchive::set,
            )
            FrameDivider()
            FrameActionRow(
              title = "Clear what was found",
              subtitle = "Forgets the details and covers from online",
              onClick = {
                scope.launch {
                  store.forgetOnlineDetails()
                  MediaPlayerWidget.clearArtworkCache()
                  MediaPlayerWidget.requestUpdate(context)
                  snackbar.say("Cleared the details found online")
                }
              },
            )
          }
        }

        item(key = "lyrics") {
          FramePanel(Modifier.padding(top = 12.dp), title = "Lyrics") {
            FrameSwitchRow(
              title = "Find lyrics online",
              subtitle = "When a song has none of its own",
              checked = lyricsOnline,
              onCheckedChange = audio.lyricsAutoFetchOnline::set,
            )
            LyricsProvider.entries.forEach { provider ->
              FrameDivider()
              FrameSwitchRow(
                title = provider.label,
                subtitle = provider.detail,
                checked = lyricsOnline && provider.name in lyricsProviders,
                enabled = lyricsOnline,
                onCheckedChange = { use -> audio.enabledLyricsProviders.set(if (use) lyricsProviders + provider.name else lyricsProviders - provider.name) },
              )
            }
          }
        }

        item(key = "outside") {
          FramePanel(Modifier.padding(top = 12.dp), title = "Outside the app") {
            FrameSwitchRow(
              title = "Covers on music widgets",
              checked = widgetArtwork,
              onCheckedChange = {
                audio.musicWidgetShowArtwork.set(it)
                MediaPlayerWidget.clearArtworkCache()
                MediaPlayerWidget.requestUpdate(context)
              },
            )
            FrameDivider()
            FrameSwitchRow(
              title = "Favorite button in the notification",
              checked = favoriteInNotification,
              onCheckedChange = audio.musicNotificationShowFavorite::set,
            )
          }
        }

        item(key = "reset") {
          FramePanel(Modifier.padding(top = 12.dp)) {
            FrameActionRow("Reset music settings", { isResetting = true }, subtitle = "Keeps folders, playlists and favorites", icon = Icons.RoundedFilled.Refresh)
          }
        }
      }
    }

    sources.orEmpty().firstOrNull { it.uri == removing }?.let { source ->
      FrameDialog(
        onDismissRequest = { removing = null },
        title = "Remove “${source.name}”?",
        subtitle = "Its songs no longer appear in Music. The files stay on your device, and adding the folder again brings everything back.",
        confirmLabel = "Remove",
        confirmDestructive = true,
        onConfirm = {
          removing = null
          scope.launch { store.removeFolder(source.uri) }
        },
      )
    }
    if (isResetting) {
      FrameDialog(
        onDismissRequest = { isResetting = false },
        title = "Reset music settings?",
        subtitle = "Sections, playback, lyrics and online details go back to how they came. Your folders, songs, favorites and playlists stay as they are.",
        confirmLabel = "Reset",
        onConfirm = {
          isResetting = false
          audio.enabledMusicTabs.set(MusicTab.entries.mapTo(linkedSetOf()) { it.name })
          audio.musicTabOrder.set(MusicTab.entries.map { it.name })
          browser.minimumAudioDurationSeconds.set(0)
          audio.musicGaplessPlayback.set(true)
          audio.musicCrossfadeSeconds.set(0)
          audio.musicMetadataEnrichment.set(true)
          audio.musicCoverArtArchive.set(true)
          audio.lyricsAutoFetchOnline.set(true)
          audio.enabledLyricsProviders.set(LyricsProvider.entries.mapTo(linkedSetOf()) { it.name })
          audio.musicWidgetShowArtwork.set(true)
          audio.musicNotificationShowFavorite.set(true)
          frame.musicDynamicAlbumColors.set(false)
          MediaPlayerWidget.requestUpdate(context)
          say("Music settings are back to how they came")
        },
      )
    }
  }
}

@Composable
private fun SourceRow(
  source: MusicSource,
  onChooseAgain: () -> Unit,
  onRemove: () -> Unit,
) {
  val isReadable = source.access == FolderAccess.AVAILABLE
  Column {
    FrameActionRow(
      title = source.name,
      subtitle = joinFacts(songCount(source.songCount).takeIf { isReadable }, source.location),
      icon = if (isReadable) Icons.RoundedFilled.FolderOpen else Icons.RoundedFilled.FolderOff,
      onClick = if (isReadable) null else onChooseAgain,
      trailing = { FrameIconButton(onRemove, Icons.RoundedFilled.Delete, "Remove ${source.name}", containerColor = Color.Transparent, tint = FrameTheme.colors.textSecondary) },
    )
    if (!isReadable) {
      FrameStatusLabel(
        if (source.access == FolderAccess.PERMISSION_LOST) "Access was withdrawn. Tap to choose it again." else "Storage not connected",
        FrameTone.WARNING,
        Modifier.padding(start = 51.dp, end = 16.dp, bottom = 12.dp),
      )
    }
  }
}

@Composable
private fun SectionRow(
  tab: MusicTab,
  isVisible: Boolean,
  onVisibleChange: (Boolean) -> Unit,
  modifier: Modifier,
  handle: @Composable (String) -> Unit,
) {
  val colors = FrameTheme.colors
  val name = stringResource(tab.titleRes)
  Row(
    modifier
      .fillMaxWidth()
      .clip(FrameRadius.CardShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
      .heightIn(min = 56.dp)
      .padding(start = 4.dp, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    handle(name)
    Text(
      name,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.Medium,
      color = if (isVisible) colors.textPrimary else colors.textSecondary,
      modifier = Modifier.weight(1f).padding(end = 10.dp),
    )
    FrameSwitch(isVisible, onVisibleChange, Modifier.semantics { contentDescription = "Show $name" })
  }
}
