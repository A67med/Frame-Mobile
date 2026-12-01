package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalShowsTest {
  @Test
  fun inaccessibleHistoryCannotHideOlderPlayableItems() {
    val local = episode(1, 1)
    val direct = "content://external/movie"
    val missing = (1..30).map { WatchProgressEntity("missing:$it", "content://missing/$it", title = "Missing") }
    val indexed = WatchProgressEntity("legacy", local.documentUri, title = "Indexed")
    val external = WatchProgressEntity("direct:external", direct, title = "External")
    val checked = mutableListOf<String>()
    val result = playableHistory(missing + indexed + external, listOf(local)) { uri ->
      checked.add(uri)
      uri == direct
    }
    assertEquals(listOf(indexed, external), result)
    assertEquals(listOf(direct), checked)
  }

  @Test
  fun folderExclusionsUseWholePathSegmentsAndVolumes() {
    val provider = "com.android.externalstorage.documents"
    val folder = DocumentKey(provider, "primary:Movies/Extras")
    assertTrue(DocumentKey(provider, "primary:Movies/Extras/Behind the Scenes/clip.mkv").isIn(folder))
    assertFalse(DocumentKey(provider, "primary:Movies/Extras2/clip.mkv").isIn(folder))
    assertFalse(DocumentKey(provider, "ABCD-1234:Movies/Extras/clip.mkv").isIn(folder))
    assertFalse(DocumentKey("opaque.provider", "primary:Movies/Extras").isIn(folder))
  }

  @Test
  fun groupsMatchedAndUnmatchedEpisodesAndSortsOnlyAvailableEpisodes() {
    val episodes =
      listOf(
        episode(10, 2),
        episode(2, 11),
        episode(0, 1, tmdb = 90),
        episode(2, 3),
        episode(1, 1).copy(available = false),
        episode(1, 1).copy(parsedYear = 2024),
      )
    val groups = localShowGroups(episodes)
    assertEquals(listOf(0 to 1, 2 to 3, 2 to 11, 10 to 2), groups.getValue("tmdb:90").map { it.seasonNumber to it.episodeNumber })
    assertEquals(1, groups.getValue("local:example show|2024").size)
  }

  @Test
  fun autoplayStopsAtGapsAndUsesKnownSeasonFinales() {
    val first = episode(1, 1)
    val second = episode(1, 2)
    val fourth = episode(1, 4)
    val nextSeason = episode(2, 1)
    val queue = listOf(first, second, fourth, nextSeason)

    assertEquals(second, nextLocalEpisode(first, queue, emptyMap()))
    assertEquals(null, nextLocalEpisode(second, queue, mapOf(1 to 4)))
    assertEquals(null, nextLocalEpisode(fourth, queue, emptyMap()))
    assertEquals(nextSeason, nextLocalEpisode(fourth, queue, mapOf(1 to 4)))
    assertEquals(null, nextLocalEpisode(fourth, listOf(nextSeason.copy(available = false)), mapOf(1 to 4)))
  }

  private fun episode(season: Int, number: Int, tmdb: Int? = null): LibraryMediaEntity =
    LibraryMediaEntity(
      folderId = 1,
      documentUri = "content://test/$season/$number",
      fileName = "Example Show S${season}E${number}.mkv",
      relativePath = "",
      mediaKind = LocalMediaKind.EPISODE.name,
      parsedTitle = "Example Show",
      parsedYear = 2019,
      title = "Example Show",
      seasonNumber = season,
      episodeNumber = number,
      seriesTmdbId = tmdb,
    )
}
