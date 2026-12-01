/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.compose.koinInject
import java.io.File
import java.security.MessageDigest

/**
 * Lightweight two-tier (LruCache + disk) bitmap cache for TMDB posters, backdrops, stills,
 * and cast portraits without introducing extra image-loader dependencies.
 */
object FrameImageCache {
  private val memoryCache =
    object : LruCache<String, Bitmap>(32 * 1024) { // ~32 MB in KiB
      override fun sizeOf(
        key: String,
        value: Bitmap,
      ): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

  suspend fun load(
    context: Context,
    httpClient: OkHttpClient,
    url: String,
    offlineOnly: Boolean = false,
  ): Bitmap? {
    memoryCache.get(url)?.takeUnless { it.isRecycled }?.let { return it }

    return withContext(Dispatchers.IO) {
      val cacheDir = File(context.cacheDir, "frame_images").apply { if (!exists()) mkdirs() }
      val diskFile = File(cacheDir, "${sha256Short(url)}.img")

      if (diskFile.isFile && diskFile.length() > 0L) {
        val decoded = decodeSampled(diskFile.readBytes())
        if (decoded != null) {
          memoryCache.put(url, decoded)
          return@withContext decoded
        }
      }

      if (offlineOnly) return@withContext null

      runCatching {
        val req = Request.Builder().url(url).build()
        httpClient.newCall(req).execute().use { response ->
          if (!response.isSuccessful) return@runCatching null
          val bytes = response.body.bytes()
          val bitmap = decodeSampled(bytes) ?: return@runCatching null
          runCatching { diskFile.writeBytes(bytes) }
          memoryCache.put(url, bitmap)
          bitmap
        }
      }.getOrNull()
    }
  }

  fun clearCache(context: Context) {
    memoryCache.evictAll()
    runCatching { File(context.cacheDir, "frame_images").deleteRecursively() }
  }

  private fun decodeSampled(bytes: ByteArray): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    val maxDim = maxOf(opts.outWidth, opts.outHeight)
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
  placeholderContent: (@Composable () -> Unit)? = null,
) {
  val context = LocalContext.current
  val httpClient = koinInject<OkHttpClient>()
  val framePrefs = koinInject<FramePreferences>()
  var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(url) {
    bitmap =
      if (!url.isNullOrBlank()) {
        FrameImageCache.load(context, httpClient, url, framePrefs.offlineModeOnly.get())
      } else {
        null
      }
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
