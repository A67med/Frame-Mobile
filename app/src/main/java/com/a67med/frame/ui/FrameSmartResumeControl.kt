/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Reversible Morphing Smart Resume Control.
 */

package com.a67med.frame.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.library.ResumableCandidate
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.widget.FrameVideoWidgetSelector
import kotlin.math.roundToInt

/**
 * Full-screen overlay hosting both the synchronized dimmed scrim and the unified
 * morphing Smart Resume button <-> chooser surface.
 *
 * Driven by a single continuous [morphProgress] (0f = floating button, 1f = expanded menu)
 * so opening, closing, and mid-flight interruptions reverse cleanly without popping or
 * rectangular clipping artifacts.
 */
@Composable
internal fun FrameSmartResumeOverlay(
  visible: Boolean,
  candidates: List<ResumableCandidate>,
  expanded: Boolean,
  buttonExtended: Boolean,
  onResumeButtonClick: () -> Unit,
  onDismissMenu: () -> Unit,
  onSelectCandidate: (ResumableCandidate) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val isMenuOpen = visible && expanded && candidates.size > 1

  // Keep the latest multi-item snapshot alive while collapsing so dismissal never flashes empty.
  var displayCandidates by remember { mutableStateOf(candidates) }
  LaunchedEffect(candidates, isMenuOpen) {
    if (candidates.isNotEmpty() && (isMenuOpen || candidates.size > 1 || displayCandidates.isEmpty())) {
      displayCandidates = candidates
    }
  }

  val morphProgress by animateFloatAsState(
    targetValue = if (isMenuOpen) 1f else 0f,
    animationSpec =
      if (reduceMotion) {
        snap()
      } else {
        spring(
          dampingRatio = 1f,
          stiffness = 440f,
          visibilityThreshold = 0.002f,
        )
      },
    label = "smart_resume_morph_progress",
  )

  val fabExpandFraction by animateFloatAsState(
    targetValue = if (buttonExtended) 1f else 0f,
    animationSpec =
      if (reduceMotion) {
        snap()
      } else {
        spring(
          dampingRatio = 1f,
          stiffness = 520f,
        )
      },
    label = "smart_resume_fab_expand",
  )

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val maxMenuWidth = (maxWidth - 32.dp).coerceIn(264.dp, 336.dp)
    val maxMenuHeight = (maxHeight * 0.56f).coerceIn(240.dp, 380.dp)

    // Synchronized backdrop scrim driven directly by morphProgress.
    if (morphProgress > 0.003f) {
      val scrimInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = morphProgress }
            .background(Color.Black.copy(alpha = 0.46f))
            .then(
              if (isMenuOpen) {
                Modifier.clickable(
                  interactionSource = scrimInteraction,
                  indication = null,
                  onClick = onDismissMenu,
                )
              } else {
                Modifier
              },
            ),
      )
    }

    AnimatedVisibility(
      visible = visible || morphProgress > 0.003f,
      enter =
        if (reduceMotion) {
          EnterTransition.None
        } else {
          fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(200))
        },
      exit =
        if (reduceMotion) {
          ExitTransition.None
        } else {
          fadeOut(tween(140)) + scaleOut(targetScale = 0.88f, animationSpec = tween(160))
        },
      modifier =
        Modifier
          .align(Alignment.BottomEnd)
          .frameFloatingButtonPlacement(),
    ) {
      SmartResumeMorphingSurface(
        candidates = if (candidates.size > 1) candidates else displayCandidates,
        totalResumableCount = candidates.size,
        isMenuOpen = isMenuOpen,
        morphProgress = morphProgress,
        fabExpandFraction = fabExpandFraction,
        maxMenuWidth = maxMenuWidth,
        maxMenuHeight = maxMenuHeight,
        reduceMotion = reduceMotion,
        onResumeButtonClick = onResumeButtonClick,
        onDismissMenu = onDismissMenu,
        onSelectCandidate = onSelectCandidate,
      )
    }
  }
}

