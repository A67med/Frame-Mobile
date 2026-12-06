/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unit tests for the Unified Frame Design System tokens & theme contracts.
 */

package com.a67med.frame.theme

import androidx.compose.ui.graphics.Color
import app.gyrolet.mpvrx.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun supportedAppThemesContainOnlyFrameBlackAndMaterialYou() {
    assertEquals(listOf(AppTheme.Frame, AppTheme.Dynamic), AppTheme.entries)
  }

  @Test
  fun supportedNavBarStylesContainStandardBarAndNavigationIsland() {
    assertEquals(listOf(FrameNavBarStyle.STANDARD_BAR, FrameNavBarStyle.NAVIGATION_ISLAND), FrameNavBarStyle.entries)
  }
}
