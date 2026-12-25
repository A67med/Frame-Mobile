/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import app.gyrolet.mpvrx.R
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.ui.FrameDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.koin.java.KoinJavaComponent.get

/**
 * The movie or episode that was watched last. One row high it is a bar, and taller a card.
 *
 * Launchers remember the names of these four classes, so they cannot be renamed or moved.
 */
class ContinueWatchingWidget : FrameWidgetProvider() {
  override fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace> =
    faceOf(context, emptyMessage = WidgetMessage.NOTHING_TO_CONTINUE) {
      continueTitles(library, dismissed, limit = 1, canRead = canRead).firstOrNull()
    }
}

/** The titles at the start of Continue Watching, as posters or as lines. */
class ContinueWatchingCollectionWidget : FrameWidgetProvider() {
  override fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace> =
    flow {
      val (titles, isEmpty) = readLibrary(context) { continueTitles(library, dismissed, WidgetSizing.MAX_TITLES, canRead = canRead) to library.media.isEmpty() }
      val pictures = WidgetPictures(context)
      when (titles.size) {
        0 -> emit(messageFace(context, WidgetMessage.NOTHING_TO_CONTINUE, isEmpty, R.layout.frame_widget_shelf))
        // One title looks better as a picture than as a list of one.
        1 -> emitAll(titleFaces(context, titles.first()))
        else -> emitAll(withPictures({ ShelfPictures.load(pictures, titles, sizes) }) { shelfFace(context, titles, it) })
      }
    }
}

/** The show that was watched last. */
class NextEpisodeWidget : FrameWidgetProvider() {
  override fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace> =
    faceOf(context, emptyMessage = WidgetMessage.NO_NEXT_EPISODE) { nextEpisodeTitle(library, dismissed, canRead = canRead) }
}

/** A movie nobody has started. It stays the same until it was started, or another is asked for. */
class SurpriseMeWidget : FrameWidgetProvider() {
  override fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace> =
    faceOf(context, emptyMessage = WidgetMessage.NO_NEW_MOVIE, onShuffle = shuffleIntent(context)) {
      val saved = saved(context)
      val movie = surpriseMovie(library, keepId = saved.id(KEPT), skipId = saved.id(SKIPPED), canRead = canRead)
      saved.edit { putLong(KEPT, movie?.id ?: -1L) }
      movie?.toWidgetTitle()
    }

  override fun onButton(
    context: Context,
    action: String,
  ): Boolean {
    if (action != ACTION_SHUFFLE) return false
    val saved = saved(context)
    saved.edit {
      putLong(SKIPPED, saved.id(KEPT) ?: -1L)
      remove(KEPT)
    }
    return true
  }

  private fun saved(context: Context): SharedPreferences = context.getSharedPreferences("frame_widget_surprise_me", Context.MODE_PRIVATE)

  private fun SharedPreferences.id(key: String): Long? = getLong(key, -1L).takeIf { it > 0 }

  internal companion object {
    private const val ACTION_SHUFFLE = "com.a67med.frame.widget.ACTION_SHUFFLE_SURPRISE"
    private const val KEPT = "last_movie_id"
    private const val SKIPPED = "skipped_movie_id"

    fun shuffleIntent(context: Context): PendingIntent =
      PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, SurpriseMeWidget::class.java).setAction(ACTION_SHUFFLE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
  }
}

private enum class WidgetMessage(
  val title: Int,
  val text: Int,
) {
  EMPTY_LIBRARY(R.string.frame_widget_empty_library, R.string.frame_widget_empty_library_text),
  NOTHING_TO_CONTINUE(R.string.frame_widget_empty_continue, R.string.frame_widget_empty_continue_text),
  NO_NEXT_EPISODE(R.string.frame_widget_empty_next_episode, R.string.frame_widget_empty_next_episode_text),
  NO_NEW_MOVIE(R.string.frame_widget_empty_surprise, R.string.frame_widget_empty_surprise_text),
}

/** What the titles are chosen from. */
private class WidgetSource(
  val library: LibrarySnapshot,
  val dismissed: Set<String>,
  val canRead: (String) -> Boolean,
)

private suspend fun <T> readLibrary(
  context: Context,
  choose: WidgetSource.() -> T,
): T =
  withContext(Dispatchers.IO) {
    val manager = get<SmartLibraryManager>(SmartLibraryManager::class.java)
    WidgetSource(
      library = get<FrameLibraryStore>(FrameLibraryStore::class.java).current(),
      dismissed = get<FramePreferences>(FramePreferences::class.java).continueDismissed.get(),
      canRead = manager::canRead,
    ).choose()
  }

