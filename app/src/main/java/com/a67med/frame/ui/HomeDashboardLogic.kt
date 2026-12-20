/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Pure data, recommendation, hero selection, and personalization logic for Frame Home 2.0.
 */

package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.library.localShowNameKey
import kotlin.math.ln
import kotlin.random.Random

enum class HomeSectionId(
  val title: String,
  val subtitle: String,
) {
  QUICK_ACCESS("Quick access", "Open local files or stream a URL"),
  CONTINUE_WATCHING("Continue watching", "Resume unfinished movies and episodes"),
  YOUR_NEXT_WATCH("Your next watch", "Unwatched picks from your local movies"),
  RECENTLY_ADDED("Recently added", "Newest movies and TV shows added"),
  RECENTLY_WATCHED("Recently watched", "Recently completed movies and episodes"),
  SURPRISE_ME("Surprise me", "Random unwatched movie from your library"),
  YOUR_LIBRARY("Your library", "Collection totals and watched stats"),
}

data class HomeLibraryStats(
  val totalMovies: Int = 0,
  val totalShows: Int = 0,
  val totalEpisodes: Int = 0,
  val watchedMovies: Int = 0,
  val watchedEpisodes: Int = 0,
) {
  val hasAnyMedia: Boolean get() = totalMovies > 0 || totalShows > 0
}

data class RecentlyWatchedItem(
  val mediaKey: String,
  val documentUri: String,
  val title: String,
  val subtitle: String,
  val posterPath: String?,
  val backdropPath: String?,
  val isEpisode: Boolean,
  val tmdbId: Int?,
  val seriesTmdbId: Int?,
  val localMediaId: Long?,
  val localSeriesKey: String?,
  val lastWatchedAt: Long,
)

data class HomeDashboardData(
  val featured: List<LibraryMediaEntity> = emptyList(),
  val recentMovies: List<LibraryMediaEntity> = emptyList(),
  val recentShows: List<LibraryMediaEntity> = emptyList(),
  val newest: List<LibraryMediaEntity> = emptyList(),
  val recentlyWatched: List<RecentlyWatchedItem> = emptyList(),
  val unwatchedMoviesPool: List<LibraryMediaEntity> = emptyList(),
  val stats: HomeLibraryStats = HomeLibraryStats(),
  val byUri: Map<String, LibraryMediaEntity> = emptyMap(),
)

object HomeDashboardLogic {
  val defaultSectionOrder: List<HomeSectionId> = HomeSectionId.entries.toList()

  /**
   * Restores persisted section ordering while gracefully integrating newly added sections at
   * their sensible default positions without wiping existing user preferences.
   */
  fun resolveSectionOrder(savedCsv: String): List<HomeSectionId> {
    val parsed =
      savedCsv
        .split(",")
        .mapNotNull { token ->
          val trimmed = token.trim()
          if (trimmed.isEmpty()) null else HomeSectionId.entries.firstOrNull { it.name == trimmed }
        }.distinct()
        .toMutableList()

    if (parsed.isEmpty()) return defaultSectionOrder

    for (section in defaultSectionOrder) {
      if (section in parsed) continue
      val defaultIdx = defaultSectionOrder.indexOf(section)
      val anchorBefore =
        (defaultIdx - 1 downTo 0)
          .map { defaultSectionOrder[it] }
          .firstOrNull { it in parsed }
      val insertAt =
        if (anchorBefore != null) {
          (parsed.indexOf(anchorBefore) + 1).coerceAtMost(parsed.size)
        } else {
          0
        }
      parsed.add(insertAt, section)
    }
    return parsed
  }

  fun encodeSectionOrder(order: List<HomeSectionId>): String =
    order.distinct().joinToString(",") { it.name }

  fun moveSection(
    order: List<HomeSectionId>,
    section: HomeSectionId,
    delta: Int,
  ): List<HomeSectionId> {
    val idx = order.indexOf(section)
    if (idx < 0) return order
    val target = (idx + delta).coerceIn(0, order.lastIndex)
    if (target == idx) return order
    val mutable = order.toMutableList()
    val item = mutable.removeAt(idx)
    mutable.add(target, item)
    return mutable
  }

  fun parseRecentHeroIds(savedCsv: String): List<Long> =
    savedCsv
      .split(",")
      .mapNotNull { it.trim().toLongOrNull() }
      .distinct()
      .take(12)

