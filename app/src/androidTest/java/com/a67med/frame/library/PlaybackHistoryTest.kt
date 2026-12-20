/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame.library

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import app.gyrolet.mpvrx.database.repository.PlaybackStateRepositoryImpl
import app.gyrolet.mpvrx.preferences.preference.AndroidPreferenceStore
import app.gyrolet.mpvrx.ui.player.*
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.*
import com.a67med.frame.theme.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.koin.core.context.GlobalContext
import java.io.File

class PlaybackHistoryTest {
  private val instrument = InstrumentationRegistry.getInstrumentation()
  private val context = instrument.targetContext
  private val frame = Room.inMemoryDatabaseBuilder(context, FrameDatabase::class.java).build()
  private val player = Room.inMemoryDatabaseBuilder(context, MpvRxDatabase::class.java).build()
  private val history = frame.watchHistoryDao()
  private val library = frame.libraryDao()
  private val native = PlaybackStateRepositoryImpl(player, history)
  private val sync = FramePlaybackSync(context, frame, native, library, history)
  private val directory = File(context.cacheDir, "history-test-" + System.nanoTime()).apply { mkdir() }
  private var folder = 0L

  @Before fun prepare() = runBlocking {
    folder = library.insertFolder(LibraryFolderEntity(treeUri = directory.toURI().toString(), displayName = "Test"))
  }

  @After fun finish() {
    frame.close()
    player.close()
    directory.deleteRecursively()
  }

  private suspend fun episode(number: Int, readable: Boolean = true): LibraryMediaEntity {
    val file = File(directory, "Series S01E0$number.mp4")
    if (readable) file.writeText("test media")
    val media = LibraryMediaEntity(folderId = folder, documentUri = Uri.fromFile(file).toString(), fileName = file.name,
      relativePath = file.name, title = "Series", parsedTitle = "Series", mediaKind = "EPISODE", seasonNumber = 1, episodeNumber = number)
    return media.copy(id = library.upsertMedia(media))
  }

  private suspend fun save(media: LibraryMediaEntity, generation: Long = 1, position: Int = 21) {
    val id = PlaybackIdentity.forLocalPath(Uri.parse(media.documentUri).path!!)
    sync.save(generation, id, media.documentUri, media.title, false) {
      PlaybackStateEntity(id, position, 1.25, sid = 3, subDelay = 10, subSpeed = 1.0, aid = 2, audioDelay = 0, timeRemaining = 40)
    }
  }

  @Test fun separateCopiesAndLateSavesFollowTheirOwnRoomRows() = runBlocking {
    val first = episode(1).copy(seriesTmdbId = 42)
    val copy = episode(2).copy(seriesTmdbId = 42, episodeNumber = 1)
    library.updateMedia(first)
    library.updateMedia(copy)
    save(first, position = 20)
    save(copy, position = 40)
    val moved = first.copy(documentUri = first.documentUri + ".renamed", hidden = true)
    sync.moveMedia(moved, first.documentUri)
    save(first, position = 23)
    assertNull(history.getProgressByDocumentUri(first.documentUri))
    assertEquals(23000L, history.getProgressByDocumentUri(moved.documentUri)!!.positionMs)
    assertEquals(40000L, history.getProgressByDocumentUri(copy.documentUri)!!.positionMs)
    assertTrue(library.getMediaById(first.id)!!.hidden)
    assertEquals(2, history.allHistory().size)
  }

