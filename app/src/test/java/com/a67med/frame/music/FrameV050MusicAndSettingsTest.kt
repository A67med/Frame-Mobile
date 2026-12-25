/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.resolveVisibleMusicTabs
import com.a67med.frame.ui.FrameSettingsSearchAction
import com.a67med.frame.ui.FrameSettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameV050MusicAndSettingsTest {
  @Test
  fun onlyExplicitlySelectedFoldersCount() {
    val folder = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FFLAC"
    assertEquals(emptySet<String>(), MusicFolders.clean(emptySet()))
    assertEquals(setOf(folder), MusicFolders.clean(setOf("  $folder  ", "")))
  }

  @Test
  fun foldersHaveReadableNamesAndPlaces() {
    val uri = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FLo-Fi"
    assertEquals("Lo-Fi", MusicFolders.name(uri))
    assertEquals("Internal storage / Music/Lo-Fi", MusicFolders.location(uri))
  }

  @Test
  fun foldersOfTheSameNameInTwoPlacesStayApart() {
    val rootA = "content://docs/tree/primary%3AMusic"
    val rootB = "content://docs/tree/SDCARD%3AMusic"
    val library =
      MusicLibrary.of(
        listOf(
          testSong("One", folder = "Music/Jazz", tree = rootA, seconds = 120),
          testSong("Two", folder = "Music/Jazz", tree = rootA, seconds = 240),
          testSong("Three", folder = "Music/Jazz", tree = rootB, seconds = 180),
        ),
        minimumSeconds = 0,
      )

    assertEquals(listOf("Jazz", "Jazz"), library.folders.map { it.name })
    assertEquals(setOf(2, 1), library.folders.map { it.songs.size }.toSet())
    assertEquals(setOf(360_000L, 180_000L), library.folders.map { it.durationMs }.toSet())
  }

  @Test
  fun visibleMusicTabsRespectTogglesAndKeepFallbackSection() {
    val defaultOrder = MusicTab.entries.map { it.name }

    // Hide Artists and Folders without losing Songs/Albums/Playlists
    val hidden =
      resolveVisibleMusicTabs(
        orderList = defaultOrder,
        enabledSet = setOf("SONGS", "ALBUMS", "PLAYLISTS"),
      )
    assertEquals(listOf(MusicTab.SONGS, MusicTab.ALBUMS, MusicTab.PLAYLISTS), hidden)

    // Empty enabled set safely falls back to SONGS
    val fallback = resolveVisibleMusicTabs(orderList = defaultOrder, enabledSet = emptySet())
    assertEquals(listOf(MusicTab.SONGS), fallback)
  }

  @Test
  fun settingsSearchCatalogFindsMusicFoldersSectionsAndCoreDestinations() {
    assertTrue(FrameSettingsSearchCatalog.search("").isEmpty())
    assertTrue(FrameSettingsSearchCatalog.search("   ").isEmpty())

    val folderHits = FrameSettingsSearchCatalog.search("music folders")
    assertTrue(folderHits.any { it.action == FrameSettingsSearchAction.OPEN_MUSIC_SETTINGS })

    val sectionHits = FrameSettingsSearchCatalog.search("visible sections")
    assertTrue(sectionHits.any { it.id == "music_visible_sections" })

    val themeHits = FrameSettingsSearchCatalog.search("material you")
    assertEquals(FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS, themeHits.first().action)

    val frameBlackHits = FrameSettingsSearchCatalog.search("frame black")
    assertEquals(FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS, frameBlackHits.first().action)

    val navHits = FrameSettingsSearchCatalog.search("navigation island")
    assertEquals(FrameSettingsSearchAction.OPEN_GENERAL_SETTINGS, navHits.first().action)

    val aiHits = FrameSettingsSearchCatalog.search("ai subtitle")
    assertEquals(FrameSettingsSearchAction.OPEN_AI_SUBTITLES, aiHits.first().action)

    // Retired Theme Studio and Liquid Glass must not appear in Settings Search.
    assertTrue(FrameSettingsSearchCatalog.search("theme studio").isEmpty())
    assertTrue(FrameSettingsSearchCatalog.search("liquid glass").isEmpty())

    val tmdbHits = FrameSettingsSearchCatalog.search("tmdb")
    assertEquals(FrameSettingsSearchAction.DIALOG_TMDB, tmdbHits.first().action)

    assertTrue(FrameSettingsSearchCatalog.search("zzznonexistentsetting999").isEmpty())
  }

  @Test
  fun selectionStateHidesNavigationIslandAndRestoresOnRelease() {
    val owner = Any()
    NavigationBarState.claimSelection(owner, inSelectionMode = true, onlyVideos = false)
    assertTrue(NavigationBarState.isInSelectionMode)
    assertTrue(NavigationBarState.shouldHideNavigationBar)
    assertFalse(NavigationBarState.isNavBarVisible)

    NavigationBarState.releaseSelection(owner)
    assertFalse(NavigationBarState.isInSelectionMode)
    assertFalse(NavigationBarState.shouldHideNavigationBar)
  }
}
