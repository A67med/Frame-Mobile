/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Video Home-Screen Widget Selection, Formatting & Artwork Rendering.
 */

package com.a67med.frame.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import com.a67med.frame.core.FrameImageCache
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.SeriesEntity
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.localShowGroups
import com.a67med.frame.library.nextLocalEpisode
import com.a67med.frame.theme.resolveFrameColors
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import kotlin.math.roundToInt
import kotlin.random.Random

data class WidgetMediaItem(
  val mediaKey: String?,
  val mediaId: Long?,
  val documentUri: String,
  val title: String,
  val subtitle: String,
  val remainingText: String,
  val progressPercent: Int,
  val positionMs: Long,
  val backdropUrl: String?,
  val posterUrl: String?,
  val seasonNumber: Int? = null,
  val episodeNumber: Int? = null,
)

data class FrameWidgetPalette(
  val isMaterialYou: Boolean,
  val background: Int,
  val panel: Int,
  val selectedCapsule: Int,
  val textPrimary: Int,
  val textSecondary: Int,
  val accent: Int,
  val onAccent: Int,
  val progressTrack: Int,
)

object FrameWidgetSizing {
  fun isContinueWatchingCompact(heightDp: Int): Boolean = heightDp < 118

  fun showContinueWatchingResumeLabel(widthDp: Int): Boolean = widthDp >= 240

  fun collectionSlotCount(widthDp: Int): Int = if (widthDp < 250) 2 else 3

  fun preferLandscapeArtwork(
    widthDp: Int,
    heightDp: Int,
  ): Boolean = widthDp.toFloat() > heightDp.coerceAtLeast(1).toFloat() * 1.35f

  fun isCompactCardHeight(heightDp: Int): Boolean = heightDp < 132

  fun pillShowsExtraControls(widthDp: Int): Boolean = widthDp >= 252
}

object FrameVideoWidgetSelector {
  private val json = Json { ignoreUnknownKeys = true }

  /**
   * Resolves the ordered list of unfinished locally available items for Continue Watching widgets.
   * Excludes completed, hidden, unavailable, or inaccessible items using shared eligibility rules.
   */
  fun selectContinueWatchingList(
    history: List<WatchProgressEntity>,
    availableMedia: List<LibraryMediaEntity>,
    limit: Int = 3,
    hiddenUris: Set<String> = emptySet(),
    isUriReadable: (String) -> Boolean = { true },
  ): List<WidgetMediaItem> {
    val candidates =
      ContinueWatchingEligibility.resolveCandidates(
        history = history,
        media = availableMedia,
        hiddenUris = hiddenUris,
        limit = limit,
        moviesOnly = false,
        canRead = isUriReadable,
      )
    return candidates.map { candidate ->
      val record = candidate.progress
      val local = candidate.media
      val uri = candidate.resolvedUri
      val season = local?.seasonNumber ?: record.seasonNumber
      val episode = local?.episodeNumber ?: record.episodeNumber
      val episodeSubtitle =
        when {
          season != null && episode != null -> {
            val epTitle = local?.episodeTitle?.takeIf(String::isNotBlank)
            if (epTitle != null) "S%02dE%02d · %s".format(season, episode, epTitle) else "S%02dE%02d".format(season, episode)
          }
          record.subtitle.isNotBlank() -> record.subtitle
          else -> local?.releaseDate?.take(4) ?: local?.parsedYear?.toString().orEmpty()
        }
      val backdropPath = local?.backdropPath ?: record.backdropPath ?: local?.stillPath
      val posterPath = local?.posterPath ?: record.posterPath

      WidgetMediaItem(
        mediaKey = record.mediaKey,
        mediaId = local?.id,
        documentUri = uri,
        title = local?.title?.takeIf(String::isNotBlank) ?: record.title,
        subtitle = episodeSubtitle,
        remainingText = formatRemainingTime(record.positionMs, record.durationMs),
        progressPercent = computeProgressPercent(record.positionMs, record.durationMs),
        positionMs = record.positionMs,
        backdropUrl = FrameTmdbClient.backdropUrl(backdropPath, "w780"),
        posterUrl = FrameTmdbClient.posterUrl(posterPath, "w342"),
        seasonNumber = season,
        episodeNumber = episode,
      )
    }
  }