  @Test fun removeResetsBothStoresAndUndoRespectsNewPlayback() = runBlocking {
    val media = episode(1)
    val other = episode(2)
    save(media)
    save(other)
    val record = history.getProgressByDocumentUri(media.documentUri)!!
    val id = requireNotNull(record.nativeIdentity)
    val undo = sync.remove(setOf(record.mediaKey))!!
    assertNull(history.getProgress(record.mediaKey))
    val reset = native.getVideoDataByTitle(id)!!
    assertEquals(0, reset.lastPosition)
    assertFalse(reset.hasBeenWatched)
    assertEquals(3, reset.sid)
    assertEquals(1.25, reset.playbackSpeed, 0.0)
    assertNotNull(history.getProgressByDocumentUri(other.documentUri))
    assertTrue(sync.undo(undo))
    assertEquals(21, native.getVideoDataByTitle(id)!!.lastPosition)
    val secondRemoval = sync.remove(setOf(record.mediaKey))!!
    save(media, generation = 0)
    assertNull(history.getProgress(record.mediaKey))
    save(media, generation = PlaybackSession.state.value.generation + 1, position = 32)
    assertFalse(sync.undo(secondRemoval))
    assertEquals(32_000L, history.getProgress(record.mediaKey)!!.positionMs)
    assertTrue(File(Uri.parse(media.documentUri).path!!).exists())
    assertEquals(2, library.getAvailableMedia().size)
  }

  @Test fun bulkAndClearPreserveMediaAndRecoverPendingNativeResetOnFirstRead() = runBlocking {
    (1..3).forEach { save(episode(it)) }
    sync.remove(history.allHistory().take(2).map { it.mediaKey }.toSet())
    val remaining = history.allHistory().single()
    val id = requireNotNull(remaining.nativeIdentity)
    history.enqueueResets(listOf(PendingPlaybackReset(id)))
    val reopened = PlaybackStateRepositoryImpl(player, history)
    assertEquals(0, reopened.getVideoDataByTitle(id)!!.lastPosition)
    assertTrue(history.pendingResets().isEmpty())
    sync.remove(null)
    assertTrue(history.allHistory().isEmpty())
    assertTrue(history.observeContinueWatching().first().isEmpty())
    assertEquals(3, library.getAvailableMedia().size)
    assertEquals(3, directory.listFiles()!!.size)
    assertTrue(native.getAllPlaybackStates().all { it.lastPosition == 0 && !it.hasBeenWatched })
  }

