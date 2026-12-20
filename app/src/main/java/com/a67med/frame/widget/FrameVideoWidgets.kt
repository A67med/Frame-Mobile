/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Four Cohesive Home-Screen Video Widgets:
 * 1. Continue Watching (4x1 compact default, expandable to 4x2 cinematic hero)
 * 2. Continue Watching Collection (4x2 responsive 2–3 poster row)
 * 3. Next Episode (2x2 adaptive portrait/landscape card)
 * 4. Surprise Me (2x2 adaptive portrait/landscape card)
 */

package com.a67med.frame.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.SizeF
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
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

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
    val generation = providerGeneration(javaClass).incrementAndGet()
    sharedScope.launch {
      try {
        withTimeoutOrNull(8_000L) {
          val manager = AppWidgetManager.getInstance(appContext)
          val allIds = manager.getAppWidgetIds(ComponentName(appContext, javaClass))
          val targetIds = if (allIds.isNotEmpty()) allIds else ids
          renderWidgets(appContext, manager, targetIds, extraShuffle, generation)
        }
      } catch (_: Exception) {
        // Never crash launcher widget host.
      } finally {
        pending.finish()
      }
    }
  }

  protected fun applyCardBackground(
    views: RemoteViews,
    rootId: Int,
    palette: FrameWidgetPalette,
  ) {
    val bgRes =
      if (palette.background == Color.BLACK) {
        R.drawable.frame_widget_card_bg_black
      } else {
        R.drawable.frame_widget_card_bg
      }
    views.setInt(rootId, "setBackgroundResource", bgRes)
  }

  protected fun isLatestGeneration(generation: Long): Boolean =
    providerGeneration(javaClass).get() == generation

  protected abstract suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
    generation: Long,
  )

  protected fun canReadUri(
    context: Context,
    uriString: String,
  ): Boolean {
    val uri = uriString.toUri()
    if (uri.scheme == "file") {
      return uri.path?.let(::File)?.canRead() == true
    }
    return runCatching {
      context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)
  }

  @Suppress("DEPRECATION")
  protected fun buildResponsiveRemoteViews(
    manager: AppWidgetManager,
    widgetId: Int,
    defaultWidthDp: Int,
    defaultHeightDp: Int,
    builder: (widthDp: Int, heightDp: Int) -> RemoteViews,
  ): RemoteViews {
    val options = manager.getAppWidgetOptions(widgetId)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val sizes =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        } else {
          options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        }.orEmpty().filter { it.width > 0f && it.height > 0f }
      if (sizes.isNotEmpty()) {
        val map = LinkedHashMap<SizeF, RemoteViews>(sizes.size)
        for (size in sizes) {
          map[size] = builder(size.width.roundToInt(), size.height.roundToInt())
        }
        return RemoteViews(map)
      }
    }
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: defaultWidthDp
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: minW
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).takeIf { it > 0 } ?: defaultHeightDp
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: minH
    return if (minW != maxW || minH != maxH) {
      RemoteViews(builder(maxW, minH), builder(minW, maxH))
    } else {
      builder(minW, minH)
    }
  }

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

  private companion object {
    val sharedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val generations = ConcurrentHashMap<Class<*>, AtomicLong>()

    fun providerGeneration(clazz: Class<*>): AtomicLong =
      generations.computeIfAbsent(clazz) { AtomicLong(0L) }
  }
}

/**
 * Widget 1 — Continue Watching (4x1 compact default, expandable to 4x2 cinematic hero)
 */
class ContinueWatchingWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
    generation: Long,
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

    val compactThumb =
      if (item != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = item.backdropUrl,
          fallbackUrl = item.posterUrl,
          localUri = item.documentUri,
          targetWidthPx = 288,
          targetHeightPx = 162,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 48,
        )
      } else {
        null
      }

    val heroArtwork =
      if (item != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = item.backdropUrl,
          fallbackUrl = item.posterUrl,
          localUri = item.documentUri,
          targetWidthPx = 640,
          targetHeightPx = 360,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 0,
        )
      } else {
        null
      }

    if (!isLatestGeneration(generation)) return

    for (widgetId in appWidgetIds) {
      val remoteViews =
        buildResponsiveRemoteViews(manager, widgetId, defaultWidthDp = 280, defaultHeightDp = 76) { widthDp, heightDp ->
          val compact = FrameWidgetSizing.isContinueWatchingCompact(heightDp)
          val layoutRes =
            if (compact) R.layout.frame_widget_continue_watching_compact else R.layout.frame_widget_continue_watching
          val views = RemoteViews(context.packageName, layoutRes)
          applyCardBackground(views, R.id.widget_cw_root, palette)
          if (item == null) {
            views.setViewVisibility(R.id.widget_cw_content, View.GONE)
            views.setViewVisibility(R.id.widget_cw_empty, View.VISIBLE)
            views.setTextColor(R.id.widget_cw_empty_title, palette.textPrimary)
            views.setTextColor(R.id.widget_cw_empty_subtitle, palette.textSecondary)
            views.setOnClickPendingIntent(R.id.widget_cw_root, openHomePendingIntent(context, 9100 + widgetId))
          } else {
            views.setViewVisibility(R.id.widget_cw_content, View.VISIBLE)
            views.setViewVisibility(R.id.widget_cw_empty, View.GONE)
            val art = if (compact) compactThumb else heroArtwork
            if (art != null) views.setImageViewBitmap(R.id.widget_cw_backdrop, art)
            views.setTextViewText(R.id.widget_cw_title, item.title)
            views.setTextColor(R.id.widget_cw_title, Color.WHITE)
            val meta =
              listOfNotNull(item.subtitle.takeIf(String::isNotBlank), item.remainingText.takeIf(String::isNotBlank))
                .joinToString(" · ")
            if (meta.isBlank()) {
              views.setViewVisibility(R.id.widget_cw_meta, View.GONE)
            } else {
              views.setViewVisibility(R.id.widget_cw_meta, View.VISIBLE)
              views.setTextViewText(R.id.widget_cw_meta, meta)
              views.setTextColor(R.id.widget_cw_meta, 0xFFC4CCD6.toInt())
            }
            views.setProgressBar(R.id.widget_cw_progress, 100, item.progressPercent, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              views.setColorStateList(R.id.widget_cw_progress, "setProgressTintList", ColorStateList.valueOf(palette.accent))
              views.setColorStateList(R.id.widget_cw_progress, "setProgressBackgroundTintList", ColorStateList.valueOf(palette.progressTrack))
              views.setColorStateList(R.id.widget_cw_resume_pill, "setBackgroundTintList", ColorStateList.valueOf(palette.accent))
              views.setColorStateList(R.id.widget_cw_resume_icon, "setImageTintList", ColorStateList.valueOf(palette.onAccent))
            }
            if (!compact) {
              val showLabel = FrameWidgetSizing.showContinueWatchingResumeLabel(widthDp)
              views.setViewVisibility(R.id.widget_cw_resume_label, if (showLabel) View.VISIBLE else View.GONE)
              views.setTextColor(
                R.id.widget_cw_resume_label,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) palette.onAccent else 0xFF0C1217.toInt(),
              )
            }
            val pi = playItemPendingIntent(context, item, 9200 + widgetId)
            views.setOnClickPendingIntent(R.id.widget_cw_root, pi)
            views.setOnClickPendingIntent(R.id.widget_cw_resume_pill, pi)
          }
          views
        }
      if (!isLatestGeneration(generation)) return
      runCatching { manager.updateAppWidget(widgetId, remoteViews) }
    }
  }
}

/**
 * Widget 2 — Continue Watching Collection (4x2)
 * Up to 3 recently watched unfinished movies/episodes with responsive 2/3-slot spacing.
 */
class ContinueWatchingCollectionWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
    generation: Long,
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

    val singleItemLandscape = items.size == 1
    val posters =
      items.map { item ->
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = if (singleItemLandscape) (item.backdropUrl ?: item.posterUrl) else item.posterUrl,
          fallbackUrl = if (singleItemLandscape) item.posterUrl else item.backdropUrl,
          localUri = item.documentUri,
          targetWidthPx = if (singleItemLandscape) 560 else 240,
          targetHeightPx = if (singleItemLandscape) 315 else 340,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 0,
        )
      }

    if (!isLatestGeneration(generation)) return

    val slotContainers = intArrayOf(R.id.widget_col_slot_1, R.id.widget_col_slot_2, R.id.widget_col_slot_3)
    val slotSpacers = intArrayOf(R.id.widget_col_spacer_1, R.id.widget_col_spacer_2)
    val slotPosters = intArrayOf(R.id.widget_col_poster_1, R.id.widget_col_poster_2, R.id.widget_col_poster_3)
    val slotTitles = intArrayOf(R.id.widget_col_title_1, R.id.widget_col_title_2, R.id.widget_col_title_3)
    val slotProgress = intArrayOf(R.id.widget_col_progress_1, R.id.widget_col_progress_2, R.id.widget_col_progress_3)

    for (widgetId in appWidgetIds) {
      val remoteViews =
        buildResponsiveRemoteViews(manager, widgetId, defaultWidthDp = 280, defaultHeightDp = 140) { widthDp, _ ->
          val views = RemoteViews(context.packageName, R.layout.frame_widget_collection)
          applyCardBackground(views, R.id.widget_col_root, palette)
          views.setTextColor(R.id.widget_col_header, palette.textSecondary)
          views.setOnClickPendingIntent(R.id.widget_col_root, openHomePendingIntent(context, 9300 + widgetId))

          if (items.isEmpty()) {
            views.setViewVisibility(R.id.widget_col_row, View.GONE)
            views.setViewVisibility(R.id.widget_col_empty, View.VISIBLE)
            views.setTextColor(R.id.widget_col_empty_text, palette.textSecondary)
          } else {
            val maxSlots = FrameWidgetSizing.collectionSlotCount(widthDp)
            val visibleCount = minOf(items.size, maxSlots)
            views.setViewVisibility(R.id.widget_col_row, View.VISIBLE)
            views.setViewVisibility(R.id.widget_col_empty, View.GONE)
            for (i in 0 until 3) {
              if (i >= visibleCount) {
                views.setViewVisibility(slotContainers[i], View.GONE)
              } else {
                val item = items[i]
                views.setViewVisibility(slotContainers[i], View.VISIBLE)
                views.setImageViewBitmap(slotPosters[i], posters[i])
                views.setTextViewText(slotTitles[i], item.title)
                views.setTextColor(slotTitles[i], Color.WHITE)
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
            views.setViewVisibility(slotSpacers[0], if (visibleCount >= 2) View.VISIBLE else View.GONE)
            views.setViewVisibility(slotSpacers[1], if (visibleCount >= 3) View.VISIBLE else View.GONE)
          }
          views
        }
      if (!isLatestGeneration(generation)) return
      runCatching { manager.updateAppWidget(widgetId, remoteViews) }
    }
  }
}

