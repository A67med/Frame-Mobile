/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.dragElevation
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.ui.utils.rememberReorderFeedback
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.library.countOf
import com.a67med.frame.theme.FrameDragHandle
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.moved
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * Arranges Home. Each card previews what its section holds right now, so the list reads as a small
 * version of Home itself, and every change is there at once.
 */
@Serializable
object FrameHomeLayoutScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val preferences = koinInject<FramePreferences>()
    val feed = koinInject<FrameHomeFeed>()
    val scope = rememberCoroutineScope()
    val loaded by feed.model.collectAsState()
    val storedOrder by preferences.homeSectionOrder.collectAsState()
    val storedHidden by preferences.homeHiddenSections.collectAsState()
    val hidden = remember(storedHidden) { HomeLayout.decodeHidden(storedHidden) }
    var order by remember { mutableStateOf(HomeLayout.decode(storedOrder)) }
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(storedOrder) { if (!isDragging) order = HomeLayout.decode(storedOrder) }
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }
    val feedback = rememberReorderFeedback()
    val reorder =
      rememberReorderableLazyListState(listState) { from, to ->
        isDragging = true
        order = order.moved(order.indexOfFirst { it.name == from.key }, order.indexOfFirst { it.name == to.key })
        feedback.move(from.index, to.index)
      }

    fun save() {
      isDragging = false
      preferences.homeSectionOrder.set(HomeLayout.encode(order))
    }

    FrameScreen(
      title = "Edit Home",
      onBack = { backStack.popSafely() },
      isScrolled = scrolled,
      snackbar = snackbar,
      actions = {
        if (storedOrder.isNotEmpty() || hidden.isNotEmpty()) {
          FrameGhostButton(
            onClick = {
              val before = storedOrder to storedHidden
              preferences.homeSectionOrder.set("")
              preferences.homeHiddenSections.set(emptySet())
              scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                if (snackbar.showSnackbar("Home is back to its usual order", "Undo") == SnackbarResult.ActionPerformed) {
                  preferences.homeSectionOrder.set(before.first)
                  preferences.homeHiddenSections.set(before.second)
                }
              }
            },
          ) { Text("Reset", style = MaterialTheme.typography.labelLarge) }
        }
      },
    ) { bars ->
      val model = loaded ?: HomeModel()
      LazyColumn(
        state = listState,
        contentPadding = frameListPadding(bars),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        item(key = "hero") { HeroPreview(model.hero.firstOrNull()) }
        items(order, key = { it.name }) { section ->
          ReorderableItem(reorder, key = section.name) { dragging ->
            val index = order.indexOf(section)
            SectionCard(
              section = section,
              model = model,
              isLoaded = loaded != null,
              isVisible = section !in hidden,
              onVisibleChange = { visible ->
                val next = if (visible) hidden - section else hidden + section
                preferences.homeHiddenSections.set(next.mapTo(hashSetOf()) { it.name })
              },
              modifier = Modifier.shadow(dragElevation(dragging), FrameRadius.CardShape),
              handle = {
                FrameDragHandle(
                  label = section.title,
                  feedback = feedback,
                  canMoveUp = index > 0,
                  canMoveDown = index < order.lastIndex,
                  onMove = { up ->
                    order = order.moved(index, if (up) index - 1 else index + 1)
                    save()
                  },
                  onDropped = ::save,
                )
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HeroPreview(item: HeroItem?) {
  val colors = FrameTheme.colors
  Box(
    Modifier.fillMaxWidth().height(112.dp).clip(FrameRadius.CardShape).background(colors.surfacePanel).border(1.dp, colors.borderSubtle, FrameRadius.CardShape),
  ) {
    if (item != null) {
      FrameAsyncImage(
        url = FrameTmdbClient.backdropUrl(item.backdropPath) ?: FrameTmdbClient.posterUrl(item.posterPath),
        localUri = item.uri,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
      )
      Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.12f)))))
    }
    Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp)) {
      val content = if (item != null) Color.White else colors.textPrimary
      Text("Featured", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = content)
      Text(item?.title ?: "Fills with your films", style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text("Always on top", style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
    }
  }
}

@Composable
private fun SectionCard(
  section: HomeSectionId,
  model: HomeModel,
  isLoaded: Boolean,
  isVisible: Boolean,
  onVisibleChange: (Boolean) -> Unit,
  modifier: Modifier,
  handle: @Composable () -> Unit,
) {
  val colors = FrameTheme.colors
  Column(
    modifier
      .fillMaxWidth()
      .clip(FrameRadius.CardShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
      .padding(top = 6.dp, bottom = 12.dp),
  ) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      handle()
      Column(Modifier.weight(1f).padding(end = 10.dp)) {
        Text(section.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (isVisible) colors.textPrimary else colors.textSecondary)
        Text(section.purpose, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
      }
      FrameSwitch(isVisible, onVisibleChange, Modifier.semantics { contentDescription = "Show ${section.title}" })
    }
    Box(Modifier.padding(start = 52.dp, end = 14.dp, top = 8.dp).alpha(if (isVisible) 1f else 0.4f).clearAndSetSemantics {}) {
      if (isLoaded && !model.has(section)) {
        Text("Empty right now, so Home skips it", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
      } else {
        SectionPreview(section, model)
      }
    }
  }
}

@Composable
private fun SectionPreview(
  section: HomeSectionId,
  model: HomeModel,
) {
  when (section) {
    HomeSectionId.QUICK_ACCESS -> PreviewWords(listOf("Open file", "Play link"))
    HomeSectionId.CONTINUE_WATCHING -> PreviewStills(model.continueWatching.map { FrameTmdbClient.backdropUrl(it.backdropPath, "w300") to it.uri })
    HomeSectionId.YOUR_NEXT_WATCH -> PreviewPosters(model.nextWatch.map { it.posterPath to it.documentUri })
    HomeSectionId.RECENTLY_ADDED -> PreviewPosters(model.recentlyAdded.map { it.posterPath to it.media.documentUri })
    HomeSectionId.COLLECTIONS -> PreviewStills(model.collections.map { FrameTmdbClient.backdropUrl(it.backdropPath, "w300") to it.local.firstOrNull()?.media?.documentUri })
    HomeSectionId.GENRES -> PreviewWords(model.genres.map { it.name })
    HomeSectionId.RECENTLY_WATCHED -> PreviewPosters(model.recentlyWatched.map { it.posterPath to it.media?.documentUri })
    HomeSectionId.SURPRISE_ME -> PreviewPosters(listOfNotNull(model.surprise).map { it.posterPath to it.documentUri })
    HomeSectionId.YOUR_LIBRARY -> PreviewWords(listOf(countOf(model.stats.movies, "movie"), countOf(model.stats.shows, "show"), countOf(model.stats.episodes, "episode")))
  }
}

@Composable
private fun PreviewPosters(posters: List<Pair<String?, String?>>) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    posters.take(5).forEach { (path, uri) ->
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(path, "w185"),
        localUri = uri,
        contentDescription = null,
        maxDimensionPx = 320,
        modifier = Modifier.size(width = 36.dp, height = 54.dp).clip(FrameRadius.PosterShape),
      )
    }
  }
}

@Composable
private fun PreviewStills(stills: List<Pair<String?, String?>>) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    stills.take(3).forEach { (url, uri) ->
      FrameAsyncImage(
        url = url,
        localUri = uri,
        contentDescription = null,
        maxDimensionPx = 320,
        modifier = Modifier.size(width = 80.dp, height = 45.dp).clip(FrameRadius.PosterShape),
      )
    }
  }
}

@Composable
private fun PreviewWords(words: List<String>) {
  val colors = FrameTheme.colors
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    words.take(3).forEach { word ->
      Text(
        word,
        style = MaterialTheme.typography.labelSmall,
        color = colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(FrameRadius.CapsuleShape).background(colors.selectedCapsule).padding(horizontal = 10.dp, vertical = 5.dp),
      )
    }
  }
}
