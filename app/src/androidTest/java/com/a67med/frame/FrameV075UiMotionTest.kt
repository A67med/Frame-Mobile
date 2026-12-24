// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.LocalMotionPolicy
import app.gyrolet.mpvrx.ui.theme.MotionPolicy
import app.gyrolet.mpvrx.ui.theme.MpvrxTheme
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueItem
import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FrameNavIndicatorStyle
import com.a67med.frame.ui.FrameBottomNavigation
import com.a67med.frame.ui.FrameDestination
import com.a67med.frame.ui.FrameFloatingActionButton
import com.a67med.frame.ui.FrameSegmentedTabsRow
import com.a67med.frame.ui.FrameSmartResumeOverlay
import com.a67med.frame.ui.frameFloatingButtonPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class FrameV075UiMotionTest {
  @get:Rule
  val compose = createEmptyComposeRule()

  private fun withHostedContent(
    content: @androidx.compose.runtime.Composable () -> Unit,
    block: () -> Unit,
  ) {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        activity.setContent(content = content)
      }
      compose.waitForIdle()
      block()
    }
  }

  @Test
  fun islandKeepsEqualTouchTargetsAcrossSelectionChanges() {
    var selected by mutableStateOf(FrameDestination.HOME)
    var rowWidthPx = 0
    withHostedContent(
      content = {
        MpvrxTheme {
          // Activity density includes Frame's UI scale. Both padding layers round separately.
          rowWidthPx = with(LocalDensity.current) {
            308.dp.roundToPx() - 2 * (15.dp.roundToPx() + 4.dp.roundToPx())
          }
          FrameBottomNavigation(
            destination = selected,
            onDestinationSelected = { selected = it },
            style = FrameNavBarStyle.NAVIGATION_ISLAND,
            modifier = Modifier.width(308.dp),
            inset = false,
          )
        }
      },
      block = {
        val widths = FrameDestination.entries.map { tab ->
          val target = compose.onNodeWithContentDescription(tab.label)
          target.assertHeightIsEqualTo(58.dp).performClick().assertIsSelected()
          compose.waitForIdle()
          val tabBounds = target.fetchSemanticsNode().boundsInRoot
          val capsuleBounds = compose.onNodeWithTag("frame_nav_active_capsule").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
          assertTrue(
            "Active capsule should center on ${tab.label}: capsule=${capsuleBounds.center.x} tab=${tabBounds.center.x}",
            abs(capsuleBounds.center.x - tabBounds.center.x) <= 2f,
          )
          tabBounds.width
        }
        assertEquals(rowWidthPx.toFloat(), widths.sum(), 0.01f)
        assertTrue("Uneven tab widths in pixels: $widths", widths.max() - widths.min() <= 1f)
      },
    )
  }

  @Test
  fun shuffleAndResumeButtonsShareExactDimensionsAlignmentAndMiniPlayerLift() {
    NavigationBarState.isStandardNavBar = true
    NavigationBarState.isMiniPlayerVisible = false
    NavigationBarState.isMiniPlayerBesideNavigation = false
    var showShuffle by mutableStateOf(true)
    var extended by mutableStateOf(true)

    val singleCandidate =
      listOf(
        ContinueItem(
          key = "movie-1",
          uri = "content://frame/movie-1",
          progress =
            WatchProgressEntity(
              mediaKey = "movie-1",
              documentUri = "content://frame/movie-1",
              title = "Interstellar",
              positionMs = 1_200_000L,
              durationMs = 7_200_000L,
            ),
          media = null,
          series = null,
          showKey = null,
          lastActivityAt = 1L,
        ),
      )

    withHostedContent(
      content = {
        MpvrxTheme {
          CompositionLocalProvider(LocalMotionPolicy provides MotionPolicy(reduceMotion = true)) {
            Box(Modifier.fillMaxSize()) {
              if (showShuffle) {
                FrameFloatingActionButton(
                  icon = Icons.RoundedFilled.Shuffle,
                  label = "Shuffle",
                  contentDescription = "Shuffle songs",
                  extended = extended,
                  onClick = {},
                  modifier = Modifier.align(Alignment.BottomEnd).frameFloatingButtonPlacement(),
                )
              } else {
                FrameSmartResumeOverlay(
                  visible = true,
                  candidates = singleCandidate,
                  expanded = false,
                  buttonExtended = extended,
                  onResumeButtonClick = {},
                  onDismissMenu = {},
                  onSelectCandidate = {},
                )
              }
            }
          }
        }
      },
    ) {
      val shuffleBounds = compose.onNodeWithContentDescription("Shuffle songs").fetchSemanticsNode().boundsInRoot

      // Switch to Resume button under identical navigation state and verify identical bottom/end/height.
      showShuffle = false
      compose.waitForIdle()
      val resumeBounds = compose.onNodeWithContentDescription("Resume").fetchSemanticsNode().boundsInRoot

      assertTrue("Bottom alignment mismatch: ${shuffleBounds.bottom} vs ${resumeBounds.bottom}", abs(shuffleBounds.bottom - resumeBounds.bottom) <= 1f)
      assertTrue("End alignment mismatch: ${shuffleBounds.right} vs ${resumeBounds.right}", abs(shuffleBounds.right - resumeBounds.right) <= 1f)
      assertTrue("Height mismatch: ${shuffleBounds.height} vs ${resumeBounds.height}", abs(shuffleBounds.height - resumeBounds.height) <= 1f)

      // Mini Player appearing lifts the floating control cleanly upward.
      NavigationBarState.isMiniPlayerVisible = true
      compose.waitForIdle()
      val liftedResumeBounds = compose.onNodeWithContentDescription("Resume").fetchSemanticsNode().boundsInRoot
      assertTrue("Expected FAB to lift above Mini Player", liftedResumeBounds.bottom < resumeBounds.bottom - 40f)

      // Scroll-aware collapse turns button into a compact square circle while preserving TalkBack description.
      extended = false
      compose.waitForIdle()
      val collapsedBounds = compose.onNodeWithContentDescription("Resume").fetchSemanticsNode().boundsInRoot
      assertTrue("Collapsed width should match height (circle): $collapsedBounds", abs(collapsedBounds.width - collapsedBounds.height) <= 2f)
      assertTrue("Collapsed right edge should stay anchored", abs(collapsedBounds.right - liftedResumeBounds.right) <= 1f)

      NavigationBarState.isMiniPlayerVisible = false
    }
  }

  @Test
  fun resumeOverlayOpensAndDismissesViaCloseAndSelectWithRapidInteractions() {
    NavigationBarState.isStandardNavBar = true
    NavigationBarState.isMiniPlayerVisible = false

    val candidates =
      listOf(
        ContinueItem(
          key = "m1",
          uri = "content://m1",
          progress =
            WatchProgressEntity(
              mediaKey = "m1",
              documentUri = "content://m1",
              title = "Blade Runner 2049",
              positionMs = 600_000L,
              durationMs = 5_000_000L,
            ),
          media = null,
          series = null,
          showKey = null,
          lastActivityAt = 1L,
        ),
        ContinueItem(
          key = "m2",
          uri = "content://m2",
          progress =
            WatchProgressEntity(
              mediaKey = "m2",
              documentUri = "content://m2",
              title = "Dune: Part Two",
              positionMs = 900_000L,
              durationMs = 6_000_000L,
            ),
          media = null,
          series = null,
          showKey = null,
          lastActivityAt = 1L,
        ),
      )

    var expanded by mutableStateOf(false)
    var selectedTitle: String? = null

    withHostedContent(
      content = {
        MpvrxTheme {
          FrameSmartResumeOverlay(
            visible = true,
            candidates = candidates,
            expanded = expanded,
            buttonExtended = true,
            onResumeButtonClick = { expanded = true },
            onDismissMenu = { expanded = false },
            onSelectCandidate = {
              selectedTitle = it.title
              expanded = false
            },
          )
        }
      },
    ) {
      compose.onNodeWithContentDescription("Resume, 2 unfinished videos").performClick()
      compose.waitForIdle()
      compose.onNodeWithText("Blade Runner 2049").assertIsDisplayed()
      compose.onNodeWithText("Dune: Part Two").assertIsDisplayed()

      // Dismiss via Close button
      compose.onNodeWithContentDescription("Close resume list").performClick()
      compose.waitForIdle()
      compose.onNodeWithContentDescription("Resume, 2 unfinished videos").assertIsDisplayed()

      // Re-open and select an item
      compose.onNodeWithContentDescription("Resume, 2 unfinished videos").performClick()
      compose.waitForIdle()
      compose.onNodeWithText("Dune: Part Two").performClick()
      compose.waitForIdle()
      assertEquals("Dune: Part Two", selectedTitle)
      assertEquals(false, expanded)
    }
  }

  @Test
  fun segmentedTabsRowSwitchesSelectionAcrossLibraryAndMusicTabs() {
    val tabs = listOf("Movies", "TV Shows", "History")
    var selected by mutableIntStateOf(0)

    withHostedContent(
      content = {
        MpvrxTheme {
          FrameSegmentedTabsRow(
            items = tabs,
            selectedIndex = selected,
            labelSelector = { it },
            onSelect = { idx, _ -> selected = idx },
          )
        }
      },
    ) {
      compose.onNodeWithText("Movies").assertIsSelected()
      compose.onNodeWithText("TV Shows").performClick()
      compose.waitForIdle()
      assertEquals(1, selected)
      compose.onNodeWithText("TV Shows").assertIsSelected()
      compose.onNodeWithText("History").performClick()
      compose.waitForIdle()
      assertEquals(2, selected)
      compose.onNodeWithText("History").assertIsSelected()
    }
  }

  @Test
  fun navigationActiveIndicatorsRenderDistinctlyAcrossBarAndIsland() {
    var selected by mutableStateOf(FrameDestination.LIBRARY)
    var barStyle by mutableStateOf(FrameNavBarStyle.STANDARD_BAR)
    var indicatorStyle by mutableStateOf(FrameNavIndicatorStyle.MOVING_CAPSULE)

    withHostedContent(
      content = {
        MpvrxTheme {
          CompositionLocalProvider(LocalMotionPolicy provides MotionPolicy(reduceMotion = true)) {
            FrameBottomNavigation(
              destination = selected,
              onDestinationSelected = { selected = it },
              style = barStyle,
              indicatorStyle = indicatorStyle,
              modifier = Modifier.width(320.dp),
              inset = false,
            )
          }
        }
      },
    ) {
      for (style in listOf(FrameNavBarStyle.STANDARD_BAR, FrameNavBarStyle.NAVIGATION_ISLAND)) {
        barStyle = style

        indicatorStyle = FrameNavIndicatorStyle.MOVING_CAPSULE
        compose.waitForIdle()
        compose.onNodeWithTag("frame_nav_active_capsule", useUnmergedTree = true).assertIsDisplayed()

        indicatorStyle = FrameNavIndicatorStyle.DOT
        compose.waitForIdle()
        compose.onNodeWithTag("frame_nav_active_dot", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("frame_nav_active_capsule", useUnmergedTree = true).assertDoesNotExist()

        indicatorStyle = FrameNavIndicatorStyle.UNDERLINE
        compose.waitForIdle()
        compose.onNodeWithTag("frame_nav_active_underline", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("frame_nav_active_capsule", useUnmergedTree = true).assertDoesNotExist()

        indicatorStyle = FrameNavIndicatorStyle.ICON_HIGHLIGHT
        compose.waitForIdle()
        compose.onNodeWithTag("frame_nav_active_capsule", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("frame_nav_active_dot", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("frame_nav_active_underline", useUnmergedTree = true).assertDoesNotExist()

        indicatorStyle = FrameNavIndicatorStyle.MINIMAL
        compose.waitForIdle()
        compose.onNodeWithTag("frame_nav_active_capsule", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("frame_nav_active_dot", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("frame_nav_active_underline", useUnmergedTree = true).assertDoesNotExist()
      }
    }
  }
}
