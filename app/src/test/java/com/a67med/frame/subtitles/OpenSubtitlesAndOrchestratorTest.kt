package com.a67med.frame.subtitles

import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchMode
import android.net.Uri
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleOrchestrator
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleProvider
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchRequest
import app.gyrolet.mpvrx.repository.subtitle.SubtitleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSubtitlesAndOrchestratorTest {
  @Test
  fun selectedModeDispatchesOnlyItsProvidersAndPreservesEpisodeIdentity() = kotlinx.coroutines.runBlocking {
    val calls = java.util.concurrent.ConcurrentLinkedQueue<Pair<SubtitleProvider, OnlineSubtitleSearchRequest>>()
    fun recording(id: SubtitleProvider) = object : OnlineSubtitleProvider {
      override val provider = id
      override suspend fun search(request: OnlineSubtitleSearchRequest): Result<List<OnlineSubtitle>> {
        calls.add(id to request)
        return Result.success(emptyList())
      }
      override suspend fun download(subtitle: OnlineSubtitle, mediaTitle: String): Result<Uri> = error("Unexpected download")
    }
    val wyzie = SubtitleProvider.WYZIE
    val hub = SubtitleProvider.MPVRX_SUBTITLE_HUB
    val opensubs = SubtitleProvider.OPENSUBTITLES
    val providers = OnlineSubtitleOrchestrator(recording(wyzie), recording(hub), recording(opensubs))
    val request = OnlineSubtitleSearchRequest("Fixture", imdbId = "tt1234567", season = 2, episode = 4,
      movieHash = "0123456789abcdef")
    for ((mode, expected) in mapOf(
      OnlineSubtitleSearchMode.WYZIE to setOf(wyzie),
      OnlineSubtitleSearchMode.SUBHUB to setOf(hub),
      OnlineSubtitleSearchMode.OPENSUBTITLES to setOf(opensubs),
      OnlineSubtitleSearchMode.HYBRID to setOf(wyzie, hub, opensubs),
    )) {
      calls.clear()
      providers.search(request, mode).getOrThrow()
      assertEquals(expected.map { it to request }.toSet(), calls.toSet())
      assertEquals(expected.size, calls.size)
    }
  }

  @Test
  fun computesDeterministic16CharHexMovieHash() {
    val zeroHead = ByteArray(65_536)
    val zeroTail = ByteArray(65_536)
    val hash = OpenSubtitlesHash.computeFromChunks(1_048_576L, zeroHead, zeroTail)
    assertEquals("0000000000100000", hash)
    assertEquals(16, hash.length)
  }

  @Test
  fun normalizesIsoLanguageCodesIncludingArabic() {
    assertEquals("ar", OpenSubtitlesRepository.normalizeIso6391("ara"))
    assertEquals("ar", OpenSubtitlesRepository.normalizeIso6391("ar-EG"))
    assertEquals("en", OpenSubtitlesRepository.normalizeIso6391("eng"))
    assertEquals("Arabic", OpenSubtitlesRepository.displayLanguageName("ar"))
  }

  @Test
  fun orchestratorDeduplicatesAndRanksHashMatchFirst() {
    val dummyProvider =
      object : OnlineSubtitleProvider {
        override val provider: SubtitleProvider = SubtitleProvider.WYZIE

        override suspend fun search(request: OnlineSubtitleSearchRequest) = Result.success(emptyList<OnlineSubtitle>())

        override suspend fun download(
          subtitle: OnlineSubtitle,
          mediaTitle: String,
        ): Result<Uri> = Result.failure(UnsupportedOperationException())
      }
    val orchestrator = OnlineSubtitleOrchestrator(dummyProvider, dummyProvider, dummyProvider)
    val dupUrl = "https://subs.example.com/movie-ar.srt"
    val list =
      listOf(
        OnlineSubtitle(
          provider = SubtitleProvider.WYZIE,
          url = dupUrl,
          displayName = "Movie Arabic",
          displayLanguage = "Arabic",
          language = "ar",
          downloadCount = 100,
        ),
        OnlineSubtitle(
          provider = SubtitleProvider.MPVRX_SUBTITLE_HUB,
          url = dupUrl,
          displayName = "Movie Arabic",
          displayLanguage = "Arabic",
          language = "ar",
          downloadCount = 50,
        ),
        OnlineSubtitle(
          provider = SubtitleProvider.OPENSUBTITLES,
          url = "opensubtitles://file/1234",
          displayName = "Movie Arabic HashMatch",
          displayLanguage = "Arabic",
          language = "ar",
          downloadCount = 20,
          isHashMatch = true,
        ),
      )

    val normalized = orchestrator.normalize(list)
    assertEquals(2, normalized.size)
    assertTrue(normalized.first().isHashMatch)
    assertEquals(SubtitleProvider.OPENSUBTITLES, normalized.first().provider)
  }

  @Test
  fun orchestratorKeepsDistinctOpenSubtitlesV1FilesSharingReleaseName() {
    val dummyProvider =
      object : OnlineSubtitleProvider {
        override val provider: SubtitleProvider = SubtitleProvider.OPENSUBTITLES

        override suspend fun search(request: OnlineSubtitleSearchRequest) = Result.success(emptyList<OnlineSubtitle>())

        override suspend fun download(
          subtitle: OnlineSubtitle,
          mediaTitle: String,
        ): Result<Uri> = Result.failure(UnsupportedOperationException())
      }
    val orchestrator = OnlineSubtitleOrchestrator(dummyProvider, dummyProvider, dummyProvider)
    val items =
      listOf(
        OnlineSubtitle(
          provider = SubtitleProvider.OPENSUBTITLES,
          url = "opensubtitles://file/1001",
          displayName = "Movie.2025.1080p",
          displayLanguage = "English",
          release = "Movie.2025.1080p",
          language = "en",
          format = "srt",
          isHearingImpaired = false,
        ),
        OnlineSubtitle(
          provider = SubtitleProvider.OPENSUBTITLES,
          url = "opensubtitles://file/1002",
          displayName = "Movie.2025.1080p",
          displayLanguage = "English",
          release = "Movie.2025.1080p",
          language = "en",
          format = "srt",
          isHearingImpaired = true,
        ),
      )
    val normalized = orchestrator.normalize(items)
    assertEquals(2, normalized.size)
  }
}
