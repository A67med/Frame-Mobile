/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import app.gyrolet.mpvrx.network.awaitResponse
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.theme.AppMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.compose.koinInject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight two-tier (LruCache + disk) bitmap cache for TMDB posters, backdrops, stills,
 * and cast portraits without introducing extra image-loader dependencies.
 */
object FrameImageCache {
  private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val requests = ImageRequests<Bitmap?>(loaderScope)
  private val diskDecoders = Semaphore(4)
  private val downloads = Semaphore(4)
  private val prefetchGate = Semaphore(2)
  private val failureCooldown = ImageFailureCooldown()
  private var store: PosterStore? = null
  private val generation = AtomicInteger()
  private val diskLock = Any()
  private const val DISK_LIMIT = 96L * 1024 * 1024

  private sealed interface DownloadOutcome {
    data class Success(val bytes: ByteArray, val bitmap: Bitmap) : DownloadOutcome

    data class Failure(val permanent: Boolean) : DownloadOutcome
  }

  private fun directory(context: Context) = File(context.cacheDir, "frame_images")

  fun sizeBytes(context: Context): Long = directory(context).listFiles()?.sumOf { it.length() } ?: 0L

  private val budgetKiB = (Runtime.getRuntime().maxMemory() / (1024 * 8)).coerceIn(8192, 49152).toInt()
  private val memoryCache =
    object : LruCache<String, Bitmap>(budgetKiB) {
      override fun sizeOf(
        key: String,
        value: Bitmap,
      ): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

  fun trimMemory(level: Int = ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
    // Composed cells and widgets may still own the bitmap. Never recycle it on eviction.
    when {
      level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> memoryCache.evictAll()
      level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> memoryCache.trimToSize(budgetKiB / 2)
    }
  }

  private fun cached(key: String) = memoryCache.get(key)?.takeUnless { it.isRecycled }

  private fun cachedOrVariant(url: String): Bitmap? {
    cached(url)?.let { return it }
    for (fallbackUrl in tmdbImageFallbackUrls(url)) {
      cached(fallbackUrl)?.let { return it }
    }
    return null
  }

  fun peek(url: String?, localUri: String? = null): Bitmap? =
    url?.let(::cachedOrVariant) ?: localUri?.let { cached("still:$it") }

  fun peekExact(url: String?): Bitmap? = url?.let(::cached)

  private val localDecoders = Semaphore(2)

  suspend fun localStill(context: Context, uri: String): Bitmap? {
    val key = "still:$uri"
    cached(key)?.let { return it }
    val revision = generation.get()
    val app = context.applicationContext
    return requests.join("$revision:$key") {
      localDecoders.withPermit {
        cached(key)?.let { return@withPermit it }
        val bitmap = extractStill(app, uri)
        currentCoroutineContext().ensureActive()
        if (revision == generation.get()) bitmap?.also { memoryCache.put(key, it) } else null
      }
    }
  }

