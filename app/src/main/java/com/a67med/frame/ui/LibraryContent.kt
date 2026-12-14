// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.localShowGroups

internal enum class LibrarySort(
  val label: String,
) {
  RECENT("Recently Added"),
  TITLE("Title A–Z"),
  YEAR("Release Year"),
  RATING("Rating"),
}

internal data class LibraryContent(
  val movies: List<LibraryMediaEntity> = emptyList(),
  val shows: List<Triple<String, LibraryMediaEntity, List<LibraryMediaEntity>>> = emptyList(),
)

// observeAvailableMedia supplies descending addedAt. Preserve that order, including ties.
internal fun libraryContent(
  allMedia: List<LibraryMediaEntity>,
  sortMode: LibrarySort,
  showUnmatchedOnly: Boolean,
): LibraryContent {
  val filteredMovies =
    run {
      val base =
        allMedia.filter {
          (it.mediaKind == LocalMediaKind.MOVIE.name || it.mediaKind == LocalMediaKind.UNMATCHED.name) &&
            (!showUnmatchedOnly || it.tmdbId == null)
        }
      when (sortMode) {
        LibrarySort.RECENT -> base
        LibrarySort.TITLE -> base.sortedBy { it.title.lowercase() }
        LibrarySort.YEAR -> base.sortedByDescending { it.releaseDate ?: it.parsedYear?.toString().orEmpty() }
        LibrarySort.RATING -> base.sortedByDescending { it.voteAverage }
      }
    }

  val groupedShows =
    run {
      val groups =
        localShowGroups(allMedia)
          .entries
          .map { (key, episodes) ->
            Triple(key, episodes.firstOrNull { it.seriesTmdbId != null } ?: episodes.first(), episodes)
          }
      when (sortMode) {
        LibrarySort.RECENT -> groups.sortedByDescending { (_, _, list) -> list.maxOf { it.addedAt } }
        LibrarySort.TITLE -> groups.sortedBy { (_, head, _) -> head.title.lowercase() }
        LibrarySort.YEAR -> groups.sortedByDescending { (_, head, _) -> head.releaseDate.orEmpty() }
        LibrarySort.RATING -> groups.sortedByDescending { (_, head, _) -> head.voteAverage }
      }
    }

  return LibraryContent(filteredMovies, groupedShows)
}

internal data class HomeContent(
  val newest: List<LibraryMediaEntity>,
  val byUri: Map<String, LibraryMediaEntity>,
)

internal fun homeContent(media: List<LibraryMediaEntity>): HomeContent {
  val shows = localShowGroups(media).values.map { episodes -> episodes.maxBy { it.addedAt } }
  val movies =
    media
      .asSequence()
      .filter { it.mediaKind != LocalMediaKind.EPISODE.name }
      .take(16)
      .toList()
  val newest = (movies + shows).sortedByDescending { it.addedAt }.take(16)
  return HomeContent(newest, media.associateBy { it.documentUri })
}
