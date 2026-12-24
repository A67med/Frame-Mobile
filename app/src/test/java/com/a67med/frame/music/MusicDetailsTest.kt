// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicDetailsTest {
  @Test
  fun anAlbumIsAskedAboutOnce() {
    val complete = testSong("Full", "X", "Complete", year = 2000)
    val album = (1..12).map { testSong("Song $it", "X", "Album", track = it) }
    val loose = listOf(testSong("Loose 1", "X", year = 2000), testSong("Loose 2"))
    val missing = MissingDetails.of(album + loose + complete, withArtwork = true)
    assertEquals(3, missing.size)
    assertEquals(listOf(1, 1, 12), missing.map { it.songs.size }.sorted())
    // The question does not depend on the order in which the files are listed.
    assertEquals(missing.maxBy { it.songs.size }.about, MissingDetails.of(album.reversed(), true).single().about)
  }

  @Test
  fun artworkOnlyCountsWhenItIsWanted() {
    val bare = testSong("Song", "X", "Album", year = 2000, hasPicture = false)
    assertEquals(1, MissingDetails.of(listOf(bare), withArtwork = true).size)
    assertTrue(MissingDetails.of(listOf(bare), withArtwork = false).isEmpty())
    assertTrue(MissingDetails.of(listOf(bare.copy(artworkUri = "content://folder.jpg")), withArtwork = true).isEmpty())
  }

  @Test
  fun whatTheFileSaysIsNeverReplaced() {
    val album = listOf(testSong("One", "X", "Album", year = 1990), testSong("Two", "X", "Album", hasPicture = false))
    val found = MusicBrainzEnrichment(artist = "Other", album = "Album", releaseDate = "2005-01-01")
    val (one, two) = MissingDetails.of(album, true).single().completed(found, "file://cover")
    assertEquals(1990, one.year)
    assertNull(one.artworkUri)
    assertEquals("X", two.artist)
    assertEquals(2005, two.year)
    assertEquals("file://cover", two.artworkUri)
  }

  @Test
  fun anotherAlbumDoesNotLendItsCover() {
    val song = testSong("One", "X", "Album", hasPicture = false)
    val found = MusicBrainzEnrichment(album = "Greatest Hits", releaseDate = "2005")
    assertEquals(listOf(song), MissingDetails.of(listOf(song), true).single().completed(found, "file://cover"))
  }

  @Test
  fun aLooseSongIsCompleted() {
    val song = testSong("One", hasPicture = false)
    val found = MusicBrainzEnrichment(artist = "X", album = "Album", releaseDate = "2005", trackNumber = 4, discNumber = 1)
    val completed = MissingDetails.of(listOf(song), true).single().completed(found, null).single()
    assertEquals(listOf("X", "Album", 2005, 4), completed.run { listOf(artist, album, year, track) })
  }

  @Test
  fun movedSongsAreFoundOnlyWhenThereIsNoDoubt() {
    val moved = testSong("Song", folder = "Music/New")
    val twin = listOf(testSong("Intro", folder = "Music/A"), testSong("Intro", folder = "Music/B"))
    val finder = SongFinder(twin + moved)
    // The same file through another chosen folder.
    val otherTree = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FNew/document/primary%3AMusic%2FNew%2FSong.mp3"
    assertEquals(moved.path, finder.newPathOf(otherTree, "Song"))
    assertEquals(moved.path, finder.newPathOf(testSong("Song", folder = "Music/Old").path, "Song"))
    assertEquals(moved.path, finder.newPathOf("/storage/emulated/0/Music/Renamed.mp3", "Song"))
    assertNull(finder.newPathOf(moved.path, "Song"))
    assertNull(finder.newPathOf(testSong("Intro", folder = "Music/C").path, "Intro"))
    assertNull(finder.newPathOf("/storage/emulated/0/Music/Gone.mp3", "Gone"))
  }
}
