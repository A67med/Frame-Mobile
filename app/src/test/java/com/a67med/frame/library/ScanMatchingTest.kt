// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanMatchingTest {
  @Test
  fun remakesWrongTypesOriginalNamesAndAmbiguousTitles() {
    val query = ScanQuery("dune", 2021, false)
    val film = TmdbMediaSummary(1, title = "Duna", originalTitle = "Dune", releaseDate = "2021-01-01")
    val older = film.copy(id = 2, releaseDate = "1984-01-01")
    assertEquals(1, query.choose(listOf(older, film)))
    assertNull(query.copy(year = null).choose(listOf(older, film)))
    assertNull(query.choose(listOf(film.copy(mediaType = "tv"))))
    assertNull(query.choose(listOf(film.copy(originalTitle = "Dune Part Two"))))
    assertNull(query.choose(listOf(film, film.copy(id = 3))))
    assertEquals(4, ScanQuery("dark", null, true).choose(listOf(TmdbMediaSummary(4, name = "Dark"))))
  }

  @Test
  fun simultaneousNegativeLookupsShareWorkAndCancellationAllowsRetry() =
    runTest {
      val cache = ScanMemo<String, Int?>()
      var calls = 0
      val answers =
        List(100) {
          async {
            cache.get("a") {
              calls++
              delay(10)
              null
            }
          }
        }.awaitAll()
      assertEquals(1, calls)
      assertEquals(100, answers.count { it == null })
      val pending = launch { cache.get("b") { awaitCancellation() } }
      yield()
      pending.cancelAndJoin()
      assertEquals(42, cache.get("b") { 42 })
      assertEquals(42, cache.get("b") { error("duplicate") })
    }

  @Test
  fun largeOverlappingListingsPreferExistingUriAndOnlyCompleteSourcesCanLoseRecords() {
    val folder = LibraryFolderEntity(1, "tree", "Movies")
    val existing = LibraryMediaEntity(10, 1, "original", "a.mp4", "", parsedTitle = "a", title = "a")
    val key = DocumentKey("provider", "0")
    val index =
      ScanIndex(
        mapOf(
          key to listOf(existing),
          DocumentKey("provider", "gone") to listOf(existing.copy(id = 11, folderId = 2)),
          DocumentKey("provider", "revoked") to listOf(existing.copy(id = 12, folderId = 3)),
        ),
      )
    val files =
      (0 until 5000).associate {
        DocumentKey("provider", it.toString()) to LocalDocument("uri$it", "$it.mp4", "", 0, 0)
      }
    index.include(folder.copy(id = 4), files)
    index.include(folder, files + (key to files.getValue(key).copy(uri = "original")))
    index.include(folder.copy(id = 2), emptyMap())
    assertEquals(5000, index.discovered.size)
    assertEquals(
      "original",
      index.discovered
        .getValue(key)
        .second.uri,
    )
    assertEquals(listOf(11L), index.missing().map { it.id }.toList())
  }

  @Test
  fun unchangedRowsAreReusedAndStableProviderIdsPreserveManualMatchesAcrossRenames() {
    val key = DocumentKey("provider", "123")
    val folder = LibraryFolderEntity(1, "tree", "Movies")
    val file = LocalDocument("uri", "new.mkv", "", 100, 120)
    val previous =
      LibraryMediaEntity(
        5,
        1,
        "uri",
        "old.mkv",
        "",
        100,
        120,
        parsedTitle = "old",
        title = "My match",
        tmdbId = 8,
        matchedManually = true,
        hidden = true,
      )
    val updated = prepareScanItem(key, folder, file, listOf(previous)).second
    assertEquals(previous.copy(fileName = "new.mkv"), updated)
    org.junit.Assert.assertSame(updated, prepareScanItem(key, folder, file, listOf(updated)).second)
    val offline = prepareScanItem(key, folder, file, emptyList()).second
    assertNull(offline.tmdbId)
    assertEquals("new", offline.parsedTitle.lowercase())
  }

  @Test
  fun pathRenameRequiresUniqueSizeTimeFolderAndTitleEvidence() {
    val key = DocumentKey("com.android.externalstorage.documents", "old")
    val folder = LibraryFolderEntity(1, "tree", "Movies")
    val previous =
      LibraryMediaEntity(
        6,
        1,
        "uri",
        "Dune.2021.mkv",
        "",
        70000,
        125,
        parsedTitle = "Dune",
        title = "My match",
        tmdbId = 8,
        matchedManually = true,
        hidden = true,
      )
    val file = LocalDocument("new", "Dune (2021).mkv", "", 70000, 125)
    val newKey = key.copy(id = "new")
    val index = ScanIndex(mapOf(key to listOf(previous)))
    index.include(folder, mapOf(newKey to file))
    assertEquals(previous, index.renames()[newKey])
    index.include(folder, mapOf(key.copy(id = "copy") to file.copy(uri = "copy")))
    assertEquals(emptyMap<DocumentKey, LibraryMediaEntity>(), index.renames())
    val unrelated = ScanIndex(mapOf(key to listOf(previous)))
    unrelated.include(folder, mapOf(newKey to file.copy(name = "Dune 1984.mkv")))
    assertEquals(emptyMap<DocumentKey, LibraryMediaEntity>(), unrelated.renames())
  }

  @Test
  fun aFileMovedToAnotherFolderKeepsItsEntryOnlyWhenThereIsOneOfEach() {
    val movies = LibraryFolderEntity(1, "tree1", "Movies")
    val archive = LibraryFolderEntity(2, "tree2", "Archive")
    val old = LibraryMediaEntity(6, 1, "uri", "Dune.mkv", "", 70_000, 125, parsedTitle = "Dune", title = "My match", tmdbId = 8)
    val oldKey = DocumentKey("provider", "old")
    val newKey = DocumentKey("provider", "new")
    val moved = LocalDocument("new", "Dune.mkv", "Sci-fi", 70_000, 125)

    val index = ScanIndex(mapOf(oldKey to listOf(old)))
    index.include(movies, emptyMap())
    index.include(archive, mapOf(newKey to moved))
    assertEquals(mapOf(newKey to old), index.moves())
    assertEquals(emptyMap<DocumentKey, LibraryMediaEntity>(), index.moves(mapOf(DocumentKey("provider", "renamed") to old)))

    // The first folder could not be read, so nothing proves that the file left it.
    val unread = ScanIndex(mapOf(oldKey to listOf(old)))
    unread.include(archive, mapOf(newKey to moved))
    assertEquals(emptyMap<DocumentKey, LibraryMediaEntity>(), unread.moves())

    val twoCopies = ScanIndex(mapOf(oldKey to listOf(old)))
    twoCopies.include(movies, emptyMap())
    twoCopies.include(archive, mapOf(newKey to moved, DocumentKey("provider", "second") to moved.copy(uri = "second")))
    assertEquals(emptyMap<DocumentKey, LibraryMediaEntity>(), twoCopies.moves())

    val edited = ScanIndex(mapOf(oldKey to listOf(old)))
    edited.include(movies, emptyMap())
    edited.include(archive, mapOf(newKey to moved.copy(modified = 126)))
    assertEquals(emptyMap<DocumentKey, LibraryMediaEntity>(), edited.moves())
  }

  @Test
  fun choicesMadeWhileAScanRunsAreKept() {
    val scanned = LibraryMediaEntity(6, 1, "uri", "Dune.mkv", "", parsedTitle = "Dune", title = "Dune", tmdbId = 8)
    val live = scanned.copy(title = "Old title", hidden = true, preferredVersion = true, collectionTmdbId = 726871, collectionName = "Dune", collectionCheckedAt = 5)
    assertEquals(live.copy(title = "Dune"), scanned.keepUserChoicesFrom(live))
    // The franchise of another movie says nothing about this one.
    assertEquals(scanned.copy(hidden = true, preferredVersion = true), scanned.keepUserChoicesFrom(live.copy(tmdbId = 9)))
  }
}