private fun faceOf(
  context: Context,
  emptyMessage: WidgetMessage,
  onShuffle: PendingIntent? = null,
  choose: WidgetSource.() -> WidgetTitle?,
): Flow<WidgetFace> =
  flow {
    val (title, isEmpty) = readLibrary(context) { choose() to library.media.isEmpty() }
    if (title == null) emit(messageFace(context, emptyMessage, isEmpty)) else emitAll(titleFaces(context, title, onShuffle))
  }

private fun messageFace(
  context: Context,
  message: WidgetMessage,
  isLibraryEmpty: Boolean,
  layout: Int? = null,
): WidgetFace {
  val shown = if (isLibraryEmpty) WidgetMessage.EMPTY_LIBRARY else message
  val painter = WidgetPainter(context)
  return WidgetFace(hasContent = false) { size ->
    painter.message(
      layout = layout ?: if (WidgetSizing.isBar(size)) R.layout.frame_widget_bar else R.layout.frame_widget_card,
      title = shown.title,
      text = shown.text,
      size = size,
      opens = if (isLibraryEmpty) FrameDestination.LIBRARY else FrameDestination.HOME,
    )
  }
}

private fun titleFaces(
  context: Context,
  title: WidgetTitle,
  onShuffle: PendingIntent? = null,
): Flow<WidgetFace> {
  val pictures = WidgetPictures(context)
  return withPictures({ listOf(pictures.wide(title)) }) { titleFace(context, title, it?.first(), onShuffle) }
}

internal fun titleFace(
  context: Context,
  title: WidgetTitle,
  art: Bitmap?,
  onShuffle: PendingIntent? = null,
): WidgetFace {
  val painter = WidgetPainter(context)
  return WidgetFace { size ->
    // A bar has no room for the button that picks another movie.
    if (onShuffle == null && WidgetSizing.isBar(size) && size.width > size.height * 2) {
      painter.bar(title, art, size)
    } else {
      painter.card(title, art, size, onShuffle)
    }
  }
}

private fun WidgetPainter.card(
  title: WidgetTitle,
  art: Bitmap?,
  size: WidgetSize,
  onShuffle: PendingIntent?,
): RemoteViews =
  views(R.layout.frame_widget_card).apply {
    val showsLabel = title.state != null && WidgetSizing.showsLabel(size, fontScale)
    picture(art, size)
    write(R.id.widget_label, title.state.takeIf { showsLabel }, ON_PICTURE_TITLE)
    write(R.id.widget_title, title.title, ON_PICTURE_TITLE)
    setInt(R.id.widget_title, "setMaxLines", WidgetSizing.titleLines(size, fontScale))
    write(
      R.id.widget_facts,
      (if (showsLabel || title.state == null) title.facts else title.line).let { if (WidgetSizing.showsRating(size.width, fontScale)) it else it.substringBefore(" · ★") },
      ON_PICTURE_TEXT,
    )
    progress(title.fraction, size.width - 28)
    show(R.id.widget_play, WidgetSizing.showsPlayLabel(size.width))
    play(context.getString(if (title.fraction > 0) R.string.frame_widget_resume else R.string.ui_play))
    show(R.id.widget_shuffle, onShuffle != null)
    if (onShuffle != null) setOnClickPendingIntent(R.id.widget_shuffle, onShuffle)
    plays(context, R.id.widget_root, title)
  }

private fun WidgetPainter.bar(
  title: WidgetTitle,
  art: Bitmap?,
  size: WidgetSize,
): RemoteViews =
  bar(R.layout.frame_widget_bar, size.height).apply {
    show(R.id.widget_picture, WidgetSizing.barShowsPicture(size.width))
    show(R.id.widget_play, WidgetSizing.barShowsPlay(size.width))
    tint(R.id.widget_tile, palette.tile)
    picture(art, WidgetSize(92, 52), R.dimen.frame_widget_inner_radius)
    write(R.id.widget_title, title.title, palette.title)
    write(R.id.widget_facts, title.line.takeIf { WidgetSizing.barShowsFacts(size.height, fontScale) }, palette.text)
    val beside = (if (WidgetSizing.barShowsPicture(size.width)) 92 else 0) + if (WidgetSizing.barShowsPlay(size.width)) 40 else 0
    val fraction = if (WidgetSizing.barShowsProgress(size.height, fontScale)) title.fraction else 0f
    progress(fraction, size.width - 48 - beside, track = palette.track)
    play()
    plays(context, R.id.widget_root, title)
  }

