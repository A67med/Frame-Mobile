/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Redesigned Audio Side Panel.
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AudioChannels
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.PlayerSheetSectionHeader
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.TrackNode
import com.a67med.frame.player.byLanguage
import com.a67med.frame.player.trackText
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import kotlinx.collections.immutable.ImmutableList
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioTracksSheet(
  tracks: ImmutableList<TrackNode>,
  onSelect: (TrackNode) -> Unit,
  onAddAudioTrack: () -> Unit,
  onOpenDelayPanel: () -> Unit,
  onOpenEqualizerSheet: (() -> Unit)? = null,
  onDismissRequest: () -> Unit,
  delayControlEnabled: Boolean = true,
  equalizerControlEnabled: Boolean = true,
  audioChannelsEnabled: Boolean = true,
  reverseStereoEnabled: Boolean = true,
  audioEffectsEnabled: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val audioPreferences = koinInject<AudioPreferences>()
  val audioChannels by audioPreferences.audioChannels.collectAsState()
  val volumeNormalization by audioPreferences.volumeNormalization.collectAsState()
  val drcEnabled by audioPreferences.drcEnabled.collectAsState()
  val spatialAudio by audioPreferences.spatialAudio.collectAsState()
  val preferred by audioPreferences.preferredLanguages.collectAsState()
  val (added, embedded) = remember(tracks, preferred) { tracks.byLanguage(preferred).partition { it.external == true } }

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.ui_audio_tab),
    leadingIcon = Icons.RoundedFilled.Headset,
  ) {
    LazyColumn(
      modifier = modifier.fillMaxWidth(),
      contentPadding = PlayerPanelTokens.contentPadding,
      verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
    ) {
      // Quick actions strip
      item(key = "audio_quick_actions") {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
        ) {
          SidePanelQuickPill(
            icon = Icons.RoundedFilled.Add,
            label = "Add file",
            onClick = onAddAudioTrack,
          )
          if (onOpenEqualizerSheet != null) {
            SidePanelQuickPill(
              icon = Icons.RoundedFilled.Equalizer,
              label = stringResource(R.string.btn_label_equalizer),
              enabled = equalizerControlEnabled,
              onClick = onOpenEqualizerSheet,
            )
          }
          SidePanelQuickPill(
            icon = Icons.RoundedFilled.AvTimer,
            label = "Sync",
            enabled = delayControlEnabled,
            onClick = onOpenDelayPanel,
          )
        }
      }

      fun rows(
        title: String,
        tracks: List<TrackNode>,
      ) {
        if (tracks.isEmpty()) return
        item(key = title) { PlayerSheetSectionHeader(title) }
        items(tracks, key = { it.id }) { track ->
          val text = remember(track) { trackText(track) }
          PanelChoiceRow(
            title = text.title,
            facts = text.facts.joinToString(" · "),
            selected = track.isSelected,
            onClick = { onSelect(track) },
            modifier = frameItemMotion(),
          )
        }
      }
      rows("In this video", embedded)
      rows("Added", added)
      if (tracks.isEmpty()) {
        item(key = "no_audio") {
          Text(
            text = "This video has no sound. You can add an audio file.",
            style = MaterialTheme.typography.bodySmall,
            color = FrameTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
          )
        }
      }

      item(key = "audio_channels_and_effects") {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
          PlayerSheetSectionHeader(stringResource(R.string.pref_audio_channels))
          FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
            verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
          ) {
            AudioChannels.entries.forEach { channel ->
              SidePanelFilterCapsule(
                label = stringResource(id = channel.title),
                selected = audioChannels == channel,
                enabled = if (channel == AudioChannels.ReverseStereo) reverseStereoEnabled else audioChannelsEnabled,
                onClick = {
                  audioPreferences.audioChannels.set(channel)
                  if (channel == AudioChannels.ReverseStereo) {
                    PlaybackSession.setPropertyString(AudioChannels.AutoSafe.property, AudioChannels.AutoSafe.value)
                  } else {
                    PlaybackSession.setPropertyString(channel.property, channel.value)
                  }
                },
              )
            }
          }

          PlayerSheetSectionHeader(stringResource(R.string.pref_audio_effects))
          AudioToggleRow(
            title = stringResource(R.string.pref_audio_volume_normalization_title),
            checked = volumeNormalization,
            enabled = audioEffectsEnabled,
            onCheckedChange = audioPreferences.volumeNormalization::set,
          )
          AudioToggleRow(
            title = stringResource(R.string.pref_audio_drc_title),
            checked = drcEnabled,
            enabled = audioEffectsEnabled,
            onCheckedChange = audioPreferences.drcEnabled::set,
          )
          AudioToggleRow(
            title = stringResource(R.string.pref_audio_spatial_title),
            checked = spatialAudio,
            enabled = audioEffectsEnabled,
            onCheckedChange = audioPreferences.spatialAudio::set,
          )
        }
      }
    }
  }
}

@Composable
private fun AudioToggleRow(
  title: String,
  checked: Boolean,
  enabled: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val colors = FrameTheme.colors
  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(FrameRadius.CardShape)
        .toggleable(
          value = checked,
          enabled = enabled,
          role = Role.Switch,
          onValueChange = onCheckedChange,
        ),
    shape = FrameRadius.CardShape,
    color = colors.surfacePanel,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        color = if (enabled) colors.textPrimary else colors.textTertiary,
        modifier = Modifier.weight(1f),
      )
      FrameSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
  }
}
