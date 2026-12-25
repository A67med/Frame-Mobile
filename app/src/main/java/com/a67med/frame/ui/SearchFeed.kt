/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.runtime.Immutable
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.distanceOf
import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.library.CinemaCollection
import com.a67med.frame.library.CinemaCollectionRepository
import com.a67med.frame.library.EpisodeHit
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibraryResults
import com.a67med.frame.library.LibrarySearchIndex
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.PersonHit
import com.a67med.frame.library.ShowHit
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicResults
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.searchMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The kinds of results in the order they are listed when they fit a search equally well. */
enum class SearchKind(
  val label: String,
) {
  MOVIES("Movies"),
  SHOWS("Shows"),
  EPISODES("Episodes"),
  COLLECTIONS("Collections"),
  PEOPLE("People"),
  SONGS("Songs"),
  ALBUMS("Albums"),
  ARTISTS("Artists"),
  PLAYLISTS("Playlists"),
  SETTINGS("Settings"),
}

/** One thing a search found on this device. */
@Immutable
internal sealed interface SearchHit {
  val key: String

  /** What it is called, to be compared with what was typed. */
  val name: String

  class Movie(
    val media: LibraryMediaEntity,
  ) : SearchHit {
    override val key = "movie:${media.id}"
    override val name = media.title
  }

  class Show(
    val show: ShowHit,
  ) : SearchHit {
    override val key = "show:${show.key}"
    override val name = show.title
  }

  class Episode(
    val hit: EpisodeHit,
  ) : SearchHit {
    override val key = "episode:${hit.episode.id}"
    override val name = hit.episode.episodeTitle.orEmpty()
  }

  class Collection(
    val collection: CinemaCollection,
  ) : SearchHit {
    override val key = "collection:${collection.id}"
    override val name = collection.name
  }

  class Person(
    val person: PersonHit,
  ) : SearchHit {
    override val key = "person:${person.id}"
    override val name = person.name
  }

  class Song(
    val song: MusicSong,
  ) : SearchHit {
    override val key = song.selectionKey
    override val name = song.title
  }

  /** An album, artist or playlist. */
  class Music(
    val group: MusicGroup,
  ) : SearchHit {
    override val key = group.key
    override val name = group.title
  }

  class Setting(
    val setting: SettingHit,
  ) : SearchHit {
    override val key = "setting:${setting.key}"
    override val name = setting.title
  }
}

@Immutable
internal class SearchGroup(
  val kind: SearchKind,
  /** The closest first. */
  val hits: List<SearchHit>,
)

/** What is on this device and fits a search. */
@Immutable
internal class SearchModel(
  val query: String,
  val library: LibrarySnapshot = LibrarySnapshot(),
  /** The kind with the closest result first. */
  val groups: List<SearchGroup> = emptyList(),
  /** The one result that is most likely meant. It is also the first of its group. */
  val top: SearchHit? = null,
  /** The songs in the order they are listed, so that playing one goes on with the next. */
  val songs: List<MusicSong> = emptyList(),
)

internal fun searchModel(
  query: String,
  library: LibrarySnapshot,
  found: LibraryResults,
  music: MusicResults? = null,
): SearchModel {
  val text = searchWords(query).joinToString(" ")
  if (text.isEmpty()) return SearchModel(query, library)
  val groups =
    listOf(
      SearchGroup(SearchKind.MOVIES, found.movies.map { SearchHit.Movie(it) }),
      SearchGroup(SearchKind.SHOWS, found.shows.map { SearchHit.Show(it) }),
      SearchGroup(SearchKind.EPISODES, found.episodes.map { SearchHit.Episode(it) }),
      SearchGroup(SearchKind.COLLECTIONS, found.collections.map { SearchHit.Collection(it) }),
      SearchGroup(SearchKind.PEOPLE, found.people.map { SearchHit.Person(it) }),
      SearchGroup(SearchKind.SONGS, music?.songs.orEmpty().map { SearchHit.Song(it) }),
      SearchGroup(SearchKind.ALBUMS, music?.albums.orEmpty().map { SearchHit.Music(MusicGroup.Album(it)) }),
      SearchGroup(SearchKind.ARTISTS, music?.artists.orEmpty().map { SearchHit.Music(MusicGroup.Artist(it)) }),
      SearchGroup(
        SearchKind.PLAYLISTS,
        music?.playlists.orEmpty().map { SearchHit.Music(MusicGroup.Playlist(it)) } + music?.smartPlaylists.orEmpty().map { SearchHit.Music(MusicGroup.Smart(it)) },
      ),
    ).filter { it.hits.isNotEmpty() }.sortedBy { distanceOf(it.hits.first().name, text) }
  val top = groups.firstOrNull()?.hits?.first()?.takeIf { text.length > 1 && distanceOf(it.name, text) < 3 }
  return SearchModel(query, library, groups, top, music?.songs.orEmpty())
}

/** What TMDB says about titles that are not on this device. */
@Immutable
internal class OnlineSearch(
  val state: State = State.OFF,
  val titles: List<TmdbMediaSummary> = emptyList(),
) {
  enum class State {
    /** TMDB is not asked: offline mode is on, no key was entered, or hardly anything was typed. */
    OFF,

    /** The titles are those of the search before that still fit. */
    SEARCHING,
    FOUND,
    FAILED,
  }

  /** What is left of these results while the answer to a longer search is on its way. */
  fun narrowedTo(query: String): OnlineSearch {
    val words = searchWords(query)
    return OnlineSearch(
      State.SEARCHING,
      titles.filter { title -> searchKey("${title.displayTitle} ${title.originalTitle.orEmpty()} ${title.originalName.orEmpty()}").let { name -> words.all { it in name } } },
    )
  }
}

