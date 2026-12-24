/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.countOf
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatAgo
import com.a67med.frame.library.formatRating
import com.a67med.frame.theme.ChartPart
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameBarRow
import com.a67med.frame.theme.FrameColumnChart
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameLoadingState
import com.a67med.frame.theme.FrameMeterRow
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSplitBar
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameListPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.text.NumberFormat

/** The library in numbers. Worked out here and only while the screen is open. */
@Serializable
object FrameInsightsScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val library by koinInject<FrameLibraryStore>().snapshot.collectAsState()
    val dao = koinInject<LibraryDao>()
    val folders by remember(dao) { dao.observeFolders() }.collectAsState(null)
    val tabs = koinInject<FrameTabRequests>()
    val snackbar = remember { SnackbarHostState() }
    val actions = rememberFrameMediaActions(snackbar)
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }
    val insights by produceState<LibraryInsights?>(null, library, folders) {
      val known = folders
      if (library.isLoaded && known != null) value = withContext(Dispatchers.Default) { LibraryInsights.of(library, known) }
    }

    fun openLibrary(filters: LibraryFilters) {
      tabs.openLibrary(LIBRARY_MOVIES, filters)
      while (backStack.size > 1) backStack.removeLastOrNull()
    }

    FrameScreen(title = "Insights", onBack = { backStack.popSafely() }, isScrolled = scrolled, snackbar = snackbar) { bars ->
      val shown = insights
      when {
        shown == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { FrameLoadingState() }
        shown.isEmpty ->
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            FrameEmptyState(
              icon = Icons.RoundedFilled.Insights,
              title = "Nothing to count yet",
              message = "Add a folder with movies or shows, and this page tells you what is in it.",
              primaryActionLabel = "Choose folders",
              onPrimaryAction = { backStack.navigateTo(FrameSourceFoldersScreen) },
            )
          }
        else ->
          LazyColumn(
            state = listState,
            contentPadding = frameListPadding(bars, horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            item(key = "headline") { Headline(shown) }
            item(key = "watched") { WatchedPanel(shown) }
            item(key = "genres") { GenrePanel(shown) { openLibrary(LibraryFilters(genres = setOf(it))) } }
            if (shown.decades.size > 1) {
              item(key = "decades") {
                ChartPanel("Years") {
                  val most = shown.decades.maxBy { it.value }
                  FrameColumnChart(shown.decades, "Most are from the ${most.label}.")
                }
              }
            }
            shown.middleRating?.let { middle ->
              item(key = "ratings") {
                ChartPanel("Ratings") { FrameColumnChart(shown.ratings, "Half of your titles are rated ★ ${formatRating(middle)} or higher.") }
              }
            }
            item(key = "added") {
              ChartPanel("Added in the last year") {
                FrameColumnChart(
                  shown.added,
                  if (shown.addedLately > 0) "${countOf(shown.addedLately, "video")} in the last 30 days." else "Nothing new in the last 30 days.",
                )
              }
            }
            item(key = "storage") { StoragePanel(shown) }
            if (shown.sizes.isNotEmpty()) {
              item(key = "sizes") {
                val context = LocalContext.current
                ChartPanel("File sizes in GB") { FrameColumnChart(shown.sizes, "Half of the files are smaller than ${context.size(shown.typicalBytes)}.") }
              }
            }
            item(key = "largest") { LargestPanel(shown.largest, actions::show) }
            item(key = "folders") { FoldersPanel(shown) { backStack.navigateTo(FrameSourceFoldersScreen) } }
            item(key = "note") {
              Text(
                "Counted on this device, from your folders and history. Hidden movies are left out.",
                style = MaterialTheme.typography.bodySmall,
                color = FrameTheme.colors.textTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
            }
          }
      }
    }
  }
}

private fun number(value: Number): String = NumberFormat.getIntegerInstance().format(value)

private fun counted(
  count: Int,
  one: String,
  many: String = one + "s",
) = "${number(count)} ${if (count == 1) one else many}"

private fun Context.size(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)

@Composable
private fun Headline(insights: LibraryInsights) {
  val context = LocalContext.current
  val colors = FrameTheme.colors
  val parts =
    listOfNotNull(
      (insights.movies to if (insights.movies == 1) "movie" else "movies").takeIf { insights.movies > 0 },
      (insights.shows to if (insights.shows == 1) "show" else "shows").takeIf { insights.shows > 0 },
      (insights.episodes to if (insights.episodes == 1) "episode" else "episodes").takeIf { insights.episodes > 0 },
    )
  Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      buildAnnotatedString {
        parts.forEachIndexed { index, (count, word) ->
          if (index > 0) append(if (index == parts.lastIndex) " and " else ", ")
          withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)) { append(number(count)) }
          append(" $word")
        }
      },
      style = MaterialTheme.typography.headlineMedium,
      color = colors.textSecondary,
      modifier = Modifier.semantics { heading() },
    )
    val hours = insights.length.totalMinutes / 60
    val length =
      when {
        hours < 1 -> null
        insights.length.estimatedMinutes > 0 || insights.length.unknown > 0 -> "About ${number(hours)} ${if (hours == 1L) "hour" else "hours"} to watch"
        else -> "${number(hours)} ${if (hours == 1L) "hour" else "hours"} to watch"
      }
    Text(
      listOfNotNull(length, insights.bytes.takeIf { it > 0 }?.let { "${context.size(it)} on your storage" }).joinToString(" · "),
      style = MaterialTheme.typography.bodyLarge,
      color = colors.textPrimary,
    )
    val known = insights.length
    if (known.totalMinutes > 0 && (known.estimatedMinutes > 0 || known.unknown > 0)) {
      Text(
        listOfNotNull(
          known.measuredMinutes.takeIf { it >= 60 }?.let { "${number(it / 60)} h measured while playing" },
          known.estimatedMinutes.takeIf { it > 0 }?.let { "${number(maxOf(1L, it / 60))} h estimated from TMDB running times" },
          known.unknown.takeIf { it > 0 }?.let { "${counted(it, "video")} without a known length" },
        ).joinToString(", ").replaceFirstChar(Char::uppercase) + ".",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
      )
    }
  }
}