  /**
   * Resolves the next episode action from the user's most recently watched TV series:
   * - If the most recent episode is accessible and unfinished, prioritize resuming it first.
   * - After completion (or if the unfinished episode is unavailable), offer the next locally available episode.
   * Never returns missing or unavailable local episodes.
   */
  fun selectNextEpisode(
    history: List<WatchProgressEntity>,
    availableMedia: List<LibraryMediaEntity>,
    seriesByTmdbId: Map<Int, SeriesEntity>,
    isUriReadable: (String) -> Boolean = { true },
  ): WidgetMediaItem? {
    val activeMedia =
      availableMedia.filter { ContinueWatchingEligibility.isEligibleMedia(it) && isUriReadable(it.documentUri) }
    val showGroups = localShowGroups(activeMedia)
    if (showGroups.isEmpty()) return null

    val byUri = activeMedia.associateBy { it.documentUri }
    val byKey = activeMedia.associateBy { SmartLibraryManager.mediaKeyFor(it) }
    val episodeHistory =
      history
        .filter { it.mediaKind == LocalMediaKind.EPISODE.name || (it.seasonNumber != null && it.episodeNumber != null) }
        .sortedByDescending { it.lastWatchedAt }

    val checkedGroups = mutableSetOf<String>()
    for (record in episodeHistory) {
      val watchedEp = byUri[record.documentUri] ?: byKey[record.mediaKey]
      val matchedGroupEntry =
        if (watchedEp != null) {
          showGroups.entries.firstOrNull { (_, eps) -> eps.any { it.id == watchedEp.id } }
        } else {
          showGroups.entries.firstOrNull { (_, eps) ->
            record.seriesTmdbId != null && eps.any { it.seriesTmdbId == record.seriesTmdbId }
          }
        } ?: continue

      if (!checkedGroups.add(matchedGroupEntry.key)) continue
      val groupEpisodes = matchedGroupEntry.value
      val series = groupEpisodes.firstNotNullOfOrNull { it.seriesTmdbId }?.let { seriesByTmdbId[it] }
      val seasonCounts =
        runCatching { json.decodeFromString<Map<Int, Int>>(series?.seasonEpisodeCountsJson ?: "{}") }
          .getOrDefault(emptyMap())

      val sNow = watchedEp?.seasonNumber ?: record.seasonNumber ?: 1
      val eNow = watchedEp?.episodeNumber ?: record.episodeNumber ?: 0
      val nextAvailableAfterCurrent =
        groupEpisodes
          .sortedWith(compareBy({ it.seasonNumber ?: Int.MAX_VALUE }, { it.episodeNumber ?: Int.MAX_VALUE }))
          .firstOrNull { ep ->
            val es = ep.seasonNumber ?: return@firstOrNull false
            val ee = ep.episodeNumber ?: return@firstOrNull false
            ContinueWatchingEligibility.isEligibleMedia(ep) && (es > sNow || (es == sNow && ee > eNow))
          }

      val resumingCurrent = watchedEp != null && ContinueWatchingEligibility.isUnfinished(record)
      val targetEpisode =
        when {
          resumingCurrent -> watchedEp
          watchedEp != null -> nextLocalEpisode(watchedEp, groupEpisodes, seasonCounts) ?: nextAvailableAfterCurrent
          else -> nextAvailableAfterCurrent
        } ?: continue

      val s = targetEpisode.seasonNumber ?: 1
      val e = targetEpisode.episodeNumber ?: 1
      val epCode = "S%02d · E%02d".format(s, e)
      val subtitle = targetEpisode.episodeTitle?.takeIf(String::isNotBlank).orEmpty()

      return WidgetMediaItem(
        mediaKey = SmartLibraryManager.mediaKeyFor(targetEpisode),
        mediaId = targetEpisode.id,
        documentUri = targetEpisode.documentUri,
        title = series?.title?.takeIf(String::isNotBlank) ?: targetEpisode.title,
        subtitle = subtitle,
        remainingText = epCode,
        progressPercent = if (resumingCurrent) computeProgressPercent(record.positionMs, record.durationMs) else 0,
        positionMs = if (resumingCurrent) record.positionMs else 0L,
        backdropUrl = FrameTmdbClient.backdropUrl(targetEpisode.stillPath ?: series?.backdropPath ?: targetEpisode.backdropPath, "w780"),
        posterUrl = FrameTmdbClient.posterUrl(series?.posterPath ?: targetEpisode.posterPath, "w342"),
        seasonNumber = s,
        episodeNumber = e,
      )
    }
    return null
  }

