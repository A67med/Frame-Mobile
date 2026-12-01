package com.a67med.frame.discovery

import com.a67med.frame.core.TmdbCountryReleaseDates
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.TmdbReleaseDateEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RadarAggregatorTest {
  @Test
  fun globalDigitalReleaseAggregatesWorldwideMarketsAndExcludesTheatricalAndPhysical() {
    val movie =
      TmdbMediaSummary(
        id = 101,
        title = "Arrival",
        releaseDate = "2026-10-01",
        voteAverage = 8.1,
        popularity = 95.0,
      )
    val releases =
      listOf(
        // Theatrical (type 3) and Physical (type 5) MUST be ignored
        TmdbCountryReleaseDates(
          countryCode = "US",
          releaseDates =
            listOf(
              TmdbReleaseDateEntry(type = 3, releaseDate = "2026-10-01T00:00:00.000Z"),
              TmdbReleaseDateEntry(type = 4, releaseDate = "2026-11-18T00:00:00.000Z", note = "Apple TV"),
              TmdbReleaseDateEntry(type = 5, releaseDate = "2026-12-10T00:00:00.000Z"),
            ),
        ),
        // Earlier worldwide digital release in GB & JP
        TmdbCountryReleaseDates(
          countryCode = "GB",
          releaseDates = listOf(TmdbReleaseDateEntry(type = 4, releaseDate = "2026-11-15T00:00:00.000Z", note = "Prime Video")),
        ),
        TmdbCountryReleaseDates(
          countryCode = "JP",
          releaseDates = listOf(TmdbReleaseDateEntry(type = 4, releaseDate = "2026-11-22T00:00:00.000Z")),
        ),
      )

    val item =
      RadarAggregator.aggregateGlobalDigitalRelease(
        movie = movie,
        countryReleases = releases,
        fromDate = LocalDate.of(2026, 11, 1),
        toDate = LocalDate.of(2026, 12, 1),
        today = LocalDate.of(2026, 12, 1),
      )

    assertNotNull(item)
    assertEquals("2026-11-15", item!!.releaseDateIso)
    assertEquals(3, item.marketsCount)
    assertEquals(listOf("GB", "JP", "US"), item.marketCodes)
    assertTrue(item.sourceNotes.contains("Prime Video"))
    assertTrue(item.sourceNotes.contains("Apple TV"))
  }

  @Test
  fun theatricalOnlyMovieIsExcludedFromGlobalDigitalReleases() {
    val movie = TmdbMediaSummary(id = 202, title = "Cinema Only")
    val releases =
      listOf(
        TmdbCountryReleaseDates(
          countryCode = "US",
          releaseDates = listOf(TmdbReleaseDateEntry(type = 3, releaseDate = "2026-11-20T00:00:00.000Z")),
        ),
      )
    val item =
      RadarAggregator.aggregateGlobalDigitalRelease(
        movie = movie,
        countryReleases = releases,
        fromDate = LocalDate.of(2026, 11, 1),
        toDate = LocalDate.of(2026, 12, 1),
        today = LocalDate.of(2026, 12, 1),
      )
    assertNull(item)
  }

}
