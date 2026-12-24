/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** One column of a chart. [description] says the whole of it in words: "24 titles from the 1990s". */
@Immutable
data class ChartEntry(
  val label: String,
  val value: Float,
  val description: String,
)

/**
 * Steps of one hue for parts that have an order, from most to least. Checked against the panel ground
 * of all three themes: every step stands apart from the next, and the last from the ground.
 */
fun FrameColors.chartStep(step: Int): Color {
  val strength = floatArrayOf(1f, 0.74f, 0.52f, 0.33f)
  return accent.copy(alpha = strength[step.coerceIn(0, strength.lastIndex)]).compositeOver(surfacePanel)
}

/**
 * Columns on one baseline. The line above says what the chart shows, or, once a column is touched,
 * what that column stands for; it keeps its place, so nothing moves.
 */
@Composable
fun FrameColumnChart(
  entries: List<ChartEntry>,
  summary: String,
  modifier: Modifier = Modifier,
  height: Dp = 112.dp,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
  val highest = entries.maxOfOrNull { it.value }?.coerceAtLeast(1f) ?: 1f
  val labelEvery = (entries.size + 5) / 6
  var selected by rememberSaveable(entries.size) { mutableIntStateOf(-1) }
  var grown by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) { grown = true }

  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    AnimatedContent(entries.getOrNull(selected)?.description ?: summary, transitionSpec = { motion.swap() }, label = "chartLine") { line ->
      Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, minLines = 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Column {
      Row(
        Modifier
          .fillMaxWidth()
          .height(height)
          .pointerInput(entries.size, rightToLeft) {
            detectHorizontalDragGestures { change, _ ->
              val slot = (change.position.x / size.width * entries.size).toInt().coerceIn(0, entries.lastIndex)
              selected = if (rightToLeft) entries.lastIndex - slot else slot
              change.consume()
            }
          },
      ) {
        entries.forEachIndexed { index, entry ->
          val share by animateFloatAsState(if (grown) entry.value / highest else 0f, motion.settle(), label = "column")
          val color by animateColorAsState(
            if (selected == -1 || selected == index) colors.accent else colors.chartStep(3),
            motion.fade(),
            label = "columnColor",
          )
          Box(
            Modifier
              .weight(1f)
              .fillMaxHeight()
              .clickable(remember { MutableInteractionSource() }, indication = null) { selected = if (selected == index) -1 else index }
              .semantics { contentDescription = entry.description },
            contentAlignment = Alignment.BottomCenter,
          ) {
            if (entry.value > 0f) {
              Box(
                Modifier
                  .padding(horizontal = 2.dp)
                  .widthIn(max = 24.dp)
                  .fillMaxWidth()
                  .fillMaxHeight(share.coerceIn(0.02f, 1f))
                  .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                  .background(color),
              )
            }
          }
        }
      }
      FrameDivider()
      Row(Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics {}) {
        entries.forEachIndexed { index, entry ->
          Text(
            // Counted from the end: the newest or highest column always keeps its label.
            if ((entries.lastIndex - index) % labelEvery == 0) entry.label else "",
            style = MaterialTheme.typography.labelSmall,
            color = if (selected == index) colors.textPrimary else colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

/** One bar of a ranking: a name, its figure, and a bar that all share one scale. */
@Composable
fun FrameBarRow(
  label: String,
  figure: String,
  /** Of the longest bar. */
  share: Float,
  modifier: Modifier = Modifier,
  supporting: String? = null,
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
) {
  val colors = FrameTheme.colors
  Column(
    modifier
      .fillMaxWidth()
      .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
      .heightIn(min = if (onClick != null) FrameSizes.TouchTarget else 0.dp)
      .padding(horizontal = 16.dp, vertical = 7.dp)
      .semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
  ) {
    FigureLine(label, figure)
    GrowingBar(share, track = null)
    if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
  }
}

/** How much of one whole is done: the fill against its own track. */
@Composable
fun FrameMeterRow(
  label: String,
  figure: String,
  share: Float,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp).semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    FigureLine(label, figure)
    GrowingBar(share, track = FrameTheme.colors.progressTrack)
  }
}

@Composable
private fun FigureLine(
  label: String,
  figure: String,
) {
  val colors = FrameTheme.colors
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
    Text(figure, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.textSecondary, maxLines = 1, modifier = Modifier.alignByBaseline())
  }
}

@Composable
private fun GrowingBar(
  share: Float,
  track: Color?,
) {
  val colors = FrameTheme.colors
  var grown by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) { grown = true }
  val width by animateFloatAsState(if (grown) share.coerceIn(0f, 1f) else 0f, frameMotion().settle(), label = "bar")
  Box(
    Modifier
      .fillMaxWidth()
      .height(6.dp)
      .then(if (track != null) Modifier.clip(CircleShape).background(track) else Modifier),
  ) {
    if (share > 0f) {
      Box(
        Modifier
          .fillMaxWidth(width.coerceIn(0.012f, 1f))
          .fillMaxHeight()
          .clip(if (track != null) CircleShape else RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
          .background(colors.accent),
      )
    }
  }
}

/** One part of a whole in a [FrameSplitBar]. A null [step] marks what is not known. */
@Immutable
data class ChartPart(
  val label: String,
  val figure: String,
  val share: Float,
  val step: Int?,
)

/** How one whole splits up. The rows below name every part and give its figure, so the bar has no text. */
@Composable
fun FrameSplitBar(
  parts: List<ChartPart>,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors

  fun colorOf(part: ChartPart) = part.step?.let(colors::chartStep) ?: colors.borderSubtle

  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      Modifier.fillMaxWidth().padding(bottom = 6.dp).height(8.dp).clip(CircleShape).clearAndSetSemantics {},
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      for (part in parts) if (part.share > 0f) Box(Modifier.weight(part.share.coerceAtLeast(0.008f)).fillMaxHeight().background(colorOf(part)))
    }
    for (part in parts) {
      Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(colorOf(part)))
        Text(part.label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
        Text(part.figure, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.textSecondary)
      }
    }
  }
}