  fun appendRecentHeroId(
    savedCsv: String,
    mediaId: Long,
    maxHistory: Int = 8,
  ): String {
    val updated = (listOf(mediaId) + parseRecentHeroIds(savedCsv).filterNot { it == mediaId }).take(maxHistory)
    return updated.joinToString(",")
  }

  fun buildDashboard(
    media: List<LibraryMediaEntity>,
    seriesByTmdb: Map<Int, SeriesEntity>,
    unfinished: List<WatchProgressEntity>,
    allHistory: List<WatchProgressEntity>,
    recentHeroIds: List<Long> = emptyList(),
  ): HomeDashboardData {
    val eligibleMedia = media.filter { ContinueWatchingEligibility.isEligibleMedia(it) }
    val byUri = eligibleMedia.associateBy { it.documentUri }
    val byKey = eligibleMedia.associateBy { SmartLibraryManager.mediaKeyFor(it) }

    val allMovies = eligibleMedia.filter { it.mediaKind != LocalMediaKind.EPISODE.name }
    val allEpisodes = eligibleMedia.filter { it.mediaKind == LocalMediaKind.EPISODE.name }
    val showGroups = localShowGroups(eligibleMedia)
    val recentShows =
      showGroups.values
        .map { episodes -> episodes.maxBy { it.addedAt } }
        .sortedByDescending { it.addedAt }
        .take(16)
    val recentMovies = allMovies.sortedByDescending { it.addedAt }.take(16)
    val newest = (recentMovies + recentShows).sortedByDescending { it.addedAt }.take(16)

    val watchedUris = allHistory.asSequence().filter { it.watched }.map { it.documentUri }.toHashSet()
    val watchedKeys = allHistory.asSequence().filter { it.watched }.map { it.mediaKey }.toHashSet()
    val unfinishedUris = unfinished.asSequence().map { it.documentUri }.toHashSet()

    val watchedMoviesCount =
      allMovies.count { item ->
        item.documentUri in watchedUris || SmartLibraryManager.mediaKeyFor(item) in watchedKeys
      }
    val watchedEpisodesCount =
      allEpisodes.count { item ->
        item.documentUri in watchedUris || SmartLibraryManager.mediaKeyFor(item) in watchedKeys
      }

    val unwatchedMoviesPool =
      allMovies.filter { item ->
        item.mediaKind == LocalMediaKind.MOVIE.name &&
          item.documentUri !in watchedUris &&
          SmartLibraryManager.mediaKeyFor(item) !in watchedKeys &&
          item.documentUri !in unfinishedUris
      }

    val featured =
      selectFeaturedHeroItems(
        allMovies = allMovies,
        recentShows = recentShows,
        unfinished = unfinished,
        byUri = byUri,
        seriesByTmdb = seriesByTmdb,
        watchedUris = watchedUris,
        watchedKeys = watchedKeys,
        recentHeroIds = recentHeroIds,
      )

    val recentlyWatched =
      buildRecentlyWatched(
        history = allHistory,
        byUri = byUri,
        byKey = byKey,
        seriesByTmdb = seriesByTmdb,
      )

    return HomeDashboardData(
      featured = featured,
      recentMovies = recentMovies,
      recentShows = recentShows,
      newest = newest,
      recentlyWatched = recentlyWatched,
      unwatchedMoviesPool = unwatchedMoviesPool,
      stats =
        HomeLibraryStats(
          totalMovies = allMovies.size,
          totalShows = showGroups.size,
          totalEpisodes = allEpisodes.size,
          watchedMovies = watchedMoviesCount,
          watchedEpisodes = watchedEpisodesCount,
        ),
      byUri = byUri,
    )
  }

