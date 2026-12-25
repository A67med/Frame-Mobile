// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.preferences.AiPreferences
import app.gyrolet.mpvrx.preferences.AiProvider
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.AndroidPreferenceStore
import app.gyrolet.mpvrx.repository.ai.AiService
import app.gyrolet.mpvrx.repository.ai.OpenAiClient
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleFileStore
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchRequest
import app.gyrolet.mpvrx.repository.subtitle.SubtitleArchiveExtractor
import com.a67med.frame.core.CairoTime
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.FrameDatabase
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.subtitles.OpenSubtitlesRepository
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ServiceRecoveryTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val name = "service-test-" + System.nanoTime()
  private val store = AndroidPreferenceStore(context, context.getSharedPreferences(name, 0))
  private val prefs = FramePreferences(store)
  private val subs = SubtitlesPreferences(store)

  @After fun cleanUp() { context.deleteSharedPreferences(name) }

  private fun client(reply: (Request) -> Pair<Int, String>) =
    OkHttpClient.Builder().addInterceptor { chain ->
      val request = chain.request()
      val (status, json) = reply(request)
      Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
        .code(status).message("Fixture").body(json.toResponseBody("application/json".toMediaType())).build()
    }.build()

  @Test fun partialDigitalRefreshPreservesTheCompletePageAcrossCairoMidnight() = runBlocking {
    val db = Room.inMemoryDatabaseBuilder(context, FrameDatabase::class.java).build()
    try {
      val today = CairoTime.todayCairo()
      var partial = false
      var empty = false
      val calls = AtomicInteger()
      val http = client { request ->
        calls.incrementAndGet()
        when (request.url.encodedPath) {
          "/3/discover/movie" -> 200 to if (empty) """{"results":[]}""" else
            """{"results":[{"id":1,"title":"One"},{"id":2,"title":"Two"}]}"""
          "/3/movie/1/release_dates", "/3/movie/2/release_dates" ->
            if (partial && request.url.encodedPath.contains("/2/")) 503 to "{}"
            else 200 to """{"results":[{"iso_3166_1":"EG","release_dates":[{"type":4,"release_date":"$today"}]}]}"""
          else -> error("Unexpected endpoint")
        }
      }
      prefs.tmdbApiKey.set("fixture")
      val cache = db.radarCacheDao()
      val radar = RadarRepository(FrameTmdbClient(http, prefs, cache), cache)
      val first = radar.fetchGlobalDigitalReleases(forceRefresh = true).getOrThrow()
      assertEquals(setOf(1, 2), first.items.map { it.tmdbId }.toSet())
      val key = "global_digital:recent:1:$today"
      val complete = requireNotNull(cache.get(key))
      partial = true
      val fallback = radar.fetchGlobalDigitalReleases(forceRefresh = true).getOrThrow()
      assertTrue(fallback.fromCache)
      assertEquals(first.items, fallback.items)
      assertEquals(complete, cache.get(key))
      val dbHandle = db.openHelper.writableDatabase
      dbHandle.execSQL("UPDATE frame_radar_cache SET cacheKey=? WHERE cacheKey=?", arrayOf("global_digital:recent:1:" + today.minusDays(1), key))
      prefs.offlineModeOnly.set(true)
      val before = calls.get()
      assertEquals(first.items, radar.fetchGlobalDigitalReleases().getOrThrow().items)
      assertEquals(before, calls.get())
      assertTrue(radar.fetchGlobalDigitalReleases(page = 2).isFailure)
      prefs.offlineModeOnly.set(false)
      empty = true
      val refreshed = radar.fetchGlobalDigitalReleases(forceRefresh = true).getOrThrow()
      assertFalse(refreshed.fromCache)
      assertTrue(refreshed.items.isEmpty())
    } finally {
      db.close()
    }
  }

  @Test fun movieSeriesAndSeasonDetailsReopenOffline() = runBlocking {
    val db = Room.inMemoryDatabaseBuilder(context, FrameDatabase::class.java).build()
    try {
      val calls = AtomicInteger()
      val http = client { req ->
        calls.incrementAndGet()
        when (req.url.encodedPath) {
          "/3/movie/7" -> 200 to """{"id":7,"title":"Fixture film","poster_path":"/film.jpg"}"""
          "/3/tv/9" -> 200 to """{"id":9,"name":"Fixture series","poster_path":"/series.jpg"}"""
          "/3/tv/9/season/1" -> 200 to """{"id":12,"name":"Season one","season_number":1}"""
          else -> error("Unexpected detail endpoint")
        }
      }
      prefs.tmdbApiKey.set("fixture")
      val tmdb = FrameTmdbClient(http, prefs, db.radarCacheDao())
      val film = tmdb.getMovieDetails(7).getOrThrow()
      val series = tmdb.getTvDetails(9).getOrThrow()
      val season = tmdb.getTvSeason(9, 1).getOrThrow()
      prefs.offlineModeOnly.set(true)
      val reopened = FrameTmdbClient(http, prefs, db.radarCacheDao())
      assertEquals(film, reopened.getMovieDetails(7).getOrThrow())
      assertEquals(series, reopened.getTvDetails(9).getOrThrow())
      assertEquals(season, reopened.getTvSeason(9, 1).getOrThrow())
      assertTrue(reopened.getTvDetails(8).isFailure)
      assertEquals(3, calls.get())
    } finally {
      db.close()
    }
  }

  @Test fun zipAndRarReturnTheSelectedSubtitle() {
    val expected = "1\n00:00:00,000 --> 00:00:01,000\nHello\n".encodeToByteArray()
    val bytes = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(bytes).use { zip ->
      for (name in listOf("Show.S01E01.srt", "Show.S01E02.srt")) {
        zip.putNextEntry(java.util.zip.ZipEntry(name))
        zip.write(if (name.contains("E02")) expected else "Another episode".encodeToByteArray())
        zip.closeEntry()
      }
    }
    val selected = requireNotNull(SubtitleArchiveExtractor.extractBest(bytes.toByteArray(), preferredEpisode = 2))
    assertEquals("Show.S01E02.srt", selected.fileName)
    assertArrayEquals(expected, selected.bytes)
    val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    val rar = testAssets.open("fixture-subtitle.rar").use { it.readBytes() }
    assertArrayEquals(expected, requireNotNull(SubtitleArchiveExtractor.extractBest(rar)).bytes)
  }

  @Test fun rottenTomatoesLinkRequiresAnUnambiguousFilmIdentifier() = runBlocking {
    val db = Room.inMemoryDatabaseBuilder(context, FrameDatabase::class.java).build()
    try {
      var external = "m/fixture"
      val http = client { req ->
        check(req.url.host == "www.wikidata.org")
        val property = requireNotNull(req.url.queryParameter("property"))
        val id = if (property == "P4947") "7" else external
        200 to """{"claims":{"$property":[{"rank":"normal","mainsnak":{"datavalue":{"value":"$id"}}}]}}"""
      }
      val tmdb = FrameTmdbClient(http, prefs, db.radarCacheDao())
      assertNull(tmdb.rottenTomatoesMovie(8, "Q1"))
      assertNull(tmdb.rottenTomatoesMovie(7, "unresolved"))
      assertEquals("https://www.rottentomatoes.com/m/fixture", tmdb.rottenTomatoesMovie(7, "Q1"))
      external = "tv/fixture"
      assertNull(tmdb.rottenTomatoesMovie(7, "Q2"))
      prefs.offlineModeOnly.set(true)
      assertEquals("https://www.rottentomatoes.com/m/fixture", tmdb.rottenTomatoesMovie(7, "Q1"))
    } finally {
      db.close()
    }
  }

  @Test fun concurrentRejectedTokensShareOneLoginAndApiKeyOnlySearchOmitsAuthorization() = runBlocking {
    val logins = AtomicInteger()
    val successes = AtomicInteger()
    val anonymous = AtomicInteger()
    val http = client { req ->
      check(req.url.host == "api.opensubtitles.com")
      check(req.header("Api-Key") == "fixture")
      if (req.url.encodedPath.endsWith("/login")) {
        logins.incrementAndGet()
        200 to """{"token":"refreshed"}"""
      } else {
        when (req.header("Authorization")) {
          "Bearer expired" -> 401 to "{}"
          "Bearer refreshed" -> { successes.incrementAndGet(); 200 to """{"data":[]}""" }
          null -> { anonymous.incrementAndGet(); 200 to """{"data":[]}""" }
          else -> error("Unexpected token")
        }
      }
    }
    prefs.openSubtitlesApiKey.set("fixture")
    prefs.enableOpenSubtitlesV3Fallback.set(false)
    prefs.openSubtitlesUsername.set("test")
    prefs.openSubtitlesPassword.set("test")
    prefs.openSubtitlesToken.set("expired")
    val repo = OpenSubtitlesRepository(http, prefs, subs, OnlineSubtitleFileStore(context, subs))
    // Without a name there is only one search, by the id.
    val query = OnlineSubtitleSearchRequest("", imdbId = "tt1234567")
    coroutineScope { List(4) { async { repo.search(query).getOrThrow() } }.awaitAll() }
    assertEquals(1, logins.get())
    assertEquals(4, successes.get())
    prefs.openSubtitlesToken.delete()
    prefs.openSubtitlesUsername.delete()
    prefs.openSubtitlesPassword.delete()
    repo.search(query).getOrThrow()
    assertEquals(1, anonymous.get())
    assertEquals(1, logins.get())
  }

  @Test fun aiSubtitleTranslationUsesConfiguredClientAndRetainsCueTiming() = runBlocking {
    val input = "1\n00:00:01,000 --> 00:00:03,000\nHello"
    val calls = AtomicInteger()
    val json = Json { ignoreUnknownKeys = true }
    val translated = OpenAiClient(client { req ->
      check(req.url.toString() == "https://api.openai.com/v1/chat/completions")
      check(req.header("Authorization") == "Bearer fixture")
      val requestText = okio.Buffer().apply { requireNotNull(req.body).writeTo(this) }.readUtf8()
      check(requestText.contains("TARGET LANGUAGE: Arabic") && requestText.contains("[1] Hello"))
      check(!requestText.contains("00:00:01")) { "Times stay in the file" }
      calls.incrementAndGet()
      200 to """{"choices":[{"message":{"role":"assistant","content":${json.encodeToString("<think>[1] Hmm</think>[1] مرحبا")}}}]}"""
    }, json)
    val unused = OpenAiClient(client { error("Unselected provider") }, json)
    val ai = AiPreferences(store)
    ai.provider.set(AiProvider.OPENAI)
    ai.openaiApiKey.set("fixture")
    ai.selectedModelFor(AiProvider.OPENAI).set("fixture-model")
    val service = AiService(context, ai, unused, unused, translated, unused, unused, unused, unused, json)
    assertEquals(input.replace("Hello", "مرحبا"), service.translateSubtitle(input, "Arabic").getOrThrow())
    assertEquals(1, calls.get())
  }
}
