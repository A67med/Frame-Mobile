// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import com.a67med.frame.library.LocalDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongTagsTest {
  @Test
  fun placeholdersAreNoTags() {
    listOf(null, "", "  ", "<unknown>", "Unknown Artist", "unknown album").forEach { assertEquals("", cleanTag(it)) }
    assertEquals("Unknown Pleasures", cleanTag(" Unknown Pleasures\u0000"))
  }

  @Test
  fun numbersAndYearsAreReadFromAnyForm() {
    assertEquals(3, numberTag("3/12"))
    assertEquals(3, numberTag("03 of 12"))
    assertEquals(0, numberTag("A1"))
    assertEquals(0, numberTag("0"))
    assertEquals(2004, yearTag("2004"))
    assertEquals(2004, yearTag("2004-05-01"))
    assertEquals(2004, yearTag("20040501T000000.000Z"))
    assertEquals(0, yearTag("0"))
    assertEquals(0, yearTag("12345"))
  }

  @Test
  fun genreNumbersGetTheirName() {
    assertEquals("Rock", genreTag("17"))
    assertEquals("Rock", genreTag("(17)"))
    assertEquals("Hard Rock", genreTag("(79)Hard Rock"))
    assertEquals("Folk", genreTag("80"))
    assertEquals("Heavy Metal", genreTag("137"))
    assertEquals("Synthpop", genreTag("147"))
    assertEquals("Trip-Hop", genreTag("Trip-Hop; Electronic"))
    assertEquals("", genreTag("999"))
    assertEquals("", genreTag(null))
  }

  @Test
  fun fileNamesOfUntaggedSongsAreTakenApart() {
    assertEquals(FileSongName("Hello", "Adele", 0, 0), songNameOf("Adele - Hello.mp3"))
    assertEquals(FileSongName("Hello", "Adele", 1, 0), songNameOf("01 - Adele - Hello.mp3"))
    assertEquals(FileSongName("Hello", "", 1, 0), songNameOf("01 Hello.mp3"))
    assertEquals(FileSongName("Hello World", "", 12, 0), songNameOf("12. Hello_World.flac"))
    assertEquals(FileSongName("Hello", "", 5, 2), songNameOf("2-05 Hello.mp3"))
    // A number that belongs to the name, and more than two parts, stay as they are.
    assertEquals(FileSongName("99 Luftballons"), songNameOf("99 Luftballons.mp3"))
    assertEquals(FileSongName("A - B - C"), songNameOf("A - B - C.mp3"))
    assertEquals(FileSongName("01"), songNameOf("01.mp3"))
  }

  @Test
  fun tagsWinOverTheFileName() {
    val file = found("Adele - Hello.mp3")
    assertEquals("Hello" to "Adele", songOf(file, title = "", artist = "", track = 0, disc = 0, addedAt = 1).run { title to artist })
    assertEquals("Hello" to "Adele", songOf(file, title = "", artist = "Adele", track = 0, disc = 0, addedAt = 1).run { title to artist })
    assertEquals("Adele - Hello" to "Someone", songOf(file, title = "", artist = "Someone", track = 0, disc = 0, addedAt = 1).run { title to artist })
    // A title without an artist is not completed by a guess.
    assertEquals("Hi" to "", songOf(file, title = "Hi", artist = "", track = 0, disc = 0, addedAt = 1).run { title to artist })
  }

  @Test
  fun coversAreRecognisedByName() {
    assertEquals(0, coverRank("Cover.JPG"))
    assertEquals(1, coverRank("folder.png"))
    assertTrue(coverRank("AlbumArt_{5F}_Large.jpg")!! > coverRank("front.webp")!!)
    assertNull(coverRank("holiday.jpg"))
    assertNull(coverRank("cover.txt"))
  }

  @Test
  fun theFirstLookAtAFolderUsesTheAgeOfTheFiles() {
    val file = found("New.mp3", modified = 500)
    assertEquals(500L, addedAt(file, emptyMap(), MusicIndex.Empty, now = 9_000))
    assertEquals(9_000L, addedAt(file, emptyMap(), MusicIndex(emptyList(), setOf("tree")), now = 9_000))
    val known = mapOf(file.document.uri to testSong("New", addedAt = 700))
    assertEquals(700L, addedAt(file, known, MusicIndex(emptyList(), setOf("tree")), now = 9_000))
  }

  @Test
  fun foldersAreNamedFromTheirAddress() {
    assertEquals("Music", MusicFolders.name(TREE))
    assertEquals("Internal storage", MusicFolders.name("content://com.android.externalstorage.documents/tree/primary%3A"))
    assertEquals("ABCD-1234 / My Songs", MusicFolders.location("content://com.android.externalstorage.documents/tree/ABCD-1234%3AMy%20Songs"))
  }

  private fun found(
    name: String,
    modified: Long = 1,
  ) = FoundSong(LocalDocument("tree/document/$name", name, "", 1_000, modified, "audio/mpeg"), "tree", "Music", "Music", coverUri = null)
}
