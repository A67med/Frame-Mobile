// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MusicIndexTest {
  @get:Rule val folder = TemporaryFolder()

  private val songs =
    listOf(
      testSong("أغنية", "أم كلثوم", "ألبوم", albumArtist = "أم كلثوم", track = 3, disc = 2, year = 1964, genre = "Classical", addedAt = 5),
      testSong("Second", "X", "Y", isCompilation = true, hasPicture = false, artworkUri = "content://cover"),
      testSong("Second", "X", "Y", folder = "Music/Deep/Folder"),
    )

  @Test
  fun everythingComesBackAsItWas() {
    val file = File(folder.root, "index.bin")
    MusicIndex(songs, setOf(TREE, "other")).writeTo(file)
    val read = MusicIndex.readFrom(file)
    assertEquals(songs, read.songs)
    assertEquals(setOf(TREE, "other"), read.readFolders)
    assertEquals(listOf("index.bin"), folder.root.list()!!.toList())
  }

  @Test
  fun aDamagedOrOldFileIsReadAsEmpty() {
    val file = File(folder.root, "index.bin")
    assertTrue(MusicIndex.readFrom(file).songs.isEmpty())
    MusicIndex(songs, emptySet()).writeTo(file)
    val bytes = file.readBytes()
    for (length in listOf(3, 10, bytes.size / 2, bytes.size - 1)) {
      file.writeBytes(bytes.copyOf(length))
      assertTrue("$length bytes", MusicIndex.readFrom(file).songs.isEmpty())
    }
    file.writeBytes(ByteArray(64) { 1 })
    assertTrue(MusicIndex.readFrom(file).songs.isEmpty())
  }

  @Test
  fun savingAgainReplacesTheFile() {
    val file = File(folder.root, "index.bin")
    MusicIndex(songs, emptySet()).writeTo(file)
    MusicIndex(songs.take(1), emptySet()).writeTo(file)
    assertEquals(1, MusicIndex.readFrom(file).songs.size)
  }
}
