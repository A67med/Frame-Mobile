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
    private const val MAX_IMAGE_BYTES = 4L * 1024L * 1024L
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
  private val missingCache = ConcurrentHashMap<String, Long>()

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
            ?: musicBrainzClient.lookupRecording(title, artist, album, durationMs)
        } else {
          null
        }

      val resolvedReleaseId = releaseMbid?.takeIf { it.isNotBlank() } ?: enrichment?.releaseMbid
      val resolvedGroupId = releaseGroupMbid?.takeIf { it.isNotBlank() } ?: enrichment?.releaseGroupMbid
      val primaryId = resolvedReleaseId ?: resolvedGroupId ?: return@withContext null

      val file = fileForId(primaryId)
      if (file.isFile && file.length() > 0L) return@withContext file

      val missAt = missingCache[primaryId]
      if (missAt != null && System.currentTimeMillis() - missAt < NEGATIVE_TTL_MS) {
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
        for (url in urls) {
          val downloaded = downloadTo(url, file)
          if (downloaded != null) {
            missingCache.remove(primaryId)
            return@withLock downloaded
          }
        }
        missingCache[primaryId] = System.currentTimeMillis()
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
      val key = file.name
      memoryCache.get(key)?.let { return@withContext it }
      val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return@withContext null
      memoryCache.put(key, decoded)
      decoded
    }

  fun cachedArtworkUri(
    title: String,
    artist: String,
    album: String? = null,
    durationMs: Long = 0L,
  ): Uri? {
    val cached = musicBrainzClient.getCached(title, artist, album, durationMs) ?: return null
    val primaryId = cached.releaseMbid ?: cached.releaseGroupMbid ?: return null
    val file = fileForId(primaryId)
    return if (file.isFile && file.length() > 0L) Uri.fromFile(file) else null
  }

  fun cacheSizeBytes(): Long =
    cacheDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

  suspend fun clearCache() =
    withContext(Dispatchers.IO) {
      memoryCache.evictAll()
      missingCache.clear()
      cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

  private suspend fun downloadTo(
    url: String,
    target: File,
  ): File? =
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
        if (!response.isSuccessful) {
          Log.d(TAG, "CAA HTTP ${response.code} for $url")
          return null
        }
        val body = response.body
        if (body.contentLength() > MAX_IMAGE_BYTES) return null
        val bytes = body.bytes()
        if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return null
        // Verify it decodes as a real image before writing.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
          target.delete()
          tmp.renameTo(target)
        }
        target
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      Log.d(TAG, "CAA download failed: ${error.javaClass.simpleName}")
      null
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