  /**
   * Intelligent Featured Hero selection:
   * 1. Prioritizes up to 2 relevant unfinished titles first.
   * 2. Fills remaining slots (up to [limit]) from the local library preferring backdrop art,
   *    unwatched status, quality signals, and avoiding recently shown hero leads when alternatives exist.
   */
  fun selectFeaturedHeroItems(
    allMovies: List<LibraryMediaEntity>,
    recentShows: List<LibraryMediaEntity>,
    unfinished: List<WatchProgressEntity>,
    byUri: Map<String, LibraryMediaEntity>,
    seriesByTmdb: Map<Int, SeriesEntity>,
    watchedUris: Set<String> = emptySet(),
    watchedKeys: Set<String> = emptySet(),
    recentHeroIds: List<Long> = emptyList(),
    limit: Int = 5,
  ): List<LibraryMediaEntity> {
    val selected = mutableListOf<LibraryMediaEntity>()
    val seenIds = HashSet<Long>()
    val seenSeries = HashSet<Int>()

    fun tryAdd(item: LibraryMediaEntity): Boolean {
      if (selected.size >= limit) return false
      if (!seenIds.add(item.id)) return false
      if (item.mediaKind == LocalMediaKind.EPISODE.name && item.seriesTmdbId != null) {
        if (!seenSeries.add(item.seriesTmdbId)) return false
      }
      selected.add(item)
      return true
    }

    // 1. Prioritize up to 2 relevant unfinished items
    var resumeAdded = 0
    for (entry in unfinished) {
      if (resumeAdded >= 2 || selected.size >= limit) break
      val local = byUri[entry.documentUri] ?: continue
      if (tryAdd(local)) resumeAdded++
    }

    if (selected.size >= limit) return selected

    // 2. Score remaining local library candidates (movies + series heads)
    val recentSet = recentHeroIds.toHashSet()
    val candidates = (allMovies + recentShows).filter { it.id !in seenIds }
    if (candidates.isEmpty()) return selected

    val hasNonRecentAlternatives = candidates.any { it.id !in recentSet }
    val scored =
      candidates
        .sortedByDescending { item ->
          val series = item.seriesTmdbId?.let(seriesByTmdb::get)
          val hasBackdrop =
            !item.backdropPath.isNullOrBlank() ||
              !item.stillPath.isNullOrBlank() ||
              !series?.backdropPath.isNullOrBlank()
          val hasPoster = !item.posterPath.isNullOrBlank() || !series?.posterPath.isNullOrBlank()
          val isWatched = item.documentUri in watchedUris || SmartLibraryManager.mediaKeyFor(item) in watchedKeys
          val rating = item.imdbRating?.takeIf { it > 0.0 } ?: item.voteAverage.takeIf { it > 0.1 } ?: 0.0
          val pop = item.popularity.takeIf { it > 0.0 } ?: series?.popularity?.takeIf { it > 0.0 } ?: 0.0

          var score = 0.0
          if (hasBackdrop) score += 35.0 else if (hasPoster) score += 12.0
          if (!isWatched) score += 18.0
          score += rating * 4.0
          if (pop > 0.0) score += ln(pop + 1.0) * 3.0
          if (!item.overview.isBlank()) score += 4.0
          if (hasNonRecentAlternatives && item.id in recentSet) {
            score -= 28.0
          }
          // Subtle recency tie-breaker
          score += (item.addedAt % 1_000_000L) / 1_000_000.0
          score
        }

    for (candidate in scored) {
      if (selected.size >= limit) break
      tryAdd(candidate)
    }

    return selected
  }

  /**
   * Local-library "Your Next Watch" recommendation engine:
   * Ranks unwatched movies by rating, popularity, metadata richness, and genre diversity,
   * using [seed] so the Shuffle action reliably produces a fresh varied lineup.
   */
  fun selectYourNextWatch(
    unwatchedMovies: List<LibraryMediaEntity>,
    seed: Long,
    limit: Int = 12,
  ): List<LibraryMediaEntity> {
    if (unwatchedMovies.isEmpty()) return emptyList()
    if (unwatchedMovies.size <= 1) return unwatchedMovies

    val rng = Random(seed)
    val ranked =
      unwatchedMovies
        .map { movie ->
          val rating = movie.imdbRating?.takeIf { it > 0.0 } ?: movie.voteAverage.takeIf { it > 0.1 } ?: 0.0
          val popBonus = if (movie.popularity > 0.0) ln(movie.popularity + 1.0) * 1.4 else 0.0
          val artBonus = if (!movie.posterPath.isNullOrBlank()) 2.0 else 0.0
          val metadataBonus = if (movie.overview.isNotBlank() && movie.genresCsv.isNotBlank()) 1.0 else 0.0
          // Jitter ensures Shuffle produces genuinely varied picks while still surfacing strong titles.
          val jitter = rng.nextDouble(0.0, 5.5)
          movie to (rating + popBonus + artBonus + metadataBonus + jitter)
        }.sortedByDescending { it.second }
        .map { it.first }

    // Enforce genre variety so one dominant genre doesn't fill the entire shelf when alternatives exist.
    val chosen = ArrayList<LibraryMediaEntity>(minOf(limit, ranked.size))
    val deferred = ArrayList<LibraryMediaEntity>()
    val genreCounts = HashMap<String, Int>()

    for (movie in ranked) {
      if (chosen.size >= limit) break
      val primaryGenre = movie.genresCsv.split(",").firstOrNull()?.trim()?.lowercase().orEmpty()
      val count = if (primaryGenre.isNotEmpty()) genreCounts.getOrDefault(primaryGenre, 0) else 0
      if (primaryGenre.isNotEmpty() && count >= 2) {
        deferred.add(movie)
      } else {
        chosen.add(movie)
        if (primaryGenre.isNotEmpty()) genreCounts[primaryGenre] = count + 1
      }
    }

    for (movie in deferred) {
      if (chosen.size >= limit) break
      chosen.add(movie)
    }

    return chosen
  }

