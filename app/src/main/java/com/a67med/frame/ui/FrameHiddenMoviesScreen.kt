/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Hidden Movies management screen under Settings -> Library -> Hidden Movies.
 */

package com.a67med.frame.ui

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameVideoWidgetSelector
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
object FrameHiddenMoviesScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val frameColors = FrameTheme.colors
    val libraryDao = koinInject<LibraryDao>()
    val watchHistoryDao = koinInject<WatchHistoryDao>()
    val libraryManager = koinInject<SmartLibraryManager>()

    val hiddenMovies by remember(libraryDao) { libraryDao.observeHiddenMovies() }.collectAsState(initial = emptyList())
    val history by remember(watchHistoryDao) { watchHistoryDao.observeHistory() }.collectAsState(initial = emptyList())
    val progressByUri = remember(history) { history.associateBy { it.documentUri } }
    val progressByKey = remember(history) { history.associateBy { it.mediaKey } }
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
      containerColor = frameColors.background,
      contentWindowInsets = WindowInsets(0),
      snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
      topBar = {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FrameIconButton(
            onClick = { backStack.popSafely() },
            icon = Icons.RoundedFilled.ArrowBack,
            contentDescription = "Back",
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Hidden Movies",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
              color = frameColors.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (hiddenMovies.isNotEmpty()) {
              Text(
                text = "${hiddenMovies.size} ${if (hiddenMovies.size == 1) "movie" else "movies"} hidden from Library",
                style = MaterialTheme.typography.labelMedium,
                color = frameColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      },
    ) { padding ->
      if (hiddenMovies.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxSize().padding(padding),
          verticalArrangement = Arrangement.Center,
        ) {
          FrameEmptyState(
            icon = Icons.RoundedFilled.VisibilityOff,
            title = "No hidden movies",
            message = "Long-press any movie poster in your Library and choose Hide from Library. Hidden files stay untouched on your device and keep their watch progress.",
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(padding),
          contentPadding =
            PaddingValues(
              start = 16.dp,
              end = 16.dp,
              top = 6.dp,
              bottom = 32.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(hiddenMovies, key = { it.id }) { movie ->
            val progress = progressByUri[movie.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(movie)]
            HiddenMovieRow(
              movie = movie,
              progress = progress,
              fileSizeLabel =
                movie.fileSize.takeIf { it > 0L }?.let { Formatter.formatShortFileSize(context, it) },
              onUnhide = {
                scope.launch {
                  if (libraryManager.unhideMovie(movie.id)) {
                    snackbar.showSnackbar("Restored \"${movie.title}\" to Library")
                  }
                }
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HiddenMovieRow(
  movie: LibraryMediaEntity,
  progress: WatchProgressEntity?,
  fileSizeLabel: String?,
  onUnhide: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val year = movie.releaseDate?.take(4) ?: movie.parsedYear?.toString()
  val runtime = movie.runtimeMinutes?.takeIf { it > 0 }?.let { "${it} min" }
  val genre = movie.genresCsv.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
  val metadataLine = listOfNotNull(year, runtime, genre, fileSizeLabel).joinToString(" · ")
  val progressFraction = progress?.posterProgress()
  val statusLine =
    when {
      progress?.watched == true -> "Watched"
      progress != null && progressFraction != null ->
        FrameVideoWidgetSelector.formatRemainingTime(progress.positionMs, progress.durationMs)
          .ifBlank { "In progress" }
      else -> null
    }

  Surface(
    shape = FrameRadius.CardShape,
    color = frameColors.surfacePanel,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(movie.posterPath, "w185"),
        localUri = movie.documentUri,
        contentDescription = movie.title,
        modifier = Modifier.width(52.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
        placeholderContent = { FrameMark(Modifier.size(22.dp)) },
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = movie.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = frameColors.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (metadataLine.isNotBlank()) {
          Text(
            text = metadataLine,
            style = MaterialTheme.typography.bodySmall,
            color = frameColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (!statusLine.isNullOrBlank()) {
          Text(
            text = statusLine,
            style = MaterialTheme.typography.labelSmall,
            color = if (progress?.watched == true) frameColors.success else frameColors.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (progressFraction != null && progressFraction > 0f) {
          LinearProgressIndicator(
            progress = { progressFraction },
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            color = frameColors.progressActive,
            trackColor = frameColors.progressTrack,
          )
        }
      }
      Surface(
        onClick = onUnhide,
        shape = RoundedCornerShape(999.dp),
        color = frameColors.selectedCapsule,
        border = BorderStroke(1.dp, frameColors.borderSubtle),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Visibility,
            contentDescription = null,
            tint = frameColors.accent,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Unhide",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
          )
        }
      }
    }
  }
}
