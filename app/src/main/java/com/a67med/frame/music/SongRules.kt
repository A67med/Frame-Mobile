/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import androidx.compose.runtime.Immutable
import com.a67med.frame.core.searchKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class SongLength(
  val label: String,
  val seconds: IntRange,
) {
  SHORT("Under 3 min", 1..179),
  MEDIUM("3 to 6 min", 180..359),
  LONG("6 to 20 min", 360..1199),
  VERY_LONG("Over 20 min", 1200..Int.MAX_VALUE),
}

@Serializable
enum class SongAdded(
  val label: String,
  /** The rule by itself, where nothing else says that it is about the day of adding. */
  val phrase: String,
  val days: Int,
  val isWithin: Boolean = true,
) {
  WEEK("Last 7 days", "Added in the last 7 days", 7),
  MONTH("Last 30 days", "Added in the last 30 days", 30),
  YEAR("Last 12 months", "Added in the last 12 months", 365),
  EARLIER("Over 30 days ago", "Added over 30 days ago", 30, isWithin = false),
}

@Serializable
enum class SongPlayed(
  val label: String,
  val phrase: String,
) {
  RECENTLY("Last 30 days", "Played in the last 30 days"),
  NOT_RECENTLY("Not in 30 days", "Not played in 30 days"),
}

/** One rule in use, and the rules without it. */
class ActiveSongRule(
  val key: String,
  val label: String,
  val removed: SongRules,
)

/**
 * Which songs belong to a list. Filters of the Songs page and smart playlists are both made of this.
 * Different kinds narrow each other down; several values of one kind widen it. A song that does not
 * say what a rule asks for is left out, because Frame cannot tell.
 */
@Immutable
@Serializable
data class SongRules(
  val artists: Set<String> = emptySet(),
  val albums: Set<String> = emptySet(),
  val genres: Set<String> = emptySet(),
  /** Paths as the Folders page shows them. What lies further down in a folder counts too. */
  val folders: Set<String> = emptySet(),
  val formats: Set<String> = emptySet(),
  val yearFrom: Int? = null,
  val yearTo: Int? = null,
  val lengths: Set<SongLength> = emptySet(),
  val added: SongAdded? = null,
  val played: SongPlayed? = null,
  val favoritesOnly: Boolean = false,
) {
  val isEmpty: Boolean get() = this == None

  fun active(): List<ActiveSongRule> =
    buildList {
      if (favoritesOnly) add(ActiveSongRule("favorites", "Favorites", copy(favoritesOnly = false)))
      artists.sorted().forEach { add(ActiveSongRule("artist:$it", it, copy(artists = artists - it))) }
      albums.sorted().forEach { add(ActiveSongRule("album:$it", it, copy(albums = albums - it))) }
      genres.sorted().forEach { add(ActiveSongRule("genre:$it", it, copy(genres = genres - it))) }
      yearsLabel()?.let { add(ActiveSongRule("years", it, copy(yearFrom = null, yearTo = null))) }
      lengths.sorted().forEach { add(ActiveSongRule("length:$it", it.label, copy(lengths = lengths - it))) }
      added?.let { add(ActiveSongRule("added", it.phrase, copy(added = null))) }
      played?.let { add(ActiveSongRule("played", it.phrase, copy(played = null))) }
      formats.sorted().forEach { add(ActiveSongRule("format:$it", it, copy(formats = formats - it))) }
      folders.sorted().forEach { add(ActiveSongRule("folder:$it", it.substringAfterLast('/'), copy(folders = folders - it))) }
    }

  private fun yearsLabel(): String? =
    when {
      yearFrom == null && yearTo == null -> null
      yearFrom == yearTo -> "$yearFrom"
      yearFrom == null -> "Until $yearTo"
      yearTo == null -> "From $yearFrom"
      yearFrom % 10 == 0 && yearTo == yearFrom + 9 -> "${yearFrom}s"
      else -> "$yearFrom–$yearTo"
    }

  /** The rules in one line: “Jazz, 1990s, Under 3 min”. */
  fun summary(): String = active().joinToString { it.label }.ifEmpty { "All songs" }

  fun encode(): String = if (isEmpty) "" else rulesJson.encodeToString(this)

  companion object {
    val None = SongRules()

    fun decode(stored: String): SongRules =
      if (stored.isBlank()) None else runCatching { rulesJson.decodeFromString<SongRules>(stored) }.getOrDefault(None)
  }
}

