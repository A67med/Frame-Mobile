/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.player.MediaPlayerPillWidget
import app.gyrolet.mpvrx.ui.player.MediaPlayerWidget
import app.gyrolet.mpvrx.utils.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** The widgets of Frame, in the order they are presented. */
internal enum class FrameWidget(
  val provider: FrameWidgetProvider,
  val title: Int,
  val purpose: Int,
  /** The size it is placed with first, then others it was made for, in cells of the home screen. */
  val cells: List<Pair<Int, Int>>,
) {
  CONTINUE_WATCHING(
    ContinueWatchingWidget(),
    R.string.frame_widget_continue_watching_name,
    R.string.frame_widget_continue_watching_desc,
    listOf(4 to 1, 4 to 2, 2 to 2),
  ),
  COLLECTION(
    ContinueWatchingCollectionWidget(),
    R.string.frame_widget_collection_name,
    R.string.frame_widget_collection_desc,
    listOf(4 to 2, 4 to 3, 2 to 3),
  ),
  NEXT_EPISODE(
    NextEpisodeWidget(),
    R.string.frame_widget_next_episode_name,
    R.string.frame_widget_next_episode_desc,
    listOf(2 to 2, 4 to 2),
  ),
  SURPRISE_ME(
    SurpriseMeWidget(),
    R.string.frame_widget_surprise_me_name,
    R.string.frame_widget_surprise_me_desc,
    listOf(2 to 2, 4 to 2),
  ),
  MUSIC(
    MediaPlayerWidget(),
    R.string.media_widget_name,
    R.string.media_widget_description,
    listOf(4 to 2, 2 to 2, 3 to 3),
  ),
  MUSIC_BAR(
    MediaPlayerPillWidget(),
    R.string.media_widget_pill_name,
    R.string.media_widget_pill_description,
    listOf(4 to 1),
  ),
  ;

  val isMusic: Boolean get() = this == MUSIC || this == MUSIC_BAR

  fun component(context: Context) = ComponentName(context, provider.javaClass)
}

/** Asks the widgets on the home screen to show what is true now. */
object FrameWidgets {
  internal const val ACTION_REFRESH = "com.a67med.frame.widget.ACTION_REFRESH"

  fun refreshVideo(context: Context) = refresh(context) { !it.isMusic }

  fun refreshMusic(context: Context) = refresh(context) { it.isMusic }

  fun refreshAll(context: Context) = refresh(context) { true }

  private fun refresh(
    context: Context,
    isMeant: (FrameWidget) -> Boolean,
  ) {
    // Null on devices without widgets.
    val manager = AppWidgetManager.getInstance(context) ?: return
    for (widget in FrameWidget.entries.filter(isMeant)) {
      val component = widget.component(context)
      if (manager.getAppWidgetIds(component).isEmpty()) continue
      context.sendBroadcast(Intent(ACTION_REFRESH).setComponent(component).addFlags(Intent.FLAG_RECEIVER_FOREGROUND))
    }
  }
}

/** A widget whose content is loaded, ready to be drawn at any size. */
internal class WidgetFace(
  /** False while there is only a message to show. */
  val hasContent: Boolean = true,
  private val draw: (WidgetSize) -> RemoteViews,
) {
  fun views(size: WidgetSize): RemoteViews = draw(size)
}

/**
 * What all widgets of Frame have in common: they load in the background, are drawn for every size the
 * launcher may show, and are drawn again when a picture arrives later than the text.
 */
abstract class FrameWidgetProvider : AppWidgetProvider() {
  /** A later face replaces the one before it. [sizes] are those that will be drawn. */
  internal abstract fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace>

  /** Buttons that belong to the widget itself. What they change must be stored before this returns. */
  protected open fun onButton(
    context: Context,
    action: String,
  ): Boolean = false

