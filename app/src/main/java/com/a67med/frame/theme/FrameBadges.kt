/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons

/**
 * What a poster says about itself. There are exactly two places: the end corner holds one state, the
 * start corner one fact about the files. Progress is a bar, never also a badge, and text such as year
 * or rating belongs under the poster.
 */
@Immutable
data class PosterBadges(
  val state: State? = null,
  val versions: Int = 1,
) {
  sealed interface State {
    data object Watched : State

    /** Episodes of a show not seen yet. */
    data class EpisodesLeft(val count: Int) : State

    data object New : State

    /** For titles found online: the user has this one. */
    data object Owned : State
  }

  companion object {
    val None = PosterBadges()

    /** Watched wins over everything; something started is no longer new. */
    fun forMovie(
      watched: Boolean,
      inProgress: Boolean,
      addedAt: Long,
      now: Long,
      versions: Int = 1,
    ): PosterBadges =
      PosterBadges(
        state =
          when {
            watched -> State.Watched
            !inProgress && isNew(addedAt, now) -> State.New
            else -> null
          },
        versions = versions,
      )

    /** A show counts what is left. One nobody started is "new" instead of listing every episode. */
    fun forShow(
      episodes: Int,
      watchedEpisodes: Int,
      started: Boolean,
      newestAddedAt: Long,
      now: Long,
    ): PosterBadges {
      val left = (episodes - watchedEpisodes).coerceAtLeast(0)
      return PosterBadges(
        state =
          when {
            episodes > 0 && left == 0 -> State.Watched
            started || watchedEpisodes > 0 -> State.EpisodesLeft(left)
            isNew(newestAddedAt, now) -> State.New
            else -> null
          },
      )
    }

    private fun isNew(
      addedAt: Long,
      now: Long,
    ) = now - addedAt in 0..NEW_FOR_MS

    private const val NEW_FOR_MS = 7L * 24 * 60 * 60 * 1000
  }
}

/** Draws [badges] and the progress bar over a poster. */
@Composable
fun BoxScope.FramePosterOverlay(
  badges: PosterBadges,
  progress: Float?,
) {
  val motion = frameMotion()
  if (badges.versions > 1) {
    FrameArtworkBadge(
      text = badges.versions.toString(),
      icon = Icons.RoundedFilled.Layers,
      description = "${badges.versions} versions",
      modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
    )
  }
  AnimatedVisibility(
    visible = badges.state != null,
    enter = motion.appear(),
    exit = motion.disappear(),
    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
  ) {
    when (val state = badges.state) {
      PosterBadges.State.Watched -> FrameWatchedBadge()
      is PosterBadges.State.EpisodesLeft ->
        FrameArtworkBadge(state.count.toString(), description = if (state.count == 1) "1 episode left" else "${state.count} episodes left")
      PosterBadges.State.New -> FrameArtworkBadge("New", emphasized = true)
      PosterBadges.State.Owned -> FrameArtworkBadge("Yours", icon = Icons.RoundedFilled.Check, description = "In your library")
      null -> {}
    }
  }
  if (progress != null && progress > 0f) {
    FrameProgressLine(progress, Modifier.align(Alignment.BottomCenter).padding(horizontal = 6.dp, vertical = 6.dp).fillMaxWidth())
  }
}

/** The mark for something watched to the end. Used the same way on posters, rows and episodes. */
@Composable
fun FrameWatchedBadge(modifier: Modifier = Modifier) {
  val colors = FrameTheme.colors
  Box(
    modifier = modifier.size(20.dp).clip(CircleShape).background(colors.accent),
    contentAlignment = Alignment.Center,
  ) {
    Icon(Icons.RoundedFilled.Check, contentDescription = "Watched", tint = colors.onAccent, modifier = Modifier.size(13.dp))
  }
}

/** A small label over artwork. It has its own dark ground, so it stays readable on any picture. */
@Composable
fun FrameArtworkBadge(
  text: String,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
  emphasized: Boolean = false,
  description: String? = null,
) {
  val colors = FrameTheme.colors
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(FrameRadius.Xs))
        .background(if (emphasized) colors.accent else Color.Black.copy(alpha = 0.74f))
        .heightIn(min = 20.dp)
        .widthIn(min = 20.dp)
        .padding(horizontal = 6.dp, vertical = 2.dp)
        .then(if (description != null) Modifier.clearAndSetSemantics { contentDescription = description } else Modifier),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
  ) {
    val content = if (emphasized) colors.onAccent else Color.White
    if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(11.dp))
    Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = content, maxLines = 1)
  }
}

/** How far something was watched. One shape for posters, rows, cards and headers. */
@Composable
fun FrameProgressLine(
  progress: Float,
  modifier: Modifier = Modifier,
  onArtwork: Boolean = true,
) {
  val colors = FrameTheme.colors
  val track = if (onArtwork) Color.White.copy(alpha = 0.34f) else colors.progressTrack
  val active = colors.progressActive
  val value = progress.coerceIn(0f, 1f)
  val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
  val percent = (value * 100).toInt()
  Box(
    modifier
      .height(3.dp)
      .clearAndSetSemantics { contentDescription = "$percent% watched" }
      .drawBehind {
        val radius = CornerRadius(size.height / 2f)
        drawRoundRect(track, cornerRadius = radius)
        val width = (size.width * value).coerceAtLeast(size.height)
        val start = if (rightToLeft) size.width - width else 0f
        drawRoundRect(active, topLeft = Offset(start, 0f), size = Size(width, size.height), cornerRadius = radius)
      },
  )
}

/** The tone of a [FrameStatusLabel]. Colour is never the only sign: the text says the same. */
enum class FrameTone { NEUTRAL, ACCENT, GOOD, WARNING, BAD }

/** A state written in words, for lists and panels rather than artwork. */
@Composable
fun FrameStatusLabel(
  text: String,
  tone: FrameTone,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val dot =
    when (tone) {
      FrameTone.NEUTRAL -> colors.textTertiary
      FrameTone.ACCENT -> colors.accent
      FrameTone.GOOD -> colors.success
      FrameTone.WARNING -> colors.warning
      FrameTone.BAD -> colors.error
    }
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
    Text(text, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, maxLines = 1)
  }
}
