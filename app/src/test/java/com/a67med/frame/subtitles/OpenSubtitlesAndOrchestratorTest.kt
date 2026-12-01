package com.a67med.frame.subtitles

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
}
