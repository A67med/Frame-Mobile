/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.player.Sheets
import app.gyrolet.mpvrx.ui.player.controls.components.ControlsButton
import app.gyrolet.mpvrx.ui.player.controls.components.PlayerTitlePill
import app.gyrolet.mpvrx.ui.player.controls.components.SubtitleStatusCapsule
import app.gyrolet.mpvrx.ui.player.controls.components.playerButtonContentColor
import app.gyrolet.mpvrx.ui.theme.spacing

@Composable
fun TopLeftPlayerControlsLandscape(
  mediaTitle: String?,
  onBackPress: () -> Unit,
  onOpenSheet: (Sheets) -> Unit,
  viewModel: PlayerViewModel,
) {
  PlayerButtonTheme {
    val playlistModeEnabled = viewModel.hasPlaylistSupport()

    Column(
      modifier = Modifier.width(IntrinsicSize.Max),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
      ) {
        ControlsButton(
          icon = Icons.RoundedFilled.ArrowBack,
          onClick = onBackPress,
          color = playerButtonContentColor(),
          modifier = Modifier.size(48.dp),
        )

        PlayerTitlePill(
          title = mediaTitle,
          playlistInfo = viewModel.getPlaylistInfo(),
          onOpenInfo = { onOpenSheet(Sheets.MediaInfo) },
          onOpenPlaylist = if (playlistModeEnabled) ({ onOpenSheet(Sheets.Playlist) }) else null,
          modifier =
            Modifier.layout { measurable, constraints ->
              if (constraints.maxWidth < 48.dp.roundToPx()) {
                layout(0, 0) {}
              } else {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
              }
            },
        )
      }

      SubtitleStatusCapsule(viewModel, onClick = { onOpenSheet(Sheets.SubtitleTracks) }, modifier = Modifier.padding(start = MaterialTheme.spacing.medium, top = 4.dp))
    }
  }
}
