// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.NOW
import com.a67med.frame.library.played
import com.a67med.frame.library.testEpisode
import com.a67med.frame.library.testMovie
import com.a67med.frame.library.testSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFiltersTest {
  private val heat = testMovie(1, "Heat", fileName = "Heat.2160p.mkv", addedAt = NOW - 2 * DAY_MS).copy(genresCsv = "Crime, Drama", releaseDate = "1995-12-15", voteAverage = 7.9, runtimeMinutes = 170)
  private val up = testMovie(2, "Up", fileName = "Up.1080p.mkv", addedAt = NOW - 60 * DAY_MS).copy(genresCsv = "Animation", releaseDate = "2009-05-28", voteAverage = 8.0, runtimeMinutes = 96, folderId = 2)
  private val clip = testMovie(3, "Clip", tmdbId = null, addedAt = NOW - 400 * DAY_MS)
  private val episodes = listOf(testEpisode(10, 1, 1), testEpisode(11, 1, 2))
  private val library = LibrarySnapshot(listOf(heat, up, clip) + episodes, listOf(testSeries()), listOf(played(up, NOW - DAY_MS, watched = true), played(episodes[0], NOW - 500 * DAY_MS)))
  private val index = LibraryIndex(library)

  private fun found(filters: LibraryFilters) = index.content(LibraryQuery(filters = filters), NOW)

  private fun movies(filters: LibraryFilters) = found(filters).movies.map { it.title }.sorted()

  @Test
  fun kindsNarrowAndValuesOfOneKindWiden() {
    assertEquals(listOf("Heat", "Up"), movies(LibraryFilters(genres = setOf("crime", "Animation"))))
    assertEquals(listOf("Heat"), movies(LibraryFilters(genres = setOf("Crime", "Animation"), qualities = setOf(PictureQuality.UHD))))
    assertEquals(emptyList<String>(), movies(LibraryFilters(genres = setOf("Crime"), qualities = setOf(PictureQuality.HD))))
  }

  @Test
  fun titlesWithoutTheAskedInformationAreLeftOut() {
    assertEquals(listOf("Up"), movies(LibraryFilters(yearFrom = 2000)))
    assertEquals(listOf("Heat"), movies(LibraryFilters(yearTo = 1999)))
    assertEquals(listOf("Up"), movies(LibraryFilters(minRating = 8)))
    assertEquals(listOf("Heat"), movies(LibraryFilters(lengths = setOf(LengthRange.LONG))))
  }

  @Test
  fun historyAndDatesAreUnderstood() {
    assertEquals(listOf("Heat"), movies(LibraryFilters(added = AddedPeriod.WEEK)))
    assertEquals(listOf("Up"), movies(LibraryFilters(played = PlayedPeriod.MONTH)))
    assertEquals(listOf("Clip", "Heat"), movies(LibraryFilters(played = PlayedPeriod.NEVER)))
    assertEquals(listOf("Up"), movies(LibraryFilters(states = setOf(WatchState.WATCHED))))
    assertEquals(1, found(LibraryFilters(played = PlayedPeriod.LONG_AGO)).shows.size)
    assertEquals(1, found(LibraryFilters(states = setOf(WatchState.STARTED))).shows.size)
    assertEquals(listOf("Up"), movies(LibraryFilters(folders = setOf(2))))
  }

  @Test
  fun lengthDescribesMoviesAndNeverHidesShows() {
    assertEquals(1, found(LibraryFilters(lengths = setOf(LengthRange.LONG))).shows.size)
    assertEquals(1, found(LibraryFilters(genres = setOf("Mystery"))).shows.size)
    assertEquals(0, found(LibraryFilters(genres = setOf("Animation"))).shows.size)
  }

  @Test
  fun filtersWorkTogetherWithSearchQuickFiltersAndHideWatched() {
    val query = LibraryQuery(filters = LibraryFilters(minRating = 7), searchQuery = "e", hideWatchedMovies = true, quickFilter = LibraryQuickFilter.UNWATCHED)
    assertEquals(listOf("Heat"), index.content(query, NOW).movies.map { it.title })
    val watchedOnly = LibraryQuery(filters = LibraryFilters(states = setOf(WatchState.WATCHED)), hideWatchedMovies = true)
    assertEquals(1, index.content(watchedOnly, NOW).hiddenWatchedMatches)
  }

  @Test
  fun everyActiveFilterCanBeRemovedOnItsOwn() {
    val all =
      LibraryFilters(
        genres = setOf("Crime", "Drama"), yearFrom = 1990, yearTo = 1999, minRating = 7, lengths = setOf(LengthRange.LONG),
        added = AddedPeriod.WEEK, played = PlayedPeriod.NEVER, states = setOf(WatchState.NOT_STARTED), folders = setOf(1), qualities = setOf(PictureQuality.UHD),
      )
    assertEquals(listOf("Heat"), movies(all))
    val active = all.active(mapOf(1L to "Films"))
    assertEquals(active.map { it.key }.distinct(), active.map { it.key })
    assertTrue(active.any { it.label == "1990–1999" } && active.any { it.label == "Films" })
    var left = all
    while (!left.isEmpty) left = left.active().first().removed
    assertEquals(LibraryFilters.None, left)
    assertEquals(active.size - 1, active.first().removed.active().size)
  }

  @Test
  fun filtersSurviveStorageAndUnreadableValuesMeanNoFilter() {
    val filters = LibraryFilters(genres = setOf("Crime"), added = AddedPeriod.YEAR, qualities = setOf(PictureQuality.SD))
    assertEquals(filters, LibraryFilters.decode(filters.encode()))
    assertEquals("", LibraryFilters.None.encode())
    for (broken in listOf("", "x", "{\"added\":\"CENTURY\"}")) assertTrue(LibraryFilters.decode(broken).isEmpty)
    assertEquals(emptySet<Long>(), LibraryFilters(folders = setOf(8)).keepingFolders(setOf(1, 2)).folders)
    assertFalse(LibraryFilters(folders = setOf(1, 8)).keepingFolders(setOf(1, 2)).isEmpty)
  }

  @Test
  fun onlyValuesOfThisLibraryAreOffered() {
    val content = found(LibraryFilters.None)
    assertEquals(setOf("Crime", "Drama", "Animation"), content.movieChoices.genres.map { it.first }.toSet())
    assertEquals(1995..2009, content.movieChoices.years)
    assertEquals(listOf(PictureQuality.UHD, PictureQuality.FULL_HD), content.movieChoices.qualities)
    assertEquals(setOf(1L, 2L), content.movieChoices.folders.toSet())
    assertEquals(listOf("Drama", "Mystery"), content.showChoices.genres.map { it.first })
  }
}
