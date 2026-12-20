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

  @Test
  fun queueMovePreservesShuffleOrderAndCurrentEntry() {
    val items = List(4) { idx -> PlaybackItem("t$idx", "file:///t$idx.mp3", queueEntryId = idx + 1L) }
    val initial =
      PlaybackQueueState(
        items = items,
        currentIndex = 1,
        repeatMode = RepeatMode.OFF,
        shuffleEnabled = true,
        shuffleOrder = listOf(2, 1, 3, 0),
        shufflePosition = 1,
      )
    val moved = requireNotNull(app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer.move(initial, from = 3, to = 0))
    org.junit.Assert.assertEquals(2, moved.currentIndex)
    org.junit.Assert.assertEquals(1, moved.shufflePosition)
    org.junit.Assert.assertEquals(listOf(3, 2, 0, 1), moved.shuffleOrder)
    org.junit.Assert.assertEquals(2L, moved.items[moved.shuffleOrder[moved.shufflePosition]].queueEntryId)
  }
}