  private fun extractStill(context: Context, uri: String): Bitmap? {
    val source = uri.toUri()
    if (source.scheme !in setOf("file", "content")) return null
    val frame =
      runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          retriever.setDataSource(context, source)
          val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
          val timeUs = duration?.let { it * 400L } ?: -1L
          if (Build.VERSION.SDK_INT >= 27) {
            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 405)
          } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
              if (raw.width > 720 || raw.height > 405) {
                val scale = minOf(720f / raw.width, 405f / raw.height)
                val w = (raw.width * scale).toInt().coerceAtLeast(1)
                val h = (raw.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, w, h, true).also { if (it !== raw) raw.recycle() }
              } else {
                raw
              }
            }
          }
        } finally {
          retriever.release()
        }
      }.getOrNull()
    return frame ?: if (Build.VERSION.SDK_INT >= 29) {
      runCatching {
        context.contentResolver.loadThumbnail(source, Size(720, 405), null)
      }.getOrNull()
    } else {
      null
    }
  }

  private fun ensureStore(dir: File): PosterStore =
    store?.takeIf { it.directory == dir } ?: PosterStore(dir, DISK_LIMIT).also { store = it }

  private fun readAndDecodeFromDisk(
    dir: File,
    url: String,
    revision: Int,
    maxDimensionPx: Int,
  ): Bitmap? {
    val file = File(dir, sha256Short(url) + ".img")
    val bytes =
      synchronized(diskLock) {
        if (revision != generation.get()) return null
        ensureStore(dir).read(file)
      } ?: return null
    val decoded = runCatching { decodeSampled(bytes, maxDimensionPx) }.getOrNull()
    if (decoded == null) {
      synchronized(diskLock) {
        if (revision == generation.get() && store?.read(file)?.contentEquals(bytes) == true) {
          store?.remove(file)
        }
      }
      return null
    }
    return decoded
  }

  private fun findCachedVariant(
    dir: File,
    url: String,
    revision: Int,
    maxDimensionPx: Int,
  ): Bitmap? {
    for (fallbackUrl in tmdbImageFallbackUrls(url)) {
      cached(fallbackUrl)?.let { return it }
      val fromDisk = readAndDecodeFromDisk(dir, fallbackUrl, revision, maxDimensionPx)
      if (fromDisk != null) {
        if (revision == generation.get()) {
          memoryCache.put(fallbackUrl, fromDisk)
        }
        return fromDisk
      }
    }
    return null
  }

  suspend fun load(
    context: Context,
    httpClient: OkHttpClient,
    url: String,
    offlineOnly: Boolean = false,
    maxDimensionPx: Int = 1280,
  ): Bitmap? {
    cached(url)?.let { return it }
    val revision = generation.get()
    val app = context.applicationContext
    return requests.join("$revision:$offlineOnly:$maxDimensionPx:$url") {
      cached(url)?.let { return@join it }
      if (revision != generation.get()) return@join null
      val dir = directory(app)

      // 1. Prioritize local disk cache without blocking behind slow network downloads.
      val fromDisk =
        diskDecoders.withPermit {
          cached(url)?.let { return@withPermit it }
          readAndDecodeFromDisk(dir, url, revision, maxDimensionPx)
        }
      if (fromDisk != null) {
        currentCoroutineContext().ensureActive()
        if (revision == generation.get()) {
          memoryCache.put(url, fromDisk)
          return@join fromDisk
        }
        return@join null
      }

      // 2. In offline mode or active failure cooldown, reuse any already-cached TMDB size variant.
      if (offlineOnly || failureCooldown.isInCooldown(url)) {
        val variant =
          diskDecoders.withPermit {
            findCachedVariant(dir, url, revision, maxDimensionPx)
          }
        return@join variant
      }

      // 3. Network fetch gated separately from disk decodes.
      val outcome =
        downloads.withPermit {
          cached(url)?.let { return@withPermit DownloadOutcome.Success(ByteArray(0), it) }
          if (revision != generation.get()) return@withPermit null
          download(httpClient, url, maxDimensionPx)
        }

      when (outcome) {
        is DownloadOutcome.Success -> {
          currentCoroutineContext().ensureActive()
          failureCooldown.clear(url)
          synchronized(diskLock) {
            if (revision != generation.get()) return@join null
            if (outcome.bytes.isNotEmpty()) {
              val file = File(dir, sha256Short(url) + ".img")
              val _ = runCatching { ensureStore(dir).put(file, outcome.bytes) }
            }
            memoryCache.put(url, outcome.bitmap)
            outcome.bitmap
          }
        }
        is DownloadOutcome.Failure -> {
          if (revision == generation.get()) {
            failureCooldown.recordFailure(url, permanent = outcome.permanent)
          }
          // Gracefully fall back to any cached size variant when offline/flaky network occurs.
          diskDecoders.withPermit {
            findCachedVariant(dir, url, revision, maxDimensionPx)
          }
        }
        null -> null
      }
    }
  }

  /**
   * Gently pre-warms upcoming poster URLs off the main thread so fast scrolling hits RAM cache.
   */
  fun prefetch(
    context: Context,
    httpClient: OkHttpClient,
    urls: List<String>,
    offlineOnly: Boolean,
    maxDimensionPx: Int = 640,
  ) {
    if (urls.isEmpty()) return
    val app = context.applicationContext
    val candidates =
      urls
        .asSequence()
        .distinct()
        .filter { url -> cached(url) == null && (offlineOnly || !failureCooldown.isInCooldown(url)) }
        .take(6)
        .toList()
    if (candidates.isEmpty()) return
    for (url in candidates) {
      loaderScope.launch {
        prefetchGate.withPermit {
          val _ = runCatching { load(app, httpClient, url, offlineOnly = offlineOnly, maxDimensionPx = maxDimensionPx) }
        }
      }
    }
  }

  private suspend fun download(
    client: OkHttpClient,
    url: String,
    maxDimensionPx: Int,
  ): DownloadOutcome {
    return try {
      val request = Request.Builder().url(url).build()
      val call = client.newCall(request)
      call.timeout().timeout(20L, TimeUnit.SECONDS)
      call.awaitResponse().use { response ->
        val code = response.code
        val body = response.body
        val type = body.contentType()
        if (code == 404 || code == 410 || code == 403) {
          return DownloadOutcome.Failure(permanent = true)
        }
        if (code != 200 || (type != null && type.type != "image")) {
          return DownloadOutcome.Failure(permanent = code in 400..499)
        }
        val job = currentCoroutineContext()
        val bytes = body.byteStream().readImage(body.contentLength()) { job.ensureActive() }
          ?: return DownloadOutcome.Failure(permanent = false)
        job.ensureActive()
        val bitmap = decodeSampled(bytes, maxDimensionPx)
          ?: return DownloadOutcome.Failure(permanent = true)
        DownloadOutcome.Success(bytes, bitmap)
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      DownloadOutcome.Failure(permanent = false)
    }
  }

  fun clearCache(context: Context) {
    synchronized(diskLock) {
      generation.incrementAndGet()
      store = null
      memoryCache.evictAll()
      failureCooldown.clearAll()
      directory(context).listFiles()?.forEach { if (it.isFile) it.delete() }
    }
  }

  private fun decodeSampled(
    bytes: ByteArray,
    maxDimensionPx: Int = 1280,
  ): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    val maxDim = maxOf(opts.outWidth, opts.outHeight)
    if (opts.outWidth <= 0 || opts.outHeight <= 0 || maxDim > 16384) return null
    val bound = maxDimensionPx.coerceIn(128, 2048)
    var sample = 1
    while (maxDim / (sample * 2) >= bound) sample *= 2
    if (maxDim / sample > bound) sample *= 2
    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
    return try {
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    } catch (_: OutOfMemoryError) {
      trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
      null
    }
  }

  private fun sha256Short(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.take(12).joinToString("") { "%02x".format(it) }
  }
}

