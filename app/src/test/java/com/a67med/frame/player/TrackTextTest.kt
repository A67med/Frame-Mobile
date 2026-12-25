// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.player

import app.gyrolet.mpvrx.ui.player.TrackNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TrackTextTest {
  private fun text(track: TrackNode) = trackText(track, Locale.ENGLISH)

  private fun audio(
    title: String? = null,
    lang: String? = null,
    codec: String? = null,
    channels: Long? = null,
  ) = TrackNode(id = 2, type = "audio", title = title, lang = lang, codec = codec, demuxChannelCount = channels)

  private fun subtitle(
    title: String? = null,
    lang: String? = null,
    codec: String? = "subrip",
  ) = TrackNode(id = 3, type = "sub", title = title, lang = lang, codec = codec)

  @Test
  fun `the language is the title`() {
    assertEquals(TrackText("Japanese", listOf("5.1", "Dolby Digital Plus"), "ja"), text(audio(lang = "jpn", codec = "eac3", channels = 6)))
    assertEquals("Portuguese (Brazil)", text(subtitle(lang = "pt-BR")).title)
    assertEquals("pt", text(subtitle(lang = "pt-BR")).language)
  }

  @Test
  fun `a title is only repeated when it says more`() {
    assertEquals(listOf("Stereo", "AAC"), text(audio(title = "English Stereo", lang = "eng", codec = "aac", channels = 2)).facts)
    assertEquals(listOf("Director’s commentary", "AAC"), text(audio(title = "Director’s commentary", lang = "eng", codec = "aac")).facts)
    assertEquals(listOf("SRT"), text(subtitle(title = "English", lang = "eng")).facts)
    assertEquals(listOf("Signs & songs", "ASS"), text(subtitle(title = "Signs & songs", lang = "eng", codec = "ass")).facts)
    assertEquals(listOf("Forced", "SRT"), text(subtitle(title = "Forced", lang = "eng").copy(forced = true)).facts)
    assertEquals(listOf("Sound descriptions", "SRT"), text(subtitle(title = "English SDH", lang = "eng").copy(hearingImpaired = true)).facts)
  }

  @Test
  fun `tracks without a language`() {
    assertEquals("Commentary", text(audio(title = "Commentary", lang = "und")).title)
    assertEquals("Audio 2", text(audio()).title)
    assertEquals("Subtitle 3", text(subtitle(codec = null)).title)
    assertNull(text(audio()).language)
  }

  @Test
  fun `files are known by their names`() {
    val file = subtitle(title = "Dune.2021.WEB-DL.en.sdh.srt").copy(external = true, externalFilename = "fd://12")
    assertEquals(TrackText("English", listOf("Sound descriptions", "Dune.2021.WEB-DL", "SRT"), "en"), text(file))
    val translated = subtitle(title = "Dune.en.Arabic.AI.srt").copy(external = true)
    assertEquals("Arabic", text(translated).title)
    assertEquals("AI translation", text(translated).facts.first())
    val unnamed = subtitle().copy(external = true, externalFilename = "/storage/Subs/2_French%20full.srt")
    assertEquals("2_French full", text(unnamed).title)
    assertEquals("French", text(unnamed.copy(externalFilename = "/storage/Subs/2_French.srt")).title)
  }

  @Test
  fun `pictures of text are told apart`() {
    assertTrue(subtitle(codec = "hdmv_pgs_subtitle").isPictureSubtitle)
    assertEquals(listOf("PGS"), text(subtitle(lang = "en", codec = "hdmv_pgs_subtitle")).facts)
  }

  @Test
  fun `live captions are named after what they are`() {
    val captions = subtitle().copy(external = true, title = "live_captions_12.srt", externalFilename = "/data/cache/live_captions_12.srt")
    assertTrue(captions.isLiveCaptions)
    assertEquals("Live captions", text(captions).title)
  }

  @Test
  fun `preferred languages come first and the rest keeps its order`() {
    val tracks = listOf("eng", "fre", "ara", "ger").mapIndexed { index, language -> subtitle(lang = language).copy(id = index + 1) }
    assertEquals(listOf(3, 1, 2, 4), tracks.byLanguage("ar, en").map { it.id })
    assertEquals(listOf(1, 2, 3, 4), tracks.byLanguage("").map { it.id })
  }
}
