/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import app.gyrolet.mpvrx.network.awaitResponse
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class TmdbMissingKeyException : IOException("No TMDB key")

class TmdbOfflineException : IOException("Offline mode is on")

/** TMDB answered, but not with what was asked for. */
class TmdbHttpException(
  val code: Int,
  message: String,
) : IOException(message)

/** What to tell people when TMDB could not be asked. Causes they can do something about say what. */
fun tmdbProblem(error: Throwable?): String =
  when (error) {
    is TmdbMissingKeyException -> "Frame needs a free TMDB key for this. Add it in Settings → TMDB."
    is TmdbOfflineException -> "Offline mode is on. You can turn it off in Settings."
    is TmdbHttpException ->
      when (error.code) {
        401 -> "TMDB didn’t accept your key. Check it in Settings → TMDB."
        404 -> "TMDB no longer has this title."
        429 -> "TMDB is getting too many requests. Try again in a minute."
        else -> "TMDB has a problem right now (HTTP ${error.code}). Try again later."
      }
    is UnknownHostException, is ConnectException -> "There is no internet connection."
    is SocketTimeoutException -> "TMDB took too long to answer. Try again."
    else -> "TMDB didn’t answer. Check your connection and try again."
  }

@Serializable
data class TmdbPagedResponse<T>(
  val page: Int = 1,
  val results: List<T> = emptyList(),
  @SerialName("total_pages") val totalPages: Int = 1,
  @SerialName("total_results") val totalResults: Int = 0,
)

