/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.player

/** Where a subtitle comes from, which decides what can be done with it. */
enum class SubtitleOrigin {
  /** Part of the video. */
  EMBEDDED,

  /** Found next to the video. */
  BESIDE,

  /** Picked by someone, so only the link to the video is Frame’s. */
  ADDED,

  /** Downloaded or made by Frame. */
  OWN,
}

/**
 * The player numbers subtitles in the order they are added, and files are not found in the same order every
 * time. So the number that is saved with a video counts its embedded subtitles first, then the files that
 * are saved with it, and then all others.
 */
internal class SubtitleNumbers(
  private val embedded: Int,
  /** Files that are saved with the video. */
  saved: List<String>,
  /** The files that are there now by the number the player gave them. */
  private val attached: Map<Int, String>,
) {
  private val files = (saved + attached.toSortedMap().values).distinct()

  fun toSave(track: Int): Int = attached[track]?.let { embedded + 1 + files.indexOf(it) } ?: track

  /** Null when the file is not there, or not yet. */
  fun toChoose(saved: Int): Int? {
    if (saved <= embedded) return saved
    val file = files.getOrNull(saved - embedded - 1) ?: return null
    return attached.entries.firstOrNull { it.value == file }?.key
  }
}
