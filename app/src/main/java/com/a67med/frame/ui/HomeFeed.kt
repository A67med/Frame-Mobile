/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.CinemaCollection
import com.a67med.frame.library.CinemaCollectionRepository
import com.a67med.frame.library.ContinueItem
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatRating
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.genres
import com.a67med.frame.library.isIdentified
import com.a67med.frame.library.movieFacts
import com.a67med.frame.library.posterFacts
import com.a67med.frame.library.posterProgress
import com.a67med.frame.library.rating
import com.a67med.frame.theme.PosterBadges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.math.ln
import kotlin.random.Random

/** The sections of Home. The names are stored in the user's layout, so they never change. */
enum class HomeSectionId(
  val title: String,
  val purpose: String,
) {
  QUICK_ACCESS("Quick access", "Open a file or a link"),
  CONTINUE_WATCHING("Continue watching", "Everything you started, and the next episodes"),
  YOUR_NEXT_WATCH("Your next watch", "Movies you haven’t seen, picked from your library"),
  RECENTLY_ADDED("Recently added", "The newest movies and shows in your folders"),
  COLLECTIONS("Collections", "Your film series and the collections you made"),
  GENRES("Explore by genre", "Opens your library filtered by genre"),
  RECENTLY_WATCHED("Recently watched", "What you finished lately"),
  SURPRISE_ME("Surprise me", "One movie at random"),
  YOUR_LIBRARY("Your library", "What you have and how much of it you’ve seen"),
}

data class HeroItem(
  val key: String,
  /** Why this title is here. Always a fact, never a guess about taste. */
  val reason: String,
  val title: String,
  val facts: String,
  val overview: String,
  val backdropPath: String?,
  val posterPath: String?,
  /** What Play starts. */
  val media: LibraryMediaEntity?,
  val uri: String?,
  val continueItem: ContinueItem? = null,
  val showKey: String? = null,
) {
  val isPick: Boolean get() = continueItem == null
}

data class RecentAddition(
  val key: String,
  val title: String,
  val subtitle: String,
  val posterPath: String?,
  val media: LibraryMediaEntity,
  val showKey: String?,
  val badges: PosterBadges,
  val progress: Float?,
)

data class FinishedItem(
  val key: String,
  val title: String,
  val subtitle: String,
  val posterPath: String?,
  /** Null when the file has left the library since. */
  val media: LibraryMediaEntity?,
  val showKey: String?,
  val record: WatchProgressEntity,
)

data class HomeGenre(
  val name: String,
  val count: Int,
  val posterPath: String?,
)

data class HomeStats(
  val movies: Int = 0,
  val shows: Int = 0,
  val episodes: Int = 0,
  val watchedMovies: Int = 0,
  val watchedEpisodes: Int = 0,
) {
  val isEmpty: Boolean get() = movies == 0 && episodes == 0
  val watchedFraction: Float get() = if (isEmpty) 0f else (watchedMovies + watchedEpisodes).toFloat() / (movies + episodes)
}

data class HomeModel(
  val hero: List<HeroItem> = emptyList(),
  /** Without the item the hero already offers. */
  val continueWatching: List<ContinueItem> = emptyList(),
  val nextWatch: List<LibraryMediaEntity> = emptyList(),
  val canShuffleNextWatch: Boolean = false,
  val recentlyAdded: List<RecentAddition> = emptyList(),
  val collections: List<CinemaCollection> = emptyList(),
  val genres: List<HomeGenre> = emptyList(),
  val recentlyWatched: List<FinishedItem> = emptyList(),
  val surprise: LibraryMediaEntity? = null,
  /** How many movies [surprise] was chosen from. */
  val surpriseChoices: Int = 0,
  val stats: HomeStats = HomeStats(),
) {
  fun has(section: HomeSectionId): Boolean =
    when (section) {
      HomeSectionId.QUICK_ACCESS -> true
      HomeSectionId.CONTINUE_WATCHING -> continueWatching.isNotEmpty()
      HomeSectionId.YOUR_NEXT_WATCH -> nextWatch.isNotEmpty()
      HomeSectionId.RECENTLY_ADDED -> recentlyAdded.isNotEmpty()
      HomeSectionId.COLLECTIONS -> collections.isNotEmpty()
      HomeSectionId.GENRES -> genres.isNotEmpty()
      HomeSectionId.RECENTLY_WATCHED -> recentlyWatched.isNotEmpty()
      HomeSectionId.SURPRISE_ME -> surprise != null
      HomeSectionId.YOUR_LIBRARY -> !stats.isEmpty
    }
}