@Composable
private fun SmartResumeMorphingSurface(
  candidates: List<ResumableCandidate>,
  totalResumableCount: Int,
  isMenuOpen: Boolean,
  morphProgress: Float,
  fabExpandFraction: Float,
  maxMenuWidth: androidx.compose.ui.unit.Dp,
  maxMenuHeight: androidx.compose.ui.unit.Dp,
  reduceMotion: Boolean,
  onResumeButtonClick: () -> Unit,
  onDismissMenu: () -> Unit,
  onSelectCandidate: (ResumableCandidate) -> Unit,
) {
  val frameColors = FrameTheme.colors
  val density = LocalDensity.current
  val buttonInteraction = remember { MutableInteractionSource() }
  val cornerRadius = lerp(FrameFloatingButtonDefaults.CornerRadius, 22.dp, morphProgress)
  val elevation = lerp(FrameFloatingButtonDefaults.ShadowElevation, 10.dp, morphProgress)
  val shape = RoundedCornerShape(cornerRadius)
  val showMenuLayer = isMenuOpen || morphProgress > 0.005f
  val buttonAlpha = (1f - morphProgress / 0.34f).coerceIn(0f, 1f)
  val menuAlpha = ((morphProgress - 0.18f) / 0.82f).coerceIn(0f, 1f)
  val menuSlidePx = with(density) { (1f - morphProgress) * 10.dp.toPx() }
  val menuWidthPx = with(density) { maxMenuWidth.roundToPx() }
  val menuMaxHeightPx = with(density) { maxMenuHeight.roundToPx() }
  val buttonHeightPx = with(density) { FrameFloatingButtonDefaults.Height.roundToPx() }
  val buttonAccessibilityLabel =
    if (totalResumableCount > 1) {
      "Resume, $totalResumableCount unfinished movies"
    } else {
      "Resume"
    }

  Surface(
    shape = shape,
    color = frameColors.surfacePanel,
    contentColor = frameColors.textPrimary,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    shadowElevation = elevation,
    modifier =
      Modifier
        .appPressFeedback(
          interactionSource = buttonInteraction,
          enabled = !isMenuOpen && morphProgress < 0.05f,
          pressedScale = 0.94f,
          reduceMotion = reduceMotion,
        )
        .then(
          if (!isMenuOpen && morphProgress < 0.15f) {
            Modifier.semantics(mergeDescendants = true) {
              contentDescription = buttonAccessibilityLabel
              role = Role.Button
            }
          } else {
            Modifier
          },
        ),
  ) {
    Layout(
      modifier = Modifier.clip(shape),
      content = {
        // Slot 0: Floating Resume pill/circle button content
        Box(
          modifier =
            Modifier
              .graphicsLayer {
                alpha = buttonAlpha
                val s = 1f - 0.06f * morphProgress
                scaleX = s
                scaleY = s
              }
              .then(
                if (!isMenuOpen && morphProgress < 0.15f) {
                  Modifier.clickable(
                    interactionSource = buttonInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onResumeButtonClick,
                  )
                } else {
                  Modifier
                },
              ),
          contentAlignment = Alignment.CenterStart,
        ) {
          FrameFloatingButtonInnerContent(
            icon = Icons.RoundedFilled.PlayArrow,
            label = "Resume",
            expandFraction = fabExpandFraction,
            iconTint = frameColors.textPrimary,
            textColor = frameColors.textPrimary,
          )
        }

        // Slot 1: Existing Resume selection menu (unchanged content & visual hierarchy)
        if (showMenuLayer) {
          Column(
            modifier =
              Modifier
                .width(maxMenuWidth)
                .padding(vertical = 10.dp)
                .graphicsLayer {
                  alpha = menuAlpha
                  translationY = menuSlidePx
                },
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, bottom = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.PlayArrow,
                  contentDescription = null,
                  tint = frameColors.accent,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Resume",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.textPrimary,
                )
                Surface(
                  shape = CircleShape,
                  color = frameColors.selectedCapsule,
                ) {
                  Text(
                    text = candidates.size.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = frameColors.textSecondary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                  )
                }
              }
              IconButton(
                onClick = { if (isMenuOpen) onDismissMenu() },
                enabled = isMenuOpen,
                modifier = Modifier.size(44.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Close,
                  contentDescription = "Close resume list",
                  tint = frameColors.textSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            HorizontalDivider(color = frameColors.divider)

            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(candidates, key = { it.progress.mediaKey }) { candidate ->
                SmartResumeCandidateRow(
                  candidate = candidate,
                  enabled = isMenuOpen,
                  onClick = { if (isMenuOpen) onSelectCandidate(candidate) },
                )
              }
            }
          }
        }
      },
    ) { measurables, constraints ->
      val safeMaxH = menuMaxHeightPx.coerceAtMost(constraints.maxHeight).coerceAtLeast(0)
      val safeBtnH = buttonHeightPx.coerceAtMost(safeMaxH)
      val safeMaxW = constraints.maxWidth.coerceAtLeast(0)
      val safeBtnMinW = buttonHeightPx.coerceAtMost(safeMaxW)
      val buttonPlaceable =
        measurables[0].measure(
          Constraints(
            minWidth = safeBtnMinW,
            maxWidth = safeMaxW.coerceAtLeast(safeBtnMinW),
            minHeight = safeBtnH,
            maxHeight = safeBtnH,
          ),
        )
      val menuPlaceable =
        if (measurables.size > 1) {
          val safeMenuW = menuWidthPx.coerceAtMost(safeMaxW).coerceAtLeast(0)
          measurables[1].measure(
            Constraints(
              minWidth = safeMenuW,
              maxWidth = safeMenuW,
              minHeight = safeBtnH,
              maxHeight = safeMaxH,
            ),
          )
        } else {
          null
        }

      val targetW = menuPlaceable?.width ?: buttonPlaceable.width
      val targetH = menuPlaceable?.height ?: buttonPlaceable.height
      val currentW =
        (buttonPlaceable.width + (targetW - buttonPlaceable.width) * morphProgress)
          .roundToInt()
          .coerceAtLeast(buttonPlaceable.width)
      val currentH =
        (buttonPlaceable.height + (targetH - buttonPlaceable.height) * morphProgress)
          .roundToInt()
          .coerceAtLeast(buttonPlaceable.height)

      layout(currentW, currentH) {
        if (menuPlaceable != null && menuAlpha > 0.005f) {
          menuPlaceable.placeRelative(x = 0, y = 0)
        }
        if (buttonAlpha > 0.005f) {
          buttonPlaceable.placeRelative(
            x = currentW - buttonPlaceable.width,
            y = currentH - buttonPlaceable.height,
          )
        }
      }
    }
  }
}

