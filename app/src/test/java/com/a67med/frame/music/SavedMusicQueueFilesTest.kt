// SPDX-License-Identifier: AGPL-3.0-or-later

package com.a67med.frame.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SavedMusicQueueFilesTest {
  @get:Rule
  val folder = TemporaryFolder()

  private val queue = SavedMusicQueue(listOf("/a.mp3", "/b.mp3", "/c.mp3"), index = 0, order = listOf(2, 0, 1))

  @Test
  fun `a queue is the same after Frame was closed`() {
    SavedMusicQueueFiles(folder.root).saveQueue(queue)
    assertEquals(queue, SavedMusicQueueFiles(folder.root).read())
  }

  @Test
  fun `the position counts only for the song it was written for`() {
    val files = SavedMusicQueueFiles(folder.root)
    files.saveQueue(queue)
    files.savePosition(1, "/b.mp3", 42)
    assertEquals(queue.copy(index = 1, seconds = 42), files.read())
    files.savePosition(1, "/somewhere else.mp3", 7)
    assertEquals(queue, files.read())
  }

  @Test
  fun `a forgotten or broken queue is no queue`() {
    val files = SavedMusicQueueFiles(folder.root)
    files.saveQueue(queue)
    files.delete()
    assertNull(files.read())
    folder.newFile("music_queue_v1.json").writeText("{")
    assertNull(files.read())
  }
}
