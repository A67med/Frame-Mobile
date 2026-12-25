/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import androidx.compose.runtime.Immutable
import com.a67med.frame.core.searchKey
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class SmartOrder(
  val label: String,
) {
  NEWEST("Newest first"),
  LAST_PLAYED("Last played first"),
  ARTIST("By artist and album"),
  TITLE("By title"),
  MIXED("Mixed, new every day"),
}

/** A playlist that fills itself from the library by rules, and changes with it. */
@Immutable
@Serializable
data class SmartPlaylist(
  val id: String,
  val name: String,
  val rules: SongRules = SongRules.None,
  val order: SmartOrder = SmartOrder.ARTIST,
  /** 0 for no limit. */
  val limit: Int = 0,
) {
  /** Made by Frame, so it can be played but not changed. */
  val isBuiltIn: Boolean get() = id.startsWith(BUILT_IN)

  fun songs(
    library: MusicLibrary,
    history: SongHistory,
    now: Long,
  ): List<MusicSong> {
    val fitting = library.songs.filter(rules.filter(history, now))
    val ordered =
      when (order) {
        SmartOrder.NEWEST -> fitting.sortedByDescending { it.addedAt }
        SmartOrder.LAST_PLAYED -> fitting.sortedByDescending { history.playedAt[it.path] ?: 0L }
        SmartOrder.ARTIST ->
          fitting.sortedWith(
            compareBy<MusicSong>({ it.artist.isBlank() }, { searchKey(it.mainArtist) }, { it.year }, { searchKey(it.album) }).then(albumOrder),
          )
        SmartOrder.TITLE -> fitting
        SmartOrder.MIXED -> {
          val seed = (now / DAY) * 31 + id.hashCode()
          fitting.sortedBy { mixed(it.id xor seed) }
        }
      }
    return if (limit > 0) ordered.take(limit) else ordered
  }

  companion object {
    const val BUILT_IN = "frame:"
    private const val DAY = 86_400_000L

    private fun mixed(value: Long): Long {
      val first = (value xor (value ushr 30)) * -4658895280553007687L
      val second = (first xor (first ushr 27)) * -7723592293110705685L
      return second xor (second ushr 31)
    }
  }
}

object SmartPlaylists {
  private const val FEWEST_IN_MIX = 8
  private const val MOST_MIXES = 8

  fun decode(stored: String): List<SmartPlaylist> =
    if (stored.isBlank()) emptyList() else runCatching { rulesJson.decodeFromString<List<SmartPlaylist>>(stored) }.getOrDefault(emptyList())

  fun encode(playlists: List<SmartPlaylist>): String = if (playlists.isEmpty()) "" else rulesJson.encodeToString(playlists)

  /** The playlists Frame makes from any library that is large enough: new, played, forgotten, and mixes by genre and decade. */
  fun builtIn(library: MusicLibrary): List<SmartPlaylist> {
    if (library.songs.size < FEWEST_IN_MIX) return emptyList()
    val general =
      listOf(
        SmartPlaylist("${SmartPlaylist.BUILT_IN}added", "Recently added", order = SmartOrder.NEWEST, limit = 100),
        SmartPlaylist("${SmartPlaylist.BUILT_IN}played", "Recently played", SongRules(played = SongPlayed.RECENTLY), SmartOrder.LAST_PLAYED, 100),
        SmartPlaylist("${SmartPlaylist.BUILT_IN}rediscover", "Rediscover", SongRules(added = SongAdded.EARLIER, played = SongPlayed.NOT_RECENTLY), SmartOrder.MIXED, 50),
      )
    val genres =
      library.genres.filter { it.second in FEWEST_IN_MIX until library.songs.size }.map { (genre, count) ->
        count to SmartPlaylist("${SmartPlaylist.BUILT_IN}genre:${searchKey(genre)}", "$genre mix", SongRules(genres = setOf(genre)), SmartOrder.MIXED, 100)
      }
    val decades =
      library.songs
        .filter { it.year >= 1900 }
        .groupingBy { it.year / 10 * 10 }
        .eachCount()
        .filterValues { it in FEWEST_IN_MIX until library.songs.size }
        .map { (decade, count) ->
          count to SmartPlaylist("${SmartPlaylist.BUILT_IN}decade:$decade", "${decade}s mix", SongRules(yearFrom = decade, yearTo = decade + 9), SmartOrder.MIXED, 100)
        }
    // Genres say more than decades, so they fill the places first.
    val mixes = genres.sortedByDescending { it.first }.take(MOST_MIXES - minOf(decades.size, MOST_MIXES / 3)) + decades.sortedByDescending { it.first }
    return general + mixes.take(MOST_MIXES).map { it.second }
  }

  /** Finds one of the user's or of Frame's own playlists. */
  fun find(
    id: String,
    own: List<SmartPlaylist>,
    library: MusicLibrary,
  ): SmartPlaylist? = own.firstOrNull { it.id == id } ?: builtIn(library).firstOrNull { it.id == id }

  fun suggestedName(rules: SongRules): String =
    rules
      .active()
      .take(2)
      .joinToString(", ") { it.label }
      .replaceFirstChar { it.titlecase(Locale.ROOT) }
      .take(40)
}