  /**
   * Builds deduplicated Recently Watched items strictly from completed (`watched == true`) history.
   */
  fun buildRecentlyWatched(
    history: List<WatchProgressEntity>,
    byUri: Map<String, LibraryMediaEntity>,
    byKey: Map<String, LibraryMediaEntity>,
    seriesByTmdb: Map<Int, SeriesEntity>,
    limit: Int = 16,
  ): List<RecentlyWatchedItem> {
    val completed =
      history
        .asSequence()
        .filter { it.watched }
        .sortedByDescending { it.lastWatchedAt }

    val seenCanonical = HashSet<String>()
    val result = ArrayList<RecentlyWatchedItem>(limit)

    for (entry in completed) {
      if (result.size >= limit) break
      val local = byUri[entry.documentUri] ?: byKey[entry.mediaKey]
      val isEpisode =
        local?.mediaKind == LocalMediaKind.EPISODE.name ||
          entry.mediaKind == LocalMediaKind.EPISODE.name ||
          (entry.seasonNumber != null && entry.episodeNumber != null)
      val seriesId = local?.seriesTmdbId ?: entry.seriesTmdbId
      val series = seriesId?.let(seriesByTmdb::get)

      val canonicalId =
        when {
          isEpisode && seriesId != null && (local?.seasonNumber ?: entry.seasonNumber) != null && (local?.episodeNumber ?: entry.episodeNumber) != null ->
            "ep:$seriesId:${local?.seasonNumber ?: entry.seasonNumber}:${local?.episodeNumber ?: entry.episodeNumber}"
          local != null -> "local:${local.id}"
          entry.tmdbId != null && !isEpisode -> "movie:${entry.tmdbId}"
          else -> "uri:${entry.documentUri}"
        }
      if (!seenCanonical.add(canonicalId)) continue

      val season = local?.seasonNumber ?: entry.seasonNumber
      val episode = local?.episodeNumber ?: entry.episodeNumber
      val subtitle =
        when {
          isEpisode && season != null && episode != null -> {
            val epTitle = local?.episodeTitle?.takeIf(String::isNotBlank)
            if (epTitle != null) "S%02dE%02d · %s".format(season, episode, epTitle) else "S%02dE%02d".format(season, episode)
          }
          !isEpisode -> local?.releaseDate?.take(4) ?: local?.parsedYear?.toString().orEmpty()
          else -> entry.subtitle
        }

      val resolvedTitle =
        if (isEpisode) {
          series?.title?.takeIf(String::isNotBlank) ?: local?.title?.takeIf(String::isNotBlank) ?: entry.title
        } else {
          local?.title?.takeIf(String::isNotBlank) ?: entry.title
        }

      val localSeriesKey =
        if (isEpisode && seriesId == null) {
          local?.let { "local:${it.localShowNameKey()}" }
        } else {
          null
        }

      result.add(
        RecentlyWatchedItem(
          mediaKey = entry.mediaKey,
          documentUri = local?.documentUri ?: entry.documentUri,
          title = resolvedTitle,
          subtitle = subtitle,
          posterPath = if (isEpisode) (series?.posterPath ?: local?.posterPath ?: entry.posterPath) else (local?.posterPath ?: entry.posterPath),
          backdropPath = local?.stillPath ?: local?.backdropPath ?: series?.backdropPath ?: entry.backdropPath,
          isEpisode = isEpisode,
          tmdbId = local?.tmdbId ?: entry.tmdbId,
          seriesTmdbId = seriesId,
          localMediaId = local?.id,
          localSeriesKey = localSeriesKey,
          lastWatchedAt = entry.lastWatchedAt,
        ),
      )
    }

    return result
  }

  fun formatRuntimeShort(runtimeMinutes: Int?): String? {
    val mins = runtimeMinutes?.takeIf { it > 0 } ?: return null
    val h = mins / 60
    val m = mins % 60
    return when {
      h > 0 && m > 0 -> "${h}h ${m}m"
      h > 0 -> "${h}h"
      else -> "${m}m"
    }
  }
}