/** The order and visibility of the sections, as the user arranged them. */
object HomeLayout {
  val defaultOrder: List<HomeSectionId> = HomeSectionId.entries

  /** Sections added by an update take their usual place among the ones the user arranged. */
  fun decode(stored: String): List<HomeSectionId> {
    val known =
      stored
        .split(',')
        .mapNotNull { name -> HomeSectionId.entries.firstOrNull { it.name == name.trim() } }
        .distinct()
        .toMutableList()
    if (known.isEmpty()) return defaultOrder
    for ((index, section) in defaultOrder.withIndex()) {
      if (section in known) continue
      val before = defaultOrder.take(index).lastOrNull { it in known }
      known.add(if (before == null) 0 else known.indexOf(before) + 1, section)
    }
    return known
  }

  fun encode(order: List<HomeSectionId>): String = order.distinct().joinToString(",") { it.name }

  fun decodeHidden(stored: Set<String>): Set<HomeSectionId> = HomeSectionId.entries.filterTo(linkedSetOf()) { it.name in stored }
}

/** Titles the hero suggested before, newest first, so it does not open with the same ones every time. */
internal object HeroMemory {
  private const val LIMIT = 16

  fun decode(stored: String): List<Long> = stored.split(',').mapNotNull { it.trim().toLongOrNull() }.distinct().take(LIMIT)

  fun add(
    stored: String,
    ids: List<Long>,
  ): String = (ids + decode(stored)).distinct().take(LIMIT).joinToString(",")
}

/**
 * Everything Home shows, from one picture of the library. A title appears in the hero or in a row below
 * it, not in both; only Recently added stays complete, because it answers "what is new?".
 */
internal fun buildHome(
  library: LibrarySnapshot,
  continueItems: List<ContinueItem>,
  collections: List<CinemaCollection> = emptyList(),
  suggestedBefore: List<Long> = emptyList(),
  nextWatchSeed: Long = 0L,
  surpriseSeed: Long = 0L,
  now: Long = System.currentTimeMillis(),
): HomeModel {
  val additions = recentAdditions(library, now)
  val visibleAdditions = additions.take(VISIBLE_POSTERS).mapTo(hashSetOf()) { it.media.id }
  val shownCollections =
    collections
      .filter { !it.hidden && (it.isManual && it.local.isNotEmpty() || it.local.size > 1) }
      .sortedWith(compareByDescending<CinemaCollection> { it.next != null && it.watchedCount > 0 }.thenByDescending { it.next != null }.thenByDescending { it.local.size }.thenBy { it.name.lowercase() })
  val hero = heroItems(library, continueItems, shownCollections, suggestedBefore.toHashSet(), visibleAdditions)
  val inHero = hero.mapNotNullTo(hashSetOf()) { it.media?.id }
  val started = continueItems.mapNotNullTo(hashSetOf()) { it.media?.id }

  val unwatched =
    library.movies.filter { it.id !in started && !library.isWatched(it) && !library.isInProgress(it) }.let { all ->
      // Unidentified files are often clips. They are only suggested when nothing is identified.
      all.filter { it.mediaKind == LocalMediaKind.MOVIE.name }.ifEmpty { all }
    }
  val pool = unwatched.filter { it.id !in inHero }
  val nextWatch = pickNextWatch(pool, nextWatchSeed, visibleAdditions)
  val inNextWatch = nextWatch.mapTo(hashSetOf()) { it.id }
  val surprisePool = pool.filter { it.id !in inNextWatch }.ifEmpty { pool }.sortedBy { it.id }

  return HomeModel(
    hero = hero,
    continueWatching = continueItems.filter { item -> hero.none { it.continueItem?.key == item.key } },
    nextWatch = nextWatch,
    canShuffleNextWatch = pool.size > NEXT_WATCH_COUNT,
    recentlyAdded = additions,
    collections = shownCollections,
    genres = popularGenres(library),
    recentlyWatched = recentlyFinished(library, continueItems.mapNotNullTo(hashSetOf()) { it.showKey }),
    surprise = if (surprisePool.isEmpty()) null else surprisePool[surpriseSeed.mod(surprisePool.size)],
    surpriseChoices = surprisePool.size,
    stats =
      HomeStats(
        movies = library.movies.size,
        shows = library.shows.size,
        episodes = library.shows.values.sumOf { it.size },
        watchedMovies = library.movies.count(library::isWatched),
        watchedEpisodes = library.shows.values.sumOf { episodes -> episodes.count(library::isWatched) },
      ),
  )
}

