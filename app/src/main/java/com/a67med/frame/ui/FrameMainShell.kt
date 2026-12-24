/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.browser.LocalNavigationBarHeight
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.browser.music.MusicLibraryContent
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.LocalInAppMusicSheet
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.NavigationPager
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import app.gyrolet.mpvrx.ui.utils.rememberTabNavigation
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.music.MusicPlaybackCoordinator
import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FrameNavIndicatorStyle
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTheme
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/**
 * Exact five primary destinations in fixed order:
 * Home -> Music -> Library -> Radar -> Settings.
 */
internal enum class FrameDestination(
  val label: String,
  val outlineIcon: AppIcon,
  val filledIcon: AppIcon,
) {
  HOME("Home", Icons.RoundedFilled.Home, Icons.Filled.Home),
  MUSIC("Music", Icons.RoundedFilled.Audiotrack, Icons.Filled.Music),
  LIBRARY("Library", Icons.RoundedFilled.VideoLibrary, Icons.Filled.Library),
  RADAR("Radar", Icons.RoundedFilled.Explore, Icons.Filled.Radar),
  SETTINGS("Settings", Icons.RoundedFilled.Settings, Icons.Filled.Settings),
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
  val navStyle by framePrefs.navBarStyle.collectAsState()
  val navIndicatorStyle by framePrefs.navIndicatorStyle.collectAsState()
  val scrollAwareNav by framePrefs.scrollAwareNavigation.collectAsState()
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

  var librarySection by rememberSaveable { mutableIntStateOf(0) }
  var scrollHidden by remember { mutableStateOf(false) }
  var scrollDeltaAccum by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(destination, scrollAwareNav) {
    scrollHidden = false
    scrollDeltaAccum = 0f
  }

  // Keep the user anchored on the same logical tab when Music or Radar visibility changes.
  LaunchedEffect(visibleDestinations) {
    val targetIndex = visibleDestinations.indexOf(lastActiveDestination).takeIf { it >= 0 } ?: 0
    if (pager.currentPage != targetIndex) pager.scrollToPage(targetIndex)
    snapshotFlow { pager.settledPage }.collect { page ->
      visibleDestinations.getOrNull(page)?.let { lastActiveDestination = it }
    }
  }

  val tabs = koinInject<FrameTabRequests>()
  val request by tabs.request.collectAsState()
  LaunchedEffect(request, visibleDestinations) {
    val wanted = request ?: return@LaunchedEffect
    wanted.librarySection?.let { librarySection = it }
    val index = visibleDestinations.indexOf(wanted.destination)
    if (index >= 0) {
      lastActiveDestination = wanted.destination
      pager.scrollToPage(index)
    }
    tabs.done(wanted)
  }

  fun navigateToDestination(target: FrameDestination) {
    val index = visibleDestinations.indexOf(target)
    if (index >= 0) {
      scrollHidden = false
      scrollDeltaAccum = 0f
      navigate(index)
    }
  }

  val scrollAwareConnection =
    remember(scrollAwareNav) {
      object : NestedScrollConnection {
        override fun onPreScroll(
          available: Offset,
          source: NestedScrollSource,
        ): Offset {
          if (!scrollAwareNav || source != NestedScrollSource.UserInput) return Offset.Zero
          val dy = available.y
          if (kotlin.math.abs(dy) < 0.5f) return Offset.Zero
          if ((dy < 0f && scrollDeltaAccum > 0f) || (dy > 0f && scrollDeltaAccum < 0f)) {
            scrollDeltaAccum = 0f
          }
          scrollDeltaAccum += dy
          if (scrollDeltaAccum < -52f && !scrollHidden) {
            scrollHidden = true
            scrollDeltaAccum = 0f
          } else if (scrollDeltaAccum > 28f && scrollHidden) {
            scrollHidden = false
            scrollDeltaAccum = 0f
          }
          return Offset.Zero
        }
      }
    }

  val shellDensity = LocalDensity.current
  val imeInsets = WindowInsets.ime
  val isImeOpen by remember(shellDensity, imeInsets) { derivedStateOf { imeInsets.getBottom(shellDensity) > 0 } }
  val isSelectionOverlayActive = NavigationBarState.isInSelectionMode || NavigationBarState.shouldHideNavigationBar
  val showNavChrome = !isImeOpen && !isSelectionOverlayActive && !scrollHidden
  val reduceMotion = AppMotion.shouldReduceMotion()
  val isStandardBar = navStyle == FrameNavBarStyle.STANDARD_BAR
  val colors = FrameTheme.colors

  BackHandler(enabled = destination != FrameDestination.HOME) { navigateToDestination(FrameDestination.HOME) }
  SideEffect {
    NavigationBarState.isNavBarVisible = !isImeOpen && !isSelectionOverlayActive
    NavigationBarState.isStandardNavBar = isStandardBar
    NavigationBarState.isScrollHidden = scrollAwareNav && scrollHidden && !isImeOpen && !isSelectionOverlayActive
  }
  DisposableEffect(Unit) {
    onDispose {
      NavigationBarState.isNavBarVisible = false
      NavigationBarState.isScrollHidden = false
    }
  }

  // Reserve stable bottom inset padding so scroll-aware hiding never causes layout jumps.
  val stableNavClearance =
    if (isStandardBar) {
      FrameSizes.NavBarHeight
    } else {
      FrameSizes.NavIslandClearance
    }
  val safeBottomInset =
    with(LocalDensity.current) {
      WindowInsets.safeDrawing.getBottom(this).toDp()
    }
  val miniPlayerExtra =
    if (NavigationBarState.isMiniPlayerVisible) {
      NavigationBarState.miniPlayerHeight + if (isStandardBar) 4.dp else 12.dp
    } else {
      0.dp
    }
  val tabBottomPadding = stableNavClearance + safeBottomInset + miniPlayerExtra

  Scaffold(
    containerColor = colors.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
  ) { _ ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .nestedScroll(scrollAwareConnection),
    ) {
      NavigationPager(
        state = pager,
        isMainNavigation = true,
        beyondViewportPageCount = 0,
        key = { page -> visibleDestinations.getOrElse(page) { FrameDestination.HOME }.name },
        modifier = Modifier.fillMaxSize().imePadding(),
      ) { page ->
        val tab = visibleDestinations.getOrElse(page) { FrameDestination.HOME }
        when (tab) {
          FrameDestination.HOME -> FrameHomeTab(
            onNavigateToLibrary = {
              librarySection = it
              navigateToDestination(FrameDestination.LIBRARY)
            },
            bottomContentPadding = tabBottomPadding,
          )
          FrameDestination.MUSIC -> CompositionLocalProvider(LocalNavigationBarHeight provides tabBottomPadding) {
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

      AnimatedVisibility(
        visible = showNavChrome,
        modifier = Modifier.align(Alignment.BottomCenter),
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
        FrameBottomNavigation(
          destination = destination,
          onDestinationSelected = ::navigateToDestination,
          style = navStyle,
          indicatorStyle = navIndicatorStyle,
          destinations = visibleDestinations,
          inset = true,
          reportMetrics = true,
        )
      }
    }
  }
}

/**
 * Shared Frame navigation bar used in the live shell AND in Settings interactive previews.
 *
 * - Icons only (no visible text labels; accessibility labels preserved).
 * - Both navigation styles highlight the active tab with a smooth sliding capsule adapted per theme.
 * - Zero Liquid Glass, zero blur, opaque dark surfaces only.
 */
@Composable
internal fun FrameBottomNavigation(
  destination: FrameDestination,
  onDestinationSelected: (FrameDestination) -> Unit,
  style: FrameNavBarStyle,
  modifier: Modifier = Modifier,
  indicatorStyle: FrameNavIndicatorStyle = FrameNavIndicatorStyle.MOVING_CAPSULE,
  destinations: List<FrameDestination> = FrameDestination.entries,
  inset: Boolean = true,
  reportMetrics: Boolean = false,
) {
  val colors = FrameTheme.colors
  val density = LocalDensity.current
  val reduceMotion = AppMotion.shouldReduceMotion()
  val haptics = rememberAppHaptics()
  val isIsland = style == FrameNavBarStyle.NAVIGATION_ISLAND
  val useMovingCapsule = indicatorStyle == FrameNavIndicatorStyle.MOVING_CAPSULE
  val barContent: @Composable (Modifier) -> Unit = { containerModifier ->
    BoxWithConstraints(
      modifier =
        containerModifier
          .fillMaxWidth()
          .height(if (isIsland) FrameSizes.NavIslandHeight else FrameSizes.NavBarHeight)
          .padding(horizontal = if (isIsland) 4.dp else 10.dp),
    ) {
      if (useMovingCapsule) {
        val selectedIndex = destinations.indexOf(destination).coerceAtLeast(0)
        val animatedIndexState =
          animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec =
              if (reduceMotion) {
                snap()
              } else if (isIsland) {
                spring(dampingRatio = 0.82f, stiffness = 500f)
              } else {
                spring(dampingRatio = 0.85f, stiffness = 560f)
              },
            label = "frame_nav_capsule_index",
          )
        val capsuleColor by animateColorAsState(
          targetValue = colors.navActiveCapsule,
          animationSpec = if (reduceMotion) snap() else tween(180),
          label = "frame_nav_capsule_color",
        )
        val count = destinations.size.coerceAtLeast(1)
        val slotWidth = maxWidth / count
        val capsuleWidth =
          if (isIsland) {
            (slotWidth - 4.dp).coerceIn(48.dp, FrameSizes.NavIslandCapsuleWidth)
          } else {
            (slotWidth - 8.dp).coerceIn(46.dp, FrameSizes.NavCapsuleWidth)
          }
        val capsuleHeight = if (isIsland) FrameSizes.NavIslandCapsuleHeight else FrameSizes.NavCapsuleHeight
        val slotWidthPx = with(density) { slotWidth.toPx() }
        val capsuleWidthPx = with(density) { capsuleWidth.toPx() }

        // Smooth sliding rounded capsule behind the active destination icon.
        Box(
          modifier =
            Modifier
              .align(Alignment.CenterStart)
              .offset {
                val slotCenterPx = slotWidthPx * (animatedIndexState.value + 0.5f)
                IntOffset((slotCenterPx - capsuleWidthPx * 0.5f).roundToInt(), 0)
              }
              .size(width = capsuleWidth, height = capsuleHeight)
              .testTag("frame_nav_active_capsule")
              .clip(CircleShape)
              .background(capsuleColor),
        )
      }

      Row(
        modifier = Modifier.fillMaxSize().selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        destinations.forEach { tab ->
          val selected = tab == destination
          val interactionSource = remember(tab) { MutableInteractionSource() }
          val targetTint =
            when {
              selected && indicatorStyle == FrameNavIndicatorStyle.ICON_HIGHLIGHT -> colors.accent
              selected -> colors.iconActive
              useMovingCapsule && isIsland -> colors.iconInactive.copy(alpha = colors.iconInactive.alpha * 0.72f)
              useMovingCapsule -> colors.iconInactive
              else -> colors.textSecondary
            }
          val iconTint by animateColorAsState(
            targetValue = targetTint,
            animationSpec = if (reduceMotion) snap() else tween(160),
            label = "frame_nav_icon_tint",
          )
          val indicatorProgress by animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = if (reduceMotion) snap() else tween(160, easing = FastOutSlowInEasing),
            label = "frame_nav_indicator_progress",
          )
          val iconVerticalOffset =
            when (indicatorStyle) {
              FrameNavIndicatorStyle.DOT, FrameNavIndicatorStyle.UNDERLINE -> (-3).dp
              else -> 0.dp
            }
          Box(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxHeight()
                .appPressFeedback(interactionSource, pressedScale = if (isIsland) 0.96f else 0.92f, reduceMotion = reduceMotion)
                .semantics { contentDescription = tab.label }
                .selectable(
                  selected = selected,
                  interactionSource = interactionSource,
                  indication = null,
                  role = Role.Tab,
                  onClick = {
                    if (!selected) haptics.tick()
                    onDestinationSelected(tab)
                  },
                ),
            contentAlignment = Alignment.Center,
          ) {
            val useFilledForSelected =
              when (indicatorStyle) {
                FrameNavIndicatorStyle.MOVING_CAPSULE -> !isIsland
                FrameNavIndicatorStyle.ICON_HIGHLIGHT,
                FrameNavIndicatorStyle.DOT,
                FrameNavIndicatorStyle.UNDERLINE,
                FrameNavIndicatorStyle.MINIMAL,
                -> true
              }
            val targetScale =
              when {
                !selected -> 1f
                indicatorStyle == FrameNavIndicatorStyle.ICON_HIGHLIGHT -> 1.12f
                indicatorStyle == FrameNavIndicatorStyle.MOVING_CAPSULE && isIsland -> 1.04f
                else -> 1f
              }
            val iconSize = if (isIsland) 24.dp else 22.dp

            if (isIsland && indicatorStyle == FrameNavIndicatorStyle.MOVING_CAPSULE) {
              val scale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 560f),
                label = "frame_island_icon_scale",
              )
              Icon(
                imageVector = tab.outlineIcon,
                contentDescription = null,
                modifier = Modifier.size(iconSize).graphicsLayer { scaleX = scale; scaleY = scale },
                tint = iconTint,
              )
            } else {
              val scale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = if (reduceMotion) snap() else tween(160, easing = FastOutSlowInEasing),
                label = "frame_nav_icon_scale",
              )
              Box(
                modifier =
                  Modifier
                    .offset(y = iconVerticalOffset)
                    .graphicsLayer {
                      scaleX = scale
                      scaleY = scale
                    },
                contentAlignment = Alignment.Center,
              ) {
                AnimatedContent(
                  targetState = selected && useFilledForSelected,
                  transitionSpec = {
                    if (reduceMotion) {
                      EnterTransition.None togetherWith ExitTransition.None
                    } else {
                      (fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.90f)) togetherWith
                        (fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.94f))
                    }
                  },
                  label = "frame_nav_icon_state",
                ) { isFilled ->
                  Icon(
                    imageVector = if (isFilled) tab.filledIcon else tab.outlineIcon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = iconTint,
                  )
                }
              }
            }

            if (indicatorStyle == FrameNavIndicatorStyle.DOT && indicatorProgress > 0.01f) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isIsland) 8.dp else 7.dp)
                    .size(5.dp)
                    .graphicsLayer {
                      alpha = indicatorProgress
                      scaleX = 0.6f + 0.4f * indicatorProgress
                      scaleY = 0.6f + 0.4f * indicatorProgress
                    }
                    .testTag("frame_nav_active_dot")
                    .clip(CircleShape)
                    .background(colors.accent),
              )
            } else if (indicatorStyle == FrameNavIndicatorStyle.UNDERLINE && indicatorProgress > 0.01f) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isIsland) 7.dp else 5.dp)
                    .size(width = 22.dp, height = 2.5.dp)
                    .graphicsLayer {
                      alpha = indicatorProgress
                      scaleX = 0.4f + 0.6f * indicatorProgress
                    }
                    .testTag("frame_nav_active_underline")
                    .clip(CircleShape)
                    .background(colors.accent),
              )
            }
          }
        }
      }
    }
  }

  if (isIsland) {
    Box(
      modifier =
        modifier
          .fillMaxWidth()
          .then(
            if (inset) {
              Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            } else {
              Modifier
            },
          )
          .padding(horizontal = 15.dp)
          .padding(top = 8.dp, bottom = if (inset) FrameSizes.NavIslandBottom else 8.dp),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .then(
              if (reportMetrics) {
                Modifier.onGloballyPositioned { coords ->
                  val bounds = coords.boundsInRoot()
                  with(density) {
                    NavigationBarState.updateNavigationMetrics(
                      height = coords.size.height.toDp(),
                      bottomSpacing = FrameSizes.NavIslandBottom,
                      width = coords.size.width.toDp(),
                      leftOffset = bounds.left.toDp(),
                    )
                  }
                }
              } else {
                Modifier
              },
            )
            .clip(CircleShape)
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderSubtle, CircleShape),
      ) {
        barContent(Modifier)
      }
    }
  } else {
    val safeBottomInsetDp = with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() }
    Column(
      modifier =
        modifier
          .fillMaxWidth()
          .background(colors.background)
          .then(
            if (reportMetrics) {
              Modifier.onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                with(density) {
                  val barOnlyHeight = (coords.size.height.toDp() - safeBottomInsetDp).coerceAtLeast(FrameSizes.NavBarHeight)
                  NavigationBarState.updateNavigationMetrics(
                    height = barOnlyHeight,
                    bottomSpacing = 0.dp,
                    width = coords.size.width.toDp(),
                    leftOffset = bounds.left.toDp(),
                  )
                }
              }
            } else {
              Modifier
            },
          ),
    ) {
      HorizontalDivider(thickness = 0.75.dp, color = colors.divider)
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .then(
              if (inset) {
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
              } else {
                Modifier
              },
            ),
      ) {
        barContent(Modifier)
      }
    }
  }
}
