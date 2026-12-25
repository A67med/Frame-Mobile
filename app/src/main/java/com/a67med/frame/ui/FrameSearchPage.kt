/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.flow.first

/**
 * The frame of a page that is one search. Its field takes the keyboard when the page has opened, but
 * not again when the user comes back from a result.
 */
@Composable
internal fun FrameSearchPage(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholder: String,
  onBack: () -> Unit,
  /** Goes on the field, which grows out of the button that opened the page. */
  fieldModifier: Modifier,
  isScrolled: Boolean,
  onSearch: () -> Unit = {},
  snackbar: SnackbarHostState? = null,
  /** What narrows the results down. It stays under the field. */
  filters: @Composable () -> Unit = {},
  content: @Composable (PaddingValues) -> Unit,
) {
  val colors = FrameTheme.colors
  val focus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  val transition = LocalNavAnimatedContentScope.current.transition
  var hadFocus by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(transition) {
    if (hadFocus) return@LaunchedEffect
    // The keyboard would make the opening page jump.
    snapshotFlow { transition.currentState }.first { it == EnterExitState.Visible }
    runCatching { focus.requestFocus() }
    keyboard?.show()
    hadFocus = true
  }
  Scaffold(
    containerColor = colors.background,
    contentColor = colors.textPrimary,
    contentWindowInsets = WindowInsets(0),
    snackbarHost = { if (snackbar != null) SnackbarHost(snackbar, Modifier.navigationBarsPadding().imePadding()) },
    topBar = {
      val ground by animateColorAsState(if (isScrolled) colors.surfaceSecondary else colors.background, frameMotion().fade(), label = "searchBarGround")
      Column(Modifier.fillMaxWidth().background(ground).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(
          Modifier.fillMaxWidth().heightIn(min = FrameSizes.TopBarHeight).padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FrameIconButton(
            {
              keyboard?.hide()
              onBack()
            },
            Icons.RoundedFilled.ArrowBack,
            "Back",
            containerColor = ground,
          )
          FrameSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = placeholder,
            modifier = Modifier.weight(1f).then(fieldModifier),
            onSearch = {
              keyboard?.hide()
              onSearch()
            },
            focus = focus,
          )
        }
        filters()
      }
    },
    content = content,
  )
}
