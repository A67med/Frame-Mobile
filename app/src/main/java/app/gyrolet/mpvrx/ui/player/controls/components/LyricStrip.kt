/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player.controls.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.domain.lyrics.LyricsSourceType
import app.gyrolet.mpvrx.domain.lyrics.SyncedLine
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import kotlin.math.roundToInt

/** The row below the title keeps this height whatever it says, so that nothing around it ever moves. */
private val LyricRowHeight = 36.sp

/** How long a line counts as sung when the lyrics do not say when it ends. */
private const val LONGEST_LINE_MS = 8_000L

/** The words being sung, below the title of the song. A tap opens the lyrics. */
@Composable
fun LyricStrip(
  viewModel: PlayerViewModel,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val precisePosition by viewModel.precisePosition.collectAsState()
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val speed by PlaybackSession.propFloat["speed"].collectAsState()
  val positionMs = rememberSmoothedPositionMs((precisePosition * 1000).toLong() + state.syncOffsetMs, paused == false, speed ?: 1f)
  val motion = frameMotion()

  LyricRow(onClick, opens = Icons.RoundedFilled.ChevronRight, modifier) {
    AnimatedContent(
      targetState = stripContent(state),
      transitionSpec = {
        if (motion.reduced) {
          motion.swap()
        } else {
          val rise = tween<IntOffset>(300, easing = FastOutSlowInEasing)
          (fadeIn(tween(300, easing = FastOutSlowInEasing)) + slideInVertically(rise) { (it * 0.4f).toInt() })
            .togetherWith(fadeOut(tween(280, easing = FastOutSlowInEasing)) + slideOutVertically(rise) { -(it * 0.4f).toInt() })
            .using(SizeTransform(clip = false))
        }
      },
      contentAlignment = Alignment.CenterStart,
      label = "lyricStrip",
      modifier = Modifier.weight(1f),
    ) { content ->
      when (content) {
        is StripContent.Sung -> SungLine(content.line, content.nextLineMs, positionMs)
        is StripContent.Note -> LyricNote(stringResource(content.text), content.icon, isWorking = content.icon == null)
      }
    }
  }
}

/** Who supplied the lyrics that are in view. A tap offers the other sources. */
@Composable
fun LyricsSourceLine(
  viewModel: PlayerViewModel,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val provider = state.onlineProvider?.takeIf { state.selectedSource == LyricsSourceType.ONLINE && state.lyrics?.isValid() == true }
  LyricRow(onClick, opens = Icons.RoundedFilled.ArrowDropDown, modifier) {
    LyricNote(
      text =
        when {
          state.isLoading -> stringResource(R.string.lyrics_loading)
          provider != null -> stringResource(R.string.lyrics_by, provider.label)
          else -> stringResource(R.string.lyrics_provider_sheet_title)
        },
      isWorking = state.isLoading,
      modifier = Modifier.weight(1f, fill = false),
    )
  }
}

private sealed interface StripContent {
  data class Sung(
    val line: SyncedLine,
    val nextLineMs: Long?,
  ) : StripContent

  /** Without an icon it is work in progress. */
  data class Note(
    @param:StringRes val text: Int,
    val icon: AppIcon?,
  ) : StripContent
}

private fun stripContent(state: PlayerViewModel.LyricsUiState): StripContent {
  val lines = state.lyrics?.synced.orEmpty()
  val line = lines.getOrNull(state.activeLineIndex)
  return when {
    state.isLoading -> StripContent.Note(R.string.lyrics_loading, icon = null)
    line != null && !line.isInstrumental() -> StripContent.Sung(line, lines.getOrNull(state.activeLineIndex + 1)?.time?.toLong())
    lines.isNotEmpty() -> StripContent.Note(R.string.instrumental, Icons.RoundedFilled.Audiotrack)
    !state.lyrics?.plain.isNullOrEmpty() -> StripContent.Note(R.string.player_lyrics_title, Icons.RoundedFilled.Lyrics)
    else -> StripContent.Note(R.string.lyrics_none, Icons.RoundedFilled.Lyrics)
  }
}

