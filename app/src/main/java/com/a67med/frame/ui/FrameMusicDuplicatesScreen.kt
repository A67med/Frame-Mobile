/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.library.countOf
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.formatLength
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.songCount
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

/** Songs that are in the folders more than once. Frame only shows them: what goes is the user's decision alone. */
@Serializable
object FrameMusicDuplicatesScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val library by koinInject<MusicLibraryStore>().library.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val actions = rememberFrameMusicActions(snackbar)
    val listState = rememberLazyListState()
    var kind by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val all = library?.copies.orEmpty()
    val sameFile = all.count { it.isSameFile }
    val hasBoth = sameFile in 1 until all.size
    val shown = if (kind == null || !hasBoth) all else all.filter { it.isSameFile == kind }
    FrameScreen(
      title = "Duplicate songs",
      subtitle = if (all.isEmpty()) null else "${songCount(all.size)} in more than one file",
      onBack = { backStack.popSafely() },
      isScrolled = rememberIsScrolled(listState),
      snackbar = snackbar,
    ) { bars ->
      when {
        library == null -> {}
        all.isEmpty() -> CareEmpty(Icons.RoundedFilled.Layers, "No duplicates", "When the same song is in your folders more than once, you can compare the files here.")
        else ->
          LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
            careIntro {
              CareText("Tap a file to listen to it. Copies of the same file show once in your lists. Nothing is deleted without you.")
              if (hasBoth) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FrameChip("All", kind == null, { kind = null }, count = all.size)
                  FrameChip("Same file", kind == true, { kind = true }, count = sameFile)
                  FrameChip("Same song", kind == false, { kind = false }, count = all.size - sameFile)
                }
              }
            }
            items(shown, key = { it.key }, contentType = { "group" }) { group ->
              val first = group.songs.first()
              Column(frameItemMotion().fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FrameSectionHeader(
                  first.title,
                  subtitle =
                    joinFacts(
                      first.artistLabel,
                      if (group.isSameFile) "The same file ${countOf(group.songs.size, "time")}" else countOf(group.songs.size, "different file"),
                      "${Formatter.formatShortFileSize(context, group.spareBytes)} to spare".takeIf { group.spareBytes > 0 },
                    ),
                  horizontalPadding = 4.dp,
                )
                FramePanel {
                  group.songs.forEachIndexed { index, song ->
                    if (index > 0) FrameDivider()
                    FrameActionRow(
                      title = song.fileName,
                      subtitle = "${song.fileFacts(context)}\n${song.folderPath}",
                      leading = { MusicCover(song, CoverSize.ROW, Modifier.size(42.dp)) },
                      trailing = { SongMenuButton(song.fileName) { actions.show(song) } },
                      onClick = { actions.play(group.songs, index) },
                    )
                  }
                }
              }
            }
          }
      }
    }
  }
}

/** “FLAC · 24 MB · 912 kbps · 3:45” */
private fun MusicSong.fileFacts(context: Context): String =
  joinFacts(
    format,
    size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
    if (size > 0 && durationMs > 0) "${size * 8 / durationMs} kbps" else null,
    formatLength(durationMs),
  )
