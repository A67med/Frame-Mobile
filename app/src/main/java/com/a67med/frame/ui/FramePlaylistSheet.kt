/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.database.repository.PlaylistItemInput
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.canNamePlaylist
import com.a67med.frame.music.songCount
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Puts songs into a new playlist or one of the existing ones. */
@Composable
internal fun FramePlaylistSheet(
  items: List<PlaylistItemInput>,
  subtitle: String,
  onDismiss: () -> Unit,
  onDone: (message: String) -> Unit,
  title: String = "Add to playlist",
  suggestedName: String = "",
) {
  val feed = koinInject<FrameMusicFeed>()
  val scope = rememberCoroutineScope()
  val playlists by feed.playlists.collectAsState()
  var name by rememberSaveable { mutableStateOf(suggestedName) }
  var isWorking by remember { mutableStateOf(false) }
  val paths = remember(items) { items.mapTo(linkedSetOf()) { it.filePath } }

  fun save(work: suspend () -> String) {
    if (isWorking) return
    isWorking = true
    scope.launch {
      val message =
        try {
          work()
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          "Couldn’t save the playlist"
        }
      onDismiss()
      onDone(message)
    }
  }

  FrameSheet(onDismiss = onDismiss, title = title, subtitle = subtitle) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      FrameTextField(name, { name = it.take(80) }, placeholder = "New playlist", modifier = Modifier.weight(1f))
      FrameButton(
        enabled = canNamePlaylist(name) && !isWorking,
        onClick = {
          save {
            feed.createPlaylist(name, items)
            "Created “${name.trim()}”"
          }
        },
      ) { Text("Create", style = MaterialTheme.typography.labelLarge) }
    }
    val existing = playlists.orEmpty()
    if (existing.isNotEmpty()) {
      FramePanel(Modifier.padding(top = 14.dp)) {
        existing.forEachIndexed { index, playlist ->
          if (index > 0) FrameDivider()
          val new = paths.count { it !in playlist.paths }
          FrameActionRow(
            title = playlist.name,
            subtitle = if (new == 0) "Already here" else playlist.facts,
            enabled = new > 0 && !isWorking,
            leading = { PlaylistCover(playlist, CoverSize.ROW, Modifier.size(42.dp)) },
            onClick = {
              save {
                feed.addToPlaylist(playlist.id, items)
                if (paths.size == 1) "Added to “${playlist.name}”" else "Added ${songCount(new)} to “${playlist.name}”"
              }
            },
          )
        }
      }
    }
  }
}

@Composable
internal fun PlaylistCover(
  playlist: com.a67med.frame.music.MusicPlaylist,
  size: CoverSize,
  modifier: Modifier = Modifier,
) {
  MusicCollage(playlist.songs, size, modifier, icon = if (playlist.isFavorites) Icons.RoundedFilled.FavoriteBorder else Icons.RoundedFilled.QueueMusic)
}
