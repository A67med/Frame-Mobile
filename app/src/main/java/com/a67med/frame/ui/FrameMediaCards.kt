/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.ContinueItem
import com.a67med.frame.library.formatRating
import com.a67med.frame.library.formatRuntime
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.genres
import com.a67med.frame.library.year
import com.a67med.frame.theme.FramePosterOverlay
import com.a67med.frame.theme.FrameProgressLine
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.FrameWatchedBadge
import com.a67med.frame.theme.PosterBadges
import com.a67med.frame.theme.frameMotion
import org.koin.compose.koinInject

/** The poster keeps this key on every screen, so it can travel into the details page. */
internal val LibraryMediaEntity.posterKey: String?
  get() = if (mediaKind == LocalMediaKind.EPISODE.name) null else "poster-movie-${tmdbId?.takeIf { it > 0 } ?: id}"

/** IMDb's rating when Frame has it, otherwise TMDB's. */
internal val LibraryMediaEntity.rating: Double get() = imdbRating?.takeIf { it > 0.0 } ?: voteAverage

/** Year, length and rating in one line: the text under a movie everywhere. */
internal fun LibraryMediaEntity.movieFacts(withGenre: Boolean = false): String =
  listOfNotNull(
    year?.toString(),
    runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntime),
    if (withGenre) genres.firstOrNull() else null,
    formatRating(rating)?.let { "★ $it" },
  ).joinToString(" · ")

/** The same, short enough to stand under a poster. */
internal fun LibraryMediaEntity.posterFacts(): String =
  listOfNotNull(year?.toString(), formatRating(rating)?.let { "★ $it" }).joinToString(" · ")

