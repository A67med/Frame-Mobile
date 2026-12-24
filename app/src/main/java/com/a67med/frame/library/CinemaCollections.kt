/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbCollectionDetail
import com.a67med.frame.core.TmdbHttpException
import com.a67med.frame.data.CinemaCollectionDao
import com.a67med.frame.data.CinemaCollectionEntity
import com.a67med.frame.data.CinemaCollectionItemEntity
import com.a67med.frame.data.CollectionSortMode
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** One installment of a franchise as TMDB lists it. It says nothing about files on this device. */
@Serializable
data class CollectionPart(
  val id: Int,
  val title: String,
  val releaseDate: String? = null,
  val posterPath: String? = null,
  val backdropPath: String? = null,
  val overview: String = "",
)

data class CollectionEntry(
  /** `tmdb:<id>` or `local:<media id>`, as stored in [CinemaCollectionItemEntity]. */
  val key: String,
  val title: String,
  val releaseDate: String?,
  val posterPath: String?,
  val backdropPath: String?,
  val tmdbId: Int?,
  /** The local movie, or null when this installment is not on the device. */
  val media: LibraryMediaEntity?,
  /** Put here by the user, not by TMDB. */
  val addedByUser: Boolean,
  val isWatched: Boolean,
  val fraction: Float,
) {
  val year: String get() = releaseDate?.take(4).orEmpty()

  fun isReleased(today: LocalDate): Boolean {
    val date = releaseDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
    return !date.isAfter(today)
  }
}

data class CinemaCollection(
  val id: Long,
  val tmdbId: Int?,
  val name: String,
  val overview: String,
  val posterPath: String?,
  val backdropPath: String?,
  val sortMode: CollectionSortMode,
  val hidden: Boolean,
  /** In viewing order. */
  val entries: List<CollectionEntry>,
) {
  val isManual: Boolean get() = tmdbId == null
  val local: List<CollectionEntry> get() = entries.filter { it.media != null }
  val missing: List<CollectionEntry> get() = entries.filter { it.media == null }
  val watchedCount: Int get() = local.count { it.isWatched }

  /** What to play next: a movie already started, otherwise the first one not watched. */
  val next: CollectionEntry?
    get() = local.firstOrNull { !it.isWatched && it.fraction > 0f } ?: local.firstOrNull { !it.isWatched }
}

internal object CollectionParts {
  private val json = Json { ignoreUnknownKeys = true }

  fun decode(value: String): List<CollectionPart> =
    runCatching { json.decodeFromString<List<CollectionPart>>(value) }.getOrDefault(emptyList())

  fun encode(parts: List<CollectionPart>): String = json.encodeToString(parts)

  fun from(detail: TmdbCollectionDetail): List<CollectionPart> =
    detail.parts
      .filterNot { it.adult || it.id <= 0 }
      .distinctBy { it.id }
      .map {
        CollectionPart(it.id, it.displayTitle, it.displayDate, it.posterPath, it.backdropPath, it.overview.orEmpty())
      }
}

internal fun LibraryMediaEntity.collectionItemKey(): String =
  if (mediaKind == LocalMediaKind.MOVIE.name && tmdbId != null) "tmdb:$tmdbId" else "local:$id"

/**
 * Joins stored collections with the library. A movie belongs to a franchise only because TMDB says so
 * in that movie's own record, or because the user put it there; names are never compared.
 */
