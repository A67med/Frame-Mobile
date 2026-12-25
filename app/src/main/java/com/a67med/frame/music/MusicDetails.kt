/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import com.a67med.frame.core.searchKey
import java.net.URLDecoder
import java.util.Locale

/**
 * Songs whose missing details one lookup can find: the ones of an album, or a single song that names
 * none. What the files say themselves is never replaced.
 */
internal class MissingDetails(
  /** The song to ask about. The same one every time, so that a remembered answer is found again. */
  val about: MusicSong,
  val songs: List<MusicSong>,
) {
  private val isAlbum = about.album.isNotBlank()

  /** The songs with what was found. An album only takes over what belongs to the same album. */
  fun completed(
    found: MusicBrainzEnrichment,
    artworkUri: String?,
  ): List<MusicSong> {
    if (isAlbum) {
      if (searchKey(found.album.orEmpty()) != searchKey(albumTitleOf(about))) return songs
      return songs.map { it.copy(year = it.year.orIfMissing(found.year), artworkUri = it.artworkOr(artworkUri)) }
    }
    return songs.map { song ->
      song.copy(
        artist = song.artist.ifBlank { found.artist.orEmpty() },
        album = found.album.orEmpty(),
        year = song.year.orIfMissing(found.year),
        track = song.track.orIfMissing(found.trackNumber),
        disc = song.disc.orIfMissing(found.discNumber),
        artworkUri = song.artworkOr(artworkUri),
      )
    }
  }

  companion object {
    fun of(
      songs: List<MusicSong>,
      withArtwork: Boolean,
    ): List<MissingDetails> {
      val groups = songs.groupBy { if (it.album.isBlank()) it.path else "${searchKey(albumTitleOf(it))}|${it.sourceTreeUri}|${it.folderPath}" }
      return groups.values.mapNotNull { group ->
        val isIncomplete = group.any { it.album.isBlank() || it.artist.isBlank() || it.year == 0 || (withArtwork && !it.hasArtwork) }
        if (isIncomplete) MissingDetails(group.minBy { it.path }, group) else null
      }
    }
  }
}

internal val MusicSong.hasArtwork: Boolean get() = hasPicture || artworkUri != null

private fun MusicSong.artworkOr(found: String?): String? = if (hasArtwork) artworkUri else found

private fun Int.orIfMissing(found: Int?): Int = if (this > 0) this else found ?: 0

/**
 * Finds the songs of a playlist again after their files moved or their folder was chosen anew. Only
 * one possible song counts: with two of the same name, neither is taken.
 */
internal class SongFinder(
  songs: List<MusicSong>,
) {
  private val paths = songs.mapTo(hashSetOf()) { it.path }
  private val byDocument = songs.associate { documentOf(it.path) to it.path }
  private val byFileName = songs.groupBy { it.fileName.lowercase(Locale.ROOT) }
  private val byTitle = songs.groupBy { searchKey(it.title) }

  /** The new address, or null when the song is where it was or cannot be told for sure. */
  fun newPathOf(
    path: String,
    name: String,
  ): String? {
    if (path in paths) return null
    byDocument[documentOf(path)]?.let { return it }
    val fileName = decoded(path).substringAfterLast('/').lowercase(Locale.ROOT)
    byFileName[fileName]?.let { return it.singleOrNull()?.path }
    byFileName[name.lowercase(Locale.ROOT)]?.let { return it.singleOrNull()?.path }
    val sameTitle = byTitle[searchKey(name)] ?: byTitle[searchKey(name.substringBeforeLast('.'))]
    return sameTitle?.singleOrNull()?.path
  }

  private fun documentOf(path: String): String = decoded(path.substringAfter("/document/", path))

  private fun decoded(path: String): String = runCatching { URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }.getOrDefault(path)
}
