// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.NOW
import com.a67med.frame.library.played
import com.a67med.frame.library.testEpisode
import com.a67med.frame.library.testMovie
import com.a67med.frame.library.testSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LibraryInsightsTest {
  private val gb = 1_000_000_000L
  private val folders = listOf(LibraryFolderEntity(1, "tree:1", "Films"), LibraryFolderEntity(2, "tree:2", "Shows"))

  private val heat = testMovie(1, "Heat", tmdbId = 949, fileName = "Heat.1080p.mkv", size = 9 * gb).copy(runtimeMinutes = 170, voteAverage = 7.9, releaseDate = "1995-12-15", genresCsv = "Crime")
  private val heat4k = heat.copy(id = 2, documentUri = "content://frame/file/2", fileName = "Heat.2160p.mkv", fileSize = 20 * gb)
  private val clip = testMovie(3, "Clip", tmdbId = null, size = 0)
  private val episodes = listOf(testEpisode(10, 1, 1).copy(folderId = 2, runtimeMinutes = 50), testEpisode(11, 1, 2).copy(folderId = 2, runtimeMinutes = 50))
  private val media = listOf(heat, heat4k, clip) + episodes

  private fun insights(vararg history: WatchProgressEntity) = LibraryInsights.of(LibrarySnapshot(media, listOf(testSeries()), history.toList()), folders, NOW, ZoneOffset.UTC)

  @Test
  fun titlesAreCountedOnceAndStorageCountsEveryFile() {
    val shown = insights()
    assertEquals(listOf(2, 1, 2, 1), listOf(shown.movies, shown.shows, shown.episodes, shown.unidentified))
    assertEquals(5, shown.files)
    assertEquals(29 * gb + episodes.sumOf { it.fileSize }, shown.bytes)
    assertEquals(1, shown.filesWithoutSize)
    assertEquals(listOf("Films", "Shows"), shown.folders.map { it.folder.displayName })
    assertEquals(listOf(PictureQuality.UHD, PictureQuality.FULL_HD, null), shown.qualities.map { it.quality })
    assertEquals(2L, shown.largest.first().id)
    assertEquals(4, shown.largest.size)
  }

  @Test
  fun measuredAndEstimatedLengthsAreKeptApart() {
    val untouched = insights().length
    assertEquals(LibraryLength(measuredMinutes = 0, estimatedMinutes = 270, unknown = 1), untouched)
    val shown = insights(played(heat, NOW, durationMs = 171 * 60_000L), played(clip, NOW, durationMs = 5 * 60_000L)).length
    assertEquals(LibraryLength(measuredMinutes = 176, estimatedMinutes = 100, unknown = 0), shown)
    assertEquals(276, shown.totalMinutes)
  }

  @Test
  fun watchedCountsFollowTitlesAndShows() {
    val shown = insights(played(heat, NOW, watched = true), played(episodes[0], NOW, watched = true), played(episodes[1], NOW))
    assertEquals(listOf(1, 1, 0, 1), listOf(shown.watchedMovies, shown.watchedEpisodes, shown.finishedShows, shown.started))
    assertEquals(1, insights(*episodes.map { played(it, NOW, watched = true) }.toTypedArray()).finishedShows)
  }

  @Test
  fun chartsHaveNoHolesAndLoseNothing() {
    val shown = insights()
    // Heat from the 1990s and the show from the 2010s, with the empty 2000s between them.
    assertEquals(listOf("1990s", "2000s", "2010s"), shown.decades.map { it.label })
    assertEquals(listOf(1f, 0f, 1f), shown.decades.map { it.value })
    assertEquals("1 title from the 1990s", shown.decades.first().description)
    assertEquals(4f, shown.sizes.sumOf { it.value.toDouble() }.toFloat())
    assertEquals(12, shown.added.size)
    assertEquals(shown.ratings.sumOf { it.value.toInt() }, 2)
    assertEquals(8.0, shown.middleRating!!, 0.001)
    val old = testMovie(5).copy(releaseDate = "1902-09-01")
    val spread = LibraryInsights.of(LibrarySnapshot(listOf(old, heat)), folders, NOW)
    assertTrue(spread.decades.size <= 10)
    assertEquals(2f, spread.decades.sumOf { it.value.toDouble() }.toFloat())
  }

  @Test
  fun anEmptyLibraryHasNothingToShow() {
    val shown = LibraryInsights.of(LibrarySnapshot(), folders, NOW)
    assertTrue(shown.isEmpty)
    assertNull(shown.middleRating)
    assertTrue(shown.decades.isEmpty() && shown.sizes.isEmpty() && shown.added.isEmpty() && shown.folders.isEmpty())
  }

  @Test
  fun historyIsGroupedByDayThisWeekAndByMonthBefore() {
    val movie = testMovie(1)

    fun at(date: String) = played(movie, LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli())
    val history = listOf("2026-03-10", "2026-03-09", "2026-03-06", "2026-03-06", "2026-03-01", "2026-01-15", "2025-12-31").map(::at)
    val groups = historyByDay(history, LocalDate.parse("2026-03-10"), ZoneOffset.UTC)
    assertEquals(listOf("Today", "Yesterday", "Friday", "March", "January", "December 2025"), groups.map { it.first })
    assertEquals(history, groups.flatMap { it.second })
  }
}