  /**
   * Picks an eligible unwatched, non-hidden local movie for the Surprise Me widget.
   */
  fun selectSurpriseMeMovie(
    availableMedia: List<LibraryMediaEntity>,
    history: List<WatchProgressEntity>,
    excludeMediaId: Long? = null,
    isUriReadable: (String) -> Boolean = { true },
    random: Random = Random.Default,
  ): WidgetMediaItem? {
    val watchedUris = history.filter { it.watched }.map { it.documentUri }.toSet()
    val watchedKeys = history.filter { it.watched }.map { it.mediaKey }.toSet()
    val eligible =
      availableMedia.filter { item ->
        ContinueWatchingEligibility.isEligibleMedia(item) &&
          item.mediaKind == LocalMediaKind.MOVIE.name &&
          item.documentUri !in watchedUris &&
          SmartLibraryManager.mediaKeyFor(item) !in watchedKeys &&
          isUriReadable(item.documentUri)
      }
    if (eligible.isEmpty()) return null
    val pool =
      if (excludeMediaId != null && eligible.size > 1) {
        eligible.filterNot { it.id == excludeMediaId }
      } else {
        eligible
      }
    val chosen = pool[random.nextInt(pool.size)]
    val year = chosen.releaseDate?.take(4) ?: chosen.parsedYear?.toString().orEmpty()
    val runtime = chosen.runtimeMinutes?.takeIf { it > 0 }?.let { "${it}m" }
    val subtitle = listOfNotNull(year.takeIf(String::isNotBlank), runtime).joinToString(" · ")
    return WidgetMediaItem(
      mediaKey = SmartLibraryManager.mediaKeyFor(chosen),
      mediaId = chosen.id,
      documentUri = chosen.documentUri,
      title = chosen.title,
      subtitle = subtitle,
      remainingText = year,
      progressPercent = 0,
      positionMs = 0L,
      backdropUrl = FrameTmdbClient.backdropUrl(chosen.backdropPath, "w780"),
      posterUrl = FrameTmdbClient.posterUrl(chosen.posterPath, "w342"),
    )
  }

  fun formatRemainingTime(
    positionMs: Long,
    durationMs: Long,
  ): String {
    if (durationMs <= 0L || positionMs < 0L) return ""
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
    val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    return if (totalMinutes >= 60) {
      val h = totalMinutes / 60
      val m = totalMinutes % 60
      if (m == 0) "${h}h left" else "${h}h ${m}m left"
    } else {
      "$totalMinutes min left"
    }
  }

  fun computeProgressPercent(
    positionMs: Long,
    durationMs: Long,
  ): Int {
    if (durationMs <= 0L || positionMs <= 0L) return 0
    return ((positionMs.toDouble() / durationMs.toDouble()) * 100.0).roundToInt().coerceIn(1, 99)
  }
}

