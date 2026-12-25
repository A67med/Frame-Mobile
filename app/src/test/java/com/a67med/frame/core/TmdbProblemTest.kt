// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class TmdbProblemTest {
  @Test
  fun causesOneCanFixSayWhere() {
    assertTrue("Settings → TMDB" in tmdbProblem(TmdbMissingKeyException()))
    assertTrue("Settings → TMDB" in tmdbProblem(TmdbHttpException(401, "")))
    assertTrue("Settings" in tmdbProblem(TmdbOfflineException()))
  }

  @Test
  fun offlineModeAndAMissingConnectionAreToldApart() {
    assertEquals("Offline mode is on. You can turn it off in Settings.", tmdbProblem(TmdbOfflineException()))
    assertEquals("There is no internet connection.", tmdbProblem(UnknownHostException("api.example.com")))
  }

  @Test
  fun technicalMessagesNeverReachTheScreen() {
    val raw = "Unable to resolve host \"api.example.com\": No address associated with hostname"
    for (error in listOf(UnknownHostException(raw), SocketTimeoutException(raw), IOException(raw), IllegalStateException(raw), TmdbHttpException(503, raw), null)) {
      assertFalse(tmdbProblem(error).contains("resolve host"))
      assertTrue(tmdbProblem(error).endsWith("."))
    }
  }
}
