// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.core

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class FrameImageCacheTest {
  @Test
  fun offlineHitsSurviveMemoryEvictionAndCorruptFilesCannotBeReused() =
    runBlocking {
      val base = InstrumentationRegistry.getInstrumentation().targetContext
      val dir = File(base.cacheDir, "images-test-" + System.nanoTime())
      val context =
        object : ContextWrapper(base) {
          override fun getApplicationContext(): Context = this

          override fun getCacheDir() = dir
        }
      val url = "https://example.invalid/poster/" + System.nanoTime()
      val bytes =
        ByteArrayOutputStream()
          .also {
            Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
          }.toByteArray()
      val calls = AtomicInteger()
      val client =
        OkHttpClient
          .Builder()
          .addInterceptor { chain ->
            calls.incrementAndGet()
            Response
              .Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .body(bytes.toResponseBody("image/png".toMediaType()))
              .build()
          }.build()
      try {
        assertNull(FrameImageCache.load(context, client, url, true))
        val hits = List(12) { async { FrameImageCache.load(context, client, url) } }.awaitAll()
        assertEquals(1, calls.get())
        val visible = requireNotNull(hits.first())
        FrameImageCache.trimMemory()
        assertFalse(visible.isRecycled)
        assertNotNull(FrameImageCache.load(context, client, url, true))
        FrameImageCache.trimMemory()
        File(dir, "frame_images").listFiles()!!.single().writeBytes(ByteArray(bytes.size))
        assertNull(FrameImageCache.load(context, client, url, true))
        assertEquals(1, calls.get())
        assertNotNull(FrameImageCache.load(context, client, url))
        assertEquals(2, calls.get())
        FrameImageCache.clearCache(context)
        assertNull(FrameImageCache.load(context, client, url, true))
        assertEquals(2, calls.get())
      } finally {
        FrameImageCache.clearCache(context)
        dir.deleteRecursively()
      }
    }
}
