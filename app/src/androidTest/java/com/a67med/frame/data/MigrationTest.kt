// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.data

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.di.MPVRX_MIGRATIONS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Upgrades a filled database from every exported version with the migrations the app ships. */
class MigrationTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  @Test fun everyFrameVersionUpgradesWithItsData() {
    for (version in SchemaFixture.versions("com.a67med.frame.data.FrameDatabase")) {
      val fixture = SchemaFixture.frame(version)
      upgrade(fixture, FrameDatabase::class.java, FrameDatabase.MIGRATIONS) { room ->
        assertKept(fixture, room.openHelper.writableDatabase)
        // The real queries must also read the upgraded rows.
        runBlocking {
          assertEquals("saved treeUri", room.libraryDao().getFolders().single().treeUri)
          val media = checkNotNull(room.libraryDao().getMediaByUri("saved documentUri"))
          assertEquals("Hidden state from version $version", version >= 6, media.hidden)
          val progress = checkNotNull(room.watchHistoryDao().getProgress("saved mediaKey"))
          assertTrue(progress.watched)
          assertEquals(1L, progress.positionMs)
        }
      }
    }
  }

  @Test fun everyPlayerVersionUpgradesWithItsData() {
    // Version 35 removed the retired online services together with their stored sign-ins.
    val retired = setOf("network_connections", "navidrome_servers", "jellyfin_servers", "audiobookshelf_servers")
    val retiredColumns = setOf("xtreamAccountKey", "xtreamServerUrl", "xtreamUsername", "xtreamEncryptedPassword")
    for (version in SchemaFixture.versions("app.gyrolet.mpvrx.database.MpvRxDatabase")) {
      val fixture = SchemaFixture.mpvRx(version)
      upgrade(fixture, MpvRxDatabase::class.java, MPVRX_MIGRATIONS) { room ->
        val db = room.openHelper.writableDatabase
        if (version >= 35) return@upgrade assertKept(fixture, db)
        assertKept(fixture, db, retired, mapOf("PlaylistEntity" to retiredColumns))
        for (table in retired) {
          db.query("SELECT COUNT(*) FROM `$table`").use { it.moveToFirst(); assertEquals(table, 0, it.getInt(0)) }
        }
        db.query("SELECT ${retiredColumns.joinToString()} FROM PlaylistEntity").use {
          it.moveToFirst()
          for (index in retiredColumns.indices) assertTrue(it.isNull(index))
        }
      }
    }
  }

  @Test fun firstVersionKeepsProgressOfOtherProfiles() {
    val fixture = SchemaFixture.frame(1)
    val name = "profiles-" + System.nanoTime()
    try {
      fixture.create(context.getDatabasePath(name)).use { db ->
        fixture.fill(db)
        db.execSQL("INSERT INTO frame_profiles VALUES (2,'Second','#000000','S','en',0,5)")
        db.execSQL(
          "INSERT INTO frame_watch_progress VALUES (2,'saved mediaKey','file:///b',NULL,NULL,'MOVIE','B','',NULL,NULL,NULL,NULL,77,100,0,9)",
        )
      }
      val room = Room.databaseBuilder(context, FrameDatabase::class.java, name).addMigrations(*FrameDatabase.MIGRATIONS).build()
      try {
        runBlocking { assertEquals(1L, room.watchHistoryDao().getProgress("saved mediaKey")?.positionMs) }
        room.openHelper.writableDatabase
          .query("SELECT profileId, positionMs FROM frame_legacy_watch_progress").use {
            assertEquals(1, it.count)
            it.moveToFirst()
            assertEquals(2, it.getInt(0))
            assertEquals(77, it.getInt(1))
          }
      } finally {
        room.close()
      }
    } finally {
      context.deleteDatabase(name)
    }
  }

  private fun <T : RoomDatabase> upgrade(
    fixture: SchemaFixture,
    type: Class<T>,
    migrations: Array<out Migration>,
    check: (T) -> Unit,
  ) {
    val name = "upgrade-${type.simpleName}-${fixture.version}-${System.nanoTime()}"
    try {
      fixture.create(context.getDatabasePath(name)).use(fixture::fill)
      val room = Room.databaseBuilder(context, type, name).addMigrations(*migrations).build()
      try {
        // Opening runs the migrations and Room's comparison with the current schema.
        check(room)
        val broken = room.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { cursor ->
          buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        // Android's SQLite keeps the old parent name when a parent table is renamed, so the collection
        // items that version 2 set aside name a table that is gone. Their rows are checked above, and
        // the app never uses that table.
        assertEquals(
          "Broken references after version ${fixture.version}",
          emptyList<String>(),
          broken - "frame_legacy_collection_items",
        )
      } catch (error: Throwable) {
        throw AssertionError("${type.simpleName} upgrade from version ${fixture.version}: ${error.message}", error)
      } finally {
        room.close()
      }
    } finally {
      context.deleteDatabase(name)
    }
  }

  private fun assertKept(
    fixture: SchemaFixture,
    db: SupportSQLiteDatabase,
    skippedTables: Set<String> = emptySet(),
    skippedColumns: Map<String, Set<String>> = emptyMap(),
  ) {
    val current = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
      buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }
    for ((table, columns) in fixture.tables) {
      if (table in skippedTables) continue
      // Version 2 set the tables of removed features aside instead of dropping them.
      val kept = if (table in current) table else table.replaceFirst("frame_", "frame_legacy_")
      db.query("SELECT * FROM `$kept`").use { cursor ->
        assertEquals("Rows in $table", 1, cursor.count)
        cursor.moveToFirst()
        for (column in columns) {
          if (column.name in skippedColumns[table].orEmpty()) continue
          val index = cursor.getColumnIndex(column.name)
          if (index < 0) {
            assertEquals("Only profiles were removed", "profileId", column.name)
            continue
          }
          val value: Any = when (column.affinity) {
            "INTEGER" -> cursor.getLong(index)
            "REAL" -> cursor.getDouble(index)
            else -> cursor.getString(index)
          }
          assertEquals("$table.${column.name}", SchemaFixture.sampleValue(column), value)
        }
      }
    }
  }
}
