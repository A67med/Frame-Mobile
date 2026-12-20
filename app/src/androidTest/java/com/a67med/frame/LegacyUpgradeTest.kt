// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.database.repository.SecureFolderRepository
import app.gyrolet.mpvrx.di.MIGRATION_34_35
import com.a67med.frame.data.FrameDatabase
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyUpgradeTest {
  private val instrument = InstrumentationRegistry.getInstrumentation()
  private val context = instrument.targetContext

  @Test fun retiredServerCredentialsAreClearedAndLocalPlaylistsSurvive() = runBlocking {
    val name = "frame-upgrade-" + System.nanoTime()
    val path = "app.gyrolet.mpvrx.database.MpvRxDatabase/34.json"
    try {
      val schema = instrument.context.assets.open(path).bufferedReader().use { JSONObject(it.readText()) }
      SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
          val entity = entities.getJSONObject(i)
          fun create(sql: String) = db.execSQL(sql.replace("$" + "{TABLE_NAME}", entity.getString("tableName")))
          create(entity.getString("createSql"))
          val indices = entity.optJSONArray("indices") ?: continue
          for (j in 0 until indices.length()) create(indices.getJSONObject(j).getString("createSql"))
        }
        db.execSQL("INSERT INTO jellyfin_servers VALUES (1,'fixture','https://example.invalid','1','fixture','test',0)")
        db.execSQL("INSERT INTO PlaylistEntity (name,createdAt,updatedAt,isM3uPlaylist,isAudio,isXtreamPlaylist) VALUES ('Local',1,1,0,0,0)")
        db.execSQL("INSERT INTO PlaylistEntity (name,createdAt,updatedAt,isM3uPlaylist,isAudio,isXtreamPlaylist,xtreamUsername,xtreamEncryptedPassword) VALUES ('Legacy',1,1,1,0,1,'fixture','test')")
        db.version = 34
      }
      val room = Room.databaseBuilder(context, MpvRxDatabase::class.java, name).addMigrations(MIGRATION_34_35).build()
      try {
        val db = room.openHelper.writableDatabase
        fun count(sql: String) = db.query(sql).use { cursor -> check(cursor.moveToFirst()); cursor.getInt(0) }
        assertEquals(0, count("SELECT COUNT(*) FROM jellyfin_servers"))
        assertEquals(0, count("SELECT COUNT(*) FROM PlaylistEntity WHERE xtreamUsername IS NOT NULL OR xtreamEncryptedPassword IS NOT NULL"))
        assertEquals(1, count("SELECT COUNT(*) FROM PlaylistEntity WHERE name='Local'"))
      } finally {
        room.close()
      }
    } finally {
      context.deleteDatabase(name)
    }
    Unit
  }

  @Test fun inaccessibleRecoveryDestinationKeepsIndexedAndUnindexedFiles() = runBlocking {
    val privateFiles = File(context.cacheDir, "recovery-" + System.nanoTime()).apply { check(mkdir()) }
    val scoped = object : ContextWrapper(context) {
      override fun getFilesDir(): File = privateFiles
    }
    val database = Room.inMemoryDatabaseBuilder(context, MpvRxDatabase::class.java).build()
    try {
      val directory = File(privateFiles, "secure_media").apply { check(mkdir()) }
      val indexed = File(directory, "saved.mp4").apply { writeText("original") }
      val orphan = File(directory, "unindexed.mp4").apply { writeText("unindexed original") }
      database.openHelper.writableDatabase.execSQL(
        "INSERT INTO secure_media (originalPath,secureFilePath,fileName,fileSize,mimeType,dateHidden) VALUES (?,?,?,?,?,?)",
        arrayOf("fixture.mp4", indexed.path, "fixture.mp4", indexed.length(), "video/mp4", 1),
      )
      val recovery = SecureFolderRepository(database.secureMediaDao())
      assertEquals(2, recovery.pending(scoped))
      assertEquals(0, recovery.recover(scoped, Uri.parse("content://invalid.frame.fixture/tree/missing")))
      assertEquals("original", indexed.readText())
      assertEquals("unindexed original", orphan.readText())
      assertEquals(2, recovery.pending(scoped))
      assertTrue(database.secureMediaDao().getAll().single().secureFilePath == indexed.path)
    } finally {
      database.close()
      privateFiles.deleteRecursively()
    }
  }

  @Test fun frameDatabaseV7UpgradesToV8PreservingWatchProgressAndAddingIndex() = runBlocking {
    val name = "frame-cinema-upgrade-" + System.nanoTime()
    val path = "com.a67med.frame.data.FrameDatabase/7.json"
    try {
      val schema = instrument.context.assets.open(path).bufferedReader().use { JSONObject(it.readText()) }
      SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
          val entity = entities.getJSONObject(i)
          fun create(sql: String) = db.execSQL(sql.replace("$" + "{TABLE_NAME}", entity.getString("tableName")))
          create(entity.getString("createSql"))
          val indices = entity.optJSONArray("indices") ?: continue
          for (j in 0 until indices.length()) create(indices.getJSONObject(j).getString("createSql"))
        }
        db.execSQL(
          """
          INSERT INTO frame_watch_progress
          (mediaKey, documentUri, tmdbId, seriesTmdbId, mediaKind, title, subtitle, posterPath, backdropPath,
           seasonNumber, episodeNumber, positionMs, durationMs, watched, lastWatchedAt, nativeIdentity)
          VALUES ('local:42', 'content://tree/video.mkv', 100, NULL, 'MOVIE', 'Dune', '', NULL, NULL,
                  NULL, NULL, 120000, 9000000, 0, 1700000000000, 'id:42')
          """.trimIndent(),
        )
        db.version = 7
      }
      val room =
        Room.databaseBuilder(context, FrameDatabase::class.java, name)
          .addMigrations(FrameDatabase.MIGRATION_7_8)
          .build()
      try {
        val row = room.watchHistoryDao().getProgressByDocumentUri("content://tree/video.mkv")
        assertEquals("local:42", row?.mediaKey)
        assertEquals(120000L, row?.positionMs)
        val hasIndex =
          room.openHelper.writableDatabase
            .query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_frame_watch_progress_documentUri'")
            .use { it.moveToFirst() }
        assertTrue(hasIndex)
      } finally {
        room.close()
      }
    } finally {
      context.deleteDatabase(name)
    }
    Unit
  }
}
