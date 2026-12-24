/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import androidx.core.net.toUri
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Files that belong to one title or are the same file twice. Shown for review, never removed by Frame. */
data class DuplicateGroup(
  val key: String,
  val title: String,
  /** At least two, the one Frame plays first. */
  val files: List<LibraryMediaEntity>,
  /** The same file in several places, as opposed to different versions of a title. */
  val isCopy: Boolean,
) {
  /** Space that keeping only the largest file would free. */
  val spareBytes: Long get() = files.sumOf { it.fileSize } - files.maxOf { it.fileSize }
}

data class LibraryHealth(
  val folders: List<LibraryFolderEntity> = emptyList(),
  /** Movies and clips Frame could not identify. */
  val unidentifiedMovies: List<LibraryMediaEntity> = emptyList(),
  /** Shows without details, with their episodes. */
  val unidentifiedShows: Map<String, List<LibraryMediaEntity>> = emptyMap(),
  val duplicates: List<DuplicateGroup> = emptyList(),
  val missing: List<LibraryMediaEntity> = emptyList(),
) {
  val unidentifiedCount: Int get() = unidentifiedMovies.size + unidentifiedShows.size
  val foldersToReconnect: List<LibraryFolderEntity> get() = folders.filter { it.access != FolderAccess.AVAILABLE }
}

/** What in the library may need the user's attention, for the Library's management screens. */
class FrameLibraryHealth(
  store: FrameLibraryStore,
  dao: LibraryDao,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  /** Null until the library has loaded. */
  val health: StateFlow<LibraryHealth?> =
    combine(store.snapshot, dao.observeMissingMedia(), dao.observeFolders()) { library, missing, folders ->
      if (!library.isLoaded) {
        null
      } else {
        LibraryHealth(
          folders = folders,
          unidentifiedMovies = library.movies.filter { it.mediaKind == LocalMediaKind.UNMATCHED.name },
          unidentifiedShows = library.shows.filterValues { episodes -> episodes.none { it.seriesTmdbId != null } },
          duplicates = findDuplicates(library),
          missing = reallyMissing(missing, library.media) { DocumentKey.from(it.documentUri.toUri()) },
        )
      }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)
}

internal fun findDuplicates(library: LibrarySnapshot): List<DuplicateGroup> {
  val groups = ArrayList<DuplicateGroup>()
  for (files in library.versions.titlesWithSeveralFiles) {
    val sizes = files.map { it.fileSize }.filter { it > 0 }
    groups.add(DuplicateGroup("title:${files.minOf { it.id }}", titleOf(files.first(), library), files, isCopy = sizes.size > sizes.distinct().size))
  }
  // About files Frame could not identify only name and size are known. Both have to agree.
  library.media
    .filter { it.fileSize > 0 }
    .groupBy { it.fileSize to comparableName(it.fileName) }
    .values
    .filter { files -> files.size > 1 && files.map { library.versions.mainOf(it).id }.distinct().size > 1 }
    .forEach { files -> groups.add(DuplicateGroup("file:${files.minOf { it.id }}", titleOf(files.first(), library), files, isCopy = true)) }
  return groups.sortedWith(compareByDescending<DuplicateGroup> { it.isCopy }.thenByDescending { it.spareBytes }.thenBy { it.key })
}

/** A file that turned up again under another entry is not missing. */
internal fun <K> reallyMissing(
  missing: List<LibraryMediaEntity>,
  available: List<LibraryMediaEntity>,
  keyOf: (LibraryMediaEntity) -> K,
): List<LibraryMediaEntity> {
  if (missing.isEmpty()) return missing
  val present = available.mapTo(hashSetOf(), keyOf)
  return missing.filter { keyOf(it) !in present }
}

private fun titleOf(
  file: LibraryMediaEntity,
  library: LibrarySnapshot,
): String {
  if (file.mediaKind != LocalMediaKind.EPISODE.name) return file.title
  val show = library.showKeyOf(file)?.let(library::seriesOf)?.title ?: file.title
  return listOfNotNull(show, file.episodeCode()).joinToString(" · ")
}

/** Leaves out what file managers add to a copy: "Film (1)", "Film - Copy". */
private val copyMark = Regex("""(?i)[\s._-]*(\(\d{1,2}\)|copy(\s*\(?\d{1,2}\)?)?)$""")

private fun comparableName(fileName: String): String =
  fileName.substringBeforeLast('.').replace(copyMark, "").lowercase().filter(Char::isLetterOrDigit)
