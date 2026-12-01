/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.wallpaperAwareBackgroundColor

private enum class FrameDestination(val label: String, val icon: AppIcon) {
  HOME("Home", Icons.RoundedFilled.Home),
  LIBRARY("Library", Icons.RoundedFilled.VideoLibrary),
  RADAR("Radar", Icons.RoundedFilled.Explore),
  SETTINGS("Settings", Icons.RoundedFilled.Settings),
}

@Composable
fun FrameMainShell() {
  var destination by rememberSaveable { mutableStateOf(FrameDestination.HOME) }
  var librarySection by rememberSaveable { mutableIntStateOf(0) }
  val isImeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
  val states = rememberSaveableStateHolder()

  BackHandler(enabled = destination != FrameDestination.HOME) { destination = FrameDestination.HOME }
  SideEffect { NavigationBarState.isNavBarVisible = !isImeOpen }
  DisposableEffect(Unit) {
    onDispose { NavigationBarState.isNavBarVisible = false }
  }

  Scaffold(
    containerColor = wallpaperAwareBackgroundColor(),
    bottomBar = {
      if (!isImeOpen) {
        Box(
          Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          val shape = RoundedCornerShape(32.dp)
          Surface(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 4.dp,
          ) {
            Row(Modifier.selectableGroup().padding(horizontal = 5.dp, vertical = 4.dp)) {
              for (tab in FrameDestination.entries) {
                val selected = tab == destination
                val scheme = MaterialTheme.colorScheme
                Column(
                  modifier = Modifier.weight(1f).heightIn(min = 56.dp).clip(shape).selectable(
                    selected = selected,
                    role = Role.Tab,
                    onClick = { destination = tab },
                  ),
                  verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Box(
                    Modifier.size(width = 48.dp, height = 26.dp).clip(shape)
                      .background(if (selected) scheme.secondaryContainer else Color.Transparent),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      tab.icon, contentDescription = null, modifier = Modifier.size(19.dp),
                      tint = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    tab.label,
                    color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    },
  ) { padding ->
    Crossfade(destination, modifier = Modifier.fillMaxSize(), animationSpec = tween(145), label = "Frame tabs") { tab ->
      states.SaveableStateProvider(tab.name) {
        val bottom = padding.calculateBottomPadding()
        when (tab) {
          FrameDestination.HOME -> FrameHomeTab(
            onNavigateToLibrary = {
              librarySection = it
              destination = FrameDestination.LIBRARY
            },
            onNavigateToRadar = { destination = FrameDestination.RADAR },
            bottomContentPadding = bottom,
          )
          FrameDestination.LIBRARY -> FrameLibraryTab(
            selectedSection = librarySection,
            onSectionSelected = { librarySection = it },
            bottomContentPadding = bottom,
          )
          FrameDestination.RADAR -> FrameRadarTab(
            onOpenMetadataSettings = { destination = FrameDestination.SETTINGS },
            bottomContentPadding = bottom,
          )
          FrameDestination.SETTINGS -> FrameSettingsTab(bottomContentPadding = bottom)
        }
      }
    }
  }
}
