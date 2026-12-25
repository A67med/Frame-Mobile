// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import com.a67med.frame.core.closestFirst
import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySearchTest {
  private val cast = """[{"id":11,"name":"Zoë Kravitz","character":"Selina","profilePath":"/z.jpg"},{"id":12,"name":"Paul Dano"}]"""
  private val batman = testMovie(1, "The Batman").copy(genresCsv = "Crime, Thriller", releaseDate = "2022-03-01", castJson = cast)
  private val begins = testMovie(2, "Batman Begins").copy(genresCsv = "Action", releaseDate = "2005-06-15")
  private val amelie = testMovie(3, "Amélie").copy(releaseDate = "2001-04-25")
  private val unnamed = testMovie(4, "Holiday clip", tmdbId = null, fileName = "Beach_Trip.2019.1080p.mkv")
  private val pilot = testEpisode(10, 1, 1).copy(episodeTitle = "Pilot")
  private val storm = testEpisode(11, 2, 5).copy(episodeTitle = "The Storm")
  private val finale = testEpisode(12, 2, 6).copy(episodeTitle = "Finale")
  private val library = LibrarySnapshot(listOf(batman, begins, amelie, unnamed, pilot, storm, finale), listOf(testSeries().copy(castJson = """[{"id":12,"name":"Paul Dano"}]""")))
  private val index = LibrarySearchIndex(library)

  private fun titles(query: String) = index.find(query).movies.map { it.title }

  private fun episodes(query: String) = index.find(query).episodes.map { it.episode.episodeCode() }

  @Test
  fun accentsCaseAndOrderDoNotMatter() {
    assertEquals(listOf("Amélie"), titles("amelie"))
    assertEquals(listOf("Amélie"), titles("  AMÉLIE "))
    assertEquals(listOf("Batman Begins"), titles("begins batman"))
    assertEquals("beyonce knowles", searchKey(" Beyoncé   Knowles"))
    assertEquals(listOf("two", "words"), searchWords("  Two\twords "))
    assertTrue(index.find("   ").isEmpty)
  }

  @Test
  fun theClosestNameComesFirst() {
    // One starts with the word, the other has it inside.
    assertEquals(listOf("Batman Begins", "The Batman"), titles("batman"))
    assertEquals(listOf("The Batman"), titles("the batman"))
    assertEquals(listOf("b", "bc", "a b", "ab"), listOf("ab", "a b", "bc", "b").closestFirst("b") { it })
  }

  @Test
  fun yearGenreAndFileNameLeadToAMovieToo() {
    assertEquals(listOf("The Batman"), titles("batman 2022"))
    assertEquals(listOf("The Batman"), titles("thriller"))
    assertEquals(listOf("Holiday clip"), titles("beach trip"))
  }

  @Test
  fun aCodeNamesAnEpisode() {
    assertEquals(listOf("S2 E5"), episodes("show s2e5"))
    assertEquals(listOf("S2 E5"), episodes("the show S02 E05"))
    assertEquals(listOf("S2 E5"), episodes("2x05"))
    assertEquals(listOf("S2 E5", "S2 E6"), episodes("show s2"))
    assertEquals(emptyList<String>(), episodes("other s2e5"))
    // Without a show in front, “s2” may as well be the start of a name.
    assertNull(EpisodeCode.find("s2"))
    assertNull(EpisodeCode.find("mars2e5"))
  }

  @Test
  fun anEpisodeIsFoundByItsOwnName() {
    assertEquals(listOf("S2 E5"), episodes("storm"))
    assertEquals(listOf("S2 E5"), episodes("show storm"))
    // The name of the show leads to the show, not to all of its episodes.
    assertEquals(emptyList<String>(), episodes("show"))
    assertEquals(listOf("The Show"), index.find("show").shows.map { it.title })
    assertEquals(listOf("The Show"), index.find("mystery").shows.map { it.title })
  }

  @Test
  fun peopleComeFromTheStoredCast() {
    val zoe = index.find("zoe").people.single()
    assertEquals("Zoë Kravitz", zoe.name)
    assertEquals(listOf("The Batman"), zoe.titles)
    assertEquals(listOf("The Batman", "The Show"), index.find("dano").people.single().titles)
    val credits = library.creditsOf(12)!!
    assertEquals(listOf("The Batman"), credits.movies.map { it.title })
    assertEquals(listOf("The Show"), credits.shows.map { it.title })
    assertNull(library.creditsOf(1))
  }
}
