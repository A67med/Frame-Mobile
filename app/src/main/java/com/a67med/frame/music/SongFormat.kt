/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** What a song is made of. This is read from the file when somebody asks for it. 0 stands for unknown. */
@Immutable
data class SongFormat(
  val sampleRate: Int = 0,
  val bits: Int = 0,
  val channels: Int = 0,
  /** In bits per second, on average. */
  val bitrate: Int = 0,
) {
  /** “44.1 kHz · 16 bit · Stereo · 912 kbps” */
  val facts: String
    get() =
      joinFacts(
        sampleRate.takeIf { it > 0 }?.let { "${String.format(Locale.ROOT, "%.1f", it / 1000f).removeSuffix(".0")} kHz" },
        bits.takeIf { it > 0 }?.let { "$it bit" },
        when (channels) {
          0 -> null
          1 -> "Mono"
          2 -> "Stereo"
          else -> "$channels channels"
        },
        bitrate.takeIf { it > 0 }?.let { "${(it + 500) / 1000} kbps" },
      )

  companion object {
    suspend fun read(
      context: Context,
      song: MusicSong,
    ): SongFormat =
      withContext(Dispatchers.IO) {
        val average = if (song.durationMs > 0) (song.size * 8_000L / song.durationMs).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else 0
        val extractor = MediaExtractor()
        try {
          extractor.setDataSource(context, Uri.parse(song.path), null)
          val track = (0 until extractor.trackCount).map(extractor::getTrackFormat).firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
          SongFormat(
            sampleRate = track.number(MediaFormat.KEY_SAMPLE_RATE),
            bits = track.number(BITS_PER_SAMPLE),
            channels = track.number(MediaFormat.KEY_CHANNEL_COUNT),
            bitrate = track.number(MediaFormat.KEY_BIT_RATE).takeIf { it > 0 } ?: average,
          )
        } catch (_: Exception) {
          // Android does not know every format mpv plays.
          SongFormat(bitrate = average)
        } finally {
          extractor.release()
        }
      }

    private fun MediaFormat?.number(key: String): Int = if (this != null && containsKey(key)) runCatching { getInteger(key) }.getOrDefault(0) else 0

    /** Set for formats without loss. It has no constant in [MediaFormat]. */
    private const val BITS_PER_SAMPLE = "bits-per-sample"
  }
}
