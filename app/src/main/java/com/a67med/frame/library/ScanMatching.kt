// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

private val separators = Regex("""[^\p{L}\p{N}]+""")
private val accents = Regex("""\p{Mn}+""")

internal fun normalizedTitle(title: String): String =
  Normalizer
    .normalize(title.lowercase(), Normalizer.Form.NFD)
    .replace(accents, "")
    .replace(separators, " ")
    .trim()

internal data class ScanQuery(
  val title: String,
  val year: Int?,
  val tv: Boolean,
) {
  fun choose(results: List<TmdbMediaSummary>): Int? {
    if (title.isBlank()) return null
    val words = title.split(" ").sorted()
    val ranked =
      results
        .distinctBy { it.id }
        .mapNotNull { hit ->
          if (hit.id <= 0 || hit.adult || hit.mediaType != null && hit.mediaType != (if (tv) "tv" else "movie")) {
            return@mapNotNull null
          }
          val date = if (tv) hit.firstAirDate else hit.releaseDate
          val actualYear = date?.take(4)?.toIntOrNull()
          if (year != null && year != actualYear) return@mapNotNull null
          val names = if (tv) listOfNotNull(hit.name, hit.originalName) else listOfNotNull(hit.title, hit.originalTitle)
          val score =
            names.maxOfOrNull { name ->
              val normalized = normalizedTitle(name)
              when {
                normalized == title -> 100
                normalized.replace(" ", "") == title.replace(" ", "") && title.length >= 6 -> 95
                year != null && words.size >= 3 && normalized.split(" ").sorted() == words -> 85
                else -> 0
              }
            } ?: 0
          if (score == 0) null else hit.id to score
        }.sortedByDescending { it.second }
    val best = ranked.firstOrNull() ?: return null
    return best.first.takeIf { best.second - (ranked.getOrNull(1)?.second ?: 0) >= 10 }
  }
}

internal fun LibraryMediaEntity.scanQuery() =
  ScanQuery(normalizedTitle(parsedTitle), parsedYear, mediaKind == LocalMediaKind.EPISODE.name)

// Per-scan memoization includes negative answers. Cancellation never publishes an incomplete entry.
internal class ScanMemo<K : Any, V> {
  private class Entry<V> {
    val lock = Mutex()
    var value: V? = null
    var complete = false
  }

  private val entries = ConcurrentHashMap<K, Entry<V>>()

  suspend fun get(
    key: K,
    fetch: suspend () -> V,
  ): V {
    val entry = entries.computeIfAbsent(key) { Entry() }
    return entry.lock.withLock {
      if (!entry.complete) {
        entry.value = fetch()
        entry.complete = true
      }
      @Suppress("UNCHECKED_CAST")
      entry.value as V
    }
  }
}

internal class ScanPacer {
  private val mutex = Mutex()
  private var lastStart: Long? = null

  suspend fun <T> request(fetch: suspend () -> Result<T>): Result<T> {
    mutex.withLock {
      lastStart?.let { delay(150L - (System.nanoTime() - it) / 1_000_000L) }
      lastStart = System.nanoTime()
    }
    return fetch()
  }
}