  override fun onReceive(
    context: Context,
    intent: Intent,
  ) {
    val action = intent.action ?: return
    if (action == FrameWidgets.ACTION_REFRESH || onButton(context, action)) draw(context) else super.onReceive(context, intent)
  }

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) = draw(context)

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) = draw(context)

  private fun draw(context: Context) {
    val app = context.applicationContext
    val broadcast: BroadcastReceiver.PendingResult? = goAsync()
    val drawing =
      scope.launch(start = CoroutineStart.LAZY) {
        try {
          withTimeoutOrNull(TIME_LIMIT_MS) { show(app) }
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (error: Exception) {
          Log.w(TAG, "Could not load ${this@FrameWidgetProvider.javaClass.simpleName}", error)
        }
      }
    // Android stops an app that does not answer a broadcast, so this happens however the work ends.
    drawing.invokeOnCompletion { broadcast?.finish() }
    running.put(javaClass, drawing)?.cancel()
    drawing.start()
  }

  private suspend fun show(context: Context) {
    val manager = AppWidgetManager.getInstance(context) ?: return
    val placed =
      manager
        .getAppWidgetIds(ComponentName(context, javaClass))
        .associateWith { PlacedSizes.of(context, manager.getAppWidgetOptions(it), manager.getAppWidgetInfo(it)) }
    if (placed.isEmpty()) return
    faces(context, placed.values.flatMap { it.all }.distinct()).collect { face ->
      placed.forEach { (id, sizes) ->
        try {
          manager.updateAppWidget(id, sizes.draw(face))
        } catch (error: RuntimeException) {
          // For example more pictures than the launcher of this phone accepts.
          Log.w(TAG, "Could not draw ${javaClass.simpleName}", error)
        }
      }
    }
  }

  private companion object {
    const val TAG = "FrameWidgets"

    /** Android waits ten seconds. */
    const val TIME_LIMIT_MS = 8_000L
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val running = ConcurrentHashMap<Class<*>, Job>()
  }
}

/** The sizes a widget has on its home screen. The launcher picks the one that fits when the screen turns. */
private class PlacedSizes(
  private val portrait: WidgetSize,
  private val landscape: WidgetSize,
  private val exact: Map<SizeF, WidgetSize>,
) {
  val all: List<WidgetSize> get() = if (exact.isEmpty()) listOf(portrait, landscape).distinct() else exact.values.toList()

  fun draw(face: WidgetFace): RemoteViews =
    when {
      exact.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> RemoteViews(exact.mapValues { (_, size) -> face.views(size) })
      portrait == landscape -> face.views(portrait)
      else -> RemoteViews(face.views(landscape), face.views(portrait))
    }

  companion object {
    /** As many as Android accepts for one widget. */
    private const val MAX_SIZES = 16

    fun of(
      context: Context,
      options: Bundle,
      info: AppWidgetProviderInfo?,
    ): PlacedSizes {
      val density = context.resources.displayMetrics.density

      fun option(
        key: String,
        smallest: Int?,
      ): Int? = options.getInt(key).takeIf { it > 0 } ?: smallest?.takeIf { it > 0 }?.let { (it / density).roundToInt() }
      val width = option(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, info?.minWidth) ?: 250
      val height = option(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, info?.minHeight) ?: 72
      return PlacedSizes(
        portrait = WidgetSize(width, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).coerceAtLeast(height)),
        landscape = WidgetSize(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).coerceAtLeast(width), height),
        exact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) exactSizes(options) else emptyMap(),
      )
    }

    private fun exactSizes(options: Bundle): Map<SizeF, WidgetSize> {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyMap()
      @Suppress("DEPRECATION")
      return options
        .getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        .orEmpty()
        .filter { it.width > 0 && it.height > 0 }
        .distinct()
        .take(MAX_SIZES)
        .associateWith { WidgetSize(it.width.roundToInt(), it.height.roundToInt()) }
    }
  }
}

/**
 * Waits a moment for pictures, because those in the cache are there almost at once and the widget is
 * then drawn only one time. Text does not wait any longer for pictures that have to be downloaded.
 */
internal fun <P : Any> withPictures(
  load: suspend () -> P,
  face: (P?) -> WidgetFace,
): Flow<WidgetFace> =
  flow {
    coroutineScope {
      val pictures = async { load() }
      if (withTimeoutOrNull(PICTURE_PAUSE_MS) { pictures.join() } == null) emit(face(null))
      emit(face(pictures.await()))
    }
  }

private const val PICTURE_PAUSE_MS = 400L
