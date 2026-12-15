/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Redesigned More Side Panel & Sleep Timer.
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.domain.anime4k.Anime4KManager
import app.gyrolet.mpvrx.preferences.AdvancedPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.PlayerSheetSectionHeader
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.anime4k.Anime4KUiState
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoreSheet(
  remainingTime: Int,
  onOpenSleepTimerSheet: () -> Unit,
  onDismissRequest: () -> Unit,
  onEnterFiltersPanel: () -> Unit,
  onEnterLuaScriptsPanel: () -> Unit,
  onEnterEqualizerSheet: (() -> Unit)? = null,
  onEnterSettingsPanel: (() -> Unit)? = null,
  anime4KUiState: Anime4KUiState,
  onAnime4KModeSelected: (Anime4KManager.Mode) -> Unit,
  filtersEnabled: Boolean = true,
  equalizerEnabled: Boolean = true,
  anime4KEnabled: Boolean = true,
  showStatistics: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val advancedPreferences = koinInject<AdvancedPreferences>()
  val statisticsPage by advancedPreferences.enabledStatisticsPage.collectAsState()
  val enableLuaScripts by advancedPreferences.enableLuaScripts.collectAsState()
  val selectedLuaScripts by advancedPreferences.selectedLuaScripts.collectAsState()
  val mpvConfStorageLocation by advancedPreferences.mpvConfStorageUri.collectAsState()

  val timerSubtitle =
    if (remainingTime == 0) {
      "Stop playback automatically"
    } else {
      stringResource(R.string.timer_remaining, DateUtils.formatElapsedTime(remainingTime.toLong()))
    }

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    title = stringResource(R.string.player_sheets_more_title),
    leadingIcon = Icons.RoundedFilled.Tune,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PlayerPanelTokens.contentPadding,
      verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
    ) {
      // 1. Primary Playback & Adjustments
      item(key = "section_playback") {
        PlayerSheetSectionHeader("Playback & Adjustments")
      }
      item(key = "action_sleep_timer") {
        MorePanelRow(
          icon = Icons.RoundedFilled.Timer,
          title = stringResource(R.string.timer_title),
          subtitle = timerSubtitle,
          active = remainingTime > 0,
          onClick = onOpenSleepTimerSheet,
        )
      }
      if (onEnterEqualizerSheet != null) {
        item(key = "action_equalizer") {
          MorePanelRow(
            icon = Icons.RoundedFilled.Equalizer,
            title = stringResource(R.string.btn_label_equalizer),
            subtitle = "Frequency bands and AutoEQ profiles",
            enabled = equalizerEnabled,
            onClick = onEnterEqualizerSheet,
          )
        }
      }
      item(key = "action_filters") {
        MorePanelRow(
          icon = Icons.RoundedFilled.Tune,
          title = stringResource(R.string.player_sheets_filters_title),
          subtitle = "Brightness, contrast, saturation and deband",
          enabled = filtersEnabled,
          onClick = onEnterFiltersPanel,
        )
      }

      // 2. Enhancements & Advanced
      if (anime4KUiState.isAvailable) {
        item(key = "section_anime4k") {
          Column(verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
            PlayerSheetSectionHeader(stringResource(R.string.anime4k_mode_title))
            if (anime4KUiState.isHighResolution && !anime4KUiState.enableIn4k) {
              Text(
                text = stringResource(R.string.ui_not_available_for_4k_8k_video),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
            }
            FlowRow(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
              verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
            ) {
              Anime4KManager.Mode.entries.forEach { mode ->
                SidePanelFilterCapsule(
                  label = stringResource(mode.titleRes),
                  selected = anime4KUiState.selectedMode == mode.name,
                  enabled = anime4KEnabled && (anime4KUiState.allowHighRes || mode == Anime4KManager.Mode.OFF),
                  onClick = { onAnime4KModeSelected(mode) },
                )
              }
            }
          }
        }
      }

      if (showStatistics) {
        item(key = "section_stats") {
          Column(verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
            PlayerSheetSectionHeader(stringResource(R.string.player_sheets_stats_page_title))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
              items(9, key = { it }) { page ->
                val label =
                  when (page) {
                    0 -> stringResource(R.string.player_sheets_tracks_off)
                    8 -> stringResource(R.string.player_sheets_stats_page_console)
                    else -> stringResource(R.string.player_sheets_stats_page_chip, page)
                  }
                SidePanelFilterCapsule(
                  label = label,
                  selected = statisticsPage == page,
                  onClick = {
                    PlaybackSession.setStatisticsPage(page)
                    if (page != 0) onDismissRequest()
                  },
                )
              }
            }
          }
        }
      }

      if (mpvConfStorageLocation.isNotBlank()) {
        item(key = "action_lua") {
          MorePanelRow(
            icon = Icons.RoundedFilled.Code,
            title = if (selectedLuaScripts.isEmpty()) "Lua Scripts" else "Lua Scripts (${selectedLuaScripts.size})",
            subtitle = if (enableLuaScripts) "Custom mpv scripts enabled" else "Disabled",
            active = enableLuaScripts && selectedLuaScripts.isNotEmpty(),
            onClick = onEnterLuaScriptsPanel,
          )
        }
      }

      // 3. Settings Shortcut
      if (onEnterSettingsPanel != null) {
        item(key = "section_settings") {
          PlayerSheetSectionHeader("Settings")
        }
        item(key = "action_settings") {
          MorePanelRow(
            icon = Icons.RoundedFilled.Settings,
            title = "Player Settings",
            subtitle = "Playback, controls, subtitles and decoder options",
            onClick = onEnterSettingsPanel,
          )
        }
      }
    }
  }
}

@Composable
private fun MorePanelRow(
  icon: AppIcon,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  active: Boolean = false,
) {
  val colors = FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(FrameRadius.CardShape)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.985f)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          onClick = onClick,
        ),
    shape = FrameRadius.CardShape,
    color = if (active) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (active) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(PlayerPanelTokens.icon),
        tint =
          when {
            !enabled -> colors.textTertiary
            active -> colors.iconActive
            else -> colors.iconPrimary
          },
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = if (enabled) colors.textPrimary else colors.textTertiary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (active) colors.iconActive else colors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = colors.textSecondary,
      )
    }
  }
}

private val sleepTimerPresets = listOf(15, 30, 45, 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
  onDismissRequest: () -> Unit,
  onStartTimer: (Int) -> Unit,
  remainingTime: Int,
) {
  val colors = FrameTheme.colors
  val state =
    rememberTimePickerState(
      remainingTime / 3600,
      (remainingTime % 3600) / 60,
      is24Hour = true,
    )

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.timer_title),
    leadingIcon = Icons.RoundedFilled.Timer,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
      ) {
        sleepTimerPresets.forEach { minutes ->
          SidePanelFilterCapsule(
            label = "${minutes}m",
            selected = false,
            onClick = {
              onStartTimer(minutes * 60)
              onDismissRequest()
            },
          )
        }
      }
      TimeInput(state = state)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (remainingTime > 0) {
          FrameGhostButton(
            onClick = {
              onStartTimer(0)
              onDismissRequest()
            },
            contentColor = colors.error,
          ) {
            Text("Cancel timer", style = MaterialTheme.typography.labelLarge)
          }
        }
        FrameButton(
          onClick = {
            onStartTimer(state.hour * 3600 + state.minute * 60)
            onDismissRequest()
          },
        ) {
          Text("Start timer", style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}