internal object FrameWidgetRenderer {
  fun resolvePalette(
    context: Context,
    appearancePrefs: AppearancePreferences,
  ): FrameWidgetPalette {
    val colors = resolveFrameColors(context, appTheme = appearancePrefs.appTheme.get())
    return FrameWidgetPalette(
      isMaterialYou = colors.isMaterialYou,
      background = colors.background.toArgb(),
      panel = colors.surfacePanel.toArgb(),
      selectedCapsule = colors.selectedCapsule.toArgb(),
      textPrimary = colors.textPrimary.toArgb(),
      textSecondary = colors.textSecondary.toArgb(),
      accent = colors.accent.toArgb(),
      onAccent = colors.onAccent.toArgb(),
      progressTrack = colors.progressTrack.toArgb(),
    )
  }

  suspend fun loadCinematicArtwork(
    context: Context,
    httpClient: OkHttpClient,
    framePrefs: FramePreferences,
    primaryUrl: String?,
    fallbackUrl: String?,
    localUri: String?,
    targetWidthPx: Int,
    targetHeightPx: Int,
    cornerRadiusPx: Float,
    scrimTopAlpha: Int = 48,
    scrimBottomAlpha: Int = 228,
  ): Bitmap {
    val offline = framePrefs.offlineModeOnly.get()
    val raw =
      primaryUrl?.let { FrameImageCache.load(context, httpClient, it, offlineOnly = offline) }
        ?: fallbackUrl?.let { FrameImageCache.load(context, httpClient, it, offlineOnly = offline) }
        ?: localUri?.let { FrameImageCache.localStill(context, it) }

    val config = if (cornerRadiusPx > 0f) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
    val out = Bitmap.createBitmap(targetWidthPx.coerceAtLeast(64), targetHeightPx.coerceAtLeast(64), config)
    val canvas = Canvas(out)
    val rect = RectF(0f, 0f, out.width.toFloat(), out.height.toFloat())
    val useCornerClip = cornerRadiusPx > 0f
    if (useCornerClip) {
      val clipPath = Path().apply { addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW) }
      canvas.save()
      canvas.clipPath(clipPath)
    }

    if (raw != null && !raw.isRecycled) {
      drawCenterCrop(canvas, raw, out.width, out.height)
    } else {
      val bgPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            LinearGradient(
              0f,
              0f,
              out.width.toFloat(),
              out.height.toFloat(),
              0xFF1A2530.toInt(),
              0xFF0C1217.toInt(),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawRect(rect, bgPaint)
    }

    if (scrimBottomAlpha > 0 || scrimTopAlpha > 0) {
      val scrimPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            LinearGradient(
              0f,
              0f,
              0f,
              out.height.toFloat(),
              intArrayOf(
                android.graphics.Color.argb(scrimTopAlpha, 0, 0, 0),
                android.graphics.Color.argb((scrimTopAlpha + scrimBottomAlpha) / 3, 0, 0, 0),
                android.graphics.Color.argb(scrimBottomAlpha, 0, 0, 0),
              ),
              floatArrayOf(0f, 0.45f, 1f),
              Shader.TileMode.CLAMP,
            )
        }
      canvas.drawRect(rect, scrimPaint)
    }

    if (useCornerClip) {
      canvas.restore()
    }
    return out
  }

  private fun drawCenterCrop(
    canvas: Canvas,
    src: Bitmap,
    dstWidth: Int,
    dstHeight: Int,
  ) {
    val srcRatio = src.width.toFloat() / src.height.coerceAtLeast(1).toFloat()
    val dstRatio = dstWidth.toFloat() / dstHeight.coerceAtLeast(1).toFloat()
    val srcRect =
      if (srcRatio > dstRatio) {
        val cropW = (src.height * dstRatio).roundToInt().coerceAtMost(src.width)
        val left = (src.width - cropW) / 2
        Rect(left, 0, left + cropW, src.height)
      } else {
        val cropH = (src.width / dstRatio).roundToInt().coerceAtMost(src.height)
        val top = (src.height - cropH) / 2
        Rect(0, top, src.width, top + cropH)
      }
    val dstRect = Rect(0, 0, dstWidth, dstHeight)
    canvas.drawBitmap(src, srcRect, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
  }
}
