/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import androidx.compose.runtime.Immutable
import com.a67med.frame.core.closestFirst
import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.SeriesEntity
import kotlinx.serialization.json.Json

@Immutable
class ShowHit(
  val key: String,
  val title: String,
  /** Carries what is known about the show. */
  val head: LibraryMediaEntity,
  val series: SeriesEntity?,
  val episodes: List<LibraryMediaEntity>,
)

@Immutable
class EpisodeHit(
  val episode: LibraryMediaEntity,
  val show: ShowHit,
)

/** Somebody from the cast of a title in the library. */
@Immutable
class PersonHit(
  val id: Int,
  val name: String,
  val profilePath: String?,
  /** The titles in the library this person is in. */
  val titles: List<String>,
)

/** What the library holds of somebody's work, as far as the stored cast lists tell. */
@Immutable
class LocalCredits(
  val person: LocalCastSummary,
  val movies: List<LibraryMediaEntity>,
  val shows: List<ShowHit>,
)

fun LibrarySnapshot.creditsOf(personId: Int): LocalCredits? {
  var person: LocalCastSummary? = null

  fun isIn(stored: String): Boolean {
    // Reading every list would take long, and nearly all of them are about others.
    if ("\"id\":$personId," !in stored) return false
    val member = decodeCast(stored).firstOrNull { it.id == personId } ?: return false
    person = person ?: member
    return true
  }
  val movies = movies.filter { isIn(it.castJson) }
  val shows = showHits().filter { isIn(it.castJson) }
  return person?.let { LocalCredits(it, movies, shows) }
}

private val castFormat = Json { ignoreUnknownKeys = true }

private fun decodeCast(stored: String): List<LocalCastSummary> =
  if (stored.length < 4) emptyList() else runCatching { castFormat.decodeFromString<List<LocalCastSummary>>(stored) }.getOrDefault(emptyList())

private val ShowHit.castJson: String get() = series?.castJson ?: head.castJson

private fun LibrarySnapshot.showHits(): List<ShowHit> =
  shows.map { (key, episodes) ->
    val series = seriesOf(key)
    val head = episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first()
    ShowHit(key, series?.title?.ifBlank { null } ?: head.title, head, series, episodes)
  }

/** What a search finds in the video library, the closest first. */
@Immutable
class LibraryResults(
  val query: String,
  val movies: List<LibraryMediaEntity> = emptyList(),
  val shows: List<ShowHit> = emptyList(),
  val episodes: List<EpisodeHit> = emptyList(),
  val collections: List<CinemaCollection> = emptyList(),
  val people: List<PersonHit> = emptyList(),
) {
  val isEmpty: Boolean get() = movies.isEmpty() && shows.isEmpty() && episodes.isEmpty() && collections.isEmpty() && people.isEmpty()
}

/**
 * The video library prepared for searching, once for every change of it. Every word of a search has to
 * be found; its order, accents and letter case do not matter. A code such as “s2e5” names an episode.
 */
