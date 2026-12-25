// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

import app.gyrolet.mpvrx.database.entities.PlaylistEntity
import app.gyrolet.mpvrx.database.entities.PlaylistItemEntity
import app.gyrolet.mpvrx.ui.browser.music.MusicSortField
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.orderedMusicTabs
import app.gyrolet.mpvrx.utils.storage.FileTypeUtils
import com.a67med.frame.ui.coversOf
import com.a67med.frame.ui.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicListsTest {
  private fun library(vararg songs: MusicSong) = MusicLibrary.of(songs.toList(), minimumSeconds = 0)

  private fun entry(
    id: Int,
    path: String,
    name: String = "",
    position: Int = id,
  ) = PlaylistItemEntity(id = id, playlistId = 1, filePath = path, fileName = name, position = position, addedAt = 0)

  @Test
  fun lengthsReadTheWayPeopleSayThem() {
    assertEquals("3:45", formatLength(225_000))
    assertEquals("0:01", formatLength(300))
    assertEquals("1:02:45", formatLength(3_765_000))
    assertEquals("", formatLength(0))
    assertEquals("", formatTotalLength(0))
    assertEquals("48 min", formatTotalLength(48 * 60_000L))
    assertEquals("1 song", songCount(1))
    assertEquals("Artist · 3:45", joinFacts("Artist", null, "", "3:45"))
  }

  @Test
  fun theQueueSaysWhatIsStillToCome() {
    fun queue(
      current: Int,
      repeat: app.gyrolet.mpvrx.ui.player.RepeatMode = app.gyrolet.mpvrx.ui.player.RepeatMode.OFF,
    ) = app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
      .replace(
        app.gyrolet.mpvrx.ui.player.PlaybackQueueState(),
        listOf("a", "b", "c").map { app.gyrolet.mpvrx.ui.player.PlaybackItem.fromUri("content://music/$it", title = it, durationSeconds = 600) },
        current,
        isExplicitQueue = true,
        isM3u = false,
      ).copy(repeatMode = repeat)
    assertEquals("2 more songs · 20 min", queueFacts(queue(0)))
    assertEquals("1 more song · 10 min", queueFacts(queue(1)))
    assertEquals("Last song", queueFacts(queue(2)))
    assertEquals("Starts again after this song", queueFacts(queue(2, app.gyrolet.mpvrx.ui.player.RepeatMode.ALL)))
    assertEquals("This song repeats", queueFacts(queue(0, app.gyrolet.mpvrx.ui.player.RepeatMode.ONE)))
  }

  @Test
  fun everySectionKeepsItsOwnOrder() {
    val sorts =
      MusicSorts()
        .with(MusicTab.SONGS, MusicSort(MusicSortField.DATE_ADDED, false))
        .with(MusicTab.ALBUMS, MusicSort(MusicSortField.YEAR, true))
    val read = MusicSorts.decode(sorts.encode())
    assertEquals(MusicSort(MusicSortField.DATE_ADDED, false), read[MusicTab.SONGS])
    assertEquals(MusicSort(MusicSortField.YEAR, true), read[MusicTab.ALBUMS])
    assertEquals(MusicSort(), read[MusicTab.ARTISTS])
    assertEquals(MusicSort(), MusicSorts.decode("SONGS=NONSENSE+;WRONG;=;ALBUMS")[MusicTab.SONGS])
  }

  @Test
  fun theOldSingleOrderGoesOnWhereItFits() {
    val legacy = MusicSort(MusicSortField.DURATION, false)
    val sorts = MusicSorts.decode("", legacy)
    assertEquals(legacy, sorts[MusicTab.SONGS])
    assertEquals(MusicSort(), sorts[MusicTab.ARTISTS])
    // Once a section was sorted anew, the old order no longer matters.
    assertEquals(MusicSort(), MusicSorts.decode("ALBUMS=YEAR+", legacy)[MusicTab.SONGS])
  }

  @Test
  fun whatIsNotKnownComesLastEitherWay() {
    val songs = listOf(testSong("New", year = 2020), testSong("Unknown"), testSong("Old", year = 1970))
    assertEquals(listOf("Old", "New", "Unknown"), songs.sortedSongs(MusicSort(MusicSortField.YEAR, true)).map { it.title })
    assertEquals(listOf("New", "Old", "Unknown"), songs.sortedSongs(MusicSort(MusicSortField.YEAR, false)).map { it.title })
  }

  @Test
  fun theScrollerGroupsNamesByTheirFirstLetter() {
    assertEquals("E", initialOf("Éclair"))
    assertEquals("#", initialOf("99 Luftballons"))
    assertEquals("#", initialOf("…"))
  }

  @Test
  fun theClosestNameComesFirst() {
    val library =
      library(
        testSong("Blue Moon", artist = "One"),
        testSong("Blue", artist = "Two"),
        testSong("Kind of Blue", artist = "Three"),
        testSong("Bluebird", artist = "Four"),
        testSong("Other", artist = "Blue Band"),
      )
    val results = searchMusic("blue", library)
    assertEquals("Blue", results.songs.first().title)
    assertEquals("Other", results.songs.last().title)
    assertEquals(5, results.songs.size)
    assertEquals(listOf("Blue Band"), results.artists.map { it.name })
    assertTrue(searchMusic("nothing like it", library).isEmpty)
    assertTrue(searchMusic("  ", library).isEmpty)
  }

  @Test
  fun aPlaylistKeepsWhatIsNotFoundAndWhatIsOnTheWeb() {
    val song = testSong("Here", seconds = 300)
    val playlist =
      MusicPlaylist.of(
        PlaylistEntity(id = 1, name = "Mine", createdAt = 0, updatedAt = 5),
        listOf(
          entry(3, "https://radio.example/live", "Radio"),
          entry(1, song.path, song.fileName),
          entry(2, "content://gone/document/Gone.mp3", "Gone.mp3"),
        ),
        library(song),
      )
    assertEquals(listOf("Here", "Gone.mp3", "Radio"), playlist.entries.map { it.title })
    assertEquals(listOf(true, false, true), playlist.entries.map { it.isPlayable })
    assertEquals(listOf(song), playlist.songs)
    assertEquals("3 songs · 5 min · 1 not found", playlist.facts)
    assertFalse(playlist.isFavorites)
  }

  @Test
  fun favoritesStayOnTop() {
    fun playlist(
      id: Int,
      name: String,
      changed: Long,
    ) = MusicPlaylist.of(PlaylistEntity(id = id, name = name, createdAt = 0, updatedAt = changed), emptyList(), MusicLibrary.Empty)
    val lists = listOf(playlist(1, "Zoo", 3), playlist(2, "Favorites", 1), playlist(3, "Abba", 2))
    assertEquals(listOf("Favorites", "Abba", "Zoo"), lists.sortedPlaylists(MusicSort()).map { it.name })
    assertEquals(listOf("Favorites", "Zoo", "Abba"), lists.sortedPlaylists(MusicSort(MusicSortField.DATE_ADDED, false)).map { it.name })
  }

  @Test
  fun aTitleWithADotIsStillFound() {
    val song = testSong("Symphony No.40", folder = "Music/New")
    val finder = SongFinder(listOf(song))
    assertEquals(song.path, finder.newPathOf("fd://17", "Symphony No.40"))
    assertEquals(song.path, finder.newPathOf("fd://17", "Symphony No.40.flac"))
    assertNull(finder.newPathOf("fd://17", "Symphony No.41"))
  }

  @Test
  fun onlyFileExtensionsLeaveATitle() {
    assertEquals("Song", FileTypeUtils.stripExtension("Song.flac"))
    assertEquals("Song", FileTypeUtils.stripExtension("Song.MP3"))
    assertEquals("St.Anger", FileTypeUtils.stripExtension("St.Anger"))
    assertEquals("Symphony No.40", FileTypeUtils.stripExtension("Symphony No.40"))
    assertEquals(".mp3", FileTypeUtils.stripExtension(".mp3"))
  }

  @Test
  fun aCollageShowsDifferentAlbums() {
    val songs =
      listOf(
        testSong("1", album = "A"),
        testSong("2", album = "A"),
        testSong("3", album = "B", hasPicture = false),
        testSong("4", album = "C"),
        testSong("5"),
        testSong("6"),
        testSong("7", album = "D"),
      )
    assertEquals(listOf("1", "4", "5", "6"), coversOf(songs).map { it.title })
    assertEquals(emptyList<MusicSong>(), coversOf(emptyList()))
  }

  @Test
  fun initialsStandInForAnArtist() {
    assertEquals("AB", initialsOf("Amr Bey"))
    assertEquals("TS", initialsOf("The Rolling Stones"))
    assertEquals("Q", initialsOf("Queen"))
    assertEquals("", initialsOf("…"))
  }

  @Test
  fun theKindThatFitsBestIsListedFirst() {
    val library = library(testSong("Fearless", "Taylor Swift", "Fearless"), testSong("Swift River", "Somebody", "Rivers"))
    assertEquals(listOf(MusicResultKind.SONGS, MusicResultKind.ARTISTS, MusicResultKind.ALBUMS), searchMusic("swift", library).kinds)
    assertEquals(MusicResultKind.ARTISTS, searchMusic("taylor swift", library).kinds.first())
    assertEquals(listOf(MusicResultKind.SONGS, MusicResultKind.ALBUMS), searchMusic("fearless", library).kinds.take(2))
    assertTrue(searchMusic("nobody here", library).isEmpty)
  }

  @Test
  fun aFormatNamesOnlyWhatIsKnown() {
    assertEquals("44.1 kHz · 16 bit · Stereo · 912 kbps", SongFormat(44_100, 16, 2, 911_800).facts)
    assertEquals("48 kHz · Mono", SongFormat(sampleRate = 48_000, channels = 1).facts)
    assertEquals("6 channels", SongFormat(channels = 6).facts)
    assertEquals("", SongFormat().facts)
  }

  @Test
  fun sectionsKeepTheOrderTheUserGaveThem() {
    val all = MusicTab.entries.toList()
    assertEquals(all, orderedMusicTabs(emptyList()))
    val own = orderedMusicTabs(listOf("FOLDERS", "WRONG", "ALBUMS", "FOLDERS"))
    assertEquals(listOf(MusicTab.FOLDERS, MusicTab.ALBUMS), own.take(2))
    assertEquals(all.toSet(), own.toSet())
    assertEquals(all.size, own.size)
  }

  @Test
  fun aSoftenedPictureKeepsItsColour() {
    val side = 6
    val even = IntArray(side * side) { 0xFF336699.toInt() }
    com.a67med.frame.ui.softenPixels(even, side)
    assertTrue(even.all { it == 0xFF336699.toInt() })
    val split = IntArray(side * side) { if (it % side < 3) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    com.a67med.frame.ui.softenPixels(split, side)
    val row = split.take(side).map { it and 0xFF }
    // Dark flows into bright without a step back.
    assertEquals(row.sorted(), row)
    assertTrue(row.first() < row.last() && row[2] > 0 && row[3] < 255)
  }
}
