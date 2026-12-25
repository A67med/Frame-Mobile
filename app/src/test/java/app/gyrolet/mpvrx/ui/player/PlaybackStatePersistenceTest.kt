// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import com.a67med.frame.player.SubtitleChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStatePersistenceTest {
  private fun snapshot(
    subtitles: SubtitleChoice?,
    position: Int = 600,
    isPositionRestorePending: Boolean = false,
  ) = PlaybackStateSnapshot(
    mediaIdentifier = "Dune.mkv",
    mediaTitle = "Dune",
    currentPosition = position,
    duration = 3_600,
    playbackSpeed = 1.0,
    videoZoom = 0f,
    subtitles = subtitles,
    subDelayMs = 0,
    subSpeed = 1.0,
    aid = 1,
    audioDelayMs = 0,
    isPositionRestorePending = isPositionRestorePending,
  )

  private fun save(
    snapshot: PlaybackStateSnapshot,
    old: PlaybackStateEntity? = null,
  ) = PlaybackStatePersistence.buildEntity(old, snapshot, savePositionOnQuit = true, watchedThreshold = 95)

  @Test
  fun `chosen subtitles are saved with the files they came from`() {
    val saved = save(snapshot(SubtitleChoice(main = 3, second = 1, files = listOf("content://a", "content://b"))))
    assertEquals(listOf(3, 1), listOf(saved.sid, saved.secondarySid))
    assertEquals("content://a|content://b", saved.externalSubtitles)
  }

  @Test
  fun `subtitles that are not decided yet leave what was saved`() {
    // Leaving a video right after it opened must not forget its subtitles.
    val before = save(snapshot(SubtitleChoice(main = 3, second = 1, files = listOf("content://a"))))
    val after = save(snapshot(subtitles = null, position = 0, isPositionRestorePending = true), before)
    assertEquals(before, after)
  }

  @Test
  fun `nothing chosen is not the same as switched off`() {
    val untouched = save(snapshot(subtitles = null))
    assertEquals(SubtitleChoice.NONE, untouched.sid)
    assertEquals(SubtitleChoice.OFF, untouched.secondarySid)
    assertTrue(untouched.externalSubtitles.isEmpty())

    val off = save(snapshot(SubtitleChoice(main = SubtitleChoice.OFF, second = SubtitleChoice.OFF, files = emptyList())), untouched)
    assertEquals(SubtitleChoice.OFF, off.sid)
  }

  @Test
  fun `the last seconds of a video count as watched`() {
    assertFalse(save(snapshot(null, position = 1_800)).hasBeenWatched)
    val finished = save(snapshot(null, position = 3_599))
    assertTrue(finished.hasBeenWatched)
    assertEquals(0, finished.lastPosition)
  }
}