/** The pictures of the shelf: posters, and scenes for places that are wider than high. */
internal class ShelfPictures(
  val posters: List<Bitmap?>,
  val scenes: List<Bitmap?>,
) {
  companion object {
    suspend fun load(
      pictures: WidgetPictures,
      titles: List<WidgetTitle>,
      sizes: List<WidgetSize>,
    ): ShelfPictures =
      coroutineScope {
        val areWide = sizes.filter { WidgetSizing.lineCount(it) == 0 }.map { size -> WidgetSizing.posterSlots(size, titles.size).first().isWide }
        val posters = if (areWide.all { it } && sizes.none { WidgetSizing.lineCount(it) > 0 }) emptyList() else titles.map { async { pictures.poster(it) } }
        val scenes = if (areWide.any { it }) titles.map { async { pictures.wide(it) } } else emptyList()
        ShelfPictures(posters.awaitAll(), scenes.awaitAll())
      }
  }
}

private val WidgetSize.isWide: Boolean get() = width > height

internal fun shelfFace(
  context: Context,
  titles: List<WidgetTitle>,
  pictures: ShelfPictures?,
): WidgetFace {
  val painter = WidgetPainter(context)
  return WidgetFace { size ->
    painter.views(R.layout.frame_widget_shelf).apply {
      val lines = WidgetSizing.lineCount(size)
      show(R.id.widget_header, WidgetSizing.shelfShowsHeader(size.height))
      setTextColor(R.id.widget_header, painter.palette.title)
      show(R.id.widget_posters, lines == 0)
      show(R.id.widget_rows, lines > 0)
      onTap(context, R.id.widget_root, FrameWidgetLaunchActivity.open(context, FrameDestination.HOME))
      if (lines > 0) {
        removeAllViews(R.id.widget_rows)
        // Empty lines keep the others where they would be with more titles.
        repeat(lines) { place ->
          val title = titles.getOrNull(place)
          addView(R.id.widget_rows, if (title != null) painter.line(title, pictures?.posters?.getOrNull(place), size) else painter.emptyLine())
        }
      } else {
        removeAllViews(R.id.widget_posters)
        WidgetSizing.posterSlots(size, titles.size).forEachIndexed { place, slot ->
          val art = (if (slot.isWide) pictures?.scenes else pictures?.posters)?.getOrNull(place)
          addView(R.id.widget_posters, painter.poster(titles[place], art, slot))
        }
      }
    }
  }
}

private fun WidgetPainter.poster(
  title: WidgetTitle,
  art: Bitmap?,
  slot: WidgetSize,
): RemoteViews =
  RemoteViews(context.packageName, R.layout.frame_widget_shelf_poster).apply {
    tint(R.id.widget_tile, palette.tile)
    picture(art, slot, R.dimen.frame_widget_inner_radius)
    // A poster has the name of the title on it already.
    val needsName = slot.isWide || art == null
    write(R.id.widget_title, title.title.takeIf { needsName }, ON_PICTURE_TITLE)
    setInt(R.id.widget_title, "setMaxLines", if (slot.height < 110) 1 else 3)
    // “1h 28m left” is too long for a narrow poster. The bar below says what the time means.
    write(R.id.widget_facts, if (slot.width < 100) title.caption.removeSuffix(" left") else title.caption, ON_PICTURE_TITLE)
    progress(title.fraction, slot.width - 16, height = 3)
    plays(context, R.id.widget_item, title)
  }

private fun WidgetPainter.line(
  title: WidgetTitle,
  art: Bitmap?,
  size: WidgetSize,
): RemoteViews =
  RemoteViews(context.packageName, R.layout.frame_widget_shelf_line).apply {
    tint(R.id.widget_tile, palette.tile)
    picture(art, WidgetSize(38, 54), R.dimen.frame_widget_inner_radius)
    write(R.id.widget_title, title.title, palette.title)
    write(R.id.widget_facts, title.line, palette.text)
    progress(title.fraction, size.width - 78, height = 3, track = palette.track)
    plays(context, R.id.widget_item, title)
  }

private fun WidgetPainter.emptyLine(): RemoteViews =
  RemoteViews(context.packageName, R.layout.frame_widget_shelf_line).apply {
    setViewVisibility(R.id.widget_item, View.INVISIBLE)
  }

private fun RemoteViews.plays(
  context: Context,
  id: Int,
  title: WidgetTitle,
) {
  val action = context.getString(if (title.fraction > 0) R.string.frame_widget_resume else R.string.ui_play)
  setContentDescription(id, listOfNotNull("$action ${title.title}", title.facts.ifBlank { null }, title.state).joinToString(", "))
  onTap(context, id, FrameWidgetLaunchActivity.play(context, title))
}
