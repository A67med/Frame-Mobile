/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.network.awaitResponse
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.utils.logging.Log
import com.a67med.frame.core.FramePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Serializable
data class MusicBrainzEnrichment(
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val releaseDate: String? = null,
  val trackNumber: Int? = null,
  val discNumber: Int? = null,
  val recordingMbid: String? = null,
  val releaseMbid: String? = null,
  val releaseGroupMbid: String? = null,
  val fetchedAtMs: Long = System.currentTimeMillis(),
  val notFound: Boolean = false,
) {
  val year: Int?
    get() = releaseDate?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2100 }
}

/**
 * MusicBrainz WS/2 metadata enrichment client for local audio tracks.
 *
 * - Strictly rate-limited (~1 req/s) with an identifying Frame User-Agent per MusicBrainz guidelines.
 * - Never writes or overwrites embedded tags in audio files; results live in an internal disk cache.
 * - Caches negative lookups with a TTL to avoid redundant network traffic.
 */
class MusicBrainzClient(
  private val context: Context,
  baseHttpClient: OkHttpClient,
  private val audioPreferences: AudioPreferences,
  private val framePreferences: FramePreferences,
) {
  companion object {
    private const val TAG = "MusicBrainzClient"
    private const val BASE_URL = "https://musicbrainz.org/ws/2/recording"
    private const val CACHE_FILE = "frame_musicbrainz_cache_v1.json"
    private const val RATE_LIMIT_MS = 1_100L
    private const val NEGATIVE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val POSITIVE_TTL_MS = 90L * 24L * 60L * 60L * 1000L
    private val UNKNOWN_VALUES = setOf("", "unknown", "unknown artist", "unknown album", "<unknown>")
    val USER_AGENT = "FrameMobile/${BuildConfig.VERSION_NAME} (https://github.com/a67med/Frame-Mobile)"
  }

  private val client =
    baseHttpClient
      .newBuilder()
      .callTimeout(10, TimeUnit.SECONDS)
      .connectTimeout(5, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build()

  private val json =
    Json {
      ignoreUnknownKeys = true
      isLenient = true
    }

  private val rateMutex = Mutex()
  private val diskMutex = Mutex()
  private var lastRequestAtMs = 0L
  private val cache = ConcurrentHashMap<String, MusicBrainzEnrichment>()

  @Volatile private var cacheLoaded = false

  fun cacheKey(
    title: String,
    artist: String,
    album: String?,
    durationMs: Long,
  ): String {
    val normTitle = normalize(title)
    val normArtist = normalize(artist.takeUnless { it.lowercase(Locale.ROOT) in UNKNOWN_VALUES }.orEmpty())
    val normAlbum = normalize(album.orEmpty().takeUnless { it.lowercase(Locale.ROOT) in UNKNOWN_VALUES }.orEmpty())
    val bucketSec = if (durationMs > 0L) (durationMs / 5_000L) * 5L else 0L
    return "$normTitle|$normArtist|$normAlbum|$bucketSec"
  }

  /** Returns cached enrichment synchronously without touching the network. */
  fun getCached(
    title: String,
    artist: String,
    album: String?,
    durationMs: Long,
  ): MusicBrainzEnrichment? {
    ensureLoadedSync()
    val entry = cache[cacheKey(title, artist, album, durationMs)] ?: return null
    return entry.takeIf { !it.notFound }
  }

  suspend fun lookupRecording(
    title: String,
    artist: String,
    album: String? = null,
    durationMs: Long = 0L,
    forceRefresh: Boolean = false,
    allowForCoverArt: Boolean = false,
    persistImmediately: Boolean = true,
  ): MusicBrainzEnrichment? =
    withContext(Dispatchers.IO) {
      if (!allowForCoverArt && !audioPreferences.musicMetadataEnrichment.get()) return@withContext null
      ensureLoadedSync()

      val cleanTitle = cleanQueryTerm(title)
      if (cleanTitle.isBlank()) return@withContext null
      val cleanArtist =
        artist
          .trim()
          .takeUnless { it.lowercase(Locale.ROOT) in UNKNOWN_VALUES }
          ?.let(::cleanQueryTerm)
          .orEmpty()
      val cleanAlbum =
        album
          ?.trim()
          ?.takeUnless { it.lowercase(Locale.ROOT) in UNKNOWN_VALUES }
          ?.let(::cleanQueryTerm)
          .orEmpty()

      val key = cacheKey(title, artist, album, durationMs)
      val now = System.currentTimeMillis()
      if (!forceRefresh) {
        cache[key]?.let { existing ->
          val ttl = if (existing.notFound) NEGATIVE_TTL_MS else POSITIVE_TTL_MS
          if (now - existing.fetchedAtMs < ttl) {
            return@withContext existing.takeIf { !it.notFound }
          }
        }
      }

      if (framePreferences.offlineModeOnly.get()) {
        return@withContext cache[key]?.takeIf { !it.notFound }
      }

      val luceneQuery =
        buildString {
          append("recording:\"").append(escapeLucene(cleanTitle)).append('"')
          if (cleanArtist.isNotBlank()) {
            append(" AND artist:\"").append(escapeLucene(cleanArtist)).append('"')
          }
          if (cleanAlbum.isNotBlank()) {
            append(" AND release:\"").append(escapeLucene(cleanAlbum)).append('"')
          }
        }

      val firstAttempt = fetchRecordings(luceneQuery)
      val candidates =
        when {
          firstAttempt == null -> return@withContext null
          firstAttempt.isNotEmpty() -> firstAttempt
          cleanAlbum.isNotBlank() && cleanArtist.isNotBlank() -> {
            fetchRecordings(
              "recording:\"${escapeLucene(cleanTitle)}\" AND artist:\"${escapeLucene(cleanArtist)}\"",
            ) ?: return@withContext null
          }
          else -> emptyList()
        }

      val best = pickBestMatch(candidates, cleanTitle, cleanArtist, cleanAlbum, durationMs)
      val enrichment =
        best ?: MusicBrainzEnrichment(fetchedAtMs = now, notFound = true)
      cache[key] = enrichment
      if (persistImmediately) persistCache()
      enrichment.takeIf { !it.notFound }
    }

  suspend fun flushCache() = persistCache()

  suspend fun clearCache() =
    withContext(Dispatchers.IO) {
      cache.clear()
      diskMutex.withLock {
        runCatching { File(context.noBackupFilesDir, CACHE_FILE).delete() }
      }
    }

  private suspend fun fetchRecordings(query: String): List<MbRecording>? {
    rateMutex.withLock {
      val wait = RATE_LIMIT_MS - (System.currentTimeMillis() - lastRequestAtMs)
      if (wait > 0L) delay(wait)
      lastRequestAtMs = System.currentTimeMillis()
    }
    return try {
      val url =
        BASE_URL
          .toHttpUrl()
          .newBuilder()
          .addQueryParameter("query", query)
          .addQueryParameter("fmt", "json")
          .addQueryParameter("limit", "6")
          .build()
      val request =
        Request
          .Builder()
          .url(url)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/json")
          .get()
          .build()
      client.newCall(request).awaitResponse().use { response ->
        if (response.code == 429 || response.code == 503) {
          val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 30L) ?: 3L
          rateMutex.withLock {
            val backoffTarget = System.currentTimeMillis() + retryAfterSec * 1_000L
            if (backoffTarget > lastRequestAtMs) lastRequestAtMs = backoffTarget
          }
          Log.d(TAG, "MusicBrainz HTTP ${response.code} (backoff ${retryAfterSec}s)")
          return null
        }
        if (!response.isSuccessful) {
          Log.d(TAG, "MusicBrainz HTTP ${response.code}")
          return null
        }
        val body = response.body.string()
        json.decodeFromString<MbRecordingSearchResponse>(body).recordings
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      Log.d(TAG, "MusicBrainz lookup failed: ${error.javaClass.simpleName}")
      null
    }
  }

  private fun pickBestMatch(
    recordings: List<MbRecording>,
    title: String,
    artist: String,
    album: String,
    durationMs: Long,
  ): MusicBrainzEnrichment? {
    if (recordings.isEmpty()) return null
    val normTitle = normalize(title)
    val normArtist = normalize(artist)
    val normAlbum = normalize(album)

    val scored =
      recordings
        .mapNotNull { rec ->
          val score = rec.score
          if (score < 70) return@mapNotNull null
          val recTitle = normalize(rec.title)
          val titleBonus =
            when {
              recTitle == normTitle -> 25
              recTitle.contains(normTitle) || normTitle.contains(recTitle) -> 10
              else -> -25
            }
          val recArtistName = rec.artistCredit.joinToString("") { it.name + (it.joinPhrase ?: "") }.trim()
          val recArtistNorm = normalize(recArtistName)
          val artistBonus =
            when {
              normArtist.isBlank() -> 0
              recArtistNorm == normArtist -> 25
              recArtistNorm.contains(normArtist) || normArtist.contains(recArtistNorm) -> 12
              else -> -25
            }
          val durationPenalty =
            if (durationMs > 0L && (rec.length ?: 0L) > 0L) {
              val diffSec = abs(durationMs - rec.length!!) / 1000L
              when {
                diffSec <= 3L -> 15
                diffSec <= 8L -> 5
                diffSec > 25L -> -35
                else -> -10
              }
            } else {
              0
            }

          val bestRelease =
            rec.releases
              .sortedWith(
                compareByDescending<MbRelease> { rel ->
                  normAlbum.isNotBlank() && normalize(rel.title) == normAlbum
                }.thenByDescending { rel ->
                  rel.status.equals("Official", ignoreCase = true)
                }.thenByDescending { rel ->
                  rel.releaseGroup?.primaryType.equals("Album", ignoreCase = true)
                }.thenBy { rel ->
                  rel.date?.take(10) ?: "9999"
                },
              ).firstOrNull()

          val totalScore = score + titleBonus + artistBonus + durationPenalty
          if (totalScore < 85) return@mapNotNull null

          val media = bestRelease?.media?.firstOrNull()
          val track = media?.tracks?.firstOrNull()
          totalScore to
            MusicBrainzEnrichment(
              title = rec.title.takeIf { it.isNotBlank() },
              artist = recArtistName.takeIf { it.isNotBlank() },
              album = bestRelease?.title?.takeIf { it.isNotBlank() },
              releaseDate = bestRelease?.date?.takeIf { it.isNotBlank() } ?: rec.firstReleaseDate?.takeIf { it.isNotBlank() },
              trackNumber = track?.number?.toIntOrNull() ?: track?.position,
              discNumber = media?.position,
              recordingMbid = rec.id.takeIf { it.isNotBlank() },
              releaseMbid = bestRelease?.id?.takeIf { it.isNotBlank() },
              releaseGroupMbid = bestRelease?.releaseGroup?.id?.takeIf { it.isNotBlank() },
              fetchedAtMs = System.currentTimeMillis(),
              notFound = false,
            )
        }
    return scored.maxByOrNull { it.first }?.second
  }

  private fun ensureLoadedSync() {
    if (cacheLoaded) return
    synchronized(this) {
      if (cacheLoaded) return
      runCatching {
        val file = File(context.noBackupFilesDir, CACHE_FILE)
        if (file.isFile) {
          val stored = json.decodeFromString<Map<String, MusicBrainzEnrichment>>(file.readText())
          cache.putAll(stored)
        }
      }.onFailure { Log.w(TAG, "Could not read MusicBrainz cache", it) }
      cacheLoaded = true
    }
  }

  private suspend fun persistCache() {
    diskMutex.withLock {
      runCatching {
        val dir = context.noBackupFilesDir
        val target = File(dir, CACHE_FILE)
        val tmp = File(dir, "$CACHE_FILE.tmp")
        // Cap cache size to 2000 most recent entries to keep disk footprint tiny.
        val snapshot =
          cache.entries
            .sortedByDescending { it.value.fetchedAtMs }
            .take(2_000)
            .associate { it.key to it.value }
        tmp.writeText(json.encodeToString(snapshot))
        if (!tmp.renameTo(target)) {
          target.delete()
          tmp.renameTo(target)
        }
      }.onFailure { Log.w(TAG, "Could not save MusicBrainz cache", it) }
    }
  }

  private fun normalize(value: String): String =
    value
      .lowercase(Locale.ROOT)
      .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
      .trim()

  private fun cleanQueryTerm(raw: String): String =
    raw
      .replace(Regex("""\.(mp3|flac|m4a|aac|wav|ogg|opus|wma|alac)$""", RegexOption.IGNORE_CASE), "")
      .replace(Regex("""^\s*\d{1,3}\s*[-._]\s+"""), "")
      .trim()

  private fun escapeLucene(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

  @Serializable
  private data class MbRecordingSearchResponse(
    val recordings: List<MbRecording> = emptyList(),
  )

  @Serializable
  private data class MbRecording(
    val id: String = "",
    val score: Int = 0,
    val title: String = "",
    val length: Long? = null,
    @SerialName("first-release-date") val firstReleaseDate: String? = null,
    @SerialName("artist-credit") val artistCredit: List<MbArtistCredit> = emptyList(),
    val releases: List<MbRelease> = emptyList(),
  )

  @Serializable
  private data class MbArtistCredit(
    val name: String = "",
    @SerialName("joinphrase") val joinPhrase: String? = null,
  )

  @Serializable
  private data class MbRelease(
    val id: String = "",
    val title: String = "",
    val status: String? = null,
    val date: String? = null,
    @SerialName("release-group") val releaseGroup: MbReleaseGroup? = null,
    val media: List<MbMedia> = emptyList(),
  )

  @Serializable
  private data class MbReleaseGroup(
    val id: String = "",
    @SerialName("primary-type") val primaryType: String? = null,
  )

  @Serializable
  private data class MbMedia(
    val position: Int? = null,
    @SerialName("track") val tracks: List<MbTrack> = emptyList(),
  )

  @Serializable
  private data class MbTrack(
    val number: String? = null,
    val position: Int? = null,
  )
}
