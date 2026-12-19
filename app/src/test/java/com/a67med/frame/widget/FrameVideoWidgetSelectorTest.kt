/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Unit tests for the four Android Home-Screen Video Widgets.
 */

package com.a67med.frame.widget

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FrameVideoWidgetSelectorTest {
  private fun movie(
    id: Long,
    title: String,
    uri: String = "content://frame/movie/$id",
    available: Boolean = true,
    hidden: Boolean = false,
    year: Int = 2024,
  ): LibraryMediaEntity =
    LibraryMediaEntity(
      id = id,
      folderId = 1L,
      documentUri = uri,
      fileName = "$title.mkv",
      relativePath = "Movies/$title.mkv",
      mediaKind = LocalMediaKind.MOVIE.name,
      parsedTitle = title,
      parsedYear = year,
      title = title,
      releaseDate = "$year-05-01",
      runtimeMinutes = 122,
      available = available,
      hidden = hidden,
    )

  private fun episode(
    id: Long,
    seriesId: Int,
    seriesTitle: String,
    season: Int,
    episode: Int,
    epTitle: String = "Episode $episode",
    available: Boolean = true,
  ): LibraryMediaEntity =
    LibraryMediaEntity(
      id = id,
      folderId = 1L,
      documentUri = "content://frame/series/$seriesId/s${season}e$episode",
      fileName = "${seriesTitle}.S0${season}E0${episode}.mkv",
      relativePath = "Shows/$seriesTitle/S0${season}E0${episode}.mkv",
      mediaKind = LocalMediaKind.EPISODE.name,
      parsedTitle = seriesTitle,
      seasonNumber = season,
      episodeNumber = episode,
      episodeTitle = epTitle,
      seriesTmdbId = seriesId,
      title = seriesTitle,
      available = available,
    )

  @Test
  fun continueWatchingOrdersUnfinishedAvailableItemsAndExcludesWatchedOrMissing() {
    val m1 = movie(1L, "Dune: Part Two")
    val m2 = movie(2L, "Blade Runner 2049")
    val m3 = movie(3L, "Arrival")
    val mUnavailable = movie(4L, "Missing Movie", available = false)

    val history =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(m1),
          documentUri = m1.documentUri,
          title = m1.title,
          positionMs = 1_800_000L,
          durationMs = 5_400_000L,
          watched = false,
          lastWatchedAt = 300L,
        ),
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(m2),
          documentUri = m2.documentUri,
          title = m2.title,
          positionMs = 3_600_000L,
          durationMs = 7_200_000L,
          watched = true, // completed -> excluded
          lastWatchedAt = 400L,
        ),
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(m3),
          documentUri = m3.documentUri,
          title = m3.title,
          positionMs = 900_000L,
          durationMs = 3_600_000L,
          watched = false,
          lastWatchedAt = 200L,
        ),
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(mUnavailable),
          documentUri = mUnavailable.documentUri,
          title = mUnavailable.title,
          positionMs = 500_000L,
          durationMs = 3_600_000L,
          watched = false,
          lastWatchedAt = 500L,
        ),
      )

    val single = FrameVideoWidgetSelector.selectContinueWatchingList(history, listOf(m1, m2, m3, mUnavailable), limit = 1)
    assertEquals(1, single.size)
    assertEquals("Dune: Part Two", single.first().title)
    assertEquals(33, single.first().progressPercent)

    val collection = FrameVideoWidgetSelector.selectContinueWatchingList(history, listOf(m1, m2, m3, mUnavailable), limit = 3)
    assertEquals(listOf("Dune: Part Two", "Arrival"), collection.map { it.title })
  }

  @Test
  fun nextEpisodeSelectsOnlyLocallyAvailableNextEpisode() {
    val ep1 = episode(10L, 99, "Severance", season = 1, episode = 1, epTitle = "Good News About Hell")
    val ep2Missing = episode(11L, 99, "Severance", season = 1, episode = 2, available = false)
    val ep3 = episode(12L, 99, "Severance", season = 1, episode = 3, epTitle = "In Perpetuity")
    val seriesMap = mapOf(99 to SeriesEntity(tmdbId = 99, title = "Severance", seasonEpisodeCountsJson = """{"1":9}"""))

    val history =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(ep1),
          documentUri = ep1.documentUri,
          seriesTmdbId = 99,
          mediaKind = LocalMediaKind.EPISODE.name,
          title = "Severance",
          seasonNumber = 1,
          episodeNumber = 1,
          positionMs = 3_000_000L,
          durationMs = 3_100_000L,
          watched = true,
          lastWatchedAt = 1_000L,
        ),
      )

    // ep2 is unavailable locally, so selector must skip it and pick locally available ep3
    val next = FrameVideoWidgetSelector.selectNextEpisode(history, listOf(ep1, ep2Missing, ep3), seriesMap)
    assertNotNull(next)
    assertEquals("Severance", next!!.title)
    assertEquals(1, next.seasonNumber)
    assertEquals(3, next.episodeNumber)
    assertEquals(ep3.documentUri, next.documentUri)

    // When no later local episode exists, returns null gracefully
    val none = FrameVideoWidgetSelector.selectNextEpisode(history, listOf(ep1, ep2Missing), seriesMap)
    assertNull(none)
  }

  @Test
  fun nextEpisodePrioritizesUnfinishedAccessibleEpisodeBeforeNextEpisode() {
    val ep1 = episode(20L, 101, "Andor", season = 1, episode = 1, epTitle = "Kassa")
    val ep2 = episode(21L, 101, "Andor", season = 1, episode = 2, epTitle = "That Would Be Me")
    val seriesMap = mapOf(101 to SeriesEntity(tmdbId = 101, title = "Andor", seasonEpisodeCountsJson = """{"1":12}"""))

    val unfinishedHistory =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(ep1),
          documentUri = ep1.documentUri,
          seriesTmdbId = 101,
          mediaKind = LocalMediaKind.EPISODE.name,
          title = "Andor",
          seasonNumber = 1,
          episodeNumber = 1,
          positionMs = 600_000L,
          durationMs = 2_400_000L,
          watched = false,
          lastWatchedAt = 2_000L,
        ),
      )

    // Unfinished accessible ep1 must be offered for resume before ep2.
    val resumeFirst = FrameVideoWidgetSelector.selectNextEpisode(unfinishedHistory, listOf(ep1, ep2), seriesMap)
    assertNotNull(resumeFirst)
    assertEquals(1, resumeFirst!!.episodeNumber)
    assertEquals(ep1.documentUri, resumeFirst.documentUri)
    assertEquals(600_000L, resumeFirst.positionMs)
    assertEquals(25, resumeFirst.progressPercent)

    // If unfinished ep1 is unavailable locally, fall back gracefully to the next locally available episode.
    val fallbackNext =
      FrameVideoWidgetSelector.selectNextEpisode(
        unfinishedHistory,
        listOf(ep1.copy(available = false), ep2),
        seriesMap,
      )
    assertNotNull(fallbackNext)
    assertEquals(2, fallbackNext!!.episodeNumber)
    assertEquals(0L, fallbackNext.positionMs)
  }

  @Test
  fun hiddenMoviesAreExcludedFromContinueWatchingAndSurpriseMe() {
    val hiddenMovie = movie(30L, "Secret Movie", hidden = true)
    val visibleMovie = movie(31L, "Visible Movie", hidden = false)
    val history =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(hiddenMovie),
          documentUri = hiddenMovie.documentUri,
          title = hiddenMovie.title,
          positionMs = 500_000L,
          durationMs = 3_600_000L,
          watched = false,
          lastWatchedAt = 5_000L,
        ),
      )
    assertTrue(
      FrameVideoWidgetSelector.selectContinueWatchingList(history, listOf(hiddenMovie, visibleMovie), limit = 3).isEmpty(),
    )
    val surprise = FrameVideoWidgetSelector.selectSurpriseMeMovie(listOf(hiddenMovie, visibleMovie), emptyList())
    assertNotNull(surprise)
    assertEquals("Visible Movie", surprise!!.title)
  }

  @Test
  fun surpriseMeExcludesWatchedUnavailableAndPreviousMovieWhenAlternativesExist() {
    val watched = movie(1L, "Watched Film")
    val unwatchedA = movie(2L, "Interstellar")
    val unwatchedB = movie(3L, "Past Lives")
    val missing = movie(4L, "Deleted Film", available = false)
    val ep = episode(5L, 42, "Andor", 1, 1)

    val history =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(watched),
          documentUri = watched.documentUri,
          title = watched.title,
          watched = true,
          lastWatchedAt = 100L,
        ),
      )

    val pick1 =
      FrameVideoWidgetSelector.selectSurpriseMeMovie(
        availableMedia = listOf(watched, unwatchedA, unwatchedB, missing, ep),
        history = history,
        excludeMediaId = unwatchedA.id,
        random = Random(0),
      )
    assertNotNull(pick1)
    assertEquals("Past Lives", pick1!!.title)
    assertEquals(unwatchedB.documentUri, pick1.documentUri)

    // When all local movies are watched, returns null
    val allWatchedHistory =
      listOf(watched, unwatchedA, unwatchedB).map {
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(it),
          documentUri = it.documentUri,
          title = it.title,
          watched = true,
        )
      }
    assertNull(
      FrameVideoWidgetSelector.selectSurpriseMeMovie(
        availableMedia = listOf(watched, unwatchedA, unwatchedB, missing, ep),
        history = allWatchedHistory,
      ),
    )
    assertTrue(FrameVideoWidgetSelector.formatRemainingTime(1_800_000L, 5_400_000L).contains("1h"))
  }

  @Test
  fun nextEpisodeSubtitleDoesNotDuplicateEpisodeCodeAndSizingHelpersAdaptCleanly() {
    val ep1 = episode(50L, 200, "Severance", season = 2, episode = 4, epTitle = "Woe's Hollow")
    val history =
      listOf(
        WatchProgressEntity(
          mediaKey = SmartLibraryManager.mediaKeyFor(ep1),
          documentUri = ep1.documentUri,
          seriesTmdbId = 200,
          mediaKind = LocalMediaKind.EPISODE.name,
          title = "Severance",
          seasonNumber = 2,
          episodeNumber = 4,
          positionMs = 600_000L,
          durationMs = 3_000_000L,
          watched = false,
          lastWatchedAt = 9_000L,
        ),
      )
    val picked = FrameVideoWidgetSelector.selectNextEpisode(history, listOf(ep1), emptyMap())
    assertNotNull(picked)
    assertEquals("S02 · E04", picked!!.remainingText)
    assertEquals("Woe's Hollow", picked.subtitle)

    // Responsive sizing thresholds
    assertTrue(FrameWidgetSizing.isContinueWatchingCompact(heightDp = 76))
    assertTrue(FrameWidgetSizing.isContinueWatchingCompact(heightDp = 110))
    assertTrue(!FrameWidgetSizing.isContinueWatchingCompact(heightDp = 150))
    assertTrue(!FrameWidgetSizing.showContinueWatchingResumeLabel(widthDp = 200))
    assertTrue(FrameWidgetSizing.showContinueWatchingResumeLabel(widthDp = 260))
    assertEquals(2, FrameWidgetSizing.collectionSlotCount(widthDp = 210))
    assertEquals(3, FrameWidgetSizing.collectionSlotCount(widthDp = 280))
    assertTrue(FrameWidgetSizing.preferLandscapeArtwork(widthDp = 280, heightDp = 150))
    assertTrue(!FrameWidgetSizing.preferLandscapeArtwork(widthDp = 150, heightDp = 150))
    assertTrue(!FrameWidgetSizing.pillShowsExtraControls(widthDp = 210))
    assertTrue(FrameWidgetSizing.pillShowsExtraControls(widthDp = 280))
  }
}
