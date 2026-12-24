// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLifecyclePolicyTest {
  private fun reopen(
    launch: String? = "content://media/1",
    saved: String? = "content://media/3",
    hasQueue: Boolean = false,
    hasPlaylistId: Boolean = false,
    canReattach: Boolean = false,
    playlistFile: Boolean = false,
  ) = PlayerLifecyclePolicy.savedItemToReopen(launch, saved, hasQueue, hasPlaylistId, canReattach, playlistFile)

  @Test
  fun afterProcessDeathTheEpisodeBeingWatchedReopensInsteadOfTheFirstOne() {
    assertEquals("content://media/3", reopen())
    assertEquals("content://media/3", reopen(launch = null))
  }

  @Test
  fun theLaunchIsKeptWhenItAlreadyLeadsToTheRightItem() {
    assertNull("same item: keeps its title and start position", reopen(saved = "content://media/1"))
    assertNull("the queue restores it", reopen(hasQueue = true))
    assertNull("the stored playlist restores it", reopen(hasPlaylistId = true))
    assertNull("the player is still running", reopen(canReattach = true))
    assertNull("the M3U is expanded again and restores it", reopen(playlistFile = true))
    assertNull(reopen(saved = null))
    assertNull(reopen(saved = " "))
  }

  @Test
  fun onlyTheNewestPlayerControlsPlayback() {
    val first = PlaybackActivityOwner.claim()
    val second = PlaybackActivityOwner.claim()
    assertFalse(PlaybackActivityOwner.owns(first))
    assertTrue(PlaybackActivityOwner.owns(second))
    PlaybackActivityOwner.release(first)
    assertTrue("a destroyed old player must not detach the new one", PlaybackActivityOwner.owns(second))
    assertEquals(-1L, PlaybackActivityOwner.whenDetached { 5L })
    PlaybackActivityOwner.release(second)
    assertEquals(5L, PlaybackActivityOwner.whenDetached { 5L })
  }

  @Test
  fun rotationNeverEndsPlaybackButLeavingDoesUnlessBackgroundPlayIsOn() {
    fun keeps(
      enabled: Boolean,
      active: Boolean,
      rotating: Boolean,
    ) = PlayerLifecyclePolicy.shouldKeepBackgroundPlaybackAliveOnDestroy(enabled, active, rotating)
    assertTrue(keeps(enabled = false, active = false, rotating = true))
    assertTrue(keeps(enabled = true, active = true, rotating = false))
    assertFalse(keeps(enabled = true, active = false, rotating = false))
    assertFalse(keeps(enabled = false, active = true, rotating = false))
  }
}
