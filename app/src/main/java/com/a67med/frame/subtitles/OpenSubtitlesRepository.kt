/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import app.gyrolet.mpvrx.network.awaitResponse
import app.gyrolet.mpvrx.repository.subtitle.readSubtitleBytes
import android.net.Uri
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleFileStore
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleProvider
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchRequest
import app.gyrolet.mpvrx.repository.subtitle.SubtitleProvider
import com.a67med.frame.core.FramePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Standard 64-bit OpenSubtitles moviehash algorithm (file size + first 64 KiB + last 64 KiB
 * summed as unsigned 64-bit little-endian words, formatted as 16 lowercase hex chars).
 */
object OpenSubtitlesHash {
  private const val HASH_CHUNK_SIZE = 65_536

  fun compute(file: File): String? {
    if (!file.isFile) return null
    val size = file.length()
    if (size < HASH_CHUNK_SIZE) return null
    return runCatching {
      RandomAccessFile(file, "r").use { raf ->
        val head = ByteArray(HASH_CHUNK_SIZE)
        val tail = ByteArray(HASH_CHUNK_SIZE)
        raf.seek(0)
        raf.readFully(head)
        raf.seek(size - HASH_CHUNK_SIZE)
        raf.readFully(tail)
        computeFromChunks(size, head, tail)
      }
    }.getOrNull()
  }

  fun computeFromChunks(
    fileSize: Long,
    headChunk: ByteArray,
    tailChunk: ByteArray,
  ): String {
    var hash = fileSize
    hash += sumLittleEndianLongs(headChunk)
    hash += sumLittleEndianLongs(tailChunk)
    return "%016x".format(Locale.US, hash)
  }

  private fun sumLittleEndianLongs(bytes: ByteArray): Long {
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    var sum = 0L
    val count = bytes.size / 8
    repeat(count) {
      sum += buffer.long
    }
    return sum
  }
}

@Serializable
private data class OsV1SearchResponse(
  val data: List<OsV1SubtitleItem> = emptyList(),
)

@Serializable
private data class OsV1SubtitleItem(
  val id: String = "",
  val attributes: OsV1Attributes = OsV1Attributes(),
)

@Serializable
private data class OsV1Attributes(
  val language: String? = null,
  @SerialName("download_count") val downloadCount: Int = 0,
  @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
  val release: String? = null,
  @SerialName("moviehash_match") val moviehashMatch: Boolean = false,
  @SerialName("from_trusted") val fromTrusted: Boolean = false,
  @SerialName("ai_translated") val aiTranslated: Boolean = false,
  @SerialName("machine_translated") val machineTranslated: Boolean = false,
  val files: List<OsV1File> = emptyList(),
)

@Serializable
private data class OsV1File(
  @SerialName("file_id") val fileId: Int = 0,
  @SerialName("file_name") val fileName: String? = null,
)

@Serializable
private data class OsV1LoginResponse(
  val token: String = "",
  @SerialName("base_url") val baseUrl: String? = null,
)

@Serializable
private data class OsV1DownloadResponse(
  val link: String = "",
  @SerialName("file_name") val fileName: String? = null,
  val remaining: Int? = null,
  val message: String? = null,
)

@Serializable
private data class OsV3Response(
  val subtitles: List<OsV3Entry> = emptyList(),
)

@Serializable
private data class OsV3Entry(
  val id: String = "",
  val url: String = "",
  val lang: String = "",
  val m: String? = null,
  @SerialName("SubFormat") val subFormat: String? = null,
  val encoding: String? = null,
)

/**
 * Modular OpenSubtitles provider integrated cleanly into mpvRx's OnlineSubtitleOrchestrator.
 *
 * - Uses official OpenSubtitles REST API v1 when the user configures an OpenSubtitles API key
 *   (and optional username/password login for higher download quotas).
 * - Falls back gracefully to OpenSubtitles V3 public lookup when an IMDb ID is available and
 *   fallback is enabled, without requiring embedded credentials or secrets.
 * - Supports Arabic (`ar`/`ara`) and multi-language filtering from SubtitlesPreferences.
 */
@Serializable
private data class OsV1LoginRequest(
  val username: String,
  val password: String,
)

