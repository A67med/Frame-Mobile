/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.runtime.Immutable
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.discovery.RadarTitleItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

enum class RadarCategory(val label: String) {
  TRENDING("Trending"),
  DIGITAL("Digital"),
  UPCOMING("Upcoming"),
}

enum class RadarMedia(
  val label: String,
  val key: String,
) {
  ALL("Movies and shows", "all"),
  MOVIES("Movies", "movie"),
  SHOWS("TV shows", "tv"),
}

@Immutable
data class RadarQuery(
  val category: RadarCategory = RadarCategory.TRENDING,
  val media: RadarMedia = RadarMedia.ALL,
  /** Digital releases still to come instead of the latest ones. */
  val isUpcoming: Boolean = false,
) {
  val heading: String
    get() =
      when (category) {
        RadarCategory.TRENDING -> "Trending this week"
        RadarCategory.DIGITAL -> if (isUpcoming) "Upcoming digital releases" else "New digital releases"
        RadarCategory.UPCOMING -> "Coming soon"
      }

  val isNarrowed: Boolean get() = if (category == RadarCategory.DIGITAL) isUpcoming else media != RadarMedia.ALL
}

@Immutable
data class RadarPage(
  val query: RadarQuery = RadarQuery(),
  val titles: List<RadarTitleItem> = emptyList(),
  val page: Int = 0,
  val totalPages: Int = 1,
  val isLoading: Boolean = true,
  /** Shown from storage because TMDB could not be reached. */
  val isSavedCopy: Boolean = false,
  val error: String? = null,
  val loadedAt: Long = 0,
) {
  val hasMore: Boolean get() = page < totalPages
}

/** What Radar shows. It outlives the screen, so coming back from a title finds the list as it was left. */
class FrameRadarFeed(
  private val radar: RadarRepository,
  private val preferences: FramePreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val visited = mutableMapOf<RadarQuery, RadarPage>()
  private val _state = MutableStateFlow(RadarPage())
  private var loading: Job? = null
  val state: StateFlow<RadarPage> = _state.asStateFlow()

  init {
    scope.launch {
      combine(preferences.tmdbApiKey.changes(), preferences.offlineModeOnly.changes()) { key, offline -> key to offline }
        .distinctUntilChanged()
        .collect {
          visited.clear()
          load(_state.value.query, page = 1, fresh = false)
        }
    }
  }

  fun select(query: RadarQuery) {
    if (query == _state.value.query) return
    val known = visited[query]
    if (known != null && !known.isOld()) {
      loading?.cancel()
      _state.value = known
    } else {
      load(query, page = 1, fresh = false)
    }
  }

  /** Called when Radar comes into view. A list from this morning is worth asking for again. */
  fun onShown() {
    val current = _state.value
    if (!current.isLoading && current.error == null && current.isOld()) refresh()
  }

  fun refresh() = load(_state.value.query, page = 1, fresh = true)

  fun loadMore() {
    val current = _state.value
    if (!current.isLoading && current.error == null && current.hasMore) load(current.query, current.page + 1, fresh = false)
  }

  /** Tries again whatever failed last: the first page or a later one. */
  fun retry() {
    val current = _state.value
    if (!current.isLoading) load(current.query, current.page + 1, fresh = true)
  }

  private fun load(
    query: RadarQuery,
    page: Int,
    fresh: Boolean,
  ) {
    loading?.cancel()
    val before = _state.value.takeIf { it.query == query } ?: RadarPage(query)
    _state.value = before.copy(isLoading = true, error = null)
    loading =
      scope.launch {
        val result =
          when (query.category) {
            RadarCategory.TRENDING -> radar.fetchTrending(query.media.key, page, fresh)
            RadarCategory.DIGITAL -> radar.fetchGlobalDigitalReleases(query.isUpcoming, page, fresh)
            RadarCategory.UPCOMING -> radar.fetchUpcoming(query.media.key, page, fresh)
          }
        val shown =
          result.fold(
            onSuccess = { loaded ->
              before.copy(
                titles = (if (page > 1) before.titles + loaded.items else loaded.items).distinctBy(RadarTitleItem::uniqueKey),
                page = page,
                totalPages = loaded.totalPages,
                isLoading = false,
                isSavedCopy = loaded.isStaleFallback,
                error = null,
                loadedAt = System.currentTimeMillis(),
              )
            },
            onFailure = { before.copy(isLoading = false, error = "TMDB didn’t answer. Check your connection and try again.") },
          )
        _state.value = shown
        if (shown.error == null) visited[query] = shown
      }
  }

  private fun RadarPage.isOld() = System.currentTimeMillis() - loadedAt !in 0..KEEP_FOR_MS

  private companion object {
    const val KEEP_FOR_MS = 3L * 60 * 60 * 1000
  }
}
