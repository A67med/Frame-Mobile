/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository
import app.gyrolet.mpvrx.domain.thumbnail.getArtwork
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.ui.player.MediaPlaybackService
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackPhase
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.ui.player.isDefinitelyAudioOnly
import com.a67med.frame.music.CoverArtArchiveRepository
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicCovers
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.softened
import com.a67med.frame.ui.FrameDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.koin.java.KoinJavaComponent.get

/** What the music widgets show. */
private class MusicOnWidget(
  val title: String,
  val artist: String?,
  /** False for the song that was left when music stopped. */
  val isLoaded: Boolean,
  val isPlaying: Boolean = false,
  val hasPrevious: Boolean = false,
  val hasNext: Boolean = false,
  val isShuffled: Boolean = false,
  val isFavorite: Boolean = false,
  val opens: Intent,
  val loadCover: suspend () -> Bitmap?,
)

private class WidgetCover(
  val cover: Bitmap?,
  val soft: Bitmap?,
)

/** The two music widgets show the same things, one of them always as a bar. */
internal fun musicFaces(
  context: Context,
  isBar: Boolean,
): Flow<WidgetFace> =
  flow {
    val music = playing(context) ?: leftOff(context)
    if (music == null) {
      emit(emptyMusicFace(context, isBar))
      return@flow
    }
    val showsCover = get<AudioPreferences>(AudioPreferences::class.java).musicWidgetShowArtwork.get()
    if (!showsCover) {
      emit(musicFace(context, isBar, music, null))
      return@flow
    }
    emitAll(
      withPictures(
        load = {
          val cover = music.loadCover()?.toSquare(COVER_PX)
          WidgetCover(cover, cover?.let(::softened))
        },
        face = { musicFace(context, isBar, music, it) },
      ),
    )
  }

internal fun emptyMusicFace(
  context: Context,
  isBar: Boolean,
): WidgetFace = musicFace(context, isBar, null, null)

private suspend fun playing(context: Context): MusicOnWidget? {
  val state = PlaybackSession.state.value
  val item = state.currentItem ?: return null
  if (state.phase != PlaybackPhase.LOADING && state.phase != PlaybackPhase.READY && state.phase != PlaybackPhase.BACKGROUND) return null
  val queue = PlaybackSession.queue.value
  val isAudio = item.isDefinitelyAudioOnly()
  // The library knows the details that were found online too, the player only those inside the file.
  val song = if (isAudio) get<MusicLibraryStore>(MusicLibraryStore::class.java).library.value?.songAt(item.originalUri) else null
  val title =
    song?.title
      ?: PlaybackSession.getPropertyString("media-title")?.takeIf(String::isNotBlank)
      ?: item.title?.takeIf(String::isNotBlank)
      ?: context.getString(if (isAudio) R.string.media_widget_audio else R.string.media_widget_video)
  val artist =
    (song?.artist ?: PlaybackSession.getPropertyString("metadata/by-key/artist") ?: item.artist)?.takeIf(String::isNotBlank)
  return MusicOnWidget(
    title = title,
    artist = artist,
    isLoaded = true,
    isPlaying = !state.paused,
    hasPrevious = PlaybackQueueReducer.peekPrevious(queue) != null,
    hasNext = PlaybackQueueReducer.peekNext(queue) != null,
    isShuffled = queue.shuffleEnabled,
    isFavorite =
      withContext(Dispatchers.IO) {
        get<PlaylistRepository>(PlaylistRepository::class.java).isFavorite(item.originalUri.ifBlank { item.playableUri }, isAudio)
      },
    opens = playerIntent(context, item, title, isAudio),
    loadCover = { if (song != null) coverOf(song) else coverOf(item, title, artist, isAudio) },
  )
}

/** Music that can go on. It is known without the player, so the widget is useful before Frame was opened. */
private suspend fun leftOff(context: Context): MusicOnWidget? {
  val song = get<MusicPlayback>(MusicPlayback::class.java).readLeftOff()?.song ?: return null
  return MusicOnWidget(
    title = song.title,
    artist = song.artist.ifBlank { null },
    isLoaded = false,
    opens = FrameWidgetLaunchActivity.resumeMusic(context),
    loadCover = { coverOf(song) },
  )
}

private suspend fun coverOf(song: MusicSong): Bitmap? = get<MusicCovers>(MusicCovers::class.java).load(song, CoverSize.PAGE)