private fun SyncedLine.isInstrumental(): Boolean =
  line.isBlank() || line.trim().removeSurrounding("[", "]").equals("instrumental", ignoreCase = true)

@Composable
private fun LyricRow(
  onClick: () -> Unit,
  opens: AppIcon,
  modifier: Modifier,
  content: @Composable RowScope.() -> Unit,
) {
  Row(
    modifier
      .fillMaxWidth()
      .height(with(LocalDensity.current) { LyricRowHeight.toDp() })
      .clip(RoundedCornerShape(FrameRadius.Sm))
      .clickable(role = Role.Button, onClick = onClick),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    content()
    Icon(opens, contentDescription = null, tint = FrameTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
  }
}

@Composable
private fun LyricNote(
  text: String,
  icon: AppIcon? = null,
  isWorking: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Row(
    modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    when {
      isWorking -> CircularProgressIndicator(Modifier.size(14.dp), color = colors.accent, strokeWidth = 2.dp)
      icon != null -> Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
      fontFamily = fontFamilyForText(text),
      color = colors.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
  }
}

/** One line that fills with color as it is sung and scrolls along when it is wider than the screen. */
@Composable
private fun SungLine(
  line: SyncedLine,
  nextLineMs: Long?,
  positionMs: State<Long>,
) {
  val text = line.line.trim()
  val words = line.words.orEmpty()
  val isRtl = remember(text) { text.hasRtlDirection() }
  val startMs = line.time.toLong()
  val endMs = nextLineMs?.takeIf { it > startMs } ?: (startMs + LONGEST_LINE_MS)
  val sweepEndMs =
    if (words.isEmpty()) {
      endMs
    } else {
      lyricWordEndTime(words, words.lastIndex, line.endTime?.toLong(), nextLineMs?.coerceAtMost(startMs + LONGEST_LINE_MS))
    }
  val spans = remember(text, words, sweepEndMs) { lyricWordSpans(text, words, sweepEndMs) }
  val scroll = rememberScrollState()
  val layout = remember(text) { mutableStateOf<TextLayoutResult?>(null) }

  LaunchedEffect(line, endMs, spans, isRtl) {
    snapshotFlow {
      val hidden = scroll.maxValue
      val width = scroll.viewportSize
      if (hidden <= 0 || hidden == Int.MAX_VALUE || width <= 0) return@snapshotFlow 0
      val measured = layout.value
      val sungTo =
        when {
          words.isEmpty() -> (hidden + width) * ((positionMs.value - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
          measured == null || spans.isEmpty() -> 0f
          else -> {
            val x = lyricSweepX(measured, lyricCharacterPosition(text.length, spans, positionMs.value), isRtl)
            if (isRtl) measured.size.width - x else x
          }
        }
      (sungTo - width * 0.65f).roundToInt().coerceIn(0, hidden)
    }.collect(scroll::scrollTo)
  }

  val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
  val sung = FrameTheme.colors.textPrimary
  // Lined up with the title above, which side a script starts on aside.
  val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
  val scrolling = Modifier.fillMaxWidth().horizontalScroll(scroll, enabled = false)
  CompositionLocalProvider(LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
    if (words.isEmpty()) {
      Text(
        text = text,
        style = style,
        fontFamily = fontFamilyForText(text),
        color = sung,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        textAlign = side,
        modifier = scrolling,
      )
    } else {
      SweepingLyricText(
        text = text,
        words = words,
        endTimeMs = sweepEndMs,
        positionMs = positionMs,
        activeColor = sung,
        inactiveColor = sung.copy(alpha = 0.42f),
        fontSize = 15.sp,
        textAlign = side,
        style = style,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { layout.value = it },
        modifier = scrolling,
      )
    }
  }
}
