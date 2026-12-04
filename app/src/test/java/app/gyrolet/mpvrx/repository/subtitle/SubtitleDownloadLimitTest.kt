// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.repository.subtitle

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class SubtitleDownloadLimitTest {
  private fun body(content: String, declaredLength: Long) = object : ResponseBody() {
    private val input = Buffer().writeUtf8(content)
    override fun contentType() = null
    override fun contentLength() = declaredLength
    override fun source() = input
  }

  @Test fun enforcesStreamingLimitWithOrWithoutLength() = runBlocking {
    assertEquals("test", body("test", -1).readSubtitleBytes(4).decodeToString())
    for (length in listOf(-1L, 4L, 5L)) {
      assertTrue(runCatching { body("test!", length).readSubtitleBytes(4) }.exceptionOrNull() is IOException)
    }
  }
  @Test fun cancelledDownloadStopsBeforeReadingTheResponseBody() = runBlocking {
    var checked = false
    val stopped = async(start = CoroutineStart.UNDISPATCHED) {
      kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]!!.cancel()
      checked = runCatching { body("subtitle", -1).readSubtitleBytes(32) }
        .exceptionOrNull() is kotlinx.coroutines.CancellationException
    }
    stopped.join()
    assertTrue(checked)
  }
}
