/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.player

import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.getTrackSelectionId

/** What is saved with a video about its subtitles. */
internal data class SubtitleChoice(
  /** A number as [SubtitleNumbers] counts, or [NONE] or [OFF]. */
  val main: Int,
  val second: Int,
  /** Files that someone added. They are there again the next time. */
  val files: List<String>,
) {
  companion object {
    /** Someone switched the subtitles of this video off. */
    const val OFF = -1

    /** Nobody chose anything, for example because there were no subtitles. */
    const val NONE = 0
  }
}

/**
 * The subtitle files of the video that is playing. The player screen attaches them, but the playback service
 * may be the one that saves where the video was left, so both ask here.
 */
internal object AttachedSubtitles {
  private var video = 0L
  private val files = linkedSetOf<String>()

  /** Where the files come from, by the path that the player reads them from. */
  private val sources = mutableMapOf<String, String>()
  private var isDecided = false
  private var isSwitchedOff = false

  /** Files that someone picked or that Frame downloaded for this video. */
  val added: List<String> get() = forThisVideo { files.toList() }

  /** Whether the subtitles are chosen: as they were the last time, automatically, or by hand. */
  val isSettled: Boolean get() = forThisVideo { isDecided }

  fun settle(isSwitchedOff: Boolean = false) =
    forThisVideo {
      isDecided = true
      this.isSwitchedOff = isSwitchedOff
    }

  fun add(
    path: String,
    source: String,
    isSaved: Boolean,
  ) = forThisVideo {
    sources[path] = source
    if (isSaved) files += source
  }

  /** Files that belong to this video, whether or not they can be read right now. */
  fun keep(sources: Collection<String>) = forThisVideo { files += sources }

  fun sourceOf(path: String): String = forThisVideo { sources[path] ?: path }

  /** The number that the player gave to a file. */
  fun trackOf(source: String): Int? = paths().entries.firstOrNull { (_, path) -> path != null && sourceOf(path) == source }?.key

  /** Forgets a file and says which track showed it. */
  fun remove(source: String): Int? {
    val track = trackOf(source)
    forThisVideo {
      files -= source
      sources.values.removeAll { it == source }
    }
    return track
  }

  fun numbers(saved: List<String> = added): SubtitleNumbers {
    val paths = paths()
    val attached = paths.mapNotNull { (id, path) -> path?.let { id to sourceOf(it) } }.toMap()
    return SubtitleNumbers(embedded = paths.size - attached.size, saved = saved, attached = attached)
  }

  /** Null as long as nothing is decided, so what was saved before has to stay. */
  fun choiceToSave(): SubtitleChoice? {
    if (!isSettled) return null
    val saved = added
    val numbers = numbers(saved)
    val main = getTrackSelectionId("sid")
    val second = getTrackSelectionId("secondary-sid")
    return SubtitleChoice(
      main =
        when {
          main > 0 -> numbers.toSave(main)
          forThisVideo { isSwitchedOff } -> SubtitleChoice.OFF
          else -> SubtitleChoice.NONE
        },
      second = if (second > 0) numbers.toSave(second) else SubtitleChoice.OFF,
      files = saved,
    )
  }

  /**
   * The paths of all subtitle tracks by their number, null for those inside the video. Read from the player,
   * because its list of tracks reaches the screen a little later. Never called while this object is locked:
   * the player has a lock of its own.
   */
  private fun paths(): Map<Int, String?> =
    (0 until (PlaybackSession.getPropertyInt("track-list/count") ?: 0))
      .filter { PlaybackSession.getPropertyString("track-list/$it/type") == "sub" }
      .mapNotNull { index ->
        PlaybackSession.getPropertyInt("track-list/$index/id")?.let { id ->
          id to PlaybackSession.getPropertyString("track-list/$index/external-filename")?.takeIf(String::isNotBlank)
        }
      }.toMap()

  private inline fun <T> forThisVideo(action: () -> T): T =
    synchronized(this) {
      val current = PlaybackSession.state.value.generation
      if (current != video) {
        video = current
        files.clear()
        sources.clear()
        isDecided = false
        isSwitchedOff = false
      }
      action()
    }
}