private const val HERO_COUNT = 5
private const val NEXT_WATCH_COUNT = 9
private const val VISIBLE_POSTERS = 4

private fun heroItems(
  library: LibrarySnapshot,
  continueItems: List<ContinueItem>,
  collections: List<CinemaCollection>,
  suggestedBefore: Set<Long>,
  visibleAdditions: Set<Long>,
): List<HeroItem> {
  val result = ArrayList<HeroItem>(HERO_COUNT)
  val used = continueItems.mapNotNullTo(hashSetOf()) { it.media?.id }
  val usedShows = continueItems.mapNotNullTo(hashSetOf()) { it.showKey }

  continueItems.firstOrNull()?.let { result.add(it.toHero()) }

  // Someone in the middle of a film series most likely wants the next one.
  collections
    .filter { it.watchedCount > 0 }
    .mapNotNull { collection -> collection.next?.media?.let { collection to it } }
    .firstOrNull { (_, movie) -> movie.id !in used }
    ?.let { (collection, movie) ->
      used.add(movie.id)
      result.add(movie.toHero("Next in ${collection.name}"))
    }

  class Candidate(val score: Double, val item: HeroItem)

  fun score(
    hasBackdrop: Boolean,
    hasPoster: Boolean,
    rating: Double,
    popularity: Double,
    hasOverview: Boolean,
    id: Long,
  ): Double {
    var value = if (hasBackdrop) 35.0 else if (hasPoster) 12.0 else 0.0
    value += rating * 4.0
    if (popularity > 0.0) value += ln(popularity + 1.0) * 3.0
    if (hasOverview) value += 4.0
    if (id in suggestedBefore) value -= 34.0
    if (id in visibleAdditions) value -= 40.0
    return value
  }

  val candidates = ArrayList<Candidate>()
  for (movie in library.movies) {
    if (movie.id in used || movie.mediaKind != LocalMediaKind.MOVIE.name || library.isWatched(movie) || library.isInProgress(movie)) continue
    val value = score(movie.backdropPath != null, movie.posterPath != null, movie.rating, movie.popularity, movie.overview.isNotBlank(), movie.id)
    candidates.add(Candidate(value, movie.toHero(if (movie.rating >= 7.5) "Highly rated, not watched yet" else "Not watched yet")))
  }
  for ((key, episodes) in library.shows) {
    if (key in usedShows || episodes.any { library.isWatched(it) || library.isInProgress(it) }) continue
    val series = library.seriesOf(key)
    val first = episodes.first()
    val rating = series?.imdbRating?.takeIf { it > 0 } ?: series?.voteAverage ?: 0.0
    val backdrop = series?.backdropPath ?: first.backdropPath
    val poster = series?.posterPath ?: first.posterPath
    val overview = series?.overview.orEmpty()
    val newest = episodes.maxBy { it.addedAt }
    val seasons = episodes.mapNotNull { it.seasonNumber }.filter { it > 0 }.distinct().size
    candidates.add(
      Candidate(
        score(backdrop != null, poster != null, rating, series?.popularity ?: 0.0, overview.isNotBlank(), if (newest.id in visibleAdditions) newest.id else first.id),
        HeroItem(
          key = key,
          reason = "A show you haven’t started",
          title = series?.title?.takeIf(String::isNotBlank) ?: first.title,
          facts = listOfNotNull(seasons.takeIf { it > 0 }?.let { countOf(it, "season") }, countOf(episodes.size, "episode"), formatRating(rating)?.let { "★ $it" }).joinToString(" · "),
          overview = overview,
          backdropPath = backdrop,
          posterPath = poster,
          media = first,
          uri = first.documentUri,
          showKey = key,
        ),
      ),
    )
  }
  candidates.sortedByDescending { it.score }.take(HERO_COUNT - result.size).forEach { result.add(it.item) }
  return result
}