private suspend fun coverOf(
  item: PlaybackItem,
  title: String,
  artist: String?,
  isAudio: Boolean,
): Bitmap? =
  get<ThumbnailRepository>(ThumbnailRepository::class.java).getArtwork(item.originalUri, item.artworkUri, isAudio, COVER_PX)
    ?: if (isAudio && get<AudioPreferences>(AudioPreferences::class.java).musicCoverArtArchive.get()) {
      get<CoverArtArchiveRepository>(CoverArtArchiveRepository::class.java).getOrFetchArtwork(
        title = title,
        artist = artist,
        album = PlaybackSession.getPropertyString("metadata/by-key/album"),
        durationMs = (item.durationSeconds ?: 0).coerceAtLeast(0) * 1_000L,
      )
    } else {
      null
    }

private fun playerIntent(
  context: Context,
  item: PlaybackItem,
  title: String,
  isAudio: Boolean,
): Intent =
  Intent(context, PlayerActivity::class.java)
    .setAction(MediaPlaybackService.ACTION_OPEN_PLAYER)
    .setType(item.mimeType ?: if (isAudio) "audio/*" else "video/*")
    .putExtra("uri", item.originalUri)
    .putExtra("title", title)
    .putExtra("media_identifier", item.stableId)
    .putExtra("launch_source", "widget")
    .putExtra("internal_launch", true)
    .putExtra("is_audio", isAudio)
    .putExtra("media_library_audio", isAudio)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** See [sampleFace]. */
internal fun sampleMusicFace(
  context: Context,
  isBar: Boolean,
  cover: Bitmap,
): WidgetFace {
  val song =
    MusicOnWidget(
      title = "Slow Orbit",
      artist = "The Paper Planets",
      isLoaded = true,
      isPlaying = true,
      hasPrevious = true,
      hasNext = true,
      isFavorite = true,
      opens = FrameWidgetLaunchActivity.open(context, FrameDestination.MUSIC),
      loadCover = { cover },
    )
  return musicFace(context, isBar, song, WidgetCover(cover, softened(cover)))
}

private fun musicFace(
  context: Context,
  isBar: Boolean,
  music: MusicOnWidget?,
  pictures: WidgetCover?,
): WidgetFace {
  val painter = MusicWidgetPainter(context, music, pictures?.cover, pictures?.soft)
  return WidgetFace(hasContent = music != null) { size ->
    when {
      isBar || WidgetSizing.isBar(size) && size.width > size.height * 2 -> painter.bar(size)
      WidgetSizing.coverFills(size) -> painter.card(size)
      else -> painter.wide(size)
    }
  }
}

