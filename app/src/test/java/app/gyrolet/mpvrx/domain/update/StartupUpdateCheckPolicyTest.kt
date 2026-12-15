// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupUpdateCheckPolicyTest {
  @Test
  fun throttlesRapidAutoChecksAndAllowsChecksAfterCooldownOrClockSkew() {
    val t0 = 1_700_000_000_000L
    assertTrue(StartupUpdateCheckPolicy.shouldRunAutoCheck(lastSuccessfulCheckAtMs = 0L, nowMs = t0))
    assertFalse(
      StartupUpdateCheckPolicy.shouldRunAutoCheck(
        lastSuccessfulCheckAtMs = t0,
        nowMs = t0 + StartupUpdateCheckPolicy.AUTO_CHECK_THROTTLE_MS - 1L,
      ),
    )
    assertTrue(
      StartupUpdateCheckPolicy.shouldRunAutoCheck(
        lastSuccessfulCheckAtMs = t0,
        nowMs = t0 + StartupUpdateCheckPolicy.AUTO_CHECK_THROTTLE_MS,
      ),
    )
    assertTrue(StartupUpdateCheckPolicy.shouldRunAutoCheck(lastSuccessfulCheckAtMs = t0, nowMs = t0 - 5_000L))
  }

  @Test
  fun snoozesDismissedTagWithinWindowButPromptsForNewerTagOrReadyApk() {
    val t0 = 1_700_000_000_000L
    assertTrue(
      StartupUpdateCheckPolicy.shouldAutoPrompt(
        tagName = "v0.8.0",
        dismissedTag = null,
        dismissedAtMs = 0L,
        readyToInstall = false,
        nowMs = t0,
      ),
    )
    // User chose Later for v0.8.0: suppress automatic re-prompt within 24 hours.
    assertFalse(
      StartupUpdateCheckPolicy.shouldAutoPrompt(
        tagName = "v0.8.0",
        dismissedTag = "v0.8.0",
        dismissedAtMs = t0,
        readyToInstall = false,
        nowMs = t0 + StartupUpdateCheckPolicy.LATER_SNOOZE_MS - 1L,
      ),
    )
    // Once 24 hours elapse, prompt again.
    assertTrue(
      StartupUpdateCheckPolicy.shouldAutoPrompt(
        tagName = "v0.8.0",
        dismissedTag = "v0.8.0",
        dismissedAtMs = t0,
        readyToInstall = false,
        nowMs = t0 + StartupUpdateCheckPolicy.LATER_SNOOZE_MS,
      ),
    )
    // A newer release immediately bypasses the previous version's Later dismissal.
    assertTrue(
      StartupUpdateCheckPolicy.shouldAutoPrompt(
        tagName = "v0.8.1",
        dismissedTag = "v0.8.0",
        dismissedAtMs = t0,
        readyToInstall = false,
        nowMs = t0 + 1_000L,
      ),
    )
    // A verified APK already downloaded and ready to install always prompts.
    assertTrue(
      StartupUpdateCheckPolicy.shouldAutoPrompt(
        tagName = "v0.8.0",
        dismissedTag = "v0.8.0",
        dismissedAtMs = t0,
        readyToInstall = true,
        nowMs = t0 + 1_000L,
      ),
    )
    // Clock moving backwards never permanently suppresses updates.
    assertTrue(
      StartupUpdateCheckPolicy.shouldAutoPrompt(
        tagName = "v0.8.0",
        dismissedTag = "v0.8.0",
        dismissedAtMs = t0,
        readyToInstall = false,
        nowMs = t0 - 1_000L,
      ),
    )
  }
}
