/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import android.content.Context
import app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository
import app.gyrolet.mpvrx.repository.lyrics.LyricsRepository
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleFileStore
import com.a67med.frame.data.RadarCacheDao
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.subtitles.TranslationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What Frame keeps on this device besides the library itself, and can do without. */
enum class StoredKind { ARTWORK, DETAILS, LYRICS, TRANSLATIONS, SUBTITLES }

/** Measures and clears everything Frame keeps, so that it is all found in one place. */
class FrameStorage(
  private val context: Context,
  private val radar: RadarCacheDao,
  private val music: MusicLibraryStore,
  private val lyrics: LyricsRepository,
  private val thumbnails: ThumbnailRepository,
  private val subtitles: OnlineSubtitleFileStore,
) {
  private val translations = TranslationStore(context)

  suspend fun sizes(): Map<StoredKind, Long> = withContext(Dispatchers.IO) { StoredKind.entries.associateWith { sizeOf(it) } }

  private suspend fun sizeOf(kind: StoredKind): Long =
    when (kind) {
      StoredKind.ARTWORK ->
        FrameImageCache.sizeBytes(context) + music.coversSize() +
          listOf(
            File(context.filesDir, "thumbnails"),
            File(context.cacheDir, "thumbnails"),
            File(context.cacheDir, "remote_images"),
            File(context.cacheDir, "network_images"),
          ).sumOf(::sizeOfFolder)
      StoredKind.DETAILS -> radar.sizeBytes() + music.detailsSize()
      StoredKind.LYRICS -> lyrics.savedSize()
      StoredKind.TRANSLATIONS -> translations.size()
      StoredKind.SUBTITLES -> subtitles.ownFiles().sumOf(File::length)
    }

  suspend fun clear(kind: StoredKind) =
    withContext(Dispatchers.IO) {
      when (kind) {
        StoredKind.ARTWORK -> {
          FrameImageCache.clearCache(context)
          music.forgetCovers()
          thumbnails.clearThumbnailCache()
        }
        StoredKind.DETAILS -> {
          radar.clearAll()
          music.forgetDetails()
        }
        StoredKind.LYRICS -> lyrics.forgetSaved()
        StoredKind.TRANSLATIONS -> translations.clear()
        StoredKind.SUBTITLES -> subtitles.deleteOwnFiles()
      }
    }

  private fun sizeOfFolder(folder: File): Long = folder.walkTopDown().filter(File::isFile).sumOf(File::length)
}
