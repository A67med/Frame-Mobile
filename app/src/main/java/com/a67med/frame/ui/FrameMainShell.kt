/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.wallpaperAwareBackgroundColor

private enum class FrameDestination(
  val label: String,
  val icon: AppIcon,
) {
  HOME("Home", Icons.RoundedFilled.Home),
  LIBRARY("Library", Icons.RoundedFilled.VideoLibrary),
  RADAR("Radar", Icons.RoundedFilled.Explore),
  FOLLOWING("Following", Icons.RoundedFilled.Person),
  YOU("You", Icons.RoundedFilled.AccountCircle),
}

/**
 * Primary 5-destination Frame mobile shell:
 * 1. Home
 * 2. Library
 * 3. Radar
 * 4. Following
 * 5. You
 *
 * Adapts cleanly between compact portrait bottom navigation and wide/landscape navigation rail,
 * respects IME visibility and edge-to-edge insets, and returns to Home on Back before exiting.
 */
@Composable
fun FrameMainShell() {
  var selectedDestination by rememberSaveable { mutableIntStateOf(0) }
  var librarySection by rememberSaveable { mutableIntStateOf(0) }

  val configuration = LocalConfiguration.current
  val useNavigationRail = configuration.screenWidthDp >= 720
  val density = LocalDensity.current
  val imeInsets = WindowInsets.ime
  val isImeOpen by remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) > 0 } }

  DisposableEffect(Unit) {
    onDispose {
      NavigationBarState.isNavBarVisible = false
      NavigationBarState.isDualPaneLayout = false
    }
  }
  SideEffect {
    NavigationBarState.isNavBarVisible = !useNavigationRail && !isImeOpen
  }

  // Predictive Back returns from secondary tabs to Home before exiting the app
  BackHandler(enabled = selectedDestination != 0) {
    selectedDestination = 0
  }

  val activeContent: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { bottomPad ->
    when (FrameDestination.entries[selectedDestination]) {
      FrameDestination.HOME ->
        FrameHomeTab(
          onNavigateToLibrary = { section ->
            librarySection = section
            selectedDestination = FrameDestination.LIBRARY.ordinal
          },
          onNavigateToRadar = { selectedDestination = FrameDestination.RADAR.ordinal },
          onNavigateToYou = { selectedDestination = FrameDestination.YOU.ordinal },
          bottomContentPadding = bottomPad,
        )
      FrameDestination.LIBRARY ->
        FrameLibraryTab(
          initialSection = librarySection,
          bottomContentPadding = bottomPad,
        )
      FrameDestination.RADAR ->
        FrameRadarTab(
          onOpenMetadataSettings = { selectedDestination = FrameDestination.YOU.ordinal },
          bottomContentPadding = bottomPad,
        )
      FrameDestination.FOLLOWING ->
        FrameFollowingTab(
          onOpenMetadataSettings = { selectedDestination = FrameDestination.YOU.ordinal },
          bottomContentPadding = bottomPad,
        )
      FrameDestination.YOU ->
        FrameYouTab(
          bottomContentPadding = bottomPad,
        )
    }
  }

  if (useNavigationRail) {
    Scaffold(containerColor = wallpaperAwareBackgroundColor()) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier = Modifier.fillMaxHeight(),
        ) {
          FrameDestination.entries.forEachIndexed { index, dest ->
            NavigationRailItem(
              selected = selectedDestination == index,
              onClick = { selectedDestination = index },
              icon = { Icon(dest.icon, contentDescription = dest.label) },
              label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
          }
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          activeContent(innerPadding.calculateBottomPadding())
        }
      }
    }
  } else {
    Scaffold(
      containerColor = wallpaperAwareBackgroundColor(),
      bottomBar = {
        if (!isImeOpen) {
          NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            FrameDestination.entries.forEachIndexed { index, dest ->
              NavigationBarItem(
                selected = selectedDestination == index,
                onClick = { selectedDestination = index },
                icon = { Icon(dest.icon, contentDescription = dest.label) },
                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Box(modifier = Modifier.fillMaxSize()) {
        activeContent(innerPadding.calculateBottomPadding())
      }
    }
  }
}

