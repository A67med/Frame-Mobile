// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryContentTest {
  private fun media(
    id: Int,
    title: String = "Film $id",
    releaseDate: String? = null,
    runtimeMinutes: Int? = null,
    fileSize: Long = 0L,
    popularity: Double = 0.0,
    imdbRating: Double? = null,
    voteAverage: Double = 0.0,
  ) = LibraryMediaEntity(
    id = id.toLong(),
    folderId = 1,
    documentUri = "uri$id",
    fileName = "$id.mkv",
    relativePath = "",
    fileSize = fileSize,
    parsedTitle = title,
    title = title,
    mediaKind = "MOVIE",
    releaseDate = releaseDate,
    runtimeMinutes = runtimeMinutes,
    voteAverage = voteAverage,
    popularity = popularity,
    imdbRating = imdbRating,
    addedAt = id.toLong(),
    tmdbId = id.takeIf { it % 2 == 0 },
  )

  @Test
  fun newestShelfCombinesShowsOnceAndIndexesOlderResumeItems() {
    val movies = (5000 downTo 1).map { media(it) }
    val episode = media(5002).copy(mediaKind = "EPISODE", seriesTmdbId = 42, episodeNumber = 2)
    val previous = episode.copy(id = 5001, documentUri = "previous", episodeNumber = 1, addedAt = 5001)
    val data = listOf(episode, previous) + movies
    val home = homeContent(data)
    assertEquals(listOf(episode) + movies.take(15), home.newest)
    assertEquals(movies.last(), home.byUri["uri1"])
    val library = libraryContent(data, LibrarySortSpec(LibrarySortCriterion.ADDED_DATE, ascending = false), showUnmatchedOnly = true)
    assertEquals(movies.filter { it.tmdbId == null }, library.movies)
    assertEquals(listOf(previous, episode), library.shows.single().third)
  }

  @Test
  fun sortingPreservesStableOrderAndPlacesMissingMetadataAtEndInBothDirections() {
    val a = media(1, title = "Alpha", releaseDate = "2020-01-01", runtimeMinutes = 90, fileSize = 1_000L, popularity = 50.0, imdbRating = 7.2)
    val b = media(2, title = "Beta", releaseDate = "2024-06-15", runtimeMinutes = 150, fileSize = 5_000L, popularity = 120.0, imdbRating = 8.9)
    val c = media(3, title = "Gamma", releaseDate = null, runtimeMinutes = null, fileSize = 0L, popularity = 0.0, imdbRating = null)
    val source = listOf(c, b, a)

    // Title A-Z and Z-A
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.TITLE, true), false).movies.map { it.id })
    assertEquals(listOf(3L, 2L, 1L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.TITLE, false), false).movies.map { it.id })

    // Release Date: missing metadata (c) stays last in both ASC and DESC
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.RELEASE_DATE, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.RELEASE_DATE, true), false).movies.map { it.id })

    // Duration: missing metadata (c) stays last in both ASC and DESC
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.DURATION, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.DURATION, true), false).movies.map { it.id })

    // IMDb Rating, Popularity, File Size
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.IMDB_RATING, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.IMDB_RATING, true), false).movies.map { it.id })
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.POPULARITY, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.FILE_SIZE, true), false).movies.map { it.id })
  }

  @Test
  fun exposesOnlyCriteriaBackedByAvailableDataAndSupportsWatchHistorySorts() {
    // Only TMDB voteAverage present, no IMDb rating or popularity -> neither IMDB_RATING nor POPULARITY should be exposed
    val m1 = media(1, title = "Alpha", voteAverage = 8.4)
    val m2 = media(2, title = "Beta", voteAverage = 7.9)
    val p1 =
      WatchProgressEntity(
        mediaKey = SmartLibraryManager.mediaKeyFor(m1),
        documentUri = m1.documentUri,
        title = m1.title,
        positionMs = 1_500_000L,
        durationMs = 3_000_000L,
        watched = false,
        lastWatchedAt = 10_000L,
      )
    val p2 =
      WatchProgressEntity(
        mediaKey = SmartLibraryManager.mediaKeyFor(m2),
        documentUri = m2.documentUri,
        title = m2.title,
        positionMs = 3_000_000L,
        durationMs = 3_000_000L,
        watched = true,
        lastWatchedAt = 5_000L,
      )
    val progressByUri = mapOf(m1.documentUri to p1, m2.documentUri to p2)

    val byLastPlayed =
      libraryContent(
        allMedia = listOf(m1, m2),
        sortSpec = LibrarySortSpec(LibrarySortCriterion.LAST_PLAYED, ascending = false),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
      )
    assertFalse(LibrarySortCriterion.IMDB_RATING in byLastPlayed.availableMovieCriteria)
    assertFalse(LibrarySortCriterion.POPULARITY in byLastPlayed.availableMovieCriteria)
    assertTrue(LibrarySortCriterion.LAST_PLAYED in byLastPlayed.availableMovieCriteria)
    assertTrue(LibrarySortCriterion.WATCH_PROGRESS in byLastPlayed.availableMovieCriteria)
    assertEquals(listOf(1L, 2L), byLastPlayed.movies.map { it.id })

    val byProgress =
      libraryContent(
        allMedia = listOf(m1, m2),
        sortSpec = LibrarySortSpec(LibrarySortCriterion.WATCH_PROGRESS, ascending = false),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
      )
    assertEquals(listOf(2L, 1L), byProgress.movies.map { it.id })
  }
}
