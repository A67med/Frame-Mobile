/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Redesigned Audio Side Panel.
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AudioChannels
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.PlayerSheetSectionHeader
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.TrackNode
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.theme.FrameRadioButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import kotlinx.collections.immutable.ImmutableList
import org.koin.compose.koinInject
import java.util.Locale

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
  val (embeddedTracks, externalTracks) =
    remember(tracks) { tracks.partition { track -> track.external != true } }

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
            label = "Add track",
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
            label = "Audio sync",
            enabled = delayControlEnabled,
            onClick = onOpenDelayPanel,
          )
        }
      }

      if (embeddedTracks.isNotEmpty()) {
        item(key = "embedded_audio_tracks_header") {
          PlayerSheetSectionHeader(stringResource(R.string.player_sheets_embedded_audio_tracks))
        }
        itemsIndexed(embeddedTracks, key = { _, track -> "emb_${track.id}" }) { index, track ->
          AudioTrackCard(
            track = track,
            isSelected = track.isSelected,
            onClick = { onSelect(track) },
            groupIndex = index,
            groupSize = embeddedTracks.size,
          )
        }
      }

      if (externalTracks.isNotEmpty()) {
        item(key = "external_audio_tracks_header") {
          PlayerSheetSectionHeader(stringResource(R.string.player_sheets_external_audio_tracks))
        }
        itemsIndexed(externalTracks, key = { _, track -> "ext_${track.id}" }) { index, track ->
          AudioTrackCard(
            track = track,
            isSelected = track.isSelected,
            onClick = { onSelect(track) },
            groupIndex = index,
            groupSize = externalTracks.size,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AudioTrackCard(
  track: TrackNode,
  isSelected: Boolean,
  onClick: () -> Unit,
  groupIndex: Int,
  groupSize: Int,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val haptics = rememberAppHaptics()
  val interactionSource = remember { MutableInteractionSource() }
  val badges = audioTrackBadges(track)

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(FrameRadius.CardShape)
        .appPressFeedback(interactionSource, pressedScale = 0.985f)
        .selectable(
          selected = isSelected,
          role = Role.RadioButton,
          interactionSource = interactionSource,
          indication = null,
          onClick = {
            onClick()
            haptics.selection(true)
          },
        ),
    shape = FrameRadius.CardShape,
    color = if (isSelected) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (isSelected) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      FrameRadioButton(selected = isSelected, onClick = null)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = getTrackTitle(track),
          style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
          ),
          color = if (isSelected) colors.iconActive else colors.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        TrackBadgeFlow(badges = badges, selected = isSelected)
      }
    }
  }
}

@Composable
private fun audioTrackBadges(track: TrackNode): List<TrackBadge> {
  val defaultLabel = stringResource(R.string.theme_default)
  val externalLabel = stringResource(R.string.track_badge_external)
  return remember(track, defaultLabel, externalLabel) {
    buildList {
      track.effectiveLang?.takeIf(String::isNotBlank)?.let { add(TrackBadge(it.uppercase(Locale.ROOT))) }
      (track.codec?.takeIf(String::isNotBlank) ?: track.codecDesc?.takeIf(String::isNotBlank))
        ?.let { add(TrackBadge(it.uppercase(Locale.ROOT))) }
      track.demuxChannelCount?.takeIf { it > 0L }?.let { ch ->
        val label =
          when (ch) {
            1L -> "MONO"
            2L -> "2.0"
            6L -> "5.1"
            8L -> "7.1"
            else -> "${ch}CH"
          }
        add(TrackBadge(label))
      }
      if (track.default == true) add(TrackBadge(defaultLabel))
      if (track.external == true) add(TrackBadge(externalLabel))
    }.distinctBy(TrackBadge::text)
  }
}

@Composable
fun AudioTrackRow(
  title: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  groupIndex: Int = 0,
  groupSize: Int = 1,
) {
  val colors = FrameTheme.colors
  Surface(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier.fillMaxWidth(),
    shape = FrameRadius.CardShape,
    color = if (isSelected) colors.selectedCapsule else colors.surfaceSecondary,
    border =
      BorderStroke(
        1.dp,
        if (isSelected) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      FrameRadioButton(selected = isSelected, onClick = null, enabled = enabled)
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
        color =
          when {
            !enabled -> colors.textTertiary
            isSelected -> colors.accent
            else -> colors.textPrimary
          },
        modifier = Modifier.weight(1f),
      )
    }
  }
}
