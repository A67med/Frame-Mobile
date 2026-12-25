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
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.countOf
import com.a67med.frame.library.movieFacts
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSheet
import org.koin.compose.koinInject

/** Chooses movies from the library, for example for a collection. */
@Composable
internal fun FrameMoviePickerSheet(
  title: String,
  confirm: (Int) -> String,
  onDismiss: () -> Unit,
  onPicked: (List<LibraryMediaEntity>) -> Unit,
  isOffered: (LibraryMediaEntity) -> Boolean = { true },
) {
  val library by koinInject<FrameLibraryStore>().snapshot.collectAsState()
  var query by rememberSaveable { mutableStateOf("") }
  var chosen by remember { mutableStateOf(emptySet<Long>()) }
  val movies =
    remember(library, query) {
      library.movies
        .filter { isOffered(it) && (query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) || it.fileName.contains(query.trim(), ignoreCase = true)) }
        .sortedBy { it.title.lowercase() }
    }
  FrameSheet(
    onDismiss = onDismiss,
    title = title,
    scrollable = false,
    footer = {
      FrameButton(
        onClick = { onPicked(chosen.mapNotNull(library::mediaById)) },
        enabled = chosen.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
      ) { Text(confirm(chosen.size), style = MaterialTheme.typography.labelLarge) }
    },
  ) {
    FrameSearchField(query, { query = it }, "Search your movies", Modifier.fillMaxWidth())
    if (movies.isEmpty()) {
      FrameEmptyState(
        icon = Icons.RoundedFilled.SearchOff,
        title = "No movies found",
        message = if (query.isBlank()) "There are no more movies to add." else "Nothing in your library matches “${query.trim()}”.",
      )
    } else {
      LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 460.dp).padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        items(movies, key = { it.id }) { movie ->
          FrameMediaRow(
            title = movie.title,
            subtitle = movie.movieFacts().ifBlank { movie.fileName },
            imageUrl = FrameTmdbClient.posterUrl(movie.posterPath, "w185"),
            localUri = movie.documentUri,
            isSelected = movie.id in chosen,
            plain = true,
            onClick = { chosen = if (movie.id in chosen) chosen - movie.id else chosen + movie.id },
            trailing = { SelectionMark(movie.id in chosen) },
          )
        }
      }
    }
  }
}

/** The label of a button that adds [count] movies. */
internal fun addMoviesLabel(count: Int): String = if (count == 0) "Choose movies" else "Add ${countOf(count, "movie")}"
