// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryContentTest {
  private fun media(id: Int) =
    LibraryMediaEntity(
      id.toLong(),
      1,
      "uri$id",
      "$id.mkv",
      "",
      parsedTitle = "Film $id",
      title = "Film $id",
      mediaKind = "MOVIE",
      addedAt = id.toLong(),
      tmdbId = id.takeIf { it % 2 == 0 },
    )

  @Test
  fun newestShelfCombinesShowsOnceAndIndexesOlderResumeItems() {
    val movies = (5000 downTo 1).map(::media)
    val episode = media(5002).copy(mediaKind = "EPISODE", seriesTmdbId = 42, episodeNumber = 2)
    val previous = episode.copy(id = 5001, documentUri = "previous", episodeNumber = 1, addedAt = 5001)
    val data = listOf(episode, previous) + movies
    val home = homeContent(data)
    assertEquals(listOf(episode) + movies.take(15), home.newest)
    assertEquals(movies.last(), home.byUri["uri1"])
    val library = libraryContent(data, LibrarySort.RECENT, true)
    assertEquals(movies.filter { it.tmdbId == null }, library.movies)
    assertEquals(listOf(previous, episode), library.shows.single().third)
  }

  @Test
  fun sortingDoesNotChangeStableIdsOrInputOrder() {
    val source = listOf(media(3), media(2), media(1))
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySort.TITLE, false).movies.map { it.id })
    assertEquals(source, libraryContent(source, LibrarySort.RECENT, false).movies)
    assertEquals(emptyList<LibraryMediaEntity>(), homeContent(emptyList()).newest)
  }
}
