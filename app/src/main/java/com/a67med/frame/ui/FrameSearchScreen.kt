/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.CairoTime
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCastMember
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.TmdbMovieDetail
import com.a67med.frame.core.TmdbPersonDetail
import com.a67med.frame.core.TmdbTvDetail
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.library.LocalCastSummary
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.library.localShowNameKey
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import java.util.Locale

@Serializable
object FrameSearchScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val transition = LocalNavAnimatedContentScope.current.transition
    var requestedFocus by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(transition) {
      if (!requestedFocus) {
        snapshotFlow { transition.currentState }.first { it == EnterExitState.Visible }
        focus.requestFocus()
        requestedFocus = true
      }
    }
    val libraryDao = koinInject<LibraryDao>()
    val tmdbClient = koinInject<FrameTmdbClient>()

    var query by rememberSaveable { mutableStateOf("") }
    var localHits by remember { mutableStateOf<List<LibraryMediaEntity>>(emptyList()) }
    var onlineHits by remember { mutableStateOf<List<TmdbMediaSummary>>(emptyList()) }
    var searchFailed by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(query.trim()) {
      searchFailed = false
      val trimmed = query.trim()
      if (trimmed.length < 2) {
        isSearching = false
        localHits = emptyList()
        onlineHits = emptyList()
        return@LaunchedEffect
      }
      isSearching = true
      onlineHits = emptyList()
      localHits = emptyList()
      kotlinx.coroutines.delay(100)
      localHits = libraryDao.searchLocalMedia(trimmed)
      if (tmdbClient.hasApiKey()) {
        kotlinx.coroutines.delay(200)
        onlineHits = tmdbClient.searchMulti(trimmed).onFailure { searchFailed = true }.getOrNull()
          ?.results.orEmpty().distinctBy { it.mediaType to it.id }.take(24)
      }
      isSearching = false
    }

    Scaffold(
      topBar = {
        Row(Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
          .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(onClick = { backStack.popSafely() }) { Icon(Icons.RoundedFilled.ArrowBack, "Back") }
          val colors = MaterialTheme.colorScheme
          Surface(Modifier.weight(1f).searchSurfaceTransition(), shape = CircleShape, color = colors.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Icon(Icons.RoundedFilled.Search, null, Modifier.size(20.dp))
              BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus)
                .semantics { contentDescription = "Search library and TMDB" },
                singleLine = true, cursorBrush = SolidColor(colors.primary),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                  Box {
                    if (query.isEmpty()) Text("Search films and shows", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    inner()
                  }
                })
              if (query.isNotEmpty()) {
                com.a67med.frame.theme.FrameIconButton(
                  onClick = { query = "" },
                  icon = Icons.RoundedFilled.Close,
                  contentDescription = "Clear search",
                  size = 34.dp,
                  iconSize = 18.dp,
                  tint = colors.onSurfaceVariant,
                )
              }
            }
          }
        }
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 32.dp),
      ) {
        if (searchFailed) {
          item {
            Text(
              "Online search unavailable",
              Modifier.padding(20.dp),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
        if (query.trim().length >= 2 && !searchFailed && !isSearching && localHits.isEmpty() && onlineHits.isEmpty()) {
          item {
            FrameEmptyState(
              icon = Icons.RoundedFilled.Search,
              title = "No matching titles",
              message = "Nothing matched \"${query.trim()}\" in your library or on TMDB.",
              primaryActionLabel = "Clear search",
              onPrimaryAction = { query = "" },
            )
          }
        }
        if (isSearching) {
          item {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
          }
        }
        if (localHits.isNotEmpty()) {
          item { FrameSectionHeader(title = "In Your Library") }
          items(localHits, key = { "local_${it.id}" }) { media ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 4.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    if (media.mediaKind == LocalMediaKind.EPISODE.name) {
                      backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = media.seriesTmdbId, localSeriesTitle = media.title, localSeriesKey = if (media.seriesTmdbId == null) "local:${media.localShowNameKey()}" else null))
                    } else {
                      backStack.navigateTo(FrameMovieDetailScreen(tmdbId = media.tmdbId, localMediaId = media.id))
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FrameAsyncImage(
                  localUri = media.documentUri,
                  url = FrameTmdbClient.posterUrl(media.posterPath, "w154"),
                  contentDescription = media.title,
                  modifier = Modifier.width(42.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(media.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(media.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
        if (onlineHits.isNotEmpty()) {
          item { FrameSectionHeader(title = "TMDB results") }
          items(onlineHits, key = { "${it.mediaType}_${it.id}" }) { hit ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 4.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    when (hit.mediaType) {
                      "person" -> backStack.navigateTo(FramePersonDetailScreen(hit.id))
                      "tv" -> backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = hit.id))
                      else -> backStack.navigateTo(FrameMovieDetailScreen(tmdbId = hit.id))
                    }
                  },
            ) {
              Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val img =
                  if (hit.mediaType == "person") {
                    FrameTmdbClient.profileUrl(hit.profilePath, "w185")
                  } else {
                    FrameTmdbClient.posterUrl(hit.posterPath, "w154")
                  }
                FrameAsyncImage(
                  url = img,
                  contentDescription = hit.displayTitle,
                  modifier = Modifier.width(42.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(hit.displayTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val label =
                    when (hit.mediaType) {
                      "person" -> hit.knownForDepartment ?: "Person"
                      "tv" -> "TV Series · ${hit.displayDate?.take(4) ?: ""}"
                      else -> "Movie · ${hit.displayDate?.take(4) ?: ""}"
                    }
                  Text(label.trimEnd(' ', '·'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
          }
        }
      }
    }
  }
}
