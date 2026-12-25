/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.gyrolet.mpvrx.domain.media.model.Video
import app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository
import app.gyrolet.mpvrx.utils.memory.BitmapMemoryCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** The sizes covers are loaded in. There are few, so that one screen finds what another has loaded. */
enum class CoverSize(
  val px: Int,
) {
  ROW(192),
  CARD(480),
  PAGE(960),
}

/**
 * Loads the covers of songs: the picture inside the file, the image beside it, or the one that was
 * found for it online. The songs of an album share their image, which is then read once.
 */
class MusicCovers(
  private val context: Context,
  private val thumbnails: ThumbnailRepository,
  private val online: CoverArtArchiveRepository,
) {
  private val images = BitmapMemoryCache<String>(heapDivisor = 16, maxSizeMiB = 24)

  /** Changes when every cover has to be read again. */
  val revision: StateFlow<Long> get() = thumbnails.cacheRevision

  /** What is already in memory, so that a list that comes back shows its covers at once. */
  fun peek(
    song: MusicSong,
    size: CoverSize,
  ): Bitmap? =
    (if (song.hasPicture) thumbnails.peekThumbnailFromMemory(song.toVideo(), size.px, size.px) else null)
      ?: song.artworkUri?.let { images[keyOf(it, size)] }

  suspend fun load(
    song: MusicSong,
    size: CoverSize,
  ): Bitmap? {
    if (song.hasPicture) thumbnails.getThumbnail(song.toVideo(), size.px, size.px)?.let { return it }
    val address = song.artworkUri ?: return null
    val key = keyOf(address, size)
    images[key]?.let { return it }
    val image =
      withContext(Dispatchers.IO) { decode(Uri.parse(address), size.px) }
        // Android may have cleared what was downloaded.
        ?: if (address.startsWith("file:")) online.loadArtworkBitmap(song.title, song.artist, song.album.ifBlank { null }, song.durationMs) else null
    if (image != null) images.put(key, image)
    return image
  }

  private fun decode(
    uri: Uri,
    px: Int,
  ): Bitmap? =
    try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
      var sample = 1
      while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
      if (bounds.outWidth <= 0) {
        null
      } else {
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
      }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      null
    }

  private fun keyOf(
    address: String,
    size: CoverSize,
  ) = "${size.name}|$address"
}

/** The form in which the shared players, thumbnails and “Share” take a file. */
internal fun MusicSong.toVideo(): Video =
  Video(
    id = id,
    title = title,
    displayName = fileName.ifBlank { title },
    path = path,
    uri = Uri.parse(path),
    duration = durationMs,
    durationFormatted = "",
    size = size,
    sizeFormatted = "",
    dateModified = modifiedAt,
    dateAdded = addedAt,
    mimeType = "audio/*",
    bucketId = "",
    bucketDisplayName = "",
    width = 0,
    height = 0,
    fps = 0f,
    resolution = "",
    isAudio = true,
  )