@Composable
fun FramePosterCard(
  title: String,
  subtitle: String,
  posterUrl: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  badges: PosterBadges = PosterBadges.None,
  localUri: String? = null,
  progress: Float? = null,
  sharedElementKey: String? = null,
  /** Null outside of selecting. */
  isSelected: Boolean? = null,
  dimmed: Boolean = false,
  onLongClick: (() -> Unit)? = null,
) {
  val shape = FrameRadius.PosterShape
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val style by koinInject<FramePreferences>().surfaceStyle.collectAsState()
  val interaction = remember { MutableInteractionSource() }
  Column(
    modifier =
      modifier
        .appPressFeedback(interaction, pressedScale = 0.965f, reduceMotion = motion.reduced)
        .combinedClickable(
          interactionSource = interaction,
          indication = null,
          onClick = onClick,
          onLongClick = onLongClick,
          onLongClickLabel = if (onLongClick != null) "Actions" else null,
        ).then(if (isSelected != null) Modifier.semantics { selected = isSelected } else Modifier),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f)
          .posterSharedElement(sharedElementKey)
          .clip(shape)
          .background(colors.surfacePanel),
    ) {
      FrameAsyncImage(
        url = posterUrl,
        localUri = localUri,
        contentDescription = null,
        maxDimensionPx = 640,
        modifier = Modifier.fillMaxSize().alpha(if (dimmed) 0.42f else 1f),
        placeholderColor = colors.surfacePanel,
        placeholderContent = { PosterPlaceholder(title) },
      )
      if (style == "gradient") {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, colors.background.copy(alpha = 0.58f)))))
      }
      if (style == "glass") Box(Modifier.matchParentSize().border(1.dp, colors.textPrimary.copy(alpha = 0.30f), shape))
      FramePosterOverlay(badges = if (isSelected == null) badges else PosterBadges.None, progress = progress)
      if (isSelected != null) SelectionOverlay(isSelected)
    }
    Spacer(Modifier.height(7.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = if (dimmed) colors.textSecondary else colors.textPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (subtitle.isNotBlank()) {
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** A film without artwork still tells what it is. */
@Composable
private fun PosterPlaceholder(title: String) {
  Column(
    Modifier.fillMaxSize().padding(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
  ) {
    FrameMark(Modifier.size(26.dp).alpha(0.7f))
    Text(
      title,
      style = MaterialTheme.typography.labelSmall,
      color = FrameTheme.colors.textSecondary,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
      textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
  }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SelectionOverlay(isSelected: Boolean) {
  val colors = FrameTheme.colors
  val shade by animateColorAsState(
    if (isSelected) colors.accent.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.18f),
    frameMotion().fade(),
    label = "selectionShade",
  )
  Box(Modifier.matchParentSize().background(shade))
  SelectionMark(isSelected, Modifier.align(Alignment.TopEnd).padding(7.dp))
}

@Composable
internal fun SelectionMark(
  selected: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Box(
    modifier
      .size(24.dp)
      .clip(CircleShape)
      .background(if (selected) colors.accent else Color.Black.copy(alpha = 0.45f))
      .border(1.5.dp, if (selected) colors.accent else Color.White.copy(alpha = 0.85f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (selected) Icon(Icons.RoundedFilled.Check, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(15.dp))
  }
}

/** Something to pick up again. Touch plays it, holding opens what else can be done. */
@Composable
fun FrameContinueCard(
  item: ContinueItem,
  onResume: () -> Unit,
  onMenu: () -> Unit,
  modifier: Modifier = Modifier,
  width: Dp = 232.dp,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val interaction = remember { MutableInteractionSource() }
  val detail =
    listOfNotNull(
      item.subtitle.takeIf { it.isNotBlank() },
      if (item.isNextEpisode) "Up next" else item.remainingMs?.let(::formatTimeLeft),
    ).joinToString(" · ")
  Column(
    modifier =
      modifier
        .width(width)
        .appPressFeedback(interaction, pressedScale = 0.97f, reduceMotion = motion.reduced)
        .combinedClickable(
          interactionSource = interaction,
          indication = null,
          onClickLabel = if (item.isNextEpisode) "Play" else "Resume",
          onClick = onResume,
          onLongClickLabel = "Actions",
          onLongClick = onMenu,
        ),
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f)
        .clip(FrameRadius.CardShape)
        .background(colors.surfacePanel),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.backdropUrl(item.backdropPath, "w780") ?: FrameTmdbClient.posterUrl(item.posterPath),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        localUri = item.uri,
        maxDimensionPx = 780,
        placeholderColor = colors.surfacePanel,
        placeholderContent = { FrameMark(Modifier.size(28.dp)) },
      )
      Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f))))
      Box(
        Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.52f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
      }
      if (item.fraction > 0f) {
        FrameProgressLine(item.fraction, Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 9.dp).fillMaxWidth())
      }
    }
    Spacer(Modifier.height(8.dp))
    Text(
      item.title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = colors.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (detail.isNotBlank()) {
      Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

enum class RowArtwork(
  val width: Dp,
  val ratio: Float,
) {
  POSTER(56.dp, 2f / 3f),
  STILL(112.dp, 16f / 9f),
  SQUARE(54.dp, 1f),
  ROUND(54.dp, 1f),
}

/**
 * One line of a list: a title in the library's list view, a search result, a file in a management
 * screen. Artwork, two lines of text and an optional state, always in the same places.
 */
@Composable
fun FrameMediaRow(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  supporting: String? = null,
  imageUrl: String? = null,
  localUri: String? = null,
  artwork: RowArtwork = RowArtwork.POSTER,
  placeholder: AppIcon? = null,
  watched: Boolean = false,
  progress: Float? = null,
  status: Pair<String, FrameTone>? = null,
  supportingLines: Int = 2,
  dimmed: Boolean = false,
  sharedElementKey: String? = null,
  isSelected: Boolean? = null,
  plain: Boolean = false,
  onClick: (() -> Unit)? = null,
  onLongClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
  trailing: (@Composable RowScope.() -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val interaction = remember { MutableInteractionSource() }
  val ground by animateColorAsState(
    when {
      isSelected == true -> colors.accentContainer
      plain -> Color.Transparent
      else -> colors.surfacePanel
    },
    motion.fade(),
    label = "rowGround",
  )
  val content = if (isSelected == true) colors.onAccentContainer else colors.textPrimary
  val secondary = if (isSelected == true) colors.onAccentContainer.copy(alpha = 0.82f) else colors.textSecondary
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.appPressFeedback(interaction, pressedScale = 0.985f, reduceMotion = motion.reduced) else Modifier)
        .clip(FrameRadius.CardShape)
        .background(ground)
        .then(if (plain) Modifier else Modifier.border(BorderStroke(1.dp, colors.borderSubtle), FrameRadius.CardShape))
        .then(
          if (onClick != null) {
            Modifier.combinedClickable(
              interactionSource = interaction,
              indication = null,
              onClickLabel = onClickLabel,
              onClick = onClick,
              onLongClick = onLongClick,
              onLongClickLabel = if (onLongClick != null) "Actions" else null,
            )
          } else {
            Modifier
          },
        ).then(if (isSelected != null) Modifier.semantics { selected = isSelected } else Modifier)
        .padding(horizontal = if (plain) 6.dp else 10.dp, vertical = if (plain) 7.dp else 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    val shape = if (artwork == RowArtwork.ROUND) CircleShape else FrameRadius.PosterShape
    Box(
      Modifier
        .width(artwork.width)
        .aspectRatio(artwork.ratio)
        .posterSharedElement(sharedElementKey)
        .clip(shape)
        .background(colors.surfaceElevated),
    ) {
      if (imageUrl != null || localUri != null) {
        FrameAsyncImage(
          url = imageUrl,
          localUri = localUri,
          contentDescription = null,
          maxDimensionPx = 384,
          modifier = Modifier.fillMaxSize().alpha(if (dimmed) 0.45f else 1f),
          placeholderColor = colors.surfaceElevated,
          placeholderContent = { RowPlaceholder(placeholder) },
        )
      } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { RowPlaceholder(placeholder) }
      }
      if (watched) FrameWatchedBadge(Modifier.align(Alignment.TopEnd).padding(4.dp))
      if (progress != null && progress > 0f) {
        FrameProgressLine(progress, Modifier.align(Alignment.BottomCenter).padding(5.dp).fillMaxWidth())
      }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = if (dimmed) secondary else content,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      if (!supporting.isNullOrBlank()) {
        Text(supporting, style = MaterialTheme.typography.bodySmall, color = secondary, maxLines = supportingLines, overflow = TextOverflow.Ellipsis)
      }
      if (status != null) {
        com.a67med.frame.theme.FrameStatusLabel(status.first, status.second, Modifier.padding(top = 2.dp))
      }
    }
    if (trailing != null) trailing()
  }
}

@Composable
private fun RowPlaceholder(icon: AppIcon?) {
  if (icon == null) {
    FrameMark(Modifier.size(20.dp).alpha(0.8f))
  } else {
    Icon(icon, contentDescription = null, tint = FrameTheme.colors.textTertiary, modifier = Modifier.size(21.dp))
  }
}

/** A round play button at the end of a row or over a card. */
@Composable
fun FramePlayDot(
  onClick: () -> Unit,
  contentDescription: String,
  modifier: Modifier = Modifier,
  size: Dp = 44.dp,
  prominent: Boolean = false,
) {
  val colors = FrameTheme.colors
  com.a67med.frame.theme.FrameIconButton(
    onClick = onClick,
    icon = Icons.RoundedFilled.PlayArrow,
    contentDescription = contentDescription,
    modifier = modifier,
    size = size,
    iconSize = 17.dp,
    containerColor = if (prominent) colors.accent else colors.selectedCapsule,
    tint = if (prominent) colors.onAccent else colors.textPrimary,
  )
}