class OpenSubtitlesRepository(
  private val httpClient: OkHttpClient,
  private val framePreferences: FramePreferences,
  private val subtitlesPreferences: SubtitlesPreferences,
  private val fileStore: OnlineSubtitleFileStore,
) : OnlineSubtitleProvider {
  override val provider: SubtitleProvider = SubtitleProvider.OPENSUBTITLES

  private val authenticatedClient =
    httpClient
      .newBuilder()
      .followRedirects(false)
      .followSslRedirects(false)
      .callTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
      .build()

  private val searchCacheLock = Any()
  private val searchCache = LinkedHashMap<String, Pair<Long, List<OnlineSubtitle>>>(32, 0.75f, true)

  @Volatile
  private var v1BaseUrl: String = DEFAULT_V1_BASE

  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
      isLenient = true
    }

  override suspend fun search(request: OnlineSubtitleSearchRequest): Result<List<OnlineSubtitle>> =
    withContext(Dispatchers.IO) {
      if (framePreferences.offlineModeOnly.get()) {
        return@withContext Result.failure(IOException("Offline mode is enabled"))
      }

      val apiKey = framePreferences.openSubtitlesApiKey.get().trim()
      val preferredLangs =
        subtitlesPreferences.subtitleSearchLanguages
          .get()
          .map { normalizeIso6391(it) }
          .filter { it.isNotEmpty() }
          .distinct()
          .ifEmpty { listOf("ar", "en") }

      val cacheKey =
        listOf(
          request.movieHash.orEmpty(),
          request.imdbId.orEmpty(),
          request.tmdbId?.toString().orEmpty(),
          request.query.trim().lowercase(Locale.US),
          request.year.orEmpty(),
          request.season?.toString().orEmpty(),
          request.episode?.toString().orEmpty(),
          preferredLangs.joinToString(","),
          apiKey.isNotEmpty().toString(),
        ).joinToString("|")
      val now = System.currentTimeMillis()
      synchronized(searchCacheLock) {
        searchCache[cacheKey]?.takeIf { now - it.first < SEARCH_CACHE_TTL_MS }?.second
      }?.let { return@withContext Result.success(it) }

      val finalResult =
        run {
          if (apiKey.isNotEmpty()) {
            val v1Result =
              searchOfficialV1(request, apiKey, preferredLangs).let { byId ->
                // Not every subtitle is filed under the right movie. Many more can be found by name.
                val hasId = request.imdbId != null || request.tmdbId != null
                if (hasId && request.query.isNotBlank() && byId.getOrNull()?.isEmpty() == true) {
                  searchOfficialV1(request.copy(imdbId = null, tmdbId = null), apiKey, preferredLangs)
                } else {
                  byId
                }
              }
            if (v1Result.isSuccess && v1Result.getOrNull().orEmpty().isNotEmpty()) {
              return@run v1Result
            }
            if (!framePreferences.enableOpenSubtitlesV3Fallback.get() || request.imdbId.isNullOrBlank()) {
              return@run v1Result
            }
          }

          if (framePreferences.enableOpenSubtitlesV3Fallback.get() && !request.imdbId.isNullOrBlank()) {
            return@run searchPublicV3(request, preferredLangs)
          }

          if (apiKey.isEmpty()) {
            return@run Result.failure(
              MissingSubtitleKeyException("OpenSubtitles only knows this video by its name. To search by name, add your free OpenSubtitles API key in Settings."),
            )
          }
          Result.success(emptyList())
        }

      finalResult.getOrNull()?.takeIf { it.isNotEmpty() }?.let { results ->
        synchronized(searchCacheLock) {
          searchCache[cacheKey] = System.currentTimeMillis() to results
          while (searchCache.size > MAX_SEARCH_CACHE_ENTRIES) {
            val oldest = searchCache.entries.iterator().next().key
            searchCache.remove(oldest)
          }
        }
      }
      finalResult
    }

  override suspend fun download(
    subtitle: OnlineSubtitle,
    mediaTitle: String,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      if (framePreferences.offlineModeOnly.get()) return@withContext Result.failure(IOException("Offline mode is enabled"))
      val fileId = subtitle.metadata[META_FILE_ID]?.toIntOrNull()
      if (fileId != null) {
        val apiKey = framePreferences.openSubtitlesApiKey.get().trim()
        if (apiKey.isEmpty()) {
          return@withContext Result.failure(MissingSubtitleKeyException("Your OpenSubtitles API key is needed to download this subtitle."))
        }
        val linkResult = resolveV1DownloadLink(apiKey, fileId)
        val link = linkResult.getOrElse { return@withContext Result.failure(it) }
        return@withContext downloadSubtitleUrl(link, subtitle.copy(url = link), mediaTitle)
      }

      if (subtitle.url.isBlank()) {
        return@withContext Result.failure(IOException("Subtitle download URL is missing."))
      }
      downloadSubtitleUrl(subtitle.url, subtitle, mediaTitle)
    }

  private suspend fun searchOfficialV1(
    request: OnlineSubtitleSearchRequest,
    apiKey: String,
    preferredLangs: List<String>,
  ): Result<List<OnlineSubtitle>> =
    runCatching {
      val base = v1BaseUrl
      val urlBuilder = "$base/subtitles".toHttpUrl().newBuilder()
      // OpenSubtitles API v1 returns HTTP 301 unless query params are alphabetically sorted and lowercased.
      val params = sortedMapOf<String, String>()
      if (request.episode != null) params["episode_number"] = request.episode.toString()
      // The ids of an episode are those of its show, and OpenSubtitles tells the two apart.
      val parent = if (request.season != null && request.episode != null) "parent_" else ""
      val numericImdb = request.imdbId?.removePrefix("tt")?.toIntOrNull()
      when {
        numericImdb != null -> params["${parent}imdb_id"] = numericImdb.toString()
        request.tmdbId != null -> params["${parent}tmdb_id"] = request.tmdbId.toString()
        else -> {
          if (request.query.isNotBlank()) params["query"] = request.query.trim().lowercase(Locale.US)
          if (request.year != null && parent.isEmpty()) params["year"] = request.year
        }
      }
      if (preferredLangs.isNotEmpty()) {
        params["languages"] = preferredLangs.map { it.lowercase(Locale.US) }.distinct().sorted().joinToString(",")
      }
      if (!request.movieHash.isNullOrBlank()) {
        params["moviehash"] = request.movieHash.trim().lowercase(Locale.US)
      }
      if (request.season != null) params["season_number"] = request.season.toString()
      params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

      val reqBuilder =
        Request
          .Builder()
          .url(urlBuilder.build())
          .header("Api-Key", apiKey)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/json")

      authorizedRequest(reqBuilder.build(), apiKey).use { response ->
        when (response.code) {
          401, 403 -> throw IOException("OpenSubtitles authentication failed (HTTP ${response.code}). Check your API key or login.")
          429 -> throw IOException("OpenSubtitles rate limit reached. Try again shortly.")
        }
        if (!response.isSuccessful) {
          throw IOException("OpenSubtitles search failed (HTTP ${response.code}).")
        }
        val parsed = json.decodeFromString<OsV1SearchResponse>(response.body.string())
        parsed.data.mapNotNull { item ->
          val file = item.attributes.files.firstOrNull() ?: return@mapNotNull null
          val langCode = normalizeIso6391(item.attributes.language.orEmpty())
          val release = item.attributes.release?.takeIf { it.isNotBlank() }
          val fileName = file.fileName?.takeIf { it.isNotBlank() } ?: release ?: "subtitle_${file.fileId}.srt"
          OnlineSubtitle(
            provider = SubtitleProvider.OPENSUBTITLES,
            id = "osv1:${item.id}:${file.fileId}",
            url = "opensubtitles://file/${file.fileId}",
            fileName = fileName,
            release = release,
            displayName = release ?: fileName,
            displayLanguage = displayLanguageName(langCode),
            language = langCode,
            source = "OpenSubtitles API",
            format = fileName.substringAfterLast('.', "srt").lowercase(Locale.US),
            downloadCount = item.attributes.downloadCount,
            isHashMatch = item.attributes.moviehashMatch,
            isHearingImpaired = item.attributes.hearingImpaired,
            metadata =
              mapOf(
                META_FILE_ID to file.fileId.toString(),
                AI_KEY to (item.attributes.aiTranslated || item.attributes.machineTranslated).toString(),
              ),
          )
        }
      }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

  private suspend fun searchPublicV3(
    request: OnlineSubtitleSearchRequest,
    preferredLangs: List<String>,
  ): Result<List<OnlineSubtitle>> =
    runCatching {
      val imdbId = request.imdbId?.trim().orEmpty()
      if (!Regex("tt[0-9]{7,12}").matches(imdbId)) return@runCatching emptyList()

      val path =
        if (request.season != null && request.episode != null) {
          "series/$imdbId:${request.season}:${request.episode}.json"
        } else if (request.episode != null) {
          "series/$imdbId:1:${request.episode}.json"
        } else {
          "movie/$imdbId.json"
        }
      val url = "https://opensubtitles-v3.strem.io/subtitles/$path"
      val httpReq =
        Request
          .Builder()
          .url(url)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/json")
          .build()

      httpClient.newCall(httpReq).awaitResponse().use { response ->
        if (!response.isSuccessful) {
          throw IOException("OpenSubtitles V3 lookup failed (HTTP ${response.code}).")
        }
        val parsed = json.decodeFromString<OsV3Response>(response.body.string())
        val langFilter = preferredLangs.toSet()
        parsed.subtitles
          .filter { it.url.startsWith("https://") || it.url.startsWith("http://") }
          .map { entry ->
            val iso1 = normalizeIso6391(entry.lang)
            val format = entry.subFormat?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: "srt"
            OnlineSubtitle(
              provider = SubtitleProvider.OPENSUBTITLES,
              id = "osv3:${entry.id}",
              url = entry.url,
              fileName = "${entry.id}.$format",
              release = entry.m,
              displayName = entry.m?.takeIf { it.isNotBlank() } ?: "${displayLanguageName(iso1)} subtitle ${entry.id}",
              displayLanguage = displayLanguageName(iso1),
              language = iso1,
              source = "OpenSubtitles",
              format = format,
              encoding = entry.encoding,
            )
          }.filter { sub ->
            langFilter.isEmpty() || sub.language in langFilter
          }
      }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

  private suspend fun resolveV1DownloadLink(
    apiKey: String,
    fileId: Int,
  ): Result<String> =
    runCatching {
      val base = v1BaseUrl
      val body = """{"file_id":$fileId}""".toRequestBody("application/json".toMediaType())
      val reqBuilder =
        Request
          .Builder()
          .url("$base/download")
          .post(body)
          .header("Api-Key", apiKey)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/json")

      authorizedRequest(reqBuilder.build(), apiKey).use { response ->
        when (response.code) {
          401, 403 -> throw IOException("OpenSubtitles authorization required (HTTP ${response.code}).")
          406 -> throw IOException("You have downloaded as many subtitles as OpenSubtitles allows today. With an account, set up in Settings → OpenSubtitles, you can download more.")
          429 -> throw IOException("OpenSubtitles rate limit reached. Please wait a moment.")
        }
        if (!response.isSuccessful) {
          throw IOException("OpenSubtitles download request failed (HTTP ${response.code}).")
        }
        val parsed = json.decodeFromString<OsV1DownloadResponse>(response.body.string())
        if (parsed.link.isBlank()) {
          throw IOException(parsed.message ?: "OpenSubtitles did not return a download link.")
        }
        parsed.link
      }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

  private val authMutex = kotlinx.coroutines.sync.Mutex()

  private fun normalizeAllowedV1Base(raw: String?): String? {
    val trimmed = raw?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
    val candidate =
      when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        "://" in trimmed -> return null
        else -> "https://$trimmed"
      }
    val parsed = runCatching { candidate.toHttpUrl() }.getOrNull() ?: return null
    if (!parsed.isHttps || !isTrustedOpenSubtitlesHost(parsed.host)) return null
    val path = parsed.encodedPath.trimEnd('/')
    return if (path.endsWith("/api/v1")) candidate else "$candidate/api/v1"
  }

  private fun isTrustedOpenSubtitlesHost(host: String): Boolean {
    val lower = host.lowercase(Locale.US)
    return lower == "api.opensubtitles.com" ||
      lower == "vip-api.opensubtitles.com" ||
      lower.endsWith(".opensubtitles.com")
  }

  private suspend fun executeWithAllowlistedRedirect(request: Request): okhttp3.Response {
    var current = request
    repeat(2) { hop ->
      val response = authenticatedClient.newCall(current).awaitResponse()
      if (response.code !in setOf(301, 302, 307, 308) || hop == 1) return response
      val location = response.header("Location")?.takeIf { it.isNotBlank() } ?: return response
      val resolved = current.url.resolve(location) ?: return response
      if (!resolved.isHttps || !isTrustedOpenSubtitlesHost(resolved.host)) return response
      response.close()
      current = current.newBuilder().url(resolved).build()
    }
    return authenticatedClient.newCall(current).awaitResponse()
  }

  private suspend fun authorizedRequest(request: Request, apiKey: String): okhttp3.Response {
    suspend fun executeWithRateLimitRetry(token: String?): okhttp3.Response {
      val signed = if (token == null) request else request.newBuilder().header("Authorization", "Bearer $token").build()
      val response = executeWithAllowlistedRedirect(signed)
      if (response.code != 429) return response
      val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 5L) ?: 2L
      response.close()
      kotlinx.coroutines.delay(retryAfterSec * 1_000L)
      return executeWithAllowlistedRedirect(signed)
    }

    val token = ensureJwtTokenIfConfigured(v1BaseUrl, apiKey)
    val first = executeWithRateLimitRetry(token)
    if (token == null || first.code !in setOf(401, 403)) return first
    first.close()
    val replacement = authMutex.withLock {
      if (framePreferences.openSubtitlesToken.get() == token) framePreferences.openSubtitlesToken.set("")
      ensureJwtTokenUnlocked(v1BaseUrl, apiKey)
    }
    return executeWithRateLimitRetry(replacement).also { response ->
      if (replacement != null && response.code in setOf(401, 403)) authMutex.withLock {
        if (framePreferences.openSubtitlesToken.get() == replacement) framePreferences.openSubtitlesToken.set("")
      }
    }
  }

  private suspend fun ensureJwtTokenIfConfigured(
    base: String,
    apiKey: String,
  ): String? = authMutex.withLock { ensureJwtTokenUnlocked(base, apiKey) }

  private suspend fun ensureJwtTokenUnlocked(
    base: String,
    apiKey: String,
  ): String? {
    val cached = framePreferences.openSubtitlesToken.get().trim()
    if (cached.isNotEmpty()) return cached
    val username = framePreferences.openSubtitlesUsername.get().trim()
    val password = framePreferences.openSubtitlesPassword.get()
    if (username.isEmpty() || password.isEmpty()) return null

    return runCatching {
      val payload =
        json.encodeToString(OsV1LoginRequest.serializer(), OsV1LoginRequest(username, password))
          .toRequestBody("application/json".toMediaType())
      val req =
        Request
          .Builder()
          .url("$base/login")
          .post(payload)
          .header("Api-Key", apiKey)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/json")
          .build()
      executeWithAllowlistedRedirect(req).use { resp ->
        if (!resp.isSuccessful) return@runCatching null
        val login = json.decodeFromString<OsV1LoginResponse>(resp.body.string())
        normalizeAllowedV1Base(login.baseUrl)?.let { v1BaseUrl = it }
        login.token.takeIf { it.isNotBlank() }?.also { framePreferences.openSubtitlesToken.set(it) }
      }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
  }

  private suspend fun downloadSubtitleUrl(
    url: String,
    subtitle: OnlineSubtitle,
    mediaTitle: String,
  ): Result<Uri> =
    runCatching {
      val req =
        Request
          .Builder()
          .url(url)
          .header("User-Agent", USER_AGENT)
          .build()
      val bytes =
        httpClient.newCall(req).awaitResponse().use { response ->
          if (!response.isSuccessful) throw IOException("Failed to download subtitle (HTTP ${response.code}).")
          response.body.readSubtitleBytes()
        }
      fileStore.save(
        bytes = bytes,
        subtitle = subtitle,
        mediaTitle = mediaTitle,
      )
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

  companion object {
    private const val DEFAULT_V1_BASE = "https://api.opensubtitles.com/api/v1"
    private val USER_AGENT = "FrameAndroid v" + app.gyrolet.mpvrx.BuildConfig.VERSION_NAME.substringBefore('-')
    private const val META_FILE_ID = "opensubtitles_file_id"

    private val ISO3_TO_ISO1 =
      mapOf(
        "ara" to "ar",
        "eng" to "en",
        "fre" to "fr",
        "fra" to "fr",
        "spa" to "es",
        "ger" to "de",
        "deu" to "de",
        "ita" to "it",
        "por" to "pt",
        "pob" to "pt",
        "rus" to "ru",
        "jpn" to "ja",
        "kor" to "ko",
        "chi" to "zh",
        "zho" to "zh",
        "tur" to "tr",
        "hin" to "hi",
        "dut" to "nl",
        "nld" to "nl",
        "pol" to "pl",
        "swe" to "sv",
        "ukr" to "uk",
      )

    private const val SEARCH_CACHE_TTL_MS = 5L * 60L * 1000L
    private const val MAX_SEARCH_CACHE_ENTRIES = 32

    fun normalizeIso6391(raw: String): String {
      val clean = raw.trim().lowercase(Locale.US).substringBefore('-').substringBefore('_')
      return ISO3_TO_ISO1[clean] ?: clean.take(2)
    }

    fun displayLanguageName(iso1: String): String =
      when (iso1.lowercase(Locale.US)) {
        "ar" -> "Arabic"
        "en" -> "English"
        "fr" -> "French"
        "es" -> "Spanish"
        "de" -> "German"
        "it" -> "Italian"
        "pt" -> "Portuguese"
        "ru" -> "Russian"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        "zh" -> "Chinese"
        "tr" -> "Turkish"
        else -> Locale.forLanguageTag(iso1).getDisplayLanguage(Locale.ENGLISH).ifBlank { iso1.uppercase(Locale.US) }
      }
  }
}
