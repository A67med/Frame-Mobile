/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Pure throttling and dismissal-snooze rules for automatic startup update checks.
 */

package app.gyrolet.mpvrx.domain.update

import java.util.concurrent.TimeUnit

object StartupUpdateCheckPolicy {
  val AUTO_CHECK_THROTTLE_MS: Long = TimeUnit.MINUTES.toMillis(10)
  val LATER_SNOOZE_MS: Long = TimeUnit.HOURS.toMillis(24)

  fun shouldRunAutoCheck(
    lastSuccessfulCheckAtMs: Long,
    nowMs: Long,
  ): Boolean {
    if (lastSuccessfulCheckAtMs <= 0L) return true
    val elapsed = nowMs - lastSuccessfulCheckAtMs
    return elapsed < 0L || elapsed >= AUTO_CHECK_THROTTLE_MS
  }

  fun shouldAutoPrompt(
    tagName: String,
    dismissedTag: String?,
    dismissedAtMs: Long,
    readyToInstall: Boolean,
    nowMs: Long,
  ): Boolean {
    if (readyToInstall) return true
    if (dismissedTag.isNullOrBlank() || dismissedTag != tagName) return true
    if (dismissedAtMs <= 0L) return true
    val elapsed = nowMs - dismissedAtMs
    return elapsed < 0L || elapsed >= LATER_SNOOZE_MS
  }
}
