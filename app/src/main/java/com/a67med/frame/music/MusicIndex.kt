/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Every music file Frame has read, so that the library is there at once when the app opens and an
 * unchanged file is never read twice.
 */
internal class MusicIndex(
  val songs: List<MusicSong>,
  /** Folders that were read to the end before. What appears in them from then on is new. */
  val readFolders: Set<String>,
) {
  fun writeTo(file: File) {
    val part = File(file.path + ".part")
    DataOutputStream(part.outputStream().buffered()).use { output ->
      output.writeInt(VERSION)
      val texts = TextWriter(output)
      output.writeInt(readFolders.size)
      readFolders.forEach(texts::write)
      output.writeInt(songs.size)
      for (song in songs) {
        texts.write(song.path)
        texts.write(song.title)
        texts.write(song.artist)
        texts.write(song.album)
        texts.write(song.albumArtist)
        texts.write(song.genre)
        texts.write(song.mimeType)
        texts.write(song.fileName)
        texts.write(song.folderName)
        texts.write(song.folderPath)
        texts.write(song.sourceTreeUri)
        texts.write(song.artworkUri.orEmpty())
        output.writeInt(song.track)
        output.writeInt(song.disc)
        output.writeInt(song.year)
        output.writeByte((if (song.isCompilation) COMPILATION else 0) or (if (song.hasPicture) PICTURE else 0))
        output.writeLong(song.durationMs)
        output.writeLong(song.size)
        output.writeLong(song.addedAt)
        output.writeLong(song.modifiedAt)
      }
    }
    Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
  }

  /** Writes a text once and refers to it afterwards: most songs share their artist, album and folder with others. */
  private class TextWriter(
    private val output: DataOutputStream,
  ) {
    private val written = HashMap<String, Int>()

    fun write(text: String) {
      val place = written[text]
      if (place != null) {
        output.writeInt(place)
      } else {
        written[text] = written.size
        output.writeInt(NEW_TEXT)
        output.writeUTF(text.take(LONGEST_TEXT))
      }
    }
  }

  private class TextReader(
    private val input: DataInputStream,
  ) {
    private val read = ArrayList<String>()

    fun read(): String {
      val place = input.readInt()
      if (place != NEW_TEXT) return read.getOrNull(place) ?: throw IOException("Damaged music index")
      return input.readUTF().also(read::add)
    }
  }

  companion object {
    private const val VERSION = 2
    private const val NEW_TEXT = -1
    private const val LONGEST_TEXT = 8_000
    private const val COMPILATION = 1
    private const val PICTURE = 2

    val Empty = MusicIndex(emptyList(), emptySet())

    /** Empty when there is none or it cannot be used, in which case the files are read again. */
    fun readFrom(file: File): MusicIndex =
      try {
        DataInputStream(file.inputStream().buffered()).use { input ->
          if (input.readInt() != VERSION) return Empty
          val texts = TextReader(input)
          val folders = buildSet { repeat(input.readInt()) { add(texts.read()) } }
          val songs = List(input.readInt().also { if (it !in 0..1_000_000) throw IOException("Damaged music index") }) { readSong(input, texts) }
          MusicIndex(songs, folders)
        }
      } catch (_: IOException) {
        Empty
      }

    private fun readSong(
      input: DataInputStream,
      texts: TextReader,
    ): MusicSong {
      val path = texts.read()
      val title = texts.read()
      val artist = texts.read()
      val album = texts.read()
      val albumArtist = texts.read()
      val genre = texts.read()
      val mimeType = texts.read()
      val fileName = texts.read()
      val folderName = texts.read()
      val folderPath = texts.read()
      val sourceTreeUri = texts.read()
      val artworkUri = texts.read().ifEmpty { null }
      val track = input.readInt()
      val disc = input.readInt()
      val year = input.readInt()
      val flags = input.readByte().toInt()
      return MusicSong(
        id = stableMusicId(path),
        title = title,
        path = path,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        genre = genre,
        track = track,
        disc = disc,
        year = year,
        isCompilation = flags and COMPILATION != 0,
        durationMs = input.readLong(),
        size = input.readLong(),
        addedAt = input.readLong(),
        modifiedAt = input.readLong(),
        mimeType = mimeType,
        fileName = fileName,
        folderName = folderName,
        folderPath = folderPath,
        sourceTreeUri = sourceTreeUri,
        hasPicture = flags and PICTURE != 0,
        artworkUri = artworkUri,
      )
    }
  }
}
