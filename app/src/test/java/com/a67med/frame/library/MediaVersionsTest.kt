// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaVersionsTest {
  private val hd = testMovie(1, "Heat", tmdbId = 949, fileName = "Heat.1995.1080p.BluRay.x264.mkv", size = 9_000_000_000)
  private val uhd = testMovie(2, "Heat", tmdbId = 949, fileName = "Heat.1995.2160p.WEB-DL.HDR.x265.mkv", size = 20_000_000_000)

  @Test
  fun severalFilesOfOneMovieAreOneTitle() {
    val library = LibrarySnapshot(listOf(hd, uhd, testMovie(3)))
    assertEquals(listOf(2L, 3L), library.movies.map { it.id })
    assertEquals(listOf(2L, 1L), library.versions.of(hd).map { it.id })
    assertEquals(uhd, library.versions.mainOf(hd))
    assertEquals(1, library.versions.titlesWithSeveralFiles.size)
  }

  @Test
  fun theUsersChoiceBeatsTheLastPlayedFileWhichBeatsTheBetterPicture() {
    assertEquals(1L, LibrarySnapshot(listOf(hd, uhd), history = listOf(played(hd, NOW))).movies.single().id)
    val chosen = LibrarySnapshot(listOf(hd, uhd.copy(preferredVersion = true)), history = listOf(played(hd, NOW)))
    assertEquals(2L, chosen.movies.single().id)
  }

  @Test
  fun unidentifiedFilesAreNeverJoinedByName() {
    val library = LibrarySnapshot(listOf(testMovie(1, "Clip", tmdbId = null), testMovie(2, "Clip", tmdbId = null)))
    assertEquals(2, library.movies.size)
    assertTrue(library.versions.titlesWithSeveralFiles.isEmpty())
  }

  @Test
  fun episodesAreJoinedByShowSeasonAndNumber() {
    val library = LibrarySnapshot(listOf(testEpisode(1, 1, 1), testEpisode(2, 1, 1, fileName = "Show.S01E01.2160p.mkv"), testEpisode(3, 1, 2)))
    assertEquals(listOf(2L, 3L), library.shows.getValue("tmdb:7").map { it.id })
    assertEquals("tmdb:7", library.showKeyOf(testEpisode(1, 1, 1)))
  }

  @Test
  fun progressBelongsToTheTitleWhicheverFileWasPlayed() {
    val library = LibrarySnapshot(listOf(hd, uhd), history = listOf(played(hd, NOW)))
    assertTrue(library.isInProgress(uhd))
    assertFalse(library.isWatched(uhd))
    val finishedElsewhere = LibrarySnapshot(listOf(hd, uhd), history = listOf(played(hd, NOW), played(uhd, NOW + 1, watched = true)))
    assertTrue(finishedElsewhere.isWatched(hd))
    val startedAgain = LibrarySnapshot(listOf(hd, uhd), history = listOf(played(hd, NOW + 2), played(uhd, NOW + 1, watched = true)))
    assertTrue(startedAgain.isInProgress(uhd))
  }

  @Test
  fun titleProgressIgnoresAFileOpenedForAMoment() {
    val glance = played(hd, NOW + 5, positionMs = 2_000)
    val watched = played(uhd, NOW, watched = true)
    assertEquals(watched, titleProgress(listOf(glance, watched)))
    assertNull(titleProgress(emptyList()))
  }

  @Test
  fun traitsComeFromWholeWordsInTheFileName() {
    assertEquals(listOf("4K", "HDR", "WEB", "HEVC"), VersionTraits.of(uhd.fileName).labels)
    assertEquals(1080, VersionTraits.of(hd.fileName).lines)
    assertEquals(emptyList<String>(), VersionTraits.of("The Webster Remuxed Story 1995.mkv").labels)
    assertEquals(0, VersionTraits.of("1080 Days.mkv").lines)
  }
}
