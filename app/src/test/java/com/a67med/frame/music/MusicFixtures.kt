// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

internal const val TREE = "content://com.android.externalstorage.documents/tree/primary%3AMusic"

internal fun testSong(
  title: String,
  artist: String = "",
  album: String = "",
  albumArtist: String = "",
  track: Int = 0,
  disc: Int = 0,
  year: Int = 0,
  genre: String = "",
  folder: String = "Music",
  tree: String = TREE,
  fileName: String = "$title.mp3",
  seconds: Int = 200,
  size: Long = 4_000_000L + title.hashCode().mod(100_000),
  addedAt: Long = 0L,
  isCompilation: Boolean = false,
  hasPicture: Boolean = true,
  artworkUri: String? = null,
): MusicSong {
  val inside = folder.substringAfter('/', "")
  val path = "$tree/document/primary%3AMusic%2F" + (if (inside.isEmpty()) "" else inside.replace("/", "%2F") + "%2F") + fileName.replace(" ", "%20")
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
    isCompilation = isCompilation,
    durationMs = seconds * 1000L,
    size = size,
    addedAt = addedAt,
    mimeType = "audio/mpeg",
    fileName = fileName,
    folderName = folder.substringAfterLast('/'),
    folderPath = folder,
    sourceTreeUri = tree,
    hasPicture = hasPicture,
    artworkUri = artworkUri,
  )
}
