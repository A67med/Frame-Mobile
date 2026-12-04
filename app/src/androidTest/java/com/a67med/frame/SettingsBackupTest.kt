// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.preferences.SettingsManager
import app.gyrolet.mpvrx.preferences.preference.AndroidPreferenceStore
import app.gyrolet.mpvrx.preferences.preference.defaultSharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SettingsBackupTest {
  @Test fun backupRestoreAndResetPreserveLocalSecretsAndConfiguration() = runBlocking {
    val app = InstrumentationRegistry.getInstrumentation().targetContext
    val name = "backup-test-" + System.nanoTime()
    val context = object : ContextWrapper(app) {
      override fun getSharedPreferences(key: String?, mode: Int) = app.getSharedPreferences(name, mode)
    }
    val prefs = context.defaultSharedPreferences()
    val manager = SettingsManager(context, AndroidPreferenceStore(context))
    val xml = File.createTempFile("settings", ".xml", app.cacheDir)
    try {
      val protected = listOf("frame_tmdb_api_key", "frame_opensubtitles_password", "frame_opensubtitles_jwt",
        "ai_openai_api_key", "ai_custom_openai_base_url", "mpv.conf", "input.conf", "mpv_conf_storage_location_uri")
      prefs.edit().apply {
        protected.forEach { putString(it, "synthetic-private-value") }
        putBoolean("reduce_motion", true)
      }.commit()
      manager.exportSettings(Uri.fromFile(xml)).getOrThrow()
      val exported = xml.readText()
      assertTrue(exported.contains("reduce_motion"))
      assertFalse(exported.contains("synthetic-private-value"))
      protected.forEach { assertFalse(exported.contains("key=\"$it\"")) }
      prefs.edit().putBoolean("reduce_motion", false).commit()
      val oldPrefs = protected.joinToString("") { "<preference key=\"$it\" type=\"string\" value=\"legacy-value\"/>" }
      xml.writeText(exported.replace("</preferences>", oldPrefs + "</preferences>"))
      manager.importSettings(Uri.fromFile(xml)).getOrThrow()
      assertTrue(prefs.getBoolean("reduce_motion", false))
      manager.resetSettings()
      assertFalse(prefs.contains("reduce_motion"))
      protected.forEach { assertEquals("synthetic-private-value", prefs.getString(it, null)) }
    } finally {
      app.deleteSharedPreferences(name)
      xml.delete()
    }
    Unit
  }
}