/**
 * Widget 3 — Next Episode (2x2)
 * Next locally available episode (or current unfinished episode) from the user's recently watched TV series.
 */
class NextEpisodeWidget : BaseFrameVideoWidgetProvider() {
  override suspend fun renderWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
    shuffle: Boolean,
    generation: Long,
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

    val squareArtwork =
      if (next != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = next.posterUrl ?: next.backdropUrl,
          fallbackUrl = next.backdropUrl,
          localUri = next.documentUri,
          targetWidthPx = 360,
          targetHeightPx = 360,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 0,
        )
      } else {
        null
      }

    val wideArtwork =
      if (next != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = next.backdropUrl ?: next.posterUrl,
          fallbackUrl = next.posterUrl,
          localUri = next.documentUri,
          targetWidthPx = 560,
          targetHeightPx = 315,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 0,
        )
      } else {
        null
      }

    if (!isLatestGeneration(generation)) return

    for (widgetId in appWidgetIds) {
      val remoteViews =
        buildResponsiveRemoteViews(manager, widgetId, defaultWidthDp = 150, defaultHeightDp = 150) { widthDp, heightDp ->
          val views = RemoteViews(context.packageName, R.layout.frame_widget_next_episode)
          applyCardBackground(views, R.id.widget_ne_root, palette)
          if (next == null) {
            views.setViewVisibility(R.id.widget_ne_content, View.GONE)
            views.setViewVisibility(R.id.widget_ne_empty, View.VISIBLE)
            views.setTextColor(R.id.widget_ne_empty_title, palette.textPrimary)
            views.setTextColor(R.id.widget_ne_empty_subtitle, palette.textSecondary)
            views.setOnClickPendingIntent(R.id.widget_ne_root, openHomePendingIntent(context, 9500 + widgetId))
          } else {
            val useWide = FrameWidgetSizing.preferLandscapeArtwork(widthDp, heightDp)
            val compactH = FrameWidgetSizing.isCompactCardHeight(heightDp)
            val isResuming = next.progressPercent > 0
            views.setViewVisibility(R.id.widget_ne_content, View.VISIBLE)
            views.setViewVisibility(R.id.widget_ne_empty, View.GONE)
            val art = if (useWide) wideArtwork else squareArtwork
            if (art != null) views.setImageViewBitmap(R.id.widget_ne_artwork, art)
            views.setTextViewText(R.id.widget_ne_badge, next.remainingText)
            views.setTextColor(
              R.id.widget_ne_badge,
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) palette.onAccent else 0xFF0C1217.toInt(),
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              views.setColorStateList(R.id.widget_ne_badge, "setBackgroundTintList", ColorStateList.valueOf(palette.accent))
              views.setColorStateList(R.id.widget_ne_progress, "setProgressTintList", ColorStateList.valueOf(palette.accent))
              views.setColorStateList(R.id.widget_ne_progress, "setProgressBackgroundTintList", ColorStateList.valueOf(palette.progressTrack))
            }
            views.setTextViewText(
              R.id.widget_ne_kicker,
              context.getString(if (isResuming) R.string.frame_widget_resume_kicker else R.string.frame_widget_next_episode_kicker),
            )
            views.setTextViewText(R.id.widget_ne_title, next.title)
            views.setInt(R.id.widget_ne_title, "setMaxLines", if (compactH) 1 else 2)
            views.setTextColor(R.id.widget_ne_title, Color.WHITE)
            if (next.subtitle.isBlank()) {
              views.setViewVisibility(R.id.widget_ne_subtitle, View.GONE)
            } else {
              views.setViewVisibility(R.id.widget_ne_subtitle, View.VISIBLE)
              views.setTextViewText(R.id.widget_ne_subtitle, next.subtitle)
              views.setTextColor(R.id.widget_ne_subtitle, 0xFFC4CCD6.toInt())
            }
            if (isResuming) {
              views.setViewVisibility(R.id.widget_ne_progress, View.VISIBLE)
              views.setProgressBar(R.id.widget_ne_progress, 100, next.progressPercent, false)
            } else {
              views.setViewVisibility(R.id.widget_ne_progress, View.GONE)
            }
            views.setOnClickPendingIntent(R.id.widget_ne_root, playItemPendingIntent(context, next, 9600 + widgetId))
          }
          views
        }
      if (!isLatestGeneration(generation)) return
      runCatching { manager.updateAppWidget(widgetId, remoteViews) }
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
    generation: Long,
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

    val squareArtwork =
      if (picked != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = picked.posterUrl ?: picked.backdropUrl,
          fallbackUrl = picked.backdropUrl,
          localUri = picked.documentUri,
          targetWidthPx = 360,
          targetHeightPx = 360,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 0,
        )
      } else {
        null
      }

    val wideArtwork =
      if (picked != null) {
        FrameWidgetRenderer.loadCinematicArtwork(
          context = context,
          httpClient = httpClient,
          framePrefs = framePrefs,
          primaryUrl = picked.backdropUrl ?: picked.posterUrl,
          fallbackUrl = picked.posterUrl,
          localUri = picked.documentUri,
          targetWidthPx = 560,
          targetHeightPx = 315,
          cornerRadiusPx = 0f,
          scrimTopAlpha = 0,
          scrimBottomAlpha = 0,
        )
      } else {
        null
      }

    if (!isLatestGeneration(generation)) return

    val shuffleIntent =
      PendingIntent.getBroadcast(
        context,
        9799,
        Intent(context, SurpriseMeWidget::class.java).setAction(FrameVideoWidgetUpdater.ACTION_SHUFFLE_SURPRISE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    for (widgetId in appWidgetIds) {
      val remoteViews =
        buildResponsiveRemoteViews(manager, widgetId, defaultWidthDp = 150, defaultHeightDp = 150) { widthDp, heightDp ->
          val views = RemoteViews(context.packageName, R.layout.frame_widget_surprise_me)
          applyCardBackground(views, R.id.widget_sm_root, palette)
          if (picked == null) {
            views.setViewVisibility(R.id.widget_sm_content, View.GONE)
            views.setViewVisibility(R.id.widget_sm_empty, View.VISIBLE)
            views.setTextColor(R.id.widget_sm_empty_title, palette.textPrimary)
            views.setTextColor(R.id.widget_sm_empty_subtitle, palette.textSecondary)
            views.setOnClickPendingIntent(R.id.widget_sm_root, openHomePendingIntent(context, 9700 + widgetId))
          } else {
            val useWide = FrameWidgetSizing.preferLandscapeArtwork(widthDp, heightDp)
            val compactH = FrameWidgetSizing.isCompactCardHeight(heightDp)
            views.setViewVisibility(R.id.widget_sm_content, View.VISIBLE)
            views.setViewVisibility(R.id.widget_sm_empty, View.GONE)
            val art = if (useWide) wideArtwork else squareArtwork
            if (art != null) views.setImageViewBitmap(R.id.widget_sm_artwork, art)
            views.setTextViewText(R.id.widget_sm_title, picked.title)
            views.setInt(R.id.widget_sm_title, "setMaxLines", if (compactH) 1 else 2)
            views.setTextColor(R.id.widget_sm_title, Color.WHITE)
            views.setTextViewText(
              R.id.widget_sm_subtitle,
              picked.subtitle.ifBlank { context.getString(R.string.frame_widget_unwatched_movie) },
            )
            views.setTextColor(R.id.widget_sm_subtitle, 0xFFC4CCD6.toInt())
            views.setOnClickPendingIntent(R.id.widget_sm_shuffle, shuffleIntent)
            views.setOnClickPendingIntent(R.id.widget_sm_root, playItemPendingIntent(context, picked, 9800 + widgetId))
          }
          views
        }
      if (!isLatestGeneration(generation)) return
      runCatching { manager.updateAppWidget(widgetId, remoteViews) }
    }
  }

  private companion object {
    const val PREFS_NAME = "frame_widget_surprise_me"
    const val KEY_LAST_MOVIE_ID = "last_movie_id"
  }
}
