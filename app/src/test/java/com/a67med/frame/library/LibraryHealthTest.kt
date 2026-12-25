// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.data.FolderAccess
import com.a67med.frame.data.LibraryFolderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryHealthTest {
  @Test
  fun copiesAndVersionsAreToldApartAndCopiesComeFirst() {
    val hd = testMovie(1, "Heat", tmdbId = 949, fileName = "Heat.1080p.mkv", size = 9_000)
    val uhd = testMovie(2, "Heat", tmdbId = 949, fileName = "Heat.2160p.mkv", size = 20_000)
    val copyA = testMovie(3, "Ran", tmdbId = 11645, size = 5_000)
    val copyB = testMovie(4, "Ran", tmdbId = 11645, size = 5_000)
    val groups = findDuplicates(LibrarySnapshot(listOf(hd, uhd, copyA, copyB, testMovie(5))))
    assertEquals(listOf("Ran", "Heat"), groups.map { it.title })
    assertEquals(listOf(true, false), groups.map { it.isCopy })
    assertEquals(listOf(5_000L, 9_000L), groups.map { it.spareBytes })
    // The first file is the one Frame plays.
    assertEquals(2L, groups.last().files.first().id)
  }

  @Test
  fun unidentifiedFilesNeedTheSameSizeAndNameToCountAsCopies() {
    val original = testMovie(1, "Trip", tmdbId = null, fileName = "Trip 2019.mp4", size = 700)
    val copy = testMovie(2, "Trip", tmdbId = null, fileName = "trip.2019 (1).mp4", size = 700)
    val sameSize = testMovie(3, "Party", tmdbId = null, fileName = "Party.mp4", size = 700)
    val sameName = testMovie(4, "Trip", tmdbId = null, fileName = "Trip 2019.mp4", size = 900)
    val unknownSize = testMovie(5, "Trip", tmdbId = null, fileName = "Trip 2019.mp4", size = 0)
    val group = findDuplicates(LibrarySnapshot(listOf(original, copy, sameSize, sameName, unknownSize))).single()
    assertEquals(setOf(1L, 2L), group.files.map { it.id }.toSet())
    assertTrue(group.isCopy)
  }

  @Test
  fun episodesAreNamedWithTheirShow() {
    val library = LibrarySnapshot(listOf(testEpisode(1, 2, 5), testEpisode(2, 2, 5, fileName = "Show.S02E05.720p.mkv")), listOf(testSeries()))
    assertEquals("The Show · S2 E5", findDuplicates(library).single().title)
  }

  @Test
  fun aFileThatReturnedUnderAnotherEntryIsNotMissing() {
    val gone = testMovie(1).copy(available = false)
    val back = testMovie(2).copy(documentUri = gone.documentUri)
    val lost = testMovie(3).copy(available = false)
    assertEquals(listOf(lost), reallyMissing(listOf(gone, lost), listOf(back)) { it.documentUri })
  }

  @Test
  fun foldersWithoutAccessAreReportedApartFromMissingFiles() {
    val readable = LibraryFolderEntity(1, "tree:1", "Movies")
    val revoked = LibraryFolderEntity(2, "tree:2", "Shows", isAvailable = false, accessState = FolderAccess.PERMISSION_LOST.name)
    val health = LibraryHealth(folders = listOf(readable, revoked))
    assertEquals(listOf(revoked), health.foldersToReconnect)
    assertEquals(FolderAccess.PERMISSION_LOST, revoked.access)
    // Folders stored by earlier versions know only whether they could be read.
    assertEquals(FolderAccess.UNREACHABLE, FolderAccess.fromStored("", isAvailable = false))
    assertEquals(FolderAccess.AVAILABLE, FolderAccess.fromStored("PERMISSION_LOST", isAvailable = true))
    assertFalse(health.duplicates.isNotEmpty())
  }

  @Test
  fun filesWithoutAMatchAreUnidentified() {
    val clip = testMovie(1, "VID 20240817", tmdbId = null)
    val library = LibrarySnapshot(listOf(clip, testMovie(2), testEpisode(3, 1, 1), testEpisode(4, 1, 1, series = null)), listOf(testSeries()))
    assertEquals(listOf(clip.id), library.unidentifiedMovies.map { it.id })
  }
}
