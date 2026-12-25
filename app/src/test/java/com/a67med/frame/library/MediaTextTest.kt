// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class MediaTextTest {
  @Test
  fun timesAreWrittenOneWay() {
    assertEquals("48 min", formatRuntime(48))
    assertEquals("2h", formatRuntime(120))
    assertEquals("2h 5m", formatRuntime(125))
    assertEquals("1 min left", formatTimeLeft(0))
    assertEquals("23 min left", formatTimeLeft(22 * 60_000L + 1))
    assertEquals("1h left", formatTimeLeft(59 * 60_000L + 30_000))
    assertEquals("1h 1m left", formatTimeLeft(61 * 60_000L))
  }

  @Test
  fun daysAgoFollowTheCalendarAndNotTheClock() {
    fun at(value: String) = LocalDateTime.parse(value).toInstant(ZoneOffset.UTC).toEpochMilli()
    val now = at("2026-03-10T08:00:00")

    fun ago(value: String) = formatAgo(at(value), now, ZoneOffset.UTC)
    assertEquals("just now", ago("2026-03-10T07:59:40"))
    assertEquals("5 min ago", ago("2026-03-10T07:55:00"))
    assertEquals("1 hour ago", ago("2026-03-10T06:30:00"))
    assertEquals("yesterday", ago("2026-03-09T09:00:00"))
    assertEquals("5 days ago", ago("2026-03-05T23:00:00"))
    assertEquals("Feb 1", ago("2026-02-01T10:00:00"))
    assertEquals("Dec 24, 2025", ago("2025-12-24T10:00:00"))
    // A clock that was set back must not produce negative ages.
    assertEquals("just now", ago("2026-03-10T09:00:00"))
  }

  @Test
  fun thePlayerNamesTheEpisode() {
    val episode = testEpisode(1, season = 1, episode = 4)
    assertEquals("Show · S1 E4", episode.playerTitle())
    assertEquals("Show · S1 E4", episode.copy(episodeTitle = " ").playerTitle())
    assertEquals("Show · S1 E4 · Borrowed Air", episode.copy(episodeTitle = "Borrowed Air").playerTitle())
    assertEquals("Movie 2", testMovie(2).playerTitle())
  }

  @Test
  fun missingFactsStayMissing() {
    assertNull(episodeCode(1, null))
    assertEquals("S0 E3", episodeCode(0, 3))
    assertNull(formatRating(0.0))
    assertEquals("8.1", formatRating(8.06))
    assertEquals("1 file", countOf(1, "file"))
    assertEquals("0 files", countOf(0, "file"))
    assertEquals(listOf("Drama", "Crime"), testMovie(1).copy(genresCsv = "Drama, ,Crime,").genres)
    assertEquals(1995, testMovie(1).copy(releaseDate = "1995-12-15", parsedYear = 1994).year)
    assertEquals(1994, testMovie(1).copy(releaseDate = "", parsedYear = 1994).year)
  }
}
