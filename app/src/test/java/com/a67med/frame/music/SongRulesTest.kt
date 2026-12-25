// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongRulesTest {
  private val day = 86_400_000L
  private val now = 1_760_000_000_000L
  private val songs =
    listOf(
      testSong("Old jazz", "Miles", "Blue", genre = "Jazz", year = 1959, folder = "Music/Jazz/Classics", seconds = 540, addedAt = now - 400 * day),
      testSong("New jazz", "Kamasi feat. X", "Epic", genre = "jazz", year = 2015, folder = "Music/Jazz", seconds = 150, addedAt = now - 2 * day),
      testSong("Rock song", "Queen", "Jazz", genre = "Rock", year = 1978, folder = "Music/Jazzy", seconds = 200, addedAt = now - 20 * day, fileName = "a.flac"),
      testSong("Bare", seconds = 0, addedAt = now),
    )

  private fun titles(
    rules: SongRules,
    history: SongHistory = SongHistory.Empty,
  ) = songs.filter(rules.filter(history, now)).map { it.title }

  @Test
  fun kindsNarrowAndValuesWiden() {
    assertEquals(4, titles(SongRules.None).size)
    assertEquals(listOf("Old jazz", "New jazz"), titles(SongRules(genres = setOf("Jazz"))))
    assertEquals(listOf("Old jazz", "New jazz", "Rock song"), titles(SongRules(genres = setOf("Jazz", "Rock"))))
    assertEquals(listOf("New jazz"), titles(SongRules(genres = setOf("Jazz"), yearFrom = 2000)))
    assertEquals(listOf("New jazz"), titles(SongRules(artists = setOf("kamasi"))))
    assertEquals(listOf("Rock song"), titles(SongRules(albums = setOf("Jazz"))))
    assertEquals(listOf("Rock song"), titles(SongRules(formats = setOf("FLAC"))))
  }

  @Test
  fun aFolderIncludesWhatIsBelowItButNotItsNamesake() {
    assertEquals(listOf("Old jazz", "New jazz"), titles(SongRules(folders = setOf("Music/Jazz"))))
  }

  @Test
  fun unknownYearsAndLengthsDoNotMatch() {
    assertFalse("Bare" in titles(SongRules(yearTo = 2020)))
    assertEquals(listOf("New jazz"), titles(SongRules(lengths = setOf(SongLength.SHORT))))
  }

  @Test
  fun datesAndPlays() {
    assertEquals(listOf("New jazz", "Bare"), titles(SongRules(added = SongAdded.WEEK)))
    assertEquals(emptyList<String>(), titles(SongRules(added = SongAdded.MONTH)).intersect(titles(SongRules(added = SongAdded.EARLIER)).toSet()).toList())
    assertEquals(4, titles(SongRules(added = SongAdded.MONTH)).size + titles(SongRules(added = SongAdded.EARLIER)).size)
    val history = SongHistory(favorites = setOf(songs[0].path), playedAt = mapOf(songs[0].path to now - day, songs[1].path to now - 60 * day))
    assertEquals(listOf("Old jazz"), titles(SongRules(played = SongPlayed.RECENTLY), history))
    assertEquals(listOf("New jazz", "Rock song", "Bare"), titles(SongRules(played = SongPlayed.NOT_RECENTLY), history))
    assertEquals(listOf("Old jazz"), titles(SongRules(favoritesOnly = true), history))
  }

  @Test
  fun rulesSurviveStorageAndDamage() {
    val rules = SongRules(artists = setOf("أم كلثوم"), yearFrom = 1990, yearTo = 1999, lengths = setOf(SongLength.LONG), favoritesOnly = true)
    assertEquals(rules, SongRules.decode(rules.encode()))
    assertEquals("", SongRules.None.encode())
    assertEquals(SongRules.None, SongRules.decode("{broken"))
    assertEquals(SongRules.None, SongRules.decode(""))
  }

  @Test
  fun everyRuleCanBeRemovedByItself() {
    val rules = SongRules(setOf("A"), setOf("B"), setOf("C"), setOf("Music/D"), setOf("MP3"), 1990, 1999, setOf(SongLength.SHORT), SongAdded.WEEK, SongPlayed.RECENTLY, true)
    var left = rules
    repeat(rules.active().size) { left = left.active().first().removed }
    assertTrue(left.isEmpty)
    assertEquals(10, rules.active().size)
    assertTrue("1990s" in rules.summary())
    assertEquals("All songs", SongRules.None.summary())
  }

  @Test
  fun builtInPlaylistsNeedEnoughSongs() {
    assertTrue(SmartPlaylists.builtIn(MusicLibrary.of(songs)).isEmpty())
    val many =
      (1..10).map { testSong("Rock $it", "R", genre = "Rock", year = 1991) } +
        (1..3).map { testSong("Pop $it", "P", genre = "Pop", year = 2001) }
    val lists = SmartPlaylists.builtIn(MusicLibrary.of(many))
    assertEquals(listOf("Recently added", "Recently played", "Rediscover", "Rock mix", "1990s mix"), lists.map { it.name })
    assertTrue(lists.all { it.isBuiltIn })
  }

  @Test
  fun onlySongsFromLongAgoAreRediscovered() {
    val old = (1..5).map { testSong("Old $it", addedAt = now - 200 * day) }
    val library = MusicLibrary.of(old + (1..5).map { testSong("New $it", addedAt = now - day) })
    val list = SmartPlaylists.builtIn(library).first { it.name == "Rediscover" }
    assertEquals(setOf("Old 2", "Old 3", "Old 4", "Old 5"), list.songs(library, SongHistory(playedAt = mapOf(old[0].path to now - day)), now).map { it.title }.toSet())
    assertEquals("Added over 30 days ago, Not played in 30 days", list.rules.summary())
  }

  @Test
  fun aSmartPlaylistFollowsTheLibrary() {
    val list = SmartPlaylist("mine", "Jazz", SongRules(genres = setOf("Jazz")), SmartOrder.NEWEST, limit = 1)
    assertEquals(listOf("New jazz"), list.songs(MusicLibrary.of(songs), SongHistory.Empty, now).map { it.title })
    val more = songs + testSong("Newest jazz", genre = "Jazz", addedAt = now)
    assertEquals(listOf("Newest jazz"), list.songs(MusicLibrary.of(more), SongHistory.Empty, now).map { it.title })
    assertEquals(listOf(list), SmartPlaylists.decode(SmartPlaylists.encode(listOf(list))))
    assertTrue(SmartPlaylists.decode("nonsense").isEmpty())
  }

  @Test
  fun aMixStaysTheSameForADay() {
    val library = MusicLibrary.of((1..40).map { testSong("Song $it") })
    val mix = SmartPlaylist("mix", "Mix", order = SmartOrder.MIXED)
    val today = mix.songs(library, SongHistory.Empty, now).map { it.title }
    assertEquals(today, mix.songs(library, SongHistory.Empty, now + 1_000).map { it.title })
    assertNotEquals(today, mix.songs(library, SongHistory.Empty, now + day).map { it.title })
    assertEquals(40, today.toSet().size)
  }
}
