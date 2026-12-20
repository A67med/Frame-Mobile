/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import app.gyrolet.mpvrx.network.awaitResponse
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.utils.logging.Log
import com.a67med.frame.core.FramePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Fetches and disk-caches missing album artwork from the official Cover Art Archive
 * (https://coverartarchive.org/) using MusicBrainz release / release-group identifiers.
 *
 * Callers always prefer embedded local artwork first and only ask this repository as fallback.
 */
class CoverArtArchiveRepository(
  private val context: Context,
  baseHttpClient: OkHttpClient,
  private val musicBrainzClient: MusicBrainzClient,
  private val audioPreferences: AudioPreferences,
  private val framePreferences: FramePreferences,
) {
  companion object {
    private const val TAG = "CoverArtArchive"
    private const val CACHE_DIR = "music_cover_art_caa"
    private const val NEGATIVE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val TRANSIENT_MISS_TTL_MS = 5L * 60L * 1000L
    private const val MAX_IMAGE_BYTES = 4L * 1024L * 1024L
    private const val MAX_DISK_CACHE_BYTES = 48L * 1024L * 1024L
  }

  private val client =
    baseHttpClient
      .newBuilder()
      .followRedirects(true)
      .callTimeout(12, TimeUnit.SECONDS)
      .connectTimeout(5, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()

  private val cacheDir: File by lazy {
    File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
  }

  private val memoryCache =
    object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
      override fun sizeOf(
        key: String,
        value: Bitmap,
      ): Int = value.byteCount
    }

  private val inFlight = ConcurrentHashMap<String, Mutex>()
  // Maps primaryId -> expiry timestamp (epoch ms)
  private val missingUntil = ConcurrentHashMap<String, Long>()

  /**
   * Convenience wrapper that resolves (or fetches if enabled & online) Cover Art Archive artwork
   * and returns a decoded, memory-cached [Bitmap].
   */
  suspend fun getOrFetchArtwork(
    title: String?,
    artist: String?,
    album: String? = null,
    durationMs: Long = 0L,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val cleanTitle = title?.trim()?.takeIf { it.isNotBlank() } ?: return@withContext null
      val cleanArtist = artist?.trim().orEmpty()
      val file =
        resolveArtworkFile(
          title = cleanTitle,
          artist = cleanArtist,
          album = album,
          durationMs = durationMs,
        ) ?: return@withContext null
      val cacheKey = file.absolutePath
      synchronized(memoryCache) { memoryCache.get(cacheKey) }?.let { return@withContext it }
      val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return@withContext null
      synchronized(memoryCache) { memoryCache.put(cacheKey, decoded) }
      decoded
    }

  /**
   * Resolves a cached local [File] for Cover Art Archive artwork, downloading it if enabled and online.
   * Returns null gracefully when disabled, offline with no cache hit, or artwork is unavailable.
   */
  suspend fun resolveArtworkFile(
    title: String,
    artist: String,
    album: String? = null,
    durationMs: Long = 0L,
    releaseMbid: String? = null,
    releaseGroupMbid: String? = null,
  ): File? =
    withContext(Dispatchers.IO) {
      if (!audioPreferences.musicCoverArtArchive.get()) return@withContext null

      val enrichment =
        if (releaseMbid.isNullOrBlank() && releaseGroupMbid.isNullOrBlank()) {
          musicBrainzClient.getCached(title, artist, album, durationMs)
            ?: musicBrainzClient.lookupRecording(title, artist, album, durationMs, allowForCoverArt = true)
        } else {
          null
        }

      val resolvedReleaseId = releaseMbid?.takeIf { it.isNotBlank() } ?: enrichment?.releaseMbid
      val resolvedGroupId = releaseGroupMbid?.takeIf { it.isNotBlank() } ?: enrichment?.releaseGroupMbid
      val primaryId = resolvedReleaseId ?: resolvedGroupId ?: return@withContext null

      val file = fileForId(primaryId)
      if (file.isFile && file.length() > 0L) return@withContext file

      val missUntil = missingUntil[primaryId]
      if (missUntil != null && System.currentTimeMillis() < missUntil) {
        return@withContext null
      }

      if (framePreferences.offlineModeOnly.get()) return@withContext null

      val lock = inFlight.computeIfAbsent(primaryId) { Mutex() }
      lock.withLock {
        if (file.isFile && file.length() > 0L) return@withLock file
        val urls =
          buildList {
            if (!resolvedReleaseId.isNullOrBlank()) {
              add("https://coverartarchive.org/release/$resolvedReleaseId/front-500")
            }
            if (!resolvedGroupId.isNullOrBlank()) {
              add("https://coverartarchive.org/release-group/$resolvedGroupId/front-500")
            }
          }
        var allDefinitiveNotFound = urls.isNotEmpty()
        for (url in urls) {
          when (val outcome = downloadTo(url, file)) {
            is DownloadOutcome.Saved -> {
              missingUntil.remove(primaryId)
              trimDiskCacheIfNeeded()
              return@withLock outcome.file
            }
            DownloadOutcome.NotFound -> Unit
            DownloadOutcome.TransientError -> allDefinitiveNotFound = false
          }
        }
        val ttl = if (allDefinitiveNotFound) NEGATIVE_TTL_MS else TRANSIENT_MISS_TTL_MS
        missingUntil[primaryId] = System.currentTimeMillis() + ttl
        null
      }
    }

  suspend fun loadArtworkBitmap(
    title: String,
    artist: String,
    album: String? = null,
    durationMs: Long = 0L,
    releaseMbid: String? = null,
    releaseGroupMbid: String? = null,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val file = resolveArtworkFile(title, artist, album, durationMs, releaseMbid, releaseGroupMbid) ?: return@withContext null
      val key = file.absolutePath
      synchronized(memoryCache) { memoryCache.get(key) }?.takeUnless { it.isRecycled }?.let { return@withContext it }
      val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return@withContext null
      synchronized(memoryCache) { memoryCache.put(key, decoded) }
      decoded
    }

  fun cachedArtworkUriForMbids(
    releaseMbid: String?,
    releaseGroupMbid: String?,
  ): Uri? {
    val primaryId = releaseMbid?.takeIf { it.isNotBlank() } ?: releaseGroupMbid?.takeIf { it.isNotBlank() } ?: return null
    val file = fileForId(primaryId)
    return if (file.isFile && file.length() > 0L) Uri.fromFile(file) else null
  }

  fun cachedArtworkUri(
    title: String,
    artist: String,
    album: String? = null,
    durationMs: Long = 0L,
  ): Uri? {
    val cached = musicBrainzClient.getCached(title, artist, album, durationMs) ?: return null
    return cachedArtworkUriForMbids(cached.releaseMbid, cached.releaseGroupMbid)
  }

  fun cacheSizeBytes(): Long =
    cacheDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

  suspend fun clearCache() =
    withContext(Dispatchers.IO) {
      synchronized(memoryCache) { memoryCache.evictAll() }
      missingUntil.clear()
      cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

  private sealed interface DownloadOutcome {
    data class Saved(val file: File) : DownloadOutcome
    data object NotFound : DownloadOutcome
    data object TransientError : DownloadOutcome
  }

  private suspend fun downloadTo(
    url: String,
    target: File,
  ): DownloadOutcome =
    try {
      val request =
        Request
          .Builder()
          .url(url)
          .header("User-Agent", MusicBrainzClient.USER_AGENT)
          .header("Accept", "image/*")
          .get()
          .build()
      client.newCall(request).awaitResponse().use { response ->
        if (response.code == 404 || response.code == 410) {
          return DownloadOutcome.NotFound
        }
        if (!response.isSuccessful) {
          Log.d(TAG, "CAA HTTP ${response.code} for $url")
          return DownloadOutcome.TransientError
        }
        val body = response.body
        if (body.contentLength() > MAX_IMAGE_BYTES) return DownloadOutcome.TransientError
        val bytes =
          body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
              val read = input.read(buf)
              if (read == -1) break
              total += read
              if (total > MAX_IMAGE_BYTES) return DownloadOutcome.TransientError
              out.write(buf, 0, read)
            }
            out.toByteArray()
          }
        if (bytes.isEmpty()) return DownloadOutcome.TransientError
        // Verify it decodes as a real image before writing.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return DownloadOutcome.TransientError

        val tmp = File.createTempFile("caa_", ".tmp", target.parentFile)
        try {
          tmp.writeBytes(bytes)
          if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
              return DownloadOutcome.TransientError
            }
          }
        } finally {
          if (tmp.exists()) tmp.delete()
        }
        DownloadOutcome.Saved(target)
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      Log.d(TAG, "CAA download failed: ${error.javaClass.simpleName}")
      DownloadOutcome.TransientError
    }

  private fun trimDiskCacheIfNeeded() {
    val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(".img") } ?: return
    var total = files.sumOf { it.length() }
    if (total <= MAX_DISK_CACHE_BYTES) return
    for (oldest in files.sortedBy { it.lastModified() }) {
      if (total <= (MAX_DISK_CACHE_BYTES * 3L) / 4L) break
      val len = oldest.length()
      if (oldest.delete()) total -= len
    }
  }

  private fun fileForId(id: String): File {
    val hash =
      MessageDigest
        .getInstance("SHA-256")
        .digest(id.toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(32)
    return File(cacheDir, "$hash.img")
  }
}