internal class ScanIndex(
  val existing: Map<DocumentKey?, List<LibraryMediaEntity>>,
  /** Folders still in the library. Null treats every row as part of one. */
  private val activeFolders: Set<Long>? = null,
) {
  val discovered = linkedMapOf<DocumentKey, Pair<LibraryFolderEntity, LocalDocument>>()
  val successful = mutableSetOf<Long>()

  // Only complete listings can supply negative evidence. A failed listing is never added.
  fun include(
    folder: LibraryFolderEntity,
    files: Map<DocumentKey, LocalDocument>,
  ) {
    successful.add(folder.id)
    for ((key, file) in files) {
      if (key !in discovered || existing[key]?.any { it.documentUri == file.uri && it.available } == true) {
        discovered[key] = folder to file
      }
    }
  }

  // Path-backed providers change the document ID on rename. Require independent evidence
  // within one directory, and reject collisions even when one copy is still present.
  private data class Signature(
    val folder: Long,
    val path: String,
    val bytes: Long,
    val modified: Long,
  )

  fun renames(): Map<DocumentKey, LibraryMediaEntity> {
    if (discovered.keys.all { it in existing }) return emptyMap()
    val old =
      existing.values
        .flatten()
        .filter { it.available && it.fileSize > 0 && it.lastModified > 0 }
        .groupBy { Signature(it.folderId, it.relativePath, it.fileSize, it.lastModified) }
    val current =
      discovered.entries.groupBy { (_, source) ->
        val (folder, file) = source
        Signature(folder.id, file.relativePath, file.size, file.modified)
      }
    val missing = missing().mapTo(hashSetOf()) { it.id }
    return buildMap {
      for ((signature, files) in current) {
        val (key, source) = files.singleOrNull() ?: continue
        if (key in existing || key.authority != "com.android.externalstorage.documents") continue
        val previous = old[signature]?.singleOrNull() ?: continue
        if (previous.id !in missing) continue
        val before = MediaFilenameParser.parse(previous.fileName, previous.relativePath)
        val after = MediaFilenameParser.parse(source.second.name, source.second.relativePath)
        if (before.title.isNotBlank() &&
          before.copy(title = normalizedTitle(before.title)) ==
          after.copy(title = normalizedTitle(after.title))
        ) {
          put(key, previous)
        }
      }
    }
  }

  private data class MovedFile(
    val name: String,
    val bytes: Long,
    val modified: Long,
  )

  /**
   * A file moved to another folder keeps its name, size and time. It counts as the same file, with its
   * match and history, only when one file went away and one appeared with all three the same.
   */
  fun moves(alreadyFound: Map<DocumentKey, LibraryMediaEntity> = emptyMap()): Map<DocumentKey, LibraryMediaEntity> {
    val appeared = discovered.filterKeys { it !in existing && it !in alreadyFound }
    if (appeared.isEmpty()) return emptyMap()
    val claimed = alreadyFound.values.mapTo(hashSetOf()) { it.id }
    val gone = missing().mapTo(hashSetOf()) { it.id }
    val old =
      existing
        .filterKeys { it !in discovered }
        .values
        .flatten()
        .filter { row ->
          row.id !in claimed && row.fileSize > 0 && row.lastModified > 0 &&
            (row.id in gone || !row.available || activeFolders != null && row.folderId !in activeFolders)
        }.groupBy { MovedFile(it.fileName, it.fileSize, it.lastModified) }
    return buildMap {
      for ((file, keys) in appeared.entries.groupBy({ (_, source) -> source.second.let { MovedFile(it.name, it.size, it.modified) } }) { it.key }) {
        val key = keys.singleOrNull() ?: continue
        put(key, old[file]?.singleOrNull() ?: continue)
      }
    }
  }

  fun missing() =
    existing
      .asSequence()
      .filter { (key, _) -> key != null && key !in discovered }
      .flatMap { it.value.asSequence() }
      .filter { it.available && it.folderId in successful }
}

internal fun prepareScanItem(
  key: DocumentKey,
  folder: LibraryFolderEntity,
  file: LocalDocument,
  candidates: List<LibraryMediaEntity>,
): Pair<LibraryMediaEntity?, LibraryMediaEntity> {
  val previous =
    candidates.firstOrNull { it.documentUri == file.uri }
      ?: candidates.firstOrNull { it.available } ?: candidates.firstOrNull()
  val metadata =
    previous?.takeIf { it.matchedManually }
      ?: candidates.firstOrNull { it.matchedManually } ?: previous
  val path =
    key
      .takeIf { it.authority == "com.android.externalstorage.documents" }
      ?.id
      ?.substringAfter(':')
      ?.substringBeforeLast('/', "")
      ?: listOf(folder.displayName, file.relativePath).filter(String::isNotBlank).joinToString("/")
  val unchanged =
    previous != null &&
      previous.fileName == file.name &&
      previous.relativePath == file.relativePath &&
      previous.fileSize == file.size &&
      previous.lastModified == file.modified
  if (unchanged &&
    previous == metadata &&
    previous.available &&
    previous.documentUri == file.uri &&
    previous.folderId == folder.id &&
    previous.hidden == candidates.any { it.hidden }
  ) {
    return previous to previous
  }
  val parsed = MediaFilenameParser.parse(file.name, path)
  var item =
    (
      metadata ?: LibraryMediaEntity(
        folderId = folder.id,
        documentUri = file.uri,
        fileName = file.name,
        relativePath = file.relativePath,
        parsedTitle = parsed.title,
        title = parsed.title,
      )
    ).copy(
      id = previous?.id ?: 0,
      folderId = folder.id,
      documentUri = file.uri,
      fileName = file.name,
      relativePath = file.relativePath,
      fileSize = file.size,
      lastModified = file.modified,
      available = true,
      missingSince = null,
      hidden = candidates.any { it.hidden },
      addedAt = previous?.addedAt ?: System.currentTimeMillis(),
    )
  if (metadata?.tmdbId == null && metadata?.matchedManually != true) {
    item =
      item.copy(
        mediaKind = parsed.mediaKind.name,
        parsedTitle = parsed.title,
        parsedYear = parsed.year,
        seasonNumber = parsed.season,
        episodeNumber = parsed.episode,
        title = parsed.title,
      )
  }
  return previous to item
}
