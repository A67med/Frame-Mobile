// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.data

import androidx.room.migration.Migration
import app.gyrolet.mpvrx.di.MPVRX_MIGRATIONS
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Finds a missing or edited database version without a device. */
class SchemaHistoryTest {
  private val schemas = listOf(File("schemas"), File("app/schemas")).first(File::isDirectory)

  /** Schemas users already have. Changing an entity without a new version breaks their upgrade. */
  private val shippedFrame = mapOf(
    1 to "cc1fbb39ff81cf8d962a1dd9a85431fa",
    4 to "d04c137a0e970750810700b826c8c279",
    5 to "24144f88798a9d87b97aed039bbe8686",
    6 to "fcaadc0b00fc27b86448e84e3240bb63",
    7 to "e1e7b63a1d843e6f6da406b4df1b6e4d",
    8 to "b10c7cf50961c0a98f3a52340d4e6451",
    9 to "abfb14d474a2e19fecc3071668da40f1",
  )

  private val shippedPlayer = mapOf(
    34 to "c88174ae494fe80c59cc96795918a227",
    35 to "c88174ae494fe80c59cc96795918a227",
  )

  @Test fun shippedSchemasStayUnchanged() {
    for ((version, hash) in shippedFrame) assertEquals("Frame version $version", hash, hash(FRAME, version))
    for ((version, hash) in shippedPlayer) assertEquals("Player version $version", hash, hash(PLAYER, version))
  }

  @Test fun everyVersionReachesTheCurrentOne() {
    assertReaches(FRAME, FrameDatabase.MIGRATIONS)
    assertReaches(PLAYER, MPVRX_MIGRATIONS)
  }

  private fun assertReaches(database: String, migrations: Array<out Migration>) {
    val current = File(schemas, database).listFiles().orEmpty().maxOf { it.nameWithoutExtension.toInt() }
    assertEquals("$database needs a migration to its newest schema", current, migrations.maxOf { it.endVersion })
    for (start in 1 until current) {
      var version = start
      // Room also takes the longest step available from each version.
      while (version < current) {
        version = migrations.filter { it.startVersion == version }.maxOfOrNull { it.endVersion } ?: break
      }
      assertEquals("$database version $start cannot upgrade", current, version)
    }
    assertTrue(migrations.all { it.endVersion > it.startVersion })
  }

  private fun hash(database: String, version: Int): String =
    Regex("\"identityHash\": \"([0-9a-f]{32})\"").find(File(schemas, "$database/$version.json").readText())!!.groupValues[1]

  private companion object {
    const val FRAME = "com.a67med.frame.data.FrameDatabase"
    const val PLAYER = "app.gyrolet.mpvrx.database.MpvRxDatabase"
  }
}
