/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import app.gyrolet.mpvrx.ui.player.RepeatMode
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatRuntime
import java.util.Locale

fun songCount(count: Int): String = countOf(count, "song")

/** The length of a song: “3:45”, or “1:02:45” from an hour on. Empty when it is not known. */
fun formatLength(ms: Long): String {
  if (ms <= 0L) return ""
  val seconds = ((ms + 500L) / 1000L).coerceAtLeast(1L)
  val hours = seconds / 3600
  val minutes = seconds / 60 % 60
  val rest = String.format(Locale.ROOT, "%02d", seconds % 60)
  return if (hours > 0) "$hours:${String.format(Locale.ROOT, "%02d", minutes)}:$rest" else "$minutes:$rest"
}

/** The length of a list: “48 min” or “3h 12m”. Empty when it is not known. */
fun formatTotalLength(ms: Long): String = if (ms <= 0L) "" else formatRuntime(((ms + 30_000L) / 60_000L).toInt().coerceAtLeast(1))

/** Joins what is known: “Artist · 3:45”. */
fun joinFacts(vararg facts: String?): String = facts.filterNot { it.isNullOrBlank() }.joinToString(" · ")

val MusicSong.facts: String get() = joinFacts(artistLabel, formatLength(durationMs))

val MusicAlbum.facts: String get() = joinFacts(artist, year.takeIf { it > 0 }?.toString())

fun List<MusicSong>.facts(): String = joinFacts(songCount(size), formatTotalLength(sumOf { it.durationMs }))

/** What comes after the current song: “8 more songs · 31 min”. */
internal fun queueFacts(queue: PlaybackQueueState): String {
  if (queue.repeatMode == RepeatMode.ONE) return "This song repeats"
  val upcoming = PlaybackQueueReducer.upcomingEntries(queue)
  if (upcoming.isEmpty()) {
    return when {
      queue.repeatMode == RepeatMode.ALL && queue.items.size > 1 -> "Starts again after this song"
      queue.repeatMode == RepeatMode.ALL -> "This song repeats"
      else -> "Last song"
    }
  }
  val length = queue.items.sumOf { if (it.queueEntryId in upcoming) (it.durationSeconds ?: 0).toLong() else 0L } * 1000L
  return joinFacts(countOf(upcoming.size, "more song", "more songs"), formatTotalLength(length))
}
