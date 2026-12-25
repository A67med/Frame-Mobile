// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.CinemaCollectionEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.NOW
import com.a67med.frame.library.buildCollections
import com.a67med.frame.library.buildContinueWatching
import com.a67med.frame.library.played
import com.a67med.frame.library.testEpisode
import com.a67med.frame.library.testMovie
import com.a67med.frame.library.testSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedTest {
  private fun film(
    id: Long,
    rating: Double = 7.0,
    genre: String = "Drama",
  ) = testMovie(id).copy(voteAverage = rating, popularity = 20.0, genresCsv = genre, posterPath = "/p$id.jpg", backdropPath = "/b$id.jpg", overview = "About $id")

  private fun home(
    media: List<LibraryMediaEntity>,
    vararg history: WatchProgressEntity,
    collections: List<CinemaCollectionEntity> = emptyList(),
    suggestedBefore: List<Long> = emptyList(),
    nextWatchSeed: Long = 1,
    surpriseSeed: Long = 0,
  ): HomeModel {
    val library = LibrarySnapshot(media, listOf(testSeries()), history.toList())
    return buildHome(
      library,
      buildContinueWatching(library, now = NOW),
      buildCollections(collections, emptyList(), library),
      suggestedBefore,
      nextWatchSeed,
      surpriseSeed,
      NOW,
    )
  }

  @Test
  fun anEmptyLibraryLeavesOnlyQuickAccess() {
    val home = home(emptyList())
    assertTrue(home.hero.isEmpty())
    assertEquals(listOf(HomeSectionId.QUICK_ACCESS), HomeSectionId.entries.filter(home::has))
  }

  @Test
  fun theHeroOpensWithWhatWasPlayedLastAndTheRowBelowDoesNotRepeatIt() {
    val films = (1L..12L).map { film(it) }
    val home = home(films, played(films[0], NOW - 5), played(films[1], NOW - 9))
    assertEquals("Continue · 1h 20m left", home.hero.first().reason)
    assertEquals(1L, home.hero.first().media?.id)
    assertEquals(listOf(2L), home.continueWatching.map { it.media?.id })
    // Nothing started is suggested, and no title stands in two places.
    val shown = home.hero.mapNotNull { it.media?.id } + home.continueWatching.mapNotNull { it.media?.id } + home.nextWatch.map { it.id }
    assertEquals(shown.distinct(), shown)
  }

  @Test
  fun suggestionsOfTheLastVisitsStepBack() {
    val films = listOf(film(1, 9.0), film(2, 8.8), film(3, 8.6), film(4, 8.4), film(5, 8.2), film(6, 8.0), film(7, 7.8), film(8, 7.6), film(9, 7.4), film(10, 7.2))
    val before = home(films).hero.map { it.media!!.id }
    val after = home(films, suggestedBefore = before).hero.map { it.media!!.id }
    assertEquals(5, before.size)
    assertTrue(after.first() !in before)
  }

  @Test
  fun theNextFilmOfASeriesInProgressIsSuggested() {
    val one = film(1).copy(collectionTmdbId = 9, releaseDate = "2001-01-01")
    val two = film(2).copy(collectionTmdbId = 9, releaseDate = "2002-01-01")
    val home = home(listOf(one, two), played(one, NOW - 5, watched = true), collections = listOf(CinemaCollectionEntity(id = 1, tmdbCollectionId = 9, name = "The Rings")))
    assertEquals("Next in The Rings", home.hero.first().reason)
    assertEquals(2L, home.hero.first().media?.id)
    assertEquals(listOf("The Rings"), home.collections.map { it.name })
  }

  @Test
  fun aFranchiseWithOneLocalFilmIsNoCollectionOnHome() {
    val only = film(1).copy(collectionTmdbId = 9)
    assertFalse(home(listOf(only), collections = listOf(CinemaCollectionEntity(id = 1, tmdbCollectionId = 9, name = "Alone"))).has(HomeSectionId.COLLECTIONS))
  }

  @Test
  fun unidentifiedClipsAreSuggestedOnlyWhenThereIsNothingElse() {
    val clips = (20L..39L).map { testMovie(it, "Clip $it", tmdbId = null) }
    val films = (1L..3L).map { film(it) }
    val mixed = home(films + clips)
    val suggested = mixed.hero.mapNotNull { it.media } + mixed.nextWatch + listOfNotNull(mixed.surprise)
    assertTrue(suggested.isNotEmpty() && suggested.all { it.tmdbId != null })
    // Without a TMDB key nothing is identified. Home is as full as ever then, and names nothing twice.
    val plain = home(clips)
    assertEquals(9, plain.nextWatch.size)
    assertTrue(plain.hero.isNotEmpty() && plain.nextWatch.none { next -> plain.hero.any { it.media?.id == next.id } })
  }

  @Test
  fun nextWatchVariesWithTheSeedAndSpreadsOverGenres() {
    val pool = (1L..40L).map { film(it, rating = 6.0 + it % 4, genre = if (it <= 30) "Action" else listOf("Drama", "Comedy", "Horror")[(it % 3).toInt()]) }
    val a = pickNextWatch(pool, 1)
    assertEquals(9, a.size)
    assertEquals(a, pickNextWatch(pool, 1))
    assertNotEquals(a, pickNextWatch(pool, 2))
    assertTrue(a.count { it.genresCsv == "Action" } <= 3)
    // With one genre only, the list still fills up.
    assertEquals(9, pickNextWatch(pool.take(30), 1).size)
  }

  @Test
  fun surpriseMovesThroughAllChoicesAndNeverRepeatsAtOnce() {
    val films = (1L..30L).map { film(it) }
    val choices = home(films).surpriseChoices
    val picks = (0L until choices).map { home(films, surpriseSeed = it).surprise!!.id }
    assertEquals(choices, picks.distinct().size)
    assertNull(home(emptyList()).surprise)
  }

  @Test
  fun episodesAddedTogetherAreOneAddition() {
    val old = testEpisode(1, 1, 1, addedAt = NOW - 90L * DAY_MS)
    val batch = (2..4).map { testEpisode(it.toLong(), 1, it, addedAt = NOW - it * 1000L) }
    val additions = home(listOf(old) + batch + film(9)).recentlyAdded
    assertEquals(listOf("The Show", "Movie 9"), additions.map { it.title })
    assertEquals("3 new episodes", additions.first().subtitle)
  }

  @Test
  fun recentlyWatchedListsFinishedTitlesOnceAndLeavesOutShowsStillWatched() {
    val movie = film(1)
    val episodes = (1..3).map { testEpisode(10L + it, 1, it) }
    val history = listOf(played(movie, NOW - 9, watched = true), played(movie, NOW - 20, watched = true).copy(mediaKey = "uri:old"))
    assertEquals(listOf("Movie 1"), home(listOf(movie), *history.toTypedArray()).recentlyWatched.map { it.title })
    val watching = home(listOf(movie) + episodes, *(history + played(episodes[0], NOW - 5, watched = true)).toTypedArray())
    assertEquals(listOf("Movie 1"), watching.recentlyWatched.map { it.title })
    val done = home(listOf(movie) + episodes, *(history + episodes.map { played(it, NOW - 5, watched = true) }).toTypedArray())
    assertEquals(listOf("The Show", "Movie 1"), done.recentlyWatched.map { it.title })
    assertEquals(HomeStats(movies = 1, shows = 1, episodes = 3, watchedMovies = 1, watchedEpisodes = 3), done.stats)
  }

  @Test
  fun theLayoutKeepsTheUsersOrderAndPlacesNewSectionsWhereTheyBelong() {
    val stored = "SURPRISE_ME,CONTINUE_WATCHING,RECENTLY_ADDED,REMOVED_SECTION"
    val order = HomeLayout.decode(stored)
    assertEquals(HomeSectionId.entries.toSet(), order.toSet())
    assertEquals(HomeSectionId.entries.size, order.size)
    assertTrue(order.indexOf(HomeSectionId.SURPRISE_ME) < order.indexOf(HomeSectionId.CONTINUE_WATCHING))
    assertEquals(order.indexOf(HomeSectionId.RECENTLY_ADDED) + 1, order.indexOf(HomeSectionId.COLLECTIONS))
    assertEquals(order, HomeLayout.decode(HomeLayout.encode(order)))
    assertEquals(HomeLayout.defaultOrder, HomeLayout.decode(""))
    assertEquals(setOf(HomeSectionId.GENRES), HomeLayout.decodeHidden(setOf("GENRES", "GONE")))
  }

  @Test
  fun heroMemoryKeepsTheNewestSuggestionsFirst() {
    var stored = ""
    for (id in 1L..20L) stored = HeroMemory.add(stored, listOf(id))
    assertEquals((20L downTo 5L).toList(), HeroMemory.decode(stored))
    assertEquals(listOf(7L), HeroMemory.decode("7,x,7"))
  }
}
