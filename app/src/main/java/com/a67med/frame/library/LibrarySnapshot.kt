/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchHistoryDao
import com.a67med.frame.data.WatchProgressEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform

/** Whether TMDB knows this file. Until it does, a file keeps the title and kind its name suggests. */
val LibraryMediaEntity.isIdentified: Boolean get() = tmdbId != null || seriesTmdbId != null

/** The visible library and its watch history at one moment, with the lookups every screen needs. */
class LibrarySnapshot(
  /** Every readable file, hidden ones left out, newest first. */
  val media: List<LibraryMediaEntity> = emptyList(),
  series: List<SeriesEntity> = emptyList(),
  val history: List<WatchProgressEntity> = emptyList(),
  val hiddenUris: Set<String> = emptySet(),
  /** False only until the database has answered for the first time. */
  val isLoaded: Boolean = true,
) {
  val seriesById: Map<Int, SeriesEntity> = series.associateBy { it.tmdbId }
  val historyNewestFirst: List<WatchProgressEntity> by lazy { history.sortedByDescending { it.lastWatchedAt } }

  private val mediaByUri by lazy { media.associateBy { it.documentUri } }
  private val mediaByKey by lazy { media.associateBy(SmartLibraryManager::mediaKeyFor) }
  private val mediaById by lazy { media.associateBy { it.id } }
  // The newest record wins when a file has more than one, so these are filled from the oldest.
  private val progressByUri by lazy { historyNewestFirst.asReversed().associateBy { it.documentUri } }
  private val progressByKey by lazy { history.associateBy { it.mediaKey } }

  /** Files grouped by title. */
  val versions: MediaVersions by lazy { MediaVersions.resolve(media, ::fileProgressOf) }

  /** One row per movie, episode or unidentified file: what the library shows and counts. */
  val titles: List<LibraryMediaEntity> get() = versions.titles
  val movies: List<LibraryMediaEntity> by lazy { titles.filter { it.mediaKind != LocalMediaKind.EPISODE.name } }

  val unidentifiedMovies: List<LibraryMediaEntity> by lazy { movies.filter { !it.isIdentified } }

  /** Episodes of each show in order, one row per episode. */
  val shows: Map<String, List<LibraryMediaEntity>> by lazy { localShowGroups(titles) }
  private val showKeyById by lazy {
    buildMap { shows.forEach { (key, episodes) -> episodes.forEach { put(it.id, key) } } }
  }

  fun mediaById(id: Long): LibraryMediaEntity? = mediaById[id]

  fun mediaOf(record: WatchProgressEntity): LibraryMediaEntity? = mediaByUri[record.documentUri] ?: mediaByKey[record.mediaKey]

  fun movieByTmdbId(tmdbId: Int): LibraryMediaEntity? =
    movies.firstOrNull { it.tmdbId == tmdbId && it.mediaKind == LocalMediaKind.MOVIE.name }

  fun showKeyOf(item: LibraryMediaEntity): String? = showKeyById[versions.mainOf(item).id]

  fun seriesOf(showKey: String): SeriesEntity? =
    shows[showKey]?.firstNotNullOfOrNull { it.seriesTmdbId }?.let(seriesById::get)
      ?: showKey.removePrefix("tmdb:").toIntOrNull()?.let(seriesById::get)

  /** Progress of this very file. */
  fun fileProgressOf(item: LibraryMediaEntity): WatchProgressEntity? =
    progressByUri[item.documentUri] ?: progressByKey[SmartLibraryManager.mediaKeyFor(item)]

  /** Progress of the title, whichever of its files was played. */
  fun progressOf(item: LibraryMediaEntity): WatchProgressEntity? {
    val files = versions.of(item)
    return if (files.size == 1) fileProgressOf(item) else titleProgress(files.mapNotNull(::fileProgressOf))
  }

  fun isWatched(item: LibraryMediaEntity): Boolean = progressOf(item)?.watched == true

  fun isInProgress(item: LibraryMediaEntity): Boolean = progressOf(item)?.let(ContinueWatchingEligibility::isUnfinished) == true

  /** Does the slow grouping now, off the main thread, instead of on first use by a screen. */
  internal fun prepare(): LibrarySnapshot = apply { shows.size + showKeyById.size + movies.size }

  companion object {
    val Loading = LibrarySnapshot(isLoaded = false)
  }
}

/**
 * The library as every part of the app sees it. Screens share this one stream, so progress, matches
 * and folder changes reach all of them together instead of through queries of their own.
 */
class FrameLibraryStore(
  libraryDao: LibraryDao,
  historyDao: WatchHistoryDao,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  internal val changes: Flow<LibrarySnapshot> =
    combine(
      libraryDao.observeAvailableMedia(),
      libraryDao.observeAllSeries(),
      historyDao.observeHistory(),
      libraryDao.observeHiddenDocumentUris(),
    ) { media, series, history, hidden ->
      LibrarySnapshot(media, series, history, hidden.toHashSet()).prepare()
    }

  /** Reads the library as it is right now, for work that must not act on a slightly older picture. */
  suspend fun current(): LibrarySnapshot = changes.first()

  /** Starts as [LibrarySnapshot.Loading]. Kept a little after the last screen, so tab changes stay instant. */
  val snapshot: StateFlow<LibrarySnapshot> =
    changes
      .conflate()
      .transform {
        emit(it)
        // A scan writes many small batches. A few updates a second are enough to follow it.
        delay(200)
      }.stateIn(scope, SharingStarted.WhileSubscribed(15_000), LibrarySnapshot.Loading)
}