private fun ContinueItem.toHero(): HeroItem =
  HeroItem(
    key = key,
    reason =
      when {
        isNextEpisode -> "Up next"
        else -> remainingMs?.let { "Continue · ${formatTimeLeft(it)}" } ?: "Continue"
      },
    title = title,
    facts = if (isEpisode) subtitle else media?.movieFacts(withGenre = true) ?: subtitle,
    overview = media?.overview?.takeIf(String::isNotBlank) ?: series?.overview.orEmpty(),
    backdropPath = if (isEpisode) series?.backdropPath ?: media?.backdropPath ?: backdropPath else backdropPath,
    posterPath = posterPath,
    media = media,
    uri = uri,
    continueItem = this,
    showKey = showKey,
  )

private fun LibraryMediaEntity.toHero(reason: String): HeroItem =
  HeroItem(
    key = "media:$id",
    reason = reason,
    title = title,
    facts = movieFacts(withGenre = true),
    overview = overview,
    backdropPath = backdropPath,
    posterPath = posterPath,
    media = this,
    uri = documentUri,
  )

/**
 * Ranks movies by rating and popularity with some chance, so shuffling gives another good selection,
 * and keeps one genre from taking every place while there are others.
 */
internal fun pickNextWatch(
  pool: List<LibraryMediaEntity>,
  seed: Long,
  alreadyVisible: Set<Long> = emptySet(),
  limit: Int = NEXT_WATCH_COUNT,
): List<LibraryMediaEntity> {
  val random = Random(seed)
  val ranked =
    pool
      .sortedBy { it.id }
      .map { movie ->
        var score = movie.rating
        if (movie.popularity > 0.0) score += ln(movie.popularity + 1.0) * 1.4
        if (movie.posterPath != null) score += 2.0
        if (movie.overview.isNotBlank()) score += 1.0
        if (movie.id in alreadyVisible) score -= 8.0
        movie to score + random.nextDouble(0.0, 5.5)
      }.sortedByDescending { it.second }
      .map { it.first }
  val chosen = ArrayList<LibraryMediaEntity>(limit)
  val left = ArrayList<LibraryMediaEntity>()
  val perGenre = HashMap<String, Int>()
  for (movie in ranked) {
    val genre = movie.genres.firstOrNull()?.lowercase()
    val count = perGenre[genre] ?: 0
    if (chosen.size < limit && (genre == null || count < 3)) {
      chosen.add(movie)
      if (genre != null) perGenre[genre] = count + 1
    } else {
      left.add(movie)
    }
  }
  return chosen + left.take(limit - chosen.size)
}

/** Newest titles first. Episodes added together count as one addition to their show. */
private fun recentAdditions(
  library: LibrarySnapshot,
  now: Long,
): List<RecentAddition> {
  val movies =
    library.movies.map { movie ->
      val progress = library.progressOf(movie)
      movie.addedAt to {
        RecentAddition(
          key = "movie:${movie.id}",
          title = movie.title,
          subtitle = movie.posterFacts(),
          posterPath = movie.posterPath,
          media = movie,
          showKey = null,
          badges = PosterBadges.forMovie(progress?.watched == true, library.isInProgress(movie), movie.addedAt, now, library.versions.of(movie).size).withoutNew(),
          progress = progress?.posterProgress(),
        )
      }
    }
  val shows =
    library.shows.map { (key, episodes) ->
      val newest = episodes.maxBy { it.addedAt }
      newest.addedAt to {
        val series = library.seriesOf(key)
        val batch = episodes.filter { newest.addedAt - it.addedAt < SAME_BATCH_MS }
        val watched = episodes.count(library::isWatched)
        RecentAddition(
          key = "show:$key",
          title = series?.title?.takeIf(String::isNotBlank) ?: newest.title,
          subtitle =
            when {
              batch.size == 1 -> newest.episodeCode() ?: "1 episode"
              batch.size == episodes.size -> countOf(episodes.size, "episode")
              else -> "${batch.size} new episodes"
            },
          posterPath = series?.posterPath ?: newest.posterPath,
          media = episodes.first(),
          showKey = key,
          badges = PosterBadges.forShow(episodes.size, watched, watched > 0, newest.addedAt, now).withoutNew(),
          progress = null,
        )
      }
    }
  return (movies + shows).sortedByDescending { it.first }.take(18).map { it.second() }
}

private const val SAME_BATCH_MS = 24L * 60 * 60 * 1000

/** In a row of new things, "New" says nothing. */
private fun PosterBadges.withoutNew(): PosterBadges = if (state == PosterBadges.State.New) copy(state = null) else this

