// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.SubtitleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SubtitleMatchesTest {
  private fun subtitle(
    release: String,
    language: String = "en",
    downloads: Int = 10,
    isHashMatch: Boolean = false,
    isHearingImpaired: Boolean = false,
    isAi: Boolean = false,
  ) = OnlineSubtitle(
    provider = SubtitleProvider.OPENSUBTITLES,
    id = "$release|$language|$downloads",
    url = "opensubtitles://file/$release",
    release = release,
    displayName = release,
    displayLanguage = language,
    language = language,
    downloadCount = downloads,
    isHashMatch = isHashMatch,
    isHearingImpaired = isHearingImpaired,
    metadata = mapOf(AI_KEY to isAi.toString()),
  )

  private fun SubtitleMatches.names() = all.map { it.subtitle.displayName }

  @Test
  fun `subtitles for the same release come first`() {
    val found =
      listOf(
        subtitle("Dune.2021.1080p.WEB-DL.x264-EVO", downloads = 9000),
        subtitle("Dune.2021.2160p.BluRay.x265-TERMINAL", downloads = 300),
        subtitle("Dune.2021.720p.BluRay.x264-SPARKS", downloads = 20),
        subtitle("Dune 2021", downloads = 5),
        subtitle("Dune.Something.Else", isHashMatch = true, downloads = 1),
      )
    val matches = SubtitleMatches.rank(found, "Dune.2021.1080p.BluRay.x264-SPARKS.mkv")
    assertEquals(
      listOf("Dune.Something.Else", "Dune.2021.720p.BluRay.x264-SPARKS", "Dune.2021.2160p.BluRay.x265-TERMINAL", "Dune.2021.1080p.WEB-DL.x264-EVO", "Dune 2021"),
      matches.names(),
    )
    assertEquals(listOf(SubtitleFit.FILE, SubtitleFit.RELEASE, SubtitleFit.SOURCE, SubtitleFit.UNKNOWN, SubtitleFit.UNKNOWN), matches.all.map { it.fit })
  }

  @Test
  fun `another cut of a movie is never the same release`() {
    val extended = subtitle("Dune.2021.EXTENDED.1080p.BluRay.x264-SPARKS")
    val usual = subtitle("Dune.2021.1080p.BluRay.x264-SPARKS")
    assertEquals(SubtitleFit.UNKNOWN, SubtitleMatches.rank(listOf(extended), "Dune.2021.1080p.BluRay.x264-SPARKS.mkv").all.single().fit)
    assertEquals(SubtitleFit.UNKNOWN, SubtitleMatches.rank(listOf(usual), "Dune.2021.Extended.1080p.BluRay.x264-SPARKS.mkv").all.single().fit)
    assertEquals(SubtitleFit.RELEASE, SubtitleMatches.rank(listOf(extended), "Dune.2021.Extended.1080p.BluRay.x264-SPARKS.mkv").all.single().fit)
  }

  @Test
  fun `release groups are found where they are usually written`() {
    assertEquals("sparks", ReleaseTraits.of("Dune.2021.1080p.BluRay.x264-SPARKS.mkv").group)
    assertEquals("yts", ReleaseTraits.of("Dune (2021) [1080p] [WEBRip] [YTS.MX].mp4").group)
    assertEquals("subsplease", ReleaseTraits.of("[SubsPlease] Frieren - 01 (1080p) [ABCD1234].mkv".replace(" [ABCD1234]", "")).group)
    assertNull(ReleaseTraits.of("Dune.2021.1080p.WEB-DL.mkv").group)
    assertNull(ReleaseTraits.of("Dune.2021.DTS-HD.mkv").group)
    assertNull(ReleaseTraits.of("Dune.mkv").group)
    assertEquals(setOf("Blu-ray"), ReleaseTraits.of("Dune.2021.2160p.REMUX.mkv").sources)
  }

  @Test
  fun `a file without release name still gets the most used subtitles first`() {
    val matches = SubtitleMatches.rank(listOf(subtitle("A", downloads = 3), subtitle("B", downloads = 40), subtitle("C", downloads = 12)), "Dune.mkv")
    assertEquals(listOf("B", "C", "A"), matches.names())
    assertTrue(matches.all.all { it.fit == SubtitleFit.UNKNOWN && it.fit.label == null })
    assertEquals(listOf("B", "C", "A"), SubtitleMatches.rank(matches.all.map { it.subtitle }, fileName = null).names())
  }

  @Test
  fun `the preferred language comes first and machines come last`() {
    val found =
      listOf(
        subtitle("English", downloads = 900),
        subtitle("Arabic by a machine", language = "ara", downloads = 5000, isAi = true),
        subtitle("Arabic", language = "ar", downloads = 4),
        subtitle("French", language = "fre", downloads = 70),
      )
    assertEquals(listOf("Arabic", "Arabic by a machine", "English", "French"), SubtitleMatches.rank(found, null, listOf("ara", "eng")).names())
    assertEquals(listOf("English", "French", "Arabic", "Arabic by a machine"), SubtitleMatches.rank(found, null).names())
  }

  @Test
  fun `languages can be chosen and counted`() {
    val found =
      listOf(
        subtitle("One", language = "en"),
        subtitle("Two", language = "eng", isHearingImpaired = true, downloads = 99),
        subtitle("Three", language = "pt-BR"),
        subtitle("Four", language = "Unknown"),
      )
    val matches = SubtitleMatches.rank(found, null, listOf("en"))
    assertEquals(listOf(SubtitleLanguage("en", 2), SubtitleLanguage("pt", 1)), matches.languages)
    assertEquals(listOf("One", "Two"), matches.shown("en", hidesSoundDescriptions = false).map { it.subtitle.displayName })
    assertEquals(listOf("One"), matches.shown("en", hidesSoundDescriptions = true).map { it.subtitle.displayName })
    assertEquals(4, matches.shown(null, hidesSoundDescriptions = false).size)
    // With nothing else to offer, hiding them would leave an empty list.
    val onlyThose = SubtitleMatches.rank(listOf(found[1]), null)
    assertFalse(onlyThose.canHideSoundDescriptions)
    assertEquals(1, onlyThose.shown(null, hidesSoundDescriptions = true).size)
  }

  @Test
  fun `languages are recognized however they are written`() {
    for (name in listOf("ar", "ara", "ar-EG", "Arabic", " arabic ")) assertEquals(name, "ar", languageCode(name))
    assertEquals("de", languageCode("ger"))
    assertEquals("es", languageCode("Spanish (Latin America)"))
    assertNull(languageCode("Unknown"))
    assertNull(languageCode(null))
    assertEquals("Arabic", languageName("ar", Locale.ENGLISH))
    assertEquals("Français", languageName("fr", Locale.FRENCH))
  }

  @Test
  fun `the same subtitle is listed once`() {
    val one = subtitle("Dune")
    assertEquals(1, SubtitleMatches.rank(listOf(one, one.copy(downloadCount = 11)), null).all.size)
  }

  @Test
  fun `what is said about a subtitle`() {
    fun factsOf(subtitle: OnlineSubtitle) = SubtitleMatches.rank(listOf(subtitle), "Dune.mkv").all.single().facts(Locale.ENGLISH)
    assertEquals(listOf("English", "OpenSubtitles", "10 downloads"), factsOf(subtitle("Dune")))
    assertEquals(listOf("Arabic", "AI translation", "Sound descriptions", "OpenSubtitles", "12k downloads"), factsOf(subtitle("Dune", language = "ara", downloads = 12_345, isHearingImpaired = true, isAi = true)))
    assertEquals(listOf("English", "OpenSubtitles", "1 download"), factsOf(subtitle("Dune", downloads = 1)))
    assertEquals(listOf("English", "OpenSubtitles"), factsOf(subtitle("Dune", downloads = 0)))
    assertEquals("1.2M downloads", factsOf(subtitle("Dune", downloads = 1_234_567)).last())
  }
}