/** Leaves out what the library has, so that nothing looks as if it could not be played when it can. */
internal fun List<TmdbMediaSummary>.notIn(library: LibrarySnapshot): List<TmdbMediaSummary> {
  val movies = library.movies.mapNotNullTo(hashSetOf()) { it.tmdbId }
  return filter { title ->
    when (title.mediaType) {
      "movie" -> title.id !in movies
      "tv" -> "tmdb:${title.id}" !in library.shows
      else -> title.mediaType == "person"
    }
  }.distinctBy { it.mediaType to it.id }
}

/** The searches the user made, newest first. They stay on this device and are not part of a backup. */
internal object SearchHistory {
  const val LIMIT = 8

  fun decode(stored: String): List<String> = stored.split('\n').filter { it.isNotBlank() }.take(LIMIT)

  fun encode(searches: List<String>): String = searches.joinToString("\n")

  fun add(
    searches: List<String>,
    query: String,
  ): List<String> {
    val clean = query.replace(Regex("\\s+"), " ").trim()
    if (clean.length < 2) return searches
    return (listOf(clean) + searches.filterNot { it.equals(clean, ignoreCase = true) }).take(LIMIT)
  }
}

/**
 * Searches the video library, the music and the settings on this device at once, then TMDB for what is
 * not here. It outlives the search page, so that the results are still there when the user comes back.
 */
class FrameSearchFeed(
  libraryStore: FrameLibraryStore,
  collections: CinemaCollectionRepository,
  musicStore: MusicLibraryStore,
  musicFeed: FrameMusicFeed,
  private val tmdb: FrameTmdbClient,
  private val preferences: FramePreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val typed = MutableStateFlow("")
  private val attempts = MutableStateFlow(0)

  private val library: Flow<Pair<LibrarySnapshot, Lazy<LibrarySearchIndex>>> =
    combine(libraryStore.snapshot.filter { it.isLoaded }, collections.collections) { library, collections ->
      library to lazy { LibrarySearchIndex(library, collections.orEmpty().filterNot { it.hidden || it.local.isEmpty() }) }
    }

  /** Searches the music, unless the user keeps Music out of the app. */
  @OptIn(ExperimentalCoroutinesApi::class)
  private val music: Flow<(String) -> MusicResults?> =
    preferences.showMusicTab.changes().distinctUntilChanged().flatMapLatest { isShown ->
      if (!isShown) {
        flowOf { null }
      } else {
        combine(musicStore.library, musicFeed.playlists, musicFeed.smartPlaylists) { library, playlists, smart ->
          { query -> library?.let { searchMusic(query, it, playlists.orEmpty(), smart.orEmpty()) } }
        }
      }
    }

  /** Null until the library was read. While a new search is under way, it still holds the one before. */
  internal val model: StateFlow<SearchModel?> =
    combine(typed, library, music, ::Triple)
      .conflate()
      .map { (query, library, music) ->
        val (snapshot, index) = library
        if (query.isBlank()) SearchModel(query, snapshot) else searchModel(query, snapshot, index.value.find(query), music(query))
      }.stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null)

  /** The genres of the library, for those who come without a title in mind. */
  internal val genres: StateFlow<List<HomeGenre>> =
    libraryStore.snapshot
      .filter { it.isLoaded }
      .map { popularGenres(it) }
      .distinctUntilChanged()
      .stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())

  @OptIn(ExperimentalCoroutinesApi::class)
  private val answers: Flow<OnlineSearch> =
    combine(typed.map { it.trim() }.distinctUntilChanged(), preferences.offlineModeOnly.changes(), preferences.tmdbApiKey.changes(), attempts) { query, isOffline, _, attempt ->
      query.takeIf { !isOffline && it.length >= 2 && !isStreamLink(it) && tmdb.hasApiKey() } to attempt
    }.distinctUntilChanged()
      .flatMapLatest { (query, _) ->
        flow<(OnlineSearch) -> OnlineSearch> {
          if (query == null) {
            emit { OnlineSearch() }
          } else {
            emit { it.narrowedTo(query) }
            // Not every letter is a question worth asking.
            delay(TYPING_PAUSE_MS)
            val answer = tmdb.searchMulti(query).fold({ OnlineSearch(OnlineSearch.State.FOUND, it.results) }, { OnlineSearch(OnlineSearch.State.FAILED) })
            emit { answer }
          }
        }
      }.runningFold(OnlineSearch()) { before, change -> change(before) }

  internal val online: StateFlow<OnlineSearch> =
    combine(answers, libraryStore.snapshot) { answer, library ->
      if (answer.titles.isEmpty()) answer else OnlineSearch(answer.state, answer.titles.notIn(library))
    }.stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), OnlineSearch())

  /** Null while Frame does not keep them. */
  val history: Flow<List<String>?> =
    combine(preferences.keepSearchHistory.changes(), preferences.searchHistory.changes()) { keeps, stored -> if (keeps) SearchHistory.decode(stored) else null }

  fun search(query: String) {
    typed.value = query
  }

  fun retry() = attempts.update { it + 1 }

  /** Keeps a search that led somewhere. A link can hold a password, so it is not kept. */
  fun remember(query: String) {
    if (!preferences.keepSearchHistory.get() || isStreamLink(query)) return
    preferences.searchHistory.set(SearchHistory.encode(SearchHistory.add(SearchHistory.decode(preferences.searchHistory.get()), query)))
  }

  fun forget(query: String) = preferences.searchHistory.set(SearchHistory.encode(SearchHistory.decode(preferences.searchHistory.get()) - query))

  fun forgetAll() = preferences.searchHistory.set("")

  private companion object {
    const val KEEP_MS = 15_000L
    const val TYPING_PAUSE_MS = 350L
  }
}