@Composable
fun FrameAsyncImage(
  url: String?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  placeholderColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  localUri: String? = null,
  maxDimensionPx: Int = 1280,
  placeholderContent: (@Composable () -> Unit)? = null,
) {
  val context = LocalContext.current
  val httpClient = koinInject<OkHttpClient>()
  val framePrefs = koinInject<FramePreferences>()
  val offline by framePrefs.offlineModeOnly.collectAsState()
  val initialBitmap = remember(url, localUri) { FrameImageCache.peek(url, localUri) }
  val hasExactRemoteInitial = remember(url) { url == null || FrameImageCache.peekExact(url) != null }
  var bitmap by remember(url, localUri) { mutableStateOf(initialBitmap) }
  var instantReveal by remember(url, localUri) { mutableStateOf(initialBitmap != null) }
  var hasExactRemote by remember(url, localUri) { mutableStateOf(hasExactRemoteInitial) }
  val reduceMotion = AppMotion.shouldReduceMotion()

  LaunchedEffect(url, localUri, offline) {
    if (hasExactRemote && bitmap != null) return@LaunchedEffect
    val startedAt = SystemClock.elapsedRealtime()
    val remote = url?.let { FrameImageCache.load(context, httpClient, it, offline, maxDimensionPx) }
    val result = remote ?: bitmap ?: localUri?.let { FrameImageCache.localStill(context, it) }
    currentCoroutineContext().ensureActive()
    if (remote != null) {
      hasExactRemote = true
    }
    if (result != null && result !== bitmap) {
      val elapsedMs = SystemClock.elapsedRealtime() - startedAt
      if (elapsedMs < 60L) {
        instantReveal = true
      }
      bitmap = result
    }
  }

  val current = bitmap
  val imageBitmap = remember(current) { current?.takeUnless { it.isRecycled }?.asImageBitmap() }
  val imageAlpha by animateFloatAsState(
    targetValue = if (imageBitmap != null) 1f else 0f,
    animationSpec = if (instantReveal || reduceMotion) snap() else tween(140),
    label = "frame_image_alpha",
  )

  Box(
    modifier = modifier.background(placeholderColor),
    contentAlignment = Alignment.Center,
  ) {
    if (imageBitmap != null) {
      Image(
        bitmap = imageBitmap,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = imageAlpha },
      )
    } else {
      placeholderContent?.invoke()
    }
  }
}
