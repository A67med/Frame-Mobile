/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.discovery

import com.a67med.frame.core.CairoTime
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCountryReleaseDates
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.core.TmdbPersonCredit
import com.a67med.frame.data.FollowedPersonEntity
import com.a67med.frame.data.RadarCacheDao
import com.a67med.frame.data.RadarCacheEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
data class RadarTitleItem(
  val tmdbId: Int,
  val mediaType: String, // "movie" or "tv"
  val title: String,
  val overview: String = "",
  val posterPath: String? = null,
  val backdropPath: String? = null,
  val releaseDateIso: String? = null,
  val displayDate: String = "",
  val relativeDate: String = "",
  val isDateOnly: Boolean = true,
  val voteAverage: Double = 0.0,
  val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val releaseKindLabel: String = "", // e.g., "Digital", "Theatrical", "TV Premiere"
  val marketsCount: Int = 0,
  val marketCodes: List<String> = emptyList(),
  val sourceNotes: List<String> = emptyList(),
  val followedPeople: List<FollowedCreditAssociation> = emptyList(),
) {
  val uniqueKey: String get() = "$mediaType:$tmdbId"
}

@Serializable
data class FollowedCreditAssociation(
  val personId: Int,
  val name: String,
  val profilePath: String? = null,
  val roleLabel: String,
)

@Serializable
data class RadarPageResult(
  val items: List<RadarTitleItem>,
  val page: Int,
  val totalPages: Int,
  val fromCache: Boolean = false,
  val coverageNote: String? = null,
)

@Serializable
data class FollowingFeedResult(
  val recent: List<RadarTitleItem>,
  val upcoming: List<RadarTitleItem>,
  val fromCache: Boolean = false,
)

/**
 * Pure aggregation & filtering engine for Radar, Global Digital Releases, and Following.
 * Kept pure and testable on JVM without Android dependencies.
 */
object RadarAggregator {
  const val TMDB_RELEASE_TYPE_PREMIERE = 1
  const val TMDB_RELEASE_TYPE_THEATRICAL_LIMITED = 2
  const val TMDB_RELEASE_TYPE_THEATRICAL = 3
  const val TMDB_RELEASE_TYPE_DIGITAL = 4
  const val TMDB_RELEASE_TYPE_PHYSICAL = 5
  const val TMDB_RELEASE_TYPE_TV = 6

  val CREATIVE_CREW_JOBS =
    setOf(
      "Director", "Writer", "Screenplay", "Story", "Teleplay", "Author", "Novel",
      "Original Story", "Producer", "Executive Producer", "Director of Photography",
      "Cinematography", "Cinematographer", "Editor", "Editing", "Supervising Editor",
      "Creator", "Original Music Composer",
    )

