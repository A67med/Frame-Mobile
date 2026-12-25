/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.widget

import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.library.ContinueItem
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.buildContinueWatching
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.isIdentified
import com.a67med.frame.library.movieFacts
import com.a67med.frame.library.year
import kotlin.math.roundToInt
import kotlin.random.Random

/** A movie or an episode as a widget shows it. */
data class WidgetTitle(
  val mediaKey: String?,
  val mediaId: Long?,
  val uri: String,
  val title: String,
  val isEpisode: Boolean,
  /** The number of the episode, or the year of a movie. */
  val code: String?,
  /** Everything there is room for on a large widget. */
  val facts: String,
  /** The time left, or that this is the next episode. Null for a movie nobody has started. */
  val state: String?,
  /** 0 when it was not started. */
  val fraction: Float,
  val positionMs: Long,
  /** Without writing on it, so that text can stand over it. */
  val backdropUrl: String?,
  val posterUrl: String?,
) {
  /** One line for a small widget. */
  val line: String get() = listOfNotNull(code, state).joinToString(" · ")

  /** What to add to a poster, which shows the name of a movie already. */
  val caption: String get() = (if (isEpisode) code else state) ?: code.orEmpty()
}

internal fun ContinueItem.toWidgetTitle(): WidgetTitle =
  WidgetTitle(
    mediaKey = progress?.mediaKey ?: media?.let(SmartLibraryManager::mediaKeyFor),
    mediaId = media?.id,
    uri = uri,
    title = title,
    isEpisode = isEpisode,
    code = episodeCode(season, episode) ?: subtitle.ifBlank { null },
    facts = subtitle,
    state = remainingMs?.let(::formatTimeLeft) ?: if (isNextEpisode) "Next episode" else null,
    fraction = fraction,
    positionMs = progress?.positionMs ?: 0L,
    backdropUrl = FrameTmdbClient.backdropUrl(backdropPath, "w780"),
    posterUrl = FrameTmdbClient.posterUrl(posterPath, "w342"),
  )

internal fun LibraryMediaEntity.toWidgetTitle(): WidgetTitle =
  WidgetTitle(
    mediaKey = SmartLibraryManager.mediaKeyFor(this),
    mediaId = id,
    uri = documentUri,
    title = title,
    isEpisode = false,
    code = year?.toString(),
    facts = movieFacts(),
    state = null,
    fraction = 0f,
    positionMs = 0L,
    backdropUrl = FrameTmdbClient.backdropUrl(backdropPath, "w780"),
    posterUrl = FrameTmdbClient.posterUrl(posterPath, "w342"),
  )

/** The same titles in the same order as Continue Watching in the app. */
internal fun continueTitles(
  library: LibrarySnapshot,
  dismissed: Set<String>,
  limit: Int,
  now: Long = System.currentTimeMillis(),
  canRead: (String) -> Boolean = { true },
): List<WidgetTitle> = buildContinueWatching(library, dismissed, limit, now, canRead).map(ContinueItem::toWidgetTitle)

/** The show that was watched last: the episode that was left, or the one after it. */
internal fun nextEpisodeTitle(
  library: LibrarySnapshot,
  dismissed: Set<String>,
  now: Long = System.currentTimeMillis(),
  canRead: (String) -> Boolean = { true },
): WidgetTitle? =
  buildContinueWatching(library, dismissed, now = now)
    .firstOrNull { it.isEpisode && canRead(it.uri) }
    ?.toWidgetTitle()

/**
 * A movie nobody has started. [keepId] stays for as long as it is one, so the widget does not change by
 * itself. [skipId] is not picked while there is another.
 */
internal fun surpriseMovie(
  library: LibrarySnapshot,
  keepId: Long? = null,
  skipId: Long? = null,
  random: Random = Random.Default,
  canRead: (String) -> Boolean = { true },
): LibraryMediaEntity? {
  val fresh =
    library.movies
      .filter { movie -> library.progressOf(movie).let { it == null || !it.watched && !ContinueWatchingEligibility.isUnfinished(it) } }
      // Files without a match are often clips. They are only picked when nothing has one.
      .let { all -> all.filter { it.isIdentified }.ifEmpty { all } }
  fresh.firstOrNull { it.id == keepId && canRead(it.documentUri) }?.let { return it }
  // Asking whether a file can be read takes a moment, so it is only done for the one that is picked.
  return fresh.shuffled(random).sortedBy { it.id == skipId }.firstOrNull { canRead(it.documentUri) }
}

