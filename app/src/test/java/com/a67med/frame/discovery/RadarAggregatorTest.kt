package com.a67med.frame.discovery

import com.a67med.frame.core.TmdbCountryReleaseDates
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.TmdbPersonCredit
import com.a67med.frame.core.TmdbReleaseDateEntry
import com.a67med.frame.data.FollowedPersonEntity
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

  @Test
  fun followingFeedDeduplicatesSharedTitleAcrossMultiplePeopleAndSplitsUpcomingVsRecent() {
    val director = FollowedPersonEntity(profileId = 1L, personId = 525, name = "Christopher Nolan", roleFilter = "directing")
    val actor = FollowedPersonEntity(profileId = 1L, personId = 2037, name = "Cillian Murphy", roleFilter = "acting")

    val sharedUpcoming =
      TmdbPersonCredit(
        id = 999,
        mediaType = "movie",
        title = "The Odyssey",
        releaseDate = "2027-07-17",
        job = "Director",
        character = "Lead",
        popularity = 100.0,
      )
    val recentActorFilm =
      TmdbPersonCredit(
        id = 888,
        mediaType = "movie",
        title = "Small Things Like These",
        releaseDate = "2026-06-10",
        character = "Bill Furlong",
        popularity = 40.0,
      )
    val uncreditedCameo =
      TmdbPersonCredit(
        id = 777,
        mediaType = "movie",
        title = "Cameo Clip",
        releaseDate = "2026-09-01",
        character = "Himself (archive footage)",
      )

    val directorCredits = RadarAggregator.filterCreditsForFollow(emptyList(), listOf(sharedUpcoming), "directing")
    val actorCredits = RadarAggregator.filterCreditsForFollow(listOf(sharedUpcoming, recentActorFilm, uncreditedCameo), emptyList(), "acting")

    val feed =
      RadarAggregator.mergeFollowingCredits(
        personCredits = listOf(director to directorCredits, actor to actorCredits),
        today = LocalDate.of(2026, 12, 1),
      )

    // Deduplicated shared upcoming film carries BOTH followed people
    assertEquals(1, feed.upcoming.size)
    assertEquals("The Odyssey", feed.upcoming.first().title)
    assertEquals(2, feed.upcoming.first().followedPeople.size)

    // Recent excludes archive footage cameo and keeps genuine film
    assertEquals(1, feed.recent.size)
    assertEquals("Small Things Like These", feed.recent.first().title)
  }
}
