/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchProgressEntity

/** What counts as unfinished and as playable, for everything that offers to go on watching. */
object ContinueWatchingEligibility {
  const val MIN_RESUME_POSITION_MS: Long = 10_000L

  fun isUnfinished(entry: WatchProgressEntity): Boolean =
    !entry.watched &&
      entry.positionMs >= MIN_RESUME_POSITION_MS &&
      (entry.durationMs <= 0L || entry.positionMs < entry.durationMs)

  fun isEligibleMedia(media: LibraryMediaEntity): Boolean = media.available && !media.hidden
}
