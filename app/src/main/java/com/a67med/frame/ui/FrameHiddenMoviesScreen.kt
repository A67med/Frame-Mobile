/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.movieFacts
import com.a67med.frame.library.posterProgress
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
object FrameHiddenMoviesScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val dao = koinInject<LibraryDao>()
    val manager = koinInject<SmartLibraryManager>()
    val library by koinInject<FrameLibraryStore>().snapshot.collectAsState()
    val loaded by remember(dao) { dao.observeHiddenMovies() }.collectAsState(null)
    val movies = loaded.orEmpty()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }

    fun show(restored: List<LibraryMediaEntity>) {
      scope.launch {
        restored.forEach { manager.unhideMovie(it.id) }
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(if (restored.size == 1) "“${restored.first().title}” is back in the library" else "${countOf(restored.size, "movie")} are back in the library")
      }
    }

    FrameScreen(
      title = "Hidden movies",
      subtitle = if (movies.isEmpty()) null else countOf(movies.size, "movie"),
      onBack = { backStack.popSafely() },
      isScrolled = scrolled,
      snackbar = snackbar,
      actions = {
        if (movies.size > 1) {
          FrameGhostButton({ show(movies) }) { Text("Show all", style = MaterialTheme.typography.labelLarge) }
        }
      },
    ) { bars ->
      if (loaded != null && movies.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          FrameEmptyState(
            icon = Icons.RoundedFilled.VisibilityOff,
            title = "No hidden movies",
            message = "Hold a movie in the library and choose Hide. The file and its progress stay as they are.",
          )
        }
      }
      LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        items(movies, key = { it.id }) { movie ->
          val progress = library.fileProgressOf(movie)
          FrameMediaRow(
            title = movie.title,
            subtitle = movie.movieFacts(withGenre = true).ifBlank { movie.fileName },
            supporting = movie.fileLine(),
            supportingLines = 1,
            imageUrl = FrameTmdbClient.posterUrl(movie.posterPath, "w185"),
            localUri = movie.documentUri,
            watched = progress?.watched == true,
            progress = progress?.posterProgress(),
            trailing = {
              FrameGhostButton({ show(listOf(movie)) }, contentColor = FrameTheme.colors.accent) { Text("Show", style = MaterialTheme.typography.labelLarge) }
            },
            modifier = frameItemMotion(),
          )
        }
      }
    }
  }
}
