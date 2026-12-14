// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ImageRequestsTest {
  @Test
  fun sharedDownloadSurvivesOneCancellationAndStopsAfterLastSubscriber() =
    runTest {
      val requests = ImageRequests<Int>(this)
      var calls = 0

      suspend fun get() =
        requests.join("url") {
          calls++
          delay(50)
          42
        }
      val first = async { get() }
      val second = async { get() }
      yield()
      first.cancelAndJoin()
      assertEquals(42, second.await())
      assertEquals(1, calls)
      var cancelled = false
      val last =
        async {
          requests.join("another") {
            try {
              awaitCancellation()
            } finally {
              cancelled = true
            }
          }
        }
      yield()
      yield()
      last.cancelAndJoin()
      yield()
      assertTrue(cancelled)
    }

  @Test
  fun rejectTruncatedEmptyOrOversizedStreamsIncludingUnknownLengths() {
    assertNull(byteArrayOf(1).inputStream().readImage(2) {})
    assertNull(byteArrayOf().inputStream().readImage(-1) {})
    assertNull(ByteArray(MAX_IMAGE_BYTES + 1).inputStream().readImage(-1) {})
    assertNull(byteArrayOf(1).inputStream().readImage(MAX_IMAGE_BYTES + 1L) {})
    assertArrayEquals(byteArrayOf(1), byteArrayOf(1).inputStream().readImage(-1) {})
  }

  @Test
  fun diskHitsPromoteEntriesAndPartialFilesAreRemoved() {
    val root = Files.createTempDirectory("poster-test").toFile()
    try {
      val interrupted = File(root, "abandoned.tmp").apply { writeText("x") }
      val store = PosterStore(root, 4)
      assertFalse(interrupted.exists())
      val a = File(root, "a.img")
      val b = File(root, "b.img")
      val c = File(root, "c.img")
      val data = byteArrayOf(1, 2)
      store.put(a, data)
      store.put(b, data)
      assertArrayEquals(data, store.read(a))
      store.put(c, data)
      assertNull(store.read(b))
      assertArrayEquals(data, PosterStore(root, 4).read(a))
      c.writeText("x")
      assertNull(store.read(c))
      assertFalse(c.exists())
      assertTrue(root.listFiles()!!.none { it.extension == "tmp" })
    } finally {
      root.deleteRecursively()
    }
  }
}
