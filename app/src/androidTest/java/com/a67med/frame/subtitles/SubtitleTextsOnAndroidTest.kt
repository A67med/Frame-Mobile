// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import org.junit.Assert.assertEquals
import org.junit.Test

/** Android reads patterns by stricter rules than the JVM the other tests run on, so every format is read here once as well. */
class SubtitleTextsOnAndroidTest {
  private fun assertReads(
    file: String,
    vararg texts: String,
  ) {
    val found = checkNotNull(SubtitleTexts.of(file)) { "Nothing found in: $file" }
    assertEquals(texts.toList(), found.texts)
    assertEquals(file.replace(texts.first().substringBefore('\n'), "Hola"), found.with(mapOf(0 to texts.first().replace(texts.first().substringBefore('\n'), "Hola"))))
  }

  @Test
  fun everyFormatIsRead() {
    assertReads("1\n00:00:01,000 --> 00:00:02,000\nGood evening.\n\n2\n00:00:03,000 --> 00:00:04,000\n<i>Come in.</i>\n", "Good evening.", "<i>Come in.</i>")
    assertReads("WEBVTT\n\nNOTE by hand\n\n00:01.000 --> 00:02.000 align:start\nGood evening.\nCome in.\n", "Good evening.\nCome in.")
    assertReads("0:00:01.000,0:00:02.000\nGood evening.\n\n0:00:03.000,0:00:04.000\nCome in.\n", "Good evening.", "Come in.")
    assertReads("[Events]\nDialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\\an8}Good evening.\n", "Good evening.")
    assertReads("<tt><body><p begin=\"1s\" end=\"2s\">Good evening.</p></body></tt>", "Good evening.")
    assertReads("{24}{48}Good evening.\n{72}{96}Come in.\n", "Good evening.", "Come in.")
    assertReads("[00:01.00]Good evening.\n[00:03.00]Come in.\n", "Good evening.", "Come in.")
    assertReads("00:00:01:Good evening.\n00:00:03:Come in.\n", "Good evening.", "Come in.")
  }
}
