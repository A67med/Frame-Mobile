/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import app.gyrolet.mpvrx.ui.browser.music.FolderGroupingEntry
import app.gyrolet.mpvrx.ui.browser.music.MusicLibraryScanner
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.groupMusicFolderEntries
import app.gyrolet.mpvrx.ui.browser.music.resolveVisibleMusicTabs
import com.a67med.frame.ui.FrameSettingsSearchAction
import com.a67med.frame.ui.FrameSettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameV050MusicAndSettingsTest {
  @Test
  fun sourceFolderPolicyIncludesOnlyExplicitlySelectedFolders() {
    val folderA = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FFLAC"
    val folderB = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FAmbient"
    val unrelatedFolder = "content://com.android.externalstorage.documents/tree/primary%3ADownloads"
    val candidates = listOf("Track A" to folderA, "Track B" to folderB, "Voice Note" to unrelatedFolder)

    // No folders selected -> no songs appear (never scans all device audio)
    assertTrue(candidates.filter { MusicLibraryScanner.SourceFolderPolicy.isIncludedSourceFolder(it.second, emptySet()) }.isEmpty())

    // Single folder selected -> only that folder's tracks appear
    val onlyA = candidates.filter { MusicLibraryScanner.SourceFolderPolicy.isIncludedSourceFolder(it.second, setOf(folderA)) }
    assertEquals(listOf("Track A"), onlyA.map { it.first })

    // Multiple folders selected -> only those folders appear, unrelated device audio excluded
    val bothAB = candidates.filter { MusicLibraryScanner.SourceFolderPolicy.isIncludedSourceFolder(it.second, setOf(folderA, folderB)) }
    assertEquals(listOf("Track A", "Track B"), bothAB.map { it.first })

    // Removing a folder immediately excludes its songs
    val afterRemovingA = candidates.filter { MusicLibraryScanner.SourceFolderPolicy.isIncludedSourceFolder(it.second, setOf(folderB)) }
    assertEquals(listOf("Track B"), afterRemovingA.map { it.first })

    // Whitespace normalization
    assertEquals(setOf(folderA), MusicLibraryScanner.SourceFolderPolicy.normalizeFolders(setOf("  $folderA  ", "")))
  }

  @Test
  fun sourceFolderPolicyFormatsReadableFolderPaths() {
    val uri = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FLo-Fi"
    assertEquals("Lo-Fi", MusicLibraryScanner.SourceFolderPolicy.fallbackDisplayName(uri))
    assertEquals("Internal storage / Music/Lo-Fi", MusicLibraryScanner.SourceFolderPolicy.readableStoragePath(uri))
  }

  @Test
  fun groupMusicFolderEntriesIsolatesControlledSubfoldersAcrossRoots() {
    val rootA = "content://docs/tree/primary%3AMusic"
    val rootB = "content://docs/tree/SDCARD%3AMusic"
    val entries =
      listOf(
        FolderGroupingEntry(rootA, "Jazz", "Music/Jazz", 120_000L),
        FolderGroupingEntry(rootA, "Jazz", "Music/Jazz", 240_000L),
        FolderGroupingEntry(rootB, "Jazz", "Music/Jazz", 180_000L),
      )

    val groups = groupMusicFolderEntries(entries)
    assertEquals(2, groups.size)
    assertEquals(setOf(2, 1), groups.map { it.songCount }.toSet())
    assertEquals(setOf(360_000L, 180_000L), groups.map { it.totalDurationMs }.toSet())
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