class LibrarySearchIndex(
  private val library: LibrarySnapshot,
  private val collections: List<CinemaCollection> = emptyList(),
) {
  private val movies = library.movies.map { it to searchKey(it.text()) }
  private val shows =
    library.showHits().map { show ->
      val names = "${show.title} ${show.head.title} ${show.head.parsedTitle}"
      IndexedShow(
        hit = show,
        names = searchKey(names),
        text = searchKey("$names ${show.series?.firstAirDate.orEmpty().take(4)} ${show.series?.genresCsv ?: show.head.genresCsv}"),
        episodes = show.episodes.map { it to searchKey(it.episodeTitle.orEmpty()) },
      )
    }
  private val people by lazy(LazyThreadSafetyMode.PUBLICATION) { cast() }

  private class IndexedShow(
    val hit: ShowHit,
    /** What the show is called. */
    val names: String,
    /** Everything it can be found by. */
    val text: String,
    val episodes: List<Pair<LibraryMediaEntity, String>>,
  )

  fun find(query: String): LibraryResults {
    val code = EpisodeCode.find(query)
    val words = searchWords(code?.rest ?: query)
    if (words.isEmpty() && code == null) return LibraryResults(query)
    if (code != null) return LibraryResults(query, episodes = episodesAt(code, words))
    val text = words.joinToString(" ")

    fun String.hasAll() = words.all { it in this }
    return LibraryResults(
      query = query,
      movies = movies.filter { it.second.hasAll() }.map { it.first }.closestFirst(text) { it.title },
      shows = shows.filter { it.text.hasAll() }.map { it.hit }.closestFirst(text) { it.title },
      episodes =
        shows
          .flatMap { show ->
            // The name of the show may be part of the search, but it is not what makes an episode a result.
            val others = words.filterNot { it in show.names }.ifEmpty { words }
            show.episodes.filter { (_, title) -> title.isNotEmpty() && others.all { it in title } }.map { EpisodeHit(it.first, show.hit) }
          }.closestFirst(text) { it.episode.episodeTitle.orEmpty() },
      collections = collections.filter { searchKey(it.name).hasAll() }.closestFirst(text) { it.name },
      people = people.filter { it.second.hasAll() }.map { it.first }.closestFirst(text) { it.name },
    )
  }

  private fun episodesAt(
    code: EpisodeCode,
    words: List<String>,
  ): List<EpisodeHit> =
    shows
      .filter { show -> words.all { it in show.names } }
      .flatMap { show ->
        show.hit.episodes
          .filter { it.seasonNumber == code.season && (code.episode == null || it.episodeNumber == code.episode) }
          .map { EpisodeHit(it, show.hit) }
      }

  private fun cast(): List<Pair<PersonHit, String>> {
    class Found(
      val person: LocalCastSummary,
      val titles: LinkedHashSet<String> = linkedSetOf(),
    )
    val found = LinkedHashMap<Int, Found>()

    fun add(
      stored: String,
      title: String,
    ) = decodeCast(stored).forEach { found.getOrPut(it.id) { Found(it) }.titles += title }
    library.movies.forEach { add(it.castJson, it.title) }
    shows.forEach { add(it.hit.castJson, it.hit.title) }
    return found.values.map { PersonHit(it.person.id, it.person.name, it.person.profilePath, it.titles.toList()) to searchKey(it.person.name) }
  }

  private fun LibraryMediaEntity.text() = "$title $parsedTitle ${year ?: ""} ${fileName.substringBeforeLast('.').replace(FILE_MARKS, " ")} $genresCsv"

  private companion object {
    val FILE_MARKS = Regex("[._]+")
  }
}

/** “s2e5”, “S02 E05”, “2x05” or “s2” at the end of a search. */
internal class EpisodeCode private constructor(
  val season: Int,
  /** Null for a whole season. */
  val episode: Int?,
  /** The search without the code. */
  val rest: String,
) {
  companion object {
    private val EPISODE = Regex("""(?:^|\s)s(\d{1,2})\s*e(\d{1,3})\s*$|(?:^|\s)(\d{1,2})x(\d{1,3})\s*$""", RegexOption.IGNORE_CASE)
    private val SEASON = Regex("""\ss(\d{1,2})\s*$""", RegexOption.IGNORE_CASE)

    fun find(query: String): EpisodeCode? {
      val trimmed = query.trimEnd()
      EPISODE.find(trimmed)?.let { match ->
        val (season, episode, otherSeason, otherEpisode) = match.destructured
        return EpisodeCode(season.ifEmpty { otherSeason }.toInt(), episode.ifEmpty { otherEpisode }.toInt(), trimmed.substring(0, match.range.first))
      }
      return SEASON.find(trimmed)?.let { EpisodeCode(it.groupValues[1].toInt(), null, trimmed.substring(0, it.range.first)) }
    }
  }
}
