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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

/** The answer to a question about a song. */
sealed interface MusicLookup {
  class Found(
    val details: MusicBrainzEnrichment,
  ) : MusicLookup

  /** MusicBrainz has no recording that matches well enough. */
  data object Unknown : MusicLookup

  /** Lookups are switched off, the device is offline or the service did not answer. Worth another try later. */
  data object Unavailable : MusicLookup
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
    private const val MAX_CACHE_ENTRIES = 5_000
    private const val SAVE_DELAY_MS = 5_000L
    private const val SAME_LENGTH_SECONDS = 3L
    private val UNKNOWN_VALUES = setOf("", "unknown", "unknown artist", "unknown album", "<unknown>")
    private val NOT_LETTER_OR_DIGIT = Regex("""[^\p{L}\p{N}]+""")
    private val AUDIO_SUFFIX = Regex("""\.(mp3|flac|m4a|aac|wav|ogg|opus|wma|alac)$""", RegexOption.IGNORE_CASE)
    private val TRACK_PREFIX = Regex("""^\s*\d{1,3}\s*[-._]\s+""")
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
  private val saving = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile private var pendingSave: Job? = null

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

  /**
   * Asks which recording a song is. Answers are remembered for months, and for a week that there is
   * none, so a library is only looked up once. [forCoverArt] also asks when only artwork is wanted.
   */
  suspend fun lookup(
    title: String,
    artist: String,
    album: String? = null,
    durationMs: Long = 0L,
    forCoverArt: Boolean = false,
  ): MusicLookup =
    withContext(Dispatchers.IO) {
      if (!forCoverArt && !audioPreferences.musicMetadataEnrichment.get()) return@withContext MusicLookup.Unavailable
      ensureLoadedSync()

      val cleanTitle = cleanQueryTerm(title)
      if (cleanTitle.isBlank()) return@withContext MusicLookup.Unknown
      val cleanArtist = cleanQueryTerm(knownValue(artist))
      val cleanAlbum = cleanQueryTerm(knownValue(album))

      val key = cacheKey(title, artist, album, durationMs)
      val now = System.currentTimeMillis()
      val stored = cache[key]
      if (stored != null && now - stored.fetchedAtMs < if (stored.notFound) NEGATIVE_TTL_MS else POSITIVE_TTL_MS) {
        return@withContext stored.asLookup()
      }
      // An answer that is due for a refresh still beats none.
      val fallback = stored?.takeUnless { it.notFound }?.asLookup() ?: MusicLookup.Unavailable
      if (framePreferences.offlineModeOnly.get()) return@withContext fallback

      val byName =
        buildString {
          append("recording:\"").append(escapeLucene(cleanTitle)).append('"')
          if (cleanArtist.isNotBlank()) append(" AND artist:\"").append(escapeLucene(cleanArtist)).append('"')
        }
      val candidates =
        if (cleanAlbum.isBlank()) {
          fetchRecordings(byName) ?: return@withContext fallback
        } else {
          val onAlbum = fetchRecordings("$byName AND release:\"${escapeLucene(cleanAlbum)}\"") ?: return@withContext fallback
          onAlbum.ifEmpty { if (cleanArtist.isBlank()) emptyList() else fetchRecordings(byName) ?: return@withContext fallback }
        }

      val answer = pickBestMatch(candidates, cleanTitle, cleanArtist, cleanAlbum, durationMs) ?: MusicBrainzEnrichment(notFound = true)
      cache[key] = answer
      saveSoon()
      answer.asLookup()
    }

  private fun MusicBrainzEnrichment.asLookup(): MusicLookup = if (notFound) MusicLookup.Unknown else MusicLookup.Found(this)

  private fun knownValue(value: String?): String = value?.trim().orEmpty().takeUnless { it.lowercase(Locale.ROOT) in UNKNOWN_VALUES }.orEmpty()

  /** One write for all answers of the next seconds. */
  private fun saveSoon() {
    if (pendingSave?.isActive == true) return
    pendingSave =
      saving.launch {
        delay(SAVE_DELAY_MS)
        pendingSave = null
        persistCache()
      }
  }

  fun cacheSizeBytes(): Long = File(context.noBackupFilesDir, CACHE_FILE).length()

  suspend fun clearCache() =
    withContext(Dispatchers.IO) {
      pendingSave?.cancel()
      ensureLoadedSync()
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

    // A title alone fits many songs, so without an artist the length has to match and all have to agree on who it is.
    if (normArtist.isBlank()) {
      val same = recordings.filter { it.score >= 90 && normalize(it.title) == normTitle && it.isAsLongAs(durationMs) }
      if (same.isEmpty() || same.mapTo(hashSetOf()) { normalize(it.artistName) }.size > 1) return null
    }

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
          val recArtistName = rec.artistName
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

  private val MbRecording.artistName: String get() = artistCredit.joinToString("") { it.name + (it.joinPhrase ?: "") }.trim()

  private fun MbRecording.isAsLongAs(durationMs: Long): Boolean =
    durationMs > 0L && length != null && abs(durationMs - length) <= SAME_LENGTH_SECONDS * 1_000L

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
        val snapshot =
          cache.entries
            .sortedByDescending { it.value.fetchedAtMs }
            .take(MAX_CACHE_ENTRIES)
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
      .replace(NOT_LETTER_OR_DIGIT, " ")
      .trim()

  private fun cleanQueryTerm(raw: String): String =
    raw
      .replace(AUDIO_SUFFIX, "")
      .replace(TRACK_PREFIX, "")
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
