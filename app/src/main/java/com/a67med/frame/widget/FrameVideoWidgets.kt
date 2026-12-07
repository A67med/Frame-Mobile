/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Four Cohesive Home-Screen Video Widgets:
 * 1. Continue Watching (4x2)
 * 2. Continue Watching Collection (4x2)
 * 3. Next Episode (2x2)
 * 4. Surprise Me (2x2)
 */

package com.a67med.frame.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.WatchHistoryDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.koin.java.KoinJavaComponent

object FrameVideoWidgetUpdater {
  internal const val ACTION_REFRESH = "com.a67med.frame.widget.ACTION_REFRESH"
  internal const val ACTION_SHUFFLE_SURPRISE = "com.a67med.frame.widget.ACTION_SHUFFLE_SURPRISE"

  private val providers =
    listOf(
      ContinueWatchingWidget::class.java,
      ContinueWatchingCollectionWidget::class.java,
      NextEpisodeWidget::class.java,
      SurpriseMeWidget::class.java,
    )

  /** Event-driven refresh: only broadcasts to widget types currently placed on the home screen. */
  fun requestUpdateAll(context: Context) {
    val appContext = context.applicationContext
    val manager = AppWidgetManager.getInstance(appContext)
    for (provider in providers) {
      val ids = manager.getAppWidgetIds(ComponentName(appContext, provider))
      if (ids.isNotEmpty()) {
        appContext.sendBroadcast(Intent(appContext, provider).setAction(ACTION_REFRESH))
      }
    }
  }
}

