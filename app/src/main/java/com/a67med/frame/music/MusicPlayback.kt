/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackPhase
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlaybackSessionState
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.ui.player.PreparedPlaybackLaunchStore
import app.gyrolet.mpvrx.ui.player.isDefinitelyAudioOnly
import app.gyrolet.mpvrx.utils.history.RecentlyPlayedOps
import app.gyrolet.mpvrx.utils.logging.Log
import app.gyrolet.mpvrx.utils.media.MediaUtils
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The song that is loaded, so that lists can mark it. */
data class NowPlaying(
  val path: String,
  val isPaused: Boolean,
)

/**
 * Starts songs from any screen, and remembers what played: the queue with its position for the next
 * time Frame is opened, and each song that was listened to for the recent ones.
 */
class MusicPlayback(
  context: Context,
  private val store: MusicLibraryStore,
  private val playerPreferences: PlayerPreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val files = SavedMusicQueueFiles(context.noBackupFilesDir)
  private val saved = MutableStateFlow<SavedMusicQueue?>(null)
  private val wasRead = CompletableDeferred<Unit>()
  private var isStarted = false

  val nowPlaying: StateFlow<NowPlaying?> =
    PlaybackSession.state
      .map { state -> if (state.isMusic) NowPlaying(state.currentItem!!.originalUri, state.paused) else null }
      .distinctUntilChanged()
      .stateIn(scope, SharingStarted.Eagerly, null)

  /** What can go on where it stopped. Null while music plays, and once its song is gone. */
  val leftOff: Flow<RestoredQueue?> =
    combine(saved, store.library, nowPlaying) { saved, library, now ->
      if (now != null || library == null) null else saved?.restoredFrom(library)
    }.distinctUntilChanged()

  /** The song that played last, whether or not it is still in the library. */
  val lastPath: Flow<String?> = saved.map { it?.run { paths.getOrNull(index) } }.distinctUntilChanged()

  /** [leftOff] for a widget, which may be drawn before anything was read. */
  suspend fun readLeftOff(): RestoredQueue? {
    wasRead.await()
    return saved.value?.restoredFrom(store.current())
  }

  /** Called once when the app starts, because music can also be started by a widget or a headset. */
  @OptIn(FlowPreview::class)
  @Synchronized
  fun start() {
    if (isStarted) return
    isStarted = true
    scope.launch {
      saved.value = files.read()
      wasRead.complete(Unit)
      PlaybackSession.queue
        .filter { it.isFromLibrary }
        .distinctUntilChanged { old, new -> old.items === new.items && old.shuffleOrder == new.shuffleOrder }
        .debounce(QUEUE_PAUSE_MS)
        .collect(::saveQueue)
    }
    scope.launch {
      PlaybackSession.state
        .map { Triple(it.isMusic, it.currentItem?.queueEntryId, it.paused) }
        .distinctUntilChanged()
        .collectLatest { (isMusic, _, isPaused) ->
          // The start of a song, every few seconds after that, and the moment it is paused.
          while (isMusic) {
            savePosition()
            if (isPaused) break
            delay(POSITION_INTERVAL_MS)
          }
        }
    }
    scope.launch {
      PlaybackSession.state
        .map { state -> if (state.isMusic) state.currentItem else null }
        .distinctUntilChanged { old, new -> old?.queueEntryId == new?.queueEntryId }
        .collectLatest { item -> if (item != null) recordWhenHeard(item) }
    }
  }

  private fun saveQueue(queue: PlaybackQueueState) {
    val snapshot = SavedMusicQueue(queue.items.map { it.originalUri }, queue.currentIndex, order = queue.shuffleOrder)
    runCatching { files.saveQueue(snapshot) }.onFailure { Log.w(TAG, "Could not save the queue", it) }
    saved.value = snapshot
    savePosition()
  }

  private fun savePosition() {
    val queue = PlaybackSession.queue.value
    val item = queue.currentItem ?: return
    val known = saved.value ?: return
    if (known.paths.getOrNull(queue.currentIndex) != item.originalUri) return
    val seconds = PlaybackSession.getPropertyDouble("time-pos")?.takeIf { it.isFinite() && it >= 0 }?.toInt() ?: 0
    runCatching { files.savePosition(queue.currentIndex, item.originalUri, seconds) }
      .onFailure { Log.w(TAG, "Could not save the position in the queue", it) }
    saved.value = known.copy(index = queue.currentIndex, seconds = seconds)
  }

  /** Skipping through songs is not listening to them. */
  private suspend fun recordWhenHeard(item: PlaybackItem) {
    var seconds = 0
    while (seconds < HEARD_SECONDS) {
      delay(1_000)
      if (!PlaybackSession.state.value.paused) seconds++
    }
    val song = store.library.value?.songAt(item.originalUri) ?: return
    RecentlyPlayedOps.addRecentlyPlayed(
      filePath = song.path,
      fileName = song.fileName,
      videoTitle = song.title,
      duration = song.durationMs,
      fileSize = song.size,
      launchSource = SOURCE_LIBRARY,
      artworkUrl = song.artworkUri,
    )
  }

  /** Plays [items] from one of them on. */
  fun play(
    context: Context,
    items: List<PlaybackItem>,
    index: Int = 0,
    source: String = SOURCE_LIBRARY,
  ) = launch(context, items, index, source)

  fun shuffle(
    context: Context,
    items: List<PlaybackItem>,
  ) = play(context, items.shuffled(), source = "music_shuffle")

  /** Goes on where music stopped, in the same order. */
  fun resume(
    context: Context,
    queue: RestoredQueue,
  ) {
    // The player applies this setting to every queue it opens.
    playerPreferences.shuffleEnabled.set(queue.order.isNotEmpty())
    launch(context, queue.songs.map { it.toPlaybackItem() }, queue.index, SOURCE_LIBRARY, queue.seconds, queue.order)
  }

  fun forgetLeftOff() {
    saved.value = null
    scope.launch { files.delete() }
  }

  /** Returns false when nothing was playing, so that the songs start at once. */
  fun playNext(
    context: Context,
    items: List<PlaybackItem>,
  ): Boolean = add(context, items, PlaybackSession::insertQueueItemsNext)

  fun addToQueue(
    context: Context,
    items: List<PlaybackItem>,
  ): Boolean = add(context, items, PlaybackSession::appendQueueItems)

  private fun add(
    context: Context,
    items: List<PlaybackItem>,
    insert: (List<PlaybackItem>) -> Boolean,
  ): Boolean {
    if (items.isEmpty()) return true
    if (PlaybackSession.state.value.isMusic && insert(items)) return true
    play(context, items)
    return false
  }

  /** Deleted songs would only stop the queue. */
  fun removeFromQueue(songs: List<MusicSong>) {
    val paths = songs.mapTo(hashSetOf()) { it.path }
    val entries = PlaybackSession.queue.value.items.filter { it.originalUri in paths }.mapTo(hashSetOf()) { it.queueEntryId }
    if (entries.isNotEmpty()) PlaybackSession.removeQueueEntries(entries)
  }

  private fun launch(
    context: Context,
    items: List<PlaybackItem>,
    index: Int,
    source: String,
    startSeconds: Int = 0,
    shuffleOrder: List<Int> = emptyList(),
  ) {
    val item = items.getOrNull(index) ?: return
    if (startSeconds == 0 && shuffleOrder.isEmpty() && MediaUtils.shouldPlayInMiniPlayerOnly(isAudio = true)) {
      MediaUtils.playInMiniPlayer(context, items, index)
      return
    }
    val token = PreparedPlaybackLaunchStore.stage(items, index, isExplicitQueue = true, shuffleOrder = shuffleOrder)
    MediaUtils.startPlayer(
      context,
      Intent(Intent.ACTION_VIEW, Uri.parse(item.originalUri)).apply {
        setClass(context, PlayerActivity::class.java)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra("internal_launch", true)
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_QUEUE, true)
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_TOKEN, token)
        putExtra("playlist_index", index)
        putExtra("launch_source", source)
        putExtra("media_library_audio", true)
        putExtra("is_audio", true)
        putExtra("title", item.title)
        if (startSeconds > 0) putExtra("position", startSeconds * 1_000)
      },
    )
  }

  private companion object {
    const val TAG = "FrameMusic"
    const val SOURCE_LIBRARY = "music_library"
    const val QUEUE_PAUSE_MS = 1_000L
    const val POSITION_INTERVAL_MS = 10_000L
    const val HEARD_SECONDS = 10
  }
}

private val PlaybackSessionState.isMusic: Boolean
  get() =
    (phase == PlaybackPhase.LOADING || phase == PlaybackPhase.READY || phase == PlaybackPhase.BACKGROUND) &&
      currentItem?.isDefinitelyAudioOnly() == true

/** Songs of chosen folders. Web audio may need an account, so it is not kept. */
private val PlaybackQueueState.isFromLibrary: Boolean
  get() = hasItems && items.all { it.originalUri.startsWith("content://") && it.networkSource == null && it.isDefinitelyAudioOnly() }

internal fun MusicSong.toPlaybackItem(): PlaybackItem =
  PlaybackItem.fromUri(
    uri = path,
    title = title,
    artist = artist,
    mimeType = "audio/*",
    artworkUri = artworkUri,
    durationSeconds = (durationMs / 1000L).toInt().takeIf { it > 0 },
  )
