/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unit tests for the Unified Frame Design System tokens & theme contracts.
 */

package com.a67med.frame.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameDesignSystemTest {
  @Test
  fun frameBlackBaselineTokensMatchExactPalette() {
    assertEquals(Color(0xFF000000), FrameBlackTokens.Background)
    assertEquals(Color(0xFF101010), FrameBlackTokens.SurfaceSecondary)
    assertEquals(Color(0xFF181818), FrameBlackTokens.SurfacePanel)
    assertEquals(Color(0xFF242424), FrameBlackTokens.SelectedCapsule)
    assertEquals(Color(0xFF929292), FrameBlackTokens.TextSecondary)
    assertEquals(Color(0xFFFFFFFF), FrameBlackTokens.TextPrimary)
  }

  @Test
  fun defaultFrameBlackColorsUseTrueAmoledAndZeroPurpleAccents() {
    val colors = DefaultFrameBlackColors
    assertFalse(colors.isMaterialYou)
    assertEquals(Color(0xFF000000), colors.background)
    assertEquals(Color(0xFFFFFFFF), colors.textPrimary)
    assertEquals(Color(0xFFFFFFFF), colors.accent)
    assertEquals(Color(0xFF000000), colors.onAccent)
    assertEquals(Color(0xFF242424), colors.selectedCapsule)

    val scheme = colors.toMaterialColorScheme()
    assertEquals(Color(0xFF000000), scheme.background)
    assertEquals(Color(0xFF000000), scheme.surface)
    assertEquals(Color(0xFFFFFFFF), scheme.primary)
    assertEquals(Color(0xFFFFFFFF), scheme.onBackground)
  }

  @Test
  fun frameBrandDefaultTokensMatchAuthenticPalette() {
    assertEquals(Color(0xFF0C1217), FrameBrandTokens.Background)
    assertEquals(Color(0xFFF3AE69), FrameBrandTokens.Accent)
    assertEquals(Color(0xFFA9BAC5), FrameBrandTokens.Secondary)
    assertEquals(Color(0xFF7FA6BE), FrameBrandTokens.Tertiary)

    val colors = DefaultFrameBrandColors
    assertEquals(FrameAppearanceMode.FRAME, colors.appearanceMode)
    assertFalse(colors.isMaterialYou)
    assertEquals(Color(0xFF0C1217), colors.background)
    assertEquals(Color(0xFFF3AE69), colors.accent)
    assertEquals(Color(0xFFF3AE69), colors.iconActive)

    val scheme = colors.toMaterialColorScheme()
    assertEquals(Color(0xFF0C1217), scheme.background)
    assertEquals(Color(0xFF0C1217), scheme.surface)
    assertEquals(Color(0xFFF3AE69), scheme.primary)
  }

  @Test
  fun supportedAppThemesContainFrameFrameBlackAndMaterialYouInOrder() {
    assertEquals(listOf(AppTheme.FrameBrand, AppTheme.Frame, AppTheme.Dynamic), AppTheme.entries)
    assertEquals("Frame", AppTheme.Frame.name)
    assertEquals("Dynamic", AppTheme.Dynamic.name)
  }

  @Test
  fun supportedNavBarStylesContainStandardBarAndNavigationIsland() {
    assertEquals(listOf(FrameNavBarStyle.STANDARD_BAR, FrameNavBarStyle.NAVIGATION_ISLAND), FrameNavBarStyle.entries)
  }

  @Test
  fun supportedNavIndicatorStylesContainAllFiveExpectedModesWithClearInactiveContrast() {
    assertEquals(
      listOf(
        FrameNavIndicatorStyle.MOVING_CAPSULE,
        FrameNavIndicatorStyle.ICON_HIGHLIGHT,
        FrameNavIndicatorStyle.DOT,
        FrameNavIndicatorStyle.UNDERLINE,
        FrameNavIndicatorStyle.MINIMAL,
      ),
      FrameNavIndicatorStyle.entries,
    )
    for (style in FrameNavIndicatorStyle.entries) {
      assertTrue(style.label.isNotBlank())
      assertTrue(style.subtitle.isNotBlank())
    }
    // Verify muted inactive tint used by non-capsule indicators maintains WCAG AA contrast on both bar and island.
    for (palette in listOf(DefaultFrameBrandColors, DefaultFrameBlackColors)) {
      for (surface in listOf(palette.background, palette.surfaceSecondary)) {
        val l1 = maxOf(palette.textSecondary.luminance(), surface.luminance())
        val l2 = minOf(palette.textSecondary.luminance(), surface.luminance())
        val contrast = (l1 + 0.05f) / (l2 + 0.05f)
        assertTrue(
          "Inactive icon tint contrast must be >= 4.5 for ${palette.appearanceMode} (was $contrast)",
          contrast >= 4.5f,
        )
      }
    }
  }

  @Test
  fun navigationIslandPlacementAndActiveCapsuleTokensMaintainHighContrast() {
    assertEquals(4.dp, FrameSizes.NavIslandBottom)
    assertEquals(70.dp, FrameSizes.NavIslandClearance)
    assertEquals(46.dp, FrameSizes.NavIslandCapsuleHeight)

    for (palette in listOf(DefaultFrameBrandColors, DefaultFrameBlackColors)) {
      assertNotEquals(palette.surfaceSecondary, palette.navActiveCapsule)
      assertTrue(
        "Active capsule must be subtly brighter than the island surface for ${palette.appearanceMode}",
        palette.navActiveCapsule.luminance() > palette.surfaceSecondary.luminance(),
      )
      val l1 = maxOf(palette.iconActive.luminance(), palette.navActiveCapsule.luminance())
      val l2 = minOf(palette.iconActive.luminance(), palette.navActiveCapsule.luminance())
      val contrast = (l1 + 0.05f) / (l2 + 0.05f)
      assertTrue(
        "Active icon contrast on capsule must be >= 4.5 for ${palette.appearanceMode} (was $contrast)",
        contrast >= 4.5f,
      )
    }
  }
}
