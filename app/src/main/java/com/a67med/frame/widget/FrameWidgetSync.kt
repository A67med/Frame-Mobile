/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.content.ComponentCallbacks
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import app.gyrolet.mpvrx.App
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.preference.Preference
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.isDefinitelyAudioOnly
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.FrameDatabase
import com.a67med.frame.music.MusicCovers
import com.a67med.frame.music.MusicPlayback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the widgets true. It watches what they show, so that no other part of the app has to remember
 * that there are widgets.
 */
class FrameWidgetSync(
  private val context: Context,
  private val database: FrameDatabase,
  private val frame: FramePreferences,
  private val appearance: AppearancePreferences,
  private val audio: AudioPreferences,
  private val playlists: PlaylistRepository,
  private val covers: MusicCovers,
  private val playback: MusicPlayback,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  /** Called once when the app starts. */
  fun start() {
    // What was drawn by an earlier process may be out of date, for example music that seems to play.
    val opened = App.foregroundState.filter { it }.take(1)
    val looks = merge(appearance.appTheme.edits(), configurationChanges())
    keepUpToDate(
      merge(
        opened,
        looks,
        database.invalidationTracker.createFlow("frame_library_media", "frame_series", "frame_watch_progress", emitInitialState = false),
        frame.continueDismissed.edits(),
        frame.offlineModeOnly.edits(),
      ),
      restMs = 5_000,
      refresh = FrameWidgets::refreshVideo,
    )
    // The playback service reports everything about playback itself.
    keepUpToDate(
      merge(
        opened,
        looks,
        audio.musicWidgetShowArtwork.edits(),
        audio.musicCoverArtArchive.edits(),
        covers.revision.drop(1),
        playback.lastPath.drop(1),
        favorite(),
      ),
      restMs = 500,
      refresh = FrameWidgets::refreshMusic,
    )
  }

  /**
   * A scan or a video writes again and again, so changes are gathered for a moment. Who leaves the app
   * looks at the home screen next, and then it happens at once.
   */
  private fun keepUpToDate(
    changes: Flow<Any?>,
    restMs: Long,
    refresh: (Context) -> Unit,
  ) {
    scope.launch {
      changes.conflate().collect {
        waitOrLeave(GATHER_MS)
        // Nobody sees the home screen behind a video.
        PlaybackSession.state.first { it.paused || !it.surfaceAttached || it.currentItem == null }
        refresh(context)
        waitOrLeave(restMs)
      }
    }
  }

  private suspend fun waitOrLeave(timeMs: Long) {
    withTimeoutOrNull(timeMs) { App.foregroundState.drop(1).first { !it } }
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  private fun favorite(): Flow<Boolean> =
    PlaybackSession.state
      .map { it.currentItem }
      .distinctUntilChanged { old, new -> old?.originalUri == new?.originalUri }
      .flatMapLatest { item -> if (item == null) emptyFlow() else playlists.observeIsFavorite(item.originalUri, item.isDefinitelyAudioOnly()) }
      .distinctUntilChanged()

  /** The system colors, the size of text and the language can change without the app being asked. */
  private fun configurationChanges(): Flow<Unit> =
    callbackFlow {
      var before = Configuration(context.resources.configuration)
      val callbacks =
        object : ComponentCallbacks {
          override fun onConfigurationChanged(newConfig: Configuration) {
            if (before.diff(newConfig) and LOOK_CHANGES != 0) trySend(Unit)
            before = Configuration(newConfig)
          }

          @Deprecated("Deprecated in Java")
          override fun onLowMemory() = Unit
        }
      context.registerComponentCallbacks(callbacks)
      awaitClose { context.unregisterComponentCallbacks(callbacks) }
    }

  private fun <T> Preference<T>.edits(): Flow<T> = changes().distinctUntilChanged().drop(1)

  private companion object {
    const val GATHER_MS = 1_200L

    /** The last one is how Android reports new system colors. */
    const val LOOK_CHANGES =
      ActivityInfo.CONFIG_LOCALE or ActivityInfo.CONFIG_FONT_SCALE or ActivityInfo.CONFIG_DENSITY or ActivityInfo.CONFIG_UI_MODE or (1 shl 31)
  }
}