/** How large a widget is drawn, in dp. */
data class WidgetSize(
  val width: Int,
  val height: Int,
)

/** What fits at a size. Every number is in dp. */
internal object WidgetSizing {
  /** Every widget of one row has this height, whatever a launcher makes of a row. */
  const val BAR_HEIGHT = 72

  /** One row of the home screen. */
  fun isBar(size: WidgetSize): Boolean = size.height < 118

  /** A narrow bar needs its room for the title. */
  fun barShowsPicture(width: Int): Boolean = width >= 220

  fun barShowsPlay(width: Int): Boolean = width >= 250 || !barShowsPicture(width)

  /** Rows too low for two lines keep the name of the title. */
  fun barShowsFacts(
    height: Int,
    fontScale: Float = 1f,
  ): Boolean = height >= 4 + 31 * fontScale

  /** The facts say how much is left as well, so they come before the line when both do not fit. */
  fun barShowsProgress(
    height: Int,
    fontScale: Float = 1f,
  ): Boolean = !barShowsFacts(height, fontScale) || height >= 15 + 31 * fontScale

  fun showsPlayLabel(width: Int): Boolean = width >= 250

  /** The label stands above the text on a picture. Below this size they would touch each other. */
  fun showsLabel(
    size: WidgetSize,
    fontScale: Float = 1f,
  ): Boolean = size.width >= 130 && size.height >= 96 + 38 * fontScale

  fun titleLines(
    size: WidgetSize,
    fontScale: Float = 1f,
  ): Int = if (size.height < 96 + 56 * fontScale) 1 else 2

  /** The year and the length come first. A rating that ends in dots tells nothing. */
  fun showsRating(
    width: Int,
    fontScale: Float = 1f,
  ): Boolean = width >= 28 + 134 * fontScale

  fun shelfShowsHeader(height: Int): Boolean = height >= 140

  /** Lines below each other, or 0 when posters side by side use the space better. */
  fun lineCount(size: WidgetSize): Int =
    if (size.height >= 250 || size.height > size.width) (shelfRoom(size.height) / LINE_HEIGHT).coerceIn(2, MAX_TITLES) else 0

  /** The size of each poster when [titles] of them share the width. There are as many as keep their shape. */
  fun posterSlots(
    size: WidgetSize,
    titles: Int,
  ): List<WidgetSize> {
    val inside = size.width - SHELF_SIDES
    val height = shelfRoom(size.height)
    val fitting = minOf((inside / (height * 2f / 3f + POSTER_GAP)).roundToInt(), inside / 80).coerceIn(2, MAX_TITLES)
    val count = minOf(fitting, titles).coerceAtLeast(1)
    return List(count) { WidgetSize(inside / count - POSTER_GAP, height) }
  }

  /** Room left by the header and the padding of the collection. */
  private fun shelfRoom(height: Int): Int = height - if (shelfShowsHeader(height)) 50 else 24

  /** The cover fills narrow and tall music widgets, and stands beside the title in wide ones. */
  fun coverFills(size: WidgetSize): Boolean = size.width < 240 || size.height > size.width * 0.72f

  /** How many buttons of 40 dp have room beside the cover of the music bar: two at least, and never four. */
  fun musicBarButtons(width: Int): Int =
    when ((width - MUSIC_BAR_COVER) / 40) {
      in 5..Int.MAX_VALUE -> 5
      3, 4 -> 3
      else -> 2
    }

  /** Some launchers have rows so low that the music bar only fits its buttons, not a title above them. */
  fun musicBarShowsTitle(
    height: Int,
    fontScale: Float = 1f,
  ): Boolean = height >= 40 + 16 * fontScale

  const val MAX_TITLES = 4
  private const val MUSIC_BAR_COVER = 72
  private const val SHELF_SIDES = 16
  private const val POSTER_GAP = 8
  private const val LINE_HEIGHT = 60
}
