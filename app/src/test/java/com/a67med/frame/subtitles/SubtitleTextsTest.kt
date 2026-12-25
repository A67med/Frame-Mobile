// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleTextsTest {
  /** Every text in capitals, to see what is replaced and what stays. */
  private fun shout(file: String): String {
    val subtitle = SubtitleTexts.of(file)!!
    return subtitle.with(subtitle.texts.withIndex().associate { (index, text) -> index to text.uppercase() })
  }

  @Test
  fun `srt keeps numbers and times`() {
    val file = "1\n00:00:01,000 --> 00:00:02,500\nHello.\n\n2\n00:00:03,000 --> 00:00:04,000\n<i>How are you?</i>\nFine?\n\n3\n00:01:03,000 --> 00:01:04,000\n12\n"
    assertEquals(listOf("Hello.", "<i>How are you?</i>\nFine?", "12"), SubtitleTexts.of(file)!!.texts)
    assertEquals(
      "1\n00:00:01,000 --> 00:00:02,500\nHELLO.\n\n2\n00:00:03,000 --> 00:00:04,000\n<I>HOW ARE YOU?</I>\nFINE?\n\n3\n00:01:03,000 --> 00:01:04,000\n12\n",
      shout(file),
    )
  }

  @Test
  fun `untidy srt files are understood`() {
    // Windows line ends, no blank line between cues, a blank line inside a cue, and a cue without words.
    val file = "\uFEFF1\r\n00:00:01,000 --> 00:00:02,500\r\nOne\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nTwo\r\n\r\nstill two\r\n\r\n3\r\n00:00:05,000 --> 00:00:06,000\r\n\r\n4\r\n00:00:07,000 --> 00:00:08,000\r\nFour"
    assertEquals(listOf("One", "Two\n\nstill two", "Four"), SubtitleTexts.of(file)!!.texts)
    assertEquals(
      "\uFEFF1\n00:00:01,000 --> 00:00:02,500\nONE\n2\n00:00:03,000 --> 00:00:04,000\nTWO\nSTILL TWO\n\n3\n00:00:05,000 --> 00:00:06,000\n\n4\n00:00:07,000 --> 00:00:08,000\nFOUR",
      shout(file),
    )
  }

  @Test
  fun `webvtt keeps its header, notes and settings`() {
    val file =
      "WEBVTT\nKind: captions\n\nNOTE by someone\n\nSTYLE\n::cue { color: red }\n\nintro\n00:01.000 --> 00:02.000 align:start\nHello\n\n" +
        "00:03.000 --> 00:04.000\n<00:03.100><c>word</c> <c.yellow>by</c>\n\nNOTE another\n"
    assertEquals(listOf("Hello", "word by"), SubtitleTexts.of(file)!!.texts)
    assertEquals(
      "WEBVTT\nKind: captions\n\nNOTE by someone\n\nSTYLE\n::cue { color: red }\n\nintro\n00:01.000 --> 00:02.000 align:start\nHELLO\n\n" +
        "00:03.000 --> 00:04.000\nWORD BY\n\nNOTE another\n",
      shout(file),
    )
  }

  @Test
  fun `sbv files are understood`() {
    assertEquals("0:00:01.000,0:00:02.000\nHELLO\nYOU\n\n0:00:03.000,0:00:04.000\nBYE\n", shout("0:00:01.000,0:00:02.000\nHello\nyou\n\n0:00:03.000,0:00:04.000\nBye\n"))
  }

  @Test
  fun `ass keeps styles, positions and drawings`() {
    val head = "[Script Info]\nTitle: Something\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
    val file =
      head +
        "Comment: 0,0:00:00.00,0:00:01.00,Default,,0,0,0,,a remark\n" +
        "Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\\an8\\fs20}Hello, you\\Nthere\n" +
        "Dialogue: 0,0:00:03.00,0:00:04.00,Sign,,0,0,0,,{\\p1}m 0 0 l 100 0{\\p0}\n" +
        "Dialogue: 0,0:00:05.00,0:00:06.00,Default,,0,0,0,,\n"
    assertEquals(listOf("Hello, you\nthere"), SubtitleTexts.of(file)!!.texts)
    assertEquals(file.replace("Hello, you\\Nthere", "HELLO, YOU\\NTHERE"), shout(file))
  }

  @Test
  fun `xml subtitles stay well formed`() {
    val ttml = "<?xml version=\"1.0\"?>\n<tt><head><styling/></head><body><div>\n<p begin=\"1s\" end=\"2s\">Salt<br/>pepper</p>\n<p begin=\"3s\" end=\"4s\"/>\n<p begin=\"5s\">Tom &amp; Kay</p></div></body></tt>"
    val subtitle = SubtitleTexts.of(ttml)!!
    assertEquals(listOf("Salt\npepper", "Tom &amp; Kay"), subtitle.texts)
    assertEquals(
      ttml.replace("Salt<br/>pepper", "Salz &amp; so<br/>Pfeffer").replace("Tom &amp; Kay", "Tom &amp; Kai"),
      subtitle.with(mapOf(0 to "Salz & so\nPfeffer", 1 to "Tom &amp; Kai")),
    )
    val sami = "<SAMI><BODY>\n<SYNC Start=1000><P Class=ENCC>Hello\n<SYNC Start=2000><P Class=ENCC>Bye\n</BODY></SAMI>"
    assertEquals(listOf("Hello", "Bye"), SubtitleTexts.of(sami)!!.texts.map(String::trim))
    assertEquals("<transcript><text start=\"1\" dur=\"2\">Hallo</text></transcript>", SubtitleTexts.of("<transcript><text start=\"1\" dur=\"2\">Hello</text></transcript>")!!.with(mapOf(0 to "Hallo")))
  }

  @Test
  fun `lyrics and formats with one line per text are understood`() {
    assertEquals("[ar:Someone]\n[00:12.00]FIRST LINE\n[00:14.10][00:40.00]SECOND\n", shout("[ar:Someone]\n[00:12.00]First line\n[00:14.10][00:40.00]Second\n"))
    assertEquals("{100}{200}HELLO|YOU\n{300}{400}BYE", shout("{100}{200}Hello|you\n{300}{400}Bye"))
    assertEquals("[100][200]HELLO|YOU", shout("[100][200]Hello|you"))
    assertEquals("00:01:02:HELLO", shout("00:01:02:Hello"))
  }

  @Test
  fun `files without words are refused`() {
    assertNull(SubtitleTexts.of(""))
    assertNull(SubtitleTexts.of("Just a text file.\nWith two lines."))
    assertNull(SubtitleTexts.of("1\n00:00:01,000 --> 00:00:02,000\n\n"))
  }

  @Test
  fun `texts that were not translated stay`() {
    val file = "1\n00:00:01,000 --> 00:00:02,000\nOne\n\n2\n00:00:03,000 --> 00:00:04,000\nTwo\n"
    assertEquals(file.replace("Two", "Zwei"), SubtitleTexts.of(file)!!.with(mapOf(1 to "Zwei")))
  }
}