  @Test fun quickResumeUsesSavedPositionOfAccessibleEpisodeAndStagesItsQueue() = runBlocking {
    val first = episode(1)
    val second = episode(2)
    save(first)
    save(episode(4, false))
    val koin = GlobalContext.get()
    val manager = SmartLibraryManager(context, library, history, koin.get(), koin.get(), native, koin.get(), sync)
    val launches = mutableListOf<Intent>()
    val capture = object : ContextWrapper(context) { override fun startActivity(intent: Intent) { launches.add(intent) } }
    assertEquals(listOf(first.documentUri), manager.observeContinueWatching().first().map { it.documentUri })
    assertTrue(manager.quickResume(capture))
    assertFalse(manager.quickResume(capture))
    val intent = launches.single()
    assertEquals(first.documentUri, intent.data.toString())
    assertEquals(PlayerActivity::class.java.name, intent.component?.className)
    assertEquals(21_000, intent.getIntExtra("position", -1))
    val prepared = PreparedPlaybackLaunchStore.consume(intent.getLongExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_TOKEN, 0)) as PreparedPlaybackLaunchResult.Accepted
    assertEquals(listOf(first.documentUri, second.documentUri), prepared.launch.items.map { it.originalUri })
  }

  @Test fun navigationPreferenceSurvivesReopeningStore() {
    val name = "island-test"
    val shared = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    try {
      val style = NavigationStyle(shape = IslandShape.Edge, indicator = IslandIndicator.Dot)
      FramePreferences(AndroidPreferenceStore(context, shared)).navigation.set(style)
      assertEquals(style, FramePreferences(AndroidPreferenceStore(context, shared)).navigation.get())
    } finally { context.deleteSharedPreferences(name) }
  }

  @Test fun versionFourUpgradeKeepsProgressAndFolderRecords() = runBlocking {
    val name = "history-v4-" + System.nanoTime() + ".db"
    val schema = JSONObject(instrument.context.assets.open("com.a67med.frame.data.FrameDatabase/4.json").bufferedReader().use { it.readText() }).getJSONObject("database")
    try {
      SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { old ->
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
          val entity = entities.getJSONObject(i)
          val table = entity.getString("tableName")
          fun sql(template: String) = old.execSQL(template.replace("$" + "{TABLE_NAME}", table))
          sql(entity.getString("createSql"))
          val indexes = entity.optJSONArray("indices") ?: continue
          for (j in 0 until indexes.length()) sql(indexes.getJSONObject(j).getString("createSql"))
        }
        old.execSQL("INSERT INTO frame_library_folders VALUES (1,'content://kept','Kept',1,2,1,1,1)")
        old.execSQL("INSERT INTO frame_watch_progress VALUES ('direct:key','file:///demo',NULL,NULL,'MOVIE','Film','',NULL,NULL,NULL,NULL,12500,30000,0,1)")
        old.version = 4
      }
      val migrated =
        Room.databaseBuilder(context, FrameDatabase::class.java, name)
          .addMigrations(
            FrameDatabase.MIGRATION_4_5,
            FrameDatabase.MIGRATION_5_6,
            FrameDatabase.MIGRATION_6_7,
            FrameDatabase.MIGRATION_7_8,
          )
          .build()
      try {
        assertEquals(12500L, migrated.watchHistoryDao().getProgress("direct:key")!!.positionMs)
        assertNull(migrated.watchHistoryDao().getProgress("direct:key")!!.nativeIdentity)
        assertEquals("content://kept", migrated.libraryDao().getFolders().single().treeUri)
        assertTrue(migrated.watchHistoryDao().pendingResets().isEmpty())
      } finally { migrated.close() }
    } finally { context.deleteDatabase(name) }
  }

  @Test fun hideUnhideAndDeleteMoviePreserveWatchHistoryAndOnlyDeleteTargetFile() = runBlocking {
    val movieFile = File(directory, "Blade Runner 2049 (2017).mkv").apply { writeText("movie-bytes") }
    val subtitleFile = File(directory, "Blade Runner 2049 (2017).srt").apply { writeText("sub-bytes") }
    val otherFile = File(directory, "Arrival (2016).mkv").apply { writeText("other-bytes") }
    val movie =
      LibraryMediaEntity(
        folderId = folder,
        documentUri = Uri.fromFile(movieFile).toString(),
        fileName = movieFile.name,
        relativePath = movieFile.name,
        mediaKind = LocalMediaKind.MOVIE.name,
        parsedTitle = "Blade Runner 2049",
        parsedYear = 2017,
        title = "Blade Runner 2049",
      ).let { it.copy(id = library.upsertMedia(it)) }
    save(movie, position = 45)

    val koin = GlobalContext.get()
    val manager = SmartLibraryManager(context, library, history, koin.get(), koin.get(), native, koin.get(), sync)

    // Hide removes from active library and resumable movies without deleting file or watch progress.
    assertTrue(manager.hideMovie(movie.id))
    assertTrue(library.observeAvailableMedia().first().none { it.id == movie.id })
    assertTrue(manager.observeResumableMovies().first().isEmpty())
    assertEquals(listOf(movie.id), library.observeHiddenMovies().first().map { it.id })
    assertTrue(movieFile.exists())
    assertEquals(45_000L, history.getProgressByDocumentUri(movie.documentUri)!!.positionMs)

    // Unhide restores to Library with progress intact.
    assertTrue(manager.unhideMovie(movie.id))
    assertEquals(listOf(movie.id), library.observeAvailableMedia().first().map { it.id })
    assertEquals(listOf(movie.id), manager.observeResumableMovies().first().mapNotNull { it.media?.id })
    assertEquals(45_000L, history.getProgressByDocumentUri(movie.documentUri)!!.positionMs)

    // Delete from device removes only the target movie file and its Library row, keeping subtitles, siblings, and watch history.
    assertEquals(DeleteMovieResult.Deleted, manager.deleteMovieFromDevice(movie.id))
    assertFalse(movieFile.exists())
    assertTrue(subtitleFile.exists())
    assertTrue(otherFile.exists())
    assertNull(library.getMediaById(movie.id))
    assertTrue(manager.observeResumableMovies().first().isEmpty())
    assertEquals(45_000L, history.getProgressByDocumentUri(movie.documentUri)!!.positionMs)
  }
}
