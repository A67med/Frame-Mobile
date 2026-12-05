/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.app.ActivityManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.browser.LocalNavigationBarHeight
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.browser.NavigationGlassSurface
import app.gyrolet.mpvrx.ui.browser.music.MusicLibraryContent
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.LocalInAppMusicSheet
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.wallpaperAwareBackgroundColor
import app.gyrolet.mpvrx.ui.utils.NavigationPager
import app.gyrolet.mpvrx.ui.utils.rememberTabNavigation
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.music.MusicPlaybackCoordinator
import com.a67med.frame.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.koin.compose.koinInject

internal enum class FrameDestination(val label: String, val icon: AppIcon) {
  HOME("Home", Icons.RoundedFilled.Home),
  MUSIC("Music", Icons.RoundedFilled.Audiotrack),
  LIBRARY("Library", Icons.RoundedFilled.VideoLibrary),
  RADAR("Radar", Icons.RoundedFilled.Explore),
  SETTINGS("Settings", Icons.RoundedFilled.Settings),
}

internal fun visibleFrameDestinations(
  showMusic: Boolean,
  showRadar: Boolean,
): List<FrameDestination> =
  buildList {
    add(FrameDestination.HOME)
    if (showMusic) add(FrameDestination.MUSIC)
    add(FrameDestination.LIBRARY)
    if (showRadar) add(FrameDestination.RADAR)
    add(FrameDestination.SETTINGS)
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

  val framePrefs = koinInject<FramePreferences>()
  val navigation by framePrefs.navigation.collectAsState()
  val showMusicTab by framePrefs.showMusicTab.collectAsState()
  val showRadarTab by framePrefs.showRadarTab.collectAsState()
  val visibleDestinations =
    remember(showMusicTab, showRadarTab) {
      visibleFrameDestinations(showMusic = showMusicTab, showRadar = showRadarTab)
    }

  val musicSheet = LocalInAppMusicSheet.current
  LaunchedEffect(showMusicTab) {
    if (!showMusicTab) {
      musicSheet?.collapse()
      MusicPlaybackCoordinator.disableActiveMusic(context)
    }
  }

  val pager = rememberPagerState(initialPage = 0) { visibleDestinations.size }
  val navigate = rememberTabNavigation(pager)
  var lastActiveDestination by rememberSaveable { mutableStateOf(FrameDestination.HOME) }
  val safePage = pager.currentPage.coerceIn(0, (visibleDestinations.lastIndex).coerceAtLeast(0))
  val destination = visibleDestinations.getOrElse(safePage) { FrameDestination.HOME }

  LaunchedEffect(destination) {
    lastActiveDestination = destination
  }

  // Keep the user anchored on the same logical tab when Music or Radar is shown/hidden.
  LaunchedEffect(visibleDestinations) {
    val targetIndex = visibleDestinations.indexOf(lastActiveDestination).takeIf { it >= 0 } ?: 0
    if (pager.currentPage != targetIndex) {
      pager.scrollToPage(targetIndex)
    }
  }

  fun navigateToDestination(target: FrameDestination) {
    val index = visibleDestinations.indexOf(target)
    if (index >= 0) navigate(index)
  }

  var librarySection by rememberSaveable { mutableIntStateOf(0) }
  val isImeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
  val isSelectionOverlayActive = NavigationBarState.isInSelectionMode || NavigationBarState.shouldHideNavigationBar
  val showNavIsland = !isImeOpen && !isSelectionOverlayActive
  val reduceMotion = AppMotion.shouldReduceMotion()
  val material = effectiveMaterial(navigation)
  // Keep HazeState stable across IME transitions so NavigationPager never remounts or drops focus.
  val backdrop = if (material != IslandMaterial.Solid) rememberHazeState() else null

  BackHandler(enabled = destination != FrameDestination.HOME) { navigateToDestination(FrameDestination.HOME) }
  SideEffect { NavigationBarState.isNavBarVisible = showNavIsland }
  DisposableEffect(Unit) {
    onDispose { NavigationBarState.isNavBarVisible = false }
  }

  Scaffold(
    containerColor = wallpaperAwareBackgroundColor(),
    bottomBar = {
      AnimatedVisibility(
        visible = showNavIsland,
        enter =
          if (reduceMotion) {
            EnterTransition.None
          } else {
            slideInVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it } +
              fadeIn(animationSpec = tween(160))
          },
        exit =
          if (reduceMotion) {
            ExitTransition.None
          } else {
            slideOutVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)) { it } +
              fadeOut(animationSpec = tween(120))
          },
      ) {
        FrameNavigationIsland(
          destination = destination,
          onDestinationSelected = ::navigateToDestination,
          destinations = visibleDestinations,
          style = navigation,
          backdrop = backdrop,
          reportMetrics = true,
        )
      }
    },
  ) { padding ->
    val miniPlayerExtra =
      if (NavigationBarState.isMiniPlayerVisible) {
        NavigationBarState.miniPlayerHeight + NavigationBarState.floatingBarSpacing
      } else {
        0.dp
      }
    val tabBottomPadding = padding.calculateBottomPadding() + miniPlayerExtra

    NavigationPager(
      state = pager,
      isMainNavigation = true,
      beyondViewportPageCount = 0,
      key = { page -> visibleDestinations.getOrElse(page) { FrameDestination.HOME }.name },
      modifier = Modifier.fillMaxSize().imePadding().then(if (backdrop == null) Modifier else Modifier.hazeSource(backdrop)),
    ) { page ->
      val tab = visibleDestinations.getOrElse(page) { FrameDestination.HOME }
      when (tab) {
        FrameDestination.HOME -> FrameHomeTab(
          onNavigateToLibrary = {
            librarySection = it
            navigateToDestination(FrameDestination.LIBRARY)
          },
          onNavigateToRadar = {
            if (showRadarTab) {
              navigateToDestination(FrameDestination.RADAR)
            } else {
              navigateToDestination(FrameDestination.SETTINGS)
            }
          },
          bottomContentPadding = tabBottomPadding,
        )
        FrameDestination.MUSIC -> CompositionLocalProvider(LocalNavigationBarHeight provides NavigationBarState.bottomOverlayClearance) {
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
          ) {
            MusicLibraryContent(modifier = Modifier.fillMaxSize())
          }
        }
        FrameDestination.LIBRARY -> FrameLibraryTab(
          selectedSection = librarySection,
          onSectionSelected = { librarySection = it },
          bottomContentPadding = tabBottomPadding,
        )
        FrameDestination.RADAR -> FrameRadarTab(
          onOpenMetadataSettings = { navigateToDestination(FrameDestination.SETTINGS) },
          bottomContentPadding = tabBottomPadding,
        )
        FrameDestination.SETTINGS -> FrameSettingsTab(bottomContentPadding = tabBottomPadding)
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
  destinations: List<FrameDestination> = FrameDestination.entries,
  reportMetrics: Boolean = false,
) {
  val floating = style.shape != IslandShape.Edge
  val dockProgress = if (reportMetrics && floating) NavigationBarState.dockProgress.coerceIn(0f, 1f) else 0f
  val baseRadius = when (style.shape) {
    IslandShape.Capsule -> 32f
    IslandShape.Rounded -> style.radius.toFloat()
    IslandShape.Edge -> 0f
  }
  val topRadius = baseRadius * (1f - dockProgress) + 10f * dockProgress
  val radius = when (style.shape) {
    IslandShape.Capsule -> if (dockProgress > 0.01f) baseRadius else 999f
    IslandShape.Rounded -> style.radius.toFloat()
    IslandShape.Edge -> 0f
  }
  val shape =
    when {
      style.shape == IslandShape.Edge -> RoundedCornerShape(0.dp)
      dockProgress > 0.01f ->
        RoundedCornerShape(
          topStart = topRadius.dp,
          topEnd = topRadius.dp,
          bottomStart = baseRadius.dp,
          bottomEnd = baseRadius.dp,
        )
      style.shape == IslandShape.Capsule -> CircleShape
      else -> RoundedCornerShape(baseRadius.dp)
    }
  val colors = MaterialTheme.colorScheme
  val material = effectiveMaterial(style)
  val density = LocalDensity.current
  val reduceMotion = AppMotion.shouldReduceMotion()
  val compactFiveTabs = destinations.size >= 5
  Box(
    modifier.fillMaxWidth()
      .then(if (inset) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) else Modifier)
      .padding(horizontal = if (floating) style.margin.dp else 0.dp, vertical = if (floating) 4.dp else 0.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier
        .then(if (floating) Modifier.widthIn(max = 460.dp) else Modifier)
        .fillMaxWidth()
        .then(
          if (reportMetrics) {
            Modifier.onGloballyPositioned { coords ->
              val bounds = coords.boundsInRoot()
              with(density) {
                NavigationBarState.updateNavigationMetrics(
                  height = coords.size.height.toDp(),
                  bottomSpacing = if (floating) 4.dp else 0.dp,
                  width = coords.size.width.toDp(),
                  leftOffset = bounds.left.toDp(),
                )
              }
            }
          } else {
            Modifier
          },
        )
        .clip(shape),
    ) {
      if (material == IslandMaterial.Solid || backdrop == null) {
        Box(Modifier.matchParentSize().background(colors.surfaceContainerHigh))
      } else {
        NavigationGlassSurface(backdrop, colors.surfaceContainer, style.intensity / 100f, Modifier.matchParentSize(), shape,
          radius, style.opacity / 100f, style.blur * (0.5f + style.intensity / 100f), style.highlight / 100f, material == IslandMaterial.Liquid)
      }
      Row(Modifier.selectableGroup().padding(horizontal = if (compactFiveTabs) 3.dp else 4.dp)) {
        for (tab in destinations) {
          val selected = tab == destination
          val showLabel = style.labels == IslandLabels.Always || (style.labels == IslandLabels.Active && selected)
          val pill = selected && style.indicator == IslandIndicator.Pill
          val pillBg by animateColorAsState(
            targetValue = if (pill) colors.primaryContainer else Color.Transparent,
            animationSpec = tween(if (reduceMotion) 0 else 180),
            label = "nav_pill_bg",
          )
          val iconTint by animateColorAsState(
            targetValue = if (pill) colors.onPrimaryContainer else if (selected) colors.primary else colors.onSurfaceVariant,
            animationSpec = tween(if (reduceMotion) 0 else 180),
            label = "nav_icon_tint",
          )
          Column(
            modifier = Modifier.weight(1f).heightIn(min = style.height.dp).clip(CircleShape).selectable(
              selected = selected, role = Role.Tab, onClick = { onDestinationSelected(tab) },
            ).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(
              Modifier
                .size(width = if (compactFiveTabs) 42.dp else 46.dp, height = 26.dp)
                .clip(CircleShape)
                .background(pillBg),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                tab.icon,
                contentDescription = if (showLabel) null else tab.label,
                modifier = Modifier.size(20.dp),
                tint = iconTint,
              )
            }
            if (showLabel) {
              Text(
                tab.label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (selected && style.indicator == IslandIndicator.Dot) {
              Box(Modifier.size(4.dp).background(colors.primary, CircleShape))
            }
          }
        }
      }
    }
  }
}
