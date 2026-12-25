// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.library.LibrarySearchIndex
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.testEpisode
import com.a67med.frame.library.testMovie
import com.a67med.frame.library.testSeries
import com.a67med.frame.music.MusicLibrary
import com.a67med.frame.music.searchMusic
import com.a67med.frame.music.testSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFeedTest {
  private val library =
    LibrarySnapshot(
      listOf(testMovie(1, "Blue Valentine"), testMovie(2, "Something Blue"), testEpisode(10, 1, 1).copy(episodeTitle = "Blue")),
      listOf(testSeries()),
    )
  private val music = MusicLibrary.of(listOf(testSong("Blue", "Joni Mitchell", "Blue", track = 1), testSong("Carey", "Joni Mitchell", "Blue", track = 2)), minimumSeconds = 0)

  private fun search(query: String) = searchModel(query, library, LibrarySearchIndex(library).find(query), searchMusic(query, music))

  @Test
  fun theBestKindComesFirstAndLeadsTheList() {
    val model = search("blue")
    // The episode, the songs and the album are called exactly that. Kinds that fit equally well keep their order.
    assertEquals(listOf(SearchKind.EPISODES, SearchKind.SONGS, SearchKind.ALBUMS, SearchKind.MOVIES), model.groups.map { it.kind })
    assertTrue(model.top is SearchHit.Episode)
    assertEquals(SearchKind.MOVIES, search("blue valentine").groups.first().kind)
    assertEquals("Blue Valentine", search("blue val").top?.name)
  }

  @Test
  fun aFarFetchedResultIsNotPutOnTop() {
    // Found by its genre or artist only.
    val model = search("mitchell")
    assertTrue(model.groups.isNotEmpty())
    assertEquals(SearchKind.ARTISTS, model.groups.first().kind)
    assertNull(search("b").top)
    assertTrue(search("nothing like this").groups.isEmpty())
    assertTrue(search("  ").groups.isEmpty())
  }

  @Test
  fun keysAreUniqueAcrossKinds() {
    val keys = search("blue").groups.flatMap { group -> group.hits.map { it.key } }
    assertEquals(keys.size, keys.toSet().size)
  }

  private fun online(
    id: Int,
    type: String,
    name: String = "Title $id",
  ) = TmdbMediaSummary(id = id, mediaType = type, title = name)

  @Test
  fun whatTheLibraryHasIsNotListedAsMissing() {
    val found = listOf(online(1, "movie"), online(5, "movie"), online(5, "movie"), online(7, "tv"), online(8, "tv"), online(1, "person"), online(3, "collection")).notIn(library)
    assertEquals(listOf("movie:5", "tv:8", "person:1"), found.map { "${it.mediaType}:${it.id}" })
  }

  @Test
  fun resultsNarrowWhileTheAnswerIsOnItsWay() {
    val before = OnlineSearch(OnlineSearch.State.FOUND, listOf(online(1, "movie", "Interstellar"), online(2, "movie", "Internal Affairs")))
    val meanwhile = before.narrowedTo("inters")
    assertEquals(OnlineSearch.State.SEARCHING, meanwhile.state)
    assertEquals(listOf("Interstellar"), meanwhile.titles.map { it.displayTitle })
  }

  @Test
  fun historyKeepsTheLatestOnce() {
    var searches = emptyList<String>()
    (1..12).forEach { searches = SearchHistory.add(searches, "Search $it") }
    assertEquals(SearchHistory.LIMIT, searches.size)
    assertEquals("Search 12", searches.first())
    searches = SearchHistory.add(searches, "  search   9 ")
    assertEquals("search 9", searches.first())
    assertEquals(1, searches.count { it.equals("search 9", ignoreCase = true) })
    assertEquals(searches, SearchHistory.add(searches, "a"))
    assertEquals(searches, SearchHistory.decode(SearchHistory.encode(searches)))
    assertEquals(emptyList<String>(), SearchHistory.decode(""))
  }

  @Test
  fun linksAreRecognised() {
    assertTrue(isStreamLink("https://example.org/video.m3u8?token=1"))
    assertTrue(isStreamLink(" rtsp://192.168.1.4:554/live "))
    assertFalse(isStreamLink("https://"))
    assertFalse(isStreamLink("http://two words"))
    assertFalse(isStreamLink("ftp://example.org/file.mkv"))
    assertFalse(isStreamLink("example.org"))
  }

  @Test
  fun settingsAreFoundByNameNotByDescription() {
    val hits = findSettings("frame black") { "" }
    assertTrue(hits.first().isNamed("frame black"))
    assertTrue(findSettings("t") { "" }.isEmpty())
    assertEquals(hits.size, hits.map { it.key }.toSet().size)
    // “Switch between…” is only how the setting is described.
    val described = findSettings("switch between") { "" }
    assertTrue(described.isNotEmpty() && described.none { it.isNamed("switch between") })
  }
}