  /**
   * Aggregates and deduplicates worldwide TMDB `release_dates` records for a single movie,
   * strictly selecting genuine Digital/VOD (`type == 4`) records and ignoring Theatrical (2/3),
   * Physical (5), Premiere (1), and TV (6).
   *
   * - Never restricts to Egypt, US, or any single country.
   * - Uses `CairoTime.parseReleaseDate` to preserve date-only calendar days faithfully and
   *   convert actual timestamps accurately to Africa/Cairo.
   * - Returns the earliest qualifying worldwide digital release within `[fromDate, toDate]`
   *   along with deduplicated market count and verified provider/platform notes if reported.
   */
  fun aggregateGlobalDigitalRelease(
    movie: TmdbMediaSummary,
    countryReleases: List<TmdbCountryReleaseDates>,
    fromDate: LocalDate,
    toDate: LocalDate,
    today: LocalDate = CairoTime.todayCairo(),
  ): RadarTitleItem? {
    data class DigitalHit(
      val parsed: CairoTime.ParsedReleaseDate,
      val countryCode: String,
      val note: String?,
    )

    val hits = mutableListOf<DigitalHit>()
    for (country in countryReleases) {
      val code = country.countryCode.trim().uppercase()
      for (entry in country.releaseDates) {
        // Strictly distinguish genuine Digital/VOD (type 4) from theatrical/physical/TV
        if (entry.type != TMDB_RELEASE_TYPE_DIGITAL) continue
        val parsed = CairoTime.parseReleaseDate(entry.releaseDate) ?: continue
        if (parsed.calendarDate.isBefore(fromDate) || parsed.calendarDate.isAfter(toDate)) continue
        hits.add(
          DigitalHit(
            parsed = parsed,
            countryCode = code,
            note = entry.note?.trim()?.takeIf { it.isNotEmpty() },
          ),
        )
      }
    }

    if (hits.isEmpty()) return null

    // Pick earliest verified global digital release (prefer actual timestamp if tied on calendar day)
    val sortedHits =
      hits.sortedWith(
        compareBy<DigitalHit> { it.parsed.calendarDate }
          .thenBy { it.parsed.isDateOnly }
          .thenBy { it.parsed.cairoDateTime?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE },
      )
    val earliest = sortedHits.first().parsed

    val distinctMarkets =
      hits
        .map { it.countryCode }
        .filter { it.isNotEmpty() }
        .distinct()
        .sorted()
    val distinctNotes =
      hits
        .mapNotNull { it.note }
        .distinct()
        .take(4)

    return RadarTitleItem(
      tmdbId = movie.id,
      mediaType = "movie",
      title = movie.displayTitle,
      overview = movie.overview.orEmpty(),
      posterPath = movie.posterPath,
      backdropPath = movie.backdropPath,
      releaseDateIso = earliest.isoDay,
      displayDate = earliest.formatDisplay(),
      relativeDate = earliest.formatRelative(today),
      isDateOnly = earliest.isDateOnly,
      voteAverage = movie.voteAverage,
      voteCount = movie.voteCount,
      popularity = movie.popularity,
      releaseKindLabel = if (earliest.calendarDate.isAfter(today)) "Upcoming Digital" else "Digital",
      marketsCount = distinctMarkets.size,
      marketCodes = distinctMarkets,
      sourceNotes = distinctNotes,
    )
  }

  /**
   * Filters a followed person's TMDB combined credits (excluding uncredited cameos, archive
   * footage, self/talk-show appearances, and one-off TV guest spots).
   */
  fun filterCreditsForFollow(
    cast: List<TmdbPersonCredit>,
    crew: List<TmdbPersonCredit>,
    roleFilter: String,
  ): List<Pair<TmdbPersonCredit, String>> {
    val validCast =
      cast
        .filter { !it.adult && (it.mediaType == "movie" || it.mediaType == "tv") }
        .filterNot(::isCameoOrSelfAppearance)
        .filterNot(::isOneOffTvGuest)
        .map { it to (it.character?.takeIf { c -> c.isNotBlank() }?.let { c -> "Cast · $c" } ?: "Cast") }

    val validCrew =
      crew
        .filter { !it.adult && (it.mediaType == "movie" || it.mediaType == "tv") }

    return when (roleFilter.lowercase()) {
      "acting" -> validCast
      "directing" -> validCrew.filter { it.job == "Director" }.map { it to "Director" }
      else -> {
        val creative =
          validCrew
            .filter { it.job in CREATIVE_CREW_JOBS }
            .map { it to (it.job ?: "Crew") }
        validCast + creative
      }
    }
  }

