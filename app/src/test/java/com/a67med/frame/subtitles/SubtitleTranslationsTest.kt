// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTranslationsTest {
  private val file = "1\n00:00:01,000 --> 00:00:02,000\nHello\n\n2\n00:00:03,000 --> 00:00:04,500\nBye"

  @Test
  fun `a translation belongs to the subtitle with the same times`() {
    assertTrue(SavedTranslations.isMadeFrom(file, file.replace("Hello", "مرحبا").replace("Bye", "وداعا")))
    assertFalse(SavedTranslations.isMadeFrom(file, file.replace("00:00:03", "00:00:05")))
    assertFalse(SavedTranslations.isMadeFrom(file, file.substringBefore("\n\n")))
  }

  @Test
  fun `the name of a translation says what it is`() {
    val name = SavedTranslations.nameOf("Dune.en.srt", "Chinese (Simplified)")
    assertEquals("Dune.en.Chinese_(Simplified).AI.srt", name)
    assertEquals("zh", SubtitleFileName.of(name).language)
    assertTrue(SubtitleFileName.of(name).isTranslation)
    assertEquals("subtitle.Arabic.AI.srt", SavedTranslations.nameOf("", "Arabic"))
  }

  @Test
  fun `letters of old files are read right`() {
    val arabic = file.replace("Hello", "مرحبا")
    assertEquals(arabic, decodeSubtitle(arabic.toByteArray(), null))
    assertEquals(arabic, decodeSubtitle(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + arabic.toByteArray(), "en"))
    assertEquals(arabic, decodeSubtitle(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + arabic.toByteArray(Charsets.UTF_16LE), null))
    assertEquals(arabic, decodeSubtitle(arabic.toByteArray(charset("windows-1256")), "ar"))
    val french = file.replace("Hello", "Ça va très bien")
    assertEquals(french, decodeSubtitle(french.toByteArray(charset("windows-1252")), "fr"))
    assertEquals(french, decodeSubtitle(french.toByteArray(charset("windows-1252")), null))
  }

  @Test
  fun `how far a translation is`() {
    val running = SubtitleTranslation(run = 1, trackId = 2, language = "Arabic", progress = TranslationProgress(320, 712))
    assertEquals("Translating to Arabic", running.headline)
    assertEquals("44% · 320 of 712 lines", running.detail)
    assertEquals("44% · The AI provider is busy. Trying again.", running.copy(progress = TranslationProgress(320, 712, isWaiting = true)).detail)
    assertEquals("Reading the subtitle", running.copy(progress = TranslationProgress(0, 0)).detail)
  }

  @Test
  fun `what is left of a translation that ended early`() {
    val failed = SubtitleTranslation(run = 1, trackId = 2, language = "Arabic", step = TranslationStep.FAILED, progress = TranslationProgress(50, 100), problem = "There is no internet connection")
    assertEquals("There is no internet connection. 50% is translated and stays on this device.", failed.detail)
    assertEquals("There is no internet connection.", failed.copy(progress = TranslationProgress(0, 100)).detail)
    assertEquals("No line was translated yet.", failed.copy(step = TranslationStep.STOPPED, progress = TranslationProgress(0, 100)).detail)
  }
}
