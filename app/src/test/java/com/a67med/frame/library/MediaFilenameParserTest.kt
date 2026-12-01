package com.a67med.frame.library

import com.a67med.frame.data.LocalMediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFilenameParserTest {
  @Test
  fun parsesStandardMovieReleaseFilename() {
    val result = MediaFilenameParser.parse("Dune.Part.Two.2024.2160p.WEB-DL.DDP5.1.Atmos.DV.H.265.mkv")
    assertEquals(LocalMediaKind.MOVIE, result.mediaKind)
    assertEquals("Dune Part Two", result.title)
    assertEquals(2024, result.year)
  }

  @Test
  fun preservesNumericMovieTitleWithYearInParens() {
    val r1 = MediaFilenameParser.parse("1917 (2019) [1080p BluRay].mkv")
    assertEquals(LocalMediaKind.MOVIE, r1.mediaKind)
    assertEquals("1917", r1.title)
    assertEquals(2019, r1.year)

    val r2 = MediaFilenameParser.parse("2001 A Space Odyssey (1968).mp4")
    assertEquals(LocalMediaKind.MOVIE, r2.mediaKind)
    assertEquals("2001 A Space Odyssey", r2.title)
    assertEquals(1968, r2.year)
  }

  @Test
  fun parsesTvEpisodeSxxExxAndNxNN() {
    val ep1 = MediaFilenameParser.parse("Severance.S02E04.1080p.ATVP.WEB-DL.mkv")
    assertEquals(LocalMediaKind.EPISODE, ep1.mediaKind)
    assertEquals("Severance", ep1.title)
    assertEquals(2, ep1.season)
    assertEquals(4, ep1.episode)

    val ep2 = MediaFilenameParser.parse("Breaking Bad - 3x07 - One Minute.mkv")
    assertEquals(LocalMediaKind.EPISODE, ep2.mediaKind)
    assertEquals("Breaking Bad", ep2.title)
    assertEquals(3, ep2.season)
    assertEquals(7, ep2.episode)
  }

  @Test
  fun infersSeriesTitleAndSeasonFromFolderHierarchy() {
    val ep = MediaFilenameParser.parse("Episode 06 - Fishes.mkv", relativePath = "The Bear/Season 2")
    assertEquals(LocalMediaKind.EPISODE, ep.mediaKind)
    assertEquals("The Bear", ep.title)
    assertEquals(2, ep.season)
    assertEquals(6, ep.episode)
  }

  @Test
  fun recognizesSpecialsAndNumberedFilesInsideSeasonFolders() {
    val special = MediaFilenameParser.parse("02 - Bonus.mkv", "Example Show/Specials")
    assertEquals("Example Show", special.title)
    assertEquals(0, special.season)
    assertEquals(2, special.episode)

    val episode = MediaFilenameParser.parse("11 - Finale.mp4", "Example Show/Season 10")
    assertEquals(10, episode.season)
    assertEquals(11, episode.episode)
  }

  @Test
  fun filtersSupportedVideoExtensions() {
    assertTrue(MediaFilenameParser.isSupportedVideoFile("movie.MKV"))
    assertTrue(MediaFilenameParser.isSupportedVideoFile("clip.mp4"))
    assertFalse(MediaFilenameParser.isSupportedVideoFile("track.mp3"))
    assertFalse(MediaFilenameParser.isSupportedVideoFile("subtitles.srt"))
  }
}
