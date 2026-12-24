/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibrarySnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class LibraryPage(
  val query: LibraryQuery,
  val content: LibraryContent,
  val library: LibrarySnapshot,
  /** The history that matches the search, newest first. */
  val history: List<WatchProgressEntity>,
)

/**
 * What the Library tab shows. It outlives the tab, so returning to it brings the list back at once
 * instead of preparing it again.
 */
class FrameLibraryFeed(
  store: FrameLibraryStore,
  preferences: FramePreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val search = MutableStateFlow("")

  private val sort: Flow<LibrarySortSpec> =
    combine(preferences.librarySortCriterion.changes(), preferences.librarySortAscending.changes()) { criterion, ascending ->
      LibrarySortSpec(LibrarySortCriterion.fromPref(criterion), ascending)
    }

  private val query: Flow<LibraryQuery> =
    combine(
      sort,
      combine(preferences.libraryUnmatchedOnly.changes(), preferences.libraryHideWatchedMovies.changes(), ::Pair),
      preferences.libraryQuickFilter.changes(),
      preferences.libraryFilters.changes(),
      search,
    ) { sort, (unmatchedOnly, hideWatched), quickFilter, filters, text ->
      LibraryQuery(sort, unmatchedOnly, hideWatched, LibraryQuickFilter.fromPref(quickFilter), text, LibraryFilters.decode(filters))
    }.distinctUntilChanged()

  /** Null until the library has loaded. While one result is prepared, only the newest query waits. */
  internal val page: StateFlow<LibraryPage?> =
    combine(store.snapshot.map { it to if (it.isLoaded) LibraryIndex(it) else null }, query, ::Pair)
      .conflate()
      .map { (loaded, query) ->
        val (library, index) = loaded
        index?.let { LibraryPage(query, it.content(query), library, filterHistoryEntries(library.historyNewestFirst, query.searchQuery)) }
      }.stateIn(scope, SharingStarted.WhileSubscribed(15_000), null)

  fun search(text: String) {
    search.value = text
  }
}

/** History grouped by day for the last week and by month before that, in the order it was given. */
internal fun historyByDay(
  history: List<WatchProgressEntity>,
  today: LocalDate = LocalDate.now(),
  zone: ZoneId = ZoneId.systemDefault(),
): List<Pair<String, List<WatchProgressEntity>>> =
  history
    .groupBy { entry ->
      val day = Instant.ofEpochMilli(entry.lastWatchedAt).atZone(zone).toLocalDate()
      when {
        !day.isBefore(today) -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day.isAfter(today.minusDays(7)) -> day.format(weekday)
        day.year == today.year -> day.format(month)
        else -> day.format(monthAndYear)
      }
    }.toList()

private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.US)
private val month = DateTimeFormatter.ofPattern("MMMM", Locale.US)
private val monthAndYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