@Composable
private fun SmartResumeCandidateRow(
  candidate: ResumableCandidate,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val entry = candidate.progress
  val media = candidate.media
  val title = media?.title?.takeIf(String::isNotBlank) ?: entry.title
  val posterPath = media?.posterPath ?: entry.posterPath
  val progress = entry.posterProgress()
  val remainingText = FrameVideoWidgetSelector.formatRemainingTime(entry.positionMs, entry.durationMs)
  val progressPercent = FrameVideoWidgetSelector.computeProgressPercent(entry.positionMs, entry.durationMs)
  val subtitle =
    when {
      remainingText.isNotBlank() -> remainingText
      progressPercent > 0 -> "$progressPercent% watched"
      else -> "In progress"
    }

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(14.dp),
    color = frameColors.surfaceSecondary,
    border = BorderStroke(1.dp, frameColors.borderSubtle.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(posterPath, "w154") ?: FrameTmdbClient.backdropUrl(entry.backdropPath, "w300"),
        localUri = candidate.resolvedUri,
        contentDescription = title,
        modifier = Modifier.width(38.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(7.dp)),
        placeholderContent = { FrameMark(Modifier.size(18.dp)) },
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = frameColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = frameColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (progress != null && progress > 0f) {
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
            color = frameColors.progressActive,
            trackColor = frameColors.progressTrack,
          )
        }
      }
      Box(
        modifier =
          Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(frameColors.selectedCapsule),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PlayArrow,
          contentDescription = "Resume $title",
          tint = frameColors.accent,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}
