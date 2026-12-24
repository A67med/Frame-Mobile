// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterBadgesTest {
  private val now = 100L * 24 * 60 * 60 * 1000
  private val today = now - 1000
  private val longAgo = 1L

  @Test
  fun aMovieShowsOneStateAtMost() {
    assertEquals(PosterBadges.State.Watched, PosterBadges.forMovie(watched = true, inProgress = false, addedAt = today, now = now).state)
    assertEquals(PosterBadges.State.New, PosterBadges.forMovie(watched = false, inProgress = false, addedAt = today, now = now).state)
    // The progress bar already says it was started.
    assertNull(PosterBadges.forMovie(watched = false, inProgress = true, addedAt = today, now = now).state)
    assertNull(PosterBadges.forMovie(watched = false, inProgress = false, addedAt = longAgo, now = now).state)
  }

  @Test
  fun aShowCountsWhatIsLeftOnceItWasStarted() {
    assertEquals(PosterBadges.State.EpisodesLeft(4), PosterBadges.forShow(10, 6, started = false, newestAddedAt = today, now = now).state)
    assertEquals(PosterBadges.State.Watched, PosterBadges.forShow(10, 10, started = false, newestAddedAt = today, now = now).state)
    assertEquals(PosterBadges.State.New, PosterBadges.forShow(10, 0, started = false, newestAddedAt = today, now = now).state)
    assertNull(PosterBadges.forShow(0, 0, started = false, newestAddedAt = longAgo, now = now).state)
  }

  @Test
  fun chartStepsStayApartInBothFixedThemes() {
    for (colors in listOf(DefaultFrameBrandColors, DefaultFrameBlackColors)) {
      val steps = (0..3).map { brightness(colors.chartStep(it)) }
      assertTrue(steps.zipWithNext().all { (a, b) -> a - b > 0.05f })
      assertTrue(steps.last() > brightness(colors.surfacePanel) + 0.05f)
    }
  }

  private fun brightness(color: Color) = (color.red + color.green + color.blue) / 3
}