internal fun popularGenres(library: LibrarySnapshot): List<HomeGenre> {
  val byGenre = LinkedHashMap<String, MutableList<LibraryMediaEntity>>()
  for (movie in library.movies) for (genre in movie.genres.distinct()) byGenre.getOrPut(genre) { mutableListOf() }.add(movie)
  if (byGenre.size < 2) return emptyList()
  val used = hashSetOf<String>()
  return byGenre.entries
    .sortedWith(compareByDescending<Map.Entry<String, List<LibraryMediaEntity>>> { it.value.size }.thenBy { it.key })
    .take(12)
    .map { (name, movies) ->
      val posters = movies.sortedByDescending { it.rating }.mapNotNull { it.posterPath }
      HomeGenre(name, movies.size, (posters.firstOrNull { it !in used } ?: posters.firstOrNull())?.also(used::add))
    }
}

/** Finished movies, and shows by the last episode finished. A show still being watched is left out. */
private fun recentlyFinished(
  library: LibrarySnapshot,
  showsInContinue: Set<String>,
): List<FinishedItem> {
  val seen = hashSetOf<String>()
  val result = ArrayList<FinishedItem>()
  for (record in library.historyNewestFirst) {
    if (result.size >= 16) break
    if (!record.watched || record.documentUri in library.hiddenUris) continue
    val media = library.mediaOf(record)?.let(library.versions::mainOf)
    val showKey = media?.let(library::showKeyOf) ?: record.seriesTmdbId?.let { "tmdb:$it" }
    val key =
      showKey
        ?: (media?.tmdbId ?: record.tmdbId)?.let { "movie:$it" }
        ?: media?.let { "file:${it.id}" }
        ?: record.mediaKey
    if (!seen.add(key) || showKey != null && showKey in showsInContinue) continue
    // Without a file or a known title there is nothing to open.
    if (media == null && record.tmdbId == null && record.seriesTmdbId == null) continue
    val series = showKey?.let(library::seriesOf)
    result.add(
      FinishedItem(
        key = key,
        title = series?.title?.takeIf(String::isNotBlank) ?: media?.title ?: record.title,
        subtitle =
          if (showKey != null) {
            episodeCode(media?.seasonNumber ?: record.seasonNumber, media?.episodeNumber ?: record.episodeNumber).orEmpty()
          } else {
            media?.posterFacts() ?: record.subtitle
          },
        posterPath = series?.posterPath ?: media?.posterPath ?: record.posterPath,
        media = media,
        showKey = showKey,
        record = record,
      ),
    )
  }
  return result
}

/** Home and its layout editor share this feed, so the editor's previews are the real sections. */
class FrameHomeFeed(
  store: FrameLibraryStore,
  manager: SmartLibraryManager,
  collections: CinemaCollectionRepository,
  private val preferences: FramePreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val nextWatchSeed = MutableStateFlow(System.nanoTime())
  private val surpriseSeed = MutableStateFlow(Random.nextLong(0, Int.MAX_VALUE.toLong()))

  /** Read once, so the hero does not change under the user's finger while it remembers itself. */
  private val suggestedBefore = HeroMemory.decode(preferences.homeRecentHeroIds.get())
  private var remembered = false

  /** Null until the library and its history have loaded. */
  val model: StateFlow<HomeModel?> =
    combine(store.snapshot, manager.continueWatching, collections.collections, nextWatchSeed, surpriseSeed) { library, continueItems, groups, next, surprise ->
      if (!library.isLoaded || continueItems == null) null else buildHome(library, continueItems, groups.orEmpty(), suggestedBefore, next, surprise)
    }.stateIn(scope, SharingStarted.WhileSubscribed(15_000), null)

  fun shuffleNextWatch() {
    nextWatchSeed.value = nextWatchSeed.value * 31 + System.nanoTime()
  }

  /** Always moves on to another movie: the step is shorter than the way around the list. */
  fun rerollSurprise() {
    val choices = model.value?.surpriseChoices ?: 0
    if (choices > 1) surpriseSeed.value += Random.nextInt(1, choices)
  }

  /** Remembers what was suggested in this run of the app, for the next one. */
  fun rememberSuggestions(hero: List<HeroItem>) {
    if (remembered) return
    val ids = hero.filter { it.isPick }.mapNotNull { it.media?.id }
    if (ids.isEmpty()) return
    remembered = true
    preferences.homeRecentHeroIds.set(HeroMemory.add(preferences.homeRecentHeroIds.get(), ids))
  }
}
