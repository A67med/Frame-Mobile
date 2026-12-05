/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import app.gyrolet.mpvrx.domain.lyrics.LyricsProvider
import app.gyrolet.mpvrx.preferences.MusicAppearanceMode
import com.a67med.frame.discovery.RadarPageResult
import com.a67med.frame.ui.FrameDestination
import com.a67med.frame.ui.visibleFrameDestinations
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameMusicAndNavigationTest {
  @Test
  fun defaultNavigationOrderMatchesSpec() {
    val visible = visibleFrameDestinations(showMusic = true, showRadar = true)
    assertEquals(
      listOf(
        FrameDestination.HOME,
        FrameDestination.MUSIC,
        FrameDestination.LIBRARY,
        FrameDestination.RADAR,
        FrameDestination.SETTINGS,
      ),
      visible,
    )
  }

  @Test
  fun hidingMusicAndRadarUpdatesNavigationIndependently() {
    assertEquals(
      listOf(FrameDestination.HOME, FrameDestination.LIBRARY, FrameDestination.RADAR, FrameDestination.SETTINGS),
      visibleFrameDestinations(showMusic = false, showRadar = true),
    )
    assertEquals(
      listOf(FrameDestination.HOME, FrameDestination.MUSIC, FrameDestination.LIBRARY, FrameDestination.SETTINGS),
      visibleFrameDestinations(showMusic = true, showRadar = false),
    )
    assertEquals(
      listOf(FrameDestination.HOME, FrameDestination.LIBRARY, FrameDestination.SETTINGS),
      visibleFrameDestinations(showMusic = false, showRadar = false),
    )
  }

  @Test
  fun lyricsProvidersContainOnlyAuditedLiveKeylessSources() {
    val names = LyricsProvider.entries.map { it.name }.toSet()
    assertEquals(
      setOf("LRC_RED", "BINI_LYRICS", "LYRICS_PLUS", "UNISON", "KUGOU", "LRCLIB"),
      names,
    )
    val retired =
      setOf(
        "YOUTUBE_MUSIC",
        "YOUTUBE_TRANSCRIPT",
        "SIMP_MUSIC",
        "MUSIXMATCH",
        "BETTER_LYRICS",
        "BETTER_LYRICS_PORTATO",
        "MEGALOBIZ",
        "GENIUS",
      )
    assertTrue((names intersect retired).isEmpty())
  }

  @Test
  fun radarPageResultUpgradeDeserializesV030PayloadWithoutStaleFlag() {
    val legacyJson = """{"items":[],"page":1,"totalPages":3,"fromCache":true}"""
    val parsed = Json { ignoreUnknownKeys = true }.decodeFromString<RadarPageResult>(legacyJson)
    assertTrue(parsed.fromCache)
    assertFalse(parsed.isStaleFallback)
    assertEquals(3, parsed.totalPages)
  }

  @Test
  fun musicAppearanceModesIncludeFollowFrameLightAndDark() {
    assertEquals(
      listOf(MusicAppearanceMode.FollowFrame, MusicAppearanceMode.Light, MusicAppearanceMode.Dark),
      MusicAppearanceMode.entries,
    )
  }
}
