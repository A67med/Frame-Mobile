// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TranslationLanguagesTest {
  @Test
  fun `chosen languages come before preferred ones and the language of the phone`() {
    assertEquals(
      listOf("French", "Arabic", "German", "English"),
      TranslationLanguages.suggestions(chosen = "fr", preferred = "ara, fr", phone = Locale.GERMANY),
    )
  }

  @Test
  fun `the language of the phone is enough`() {
    assertEquals(listOf("Arabic", "English"), TranslationLanguages.suggestions("", "", Locale.forLanguageTag("ar-EG")))
    assertEquals(listOf("English"), TranslationLanguages.suggestions("", " , ", Locale.US))
  }

  @Test
  fun `both kinds of Chinese can be found`() {
    assertEquals(listOf("Chinese (Simplified)", "Chinese (Traditional)"), TranslationLanguages.find("chin"))
    assertEquals("zh", TranslationLanguages.codeOf("Chinese (Traditional)"))
    assertEquals("Chinese (Traditional)", TranslationLanguages.suggestions("zh-TW", "", Locale.US).first())
  }

  @Test
  fun `every name has a code and appears once`() {
    assertEquals(TranslationLanguages.all.distinct(), TranslationLanguages.all)
    assertTrue(TranslationLanguages.all.all { TranslationLanguages.codeOf(it) != null })
    assertNull(TranslationLanguages.codeOf("Klingon"))
  }
}