private class MusicWidgetPainter(
  context: Context,
  private val music: MusicOnWidget?,
  private val cover: Bitmap?,
  /** The colors of the cover, as the ground of the wide widgets. */
  private val soft: Bitmap?,
) : WidgetPainter(context) {
  private val isOnPicture = cover != null
  private val ink = if (isOnPicture) ON_PICTURE_TITLE else palette.title
  private val name = music?.title ?: context.getString(R.string.media_widget_empty)

  fun bar(size: WidgetSize): RemoteViews =
    bar(R.layout.media_player_pill_widget, size.height).apply {
      softGround(WidgetSize(size.width, minOf(size.height, WidgetSizing.BAR_HEIGHT)))
      tint(R.id.widget_tile, palette.tile)
      picture(cover, WidgetSize(52, 52), R.dimen.frame_widget_inner_radius)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && size.height < WidgetSizing.BAR_HEIGHT) {
        val side = (size.height - 12).coerceIn(24, 52).toFloat()
        setViewLayoutHeight(R.id.widget_picture, side, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutWidth(R.id.widget_picture, side, TypedValue.COMPLEX_UNIT_DIP)
      }
      write(R.id.widget_title, listOfNotNull(name, music?.artist).joinToString(" · "), ink)
      // The buttons still say which song they are for: the cover stays, and it opens the player.
      if (music != null && !WidgetSizing.musicBarShowsTitle(size.height, fontScale)) show(R.id.widget_title, false)
      controls()
      val room = WidgetSizing.musicBarButtons(size.width)
      show(R.id.widget_previous, room >= 3)
      show(R.id.widget_favorite, room == 5)
      show(R.id.widget_shuffle, room == 5)
    }

  fun wide(size: WidgetSize): RemoteViews =
    views(R.layout.media_player_widget_wide).apply {
      softGround(size)
      show(R.id.widget_placeholder, cover == null)
      tint(R.id.widget_placeholder, palette.text)
      if (cover != null) {
        val side = (size.height - 68).coerceAtLeast(40)
        setImageViewBitmap(R.id.widget_art, rounded(cover, WidgetSize(side, side), R.dimen.frame_widget_inner_radius))
      } else {
        // Its place stays, so nothing moves when it arrives.
        setImageViewResource(R.id.widget_art, R.drawable.frame_widget_cover_space)
      }
      names()
      setInt(R.id.widget_title, "setMaxLines", if (size.height < 150 * fontScale) 1 else 2)
      controls()
    }

  /** The cover itself is the widget. There is only room for three buttons. */
  fun card(size: WidgetSize): RemoteViews =
    views(R.layout.media_player_widget).apply {
      picture(cover, size)
      show(R.id.widget_scrim, isOnPicture)
      // In a low widget the sign of a missing cover would lie under the text.
      if (size.height < 150) show(R.id.widget_placeholder, false)
      names()
      controls()
    }

  private fun RemoteViews.names() {
    write(R.id.widget_title, name, ink)
    val facts = if (music == null) context.getString(R.string.media_widget_empty_text) else music.artist
    write(R.id.widget_facts, facts, if (isOnPicture) ON_PICTURE_TEXT else palette.text)
  }

  private fun RemoteViews.softGround(size: WidgetSize) {
    show(R.id.widget_soft, soft != null)
    show(R.id.widget_soft_scrim, soft != null)
    if (soft != null) setImageViewBitmap(R.id.widget_soft, rounded(soft, size, R.dimen.frame_widget_corner_radius))
  }

  private fun RemoteViews.controls() {
    // Without music there is nothing to control, and the whole widget opens Music.
    show(R.id.widget_controls, music != null)
    onTap(context, R.id.widget_root, music?.opens ?: FrameWidgetLaunchActivity.open(context, FrameDestination.MUSIC))
    if (music == null) return

    tint(R.id.widget_play_ground, palette.accent)
    setImageViewResource(R.id.widget_play, if (music.isPlaying) R.drawable.media_widget_pause else R.drawable.media_widget_play)
    val playLabel =
      when {
        music.isPlaying -> R.string.ui_pause
        music.isLoaded -> R.string.ui_play
        else -> R.string.frame_widget_resume
      }
    button(R.id.widget_play, MediaPlaybackService.ACTION_NOTIFICATION_PLAY_PAUSE, playLabel, color = palette.onAccent)
    // There is no service to ask yet. The player opens and goes on.
    if (!music.isLoaded) onTap(context, R.id.widget_play, music.opens)
    button(R.id.widget_previous, MediaPlaybackService.ACTION_NOTIFICATION_PREVIOUS, R.string.pref_gesture_media_previous, music.hasPrevious)
    button(R.id.widget_next, MediaPlaybackService.ACTION_NOTIFICATION_NEXT, R.string.pref_gesture_media_next, music.hasNext)

    // The accent of one theme is white, so what is off is also dimmed.
    val off = (ink and 0xFFFFFF) or (0xA6 shl 24)
    setImageViewResource(R.id.widget_favorite, if (music.isFavorite) R.drawable.frame_widget_heart_filled else R.drawable.frame_widget_heart)
    button(
      R.id.widget_favorite,
      MediaPlaybackService.ACTION_NOTIFICATION_FAVORITE,
      if (music.isFavorite) R.string.media_widget_favorite_remove else R.string.notification_add_to_favorites,
      music.isLoaded,
      if (music.isFavorite) palette.accent else off,
    )
    button(
      R.id.widget_shuffle,
      MediaPlaybackService.ACTION_NOTIFICATION_SHUFFLE,
      if (music.isShuffled) R.string.media_widget_shuffle_off else R.string.media_widget_shuffle_on,
      music.isLoaded,
      if (music.isShuffled) palette.accent else off,
    )
  }

  private fun RemoteViews.button(
    id: Int,
    action: String,
    label: Int,
    isEnabled: Boolean = true,
    color: Int = ink,
  ) {
    setContentDescription(id, context.getString(label))
    setBoolean(id, "setEnabled", isEnabled)
    setInt(id, "setImageAlpha", if (isEnabled) 255 else 80)
    tint(id, color)
    val intent = Intent(context, MediaPlaybackService::class.java).setAction(action)
    setOnClickPendingIntent(id, PendingIntent.getForegroundService(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
  }
}

private const val COVER_PX = 640