  /**
   * Merges and deduplicates titles across ALL followed people while preserving every followed
   * person's association and role on shared projects. Splits into Recent (last 365 days, newest
   * first) and Upcoming (after today in Cairo, soonest first).
   */
  fun mergeFollowingCredits(
    personCredits: List<Pair<FollowedPersonEntity, List<Pair<TmdbPersonCredit, String>>>>,
    today: LocalDate = CairoTime.todayCairo(),
    recentWindowDays: Long = 365L,
  ): FollowingFeedResult {
    data class MutableBucket(
      val credit: TmdbPersonCredit,
      val parsedDate: CairoTime.ParsedReleaseDate,
      val people: MutableList<FollowedCreditAssociation>,
    )

    val merged = LinkedHashMap<String, MutableBucket>()
    val earliestRecent = today.minusDays(recentWindowDays)

    for ((person, credits) in personCredits) {
      for ((credit, roleLabel) in credits) {
        val parsed = CairoTime.parseReleaseDate(credit.displayDate) ?: continue
        if (parsed.calendarDate.isBefore(earliestRecent)) continue

        val key = "${credit.mediaType}:${credit.id}"
        val assoc =
          FollowedCreditAssociation(
            personId = person.personId,
            name = person.name,
            profilePath = person.profilePath,
            roleLabel = roleLabel,
          )
        val bucket = merged[key]
        if (bucket == null) {
          merged[key] = MutableBucket(credit, parsed, mutableListOf(assoc))
        } else if (bucket.people.none { it.personId == person.personId }) {
          bucket.people.add(assoc)
        }
      }
    }

    val allItems =
      merged.values.map { bucket ->
        RadarTitleItem(
          tmdbId = bucket.credit.id,
          mediaType = bucket.credit.mediaType,
          title = bucket.credit.displayTitle,
          overview = bucket.credit.overview.orEmpty(),
          posterPath = bucket.credit.posterPath,
          backdropPath = bucket.credit.backdropPath,
          releaseDateIso = bucket.parsedDate.isoDay,
          displayDate = bucket.parsedDate.formatDisplay(),
          relativeDate = bucket.parsedDate.formatRelative(today),
          isDateOnly = bucket.parsedDate.isDateOnly,
          voteAverage = bucket.credit.voteAverage,
          voteCount = bucket.credit.voteCount,
          popularity = bucket.credit.popularity,
          releaseKindLabel = if (bucket.parsedDate.calendarDate.isAfter(today)) "Upcoming" else "Released",
          followedPeople = bucket.people.toList(),
        )
      }

    val upcoming =
      allItems
        .filter { item ->
          val d = CairoTime.parseReleaseDate(item.releaseDateIso)?.calendarDate
          d != null && d.isAfter(today)
        }.sortedWith(compareBy<RadarTitleItem> { it.releaseDateIso }.thenByDescending { it.popularity })

    val recent =
      allItems
        .filter { item ->
          val d = CairoTime.parseReleaseDate(item.releaseDateIso)?.calendarDate
          d != null && !d.isAfter(today)
        }.sortedWith(compareByDescending<RadarTitleItem> { it.releaseDateIso }.thenByDescending { it.popularity })

    return FollowingFeedResult(recent = recent, upcoming = upcoming)
  }

  private fun isCameoOrSelfAppearance(credit: TmdbPersonCredit): Boolean {
    val ch = credit.character?.trim()?.lowercase().orEmpty()
    if (ch.isEmpty()) return false
    if ("(uncredited)" in ch || "archive footage" in ch || "archival footage" in ch) return true
    val isSelf = ch == "self" || ch == "himself" || ch == "herself" || ch == "themselves" || ch.startsWith("self -")
    if (isSelf && (credit.mediaType != "tv" || (credit.episodeCount ?: 0) < 8)) return true
    return false
  }

  private fun isOneOffTvGuest(credit: TmdbPersonCredit): Boolean =
    credit.mediaType == "tv" && credit.episodeCount == 1 && credit.voteCount > 100
}

/**
 * Full Radar & Following repository with offline Room caching, pagination, worldwide Global
 * Digital Releases aggregation, and unlimited followed-people credit resolution.
 */
