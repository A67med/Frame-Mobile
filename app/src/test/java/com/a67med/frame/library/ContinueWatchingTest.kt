// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueWatchingTest {
  private val one = testEpisode(11, 1, 1)
  private val two = testEpisode(12, 1, 2)
  private val three = testEpisode(13, 1, 3)
  private val film = testMovie(1)

  private fun row(
    media: List<LibraryMediaEntity>,
    vararg history: WatchProgressEntity,
    dismissed: Set<String> = emptySet(),
    hidden: Set<String> = emptySet(),
    canRead: (String) -> Boolean = { true },
  ) = buildContinueWatching(LibrarySnapshot(media, listOf(testSeries()), history.toList(), hidden), dismissed, now = NOW, canRead = canRead)

  @Test
  fun finishingAnEpisodeOffersTheNextOneOfThatShowOnce() {
    val items = row(listOf(film, one, two, three), played(film, NOW - 5), played(one, NOW - 3, watched = true))
    assertEquals(listOf("tmdb:7", "movie:1"), items.map { it.key })
    val next = items.first()
    assertTrue(next.isNextEpisode)
    assertEquals(two.documentUri, next.uri)
    assertEquals("The Show", next.title)
    assertEquals("S1 E2", next.subtitle)
    assertEquals(0f, next.fraction)
    assertNull(next.remainingMs)
  }

  @Test
  fun aStartedEpisodeIsResumedAndMissingOrWatchedOnesAreSkipped() {
    assertEquals(two.documentUri, row(listOf(one, two, three), played(one, NOW - 9, watched = true), played(two, NOW - 3)).single().uri)
    // Episode 2 is not on the device, episode 3 was seen before: nothing is left to offer.
    assertEquals(three.documentUri, row(listOf(one, three), played(one, NOW, watched = true)).single().uri)
    assertTrue(row(listOf(one, three), played(one, NOW, watched = true), played(three, NOW - 9, watched = true)).isEmpty())
  }

  @Test
  fun openingAnotherEpisodeForAMomentChangesNothing() {
    val items = row(listOf(one, two, three), played(three, NOW, positionMs = 3_000), played(one, NOW - 5))
    assertEquals(one.documentUri, items.single().uri)
  }

  @Test
  fun aShowNobodyPlayedForMonthsIsNotOfferedButAStartedMovieStays() {
    val longAgo = NOW - 200 * DAY_MS
    assertEquals(listOf("movie:1"), row(listOf(film, one, two), played(one, longAgo, watched = true), played(film, longAgo)).map { it.key })
  }

  @Test
  fun dismissedItemsReturnOnlyAfterBeingPlayedAgain() {
    val first = row(listOf(film), played(film, NOW - 5)).single()
    assertTrue(row(listOf(film), played(film, NOW - 5), dismissed = setOf(first.dismissalToken)).isEmpty())
    assertEquals(1, row(listOf(film), played(film, NOW), dismissed = setOf(first.dismissalToken)).size)
  }

  @Test
  fun hiddenUnreadableAndFinishedMoviesAreLeftOut() {
    assertTrue(row(emptyList(), played(film, NOW), hidden = setOf(film.documentUri)).isEmpty())
    assertTrue(row(listOf(film), played(film, NOW), canRead = { false }).isEmpty())
    assertTrue(row(listOf(film), played(film, NOW, watched = true)).isEmpty())
    // The file left the library, and nothing else can play it.
    assertTrue(row(emptyList(), played(film, NOW)).isEmpty())
  }

  @Test
  fun aMovieTakesOnePlaceHoweverManyFilesHoldIt() {
    val copy = film.copy(id = 2, documentUri = "content://frame/copy")
    val items = row(listOf(film, copy), played(film, NOW - 5), played(copy, NOW).copy(mediaKey = "local:copy"))
    assertEquals(listOf(copy.documentUri), items.map { it.uri })
    // Finished in one copy after it was left in the other: it is finished.
    assertTrue(row(listOf(film, copy), played(film, NOW - 5), played(copy, NOW, watched = true)).isEmpty())
  }

  @Test
  fun filesOpenedDirectlyAreResumableWithoutTheLibrary() {
    val direct = WatchProgressEntity("direct:x", "content://elsewhere/x", title = "Holiday", positionMs = 60_000, durationMs = 600_000, lastWatchedAt = NOW)
    val item = row(emptyList(), direct).single()
    assertEquals("Holiday", item.title)
    assertFalse(item.isEpisode)
    assertEquals(540_000L, item.remainingMs)
    assertEquals(0.1f, item.fraction, 0.001f)
  }

  @Test
  fun theLimitCountsShownItemsOnly() {
    val films = (1L..10L).map { testMovie(it) }
    val history = films.map { played(it, NOW - it.id) }.toTypedArray()
    val all = row(films, *history)
    val dismissed = all.take(3).mapTo(hashSetOf()) { it.dismissalToken }
    val limited = buildContinueWatching(LibrarySnapshot(films, history = history.toList()), dismissed, limit = 4, now = NOW)
    assertEquals(listOf(4L, 5L, 6L, 7L), limited.map { it.media?.id })
    assertTrue(buildContinueWatching(LibrarySnapshot(films, history = history.toList()), limit = 0).isEmpty())
  }
}
