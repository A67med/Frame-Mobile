// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicQueueTest {
  private fun queue(
    vararg titles: String,
    current: Int = 0,
    order: List<Int> = emptyList(),
  ): PlaybackQueueState =
    PlaybackQueueReducer.replace(
      PlaybackQueueState(),
      titles.map { PlaybackItem.fromUri("content://music/${it.first()}", title = it) },
      current,
      isExplicitQueue = true,
      isM3u = false,
      shuffleOrder = order,
    )

  private fun PlaybackQueueState.titles() = items.joinToString("") { it.title!! }

  private fun PlaybackQueueState.playing() = shuffleOrder.joinToString("") { items[it].title!! }

  private fun PlaybackQueueState.ids(titles: String) = items.filter { it.title!! in titles }.mapTo(hashSetOf()) { it.queueEntryId }

  @Test
  fun severalEntriesLeaveAndComeBackToTheirPlaces() {
    val queue = queue("a", "b", "c", "d", "e", current = 2)
    val removal = PlaybackQueueReducer.removeEntries(queue, queue.ids("abce"))!!
    assertEquals("cd", removal.state.titles())
    assertEquals("c", removal.state.currentItem?.title)
    assertEquals("abcde", PlaybackQueueReducer.restoreEntries(removal.state, removal.removed)!!.titles())
    assertNull(PlaybackQueueReducer.restoreEntries(queue, removal.removed))
  }

  @Test
  fun undoWorksAfterTheQueueWentOnAndGrew() {
    val queue = queue("a", "b", "c", "d", current = 0)
    val removal = PlaybackQueueReducer.removeEntries(queue, queue.ids("b"))!!
    val later = PlaybackQueueReducer.append(PlaybackQueueReducer.next(removal.state)!!, queue("x").items)!!
    val restored = PlaybackQueueReducer.restoreEntries(later, removal.removed)!!
    assertEquals("abcdx", restored.titles())
    assertEquals("c", restored.currentItem?.title)
  }

  @Test
  fun aShuffledQueueKeepsItsOrder() {
    val queue = queue("a", "b", "c", "d", "e", current = 3, order = listOf(4, 3, 0, 2, 1))
    assertEquals("edacb", queue.playing())
    assertEquals(1, queue.shufflePosition)
    val removal = PlaybackQueueReducer.removeEntries(queue, queue.ids("ea"))!!
    assertEquals("dcb", removal.state.playing())
    assertEquals("d", removal.state.items[removal.state.shuffleOrder[removal.state.shufflePosition]].title)
    val restored = PlaybackQueueReducer.restoreEntries(removal.state, removal.removed)!!
    assertEquals("edacb", restored.playing())
    assertEquals("abcde", restored.titles())
    assertEquals(1, restored.shufflePosition)
  }

  @Test
  fun chosenSongsPlayNextInTheirOrder() {
    val queue = queue("a", "b", "c", "d", "e", current = 2)
    val next = PlaybackQueueReducer.moveNext(queue, queue.ids("eac"))!!
    assertEquals("bcaed", next.titles())
    assertEquals("c", next.currentItem?.title)
    val shuffled = queue("a", "b", "c", "d", "e", current = 3, order = listOf(3, 0, 2, 1, 4))
    val nextShuffled = PlaybackQueueReducer.moveNext(shuffled, shuffled.ids("eb"))!!
    assertEquals("abcde", nextShuffled.titles())
    assertEquals("dbeac", nextShuffled.playing())
    assertNull(PlaybackQueueReducer.moveNext(queue, queue.ids("c")))
  }

  @Test
  fun aSongMovesWhereItIsShown() {
    val queue = queue("a", "b", "c", "d", current = 1)
    assertEquals("acbd", PlaybackQueueReducer.moveInPlayOrder(queue, queue.items[1].queueEntryId, 2)!!.titles())
    val shuffled = queue("a", "b", "c", "d", current = 1, order = listOf(3, 1, 0, 2))
    val moved = PlaybackQueueReducer.moveInPlayOrder(shuffled, shuffled.items[2].queueEntryId, 0)!!
    assertEquals("cdba", moved.playing())
    assertEquals("abcd", moved.titles())
    assertEquals("b", moved.currentItem?.title)
    assertEquals("a", PlaybackQueueReducer.peekNext(moved)?.title)
  }

  @Test
  fun repeatsAreFoundWithoutTouchingTheCurrentSong() {
    val queue = queue("a1", "b1", "a2", "c1", "b2", current = 2)
    val repeated = PlaybackQueueReducer.repeatedEntries(queue)
    assertEquals(listOf("a1", "b2"), queue.items.filter { it.queueEntryId in repeated }.map { it.title })
    assertTrue(PlaybackQueueReducer.repeatedEntries(queue("a", "b")).isEmpty())
  }

  @Test
  fun upcomingFollowsTheOrderOfPlay() {
    val queue = queue("a", "b", "c", "d", current = 1)
    assertEquals(queue.ids("cd"), PlaybackQueueReducer.upcomingEntries(queue))
    val shuffled = queue("a", "b", "c", "d", current = 1, order = listOf(3, 1, 0, 2))
    assertEquals(shuffled.ids("ac"), PlaybackQueueReducer.upcomingEntries(shuffled))
  }

  @Test
  fun aLargeQueueIsClearedAtOnce() {
    val items = List(10_000) { PlaybackItem.fromUri("content://music/$it", title = "$it") }
    val queue = PlaybackQueueReducer.replace(PlaybackQueueState(shuffleEnabled = true), items, 5, isExplicitQueue = true, isM3u = false)
    val removal = PlaybackQueueReducer.removeEntries(queue, PlaybackQueueReducer.upcomingEntries(queue))!!
    assertEquals(1, removal.state.items.size)
    assertEquals(queue.shuffleOrder, PlaybackQueueReducer.restoreEntries(removal.state, removal.removed)!!.shuffleOrder)
  }

  @Test
  fun whatPlayedLastComesBackWithoutLostSongs() {
    val songs = listOf(testSong("a"), testSong("b"), testSong("c"), testSong("d"))
    val library = MusicLibrary.of(songs - songs[1])
    val saved = SavedMusicQueue(songs.map { it.path }, index = 2, seconds = 42, order = listOf(2, 1, 0, 3))
    val restored = saved.restoredFrom(library)!!
    assertEquals(listOf("a", "c", "d"), restored.songs.map { it.title })
    assertEquals(1, restored.index)
    assertEquals(42, restored.seconds)
    assertEquals(listOf(1, 0, 2), restored.order)
    // The song itself is gone, or the file is damaged.
    assertNull(saved.copy(index = 1).restoredFrom(library))
    assertNull(saved.copy(index = 9).restoredFrom(library))
    assertEquals(emptyList<Int>(), saved.copy(order = listOf(1)).restoredFrom(library)!!.order)
  }

  @Test
  fun aSongThatWasAsGoodAsOverStartsAgain() {
    val songs = listOf(testSong("a", seconds = 100))
    val library = MusicLibrary.of(songs)
    assertEquals(0, SavedMusicQueue(songs.map { it.path }, 0, 97).restoredFrom(library)!!.seconds)
    assertEquals(90, SavedMusicQueue(songs.map { it.path }, 0, 90).restoredFrom(library)!!.seconds)
  }
}
