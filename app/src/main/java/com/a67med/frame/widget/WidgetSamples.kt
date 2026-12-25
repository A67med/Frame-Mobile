/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.toBitmap
import app.gyrolet.mpvrx.R

/** Shows a widget with made-up titles, for those who have nothing to continue or to play yet. */
internal fun sampleFace(
  context: Context,
  widget: FrameWidget,
): WidgetFace =
  when (widget) {
    FrameWidget.CONTINUE_WATCHING -> titleFace(context, FILM, context.scene(R.drawable.frame_widget_preview_art_1))
    FrameWidget.NEXT_EPISODE -> titleFace(context, EPISODE, context.scene(R.drawable.frame_widget_preview_art_2))
    FrameWidget.SURPRISE_ME -> titleFace(context, NEW_FILM, context.scene(R.drawable.frame_widget_preview_art_3), SurpriseMeWidget.shuffleIntent(context))
    FrameWidget.COLLECTION -> {
      val scenes = listOf(R.drawable.frame_widget_preview_art_1, R.drawable.frame_widget_preview_art_2, R.drawable.frame_widget_preview_art_3).map(context::scene)
      shelfFace(context, listOf(FILM, EPISODE, NEW_FILM.copy(state = "1h 5m left", fraction = 0.4f)), ShelfPictures(posters = scenes, scenes = scenes))
    }
    FrameWidget.MUSIC, FrameWidget.MUSIC_BAR ->
      sampleMusicFace(context, isBar = widget == FrameWidget.MUSIC_BAR, cover = context.scene(R.drawable.frame_widget_preview_music_art, width = 384, height = 384))
  }

private fun Context.scene(
  id: Int,
  width: Int = 640,
  height: Int = 360,
): Bitmap = checkNotNull(AppCompatResources.getDrawable(this, id)).toBitmap(width, height)

private fun sample(
  title: String,
  code: String,
  facts: String,
  state: String?,
  fraction: Float,
  isEpisode: Boolean = false,
) = WidgetTitle(
  mediaKey = null,
  mediaId = null,
  uri = "sample:$title",
  title = title,
  isEpisode = isEpisode,
  code = code,
  facts = facts,
  state = state,
  fraction = fraction,
  positionMs = 0L,
  backdropUrl = null,
  posterUrl = null,
)

private val FILM = sample("Across the Dunes", "2023", "2023 · 2h 6m", "48 min left", 0.62f)
private val EPISODE = sample("Harbor Lights", "S2 E4", "S2 E4 · Low tide", "23 min left", 0.48f, isEpisode = true)
private val NEW_FILM = sample("The Northern Line", "2024", "2024 · 1h 52m", null, 0f)
