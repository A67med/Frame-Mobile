// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDashboardLogicTest {
  private fun movie(
    id: Long,
    title: String = "Movie $id",
    addedAt: Long = id * 100L,
    genre: String = "Drama",
    backdrop: String? = "/b$id.jpg",
    poster: String? = "/p$id.jpg",
    voteAverage: Double = 7.5,
    popularity: Double = 20.0,
    imdbRating: Double? = null,
  ) = LibraryMediaEntity(
    id = id,
    folderId = 1L,
    documentUri = "content://frame/movie/$id",
    fileName = "$title.mkv",
    relativePath = "Movies/$title.mkv",
    mediaKind = LocalMediaKind.MOVIE.name,
    parsedTitle = title,
    title = title,
    backdropPath = backdrop,
    posterPath = poster,
    genresCsv = genre,
    voteAverage = voteAverage,
    popularity = popularity,
    imdbRating = imdbRating,
    addedAt = addedAt,
  )

  private fun episode(
    id: Long,
    seriesId: Int,
    season: Int,
    ep: Int,
    addedAt: Long = id * 100L,
  ) = LibraryMediaEntity(
    id = id,
    folderId = 1L,
    documentUri = "content://frame/show/$seriesId/s${season}e$ep",
    fileName = "Show.S0${season}E0${ep}.mkv",
    relativePath = "Shows/S0$season/E0$ep.mkv",
    mediaKind = LocalMediaKind.EPISODE.name,
    parsedTitle = "Show $seriesId",
    title = "Show $seriesId",
    seriesTmdbId = seriesId,
    seasonNumber = season,
    episodeNumber = ep,
    episodeTitle = "Episode $ep",
    addedAt = addedAt,
  )

  @Test
  fun emptyLibraryProducesCleanEmptyDashboard() {
    val dashboard = HomeDashboardLogic.buildDashboard(emptyList(), emptyMap(), emptyList(), emptyList())
    assertTrue(dashboard.featured.isEmpty())
    assertTrue(dashboard.recentMovies.isEmpty())
    assertTrue(dashboard.recentShows.isEmpty())
    assertTrue(dashboard.recentlyWatched.isEmpty())
    assertTrue(dashboard.unwatchedMoviesPool.isEmpty())
    assertFalse(dashboard.stats.hasAnyMedia)
    assertEquals(0, dashboard.stats.totalMovies)
    assertEquals(0, dashboard.stats.totalShows)
  }

  @Test
  fun featuredHeroPrioritizesUnfinishedAndRotatesRecentLeads() {
    val m1 = movie(1L, "Lead One", voteAverage = 9.0, popularity = 100.0)
    val m2 = movie(2L, "Lead Two", voteAverage = 8.5, popularity = 80.0)
    val m3 = movie(3L, "In Progress", voteAverage = 7.0, popularity = 10.0)

    val unfinished =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(m3),
          documentUri = m3.documentUri,
          title = m3.title,
          positionMs = 600_000L,
          durationMs = 3_600_000L,
          watched = false,
          lastWatchedAt = 10_000L,
        ),
      )

    val firstRun =
      HomeDashboardLogic.buildDashboard(
        media = listOf(m1, m2, m3),
        seriesByTmdb = emptyMap(),
        unfinished = unfinished,
        allHistory = unfinished,
        recentHeroIds = emptyList(),
      )
    assertEquals(m3.id, firstRun.featured.first().id)
    assertEquals(m1.id, firstRun.featured[1].id)

    // After m1 was already featured recently, m2 should take priority over m1
    val rotatedRun =
      HomeDashboardLogic.buildDashboard(
        media = listOf(m1, m2, m3),
        seriesByTmdb = emptyMap(),
        unfinished = unfinished,
        allHistory = unfinished,
        recentHeroIds = listOf(m1.id),
      )
    assertEquals(m3.id, rotatedRun.featured.first().id)
    assertEquals(m2.id, rotatedRun.featured[1].id)
  }

  @Test
  fun yourNextWatchExcludesWatchedAndUnfinishedAndSupportsVarietyAndShuffle() {
    val watched = movie(1L, "Watched Movie")
    val inProgress = movie(2L, "In Progress")
    val unwatched =
      (3L..18L).map { id ->
        val genre = when ((id % 4).toInt()) {
          0 -> "Sci-Fi"
          1 -> "Thriller"
          2 -> "Drama"
          else -> "Action"
        }
        movie(id, "Unwatched $id", genre = genre, voteAverage = 6.0 + (id % 4), popularity = id * 3.0)
      }

    val history =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(watched),
          documentUri = watched.documentUri,
          title = watched.title,
          positionMs = 5_000_000L,
          durationMs = 5_000_000L,
          watched = true,
          lastWatchedAt = 500L,
        ),
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(inProgress),
          documentUri = inProgress.documentUri,
          title = inProgress.title,
          positionMs = 1_200_000L,
          durationMs = 5_000_000L,
          watched = false,
          lastWatchedAt = 600L,
        ),
      )

    val dashboard =
      HomeDashboardLogic.buildDashboard(
        media = listOf(watched, inProgress) + unwatched,
        seriesByTmdb = emptyMap(),
        unfinished = listOf(history[1]),
        allHistory = history,
      )

    assertFalse(dashboard.unwatchedMoviesPool.any { it.id == watched.id || it.id == inProgress.id })
    val pickA = HomeDashboardLogic.selectYourNextWatch(dashboard.unwatchedMoviesPool, seed = 101L, limit = 8)
    val pickB = HomeDashboardLogic.selectYourNextWatch(dashboard.unwatchedMoviesPool, seed = 99999L, limit = 8)
    assertEquals(8, pickA.size)
    assertEquals(8, pickB.size)
    assertNotEquals(pickA.map { it.id }, pickB.map { it.id })
    // Verify genre diversity in top 8 picks (more than 1 distinct genre represented)
    assertTrue(pickA.map { it.genresCsv }.distinct().size >= 3)
  }

  @Test
  fun recentlyWatchedContainsOnlyCompletedDeduplicatedEntriesAndAccurateStats() {
    val m1 = movie(1L, "Completed Film")
    val m2 = movie(2L, "Unfinished Film")
    val ep1 = episode(10L, seriesId = 77, season = 1, ep = 1, addedAt = 1000L)
    val ep2 = episode(11L, seriesId = 77, season = 1, ep = 2, addedAt = 2000L)
    val seriesMap = mapOf(77 to SeriesEntity(tmdbId = 77, title = "Severance", posterPath = "/sev.jpg"))

    val history =
      listOf(
        // Duplicate viewing events for the same movie
        WatchProgressEntity(
          mediaKey = "uri:${m1.documentUri}",
          documentUri = m1.documentUri,
          title = m1.title,
          watched = true,
          lastWatchedAt = 2000L,
        ),
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(m1),
          documentUri = m1.documentUri,
          title = m1.title,
          watched = true,
          lastWatchedAt = 5000L,
        ),
        // Unfinished entry must NOT appear in Recently Watched
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(m2),
          documentUri = m2.documentUri,
          title = m2.title,
          positionMs = 1_000_000L,
          durationMs = 5_000_000L,
          watched = false,
          lastWatchedAt = 9000L,
        ),
        // Completed episode
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(ep1),
          documentUri = ep1.documentUri,
          seriesTmdbId = 77,
          mediaKind = LocalMediaKind.EPISODE.name,
          title = "Severance",
          seasonNumber = 1,
          episodeNumber = 1,
          watched = true,
          lastWatchedAt = 7000L,
        ),
      )

    val dashboard =
      HomeDashboardLogic.buildDashboard(
        media = listOf(m1, m2, ep1, ep2),
        seriesByTmdb = seriesMap,
        unfinished = listOf(history[2]),
        allHistory = history,
      )

    assertEquals(2, dashboard.recentlyWatched.size)
    assertEquals("Severance", dashboard.recentlyWatched[0].title)
    assertTrue(dashboard.recentlyWatched[0].subtitle.contains("S01E01"))
    assertEquals("Completed Film", dashboard.recentlyWatched[1].title)

    assertEquals(2, dashboard.stats.totalMovies)
    assertEquals(1, dashboard.stats.totalShows)
    assertEquals(2, dashboard.stats.totalEpisodes)
    assertEquals(1, dashboard.stats.watchedMovies)
    assertEquals(1, dashboard.stats.watchedEpisodes)
  }

  @Test
  fun sectionOrderPersistsReorderingAndIntegratesNewlyIntroducedSections() {
    // Simulate a legacy saved order missing newly introduced sections (e.g. RECENTLY_WATCHED, YOUR_LIBRARY)
    val partialCsv = "SURPRISE_ME,CONTINUE_WATCHING,RECENTLY_ADDED"
    val resolved = HomeDashboardLogic.resolveSectionOrder(partialCsv)
    assertEquals(HomeSectionId.entries.size, resolved.size)
    // User's relative ordering is preserved
    assertTrue(resolved.indexOf(HomeSectionId.SURPRISE_ME) < resolved.indexOf(HomeSectionId.CONTINUE_WATCHING))
    assertTrue(resolved.indexOf(HomeSectionId.CONTINUE_WATCHING) < resolved.indexOf(HomeSectionId.RECENTLY_ADDED))

    val moved = HomeDashboardLogic.moveSection(resolved, HomeSectionId.RECENTLY_ADDED, -1)
    assertEquals(resolved.indexOf(HomeSectionId.RECENTLY_ADDED) - 1, moved.indexOf(HomeSectionId.RECENTLY_ADDED))

    val roundTrip = HomeDashboardLogic.resolveSectionOrder(HomeDashboardLogic.encodeSectionOrder(moved))
    assertEquals(moved, roundTrip)
  }
}