internal fun buildCollections(
  collections: List<CinemaCollectionEntity>,
  items: List<CinemaCollectionItemEntity>,
  library: LibrarySnapshot,
): List<CinemaCollection> {
  val itemsByCollection = items.groupBy { it.collectionId }
  val movies = library.movies
  val byItemKey = movies.associateBy { it.collectionItemKey() }
  val byFranchise = movies.filter { it.collectionTmdbId != null }.groupBy { it.collectionTmdbId }

  return collections.map { collection ->
    val choices = itemsByCollection[collection.id].orEmpty().sortedWith(compareBy({ it.position }, { it.addedAt }))
    val excluded = choices.filter { it.excluded }.mapTo(hashSetOf()) { it.itemKey }
    val entries = LinkedHashMap<String, CollectionEntry>()

    fun put(
      key: String,
      media: LibraryMediaEntity?,
      part: CollectionPart?,
      addedByUser: Boolean,
    ) {
      if (key in excluded || key in entries || media == null && part == null) return
      val record = media?.let(library::progressOf)
      entries[key] =
        CollectionEntry(
          key = key,
          title = media?.title?.takeIf(String::isNotBlank) ?: part?.title.orEmpty(),
          releaseDate = media?.releaseDate?.takeIf(String::isNotBlank) ?: part?.releaseDate ?: media?.parsedYear?.let { "$it-01-01" },
          posterPath = media?.posterPath ?: part?.posterPath,
          backdropPath = media?.backdropPath ?: part?.backdropPath,
          tmdbId = media?.tmdbId ?: part?.id,
          media = media,
          addedByUser = addedByUser,
          isWatched = record?.watched == true,
          fraction =
            record
              ?.takeIf { ContinueWatchingEligibility.isUnfinished(it) && it.durationMs > 0 }
              ?.let { (it.positionMs.toFloat() / it.durationMs).coerceIn(0f, 1f) } ?: 0f,
        )
    }

    for (part in CollectionParts.decode(collection.partsJson)) put("tmdb:${part.id}", byItemKey["tmdb:${part.id}"], part, false)
    if (collection.tmdbCollectionId != null) {
      byFranchise[collection.tmdbCollectionId].orEmpty().forEach { put(it.collectionItemKey(), it, null, false) }
    }
    for (choice in choices) {
      if (!choice.excluded) byItemKey[choice.itemKey]?.let { put(choice.itemKey, it, null, true) }
    }

    val mode = CollectionSortMode.fromStored(collection.sortMode)
    val byRelease =
      entries.values.sortedWith(
        compareBy<CollectionEntry> { it.releaseDate.isNullOrBlank() }.thenBy { it.releaseDate }.thenBy { it.title.lowercase() },
      )
    val positions = choices.filterNot { it.excluded }.associate { it.itemKey to it.position }
    val ordered =
      if (mode == CollectionSortMode.CUSTOM) {
        // An installment TMDB adds later has no place of the user's yet, so it goes to the end.
        byRelease.sortedBy { positions[it.key] ?: Int.MAX_VALUE }
      } else {
        byRelease
      }
    CinemaCollection(
      id = collection.id,
      tmdbId = collection.tmdbCollectionId,
      name = collection.name,
      overview = collection.overview,
      posterPath = collection.posterPath ?: ordered.firstNotNullOfOrNull { it.posterPath },
      backdropPath = collection.backdropPath ?: ordered.firstNotNullOfOrNull { it.backdropPath },
      sortMode = mode,
      hidden = collection.hidden,
      entries = ordered,
    )
  }
}