@Serializable
data class TmdbMediaSummary(
  val id: Int,
  @SerialName("media_type") val mediaType: String? = null,
  val title: String? = null,
  val name: String? = null,
  @SerialName("original_title") val originalTitle: String? = null,
  @SerialName("original_name") val originalName: String? = null,
  val overview: String? = null,
  @SerialName("poster_path") val posterPath: String? = null,
  @SerialName("backdrop_path") val backdropPath: String? = null,
  @SerialName("profile_path") val profilePath: String? = null,
  @SerialName("release_date") val releaseDate: String? = null,
  @SerialName("first_air_date") val firstAirDate: String? = null,
  @SerialName("vote_average") val voteAverage: Double = 0.0,
  @SerialName("vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
  @SerialName("known_for_department") val knownForDepartment: String? = null,
  val adult: Boolean = false,
) {
  val displayTitle: String get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: originalTitle ?: originalName ?: "Untitled"
  val displayDate: String? get() = releaseDate?.takeIf { it.isNotBlank() } ?: firstAirDate?.takeIf { it.isNotBlank() }
}

@Serializable
data class TmdbGenre(
  val id: Int,
  val name: String,
)

@Serializable
data class TmdbCastMember(
  val id: Int,
  val name: String,
  val character: String? = null,
  @SerialName("profile_path") val profilePath: String? = null,
  val order: Int = 999,
)

@Serializable
data class TmdbCrewMember(
  val id: Int,
  val name: String,
  val job: String? = null,
  val department: String? = null,
  @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
data class TmdbCredits(
  val cast: List<TmdbCastMember> = emptyList(),
  val crew: List<TmdbCrewMember> = emptyList(),
)

@Serializable
data class TmdbExternalIds(
  @SerialName("wikidata_id") val wikidataId: String? = null,
  @SerialName("imdb_id") val imdbId: String? = null,
)

@Serializable
data class TmdbReleaseDateEntry(
  val certification: String? = null,
  @SerialName("release_date") val releaseDate: String? = null,
  val type: Int = 0, // 1=Premiere, 2=Theatrical(limited), 3=Theatrical, 4=Digital, 5=Physical, 6=TV
  val note: String? = null,
)

@Serializable
data class TmdbCountryReleaseDates(
  @SerialName("iso_3166_1") val countryCode: String = "",
  @SerialName("release_dates") val releaseDates: List<TmdbReleaseDateEntry> = emptyList(),
)

@Serializable
data class TmdbReleaseDatesEnvelope(
  val id: Int? = null,
  val results: List<TmdbCountryReleaseDates> = emptyList(),
)

@Serializable
data class TmdbSeasonSummary(
  val id: Int = 0,
  val name: String = "",
  val overview: String? = null,
  @SerialName("season_number") val seasonNumber: Int = 0,
  @SerialName("episode_count") val episodeCount: Int = 0,
  @SerialName("air_date") val airDate: String? = null,
  @SerialName("poster_path") val posterPath: String? = null,
)

@Serializable
data class TmdbEpisodeDetail(
  val id: Int = 0,
  val name: String = "",
  val overview: String? = null,
  @SerialName("season_number") val seasonNumber: Int = 0,
  @SerialName("episode_number") val episodeNumber: Int = 0,
  @SerialName("air_date") val airDate: String? = null,
  val runtime: Int? = null,
  @SerialName("still_path") val stillPath: String? = null,
  @SerialName("vote_average") val voteAverage: Double = 0.0,
)

@Serializable
data class TmdbSeasonDetail(
  val id: Int = 0,
  val name: String = "",
  val overview: String? = null,
  @SerialName("season_number") val seasonNumber: Int = 0,
  @SerialName("poster_path") val posterPath: String? = null,
  val episodes: List<TmdbEpisodeDetail> = emptyList(),
)

/** The franchise a movie belongs to, as TMDB names it inside the movie's own record. */
@Serializable
data class TmdbCollectionRef(
  val id: Int,
  val name: String = "",
  @SerialName("poster_path") val posterPath: String? = null,
  @SerialName("backdrop_path") val backdropPath: String? = null,
)

@Serializable
data class TmdbCollectionDetail(
  val id: Int,
  val name: String = "",
  val overview: String? = null,
  @SerialName("poster_path") val posterPath: String? = null,
  @SerialName("backdrop_path") val backdropPath: String? = null,
  val parts: List<TmdbMediaSummary> = emptyList(),
)

@Serializable
private data class TmdbMovieCollectionOnly(
  @SerialName("belongs_to_collection") val collection: TmdbCollectionRef? = null,
)

@Serializable
data class TmdbMovieDetail(
  val id: Int,
  val title: String = "",
  val tagline: String? = null,
  val overview: String? = null,
  @SerialName("poster_path") val posterPath: String? = null,
  @SerialName("backdrop_path") val backdropPath: String? = null,
  @SerialName("release_date") val releaseDate: String? = null,
  val runtime: Int? = null,
  @SerialName("vote_average") val voteAverage: Double = 0.0,
  @SerialName("vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val status: String? = null,
  val genres: List<TmdbGenre> = emptyList(),
  val credits: TmdbCredits? = null,
  @SerialName("external_ids") val externalIds: TmdbExternalIds? = null,
  @SerialName("release_dates") val releaseDates: TmdbReleaseDatesEnvelope? = null,
  val recommendations: TmdbPagedResponse<TmdbMediaSummary>? = null,
  @SerialName("belongs_to_collection") val collection: TmdbCollectionRef? = null,
  /**
   * Written when Frame stores the record. Copies cached before 1.2.0 read back as 0: they dropped the
   * franchise, so their missing [collection] does not mean the movie has none.
   */
  @SerialName("frame_detail_version") val storedVersion: Int = 0,
) {
  val knowsCollection: Boolean get() = storedVersion >= MOVIE_DETAIL_VERSION

  companion object {
    const val MOVIE_DETAIL_VERSION = 1
  }
}

@Serializable
data class TmdbTvDetail(
  val id: Int,
  val name: String = "",
  val tagline: String? = null,
  val overview: String? = null,
  @SerialName("poster_path") val posterPath: String? = null,
  @SerialName("backdrop_path") val backdropPath: String? = null,
  @SerialName("first_air_date") val firstAirDate: String? = null,
  @SerialName("last_air_date") val lastAirDate: String? = null,
  @SerialName("number_of_seasons") val numberOfSeasons: Int = 0,
  @SerialName("number_of_episodes") val numberOfEpisodes: Int = 0,
  @SerialName("vote_average") val voteAverage: Double = 0.0,
  @SerialName("vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val status: String? = null,
  val genres: List<TmdbGenre> = emptyList(),
  val seasons: List<TmdbSeasonSummary> = emptyList(),
  val credits: TmdbCredits? = null,
  @SerialName("external_ids") val externalIds: TmdbExternalIds? = null,
  val recommendations: TmdbPagedResponse<TmdbMediaSummary>? = null,
)

@Serializable
data class TmdbPersonCredit(
  val id: Int,
  @SerialName("media_type") val mediaType: String = "movie",
  val title: String? = null,
  val name: String? = null,
  val overview: String? = null,
  @SerialName("poster_path") val posterPath: String? = null,
  @SerialName("backdrop_path") val backdropPath: String? = null,
  @SerialName("release_date") val releaseDate: String? = null,
  @SerialName("first_air_date") val firstAirDate: String? = null,
  @SerialName("vote_average") val voteAverage: Double = 0.0,
  @SerialName("vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val character: String? = null,
  val job: String? = null,
  val department: String? = null,
  @SerialName("episode_count") val episodeCount: Int? = null,
  val adult: Boolean = false,
) {
  val displayTitle: String get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Untitled"
  val displayDate: String? get() = releaseDate?.takeIf { it.isNotBlank() } ?: firstAirDate?.takeIf { it.isNotBlank() }
}

@Serializable
data class TmdbCombinedCredits(
  val cast: List<TmdbPersonCredit> = emptyList(),
  val crew: List<TmdbPersonCredit> = emptyList(),
)

@Serializable
data class TmdbPersonDetail(
  val id: Int,
  val name: String = "",
  val biography: String? = null,
  val birthday: String? = null,
  val deathday: String? = null,
  @SerialName("place_of_birth") val placeOfBirth: String? = null,
  @SerialName("known_for_department") val knownForDepartment: String? = null,
  @SerialName("profile_path") val profilePath: String? = null,
  val popularity: Double = 0.0,
  @SerialName("combined_credits") val combinedCredits: TmdbCombinedCredits? = null,
  @SerialName("external_ids") val externalIds: TmdbExternalIds? = null,
)

@Serializable
data class TmdbWatchProviderItem(
  @SerialName("provider_id") val providerId: Int = 0,
  @SerialName("provider_name") val providerName: String = "",
  @SerialName("logo_path") val logoPath: String? = null,
)

@Serializable
data class TmdbCountryWatchProviders(
  val flatrate: List<TmdbWatchProviderItem> = emptyList(),
  val rent: List<TmdbWatchProviderItem> = emptyList(),
  val buy: List<TmdbWatchProviderItem> = emptyList(),
  val free: List<TmdbWatchProviderItem> = emptyList(),
)

@Serializable
data class TmdbWatchProvidersResponse(
  val id: Int = 0,
  val results: Map<String, TmdbCountryWatchProviders> = emptyMap(),
)

class FrameTmdbClient(
  private val httpClient: OkHttpClient,
  private val preferences: FramePreferences,
  private val cache: com.a67med.frame.data.RadarCacheDao,
) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
      isLenient = true
    }

  private val concurrencyGate = Semaphore(MAX_CONCURRENT_REQUESTS)

  fun hasApiKey(): Boolean = preferences.tmdbApiKey.get().trim().isNotEmpty()

  suspend fun searchMovies(
    query: String,
    year: Int? = null,
    page: Int = 1,
  ): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get(
      "search/movie",
      buildMap {
        put("query", query)
        put("include_adult", "false")
        put("page", page.toString())
        if (year != null) put("year", year.toString())
      },
    )

  suspend fun searchTv(
    query: String,
    year: Int? = null,
    page: Int = 1,
  ): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get(
      "search/tv",
      buildMap {
        put("query", query)
        put("include_adult", "false")
        put("page", page.toString())
        if (year != null) put("first_air_date_year", year.toString())
      },
    )

  suspend fun searchMulti(
    query: String,
    page: Int = 1,
  ): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get(
      "search/multi",
      mapOf(
        "query" to query,
        "include_adult" to "false",
        "page" to page.toString(),
      ),
    )

  suspend fun searchPeople(
    query: String,
    page: Int = 1,
  ): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get(
      "search/person",
      mapOf(
        "query" to query,
        "include_adult" to "false",
        "page" to page.toString(),
      ),
    )

  suspend fun getTrending(
    mediaType: String, // "all", "movie", "tv", "person"
    timeWindow: String = "week",
    page: Int = 1,
  ): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get(
      "trending/$mediaType/$timeWindow",
      mapOf("page" to page.toString()),
    )

  suspend fun discoverMovies(params: Map<String, String>): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get("discover/movie", params + ("include_adult" to "false"))

  suspend fun discoverTv(params: Map<String, String>): Result<TmdbPagedResponse<TmdbMediaSummary>> =
    get("discover/tv", params + ("include_adult" to "false"))

  suspend fun rottenTomatoesMovie(tmdbId: Int, wikidataId: String): String? = withContext(Dispatchers.IO) {
    if (!wikidataId.matches(Regex("Q[1-9][0-9]{0,14}"))) return@withContext null
    val key = "detail:rt:$tmdbId:$wikidataId"
    val stored = cache.get(key)?.takeIf { System.currentTimeMillis() - it.updatedAt in 0..2_592_000_000L }
    val pathFormat = Regex("m/[a-z0-9_-]+")
    val path = stored?.payloadJson?.takeIf(pathFormat::matches) ?: run {
      if (preferences.offlineModeOnly.get()) return@withContext null
      // Wikidata's individual claims API avoids pulling the full film entity with all translations.
      suspend fun identifiers(property: String): Set<String> {
        val url = "https://www.wikidata.org/w/api.php?action=wbgetclaims&format=json&entity=$wikidataId&property=$property"
        val req = Request.Builder().url(url).header("User-Agent", "Frame Android (github.com/A67med/Frame-Mobile)").build()
        return httpClient.newCall(req).awaitResponse().use { response ->
          if (!response.isSuccessful) throw IOException("Film identifiers unavailable")
          val claims = org.json.JSONObject(response.body.string()).optJSONObject("claims")?.optJSONArray(property)
          buildSet {
            if (claims != null) for (i in 0 until claims.length()) {
              val claim = claims.getJSONObject(i)
              if (claim.optString("rank") == "deprecated") continue
              claim.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value")
                ?.takeIf(String::isNotBlank)?.let(::add)
            }
          }
        }
      }
      try {
        if (identifiers("P4947") != setOf(tmdbId.toString())) return@withContext null
        val slug = identifiers("P1258").singleOrNull()?.takeIf(pathFormat::matches) ?: return@withContext null
        cache.put(com.a67med.frame.data.RadarCacheEntity(key, slug, System.currentTimeMillis()))
        cache.trimDetails()
        slug
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        return@withContext null
      }
    }
    "https://www.rottentomatoes.com/$path"
  }

  suspend fun getMovieDetails(tmdbId: Int): Result<TmdbMovieDetail> =
    cachedDetail<TmdbMovieDetail>(
      "movie/$tmdbId",
      mapOf("append_to_response" to "credits,release_dates,external_ids,recommendations"),
    ) { it.copy(storedVersion = TmdbMovieDetail.MOVIE_DETAIL_VERSION) }

  /** Only the franchise of a movie, for libraries matched before Frame stored it. */
  suspend fun getMovieCollection(tmdbId: Int): Result<TmdbCollectionRef?> =
    get<TmdbMovieCollectionOnly>("movie/$tmdbId").map { it.collection }

  suspend fun getCollection(collectionId: Int): Result<TmdbCollectionDetail> = cachedDetail("collection/$collectionId")

  suspend fun getTvDetails(tmdbId: Int): Result<TmdbTvDetail> =
    cachedDetail(
      "tv/$tmdbId",
      mapOf("append_to_response" to "credits,external_ids,recommendations"),
    )

  suspend fun getTvSeason(
    seriesId: Int,
    seasonNumber: Int,
  ): Result<TmdbSeasonDetail> = cachedDetail("tv/$seriesId/season/$seasonNumber")

  suspend fun getPersonDetails(personId: Int): Result<TmdbPersonDetail> =
    cachedDetail(
      "person/$personId",
      mapOf("append_to_response" to "combined_credits,external_ids"),
    )

  suspend fun getMovieReleaseDates(movieId: Int): Result<TmdbReleaseDatesEnvelope> =
    get("movie/$movieId/release_dates")

  suspend fun getWatchProviders(
    mediaType: String,
    tmdbId: Int,
  ): Result<TmdbWatchProvidersResponse> = get("$mediaType/$tmdbId/watch/providers")

  private suspend inline fun <reified T> cachedDetail(
    path: String,
    params: Map<String, String> = emptyMap(),
    forceRefresh: Boolean = false,
    prepare: (T) -> T = { it },
  ): Result<T> {
    val key = "detail:${preferences.tmdbLanguage.get()}:$path"
    val now = System.currentTimeMillis()
    val freshSince = now - DETAIL_FRESH_TTL_MS
    if (!forceRefresh) {
      val fresh = cache.get(key)?.takeIf { it.updatedAt >= freshSince }
      if (fresh != null) {
        val decoded = runCatching { json.decodeFromString<T>(fresh.payloadJson) }
        if (decoded.isSuccess) return decoded
      }
    }
    val result = get<T>(path, params).map(prepare)
    kotlinx.coroutines.currentCoroutineContext().ensureActive()
    val fetchedAt = System.currentTimeMillis()
    val since = fetchedAt - 30L * 24 * 60 * 60 * 1000
    if (result.isSuccess) {
      val value = result.getOrThrow()
      runCatching {
        cache.put(com.a67med.frame.data.RadarCacheEntity(key, json.encodeToString(value), fetchedAt))
        cache.prune(since)
        cache.trimDetails()
      }
      return result
    }
    val entry = cache.get(key)?.takeIf { it.updatedAt >= since } ?: return result
    return runCatching { json.decodeFromString<T>(entry.payloadJson) }.takeIf { it.isSuccess } ?: result
  }

  private suspend inline fun <reified T> get(
    path: String,
    queryParams: Map<String, String> = emptyMap(),
  ): Result<T> =
    withContext(Dispatchers.IO) {
      if (preferences.offlineModeOnly.get()) {
        return@withContext Result.failure(TmdbOfflineException())
      }
      val key = preferences.tmdbApiKey.get().trim()
      if (key.isEmpty()) {
        return@withContext Result.failure(TmdbMissingKeyException())
      }
      if (key.any { it < ' ' || it > '~' || it == '\r' || it == '\n' }) {
        return@withContext Result.failure(IOException("Invalid TMDB API key format."))
      }

      val request =
        runCatching {
          val isBearerToken = key.length > 48 || key.startsWith("eyJ")
          val urlBuilder = "$BASE_URL/$path".toHttpUrl().newBuilder()
          if (!isBearerToken) {
            urlBuilder.addQueryParameter("api_key", key)
          }
          val lang = preferences.tmdbLanguage.get().trim().ifEmpty { "en-US" }
          if ("language" !in queryParams) {
            urlBuilder.addQueryParameter("language", lang)
          }
          queryParams.forEach { (k, v) ->
            if (v.isNotEmpty()) urlBuilder.addQueryParameter(k, v)
          }

          val requestBuilder =
            Request
              .Builder()
              .url(urlBuilder.build())
              .header("Accept", "application/json")
          if (isBearerToken) {
            requestBuilder.header("Authorization", "Bearer $key")
          }
          requestBuilder.build()
        }.getOrElse { error ->
          return@withContext Result.failure(IOException("Invalid TMDB request configuration.", error))
        }

      runCatching {
        var attempt = 0
        while (true) {
          attempt++
          var retryAfterSec: Long? = null
          val result: T? =
            concurrencyGate.withPermit {
              httpClient.newCall(request).awaitResponse().use { response ->
                if (response.code == 429 && attempt <= 2) {
                  retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 5L) ?: 1L
                  return@use null
                }
                if (!response.isSuccessful) {
                  val msg =
                    when (response.code) {
                      401 -> "Invalid TMDB API key or token (HTTP 401)."
                      404 -> "TMDB resource not found (HTTP 404)."
                      else -> "TMDB request failed (HTTP ${response.code})."
                    }
                  throw TmdbHttpException(response.code, msg)
                }
                val body = response.body.string()
                json.decodeFromString<T>(body)
              }
            }
          val waitSec = retryAfterSec
          if (waitSec != null) {
            delay(waitSec * 1_000L)
            continue
          }
          if (result != null) return@runCatching result
        }
        @Suppress("UNREACHABLE_CODE")
        throw IOException("Unreachable")
      }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

  fun currentLanguage(): String = preferences.tmdbLanguage.get().trim().ifEmpty { "en-US" }

  companion object {
    private const val BASE_URL = "https://api.themoviedb.org/3"
    private const val MAX_CONCURRENT_REQUESTS = 6
    private const val DETAIL_FRESH_TTL_MS = 30L * 60L * 1000L

    fun posterUrl(
      path: String?,
      size: String = "w342",
    ): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/$size$it" }

    fun backdropUrl(
      path: String?,
      size: String = "w780",
    ): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/$size$it" }

    fun profileUrl(
      path: String?,
      size: String = "w342",
    ): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/$size$it" }

    fun stillUrl(
      path: String?,
      size: String = "w300",
    ): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/$size$it" }
  }
}
