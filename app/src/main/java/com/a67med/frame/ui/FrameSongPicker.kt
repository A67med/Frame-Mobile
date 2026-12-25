/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.a67med.frame.core.closestFirst
import com.a67med.frame.core.searchWords
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.facts
import com.a67med.frame.music.matches
import com.a67med.frame.music.songCount
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameTheme
import org.koin.compose.koinInject

/** Chooses songs for a playlist. The chosen ones stay chosen while the search changes. */
@Composable
internal fun FrameSongPickerSheet(
  title: String,
  /** Songs that are in the playlist already. */
  present: Set<String>,
  onPicked: (List<MusicSong>) -> Unit,
  onDismiss: () -> Unit,
) {
  val library by koinInject<MusicLibraryStore>().library.collectAsState()
  var search by rememberSaveable { mutableStateOf("") }
  // In the order in which they were tapped, which is the order they get in the playlist.
  var chosen by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }
  val songs =
    remember(library, search, present) {
      val new = library?.songs.orEmpty().filter { it.path !in present }
      val words = searchWords(search)
      if (words.isEmpty()) new else new.filter { it.matches(words) }.closestFirst(words.joinToString(" ")) { it.title }
    }
  FrameSheet(
    onDismiss = onDismiss,
    title = title,
    scrollable = false,
    footer = {
      FrameButton(
        onClick = { onPicked(chosen.mapNotNull { library?.song(it) }) },
        enabled = chosen.isNotEmpty(),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
      ) { Text(if (chosen.isEmpty()) "Choose songs" else "Add ${songCount(chosen.size)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
    },
  ) {
    FrameSearchField(search, { search = it }, "Search songs, artists, albums", Modifier.fillMaxWidth().padding(bottom = 8.dp))
    if (songs.isEmpty()) {
      Text(
        if (search.isBlank()) "Every song of your library is in this playlist." else "Nothing matches “${search.trim()}”.",
        style = MaterialTheme.typography.bodyMedium,
        color = FrameTheme.colors.textSecondary,
        modifier = Modifier.padding(vertical = 24.dp),
      )
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      items(songs, key = { it.id }) { song ->
        FrameSongRow(
          title = song.title,
          subtitle = song.facts,
          isSelected = song.id in chosen,
          onClick = { chosen = if (song.id in chosen) chosen - song.id else chosen + song.id },
        ) { SongRowCover(song, null) }
      }
    }
  }
}
