// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CollapsingHeaderStateTest {
  private var listScrolls = true
  private val header = CollapsingHeaderState { listScrolls }.apply { onMeasured(100) }

  @Test
  fun followsTheFingerAndPassesTheRestToTheList() {
    assertEquals(-30f, header.scrollBy(-30f), 0f)
    assertEquals(-30f, header.offsetPx, 0f)
    assertEquals(-70f, header.scrollBy(-500f), 0f)
    assertEquals(0f, header.scrollBy(-500f), 0f)
    assertEquals(40f, header.scrollBy(40f), 0f)
    assertEquals(60f, header.scrollBy(900f), 0f)
    assertEquals(0f, header.offsetPx, 0f)
  }

  @Test
  fun aListThatFitsNeverFoldsTheHeader() {
    listScrolls = false
    assertEquals(0f, header.scrollBy(-80f), 0f)
    assertEquals(0f, header.offsetPx, 0f)
  }

  @Test
  fun aListThatStartsToFitWhileFoldingCanFinishAndReturn() {
    header.scrollBy(-20f)
    listScrolls = false
    header.scrollBy(-80f)
    assertEquals(-100f, header.offsetPx, 0f)
    header.scrollBy(100f)
    assertEquals(0f, header.offsetPx, 0f)
  }

  @Test
  fun restsFullyShownOrFullyFolded() {
    header.scrollBy(-50f)
    assertEquals(0f, header.restingOffset(), 0f)
    header.scrollBy(-1f)
    assertEquals(-100f, header.restingOffset(), 0f)
    header.expand()
    assertEquals(0f, header.restingOffset(), 0f)
  }

  @Test
  fun aSmallerHeaderKeepsAValidOffset() {
    header.scrollBy(-100f)
    header.onMeasured(60)
    assertEquals(-60f, header.offsetPx, 0f)
  }
}