class RadarRepository(
  private val tmdbClient: FrameTmdbClient,
  private val cacheDao: RadarCacheDao,
) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
    }

  suspend fun fetchTrending(
    mediaFilter: String = "all", // "all" | "movie" | "tv"
    page: Int = 1,
  ): Result<RadarPageResult> =
    withContext(Dispatchers.IO) {
      val cacheKey = "trending:$mediaFilter:$page"
      val today = CairoTime.todayCairo()

      val networkResult =
        runCatching {
          val endpoint =
            when (mediaFilter) {
              "movie" -> "movie"
              "tv" -> "tv"
              else -> "all"
            }
          val resp = tmdbClient.getTrending(endpoint, "week", page).getOrThrow()
          val items =
            resp.results
              .filter { !it.adult && (it.mediaType == "movie" || it.mediaType == "tv" || mediaFilter != "all") }
              .map { m ->
                val type = m.mediaType ?: if (mediaFilter == "tv") "tv" else "movie"
                val parsed = CairoTime.parseReleaseDate(m.displayDate)
                RadarTitleItem(
                  tmdbId = m.id,
                  mediaType = type,
                  title = m.displayTitle,
                  overview = m.overview.orEmpty(),
                  posterPath = m.posterPath,
                  backdropPath = m.backdropPath,
                  releaseDateIso = parsed?.isoDay,
                  displayDate = parsed?.formatDisplay().orEmpty(),
                  relativeDate = parsed?.formatRelative(today).orEmpty(),
                  isDateOnly = parsed?.isDateOnly ?: true,
                  voteAverage = m.voteAverage,
                  voteCount = m.voteCount,
                  popularity = m.popularity,
                  releaseKindLabel = if (type == "tv") "TV Series" else "Movie",
                )
              }
          RadarPageResult(
            items = items,
            page = resp.page,
            totalPages = resp.totalPages.coerceAtMost(500),
          )
        }

      cacheOrFallback(cacheKey, networkResult)
    }

  suspend fun fetchReleases(
    upcoming: Boolean,
    mediaFilter: String = "all", // "all" | "movie" | "tv"
    page: Int = 1,
  ): Result<RadarPageResult> =
    withContext(Dispatchers.IO) {
      val today = CairoTime.todayCairo()
      val cacheKey = "releases:${if (upcoming) "upcoming" else "recent"}:$mediaFilter:$page:$today"

      val networkResult =
        runCatching {
          coroutineScope {
            val from = if (upcoming) today.plusDays(1) else today.minusDays(60)
            val to = if (upcoming) today.plusDays(180) else today

            val movieDeferred =
              if (mediaFilter == "all" || mediaFilter == "movie") {
                async {
                  tmdbClient.discoverMovies(
                    mapOf(
                      "page" to page.toString(),
                      "primary_release_date.gte" to from.toString(),
                      "primary_release_date.lte" to to.toString(),
                      "sort_by" to if (upcoming) "primary_release_date.asc" else "primary_release_date.desc",
                      "with_release_type" to if (upcoming) "2|3" else "2|3|4",
                    ),
                  )
                }
              } else {
                null
              }

            val tvDeferred =
              if (mediaFilter == "all" || mediaFilter == "tv") {
                async {
                  tmdbClient.discoverTv(
                    mapOf(
                      "page" to page.toString(),
                      "first_air_date.gte" to from.toString(),
                      "first_air_date.lte" to to.toString(),
                      "sort_by" to if (upcoming) "first_air_date.asc" else "first_air_date.desc",
                      "include_null_first_air_dates" to "false",
                    ),
                  )
                }
              } else {
                null
              }

            val movieResp = movieDeferred?.await()?.getOrNull()
            val tvResp = tvDeferred?.await()?.getOrNull()
            if (movieResp == null && tvResp == null) {
              movieDeferred?.await()?.getOrThrow()
              tvDeferred?.await()?.getOrThrow()
            }

            val combined = mutableListOf<RadarTitleItem>()
            movieResp?.results.orEmpty().forEach { m ->
              val parsed = CairoTime.parseReleaseDate(m.releaseDate) ?: return@forEach
              combined.add(
                RadarTitleItem(
                  tmdbId = m.id,
                  mediaType = "movie",
                  title = m.displayTitle,
                  overview = m.overview.orEmpty(),
                  posterPath = m.posterPath,
                  backdropPath = m.backdropPath,
                  releaseDateIso = parsed.isoDay,
                  displayDate = parsed.formatDisplay(),
                  relativeDate = parsed.formatRelative(today),
                  isDateOnly = parsed.isDateOnly,
                  voteAverage = m.voteAverage,
                  voteCount = m.voteCount,
                  popularity = m.popularity,
                  releaseKindLabel = if (upcoming) "Upcoming Film" else "New Film",
                ),
              )
            }
            tvResp?.results.orEmpty().forEach { tv ->
              val parsed = CairoTime.parseReleaseDate(tv.firstAirDate) ?: return@forEach
              combined.add(
                RadarTitleItem(
                  tmdbId = tv.id,
                  mediaType = "tv",
                  title = tv.displayTitle,
                  overview = tv.overview.orEmpty(),
                  posterPath = tv.posterPath,
                  backdropPath = tv.backdropPath,
                  releaseDateIso = parsed.isoDay,
                  displayDate = parsed.formatDisplay(),
                  relativeDate = parsed.formatRelative(today),
                  isDateOnly = parsed.isDateOnly,
                  voteAverage = tv.voteAverage,
                  voteCount = tv.voteCount,
                  popularity = tv.popularity,
                  releaseKindLabel = if (upcoming) "Upcoming Series" else "New Series",
                ),
              )
            }

            val sorted =
              if (upcoming) {
                combined.sortedWith(compareBy<RadarTitleItem> { it.releaseDateIso }.thenByDescending { it.popularity })
              } else {
                combined.sortedWith(compareByDescending<RadarTitleItem> { it.releaseDateIso }.thenByDescending { it.popularity })
              }

            val maxPages = maxOf(movieResp?.totalPages ?: 1, tvResp?.totalPages ?: 1).coerceAtMost(500)
            RadarPageResult(items = sorted, page = page, totalPages = maxPages)
          }
        }

      cacheOrFallback(cacheKey, networkResult)
    }

  /**
   * Worldwide Global Digital Releases (Recent or Upcoming) — never locked to a single market.
   *
   * Strategy:
   * 1. Queries TMDB `discover/movie` globally (no `region` parameter!) with `with_release_type=4`
   *    (Digital/VOD) and release_date bounds for the requested window, paginated.
   * 2. For every discovered candidate on that page, fetches `movie/{id}/release_dates` in parallel
   *    and runs `RadarAggregator.aggregateGlobalDigitalRelease` across ALL reported markets,
   *    verifying genuine `type == 4` (Digital) entries, deduplicating countries, preserving
   *    date-only dates, and converting actual timestamps to Africa/Cairo.
   * 3. Discloses TMDB coverage limitation honestly in `coverageNote`.
   */
  suspend fun fetchGlobalDigitalReleases(
    upcoming: Boolean = false,
    page: Int = 1,
  ): Result<RadarPageResult> =
    withContext(Dispatchers.IO) {
      val today = CairoTime.todayCairo()
      val fromDate = if (upcoming) today.plusDays(1) else today.minusDays(60)
      val toDate = if (upcoming) today.plusDays(120) else today
      val cacheKey = "global_digital:${if (upcoming) "upcoming" else "recent"}:$page:$today"

      val networkResult =
        runCatching {
          val discoverResp =
            tmdbClient.discoverMovies(
              mapOf(
                "page" to page.toString(),
                "with_release_type" to "4",
                "release_date.gte" to fromDate.toString(),
                "release_date.lte" to toDate.toString(),
                "sort_by" to if (upcoming) "release_date.asc" else "popularity.desc",
              ),
            ).getOrThrow()

          val verifiedItems =
            coroutineScope {
              discoverResp.results
                .filterNot { it.adult }
                .map { movie ->
                  async {
                    val releaseDates = tmdbClient.getMovieReleaseDates(movie.id).getOrNull()
                    if (releaseDates != null) {
                      RadarAggregator.aggregateGlobalDigitalRelease(
                        movie = movie,
                        countryReleases = releaseDates.results,
                        fromDate = fromDate,
                        toDate = toDate,
                        today = today,
                      )
                    } else {
                      null
                    }
                  }
                }.awaitAll()
                .filterNotNull()
            }

          val sorted =
            if (upcoming) {
              verifiedItems.sortedWith(compareBy<RadarTitleItem> { it.releaseDateIso }.thenByDescending { it.popularity })
            } else {
              verifiedItems.sortedWith(compareByDescending<RadarTitleItem> { it.releaseDateIso }.thenByDescending { it.popularity })
            }

          RadarPageResult(
            items = sorted,
            page = discoverResp.page,
            totalPages = discoverResp.totalPages.coerceAtMost(500),
            coverageNote =
              "Worldwide digital/VOD dates verified from TMDB release-date records across all reporting markets (timestamps displayed in Africa/Cairo; date-only entries preserved without timezone shift). Coverage reflects titles with Digital (type 4) entries submitted to TMDB.",
          )
        }

      cacheOrFallback(cacheKey, networkResult)
    }

  /**
   * Loads recent and upcoming qualifying works across EVERY followed person for the active profile.
   * Deduplicates shared titles while preserving all followed-person associations, with offline cache.
   */
  suspend fun fetchFollowingFeed(
    profileId: Long,
    followedPeople: List<FollowedPersonEntity>,
  ): Result<FollowingFeedResult> =
    withContext(Dispatchers.IO) {
      if (followedPeople.isEmpty()) {
        return@withContext Result.success(FollowingFeedResult(emptyList(), emptyList()))
      }

      val cacheKey = "following:$profileId:${followedPeople.map { "${it.personId}:${it.roleFilter}" }.sorted().joinToString(",")}"
      val today = CairoTime.todayCairo()

      val networkResult =
        runCatching {
          val fetched =
            coroutineScope {
              followedPeople.map { person ->
                async {
                  val detail = tmdbClient.getPersonDetails(person.personId).getOrThrow()
                  val credits =
                    RadarAggregator.filterCreditsForFollow(
                      cast = detail.combinedCredits?.cast.orEmpty(),
                      crew = detail.combinedCredits?.crew.orEmpty(),
                      roleFilter = person.roleFilter,
                    )
                  person to credits
                }
              }.awaitAll()
            }
          RadarAggregator.mergeFollowingCredits(fetched, today = today)
        }

      if (networkResult.isSuccess) {
        val payload = networkResult.getOrThrow()
        runCatching {
          cacheDao.put(RadarCacheEntity(cacheKey, json.encodeToString(payload), System.currentTimeMillis()))
        }
        Result.success(payload)
      } else {
        val cached = cacheDao.get(cacheKey)?.let { runCatching { json.decodeFromString<FollowingFeedResult>(it.payloadJson) }.getOrNull() }
        if (cached != null) {
          Result.success(cached.copy(fromCache = true))
        } else {
          networkResult
        }
      }
    }

  private suspend fun cacheOrFallback(
    cacheKey: String,
    result: Result<RadarPageResult>,
  ): Result<RadarPageResult> {
    if (result.isSuccess) {
      val page = result.getOrThrow()
      runCatching {
        cacheDao.put(RadarCacheEntity(cacheKey, json.encodeToString(page), System.currentTimeMillis()))
      }
      return Result.success(page)
    }
    val cached = cacheDao.get(cacheKey)?.let { runCatching { json.decodeFromString<RadarPageResult>(it.payloadJson) }.getOrNull() }
    return if (cached != null) {
      Result.success(cached.copy(fromCache = true))
    } else {
      result
    }
  }
}
