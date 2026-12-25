/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.library.LibraryScanState
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameProgressLine
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import kotlin.math.absoluteValue

/** Tall on a phone, a banner on a tablet or in landscape. */
@Composable
internal fun heroHeight(topInset: Dp): Dp {
  val window = LocalWindowInfo.current.containerSize
  return with(LocalDensity.current) {
    val width = window.width.toDp()
    val height = window.height.toDp()
    val ideal = if (width >= 600.dp) minOf(height * 0.66f, 380.dp) else minOf(height * 0.56f, width * 1.16f)
    // Large text needs more room for the same words.
    ideal.coerceIn(280.dp * fontScale.coerceIn(1f, 1.5f), 500.dp) + topInset
  }
}

@Composable
internal fun HomeHero(
  items: List<HeroItem>,
  listState: LazyListState,
  topInset: Dp,
  onPlay: (HeroItem) -> Unit,
  onDetails: (HeroItem) -> Unit,
  onMenu: (HeroItem) -> Unit,
) {
  HeroPager(items, { it.key }, topInset) { item, offset ->
    val fraction = item.continueItem?.fraction ?: 0f
    HeroStage(
      imageUrl = FrameTmdbClient.backdropUrl(item.backdropPath, "w1280") ?: FrameTmdbClient.posterUrl(item.posterPath, "w780"),
      localUri = item.uri,
      reason = item.reason,
      title = item.title,
      facts = item.facts,
      overview = item.overview,
      progress = fraction,
      offset = offset,
      scrolled = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0 },
      topInset = topInset,
      onClick = { onDetails(item) },
      onLongClick = { onMenu(item) },
    ) {
      HeroPlayButton(if (fraction > 0f) "Resume" else "Play") { onPlay(item) }
      if (item.media != null) HeroDetailsButton { onDetails(item) }
    }
  }
}

