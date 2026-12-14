// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import app.gyrolet.mpvrx.ui.player.RepeatMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicOwnershipTest {
  @Test
  fun rapidLaunchRetainsExactShuffleAndOnlyNewestExitCanConsumeIt() {
    val queue =
      PlaybackQueueState(
        items = List(3) { PlaybackItem("track", "file:///track.mp3") },
        currentIndex = 2,
        repeatMode = RepeatMode.ALL,
        shuffleEnabled = true,
        shuffleOrder = listOf(1, 2, 0),
        shufflePosition = 1,
      )
    val pending = MusicSuspension<PlaybackQueueState>()
    pending.capture(queue)
    val old = requireNotNull(pending.ticket())
    pending.supersede()
    assertFalse(pending.consume(old))
    val current = requireNotNull(pending.ticket())
    assertSame(queue, current.snapshot)
    assertTrue(pending.consume(current))
    assertFalse(pending.consume(current))
    assertNull(pending.ticket())
  }

  @Test
  fun pauseStopAndReplacementInvalidatePendingRestores() {
    val pending = MusicSuspension<String>()
    pending.capture("music")
    val exit = requireNotNull(pending.ticket())
    pending.clear()
    assertFalse(pending.consume(exit))
    pending.capture("new")
    val first = requireNotNull(pending.ticket())
    val second = requireNotNull(pending.ticket())
    assertFalse(pending.consume(first))
    assertTrue(pending.consume(second))
  }

  @Test
  fun fadesOnlyCarryToExpectedEntryAndResetOnSeekPauseOrDisable() {
    val fade = MusicFade()
    fade.begin(1, 7)
    assertTrue(fade.gain(4, 99.0, 100.0, 8, false)!! < 1.0)
    fade.begin(2, 8)
    assertTrue(fade.gain(4, 1.0, 100.0, 9, false)!! < 1.0)
    assertNull(fade.gain(4, 2.0, 100.0, 9, true))
    assertNull(fade.gain(4, 2.0, 100.0, 9, false))
    fade.gain(4, 99.0, 100.0, 9, false)
    fade.begin(3, 10)
    assertNull(fade.gain(4, 1.0, 100.0, 11, false))
    fade.gain(4, 99.0, 100.0, 11, false)
    fade.reset()
    fade.begin(4, 11)
    assertNull(fade.gain(4, 1.0, 100.0, 12, false))
    assertNull(fade.gain(0, 99.0, 100.0, 12, false))
  }
}