/** Stores franchises and the collections the user makes, and joins them with the library. */
class CinemaCollectionRepository(
  private val libraryDao: LibraryDao,
  private val dao: CinemaCollectionDao,
  private val tmdb: FrameTmdbClient,
  private val preferences: FramePreferences,
  store: FrameLibraryStore,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val syncMutex = Mutex()

  /** Null until the library has loaded. Franchises without a local movie are left out. */
  val collections: StateFlow<List<CinemaCollection>?> =
    combine(dao.observeCollections(), dao.observeItems(), store.snapshot) { entities, items, library ->
      if (!library.isLoaded) return@combine null
      buildCollections(entities, items, library).filter { it.isManual || it.local.isNotEmpty() }
    }.stateIn(scope, SharingStarted.WhileSubscribed(15_000), null)

  /**
   * Asks TMDB which franchise each matched movie belongs to, once per movie, and refreshes installment
   * lists that are a month old. Stops at the first network failure; the next scan carries on.
   */
  suspend fun sync() {
    if (!canLookUp()) return
    withContext(Dispatchers.IO) {
      syncMutex.withLock {
        while (canLookUp()) {
          val movies = libraryDao.moviesWithoutCollectionLookup(LOOKUP_BATCH)
          if (movies.isEmpty()) break
          for (tmdbId in movies.mapNotNull { it.tmdbId }.distinct()) {
            val franchise = tmdb.getMovieCollection(tmdbId)
            // An unreachable service leaves the movie unanswered instead of recording "no franchise".
            if (franchise.isFailure && !franchise.isGone()) return@withLock
            val ref = franchise.getOrNull()
            libraryDao.setMovieCollection(tmdbId, ref?.id, ref?.name?.takeIf(String::isNotBlank))
            delay(REQUEST_SPACING_MS)
          }
        }
        val franchises = libraryDao.getAvailableMedia().mapNotNull { movie -> movie.collectionTmdbId?.let { it to movie.collectionName } }
        for ((id, name) in franchises.toMap()) {
          if (!canLookUp()) return@withLock
          if (!refreshFranchise(id, name)) return@withLock
        }
      }
    }
  }

  private fun canLookUp(): Boolean =
    tmdb.hasApiKey() && !preferences.offlineModeOnly.get() && preferences.autoMatchWithTmdb.get()

  private suspend fun refreshFranchise(
    tmdbId: Int,
    name: String?,
  ): Boolean {
    val stored = dao.getByTmdbId(tmdbId)
    val now = System.currentTimeMillis()
    if (stored != null && now - stored.fetchedAt < REFRESH_AFTER_MS) return true
    val answer = tmdb.getCollection(tmdbId)
    val detail = answer.getOrNull()
    if (detail == null) {
      // The movies are still known to belong together, so the group is useful without its full list.
      if (stored == null && name != null) dao.insertCollection(CinemaCollectionEntity(tmdbCollectionId = tmdbId, name = name))
      return answer.isGone()
    }
    val fresh =
      (stored ?: CinemaCollectionEntity(tmdbCollectionId = tmdbId, name = name.orEmpty())).copy(
        name = detail.name.ifBlank { name.orEmpty() }.ifBlank { stored?.name.orEmpty() },
        overview = detail.overview.orEmpty(),
        posterPath = detail.posterPath,
        backdropPath = detail.backdropPath,
        partsJson = CollectionParts.encode(CollectionParts.from(detail)),
        updatedAt = now,
        fetchedAt = now,
      )
    if (stored == null) dao.insertCollection(fresh) else dao.updateCollection(fresh)
    delay(REQUEST_SPACING_MS)
    return true
  }

  suspend fun create(
    name: String,
    movies: List<LibraryMediaEntity>,
  ): Long =
    withContext(Dispatchers.IO) {
      val id = dao.insertCollection(CinemaCollectionEntity(name = name.trim(), sortMode = CollectionSortMode.CUSTOM.name))
      dao.upsertItems(movies.distinctBy { it.collectionItemKey() }.mapIndexed { index, movie -> CinemaCollectionItemEntity(id, movie.collectionItemKey(), index) })
      id
    }

  suspend fun rename(
    id: Long,
    name: String,
  ) = edit(id) { it.copy(name = name.trim()) }

  suspend fun setHidden(
    id: Long,
    hidden: Boolean,
  ) = edit(id) { it.copy(hidden = hidden) }

  /** Only collections the user made can be deleted. A franchise would return with the next scan. */
  suspend fun delete(id: Long) {
    withContext(Dispatchers.IO) {
      if (dao.getCollection(id)?.isManual == true) dao.deleteCollection(id)
    }
  }

  suspend fun add(
    collection: CinemaCollection,
    movies: List<LibraryMediaEntity>,
  ) {
    withContext(Dispatchers.IO) {
      val stored = dao.getItems(collection.id)
      var position = (stored.maxOfOrNull { it.position } ?: -1).coerceAtLeast(collection.entries.size - 1)
      val present = collection.entries.mapTo(hashSetOf()) { it.key }
      dao.upsertItems(
        movies.map { it.collectionItemKey() }.distinct().filterNot { it in present }.map { CinemaCollectionItemEntity(collection.id, it, ++position) },
      )
    }
  }

  suspend fun remove(
    collection: CinemaCollection,
    entry: CollectionEntry,
  ) {
    withContext(Dispatchers.IO) {
      if (collection.isManual || entry.addedByUser) {
        dao.deleteItem(collection.id, entry.key)
      } else {
        dao.upsertItems(listOf(CinemaCollectionItemEntity(collection.id, entry.key, excluded = true)))
      }
    }
  }

  /** Movies the user left out of a franchise return to it. */
  suspend fun restoreRemoved(id: Long) {
    withContext(Dispatchers.IO) {
      dao.getItems(id).filter { it.excluded }.forEach { dao.deleteItem(id, it.itemKey) }
    }
  }

  suspend fun setOrder(
    id: Long,
    keys: List<String>,
  ) {
    withContext(Dispatchers.IO) {
      val stored = dao.getItems(id).associateBy { it.itemKey }
      dao.upsertItems(keys.mapIndexed { index, key -> stored[key]?.copy(position = index) ?: CinemaCollectionItemEntity(id, key, index) })
      edit(id) { it.copy(sortMode = CollectionSortMode.CUSTOM.name) }
    }
  }

  suspend fun setSortMode(
    id: Long,
    mode: CollectionSortMode,
  ) = edit(id) { it.copy(sortMode = mode.name) }

  private suspend fun edit(
    id: Long,
    change: (CinemaCollectionEntity) -> CinemaCollectionEntity,
  ) {
    withContext(Dispatchers.IO) {
      dao.getCollection(id)?.let { dao.updateCollection(change(it).copy(updatedAt = System.currentTimeMillis())) }
    }
  }

  /** TMDB removed the record, which asking again will not change. */
  private fun Result<*>.isGone(): Boolean = (exceptionOrNull() as? TmdbHttpException)?.code == 404

  private companion object {
    const val LOOKUP_BATCH = 40
    const val REQUEST_SPACING_MS = 150L
    const val REFRESH_AFTER_MS = 30L * 24 * 60 * 60 * 1000
  }
}
