/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.koin.core.context.GlobalContext
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.player.PlaybackPhase
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PlayerPipTest {
  private fun waitUntil(message: String, timeoutMs: Long = 20000L, predicate: () -> Boolean) {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (!predicate()) {
      assertTrue(message, SystemClock.elapsedRealtime() < deadline)
      SystemClock.sleep(80)
    }
  }

  @get:Rule val compose = createEmptyComposeRule()

  @Test fun dedicatedButtonPinsThePlayingVideoWithItsOriginalAspectAndSession() {
    val runner = InstrumentationRegistry.getInstrumentation()
    val context = runner.targetContext
    assumeTrue(context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
    val folder = File(context.cacheDir, "shared_reports").apply { mkdirs() }
    val clip = File.createTempFile("pip-test-", ".mp4", folder)
    val timeout = GlobalContext.get().get<PlayerPreferences>().playerTimeToDisappear
    val previousTimeout = if (timeout.isSet()) timeout.get() else null
    try {
      timeout.set(120000)
      runner.context.assets.open("pip-test.mp4").use { input -> clip.outputStream().use(input::copyTo) }
      val uri = FileProvider.getUriForFile(context, context.packageName + ".provider", clip)
      val intent = Intent(context, PlayerActivity::class.java).setAction(Intent.ACTION_VIEW)
        .setDataAndType(uri, "video/mp4").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
      ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
        waitUntil("Video ready", timeoutMs = 90000L) { PlaybackSession.state.value.phase == PlaybackPhase.READY &&
          (PlaybackSession.getPropertyDouble("time-pos") ?: 0.0) > 0.1 }
        val generation = PlaybackSession.state.value.activeGeneration
        val position = PlaybackSession.getPropertyDouble("time-pos")!!
        scenario.onActivity { ViewModelProvider(it)[PlayerViewModel::class.java].showControls() }
        val label = context.getString(R.string.btn_label_pip)
        compose.onNodeWithContentDescription(label).performClick()
        waitUntil("Pinned window") {
          var pinned = false
          scenario.onActivity { activity ->
            pinned = activity.isInPictureInPictureMode
            val window = activity.window.decorView
            pinned = pinned && window.width > 0 && window.height > 0 &&
              kotlin.math.abs(window.width.toDouble() / window.height - 16.0 / 9) < 0.08
          }
          pinned
        }
        waitUntil("Playback advances in PiP") { (PlaybackSession.getPropertyDouble("time-pos") ?: 0.0) > position + 1 }
        assertEquals(generation, PlaybackSession.state.value.activeGeneration)
        assertTrue(PlaybackSession.getPropertyString("aid") !in listOf(null, "no"))
      }
    } finally {
      if (previousTimeout == null) timeout.delete() else timeout.set(previousTimeout)
      clip.delete()
    }
  }
}
