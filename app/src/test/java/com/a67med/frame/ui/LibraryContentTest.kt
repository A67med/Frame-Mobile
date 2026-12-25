// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryContentTest {
  private fun media(
    id: Int,
    title: String = "Film $id",
    releaseDate: String? = null,
    runtimeMinutes: Int? = null,
    fileSize: Long = 0L,
    popularity: Double = 0.0,
    imdbRating: Double? = null,
    voteAverage: Double = 0.0,
  ) = LibraryMediaEntity(
    id = id.toLong(),
    folderId = 1,
    documentUri = "uri$id",
    fileName = "$id.mkv",
    relativePath = "",
    fileSize = fileSize,
    parsedTitle = title,
    title = title,
    mediaKind = "MOVIE",
    releaseDate = releaseDate,
    runtimeMinutes = runtimeMinutes,
    voteAverage = voteAverage,
    popularity = popularity,
    imdbRating = imdbRating,
    addedAt = id.toLong(),
    tmdbId = id.takeIf { it % 2 == 0 },
  )

  @Test
  fun unidentifiedOnlyKeepsEpisodesOfAShowTogether() {
    val movies = (5000 downTo 1).map { media(it) }
    val episode = media(5002).copy(mediaKind = "EPISODE", seriesTmdbId = 42, episodeNumber = 2)
    val previous = episode.copy(id = 5001, documentUri = "previous", episodeNumber = 1, addedAt = 5001)
    val data = listOf(episode, previous) + movies
    val library = libraryContent(data, LibrarySortSpec(LibrarySortCriterion.ADDED_DATE, ascending = false), showUnmatchedOnly = true)
    assertEquals(movies.filter { it.tmdbId == null }, library.movies)
    assertEquals(listOf(previous, episode), library.shows.single().third)
  }

  @Test
  fun sortingPreservesStableOrderAndPlacesMissingMetadataAtEndInBothDirections() {
    val a = media(1, title = "Alpha", releaseDate = "2020-01-01", runtimeMinutes = 90, fileSize = 1_000L, popularity = 50.0, imdbRating = 7.2)
    val b = media(2, title = "Beta", releaseDate = "2024-06-15", runtimeMinutes = 150, fileSize = 5_000L, popularity = 120.0, imdbRating = 8.9)
    val c = media(3, title = "Gamma", releaseDate = null, runtimeMinutes = null, fileSize = 0L, popularity = 0.0, imdbRating = null)
    val source = listOf(c, b, a)

    // Title A-Z and Z-A
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.TITLE, true), false).movies.map { it.id })
    assertEquals(listOf(3L, 2L, 1L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.TITLE, false), false).movies.map { it.id })

    // Release Date: missing metadata (c) stays last in both ASC and DESC
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.RELEASE_DATE, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.RELEASE_DATE, true), false).movies.map { it.id })

    // Duration: missing metadata (c) stays last in both ASC and DESC
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.DURATION, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.DURATION, true), false).movies.map { it.id })

    // Rating, Popularity, File Size
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.IMDB_RATING, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.IMDB_RATING, true), false).movies.map { it.id })
    assertEquals(listOf(2L, 1L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.POPULARITY, false), false).movies.map { it.id })
    assertEquals(listOf(1L, 2L, 3L), libraryContent(source, LibrarySortSpec(LibrarySortCriterion.FILE_SIZE, true), false).movies.map { it.id })
  }

  @Test
  fun sortsByTheRatingThatIsShownWhetherItComesFromImdbOrTmdb() {
    val rated = media(1, title = "Alpha", voteAverage = 9.0, imdbRating = 6.1)
    val onlyTmdb = media(2, title = "Beta", voteAverage = 7.4)
    val unrated = media(3, title = "Gamma")
    val order = { ascending: Boolean -> libraryContent(listOf(unrated, rated, onlyTmdb), LibrarySortSpec(LibrarySortCriterion.IMDB_RATING, ascending), false).movies.map { it.id } }

    assertEquals(listOf(2L, 1L, 3L), order(false))
    assertEquals(listOf(1L, 2L, 3L), order(true))
    assertFalse(LibrarySortCriterion.IMDB_RATING in libraryContent(listOf(unrated), LibrarySortSpec(), false).availableMovieCriteria)
  }

  @Test
  fun exposesOnlyCriteriaBackedByAvailableDataAndSupportsWatchHistorySorts() {
    // Rated by TMDB only: its rating is the one shown, so it can be sorted by. Nothing is known about popularity.
    val m1 = media(1, title = "Alpha", voteAverage = 8.4)
    val m2 = media(2, title = "Beta", voteAverage = 7.9)
    val p1 =
      WatchProgressEntity(
        mediaKey = SmartLibraryManager.mediaKeyFor(m1),
        documentUri = m1.documentUri,
        title = m1.title,
        positionMs = 1_500_000L,
        durationMs = 3_000_000L,
        watched = false,
        lastWatchedAt = 10_000L,
      )
    val p2 =
      WatchProgressEntity(
        mediaKey = SmartLibraryManager.mediaKeyFor(m2),
        documentUri = m2.documentUri,
        title = m2.title,
        positionMs = 3_000_000L,
        durationMs = 3_000_000L,
        watched = true,
        lastWatchedAt = 5_000L,
      )
    val progressByUri = mapOf(m1.documentUri to p1, m2.documentUri to p2)

    val byLastPlayed =
      libraryContent(
        allMedia = listOf(m1, m2),
        sortSpec = LibrarySortSpec(LibrarySortCriterion.LAST_PLAYED, ascending = false),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
      )
    assertTrue(LibrarySortCriterion.IMDB_RATING in byLastPlayed.availableMovieCriteria)
    assertFalse(LibrarySortCriterion.POPULARITY in byLastPlayed.availableMovieCriteria)
    assertTrue(LibrarySortCriterion.LAST_PLAYED in byLastPlayed.availableMovieCriteria)
    assertTrue(LibrarySortCriterion.WATCH_PROGRESS in byLastPlayed.availableMovieCriteria)
    assertEquals(listOf(1L, 2L), byLastPlayed.movies.map { it.id })

    val byProgress =
      libraryContent(
        allMedia = listOf(m1, m2),
        sortSpec = LibrarySortSpec(LibrarySortCriterion.WATCH_PROGRESS, ascending = false),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
      )
    assertEquals(listOf(2L, 1L), byProgress.movies.map { it.id })
  }

  @Test
  fun addedDateSortsUnsortedInputDeterministicallyInBothDirections() {
    val oldest = media(1, title = "Alpha").copy(addedAt = 100L)
    val tieB = media(2, title = "Beta").copy(addedAt = 200L)
    val tieA = media(3, title = "Aaron").copy(addedAt = 200L)
    val newest = media(4, title = "Delta").copy(addedAt = 300L)
    val missing = media(5, title = "Zero").copy(addedAt = 0L)
    val unsorted = listOf(tieB, missing, oldest, newest, tieA)

    val desc =
      libraryContent(
        allMedia = unsorted,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.ADDED_DATE, ascending = false),
        showUnmatchedOnly = false,
      )
    assertEquals(listOf(4L, 3L, 2L, 1L, 5L), desc.movies.map { it.id })

    val asc =
      libraryContent(
        allMedia = unsorted,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.ADDED_DATE, ascending = true),
        showUnmatchedOnly = false,
      )
    assertEquals(listOf(1L, 3L, 2L, 4L, 5L), asc.movies.map { it.id })
  }

  @Test
  fun hideWatchedMoviesHidesOnlyFullyWatchedMoviesAndNeverAffectsTvShows() {
    val unwatchedMovie = media(1, title = "Unwatched Movie")
    val partialMovie = media(2, title = "Partial Movie")
    val watchedMovie = media(3, title = "Watched Movie")

    val completedShowEp1 =
      media(10, title = "Completed Show").copy(
        mediaKind = "EPISODE",
        seriesTmdbId = 101,
        seasonNumber = 1,
        episodeNumber = 1,
      )
    val completedShowEp2 =
      media(11, title = "Completed Show").copy(
        mediaKind = "EPISODE",
        seriesTmdbId = 101,
        seasonNumber = 1,
        episodeNumber = 2,
      )
    val partialShowEp1 =
      media(20, title = "Partial Show").copy(
        mediaKind = "EPISODE",
        seriesTmdbId = 202,
        seasonNumber = 1,
        episodeNumber = 1,
      )
    val partialShowEp2 =
      media(21, title = "Partial Show").copy(
        mediaKind = "EPISODE",
        seriesTmdbId = 202,
        seasonNumber = 1,
        episodeNumber = 2,
      )

    val allMedia = listOf(unwatchedMovie, partialMovie, watchedMovie, completedShowEp1, completedShowEp2, partialShowEp1, partialShowEp2)
    val progressByUri =
      mapOf(
        partialMovie.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(partialMovie),
            documentUri = partialMovie.documentUri,
            title = partialMovie.title,
            positionMs = 600_000L,
            durationMs = 6_000_000L,
            watched = false,
          ),
        watchedMovie.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(watchedMovie),
            documentUri = watchedMovie.documentUri,
            title = watchedMovie.title,
            positionMs = 6_000_000L,
            durationMs = 6_000_000L,
            watched = true,
          ),
        completedShowEp1.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(completedShowEp1),
            documentUri = completedShowEp1.documentUri,
            title = completedShowEp1.title,
            mediaKind = "EPISODE",
            positionMs = 2_400_000L,
            durationMs = 2_400_000L,
            watched = true,
          ),
        completedShowEp2.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(completedShowEp2),
            documentUri = completedShowEp2.documentUri,
            title = completedShowEp2.title,
            mediaKind = "EPISODE",
            positionMs = 2_400_000L,
            durationMs = 2_400_000L,
            watched = true,
          ),
        partialShowEp1.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(partialShowEp1),
            documentUri = partialShowEp1.documentUri,
            title = partialShowEp1.title,
            mediaKind = "EPISODE",
            positionMs = 900_000L,
            durationMs = 2_400_000L,
            watched = false,
          ),
      )

    val hidden =
      libraryContent(
        allMedia = allMedia,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.TITLE, ascending = true),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
        hideWatchedMovies = true,
      )

    // Only the fully watched movie disappears; unwatched and partially watched movies remain.
    assertEquals(listOf(2L, 1L), hidden.movies.map { it.id })
    // Both TV shows (including the fully completed one) remain completely unaffected.
    assertEquals(listOf("tmdb:101", "tmdb:202"), hidden.shows.map { it.first })
    assertEquals(3, hidden.totalMoviesCount)
    assertEquals(2, hidden.totalShowsCount)

    // Disabling Hide Watched restores all movies immediately.
    val visible =
      libraryContent(
        allMedia = allMedia,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.TITLE, ascending = true),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
        hideWatchedMovies = false,
      )
    assertEquals(listOf(2L, 1L, 3L), visible.movies.map { it.id })
  }

  @Test
  fun quickFiltersSearchAndSortingComposeCorrectly() {
    val now = 10_000_000_000L
    val oldMovie =
      media(1, title = "Blade Runner", releaseDate = "2026-01-01").copy(
        addedAt = now - RECENTLY_ADDED_WINDOW_MS - 10_000L,
        updatedAt = now, // Metadata update date must NOT qualify as recently added
      )
    val recentUnwatched =
      media(2, title = "Arrival", releaseDate = "2016-11-11").copy(
        addedAt = now - 3_600_000L,
      )
    val recentInProgress =
      media(3, title = "Dune", releaseDate = "2021-10-22").copy(
        addedAt = now - 1_800_000L,
      )
    val recentWatched =
      media(4, title = "Tenet", releaseDate = "2020-08-26").copy(
        addedAt = now - 900_000L,
      )
    val allMovies = listOf(oldMovie, recentUnwatched, recentInProgress, recentWatched)
    val progressByUri =
      mapOf(
        recentInProgress.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(recentInProgress),
            documentUri = recentInProgress.documentUri,
            title = recentInProgress.title,
            positionMs = 1_200_000L,
            durationMs = 9_000_000L,
            watched = false,
          ),
        recentWatched.documentUri to
          WatchProgressEntity(
            mediaKey = SmartLibraryManager.mediaKeyFor(recentWatched),
            documentUri = recentWatched.documentUri,
            title = recentWatched.title,
            positionMs = 9_000_000L,
            durationMs = 9_000_000L,
            watched = true,
          ),
      )

    // Unwatched excludes completed movie, keeps unwatched & in-progress, respects Title ASC sort
    val unwatched =
      libraryContent(
        allMedia = allMovies,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.TITLE, ascending = true),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
        quickFilter = LibraryQuickFilter.UNWATCHED,
        nowMs = now,
      )
    assertEquals(listOf(2L, 1L, 3L), unwatched.movies.map { it.id })

    // Recently Added uses actual addedAt timestamp (ignores releaseDate and updatedAt) and honors Hide Watched + Sort
    val recentlyAdded =
      libraryContent(
        allMedia = allMovies,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.TITLE, ascending = true),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
        hideWatchedMovies = true,
        quickFilter = LibraryQuickFilter.RECENTLY_ADDED,
        nowMs = now,
      )
    assertEquals(listOf(2L, 3L), recentlyAdded.movies.map { it.id })

    // Continue Watching uses ContinueWatchingEligibility.isUnfinished
    val continueWatching =
      libraryContent(
        allMedia = allMovies,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.ADDED_DATE, ascending = false),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
        quickFilter = LibraryQuickFilter.CONTINUE_WATCHING,
        nowMs = now,
      )
    assertEquals(listOf(3L), continueWatching.movies.map { it.id })

    // Search combines with sorting and Hide Watched without altering sort order
    val searched =
      libraryContent(
        allMedia = allMovies,
        sortSpec = LibrarySortSpec(LibrarySortCriterion.TITLE, ascending = false),
        showUnmatchedOnly = false,
        progressByUri = progressByUri,
        hideWatchedMovies = true,
        quickFilter = LibraryQuickFilter.ALL,
        searchQuery = "e", // matches Blade Runner, Dune (Tenet is watched & hidden)
        nowMs = now,
      )
    assertEquals(listOf(3L, 1L), searched.movies.map { it.id })
  }

  @Test
  fun everyCombinationOfSearchFiltersSortingAndHideWatchedMatchesItsRules() {
    val now = 100L * 24 * 60 * 60 * 1000
    val recent = now - 1000
    // Every movie differs in a combination of: watched / started / untouched, recent / old, matched / unmatched.
    val movies =
      (0 until 24).map { n ->
        media(n + 1, title = if (n % 4 < 2) "Dune $n" else "Heat $n", fileSize = (n * 7 % 24 + 1).toLong())
          .copy(addedAt = if (n % 5 < 2) recent + n else 1L + n)
      }
    val progress =
      movies.mapIndexedNotNull { n, movie ->
        when (n % 3) {
          0 -> progress(movie, watched = true)
          1 -> progress(movie, watched = false)
          else -> null
        }
      }.associateBy { it.documentUri }
    val watchedEpisode = media(100, title = "Dune Prophecy").copy(mediaKind = "EPISODE", seriesTmdbId = 9, seasonNumber = 1, episodeNumber = 1)
    val all = movies + watchedEpisode
    val allProgress = progress + (watchedEpisode.documentUri to progress(watchedEpisode, watched = true))
    val index = LibraryIndex(all, emptyMap(), allProgress, emptyMap())

    for (filter in LibraryQuickFilter.entries) for (hide in listOf(false, true)) for (unmatched in listOf(false, true)) {
      for (search in listOf("", "dune", " HEAT ", "nothing")) for (criterion in LibrarySortCriterion.entries) for (ascending in listOf(false, true)) {
        val query = LibraryQuery(LibrarySortSpec(criterion, ascending), unmatched, hide, filter, search)
        val result = index.content(query, now)
        val withoutHide =
          movies.filter { movie ->
            val entry = progress[movie.documentUri]
            (!unmatched || movie.tmdbId == null) &&
              movie.title.lowercase().contains(search.trim().lowercase()) &&
              when (filter) {
                LibraryQuickFilter.ALL -> true
                LibraryQuickFilter.UNWATCHED -> entry?.watched != true
                LibraryQuickFilter.RECENTLY_ADDED -> movie.addedAt >= recent
                LibraryQuickFilter.CONTINUE_WATCHING -> entry?.watched == false
              }
          }
        val expected = withoutHide.filter { !hide || progress[it.documentUri]?.watched != true }
        assertEquals("$query", expected.map { it.id }.toSet(), result.movies.map { it.id }.toSet())
        assertEquals("$query", expected.size, result.movies.size)
        assertEquals("$query", withoutHide.size - expected.size, result.hiddenWatchedMatches)
        // Reusing the index gives the same order as a fresh one, whatever was asked before.
        assertEquals("$query", LibraryIndex(all, emptyMap(), allProgress, emptyMap()).content(query, now), result)
        // A finished show never disappears because of Hide Watched.
        assertEquals("$query", index.content(query.copy(hideWatchedMovies = false), now).shows, result.shows)
        if (filter == LibraryQuickFilter.ALL && search == "dune") assertEquals(1, result.shows.size)
      }
    }
  }

  @Test
  fun hidingWatchedMoviesLeavesTheLibraryAndItsProgressUntouched() {
    val movie = media(1)
    val entry = progress(movie, watched = true)
    val before = entry.copy()
    val index = LibraryIndex(listOf(movie), emptyMap(), mapOf(movie.documentUri to entry), emptyMap())
    val hidden = index.content(LibraryQuery(hideWatchedMovies = true))
    assertTrue(hidden.movies.isEmpty())
    assertEquals(1, hidden.totalMoviesCount)
    assertEquals(before, entry)
    assertEquals(listOf(movie), index.content(LibraryQuery()).movies)
  }

  @Test
  fun unknownSavedChoicesFallBackToDefaults() {
    assertEquals(LibraryQuickFilter.ALL, LibraryQuickFilter.fromPref("REMOVED"))
    assertEquals(LibraryQuickFilter.ALL, LibraryQuickFilter.fromPref(null))
    for (filter in LibraryQuickFilter.entries) assertEquals(filter, LibraryQuickFilter.fromPref(filter.name))
    assertEquals(LibrarySortCriterion.ADDED_DATE, LibrarySortCriterion.fromPref("REMOVED"))
  }

  private fun progress(media: LibraryMediaEntity, watched: Boolean) =
    WatchProgressEntity(
      mediaKey = SmartLibraryManager.mediaKeyFor(media),
      documentUri = media.documentUri,
      mediaKind = media.mediaKind,
      title = media.title,
      positionMs = if (watched) 0L else 600_000L,
      durationMs = 6_000_000L,
      watched = watched,
      lastWatchedAt = media.id,
    )
}
