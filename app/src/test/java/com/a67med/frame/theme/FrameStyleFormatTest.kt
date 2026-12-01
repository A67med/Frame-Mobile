package com.a67med.frame.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameStyleFormatTest {
  @Test
  fun builtInPresetsRoundTripCleanlyThroughFramestyleFormat() {
    for (preset in FrameStyleFormat.BUILT_IN_PRESETS) {
      val serialized = FrameStyleFormat.serialize(preset)
      val parsed = FrameStyleFormat.parse(serialized, preset.id).getOrThrow()
      assertEquals(preset.name, parsed.name)
      assertEquals(preset.canvasHex, parsed.canvasHex)
      assertEquals(preset.surfaceHex, parsed.surfaceHex)
      assertEquals(preset.accentHex, parsed.accentHex)
      assertEquals(preset.design.radius, parsed.design.radius)
    }
  }

  @Test
  fun parsesDesktopFramestyleWithCssBlockAndClampsBounds() {
    val desktopSample =
      """
      # Frame Style
      name: Midnight Cinema
      swatch: #0c1217, #151f27, #f3ae69
      design: {"radius":99,"density":2.5,"headingScale":0.5,"surface":"glass"}

      @tokens
      --color-canvas: #0c1217
      --color-surface: #151f27
      --color-elevated: #22323d
      --color-raised: #30434f
      --color-ink: #e0e7eb
      --color-ink-muted: #a9bac5
      --color-ink-subtle: #8498a8
      --color-edge: #2939438c
      --color-edge-soft: #29394340
      --color-accent: #f3ae69
      --color-accent-soft: #f3ae692e
      --color-danger: #e06c75

      @css
      .hero { opacity: 0.9; }
      """.trimIndent()

    val parsed = FrameStyleFormat.parse(desktopSample).getOrThrow()
    assertEquals("Midnight Cinema", parsed.name)
    assertEquals(24, parsed.design.radius)
    assertEquals(1.20f, parsed.design.density, 0.001f)
    assertEquals(0.85f, parsed.design.headingScale, 0.001f)
    assertEquals("glass", parsed.design.surface)
  }

  @Test
  fun rejectsIncompleteFramestyleMissingRequiredTokens() {
    val invalid =
      """
      # Frame Style
      name: Broken
      @tokens
      --color-canvas: #0c1217
      """.trimIndent()
    assertTrue(FrameStyleFormat.parse(invalid).isFailure)
  }
}
