// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.core.TmdbCollectionDetail
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.CinemaCollectionEntity
import com.a67med.frame.data.CinemaCollectionItemEntity
import com.a67med.frame.data.CollectionSortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CinemaCollectionsTest {
  private val first = testMovie(1, "Alien", tmdbId = 348).copy(releaseDate = "1979-05-25", collectionTmdbId = 8091)
  private val third = testMovie(3, "Alien³", tmdbId = 8077).copy(releaseDate = "1992-05-22", collectionTmdbId = 8091)
  private val parts =
    CollectionParts.encode(
      listOf(CollectionPart(8077, "Alien³", "1992-05-22"), CollectionPart(679, "Aliens", "1986-07-18", "/p.jpg"), CollectionPart(348, "Alien", "1979-05-25")),
    )
  private val franchise = CinemaCollectionEntity(id = 5, tmdbCollectionId = 8091, name = "Alien Collection", partsJson = parts)

  @Test
  fun installmentsAreListedInReleaseOrderAndMissingOnesAreMarked() {
    val collection = buildCollections(listOf(franchise), emptyList(), LibrarySnapshot(listOf(third, first))).single()
    assertEquals(listOf("Alien", "Aliens", "Alien³"), collection.entries.map { it.title })
    assertEquals(listOf("Aliens"), collection.missing.map { it.title })
    assertNull(collection.missing.single().media)
    assertFalse(collection.isManual)
  }

  @Test
  fun aMovieJoinsOnlyThroughItsOwnTmdbRecordNeverThroughItsName() {
    val sameName = testMovie(9, "Alien", tmdbId = 999)
    val unidentified = testMovie(10, "Aliens", tmdbId = null)
    val collection = buildCollections(listOf(franchise), emptyList(), LibrarySnapshot(listOf(first, sameName, unidentified))).single()
    assertEquals(listOf(first), collection.local.map { it.media })
  }

  @Test
  fun aFranchiseWorksWithoutItsInstallmentList() {
    val collection = buildCollections(listOf(franchise.copy(partsJson = "broken")), emptyList(), LibrarySnapshot(listOf(third, first))).single()
    assertEquals(listOf("Alien", "Alien³"), collection.entries.map { it.title })
    assertTrue(collection.missing.isEmpty())
  }

  @Test
  fun nextPrefersAStartedMovieThenTheFirstUnwatched() {
    fun next(vararg history: com.a67med.frame.data.WatchProgressEntity) =
      buildCollections(listOf(franchise), emptyList(), LibrarySnapshot(listOf(first, third), history = history.toList())).single().next?.title
    assertEquals("Alien", next())
    assertEquals("Alien³", next(played(first, NOW, watched = true)))
    assertEquals("Alien³", next(played(third, NOW)))
    assertNull(next(played(first, NOW, watched = true), played(third, NOW, watched = true)))
  }

  @Test
  fun userChangesAddLeaveOutAndReorder() {
    val extra = testMovie(20, "Prometheus", tmdbId = 70981).copy(releaseDate = "2012-05-30")
    val items =
      listOf(
        CinemaCollectionItemEntity(5, "tmdb:70981", position = 0),
        CinemaCollectionItemEntity(5, "tmdb:348", position = 1),
        CinemaCollectionItemEntity(5, "tmdb:8077", excluded = true),
      )
    val library = LibrarySnapshot(listOf(first, third, extra))
    val custom = buildCollections(listOf(franchise.copy(sortMode = CollectionSortMode.CUSTOM.name)), items, library).single()
    // An installment without a place of its own goes to the end.
    assertEquals(listOf("Prometheus", "Alien", "Aliens"), custom.entries.map { it.title })
    assertTrue(custom.entries.first().addedByUser)
    val byRelease = buildCollections(listOf(franchise), items, library).single()
    assertEquals(listOf("Alien", "Aliens", "Prometheus"), byRelease.entries.map { it.title })
  }

  @Test
  fun aCollectionOfTheUserKeepsMoviesThatWereIdentifiedOrNot() {
    val own = CinemaCollectionEntity(id = 6, name = "Rainy days", sortMode = CollectionSortMode.CUSTOM.name)
    val clip = testMovie(30, "Clip", tmdbId = null)
    val items = listOf(CinemaCollectionItemEntity(6, clip.collectionItemKey(), 0), CinemaCollectionItemEntity(6, "tmdb:348", 1), CinemaCollectionItemEntity(6, "tmdb:5", 2))
    val collection = buildCollections(listOf(own), items, LibrarySnapshot(listOf(first, clip))).single()
    assertTrue(collection.isManual)
    // The third movie left the device. It is remembered, but nothing pretends it is there.
    assertEquals(listOf("Clip", "Alien"), collection.entries.map { it.title })
  }

  @Test
  fun tmdbListsAreCleanedAndReleaseDatesUnderstood() {
    val detail =
      TmdbCollectionDetail(
        id = 1,
        name = "X",
        parts = listOf(TmdbMediaSummary(1, title = "A", releaseDate = "2020-01-01"), TmdbMediaSummary(1, title = "A"), TmdbMediaSummary(2, title = "B", adult = true)),
      )
    assertEquals(listOf(1), CollectionParts.from(detail).map { it.id })
    val entry = CollectionEntry("tmdb:1", "A", "2030-01-01", null, null, 1, null, false, false, 0f)
    assertFalse(entry.isReleased(LocalDate.of(2026, 1, 1)))
    assertTrue(entry.copy(releaseDate = "2026-01-01").isReleased(LocalDate.of(2026, 1, 1)))
    assertFalse(entry.copy(releaseDate = null).isReleased(LocalDate.of(2026, 1, 1)))
  }
}