abstract class BaseFrameVideoWidgetProvider : AppWidgetProvider() {
  protected open val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    dispatchAsyncRender(context, appWidgetIds, extraShuffle = false)
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) {
    dispatchAsyncRender(context, intArrayOf(appWidgetId), extraShuffle = false)
  }

  override fun onReceive(
    context: Context,
    intent: Intent,
  ) {
    when (intent.action) {
      FrameVideoWidgetUpdater.ACTION_REFRESH -> {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
        if (ids.isNotEmpty()) dispatchAsyncRender(context, ids, extraShuffle = false)
      }
      FrameVideoWidgetUpdater.ACTION_SHUFFLE_SURPRISE -> {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
        if (ids.isNotEmpty()) dispatchAsyncRender(context, ids, extraShuffle = true)
      }
      else -> super.onReceive(context, intent)
    }
  }

  private fun dispatchAsyncRender(
    context: Context,
    ids: IntArray,
    extraShuffle: Boolean,
  ) {
    val pending = goAsync()
    val appContext = context.applicationContext
    widgetScope.launch {
      try {
        withTimeoutOrNull(8_000L) {
          renderWidgets(appContext, AppWidgetManager.getInstance(appContext), ids, extraShuffle)
        }
      } catch (_: Exception) {
        // Never crash launcher widget host.
      } finally {
        pending.finish()
      }
    }
  }

  protected abstract suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
  )

  protected fun canReadUri(
    context: Context,
    uriString: String,
  ): Boolean =
    runCatching {
      context.contentResolver.openAssetFileDescriptor(uriString.toUri(), "r")?.use { true } ?: false
    }.getOrDefault(false)

  protected fun openHomePendingIntent(
    context: Context,
    requestCode: Int,
  ): PendingIntent =
    PendingIntent.getActivity(
      context,
      requestCode,
      Intent(context, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  protected fun playItemPendingIntent(
    context: Context,
    item: WidgetMediaItem,
    requestCode: Int,
  ): PendingIntent =
    PendingIntent.getActivity(
      context,
      requestCode,
      FrameWidgetLaunchActivity.buildIntent(context, item),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * Widget 1 — Continue Watching (4x2)
 * Wide cinematic TMDB landscape backdrop, title, season/episode, remaining time, progress bar, Resume pill.
 */
class ContinueWatchingWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
  ) {
    val libraryDao = KoinJavaComponent.get<LibraryDao>(LibraryDao::class.java)
    val historyDao = KoinJavaComponent.get<WatchHistoryDao>(WatchHistoryDao::class.java)
    val appearancePrefs = KoinJavaComponent.get<AppearancePreferences>(AppearancePreferences::class.java)
    val framePrefs = KoinJavaComponent.get<FramePreferences>(FramePreferences::class.java)
    val httpClient = KoinJavaComponent.get<OkHttpClient>(OkHttpClient::class.java)

    val palette = FrameWidgetRenderer.resolvePalette(context, appearancePrefs)
    val history = withContext(Dispatchers.IO) { historyDao.allHistory() }
    val available = withContext(Dispatchers.IO) { libraryDao.getAvailableMedia() }
    val hiddenUris = withContext(Dispatchers.IO) { libraryDao.getHiddenDocumentUris().toSet() }
    val item =
      FrameVideoWidgetSelector
        .selectContinueWatchingList(history, available, limit = 1, hiddenUris = hiddenUris) { uri -> canReadUri(context, uri) }
        .firstOrNull()

    val artwork =
      if (item != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = item.backdropUrl,
          fallbackUrl = item.posterUrl,
          localUri = item.documentUri,
          targetWidthPx = 640,
          targetHeightPx = 320,
          cornerRadiusPx = 36f,
          scrimTopAlpha = 32,
          scrimBottomAlpha = 232,
        )
      } else {
        null
      }

    for (widgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.frame_widget_continue_watching)
      if (item == null) {
        views.setViewVisibility(R.id.widget_cw_content, View.GONE)
        views.setViewVisibility(R.id.widget_cw_empty, View.VISIBLE)
        views.setTextColor(R.id.widget_cw_empty_title, palette.textPrimary)
        views.setTextColor(R.id.widget_cw_empty_subtitle, palette.textSecondary)
        views.setOnClickPendingIntent(R.id.widget_cw_root, openHomePendingIntent(context, 9100 + widgetId))
      } else {
        views.setViewVisibility(R.id.widget_cw_content, View.VISIBLE)
        views.setViewVisibility(R.id.widget_cw_empty, View.GONE)
        if (artwork != null) views.setImageViewBitmap(R.id.widget_cw_backdrop, artwork)
        views.setTextViewText(R.id.widget_cw_title, item.title)
        views.setTextColor(R.id.widget_cw_title, palette.textPrimary)
        val meta = listOfNotNull(item.subtitle.takeIf(String::isNotBlank), item.remainingText.takeIf(String::isNotBlank)).joinToString(" · ")
        views.setTextViewText(R.id.widget_cw_meta, meta)
        views.setTextColor(R.id.widget_cw_meta, palette.textSecondary)
        views.setProgressBar(R.id.widget_cw_progress, 100, item.progressPercent, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          views.setColorStateList(R.id.widget_cw_progress, "setProgressTintList", ColorStateList.valueOf(palette.accent))
          views.setColorStateList(R.id.widget_cw_progress, "setProgressBackgroundTintList", ColorStateList.valueOf(palette.progressTrack))
          views.setColorStateList(R.id.widget_cw_resume_pill, "setBackgroundTintList", ColorStateList.valueOf(palette.accent))
          views.setColorStateList(R.id.widget_cw_resume_icon, "setImageTintList", ColorStateList.valueOf(palette.onAccent))
        }
        views.setTextColor(R.id.widget_cw_resume_label, palette.onAccent)
        val pi = playItemPendingIntent(context, item, 9200 + widgetId)
        views.setOnClickPendingIntent(R.id.widget_cw_root, pi)
        views.setOnClickPendingIntent(R.id.widget_cw_resume_pill, pi)
      }
      manager.updateAppWidget(widgetId, views)
    }
  }
}

/**
 * Widget 2 — Continue Watching Collection (4x2)
 * Up to 3 recently watched unfinished movies/episodes with portrait posters and independent resume taps.
 */
class ContinueWatchingCollectionWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
  ) {
    val libraryDao = KoinJavaComponent.get<LibraryDao>(LibraryDao::class.java)
    val historyDao = KoinJavaComponent.get<WatchHistoryDao>(WatchHistoryDao::class.java)
    val appearancePrefs = KoinJavaComponent.get<AppearancePreferences>(AppearancePreferences::class.java)
    val framePrefs = KoinJavaComponent.get<FramePreferences>(FramePreferences::class.java)
    val httpClient = KoinJavaComponent.get<OkHttpClient>(OkHttpClient::class.java)

    val palette = FrameWidgetRenderer.resolvePalette(context, appearancePrefs)
    val history = withContext(Dispatchers.IO) { historyDao.allHistory() }
    val available = withContext(Dispatchers.IO) { libraryDao.getAvailableMedia() }
    val hiddenUris = withContext(Dispatchers.IO) { libraryDao.getHiddenDocumentUris().toSet() }
    val items =
      FrameVideoWidgetSelector.selectContinueWatchingList(history, available, limit = 3, hiddenUris = hiddenUris) { uri ->
        canReadUri(context, uri)
      }

    val posters =
      items.map { item ->
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = item.posterUrl,
          fallbackUrl = item.backdropUrl,
          localUri = item.documentUri,
          targetWidthPx = 220,
          targetHeightPx = 310,
          cornerRadiusPx = 22f,
          scrimTopAlpha = 12,
          scrimBottomAlpha = 195,
        )
      }

    val slotContainers = intArrayOf(R.id.widget_col_slot_1, R.id.widget_col_slot_2, R.id.widget_col_slot_3)
    val slotPosters = intArrayOf(R.id.widget_col_poster_1, R.id.widget_col_poster_2, R.id.widget_col_poster_3)
    val slotTitles = intArrayOf(R.id.widget_col_title_1, R.id.widget_col_title_2, R.id.widget_col_title_3)
    val slotProgress = intArrayOf(R.id.widget_col_progress_1, R.id.widget_col_progress_2, R.id.widget_col_progress_3)

    for (widgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.frame_widget_collection)
      views.setTextColor(R.id.widget_col_header, palette.textSecondary)
      views.setOnClickPendingIntent(R.id.widget_col_root, openHomePendingIntent(context, 9300 + widgetId))

      if (items.isEmpty()) {
        views.setViewVisibility(R.id.widget_col_row, View.GONE)
        views.setViewVisibility(R.id.widget_col_empty, View.VISIBLE)
        views.setTextColor(R.id.widget_col_empty_text, palette.textSecondary)
      } else {
        views.setViewVisibility(R.id.widget_col_row, View.VISIBLE)
        views.setViewVisibility(R.id.widget_col_empty, View.GONE)
        for (i in 0 until 3) {
          val item = items.getOrNull(i)
          if (item == null) {
            views.setViewVisibility(slotContainers[i], View.GONE)
          } else {
            views.setViewVisibility(slotContainers[i], View.VISIBLE)
            views.setImageViewBitmap(slotPosters[i], posters[i])
            views.setTextViewText(slotTitles[i], item.title)
            views.setTextColor(slotTitles[i], palette.textPrimary)
            views.setProgressBar(slotProgress[i], 100, item.progressPercent, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              views.setColorStateList(slotProgress[i], "setProgressTintList", ColorStateList.valueOf(palette.accent))
              views.setColorStateList(slotProgress[i], "setProgressBackgroundTintList", ColorStateList.valueOf(palette.progressTrack))
            }
            views.setOnClickPendingIntent(
              slotContainers[i],
              playItemPendingIntent(context, item, 9400 + widgetId * 4 + i),
            )
          }
        }
      }
      manager.updateAppWidget(widgetId, views)
    }
  }
}

/**
 * Widget 3 — Next Episode (2x2)
 * Next locally available episode from the user's recently watched TV series.
 */
class NextEpisodeWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
  ) {
    val libraryDao = KoinJavaComponent.get<LibraryDao>(LibraryDao::class.java)
    val historyDao = KoinJavaComponent.get<WatchHistoryDao>(WatchHistoryDao::class.java)
    val appearancePrefs = KoinJavaComponent.get<AppearancePreferences>(AppearancePreferences::class.java)
    val framePrefs = KoinJavaComponent.get<FramePreferences>(FramePreferences::class.java)
    val httpClient = KoinJavaComponent.get<OkHttpClient>(OkHttpClient::class.java)

    val palette = FrameWidgetRenderer.resolvePalette(context, appearancePrefs)
    val history = withContext(Dispatchers.IO) { historyDao.allHistory() }
    val available = withContext(Dispatchers.IO) { libraryDao.getAvailableMedia() }
    val seriesIds = available.mapNotNull { it.seriesTmdbId }.distinct()
    val seriesMap =
      withContext(Dispatchers.IO) {
        seriesIds.mapNotNull { id -> libraryDao.getSeries(id)?.let { id to it } }.toMap()
      }
    val next =
      FrameVideoWidgetSelector.selectNextEpisode(history, available, seriesMap) { uri ->
        canReadUri(context, uri)
      }

    val artwork =
      if (next != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = next.posterUrl ?: next.backdropUrl,
          fallbackUrl = next.backdropUrl,
          localUri = next.documentUri,
          targetWidthPx = 340,
          targetHeightPx = 340,
          cornerRadiusPx = 36f,
          scrimTopAlpha = 60,
          scrimBottomAlpha = 235,
        )
      } else {
        null
      }

    for (widgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.frame_widget_next_episode)
      if (next == null) {
        views.setViewVisibility(R.id.widget_ne_content, View.GONE)
        views.setViewVisibility(R.id.widget_ne_empty, View.VISIBLE)
        views.setTextColor(R.id.widget_ne_empty_title, palette.textPrimary)
        views.setTextColor(R.id.widget_ne_empty_subtitle, palette.textSecondary)
        views.setOnClickPendingIntent(R.id.widget_ne_root, openHomePendingIntent(context, 9500 + widgetId))
      } else {
        views.setViewVisibility(R.id.widget_ne_content, View.VISIBLE)
        views.setViewVisibility(R.id.widget_ne_empty, View.GONE)
        if (artwork != null) views.setImageViewBitmap(R.id.widget_ne_artwork, artwork)
        views.setTextViewText(R.id.widget_ne_badge, next.remainingText)
        views.setTextColor(R.id.widget_ne_badge, palette.onAccent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          views.setColorStateList(R.id.widget_ne_badge, "setBackgroundTintList", ColorStateList.valueOf(palette.accent))
        }
        views.setTextViewText(R.id.widget_ne_title, next.title)
        views.setTextColor(R.id.widget_ne_title, palette.textPrimary)
        views.setTextViewText(R.id.widget_ne_subtitle, next.subtitle)
        views.setTextColor(R.id.widget_ne_subtitle, palette.textSecondary)
        views.setOnClickPendingIntent(R.id.widget_ne_root, playItemPendingIntent(context, next, 9600 + widgetId))
      }
      manager.updateAppWidget(widgetId, views)
    }
  }
}

/**
 * Widget 4 — Surprise Me (2x2)
 * Discovers an eligible unwatched local movie with an on-demand shuffle action and direct play tap.
 */
class SurpriseMeWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
  ) {
    val libraryDao = KoinJavaComponent.get<LibraryDao>(LibraryDao::class.java)
    val historyDao = KoinJavaComponent.get<WatchHistoryDao>(WatchHistoryDao::class.java)
    val appearancePrefs = KoinJavaComponent.get<AppearancePreferences>(AppearancePreferences::class.java)
    val framePrefs = KoinJavaComponent.get<FramePreferences>(FramePreferences::class.java)
    val httpClient = KoinJavaComponent.get<OkHttpClient>(OkHttpClient::class.java)

    val palette = FrameWidgetRenderer.resolvePalette(context, appearancePrefs)
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val previousId = prefs.getLong(KEY_LAST_MOVIE_ID, -1L).takeIf { it > 0L }

    val history = withContext(Dispatchers.IO) { historyDao.allHistory() }
    val available = withContext(Dispatchers.IO) { libraryDao.getAvailableMedia() }

    val kept =
      if (!shuffle && previousId != null) {
        available.firstOrNull { it.id == previousId && it.available && !it.hidden && canReadUri(context, it.documentUri) }
          ?.takeIf { item -> history.none { it.watched && it.documentUri == item.documentUri } }
          ?.let { chosen ->
            val year = chosen.releaseDate?.take(4) ?: chosen.parsedYear?.toString().orEmpty()
            val runtime = chosen.runtimeMinutes?.takeIf { it > 0 }?.let { "${it}m" }
            WidgetMediaItem(
              mediaKey = com.a67med.frame.library.SmartLibraryManager.mediaKeyFor(chosen),
              mediaId = chosen.id,
              documentUri = chosen.documentUri,
              title = chosen.title,
              subtitle = listOfNotNull(year.takeIf(String::isNotBlank), runtime).joinToString(" · "),
              remainingText = year,
              progressPercent = 0,
              positionMs = 0L,
              backdropUrl = com.a67med.frame.core.FrameTmdbClient.backdropUrl(chosen.backdropPath, "w780"),
              posterUrl = com.a67med.frame.core.FrameTmdbClient.posterUrl(chosen.posterPath, "w342"),
            )
          }
      } else {
        null
      }

    val picked =
      kept
        ?: FrameVideoWidgetSelector.selectSurpriseMeMovie(
          availableMedia = available,
          history = history,
          excludeMediaId = if (shuffle) previousId else null,
          isUriReadable = { uri -> canReadUri(context, uri) },
        )?.also { item ->
          item.mediaId?.let { prefs.edit().putLong(KEY_LAST_MOVIE_ID, it).apply() }
        }

    val artwork =
      if (picked != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = picked.posterUrl ?: picked.backdropUrl,
          fallbackUrl = picked.backdropUrl,
          localUri = picked.documentUri,
          targetWidthPx = 340,
          targetHeightPx = 340,
          cornerRadiusPx = 36f,
          scrimTopAlpha = 64,
          scrimBottomAlpha = 235,
        )
      } else {
        null
      }

    val shuffleIntent =
      PendingIntent.getBroadcast(
        context,
        9799,
        Intent(context, SurpriseMeWidget::class.java).setAction(FrameVideoWidgetUpdater.ACTION_SHUFFLE_SURPRISE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    for (widgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.frame_widget_surprise_me)
      if (picked == null) {
        views.setViewVisibility(R.id.widget_sm_content, View.GONE)
        views.setViewVisibility(R.id.widget_sm_empty, View.VISIBLE)
        views.setTextColor(R.id.widget_sm_empty_title, palette.textPrimary)
        views.setTextColor(R.id.widget_sm_empty_subtitle, palette.textSecondary)
        views.setOnClickPendingIntent(R.id.widget_sm_root, openHomePendingIntent(context, 9700 + widgetId))
      } else {
        views.setViewVisibility(R.id.widget_sm_content, View.VISIBLE)
        views.setViewVisibility(R.id.widget_sm_empty, View.GONE)
        if (artwork != null) views.setImageViewBitmap(R.id.widget_sm_artwork, artwork)
        views.setTextViewText(R.id.widget_sm_title, picked.title)
        views.setTextColor(R.id.widget_sm_title, palette.textPrimary)
        views.setTextViewText(R.id.widget_sm_subtitle, picked.subtitle.ifBlank { "Unwatched movie" })
        views.setTextColor(R.id.widget_sm_subtitle, palette.textSecondary)
        views.setOnClickPendingIntent(R.id.widget_sm_shuffle, shuffleIntent)
        views.setOnClickPendingIntent(R.id.widget_sm_root, playItemPendingIntent(context, picked, 9800 + widgetId))
      }
      manager.updateAppWidget(widgetId, views)
    }
  }

  private companion object {
    const val PREFS_NAME = "frame_widget_surprise_me"
    const val KEY_LAST_MOVIE_ID = "last_movie_id"
  }
}
