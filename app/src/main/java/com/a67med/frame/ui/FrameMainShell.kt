/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.app.ActivityManager
import android.os.Build
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.browser.NavigationGlassSurface
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.koin.compose.koinInject
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.rememberPagerState
import app.gyrolet.mpvrx.ui.utils.NavigationPager
import app.gyrolet.mpvrx.ui.utils.rememberTabNavigation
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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

internal enum class FrameDestination(val label: String, val icon: AppIcon) {
  HOME("Home", Icons.RoundedFilled.Home),
  LIBRARY("Library", Icons.RoundedFilled.VideoLibrary),
  RADAR("Radar", Icons.RoundedFilled.Explore),
  SETTINGS("Settings", Icons.RoundedFilled.Settings),
}

@Composable
fun FrameMainShell() {
  val context = LocalContext.current
  val setup = remember { context.getSharedPreferences("frame_setup", android.content.Context.MODE_PRIVATE) }
  var needsSetup by remember { mutableStateOf(!setup.getBoolean("complete", true)) }
  if (needsSetup) {
    FrameSetup {
      setup.edit().putBoolean("complete", true).apply()
      needsSetup = false
    }
    return
  }
  val pager = rememberPagerState { FrameDestination.entries.size }
  val navigate = rememberTabNavigation(pager)
  val destination = FrameDestination.entries[pager.currentPage]
  var librarySection by rememberSaveable { mutableIntStateOf(0) }
  val isImeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
  val navigation by koinInject<FramePreferences>().navigation.collectAsState()
  val material = effectiveMaterial(navigation)
  val backdrop = if (!isImeOpen && material != IslandMaterial.Solid) rememberHazeState() else null

  BackHandler(enabled = destination != FrameDestination.HOME) { navigate(FrameDestination.HOME.ordinal) }
  SideEffect { NavigationBarState.isNavBarVisible = !isImeOpen }
  DisposableEffect(Unit) {
    onDispose { NavigationBarState.isNavBarVisible = false }
  }

  Scaffold(
    containerColor = wallpaperAwareBackgroundColor(),
    bottomBar = {
      if (!isImeOpen) {
        FrameNavigationIsland(destination, { navigate(it.ordinal) }, style = navigation, backdrop = backdrop)
      }
    },
  ) { padding ->
    NavigationPager(
      state = pager,
      isMainNavigation = true,
      beyondViewportPageCount = 0,
      key = { FrameDestination.entries[it].name },
      modifier = Modifier.fillMaxSize().imePadding().then(if (backdrop == null) Modifier else Modifier.hazeSource(backdrop)),
    ) { page ->
      val tab = FrameDestination.entries[page]
      val bottom = padding.calculateBottomPadding()
      when (tab) {
        FrameDestination.HOME -> FrameHomeTab(
          onNavigateToLibrary = {
            librarySection = it
            navigate(FrameDestination.LIBRARY.ordinal)
          },
          onNavigateToRadar = { navigate(FrameDestination.RADAR.ordinal) },
          bottomContentPadding = bottom,
        )
        FrameDestination.LIBRARY -> FrameLibraryTab(
          selectedSection = librarySection,
          onSectionSelected = { librarySection = it },
          bottomContentPadding = bottom,
        )
        FrameDestination.RADAR -> FrameRadarTab(
          onOpenMetadataSettings = { navigate(FrameDestination.SETTINGS.ordinal) },
          bottomContentPadding = bottom,
        )
        FrameDestination.SETTINGS -> FrameSettingsTab(bottomContentPadding = bottom)
      }
    }
  }
}

@Composable
internal fun effectiveMaterial(style: NavigationStyle): IslandMaterial {
  val context = LocalContext.current
  val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
  return style.effectiveMaterial(Build.VERSION.SDK_INT, !lowRam && LocalView.current.isHardwareAccelerated)
}

@Composable
internal fun FrameNavigationIsland(
  destination: FrameDestination,
  onDestinationSelected: (FrameDestination) -> Unit,
  modifier: Modifier = Modifier,
  style: NavigationStyle = koinInject<FramePreferences>().navigation.collectAsState().value,
  backdrop: HazeState? = null,
  inset: Boolean = true,
) {
  val floating = style.shape != IslandShape.Edge
  val radius = when (style.shape) {
    IslandShape.Capsule -> 999f
    IslandShape.Rounded -> style.radius.toFloat()
    IslandShape.Edge -> 0f
  }
  val shape = if (style.shape == IslandShape.Capsule) CircleShape else RoundedCornerShape(radius.dp)
  val colors = MaterialTheme.colorScheme
  val material = effectiveMaterial(style)
  Box(
    modifier.fillMaxWidth()
      .then(if (inset) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) else Modifier)
      .padding(horizontal = if (floating) style.margin.dp else 0.dp, vertical = if (floating) 4.dp else 0.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.then(if (floating) Modifier.widthIn(max = 460.dp) else Modifier).fillMaxWidth().clip(shape)) {
      if (material == IslandMaterial.Solid || backdrop == null) {
        Box(Modifier.matchParentSize().background(colors.surfaceContainerHigh))
      } else {
        NavigationGlassSurface(backdrop, colors.surfaceContainer, style.intensity / 100f, Modifier.matchParentSize(), shape,
          radius, style.opacity / 100f, style.blur * (0.5f + style.intensity / 100f), style.highlight / 100f, material == IslandMaterial.Liquid)
      }
      Row(Modifier.selectableGroup().padding(horizontal = 4.dp)) {
        for (tab in FrameDestination.entries) {
          val selected = tab == destination
          val showLabel = style.labels == IslandLabels.Always || (style.labels == IslandLabels.Active && selected)
          val pill = selected && style.indicator == IslandIndicator.Pill
          Column(
            modifier = Modifier.weight(1f).heightIn(min = style.height.dp).clip(CircleShape).selectable(
              selected = selected, role = Role.Tab, onClick = { onDestinationSelected(tab) },
            ).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(Modifier.size(width = 46.dp, height = 26.dp).clip(CircleShape)
              .background(if (pill) colors.primaryContainer else Color.Transparent), contentAlignment = Alignment.Center) {
              Icon(tab.icon, contentDescription = if (showLabel) null else tab.label, modifier = Modifier.size(20.dp),
                tint = if (pill) colors.onPrimaryContainer else if (selected) colors.primary else colors.onSurfaceVariant)
            }
            if (showLabel) Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
              color = if (selected) colors.onSurface else colors.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
            if (selected && style.indicator == IslandIndicator.Dot) Box(Modifier.size(4.dp).background(colors.primary, CircleShape))
          }
        }
      }
    }
  }
}
