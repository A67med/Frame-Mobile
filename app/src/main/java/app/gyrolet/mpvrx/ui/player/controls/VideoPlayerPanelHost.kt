/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player.controls

import app.gyrolet.mpvrx.presentation.components.VideoControlStyle
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.gyrolet.mpvrx.presentation.components.LocalVideoPanelDismiss
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.videoPanelMotion
import app.gyrolet.mpvrx.ui.player.Panels
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.player.Sheets
import app.gyrolet.mpvrx.ui.theme.AppMotion

private class DismissHandler {
  var intercept: (() -> Unit)? = null
}

private val LocalDismissHandler = compositionLocalOf<DismissHandler?> { null }

// Nested pickers and pending saves take priority over closing the entire surface.
@Composable
internal fun InterceptVideoPanelDismiss(onDismiss: () -> Unit) {
  val handler = LocalDismissHandler.current ?: return
  val latest by rememberUpdatedState(onDismiss)
  DisposableEffect(handler) {
    handler.intercept = { latest() }
    onDispose { handler.intercept = null }
  }
}

private sealed interface VideoPage {
  data class Sheet(val value: Sheets) : VideoPage
  data class Panel(val value: Panels) : VideoPage
  data object Drawer : VideoPage
}

@Composable
internal fun VideoPlayerPanelHost(
  sheet: Sheets,
  panel: Panels,
  drawerVisible: Boolean,
  viewModel: PlayerViewModel,
  onDismiss: () -> Unit,
  sheetContent: @Composable (Sheets, () -> Unit) -> Unit,
  drawerContent: @Composable (() -> Unit) -> Unit,
) {
  val settingsState = rememberSaveableStateHolder()
  // Frame stepping uses the video itself as a full-screen scrub target.
  if (sheet == Sheets.FrameNavigation) {
    sheetContent(sheet, onDismiss)
    return
  }

  val requested =
    when {
      panel != Panels.None -> VideoPage.Panel(panel)
      sheet != Sheets.None -> VideoPage.Sheet(sheet)
      drawerVisible -> VideoPage.Drawer
      else -> null
    }
  // A hardware key or a player action can clear the selection before the exit finishes.
  var lastPage by remember { mutableStateOf<VideoPage?>(null) }
  val page = requested ?: lastPage ?: return
  if (requested != null && requested != lastPage) SideEffect { lastPage = requested }
  val handler = remember(page) { DismissHandler() }
  val swiping by viewModel.isPlaylistSwipeActive.collectAsState()
  val swipeOffset by viewModel.playlistSwipeOffset.collectAsState()
  val playlist = page is VideoPage.Sheet && page.value == Sheets.Playlist

  PlayerSheet(
    videoPageKey = page,
    confirmDismiss = {
      val intercept = handler.intercept
      if (requested != null) intercept?.invoke()
      requested == null || intercept == null
    },
    isSwipeActive = playlist && swiping,
    swipeOffset = if (playlist) swipeOffset else 0f,
    onDismissRequest = {
      lastPage = null
      if (requested != null) onDismiss()
    },
  ) {
    val dismiss = checkNotNull(LocalVideoPanelDismiss.current)
    LaunchedEffect(requested) {
      if (requested == null) dismiss()
    }
    VideoControlStyle(panel = true) {
      Crossfade(
        targetState = page,
        modifier = Modifier.fillMaxSize(),
        animationSpec = videoPanelMotion(AppMotion.playerReducedMotion()),
        label = "video_panel_sections",
      ) { section ->
        CompositionLocalProvider(LocalDismissHandler provides handler.takeIf { section == page }) {
          when (section) {
            is VideoPage.Sheet -> sheetContent(section.value, dismiss)
            is VideoPage.Panel -> PlayerPanelContent(section.value, panel, viewModel, settingsState, dismiss)
            VideoPage.Drawer -> drawerContent(dismiss)
          }
        }
      }
    }
  }
}
