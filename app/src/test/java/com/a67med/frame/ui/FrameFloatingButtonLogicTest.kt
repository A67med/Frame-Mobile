// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class FrameFloatingButtonLogicTest {
  @Test
  fun computesIdenticalSpacingForStandardBarAndIslandWithAndWithoutMiniPlayer() {
    // Standard Bar (56dp) + 16dp margin + 24dp gesture inset = 96dp
    assertEquals(
      96.dp,
      computeFrameFloatingButtonBottomOffset(
        safeBottomInset = 24.dp,
        isStandardNavBar = true,
        isMiniPlayerVisible = false,
        miniPlayerHeight = 60.dp,
        isMiniPlayerBesideNavigation = false,
      ),
    )

    // Standard Bar (56dp) + MiniPlayer (60dp) + 16dp margin + 24dp inset = 156dp
    assertEquals(
      156.dp,
      computeFrameFloatingButtonBottomOffset(
        safeBottomInset = 24.dp,
        isStandardNavBar = true,
        isMiniPlayerVisible = true,
        miniPlayerHeight = 60.dp,
        isMiniPlayerBesideNavigation = false,
      ),
    )

    // Navigation Island (56dp + 8dp bottom pad = 64dp) + 16dp margin + 24dp inset = 104dp
    assertEquals(
      104.dp,
      computeFrameFloatingButtonBottomOffset(
        safeBottomInset = 24.dp,
        isStandardNavBar = false,
        isMiniPlayerVisible = false,
        miniPlayerHeight = 60.dp,
        isMiniPlayerBesideNavigation = false,
      ),
    )

    // Navigation Island + stacked MiniPlayer (56+16+60 = 132dp) + 16dp margin + 24dp inset = 172dp
    assertEquals(
      172.dp,
      computeFrameFloatingButtonBottomOffset(
        safeBottomInset = 24.dp,
        isStandardNavBar = false,
        isMiniPlayerVisible = true,
        miniPlayerHeight = 60.dp,
        isMiniPlayerBesideNavigation = false,
      ),
    )

    // Wide tablet: MiniPlayer beside Navigation Island (12+60 = 72dp > 64dp) + 16dp margin = 88dp
    assertEquals(
      88.dp,
      computeFrameFloatingButtonBottomOffset(
        safeBottomInset = 0.dp,
        isStandardNavBar = false,
        isMiniPlayerVisible = true,
        miniPlayerHeight = 60.dp,
        isMiniPlayerBesideNavigation = true,
      ),
    )
  }

  @Test
  fun scrollAwareControllerAppliesHysteresisWithoutFlickering() {
    val controller =
      ScrollAwareFabController(
        collapseThresholdPx = 100f,
        flingCollapseThresholdPx = 180f,
        expandThresholdPx = 60f,
        topPullExpandThresholdPx = 30f,
      )
    assertTrue(controller.extended)

    // Small downward jitter below threshold does not collapse
    controller.onVerticalPostScroll(consumedY = -40f, availableY = 0f, isUserInput = true)
    assertTrue(controller.extended)

    // Horizontal swipe has consumedY = 0 -> never toggles
    controller.onVerticalPostScroll(consumedY = 0f, availableY = 0f, isUserInput = true)
    assertTrue(controller.extended)

    // Exceeding downward threshold collapses smoothly
    controller.onVerticalPostScroll(consumedY = -70f, availableY = 0f, isUserInput = true)
    assertFalse(controller.extended)

    // Small upward jitter below expand threshold stays collapsed
    controller.onVerticalPostScroll(consumedY = 30f, availableY = 0f, isUserInput = true)
    assertFalse(controller.extended)

    // Reversing direction cancels partial upward accumulation
    controller.onVerticalPostScroll(consumedY = -10f, availableY = 0f, isUserInput = true)
    controller.onVerticalPostScroll(consumedY = 40f, availableY = 0f, isUserInput = true)
    assertFalse(controller.extended)

    // Continuing upward beyond threshold restores extended pill
    controller.onVerticalPostScroll(consumedY = 25f, availableY = 0f, isUserInput = true)
    assertTrue(controller.extended)

    // Collapse then return to top restores extended pill
    controller.onVerticalPostScroll(consumedY = -120f, availableY = 0f, isUserInput = true)
    assertFalse(controller.extended)
    controller.onAtTop()
    assertTrue(controller.extended)
  }
}
