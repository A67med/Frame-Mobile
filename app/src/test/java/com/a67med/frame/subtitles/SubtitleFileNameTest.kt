// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFileNameTest {
  private fun of(name: String) = SubtitleFileName.of(name)

  @Test
  fun `the language is told in many ways`() {
    assertEquals("en", of("Dune.2021.en.srt").language)
    assertEquals("en", of("Dune.2021.eng.srt").language)
    assertEquals("ar", of("Dune (2021) Arabic.srt").language)
    assertEquals("en", of("2_English.srt").language)
    assertEquals("pt", of("Dune.pt-BR.ass").language)
    assertEquals("fr", of("Dune_fr.vtt").language)
    assertEquals("es", of("Spanish.srt").language)
    assertEquals("zh", of("Dune.Chinese_(Simplified).srt").language)
    assertEquals("hi", of("Dune.hi.srt").language)
  }

  @Test
  fun `what comes after the language is not a language`() {
    val name = of("Dune.2021.1080p.WEB-DL.en.sdh.srt")
    assertEquals("en", name.language)
    assertTrue(name.describesSounds)
    assertEquals("Dune.2021.1080p.WEB-DL", name.title)
    assertTrue(of("Dune.en.hi.srt").describesSounds)
    assertEquals("en", of("Dune.en.hi.srt").language)
    assertTrue(of("Dune.en.forced.srt").isForced)
  }

  @Test
  fun `translations made by Frame`() {
    val name = of("Dune.2021.en.Arabic.AI.srt")
    assertTrue(name.isTranslation)
    assertEquals("ar", name.language)
    assertEquals("Dune.2021.en", name.title)
    assertEquals("zh", of("Dune.Chinese_(Traditional).AI.ass").language)
  }

  @Test
  fun `words of a title are not taken for a language`() {
    assertNull(of("What Is It.srt").language)
    assertNull(of("Dune.2021.1080p.BluRay.x264-SPARKS.srt").language)
    assertEquals("Dune.2021.1080p.BluRay.x264-SPARKS", of("Dune.2021.1080p.BluRay.x264-SPARKS.srt").title)
    assertNull(of("").language)
  }
}
