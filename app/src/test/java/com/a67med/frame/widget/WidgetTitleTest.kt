// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.widget

import com.a67med.frame.library.DAY_MS
import com.a67med.frame.library.HOUR_MS
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.NOW
import com.a67med.frame.library.played
import com.a67med.frame.library.testEpisode
import com.a67med.frame.library.testMovie
import com.a67med.frame.library.testSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class WidgetTitleTest {
  private val film = testMovie(1, "Dune").copy(releaseDate = "2021-09-15", posterPath = "/p.jpg", backdropPath = "/b.jpg", runtimeMinutes = 155, voteAverage = 7.8)
  private val otherFilm = testMovie(2, "Arrival")
  private val first = testEpisode(11, 2, 3)
  private val second = testEpisode(12, 2, 4).copy(episodeTitle = "Low tide", stillPath = "/still.jpg")

  private fun titles(
    library: LibrarySnapshot,
    dismissed: Set<String> = emptySet(),
    canRead: (String) -> Boolean = { true },
  ) = continueTitles(library, dismissed, WidgetSizing.MAX_TITLES, NOW, canRead)

  @Test
  fun `a movie shows what is left of it`() {
    val library = LibrarySnapshot(listOf(film), history = listOf(played(film, at = NOW - HOUR_MS, positionMs = 52 * 60_000L)))
    val title = titles(library).single()
    assertEquals("Dune", title.title)
    assertEquals("2021", title.code)
    assertEquals("48 min left", title.state)
    assertEquals("2021 · 48 min left", title.line)
    // The name is on its poster, and the year would not help to choose it.
    assertEquals("48 min left", title.caption)
    assertEquals(0.52f, title.fraction, 0.001f)
    assertTrue(title.backdropUrl!!.endsWith("/w780/b.jpg"))
    assertTrue(title.posterUrl!!.endsWith("/w342/p.jpg"))
  }

  @Test
  fun `a show moves on to its next episode`() {
    val library = LibrarySnapshot(listOf(first, second), listOf(testSeries()), listOf(played(first, at = NOW - HOUR_MS, watched = true)))
    val title = titles(library).single()
    assertEquals("The Show", title.title)
    assertEquals("S2 E4", title.code)
    assertEquals("S2 E4", title.caption)
    assertEquals("S2 E4 · Low tide", title.facts)
    assertEquals("Next episode", title.state)
    assertEquals(0f, title.fraction, 0f)
    assertEquals(second.id, title.mediaId)
    assertTrue(title.backdropUrl!!.endsWith("/still.jpg"))
  }

  @Test
  fun `widgets leave out what the app leaves out`() {
    val history = listOf(played(film, NOW - HOUR_MS), played(otherFilm, NOW - 2 * HOUR_MS), played(first, NOW - 3 * HOUR_MS))
    val library = LibrarySnapshot(listOf(film, otherFilm, first), listOf(testSeries()), history)
    assertEquals(listOf("Dune", "Arrival", "The Show"), titles(library).map { it.title })
    assertEquals(listOf("Arrival", "The Show"), titles(library, canRead = { it != film.documentUri }).map { it.title })
    assertEquals(listOf("Dune", "The Show"), titles(library, dismissed = setOf("movie:2@${NOW - 2 * HOUR_MS}")).map { it.title })
    assertTrue(titles(LibrarySnapshot(listOf(film), history = listOf(played(film, NOW, watched = true)))).isEmpty())
  }

  @Test
  fun `next episode ignores movies and shows that cannot be read`() {
    val elsewhere = testEpisode(21, 1, 1, series = 8)
    val history = listOf(played(film, NOW - HOUR_MS), played(first, NOW - 2 * HOUR_MS, watched = true), played(elsewhere, NOW - DAY_MS))
    val library = LibrarySnapshot(listOf(film, first, second, elsewhere), listOf(testSeries(), testSeries(8, "Another")), history)
    assertEquals(second.id, nextEpisodeTitle(library, emptySet(), NOW)?.mediaId)
    assertEquals(elsewhere.id, nextEpisodeTitle(library, emptySet(), NOW, canRead = { it != second.documentUri })?.mediaId)
    assertNull(nextEpisodeTitle(LibrarySnapshot(listOf(film), history = history), emptySet(), NOW))
  }

  @Test
  fun `a surprise is a movie nobody has started`() {
    val watched = testMovie(3)
    val started = testMovie(4)
    val unknown = testMovie(5, tmdbId = null)
    val library =
      LibrarySnapshot(
        listOf(film, watched, started, unknown, first),
        history = listOf(played(watched, NOW - DAY_MS, watched = true), played(started, NOW - HOUR_MS)),
      )
    repeat(20) { assertEquals(film.id, surpriseMovie(library, random = Random(it))?.id) }
    assertNull(surpriseMovie(library, canRead = { it != film.documentUri }))
    val title = film.toWidgetTitle()
    assertEquals("2021 · 2h 35m · ★ 7.8", title.facts)
    assertNull(title.state)
    assertEquals("2021", title.line)
  }

  @Test
  fun `a surprise stays until it is started or another is asked for`() {
    val movies = (1L..6L).map(::testMovie)
    val library = LibrarySnapshot(movies)
    repeat(20) {
      assertEquals(4L, surpriseMovie(library, keepId = 4, random = Random(it))?.id)
      assertNotEquals(4L, surpriseMovie(library, skipId = 4, random = Random(it))?.id)
    }
    val started = LibrarySnapshot(movies, history = listOf(played(movies[3], NOW)))
    assertNotEquals(4L, surpriseMovie(started, keepId = 4)?.id)
    // The only movie is better than none.
    assertEquals(1L, surpriseMovie(LibrarySnapshot(movies.take(1)), skipId = 1)?.id)
  }

  @Test
  fun `only files that are offered are opened`() {
    val library = LibrarySnapshot((1L..50L).map(::testMovie))
    var asked = 0
    surpriseMovie(library, random = Random(1)) { ++asked == 3 }
    assertEquals(3, asked)
  }

  @Test
  fun `posters keep their shape at usual sizes`() {
    for ((width, height) in listOf(376 to 220, 320 to 170, 276 to 200, 360 to 240)) {
      val slots = WidgetSizing.posterSlots(WidgetSize(width, height), titles = 4)
      assertTrue("$width × $height: ${slots.size}", slots.size in 2..4)
      val shape = slots.first().width.toFloat() / slots.first().height
      assertTrue("$width × $height: $shape", abs(shape - 2f / 3f) < 0.17f)
      assertTrue(slots.sumOf { it.width + 8 } <= width - 16)
    }
    // Two titles share a wide widget, so they are shown as scenes.
    assertTrue(WidgetSizing.posterSlots(WidgetSize(376, 170), titles = 2).first().run { width > height })
    assertEquals(4, WidgetSizing.posterSlots(WidgetSize(600, 110), titles = 4).size)
  }

  @Test
  fun `tall and narrow collections are lists`() {
    assertEquals(0, WidgetSizing.lineCount(WidgetSize(376, 220)))
    assertEquals(4, WidgetSizing.lineCount(WidgetSize(376, 330)))
    assertEquals(2, WidgetSizing.lineCount(WidgetSize(180, 200)))
    assertEquals(4, WidgetSizing.lineCount(WidgetSize(180, 700)))
  }

  @Test
  fun `low and narrow widgets drop what does not fit`() {
    assertTrue(WidgetSizing.isBar(WidgetSize(360, 72)))
    assertTrue(!WidgetSizing.isBar(WidgetSize(360, 176)))
    assertTrue(WidgetSizing.showsLabel(WidgetSize(164, 176)))
    assertTrue(!WidgetSizing.showsLabel(WidgetSize(110, 176)))
    assertTrue(!WidgetSizing.showsLabel(WidgetSize(164, 120)))
    // Large text needs more height for the same lines.
    assertTrue(!WidgetSizing.showsLabel(WidgetSize(164, 140), fontScale = 1.5f))
    assertEquals(2, WidgetSizing.titleLines(WidgetSize(164, 176)))
    assertEquals(1, WidgetSizing.titleLines(WidgetSize(164, 176), fontScale = 1.5f))
    // A narrow bar keeps the button and drops the picture.
    assertTrue(WidgetSizing.barShowsPlay(200) && !WidgetSizing.barShowsPicture(200))
    assertTrue(!WidgetSizing.barShowsPlay(230) && WidgetSizing.barShowsPicture(230))
  }

  @Test
  fun `the cover fills music widgets that are not wide`() {
    assertTrue(WidgetSizing.coverFills(WidgetSize(164, 176)))
    assertTrue(WidgetSizing.coverFills(WidgetSize(276, 272)))
    assertTrue(!WidgetSizing.coverFills(WidgetSize(368, 176)))
  }

  @Test
  fun `the music bar shows as many buttons as a finger can tell apart`() {
    val counts = listOf(180, 191, 192, 250, 271, 272, 368).associateWith(WidgetSizing::musicBarButtons)
    assertEquals(mapOf(180 to 2, 191 to 2, 192 to 3, 250 to 3, 271 to 3, 272 to 5, 368 to 5), counts)
    for ((width, count) in counts) assertTrue("$width dp", (width - 72) / count >= 40)
  }

  @Test
  fun `a low row drops the progress line first and then the facts`() {
    assertTrue(!WidgetSizing.barShowsFacts(40, 1.3f) && WidgetSizing.barShowsProgress(40, 1.3f))
    assertTrue(WidgetSizing.barShowsFacts(40) && !WidgetSizing.barShowsProgress(40))
    for (fontScale in listOf(1f, 1.3f)) {
      assertTrue("× $fontScale", WidgetSizing.barShowsFacts(WidgetSizing.BAR_HEIGHT, fontScale) && WidgetSizing.barShowsProgress(WidgetSizing.BAR_HEIGHT, fontScale))
    }
  }

  @Test
  fun `the music bar only loses its title in rows that are too low for it`() {
    assertTrue(!WidgetSizing.musicBarShowsTitle(40))
    assertTrue(WidgetSizing.musicBarShowsTitle(56))
    for (fontScale in listOf(1f, 1.3f, 2f)) assertTrue("× $fontScale", WidgetSizing.musicBarShowsTitle(WidgetSizing.BAR_HEIGHT, fontScale))
  }
}
