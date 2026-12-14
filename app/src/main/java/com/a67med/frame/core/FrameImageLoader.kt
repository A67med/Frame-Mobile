/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Size
import androidx.core.net.toUri
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import android.util.LruCache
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.gyrolet.mpvrx.network.awaitResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.compose.koinInject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight two-tier (LruCache + disk) bitmap cache for TMDB posters, backdrops, stills,
 * and cast portraits without introducing extra image-loader dependencies.
 */
object FrameImageCache {
  private val requests = ImageRequests<Bitmap?>(CoroutineScope(SupervisorJob() + Dispatchers.IO))
  private val downloads = Semaphore(3)
  private var store: PosterStore? = null
  private val generation = AtomicInteger()
  private val diskLock = Any()
  private const val DISK_LIMIT = 96L * 1024 * 1024

  private fun directory(context: Context) = File(context.cacheDir, "frame_images")

  fun sizeBytes(context: Context): Long = directory(context).listFiles()?.sumOf { it.length() } ?: 0L

  private val budgetKiB = (Runtime.getRuntime().maxMemory() / (1024 * 8)).coerceIn(4096, 32768).toInt()
  private val memoryCache =
    object : LruCache<String, Bitmap>(budgetKiB) {
      override fun sizeOf(
        key: String,
        value: Bitmap,
      ): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

  fun trimMemory() {
    // Composed cells and widgets may still own the bitmap. Never recycle it on eviction.
    memoryCache.evictAll()
  }

  private fun cached(key: String) = memoryCache.get(key)?.takeUnless { it.isRecycled }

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
        synchronized(diskLock) {
          if (revision == generation.get()) bitmap?.also { memoryCache.put(key, it) } else null
        }
      }
    }
  }

  private fun extractStill(context: Context, uri: String): Bitmap? {
    val source = uri.toUri()
    if (source.scheme !in setOf("file", "content")) return null
    val frame = if (Build.VERSION.SDK_INT >= 27) runCatching {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, source)
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        val timeUs = duration?.let { it * 400L } ?: -1L
        retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 405)
      } finally { retriever.release() }
    }.getOrNull() else null
    return frame ?: if (Build.VERSION.SDK_INT >= 29) runCatching {
      context.contentResolver.loadThumbnail(source, Size(720, 405), null)
    }.getOrNull() else null
  }

  suspend fun load(
    context: Context,
    httpClient: OkHttpClient,
    url: String,
    offlineOnly: Boolean = false,
  ): Bitmap? {
    cached(url)?.let { return it }
    val revision = generation.get()
    val app = context.applicationContext
    return requests.join("$revision:$offlineOnly:$url") {
      downloads.withPermit {
        cached(url)?.let { return@withPermit it }
        if (revision != generation.get()) return@withPermit null
        val dir = directory(app)
        val file = File(dir, sha256Short(url) + ".img")
        val bytes = synchronized(diskLock) {
          val disk = store?.takeIf { it.directory == dir } ?: PosterStore(dir, DISK_LIMIT).also { store = it }
          disk.read(file)
        }
        val decoded = bytes?.let { runCatching { decodeSampled(it) }.getOrNull() }
        if (bytes != null && decoded == null) {
          synchronized(diskLock) {
            if (revision == generation.get() && store?.read(file)?.contentEquals(bytes) == true) store?.remove(file)
          }
        }
        val fetched = if (decoded == null && !offlineOnly && revision == generation.get()) {
          download(httpClient, url)
        } else {
          null
        }
        val bitmap = decoded ?: fetched?.second ?: return@withPermit null
        currentCoroutineContext().ensureActive()
        synchronized(diskLock) {
          if (revision != generation.get()) return@withPermit null
          if (fetched != null) runCatching { store?.put(file, fetched.first) }
          memoryCache.put(url, bitmap)
          bitmap
        }
      }
    }
  }

  private suspend fun download(client: OkHttpClient, url: String): Pair<ByteArray, Bitmap>? {
    return try {
      val request = Request.Builder().url(url).build()
      val call = client.newCall(request)
      call.timeout().timeout(20L, TimeUnit.SECONDS)
      call.awaitResponse().use { response ->
        val body = response.body
        val type = body.contentType()
        if (response.code != 200 || type != null && type.type != "image") return null
        val job = currentCoroutineContext()
        val bytes = body.byteStream().readImage(body.contentLength()) { job.ensureActive() } ?: return null
        job.ensureActive()
        val bitmap = decodeSampled(bytes) ?: return null
        bytes to bitmap
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      null
    }
  }

  fun clearCache(context: Context) {
    synchronized(diskLock) {
      generation.incrementAndGet()
      store = null
      memoryCache.evictAll()
      directory(context).listFiles()?.forEach { if (it.isFile) it.delete() }
    }
  }

  private fun decodeSampled(bytes: ByteArray): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    val maxDim = maxOf(opts.outWidth, opts.outHeight)
    if (opts.outWidth <= 0 || opts.outHeight <= 0 || maxDim > 16384) return null
    var sample = 1
    while (maxDim / sample > 1280) sample *= 2
    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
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
  placeholderContent: (@Composable () -> Unit)? = null,
) {
  val context = LocalContext.current
  val httpClient = koinInject<OkHttpClient>()
  val framePrefs = koinInject<FramePreferences>()
  val offline by framePrefs.offlineModeOnly.collectAsState()
  var bitmap by remember(url, localUri, offline) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(url, localUri, offline) {
    val result = url?.let { FrameImageCache.load(context, httpClient, it, offline) }
      ?: localUri?.let { FrameImageCache.localStill(context, it) }
    currentCoroutineContext().ensureActive()
    bitmap = result
  }

  Box(
    modifier = modifier.background(placeholderColor),
    contentAlignment = Alignment.Center,
  ) {
    val current = bitmap
    if (current != null && !current.isRecycled) {
      Image(
        bitmap = current.asImageBitmap(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      placeholderContent?.invoke()
    }
  }
}