@Composable
private fun WatchedPanel(insights: LibraryInsights) {
  FramePanel(title = "Watched") {
    Column(Modifier.padding(vertical = 6.dp)) {
      if (insights.movies > 0) Meter("Movies", insights.watchedMovies, insights.movies)
      if (insights.episodes > 0) Meter("Episodes", insights.watchedEpisodes, insights.episodes)
      if (insights.shows > 0) Meter("Shows seen to the end", insights.finishedShows, insights.shows)
      if (insights.started > 0) {
        Text(
          "${counted(insights.started, "video")} started and not finished.",
          style = MaterialTheme.typography.bodySmall,
          color = FrameTheme.colors.textSecondary,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun Meter(
  label: String,
  done: Int,
  all: Int,
) = FrameMeterRow(label, "${number(done)} of ${number(all)}", done.toFloat() / all)

@Composable
private fun GenrePanel(
  insights: LibraryInsights,
  onOpen: (String) -> Unit,
) {
  if (insights.genres.isEmpty()) return
  var showsAll by rememberSaveable { mutableStateOf(false) }
  val most = insights.genres.first().second
  FramePanel(title = "Genres") {
    Column(Modifier.padding(vertical = 6.dp)) {
      for ((genre, count) in if (showsAll) insights.genres else insights.genres.take(7)) {
        FrameBarRow(genre, number(count), count.toFloat() / most, onClick = { onOpen(genre) }, onClickLabel = "Show in the library")
      }
    }
    if (insights.genres.size > 7) {
      FrameDivider()
      FrameActionRow(if (showsAll) "Show fewer" else "Show all ${insights.genres.size}", { showsAll = !showsAll })
    }
  }
}

@Composable
private fun ChartPanel(
  title: String,
  content: @Composable ColumnScope.() -> Unit,
) {
  FramePanel(title = title) { Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), content = content) }
}

@Composable
private fun StoragePanel(insights: LibraryInsights) {
  val context = LocalContext.current
  val colors = FrameTheme.colors
  val known = insights.qualities.filter { it.quality != null }
  FramePanel(title = "Storage") {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(context.size(insights.bytes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Text(
          "in ${counted(insights.files, "file")}" + if (insights.filesWithoutSize > 0) ", ${number(insights.filesWithoutSize)} of them without a known size" else "",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.textSecondary,
        )
      }
      if (known.isNotEmpty() && insights.bytes > 0) {
        FrameSplitBar(
          insights.qualities.map { share ->
            ChartPart(
              label = "${share.quality?.label ?: "Not in the file name"} · ${counted(share.files, "file")}",
              figure = context.size(share.bytes),
              share = share.bytes.toFloat() / insights.bytes,
              step = share.quality?.ordinal,
            )
          },
        )
        Text("Picture quality as written in the file names.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
      }
    }
  }
}

@Composable
private fun LargestPanel(
  files: List<LibraryMediaEntity>,
  onOpen: (LibraryMediaEntity) -> Unit,
) {
  if (files.isEmpty()) return
  var showsAll by rememberSaveable { mutableStateOf(false) }
  val context = LocalContext.current
  FramePanel(title = "Largest files") {
    for (file in if (showsAll) files else files.take(5)) {
      FrameMediaRow(
        title = listOfNotNull(file.title, file.episodeCode()).joinToString(" · "),
        subtitle = context.size(file.fileSize),
        supporting = file.fileName,
        supportingLines = 1,
        imageUrl = FrameTmdbClient.posterUrl(file.posterPath, "w185"),
        localUri = file.documentUri,
        plain = true,
        onClick = { onOpen(file) },
      )
    }
    if (files.size > 5) {
      FrameDivider()
      FrameActionRow(if (showsAll) "Show fewer" else "Show ${files.size}", { showsAll = !showsAll })
    }
  }
}

@Composable
private fun FoldersPanel(
  insights: LibraryInsights,
  onOpen: () -> Unit,
) {
  if (insights.folders.isEmpty()) return
  val context = LocalContext.current
  val most = insights.folders.maxOf { it.bytes }.coerceAtLeast(1)
  FramePanel(title = "Folders") {
    Column(Modifier.padding(vertical = 6.dp)) {
      for (share in insights.folders) {
        val folder = share.folder
        val state =
          when (folder.access) {
            FolderAccess.AVAILABLE -> if (folder.lastScannedAt > 0) "scanned ${formatAgo(folder.lastScannedAt)}" else "not scanned yet"
            FolderAccess.PERMISSION_LOST -> "access was withdrawn"
            FolderAccess.UNREACHABLE -> "storage not connected"
          }
        FrameBarRow(folder.displayName, context.size(share.bytes), share.bytes.toFloat() / most, supporting = "${counted(share.files, "file")} · $state")
      }
    }
    FrameDivider()
    FrameActionRow("Manage folders", onOpen, icon = Icons.RoundedFilled.FolderOpen)
  }
}
