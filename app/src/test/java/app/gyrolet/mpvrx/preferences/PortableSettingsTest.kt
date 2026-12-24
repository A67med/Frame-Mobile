// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.preferences

import app.gyrolet.mpvrx.preferences.preference.Preference
import app.gyrolet.mpvrx.preferences.preference.PreferenceStore
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.ui.FrameSettingsSearchAction
import com.a67med.frame.ui.FrameSettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class PortableSettingsTest {
  @Test
  fun everyFrameSettingIsEitherBackedUpOrDeliberatelyPrivate() {
    val keys = mutableSetOf<String>()
    val preference = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Preference::class.java)) { _, _, _ -> null }
    val store =
      Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PreferenceStore::class.java)) { _, method, args ->
        if (method.returnType == Preference::class.java) keys += args[0] as String
        preference
      } as PreferenceStore
    FramePreferences(store)

    assertTrue(keys.size > 30)
    assertEquals("Add new settings to portableSettings, or here if they must stay private", privateFrameSettings, keys - portableSettings)
  }

  @Test
  fun credentialsAndFoldersAreNeverExported() {
    val private = Regex("api_key|password|jwt|token|_uri|_folder|pin_|security_|\\.conf")
    assertEquals(emptyList<String>(), portableSettings.filter { private.containsMatchIn(it) })
    assertTrue(portableSettings.intersect(localResetSettings).isEmpty())
  }

  @Test
  fun restoringRecognisesFramesOwnBackups() {
    assertTrue(SettingsManager.isSettingsBackupName("frame_settings_20261224_101500.xml"))
    assertTrue(SettingsManager.isSettingsBackupName("frame_settings_20261224_101500 (1).XML"))
    assertTrue(SettingsManager.isSettingsBackupName("mpvrx_settings_20250101_000000.xml"))
    assertFalse(SettingsManager.isSettingsBackupName("notes.xml"))
    assertFalse(SettingsManager.isSettingsBackupName("frame_settings_20261224_101500.txt"))
  }

  @Test
  fun settingsAreGroupedOnceAndEveryActionCanBeFound() {
    val entries = FrameSettingsSearchCatalog.entries
    assertEquals(entries.size, entries.map { it.id }.toSet().size)
    assertEquals(
      listOf("General", "Library", "Playback", "Subtitles", "Storage & backup", "About"),
      FrameSettingsSearchCatalog.sections.map { it.first },
    )
    assertTrue("no section with a single row", FrameSettingsSearchCatalog.sections.all { it.second.size > 1 })
    val rows = FrameSettingsSearchCatalog.sections.flatMap { it.second }
    assertEquals("one row per destination", rows.size, rows.map { it.action }.toSet().size)
    assertEquals(FrameSettingsSearchAction.entries.toSet(), entries.map { it.action }.toSet())
    for (entry in entries) assertTrue(entry.title, FrameSettingsSearchCatalog.search(entry.title).contains(entry))
  }

  @Test
  fun commonWordsLeadToTheRightSetting() {
    fun first(query: String) = FrameSettingsSearchCatalog.search(query).first().action
    assertEquals(FrameSettingsSearchAction.CHECK_FOR_UPDATES, first("update"))
    assertEquals(FrameSettingsSearchAction.OPEN_ADVANCED_PREFS, first("backup"))
    assertEquals(FrameSettingsSearchAction.OPEN_AUDIO_PREFS, first("equalizer"))
    assertEquals(FrameSettingsSearchAction.OPEN_PLAYER_CONTROLS, first("seekbar"))
    for (suggestion in FrameSettingsSearchCatalog.quickSuggestions) {
      assertTrue(suggestion, FrameSettingsSearchCatalog.search(suggestion).isNotEmpty())
    }
  }
}
