/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Focused unit tests for v0.7.0 critical behaviors:
 * movie deletion safety, Continue Watching / Smart Resume eligibility, and Music Queue mutations.
 */

package com.a67med.frame.library

import android.provider.DocumentsContract.Document
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.ui.FrameSettingsSearchAction
import com.a67med.frame.ui.FrameSettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameV070CriticalBehaviorTest {
  private fun movie(
    id: Long,
    title: String,
    available: Boolean = true,
    hidden: Boolean = false,
  ) = LibraryMediaEntity(
    id = id,
    folderId = 1L,
    documentUri = "content://frame/movie/$id",
    fileName = "$title.mkv",
    relativePath = "Movies/$title.mkv",
    mediaKind = LocalMediaKind.MOVIE.name,
    parsedTitle = title,
    title = title,
    available = available,
    hidden = hidden,
  )

  private fun episode(id: Long) =
    LibraryMediaEntity(
      id = id,
      folderId = 1L,
      documentUri = "content://frame/ep/$id",
      fileName = "Show.S01E01.mkv",
      relativePath = "Shows/Show.S01E01.mkv",
      mediaKind = LocalMediaKind.EPISODE.name,
      parsedTitle = "Show",
      seasonNumber = 1,
      episodeNumber = 1,
      title = "Show",
      available = true,
    )

  private fun progress(
    media: LibraryMediaEntity,
    positionMs: Long = 300_000L,
    durationMs: Long = 3_600_000L,
    watched: Boolean = false,
    lastWatchedAt: Long = 1_000L,
  ) = WatchProgressEntity(
    mediaKey = SmartLibraryManager.mediaKeyFor(media),
    documentUri = media.documentUri,
    mediaKind = media.mediaKind,
    title = media.title,
    seasonNumber = media.seasonNumber,
    episodeNumber = media.episodeNumber,
    positionMs = positionMs,
    durationMs = durationMs,
    watched = watched,
    lastWatchedAt = lastWatchedAt,
  )

  @Test
  fun movieDeletionPolicyRejectsDirectoriesEpisodesAndRemoteUris() {
    assertEquals(
      DeletionTargetSafety.ALLOWED_MOVIE_FILE,
      MovieDeletionPolicy.validateTarget(LocalMediaKind.MOVIE.name, "content", "video/x-matroska", isDirectory = false),
    )
    assertEquals(
      DeletionTargetSafety.ALLOWED_MOVIE_FILE,
      MovieDeletionPolicy.validateTarget(LocalMediaKind.UNMATCHED.name, "file", null, isDirectory = false),
    )
    assertEquals(
      DeletionTargetSafety.REJECTED_NOT_MOVIE,
      MovieDeletionPolicy.validateTarget(LocalMediaKind.EPISODE.name, "content", "video/mp4", isDirectory = false),
    )
    assertEquals(
      DeletionTargetSafety.REJECTED_DIRECTORY,
      MovieDeletionPolicy.validateTarget(LocalMediaKind.MOVIE.name, "content", Document.MIME_TYPE_DIR, isDirectory = false),
    )
    assertEquals(
      DeletionTargetSafety.REJECTED_DIRECTORY,
      MovieDeletionPolicy.validateTarget(LocalMediaKind.MOVIE.name, "file", null, isDirectory = true),
    )
    assertEquals(
      DeletionTargetSafety.REJECTED_UNSUPPORTED_SCHEME,
      MovieDeletionPolicy.validateTarget(LocalMediaKind.MOVIE.name, "https", "video/mp4", isDirectory = false),
    )

    assertEquals("Movies/SciFi/" to "Dune.mkv", MovieDeletionPolicy.parsePrimaryExternalStorageDocId("primary:Movies/SciFi/Dune.mkv"))
    assertEquals("" to "RootMovie.mp4", MovieDeletionPolicy.parsePrimaryExternalStorageDocId("primary:RootMovie.mp4"))
    assertNull(MovieDeletionPolicy.parsePrimaryExternalStorageDocId("primary:Movies/"))
    assertNull(MovieDeletionPolicy.parsePrimaryExternalStorageDocId("1234-5678:Movies/Dune.mkv"))
  }

  @Test
  fun continueWatchingEligibilityFiltersMoviesHiddenDeletedAndCompletedConsistently() {
    val active1 = movie(1L, "Recent Movie")
    val active2 = movie(2L, "Older Movie")
    val hidden = movie(3L, "Hidden Movie", hidden = true)
    val deleted = movie(4L, "Deleted Movie", available = false)
    val completed = movie(5L, "Finished Movie")
    val ep = episode(6L)
    val unreadable = movie(7L, "Inaccessible Movie")

    val history =
      listOf(
        progress(active2, lastWatchedAt = 100L),
        progress(active1, lastWatchedAt = 300L),
        progress(hidden, lastWatchedAt = 500L),
        progress(deleted, lastWatchedAt = 450L),
        progress(completed, watched = true, lastWatchedAt = 600L),
        progress(ep, lastWatchedAt = 400L),
        progress(unreadable, lastWatchedAt = 350L),
      )
    val allMedia = listOf(active1, active2, hidden, deleted, completed, ep, unreadable)

    val homeCandidates =
      ContinueWatchingEligibility.resolveCandidates(
        history = history,
        media = allMedia,
        moviesOnly = false,
        canRead = { it != unreadable.documentUri },
      )
    assertEquals(listOf("Show", "Recent Movie", "Older Movie"), homeCandidates.map { it.progress.title })

    val smartResumeMovies =
      ContinueWatchingEligibility.resolveCandidates(
        history = history,
        media = allMedia,
        moviesOnly = true,
        canRead = { it != unreadable.documentUri },
      )
    assertEquals(listOf("Recent Movie", "Older Movie"), smartResumeMovies.map { it.progress.title })
  }

  @Test
  fun queueRemoveRestoreAndMoveProtectActiveTrackAndHandleDuplicatesAndLargeQueues() {
    val trackA1 = PlaybackItem.fromUri("file:///music/a.flac", title = "Track A")
    val trackB = PlaybackItem.fromUri("file:///music/b.flac", title = "Track B")
    val trackA2 = PlaybackItem.fromUri("file:///music/a.flac", title = "Track A") // duplicate URI, unique queueEntryId
    val trackC = PlaybackItem.fromUri("file:///music/c.flac", title = "Track C")

    var state =
      PlaybackQueueReducer.replace(
        PlaybackQueueState(),
        listOf(trackA1, trackB, trackA2, trackC),
        requestedIndex = 1, // Track B is playing
        isExplicitQueue = true,
        isM3u = false,
      )

    // Currently playing track cannot be removed.
    assertNull(PlaybackQueueReducer.removeByEntryId(state, trackB.queueEntryId))

    // Removing the first duplicate Track A keeps the second duplicate and updates currentIndex cleanly.
    val removed = PlaybackQueueReducer.removeByEntryId(state, trackA1.queueEntryId)
    assertNotNull(removed)
    state = removed!!.state
    assertEquals(0, state.currentIndex)
    assertEquals(trackB.queueEntryId, state.currentItem?.queueEntryId)
    assertEquals(listOf(trackB.queueEntryId, trackA2.queueEntryId, trackC.queueEntryId), state.items.map { it.queueEntryId })

    // Undo restores Track A1 at index 0 and shifts currentIndex back to 1 without changing currentItem.
    val restored = PlaybackQueueReducer.restoreItem(state, removed.removedItem, removed.removedIndex)
    assertNotNull(restored)
    state = restored!!
    assertEquals(1, state.currentIndex)
    assertEquals(trackB.queueEntryId, state.currentItem?.queueEntryId)
    assertEquals(4, state.items.size)

    // Double-undo is rejected cleanly.
    assertNull(PlaybackQueueReducer.restoreItem(state, removed.removedItem, removed.removedIndex))

    // Shuffle mode preserves current track and coherent shuffle indices across removal & restore.
    val shuffled = PlaybackQueueReducer.setShuffleEnabled(state, true)
    val removedInShuffle = PlaybackQueueReducer.removeByEntryId(shuffled, trackC.queueEntryId)!!
    assertEquals(trackB.queueEntryId, removedInShuffle.state.currentItem?.queueEntryId)
    assertEquals(removedInShuffle.state.items.size, removedInShuffle.state.shuffleOrder.size)
    assertEquals(removedInShuffle.state.items.indices.toSet(), removedInShuffle.state.shuffleOrder.toSet())
    assertEquals(
      removedInShuffle.state.currentIndex,
      removedInShuffle.state.shuffleOrder[removedInShuffle.state.shufflePosition],
    )

    val restoredInShuffle =
      PlaybackQueueReducer.restoreItem(
        removedInShuffle.state,
        removedInShuffle.removedItem,
        removedInShuffle.removedIndex,
      )!!
    assertEquals(restoredInShuffle.items.size, restoredInShuffle.shuffleOrder.size)
    assertEquals(restoredInShuffle.items.indices.toSet(), restoredInShuffle.shuffleOrder.toSet())
    assertEquals(restoredInShuffle.currentIndex, restoredInShuffle.shuffleOrder[restoredInShuffle.shufflePosition])

    // Large queue (10,000 tracks) correctness & entry-ID move/remove/restore invariants.
    val largeItems = List(10_000) { i -> PlaybackItem.fromUri("file:///music/t_$i.mp3", title = "Track $i") }
    val largeQueue = PlaybackQueueReducer.replace(PlaybackQueueState(), largeItems, requestedIndex = 5_000, isExplicitQueue = true, isM3u = false)
    val targetToRemove = largeItems[2_500]
    val afterLargeRemove = PlaybackQueueReducer.removeByEntryId(largeQueue, targetToRemove.queueEntryId)!!
    assertEquals(9_999, afterLargeRemove.state.items.size)
    assertEquals(4_999, afterLargeRemove.state.currentIndex)
    assertEquals(largeItems[5_000].queueEntryId, afterLargeRemove.state.currentItem?.queueEntryId)

    val afterLargeMove = PlaybackQueueReducer.moveByEntryId(afterLargeRemove.state, largeItems[8_000].queueEntryId, 10)!!
    assertEquals(5_000, afterLargeMove.currentIndex)
    assertEquals(largeItems[5_000].queueEntryId, afterLargeMove.currentItem?.queueEntryId)
    assertEquals(largeItems[8_000].queueEntryId, afterLargeMove.items[10].queueEntryId)
  }

  @Test
  fun settingsSearchIncludesHiddenMoviesAndFrameTheme() {
    val hiddenHits = FrameSettingsSearchCatalog.search("hidden movies")
    assertTrue(hiddenHits.any { it.action == FrameSettingsSearchAction.OPEN_HIDDEN_MOVIES })

    val frameHits = FrameSettingsSearchCatalog.search("frame")
    assertTrue(frameHits.any { it.action == FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS })
  }
}