internal val rulesJson = Json { ignoreUnknownKeys = true }

/** What rules ask about a song that its file does not say. */
@Immutable
data class SongHistory(
  /** The addresses of the favorites. */
  val favorites: Set<String> = emptySet(),
  /** When a song was last played, by address. */
  val playedAt: Map<String, Long> = emptyMap(),
) {
  companion object {
    val Empty = SongHistory()
  }
}

/** Prepares the rules once, so that a library of thousands of songs is checked quickly. */
fun SongRules.filter(
  history: SongHistory,
  now: Long,
): (MusicSong) -> Boolean {
  if (isEmpty) return { true }
  val artistKeys = artists.mapTo(hashSetOf(), ::searchKey)
  val albumKeys = albums.mapTo(hashSetOf(), ::searchKey)
  val genreKeys = genres.mapTo(hashSetOf(), ::searchKey)
  val from = yearFrom ?: 1
  val to = yearTo ?: Int.MAX_VALUE
  val hasYears = yearFrom != null || yearTo != null
  val addedLimit = added?.let { now - it.days * DAY } ?: 0L
  val playedSince = now - RECENT_DAYS * DAY
  return { song ->
    (artistKeys.isEmpty() || searchKey(song.mainArtist) in artistKeys || searchKey(song.albumArtist) in artistKeys) &&
      (albumKeys.isEmpty() || searchKey(albumTitleOf(song)) in albumKeys) &&
      (genreKeys.isEmpty() || searchKey(song.genre) in genreKeys) &&
      (folders.isEmpty() || folders.any { song.folderPath == it || song.folderPath.startsWith("$it/") }) &&
      (formats.isEmpty() || song.format in formats) &&
      (!hasYears || song.year in from..to) &&
      (lengths.isEmpty() || lengths.any { (song.durationMs / 1000L).toInt() in it.seconds }) &&
      (added == null || (song.addedAt >= addedLimit) == added.isWithin) &&
      (played == null || ((history.playedAt[song.path] ?: 0L) >= playedSince) == (played == SongPlayed.RECENTLY)) &&
      (!favoritesOnly || song.path in history.favorites)
  }
}

private const val DAY = 86_400_000L
private const val RECENT_DAYS = 30

/** What the library offers for each rule, most frequent first. */
@Immutable
class SongRuleChoices(
  val artists: List<Pair<String, Int>>,
  val albums: List<Pair<String, Int>>,
  val genres: List<Pair<String, Int>>,
  val folders: List<Pair<String, Int>>,
  val formats: List<Pair<String, Int>>,
  val years: IntRange?,
  val lengths: List<SongLength>,
) {
  companion object {
    fun of(library: MusicLibrary): SongRuleChoices {
      val years = library.songs.mapNotNull { song -> song.year.takeIf { it > 0 } }
      val byFormat = library.songs.groupingBy { it.format }.eachCount().filterKeys { it.isNotEmpty() }
      val seconds = library.songs.map { (it.durationMs / 1000L).toInt() }
      return SongRuleChoices(
        artists = library.artists.filter { it.id.isNotEmpty() }.map { it.name to it.songs.size }.mostFirst(),
        albums = library.albums.map { it.title to it.songs.size }.mostFirst(),
        genres = library.genres,
        folders = library.folders.map { it.path to it.songs.size }.sortedBy { it.first.lowercase() },
        formats = byFormat.toList().mostFirst().takeIf { it.size > 1 }.orEmpty(),
        years = if (years.isEmpty() || years.min() == years.max()) null else years.min()..years.max(),
        lengths = SongLength.entries.filter { length -> seconds.any { it in length.seconds } }.takeIf { it.size > 1 }.orEmpty(),
      )
    }

    private fun List<Pair<String, Int>>.mostFirst() = sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() })
  }
}
