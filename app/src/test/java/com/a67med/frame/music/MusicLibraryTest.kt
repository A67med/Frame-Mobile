// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicLibraryTest {
  private fun albumsOf(vararg songs: MusicSong) = MusicLibrary.of(songs.toList()).albums.map { it.title to it.artist }

  @Test
  fun anAlbumWithGuestsStaysOneAlbum() {
    val library =
      MusicLibrary.of(
        listOf(
          testSong("One", "Santana", "Supernatural", track = 1),
          testSong("Two", "Santana feat. Rob Thomas", "Supernatural", track = 2),
          testSong("Three", "Santana & Eagle-Eye Cherry", "Supernatural", track = 3),
        ),
      )
    assertEquals(listOf("Supernatural" to "Santana"), library.albums.map { it.title to it.artist })
    assertEquals(listOf("One", "Two", "Three"), library.albums.single().songs.map { it.title })
    // The guest is not an artist of their own; the duet is, because “&” can be part of a name.
    assertEquals(listOf("Santana", "Santana & Eagle-Eye Cherry"), library.artists.map { it.name })
  }

  @Test
  fun aFolderWithOneAlbumOfManyArtistsIsACompilation() {
    assertEquals(
      listOf("Summer Hits" to VARIOUS_ARTISTS),
      albumsOf(
        testSong("One", "A", "Summer Hits", track = 1),
        testSong("Two", "B", "Summer Hits", track = 2),
        testSong("Three", "C", "Summer Hits", track = 3),
      ),
    )
  }

  @Test
  fun twoAlbumsWithTheSameTitleStayApart() {
    val sameFolder =
      albumsOf(
        testSong("Queen 1", "Queen", "Greatest Hits", track = 1),
        testSong("Queen 2", "Queen", "Greatest Hits", track = 2),
        testSong("Abba 1", "ABBA", "Greatest Hits", track = 1),
        testSong("Abba 2", "ABBA", "Greatest Hits", track = 2),
      )
    assertEquals(setOf("Greatest Hits" to "Queen", "Greatest Hits" to "ABBA"), sameFolder.toSet())
    val otherFolders =
      albumsOf(testSong("Q", "Queen", "Live", folder = "Music/Queen"), testSong("A", "ABBA", "Live", folder = "Music/ABBA"))
    assertEquals(2, otherFolders.size)
  }

  @Test
  fun theAlbumArtistDecidesAcrossFoldersAndSpellings() {
    val library =
      MusicLibrary.of(
        listOf(
          testSong("One", "Beyoncé", "Lemonade", albumArtist = "Beyoncé", folder = "Music/A"),
          testSong("Two", "Beyonce, Jack White", "lemonade ", albumArtist = "beyonce", folder = "Music/B"),
          testSong("Mix", "Someone", "Now 50", albumArtist = "VA"),
          testSong("Mix 2", "Someone else", "Now 50", isCompilation = true),
        ),
      )
    assertEquals(listOf("Lemonade", "Now 50"), library.albums.map { it.title.trim().replaceFirstChar { c -> c.uppercase() } })
    assertEquals(VARIOUS_ARTISTS, library.albums.last().artist)
    assertEquals(2, library.albums.last().songs.size)
  }

  @Test
  fun discsOfASetAreOneAlbumInOrder() {
    val library =
      MusicLibrary.of(
        listOf(
          testSong("B1", "Pink Floyd", "The Wall (Disc 2)", track = 1, folder = "Music/The Wall/CD 2"),
          testSong("A2", "Pink Floyd", "The Wall (Disc 1)", track = 2, folder = "Music/The Wall/CD 1"),
          testSong("A1", "Pink Floyd", "The Wall (Disc 1)", track = 1, folder = "Music/The Wall/CD 1"),
          testSong("B2", "Pink Floyd", "The Wall", track = 2, disc = 2, folder = "Music/The Wall/CD 2"),
        ),
      )
    val album = library.albums.single()
    assertEquals("The Wall", album.title)
    assertEquals(2, album.discCount)
    assertEquals(listOf("A1", "A2", "B1", "B2"), album.songs.map { it.title })
  }

  @Test
  fun albumsThatAreOnlyCalledDiscKeepTheirName() {
    assertEquals(listOf("Disc 1" to "X"), albumsOf(testSong("One", "X", "Disc 1")))
  }

  @Test
  fun songsWithoutAnAlbumAreInNoAlbum() {
    val library = MusicLibrary.of(listOf(testSong("Loose", "X"), testSong("Nameless")))
    assertTrue(library.albums.isEmpty())
    assertEquals(listOf("X", "Unknown artist"), library.artists.map { it.name })
    assertNull(library.albumOf(library.songs.first()))
  }

  @Test
  fun anArtistListsOwnAlbumsAndAppearances() {
    val library =
      MusicLibrary.of(
        listOf(
          testSong("Own", "Moby", "Play", year = 1999, folder = "Music/Play"),
          testSong("Older", "Moby", "Moby", year = 1992, folder = "Music/Moby"),
          testSong("Hit", "Moby", "Best of 1999", track = 1, folder = "Music/Best"),
          testSong("Other", "Air", "Best of 1999", track = 2, folder = "Music/Best"),
        ),
      )
    val moby = library.artists.first { it.name == "Moby" }
    assertEquals(listOf("Play", "Moby"), moby.albums.map { it.title })
    assertEquals(listOf("Best of 1999"), moby.appearsOn.map { it.title })
    assertEquals(3, moby.songs.size)
  }

  @Test
  fun aFileThatExistsTwiceIsShownOnceAndReported() {
    val original = testSong("Song", "X", folder = "Music/A", size = 5_000L)
    val copy = testSong("Song", "X", folder = "Music/B", size = 5_000L)
    val library = MusicLibrary.of(listOf(original, copy))
    assertEquals(1, library.songs.size)
    assertEquals(2, library.files.size)
    val copies = library.copies.single()
    assertTrue(copies.isSameFile)
    assertEquals(5_000L, copies.spareBytes)
    // Playlists may point at either of them.
    assertEquals(copy.path, library.songAt(copy.path)?.path)
    assertEquals(original.path, library.songAt(original.path)?.path)
  }

  @Test
  fun theSameRecordingInTwoFormatsIsReportedButBothStay() {
    val mp3 = testSong("Song", "X", fileName = "Song.mp3", seconds = 200, size = 5_000L)
    val flac = testSong("Song", "X feat. Y", fileName = "Song.flac", seconds = 201, size = 30_000L)
    val live = testSong("Song", "X", fileName = "Song live.mp3", seconds = 260, size = 6_000L)
    val library = MusicLibrary.of(listOf(mp3, flac, live))
    assertEquals(3, library.songs.size)
    val copies = library.copies.single()
    assertFalse(copies.isSameFile)
    assertEquals(listOf("Song.flac", "Song.mp3"), copies.songs.map { it.fileName })
  }

  @Test
  fun onlyFilesKnownToBeShortAreHidden() {
    val songs = listOf(testSong("Beep", seconds = 5), testSong("Song", seconds = 30), testSong("Unknown length", seconds = 0), testSong("Set", seconds = 7_200))
    assertEquals(listOf("Set", "Song", "Unknown length"), MusicLibrary.of(songs, minimumSeconds = 30).songs.map { it.title })
    assertEquals(4, MusicLibrary.of(songs).songs.size)
  }

  @Test
  fun foldersOfTheSameNameInTwoPlacesStayApart() {
    val sdCard = "content://com.android.externalstorage.documents/tree/ABCD-1234%3AMusic"
    val folders =
      MusicLibrary
        .of(
          listOf(
            testSong("One", folder = "Music/Jazz", seconds = 120),
            testSong("Two", folder = "Music/Jazz", seconds = 240),
            testSong("Three", folder = "Music/Jazz", tree = sdCard, seconds = 180),
          ),
        ).folders
    assertEquals(listOf(360_000L, 180_000L).sorted(), folders.map { it.durationMs }.sorted())
    assertEquals(setOf(1, 2), folders.map { it.songs.size }.toSet())
  }

  @Test
  fun searchIgnoresAccentsAndTheOrderOfWords() {
    val song = testSong("Déjà Vu", "Beyoncé", "B'Day")
    assertTrue(song.matches(searchWords("beyonce deja")))
    assertTrue(song.matches(searchWords("  vu ")))
    assertFalse(song.matches(searchWords("deja jay")))
    // The key is only compared, never shown: a hamza counts as little as an accent does.
    assertEquals("ام كلثوم", searchKey(" أم  كلثوم "))
    assertEquals(searchKey("ام كلثوم"), searchKey("أم كلثوم"))
  }

  @Test
  fun genresAreCountedInAnySpelling() {
    val library =
      MusicLibrary.of(listOf(testSong("1", genre = "Rock"), testSong("2", genre = "rock"), testSong("3", genre = "Rock"), testSong("4", genre = "Jazz"), testSong("5")))
    assertEquals(listOf("Rock" to 3, "Jazz" to 1), library.genres)
  }
}
