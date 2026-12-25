// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchRequest
import app.gyrolet.mpvrx.repository.subtitle.SUBDL_GROUP_EPISODE_END_KEY
import app.gyrolet.mpvrx.repository.subtitle.SUBDL_GROUP_EPISODE_START_KEY
import app.gyrolet.mpvrx.repository.subtitle.SubtitleProvider
import app.gyrolet.mpvrx.repository.subtitle.selectedSubdlGroupEpisode
import com.a67med.frame.core.TmdbMediaSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class SubtitleFinderTest {
  private class FakeServices : SubtitleServices {
    override var isOffline = false
    override val preferredLanguages = listOf("en")
    var titles = emptyList<TmdbMediaSummary>()
    var answer: Result<List<OnlineSubtitle>> = Result.success(emptyList())
    var addProblem: Exception? = null
    val searches = mutableListOf<OnlineSubtitleSearchRequest>()
    val added = mutableListOf<OnlineSubtitle>()

    override fun read(text: String): SubtitleQuery {
      val (title, year, season, episode) = Regex("(.*?)(?: ([12]\\d{3}))?(?: S(\\d+) ?E(\\d+))?(?:\\.mkv)?").matchEntire(text)!!.destructured
      return SubtitleQuery(title, year.ifEmpty { null }, season.toIntOrNull(), episode.toIntOrNull())
    }

    override suspend fun titles(
      name: String,
      isShow: Boolean,
    ) = titles

    override suspend fun imdbId(
      tmdbId: Int,
      isShow: Boolean,
    ) = "tt%07d".format(tmdbId)

    override suspend fun search(
      request: OnlineSubtitleSearchRequest,
      onResults: suspend (List<OnlineSubtitle>) -> Unit,
    ): Result<List<OnlineSubtitle>> {
      searches += request
      delay(1_000)
      return answer
    }

    override suspend fun add(
      subtitle: OnlineSubtitle,
      video: SubtitleVideo,
    ) {
      added += subtitle
      delay(1_000)
      addProblem?.let { throw it }
    }
  }

  private val services = FakeServices()

  private fun TestScope.finder() = SubtitleFinder(backgroundScope, services)

  /** Long enough for any search. */
  private fun TestScope.settle() {
    advanceTimeBy(10_000)
    runCurrent()
  }

  private fun subtitle(
    name: String,
    language: String = "en",
    metadata: Map<String, String> = emptyMap(),
  ) = OnlineSubtitle(
    provider = if (metadata.isEmpty()) SubtitleProvider.OPENSUBTITLES else SubtitleProvider.MPVRX_SUBTITLE_HUB,
    id = "$name|$language",
    url = "https://example.com/$name",
    release = name,
    displayName = name,
    displayLanguage = language,
    language = language,
    source = if (metadata.isEmpty()) null else "SubDL.com",
    metadata = metadata,
  )

  private fun movie(
    id: Int,
    title: String,
    year: Int,
  ) = TmdbMediaSummary(id, mediaType = "movie", title = title, releaseDate = "$year-05-01")

  @Test
  fun `results stay while the same video plays`() =
    runTest {
      services.answer = Result.success(listOf(subtitle("Dune")))
      val finder = finder()
      finder.open("Dune", "Dune 2021.mkv", known = null) { "hash" }
      assertTrue(finder.state.value.isSearching)
      settle()
      assertEquals(1, finder.state.value.shown.size)
      assertFalse(finder.state.value.isSearching)

      finder.open("Dune", "Dune 2021.mkv", known = null) { "hash" }
      settle()
      assertEquals(1, services.searches.size)

      finder.open("Heat", "Heat 1995.mkv", known = null) { null }
      assertTrue(finder.state.value.shown.isEmpty())
      settle()
      assertEquals(listOf("Dune", "Heat"), services.searches.map { it.query })
    }

  @Test
  fun `providers are asked by ids and by the file itself`() =
    runTest {
      services.titles = listOf(movie(1, "Dune", 1984), movie(2, "Dune", 2021))
      val finder = finder()
      finder.open("Dune", "Dune 2021.mkv", known = null) { "hash" }
      settle()
      assertEquals(OnlineSubtitleSearchRequest(query = "Dune", tmdbId = 2, imdbId = "tt0000002", year = "2021", movieHash = "hash"), services.searches.single())
    }

  @Test
  fun `someone picks the movie that is meant`() =
    runTest {
      services.titles = listOf(movie(1, "Dune", 1984), movie(2, "Dune", 2021))
      val finder = finder()
      finder.open("Dune", "Dune.mkv", known = null) { null }
      settle()
      assertNull(services.searches.single().tmdbId)
      assertEquals(listOf("1984", "2021"), finder.state.value.suggestions.map { it.year })

      finder.choose(finder.state.value.suggestions.last())
      settle()
      assertEquals(2, services.searches.last().tmdbId)
      assertEquals(2, finder.state.value.suggestions.size)

      finder.search("Heat")
      assertTrue(finder.state.value.suggestions.isEmpty())
    }

  @Test
  fun `several steps through the episodes are one search`() =
    runTest {
      val finder = finder()
      finder.open("Severance S2E1", "Severance S2E1.mkv", SubtitleQuery("Severance", season = 2, episode = 1, tmdbId = 7)) { null }
      settle()
      finder.changeEpisode(2, 2)
      advanceTimeBy(300)
      finder.changeEpisode(2, 3)
      advanceTimeBy(300)
      finder.changeEpisode(2, 4)
      settle()
      assertEquals(listOf(1, 4), services.searches.map { it.episode })
      assertEquals(listOf(7, 7), services.searches.map { it.tmdbId })

      // Another title keeps the place in the show, unless it says something else.
      finder.search("Silo")
      settle()
      assertEquals(2 to 4, services.searches.last().let { it.season to it.episode })
      finder.search("Silo S1E9")
      settle()
      assertEquals(1 to 9, services.searches.last().let { it.season to it.episode })
    }

  @Test
  fun `a search that did not work says why`() =
    runTest {
      val finder = finder()
      services.answer = Result.failure(MissingSubtitleKeyException("OpenSubtitles needs a key."))
      finder.open("Dune", null, known = null) { null }
      settle()
      assertEquals(SubtitleProblem("OpenSubtitles needs a key.", needsKey = true, canRetry = false), finder.state.value.problem)

      services.answer = Result.failure(UnknownHostException("api.example.com"))
      finder.retry()
      assertNull(finder.state.value.problem)
      settle()
      assertEquals(SubtitleProblem("There is no internet connection."), finder.state.value.problem)

      services.isOffline = true
      finder.retry()
      settle()
      assertEquals(2, services.searches.size)
      assertFalse(finder.state.value.problem!!.canRetry)
    }

  @Test
  fun `a subtitle is loaded once and tells how it went`() =
    runTest {
      services.answer = Result.success(listOf(subtitle("Dune"), subtitle("Dune.WEB")))
      val finder = finder()
      finder.open("Dune", null, known = null) { null }
      settle()
      val (first, second) = finder.state.value.shown
      finder.add(first)
      finder.add(first)
      assertEquals(SubtitleAdding.Loading, finder.state.value.adding[first.key])
      settle()
      assertEquals(1, services.added.size)
      assertEquals(SubtitleAdding.Added, finder.state.value.adding[first.key])

      services.addProblem = IOException("The file is empty.")
      finder.add(second)
      settle()
      assertEquals(SubtitleAdding.Failed("The file is empty."), finder.state.value.adding[second.key])

      finder.close()
      assertEquals(SubtitleSearchState(), finder.state.value)
    }

  @Test
  fun `the right episode is taken out of a season pack`() =
    runTest {
      services.answer = Result.success(listOf(subtitle("Severance.S02", metadata = mapOf(SUBDL_GROUP_EPISODE_START_KEY to "1", SUBDL_GROUP_EPISODE_END_KEY to "10"))))
      val finder = finder()
      finder.open("Severance", null, SubtitleQuery("Severance", season = 2, episode = 6, tmdbId = 7)) { null }
      settle()
      finder.add(finder.state.value.shown.single())
      settle()
      assertEquals(6, services.added.single().selectedSubdlGroupEpisode())
    }

  @Test
  fun `a chosen language stays as long as there is something in it`() =
    runTest {
      services.answer = Result.success(listOf(subtitle("Dune"), subtitle("Dune", "ar")))
      val finder = finder()
      finder.open("Dune", null, known = null) { null }
      settle()
      finder.showLanguage("ar")
      assertEquals(listOf("ar"), finder.state.value.shown.map { it.language })
      finder.retry()
      settle()
      assertEquals("ar", finder.state.value.language)

      services.answer = Result.success(listOf(subtitle("Dune")))
      finder.retry()
      settle()
      assertNull(finder.state.value.language)
      assertEquals(1, finder.state.value.shown.size)
    }

  @Test
  fun `the library knows best what is playing`() {
    val read = services::read
    val known = SubtitleQuery("Severance", season = 2, episode = 1, tmdbId = 7)
    assertEquals(known, startingQuery("Severance S2E1", "episode one.mkv", known, read))
    // The player went on to the next file, whose place in the show is read from its name.
    assertEquals(
      SubtitleQuery("Severance", season = 2, episode = 2, tmdbId = 7),
      startingQuery("Severance", "Severance S2E2.mkv", known.copy(season = null, episode = null), read),
    )
    // Something else entirely is playing.
    assertEquals(SubtitleQuery("Heat", year = "1995"), startingQuery("Heat", "Heat 1995.mkv", known, read))
    assertEquals(SubtitleQuery("Heat"), startingQuery("Heat", null, null, read))
  }
}
