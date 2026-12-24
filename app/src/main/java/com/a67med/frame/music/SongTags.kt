/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import java.util.Locale

private val EMPTY_TAGS = setOf("<unknown>", "unknown", "unknown artist", "unknown album", "unknown title", "unknown genre")

/** Nothing for a tag that only says that nobody filled it in. */
internal fun cleanTag(value: String?): String {
  val text = value?.replace("\u0000", "")?.trim().orEmpty()
  return if (text.lowercase(Locale.ROOT) in EMPTY_TAGS) "" else text
}

/** The first number of “3”, “3/12” or “03 of 12”. */
internal fun numberTag(value: String?): Int = value?.trim()?.takeWhile(Char::isDigit)?.toIntOrNull()?.takeIf { it in 1..9_999 } ?: 0

internal fun yearTag(value: String?): Int = value?.let(YEAR::find)?.value?.toIntOrNull() ?: 0

private val YEAR = Regex("""\b(?:1[89]|20)\d{2}(?=\D|$|\d{4}(?:\D|$))""")
private val GENRE_NUMBER = Regex("""^\(?(\d{1,3})\)?$""")
private val GENRE_NUMBER_AND_NAME = Regex("""^\(\d{1,3}\)\s*(\D.*)$""")

/** Old files store the genre as a number from the ID3 list, sometimes with its name behind it. */
internal fun genreTag(value: String?): String {
  val first = cleanTag(value).split(';', '\u0000').firstOrNull { it.isNotBlank() }?.trim().orEmpty()
  GENRE_NUMBER_AND_NAME.find(first)?.let { return it.groupValues[1].trim() }
  val number = GENRE_NUMBER.find(first)?.groupValues?.get(1)?.toIntOrNull() ?: return first
  return ID3_GENRES.getOrNull(number).orEmpty()
}

/** What a file name says about a file without tags. */
internal data class FileSongName(
  val title: String,
  val artist: String = "",
  val track: Int = 0,
  val disc: Int = 0,
)

// “01 Song” and “12. Song” start with a track number, “99 Luftballons” does not.
private val NUMBER_IN_FRONT = Regex("""^(?:(\d)[-.](\d{2})[\s._-]+|(0\d{1,2})[\s._-]+|(\d{1,3})(?:\s*[.)_]\s*|\s+-\s+))(?=\S)""")

internal fun songNameOf(fileName: String): FileSongName {
  val base = fileName.substringBeforeLast('.').ifBlank { fileName }.trim()
  val number = NUMBER_IN_FRONT.find(base)
  val rest = (if (number == null) base else base.substring(number.range.last + 1)).replace('_', ' ').trim()
  if (rest.isEmpty()) return FileSongName(base)
  val disc = number?.groupValues?.get(1)?.toIntOrNull() ?: 0
  val track = number?.groupValues?.drop(2)?.firstNotNullOfOrNull { it.toIntOrNull() } ?: 0
  val parts = rest.split(" - ").map { it.trim() }
  return if (parts.size == 2 && parts.all { it.isNotEmpty() }) {
    FileSongName(title = parts[1], artist = parts[0], track = track, disc = disc)
  } else {
    FileSongName(title = rest, track = track, disc = disc)
  }
}

private val COVER_NAMES = listOf("cover", "folder", "front", "album", "albumart", "albumartsmall")
private val IMAGE_TYPES = setOf("jpg", "jpeg", "png", "webp")

/** How well an image name says that it is the cover of the music beside it, best first. Null for any other file. */
internal fun coverRank(fileName: String): Int? {
  if (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) !in IMAGE_TYPES) return null
  val name = fileName.substringBeforeLast('.').lowercase(Locale.ROOT).trim()
  val exact = COVER_NAMES.indexOf(name)
  return when {
    exact >= 0 -> exact
    // Windows Media Player writes “AlbumArt_{…}_Large.jpg”.
    name.startsWith("albumart_") && name.endsWith("_large") -> COVER_NAMES.size
    else -> null
  }
}

/** The genre list of ID3v1 with the additions of Winamp, which files refer to by position. */
private val ID3_GENRES: List<String> =
  (
    "Blues|Classic Rock|Country|Dance|Disco|Funk|Grunge|Hip-Hop|Jazz|Metal|New Age|Oldies|Other|Pop|R&B|Rap|Reggae|Rock|Techno|" +
      "Industrial|Alternative|Ska|Death Metal|Pranks|Soundtrack|Euro-Techno|Ambient|Trip-Hop|Vocal|Jazz-Funk|Fusion|Trance|" +
      "Classical|Instrumental|Acid|House|Game|Sound Clip|Gospel|Noise|Alternative Rock|Bass|Soul|Punk|Space|Meditative|" +
      "Instrumental Pop|Instrumental Rock|Ethnic|Gothic|Darkwave|Techno-Industrial|Electronic|Pop-Folk|Eurodance|Dream|" +
      "Southern Rock|Comedy|Cult|Gangsta|Top 40|Christian Rap|Pop/Funk|Jungle|Native American|Cabaret|New Wave|Psychedelic|Rave|" +
      "Showtunes|Trailer|Lo-Fi|Tribal|Acid Punk|Acid Jazz|Polka|Retro|Musical|Rock & Roll|Hard Rock|Folk|Folk-Rock|" +
      "National Folk|Swing|Fast Fusion|Bebop|Latin|Revival|Celtic|Bluegrass|Avantgarde|Gothic Rock|Progressive Rock|" +
      "Psychedelic Rock|Symphonic Rock|Slow Rock|Big Band|Chorus|Easy Listening|Acoustic|Humour|Speech|Chanson|Opera|" +
      "Chamber Music|Sonata|Symphony|Booty Bass|Primus|Porn Groove|Satire|Slow Jam|Club|Tango|Samba|Folklore|Ballad|" +
      "Power Ballad|Rhythmic Soul|Freestyle|Duet|Punk Rock|Drum Solo|A Cappella|Euro-House|Dance Hall|Goa|Drum & Bass|" +
      "Club-House|Hardcore|Terror|Indie|Britpop|Worldbeat|Polsk Punk|Beat|Christian Gangsta Rap|Heavy Metal|Black Metal|" +
      "Crossover|Contemporary Christian|Christian Rock|Merengue|Salsa|Thrash Metal|Anime|J-Pop|Synthpop"
  ).split('|')