/** Large artwork that can be swiped through. Home and Radar share it, so both pages open the same way. */
@Composable
internal fun <T> HeroPager(
  items: List<T>,
  keyOf: (T) -> Any,
  topInset: Dp,
  page: @Composable (item: T, offset: () -> Float) -> Unit,
) {
  val pager = rememberPagerState { items.size }
  Box(Modifier.fillMaxWidth().height(heroHeight(topInset))) {
    HorizontalPager(
      state = pager,
      key = { index -> items.getOrNull(index)?.let(keyOf) ?: index },
      beyondViewportPageCount = 1,
      modifier = Modifier.fillMaxSize(),
    ) { index ->
      items.getOrNull(index)?.let { item -> page(item) { (pager.currentPage - index) + pager.currentPageOffsetFraction } }
    }
    if (items.size > 1) HeroDots(pager, items.size, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
  }
}

@Composable
internal fun HeroPlayButton(
  label: String,
  onClick: () -> Unit,
) {
  FrameButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
    Icon(Icons.RoundedFilled.PlayArrow, null, Modifier.size(17.dp))
    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
internal fun HeroDetailsButton(onClick: () -> Unit) {
  FrameSecondaryButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
    Text("Details", style = MaterialTheme.typography.titleSmall)
  }
}

/** One page of a hero: artwork that fades into the page, with the words and buttons at its foot. */
@Composable
internal fun HeroStage(
  imageUrl: String?,
  reason: String?,
  title: String,
  facts: String,
  overview: String,
  /** How far this page is from the middle, in pages. Read while drawing, so swiping recomposes nothing. */
  offset: () -> Float,
  /** How far the page below was scrolled over the hero, in pixels. */
  scrolled: () -> Int,
  topInset: Dp,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  localUri: String? = null,
  progress: Float = 0f,
  buttons: @Composable RowScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  // The picture trails its page, which moves the other way in right-to-left layouts.
  val trail = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -0.28f else 0.28f
  Box(
    Modifier
      .fillMaxSize()
      .clipToBounds()
      .background(colors.surfaceSecondary)
      .combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClickLabel = "Details",
        onClick = onClick,
        onLongClickLabel = if (onLongClick != null) "Actions" else null,
        onLongClick = onLongClick,
      ),
  ) {
    FrameAsyncImage(
      url = imageUrl,
      localUri = localUri,
      contentDescription = null,
      placeholderColor = colors.surfaceSecondary,
      placeholderContent = { FrameMark(Modifier.size(44.dp)) },
      modifier =
        Modifier.fillMaxSize().graphicsLayer {
          if (motion.reduced) return@graphicsLayer
          translationX = offset() * size.width * trail
          translationY = scrolled() * 0.32f
        },
    )
    Box(
      Modifier.fillMaxSize().background(
        Brush.verticalGradient(
          0f to colors.background.copy(alpha = 0.52f),
          0.24f to Color.Transparent,
          0.5f to colors.background.copy(alpha = 0.46f),
          0.78f to colors.background.copy(alpha = 0.86f),
          1f to colors.background,
        ),
      ),
    )
    Column(
      Modifier
        .align(Alignment.BottomStart)
        .padding(start = 20.dp, end = 20.dp, top = topInset + 60.dp, bottom = 28.dp)
        .widthIn(max = 520.dp)
        .graphicsLayer { alpha = if (motion.reduced) 1f else (1f - offset().absoluteValue * 1.5f).coerceIn(0f, 1f) },
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (reason != null) {
        // Not in the accent color, which can vanish on a picture of the same color.
        Text(reason, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Text(
        title,
        style = MaterialTheme.typography.headlineLarge,
        fontFamily = fontFamilyForText(title),
        fontWeight = FontWeight.SemiBold,
        color = colors.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
      )
      if (facts.isNotBlank()) {
        Text(facts, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      if (overview.isNotBlank()) {
        Text(
          overview,
          style = MaterialTheme.typography.bodyMedium,
          color = colors.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          // Measured last, with what the other lines and the buttons leave over.
          modifier = Modifier.weight(1f, fill = false).goneUnlessItFits(),
        )
      }
      if (progress > 0f) FrameProgressLine(progress, Modifier.fillMaxWidth().padding(top = 6.dp))
      Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = buttons)
    }
  }
}

/** Takes no room at all when there is too little of it, instead of showing a cut line of text. */
private fun Modifier.goneUnlessItFits(): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    if (placeable.height > constraints.maxHeight) layout(0, 0) {} else layout(placeable.width, placeable.height) { placeable.place(0, 0) }
  }

@Composable
private fun HeroDots(
  pager: PagerState,
  count: Int,
  modifier: Modifier,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  Row(
    modifier.clearAndSetSemantics { contentDescription = "Suggestion ${pager.currentPage + 1} of $count" },
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    repeat(count) { page ->
      val selected = pager.currentPage == page
      val width by animateDpAsState(if (selected) 18.dp else 6.dp, motion.settle(), label = "heroDot")
      val color by animateColorAsState(if (selected) colors.textPrimary else colors.textPrimary.copy(alpha = 0.3f), motion.fade(), label = "heroDotColor")
      Box(Modifier.width(width).height(6.dp).clip(CircleShape).background(color))
    }
  }
}

/** Stands where the hero will be: while a first scan runs, or until there is something to show. */
@Composable
internal fun HomeWelcome(
  scan: LibraryScanState,
  hasFolders: Boolean,
  topInset: Dp,
  onManageFolders: () -> Unit,
) {
  val colors = FrameTheme.colors
  Column(
    Modifier
      .fillMaxWidth()
      .background(Brush.verticalGradient(listOf(colors.surfaceSecondary, colors.background)))
      .padding(start = 20.dp, end = 20.dp, top = topInset + 88.dp, bottom = 20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      when {
        scan.isScanning -> "Looking through your folders"
        hasFolders -> "Nothing to watch yet"
        else -> "Bring your films together"
      },
      style = MaterialTheme.typography.headlineMedium,
      fontWeight = FontWeight.SemiBold,
      color = colors.textPrimary,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      when {
        scan.isScanning -> scan.statusMessage.orEmpty().ifBlank { "Your movies and shows appear here as they are found." }
        hasFolders -> "Frame found no videos in your folders. Add another folder, or check the ones you chose."
        else -> "Choose the folders with your movies and shows. Everything stays on this device."
      },
      style = MaterialTheme.typography.bodyLarge,
      color = colors.textSecondary,
      modifier = Modifier.widthIn(max = 460.dp),
    )
    if (scan.isScanning) {
      val progress = scan.progress
      if (progress != null) {
        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(top = 8.dp).clip(CircleShape), colors.accent, colors.progressTrack)
      } else {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp).clip(CircleShape), colors.accent, colors.progressTrack)
      }
    } else {
      FrameButton(onClick = onManageFolders, modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) {
        Icon(Icons.RoundedFilled.FolderOpen, null, Modifier.size(18.dp))
        Text(if (hasFolders) "Manage folders" else "Choose folders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}
