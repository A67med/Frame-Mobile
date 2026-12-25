/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player.controls.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.domain.lyrics.LyricsSourceType
import app.gyrolet.mpvrx.domain.lyrics.SyncedLine
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameLoadingState
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.ui.FrameEmptyState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive

private const val BACKING_LEAD_IN_MS = 120L
private const val BACKING_TAIL_MS = 350L
private const val LEAD_DONE_GRACE_MS = 150L

/** Lyrics fade out over this much of the page at the top and at the bottom. */
private val LyricsFade = 96.dp

/** What the source chips take up; lines are gone before they reach them. */
private val LyricsChipsHeight = 48.dp

@Composable
fun LyricsView(
  viewModel: PlayerViewModel,
  modifier: Modifier = Modifier,
  isLyricsFullscreen: Boolean = false,
  onTap: (() -> Unit)? = null,
) {
  val state by viewModel.lyricsUiState.collectAsState()
  val precisePosition by viewModel.precisePosition.collectAsState()
  val listState = rememberLazyListState()
  val density = LocalDensity.current
  var lyricsViewportPx by remember { mutableIntStateOf(0) }

  val currentPosMs =
    remember(precisePosition, state.syncOffsetMs) {
      (precisePosition * 1000).toLong() + state.syncOffsetMs
    }
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val playbackSpeed by PlaybackSession.propFloat["speed"].collectAsState()
  // Position polls arrive every 50-500ms; per-letter animation needs a per-frame clock.
  val smoothPositionMs = rememberSmoothedPositionMs(currentPosMs, paused == false, playbackSpeed ?: 1f)

  // Yield auto-scrolling while the user manually scrolls through lyrics.
  var userManualScrollUntilMs by remember { mutableLongStateOf(0L) }
  LaunchedEffect(listState.isScrollInProgress) {
    if (listState.isScrollInProgress) {
      userManualScrollUntilMs = android.os.SystemClock.uptimeMillis() + 4_500L
    }
  }

  // Keep the active lyric centered without snapping as playback advances.
  LaunchedEffect(state.activeLineIndex, isLyricsFullscreen, lyricsViewportPx, state.lyrics) {
    val target = state.activeLineIndex
    val syncedLineCount = state.lyrics?.synced?.size ?: 0
    if (target !in 0 until syncedLineCount || lyricsViewportPx <= 0) return@LaunchedEffect
    if (listState.isScrollInProgress || android.os.SystemClock.uptimeMillis() < userManualScrollUntilMs) {
      return@LaunchedEffect
    }
    try {
      withFrameNanos {}
      var item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
      if (item == null) {
        val layoutInfo = listState.layoutInfo
        val viewportCenter =
          (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
        val estimatedItemHeight =
          layoutInfo.visibleItemsInfo
            .map { it.size }
            .average()
            .takeIf(Double::isFinite)
            ?.toInt()
            ?: with(density) { 48.dp.roundToPx() }
        val centeredOffset = (estimatedItemHeight / 2f - viewportCenter).roundToInt()
        listState.animateScrollToItem(target, scrollOffset = centeredOffset)
        item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
      }

      item?.let { targetItem ->
        val layoutInfo = listState.layoutInfo
        val viewportCenter =
          (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
        val itemCenter = targetItem.offset + targetItem.size / 2f
        val centerDelta = itemCenter - viewportCenter
        if (kotlin.math.abs(centerDelta) > 0.5f) {
          listState.animateScrollBy(
            centerDelta,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessLow),
          )
        }
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      // Lyrics can be replaced while a target line is being laid out.
    }
  }

  val hasEmbedded = state.embeddedLyrics != null && state.embeddedLyrics?.isValid() == true
  val hasLyrics = state.lyrics?.let { !it.synced.isNullOrEmpty() || !it.plain.isNullOrEmpty() } == true
  val frameColors = FrameTheme.colors
  val motion = frameMotion()
  val chipsRoom by animateDpAsState(
    targetValue = if (hasEmbedded && !isLyricsFullscreen) LyricsChipsHeight else 0.dp,
    animationSpec = motion.settle(),
    label = "lyricsChipsRoom",
  )

  Surface(
    modifier =
      modifier
        .fillMaxSize()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
        ) { onTap?.invoke() },
    color = Color.Transparent,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      // Lyrics run edge to edge so they fill the sections the source chips and the
      // action footer used to reserve; those controls float above the text instead.
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .onSizeChanged { lyricsViewportPx = it.height }
            .then(if (hasLyrics) Modifier.lyricsEdgeFade { chipsRoom } else Modifier),
        contentAlignment = Alignment.Center,
      ) {
        val activeLyrics = state.lyrics
        when {
          state.isLoading && activeLyrics == null -> {
            FrameLoadingState(stringResource(R.string.lyrics_loading))
          }

          activeLyrics != null && !activeLyrics.synced.isNullOrEmpty() -> {
            val centerPadding = with(density) { (lyricsViewportPx / 2f).toDp() }
            // A duet puts the answering singer on the opposite edge; a solo song stays centred.
            val hasDuet = remember(activeLyrics) { activeLyrics.synced.any { it.alignEnd } }
            // Every line is laid out in one size and the sung one only scaled, so that the others never move.
            val lineStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 33.sp)
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(vertical = centerPadding),
            ) {
              itemsIndexed(
                items = activeLyrics.synced,
                key = { index, line -> "${line.time}_$index" },
                contentType = { _, _ -> "lyric_synced_line" },
              ) { index, line ->
                val isPrimaryLine = index == state.activeLineIndex
                // Voices overlap: a line whose words are still being sung stays lit
                // after the next one has taken over the cursor.
                val stillSinging by remember(line) {
                  derivedStateOf {
                    val end = line.endTime
                    end != null &&
                      !line.words.isNullOrEmpty() &&
                      smoothPositionMs.value in line.time.toLong() until end.toLong()
                  }
                }
                val isActiveLine = isPrimaryLine || stillSinging
                // The backing voice shows only while it is itself being sung (a short
                // lead-in and tail keep it from flickering at the edges).
                val backingSinging by remember(line) {
                  derivedStateOf {
                    val backing = line.background ?: return@derivedStateOf false
                    val start = backing.time.toLong() - BACKING_LEAD_IN_MS
                    val end =
                      (backing.endTime ?: line.endTime)?.toLong()?.plus(BACKING_TAIL_MS)
                        ?: (backing.time.toLong() + 3_000L)
                    smoothPositionMs.value in start until end
                  }
                }
                // Once the lead has finished and the backing voice carries on, the lead
                // stops being lit even though it still owns the line cursor.
                val leadFinished by remember(line) {
                  derivedStateOf {
                    val end = line.endTime
                    end != null &&
                      !line.words.isNullOrEmpty() &&
                      smoothPositionMs.value >= end.toLong() + LEAD_DONE_GRACE_MS
                  }
                }
                val leadLit = isActiveLine && !(leadFinished && line.background != null && backingSinging)
                val rowAlignment: Alignment.Horizontal =
                  when {
                    !hasDuet -> Alignment.CenterHorizontally
                    line.alignEnd -> Alignment.End
                    else -> Alignment.Start
                  }
                val rowTextAlign =
                  when {
                    !hasDuet -> TextAlign.Center
                    line.alignEnd -> TextAlign.End
                    else -> TextAlign.Start
                  }
                val ogText = remember(line.line) { line.line.trim() }
                val isBlankLine = ogText.isBlank()
                val displayText = if (isBlankLine) ". . ." else ogText

                val distanceFromActive =
                  if (state.activeLineIndex >= 0) kotlin.math.abs(index - state.activeLineIndex) else 0

                val lineAlpha by animateFloatAsState(
                  targetValue =
                    when {
                      isActiveLine -> 1.0f
                      distanceFromActive == 1 -> 0.74f
                      distanceFromActive == 2 -> 0.52f
                      else -> 0.34f
                    },
                  animationSpec = tween(durationMillis = if (isActiveLine) 320 else 460, easing = FastOutSlowInEasing),
                  label = "LineAlpha",
                )

                val lineScale by animateFloatAsState(
                  targetValue = if (isActiveLine) 1f else 0.86f,
                  animationSpec = spring(dampingRatio = 0.86f, stiffness = 220f),
                  label = "LineScale",
                )

                val lineBlur by animateDpAsState(
                  targetValue =
                    when {
                      isActiveLine || state.activeLineIndex < 0 -> 0.dp
                      distanceFromActive == 1 -> 0.6.dp
                      distanceFromActive == 2 -> 1.0.dp
                      else -> 0.dp
                    },
                  animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                  label = "LineBlur",
                )

                val activeColor = frameColors.textPrimary
                val inactiveColor = frameColors.textSecondary

                val lineColor by animateColorAsState(
                  targetValue = if (leadLit) activeColor else inactiveColor,
                  animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                  label = "LineColor",
                )

                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .then(
                        if (lineBlur > 0.dp) {
                          Modifier.blur(
                            lineBlur,
                            edgeTreatment = BlurredEdgeTreatment(RoundedCornerShape(8.dp)),
                          )
                        } else {
                          Modifier
                        },
                      ).graphicsLayer {
                        alpha = lineAlpha
                        scaleX = lineScale
                        scaleY = lineScale
                        transformOrigin =
                          TransformOrigin(
                            when {
                              !hasDuet -> 0.5f
                              line.alignEnd -> 1f
                              else -> 0f
                            },
                            0.5f,
                          )
                      }.clip(RoundedCornerShape(8.dp))
                      .clickable {
                        onTap?.invoke()
                        if (!isLyricsFullscreen) {
                          val targetSeconds = line.time / 1000f
                          PlaybackSession.command("seek", targetSeconds.toString(), "absolute+exact")
                        }
                      }.padding(vertical = 4.dp, horizontal = 6.dp),
                  horizontalAlignment = rowAlignment,
                ) {
                  val words = line.words.orEmpty()
                  val nextLineTimeMs =
                    activeLyrics.synced
                      .getOrNull(index + 1)
                      ?.time
                      ?.toLong()
                      ?.coerceAtMost(line.time.toLong() + 8_000L)
                  val hasOriginalWordTiming = words.isNotEmpty()
                  if (leadLit && !isBlankLine && hasOriginalWordTiming) {
                    SweepingLyricText(
                      text = displayText,
                      words = words,
                      endTimeMs = lyricWordEndTime(words, words.lastIndex, line.endTime?.toLong(), nextLineTimeMs),
                      positionMs = smoothPositionMs,
                      activeColor = activeColor,
                      inactiveColor = activeColor.copy(alpha = 0.42f),
                      fontSize = lineStyle.fontSize,
                      style = lineStyle,
                      textAlign = rowTextAlign,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  } else {
                    Text(
                      text = displayText,
                      color = lineColor,
                      style = lineStyle,
                      fontFamily = fontFamilyForText(displayText),
                      textAlign = rowTextAlign,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }

                  // The backing voice stays hidden until its line is being sung, then
                  // appears small and dim under the lead, on its own timings.
                  line.background?.let { backing ->
                    AnimatedVisibility(
                      visible = backingSinging,
                      enter =
                        fadeIn(tween(340, easing = FastOutSlowInEasing)) +
                          slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)) { it / 2 } +
                          scaleIn(
                            initialScale = 0.9f,
                            transformOrigin =
                              TransformOrigin(
                                if (!hasDuet) {
                                  0.5f
                                } else if (line.alignEnd) {
                                  1f
                                } else {
                                  0f
                                },
                                0f,
                              ),
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                          ) +
                          expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow)),
                      exit =
                        fadeOut(tween(300, easing = FastOutSlowInEasing)) +
                          slideOutVertically(tween(380, easing = FastOutSlowInEasing)) { it / 4 } +
                          shrinkVertically(tween(420, easing = FastOutSlowInEasing)),
                    ) {
                      BackingVoice(
                        backing = backing,
                        positionMs = smoothPositionMs,
                        activeColor = activeColor,
                        textAlign = rowTextAlign,
                      )
                    }
                  }
                }
              }
            }
          }

          activeLyrics != null && !activeLyrics.plain.isNullOrEmpty() -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              contentPadding = PaddingValues(start = 16.dp, top = LyricsFade, end = 16.dp, bottom = LyricsFade),
            ) {
              itemsIndexed(
                items = activeLyrics.plain,
                key = { index, _ -> index },
                contentType = { _, _ -> "lyric_plain_line" },
              ) { _, lineText ->
                val textToDisplay = if (lineText.isBlank()) ". . ." else lineText
                Text(
                  text = textToDisplay,
                  color = frameColors.textPrimary,
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 29.sp),
                  fontFamily = fontFamilyForText(textToDisplay),
                  textAlign = TextAlign.Center,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }

          else -> {
            val wasSearched = state.missingProviders.isNotEmpty() || state.failedProviders.isNotEmpty()
            FrameEmptyState(
              icon = Icons.RoundedFilled.Lyrics,
              title = stringResource(R.string.lyrics_none),
              message =
                stringResource(
                  when {
                    !state.onlineEnabled -> R.string.lyrics_none_offline
                    state.missingProviders.isNotEmpty() -> R.string.lyrics_none_online
                    state.failedProviders.isNotEmpty() -> R.string.lyrics_none_unreachable
                    else -> R.string.lyrics_none_local
                  },
                ),
              primaryActionLabel =
                stringResource(if (wasSearched) R.string.lyrics_search_again else R.string.lyrics_search_online)
                  .takeIf { state.onlineEnabled },
              onPrimaryAction = viewModel::searchLyricsOnline,
            )
          }
        }
      }

      if (hasLyrics && lyricsViewportPx > 0) {
        val edgeHeight = with(density) { (lyricsViewportPx * 0.18f).toDp().coerceAtMost(84.dp) }
        LyricsEdgeVignette(
          height = edgeHeight,
          atTop = true,
          modifier = Modifier.align(Alignment.TopCenter),
        )
        LyricsEdgeVignette(
          height = edgeHeight,
          atTop = false,
          modifier = Modifier.align(Alignment.BottomCenter),
        )
      }

      // These float above the text and leave with the other controls when the lyrics fill the screen.
      AnimatedVisibility(
        visible = !isLyricsFullscreen,
        enter = fadeIn(motion.fade()),
        exit = fadeOut(motion.fade()),
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
      ) {
        if (hasEmbedded) {
          LyricsSourceChips(
            isFile = state.embeddedLyrics?.sourceType == LyricsSourceType.LOCAL,
            isOnline = state.selectedSource == LyricsSourceType.ONLINE,
            onSelect = viewModel::switchLyricsSource,
          )
        }
      }

      Column(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        state.errorMessage?.let { message ->
          Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = fontFamilyForText(message),
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        AnimatedVisibility(
          visible = !isLyricsFullscreen && !state.lyrics?.synced.isNullOrEmpty(),
          enter = fadeIn(motion.fade()),
          exit = fadeOut(motion.fade()),
        ) {
          LyricsTimingControl(
            offsetMs = state.syncOffsetMs,
            onAdjust = {
              viewModel.adjustLyricsSyncOffset(it)
              onTap?.invoke()
            },
            onReset = {
              viewModel.resetLyricsSyncOffset()
              onTap?.invoke()
            },
          )
        }
      }
    }
  }
}

/** The lyrics that came with the song, or the ones found online. */
@Composable
private fun LyricsSourceChips(
  isFile: Boolean,
  isOnline: Boolean,
  onSelect: (LyricsSourceType) -> Unit,
) {
  Row(
    Modifier.fillMaxWidth().padding(top = 4.dp).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    FrameChip(
      label = stringResource(if (isFile) R.string.lyrics_source_local else R.string.lyrics_source_embedded),
      selected = !isOnline,
      onClick = { onSelect(LyricsSourceType.EMBEDDED) },
    )
    FrameChip(
      label = stringResource(R.string.lyrics_source_online),
      selected = isOnline,
      onClick = { onSelect(LyricsSourceType.ONLINE) },
    )
  }
}

/** Moves the lyrics against the song. A small button that opens into its steps. */
@Composable
private fun LyricsTimingControl(
  offsetMs: Int,
  onAdjust: (Int) -> Unit,
  onReset: () -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  var isOpen by rememberSaveable { mutableStateOf(false) }
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    AnimatedContent(
      targetState = isOpen,
      transitionSpec = { motion.swap() },
      contentAlignment = Alignment.CenterEnd,
      label = "lyricsTiming",
    ) { open ->
      if (!open) {
        FrameIconButton(
          onClick = { isOpen = true },
          icon = Icons.RoundedFilled.Timer,
          contentDescription = stringResource(R.string.lyrics_sync_timing),
          selected = offsetMs != 0,
        )
      } else {
        Row(
          Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(FrameRadius.CapsuleShape)
            .background(colors.surfacePanel)
            .border(1.dp, colors.borderSubtle, FrameRadius.CapsuleShape)
            .padding(start = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TimingStep(-500, onAdjust, Modifier.weight(1f))
          TimingStep(-100, onAdjust, Modifier.weight(1f))
          val shift = seconds(offsetMs)
          val resets = stringResource(R.string.lyrics_timing_reset)
          Box(
            Modifier
              .weight(1.2f)
              .fillMaxHeight()
              .clickable(enabled = offsetMs != 0, onClickLabel = resets, role = Role.Button, onClick = onReset),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              shift,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
              color = if (offsetMs == 0) colors.textPrimary else colors.accent,
              maxLines = 1,
            )
          }
          TimingStep(100, onAdjust, Modifier.weight(1f))
          TimingStep(500, onAdjust, Modifier.weight(1f))
          FrameIconButton(
            onClick = { isOpen = false },
            icon = Icons.RoundedFilled.Close,
            contentDescription = stringResource(R.string.ui_close),
          )
        }
      }
    }
  }
}

@Composable
private fun TimingStep(
  stepMs: Int,
  onAdjust: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val meaning = stringResource(if (stepMs > 0) R.string.lyrics_timing_earlier else R.string.lyrics_timing_later, abs(stepMs) / 1000f)
  Box(
    modifier
      .fillMaxHeight()
      .clickable(role = Role.Button) { onAdjust(stepMs) }
      .clearAndSetSemantics {
        contentDescription = meaning
        role = Role.Button
        onClick {
          onAdjust(stepMs)
          true
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      seconds(stepMs),
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
      color = FrameTheme.colors.textSecondary,
      maxLines = 1,
    )
  }
}

/** "+0.5 s", "−0.1 s" or, for no shift at all, "0 s". */
private fun seconds(ms: Int): String =
  when {
    ms == 0 -> "0 s"
    ms > 0 -> String.format(Locale.US, "+%.1f s", ms / 1000f)
    else -> String.format(Locale.US, "\u2212%.1f s", -ms / 1000f)
  }

@Composable
private fun LyricsEdgeVignette(
  height: Dp,
  atTop: Boolean,
  modifier: Modifier = Modifier,
) {
  val bg = FrameTheme.colors.background
  val gradient =
    remember(bg, atTop) {
      if (atTop) {
        Brush.verticalGradient(listOf(bg.copy(alpha = 0.85f), Color.Transparent))
      } else {
        Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.85f)))
      }
    }
  Box(
    modifier
      .fillMaxWidth()
      .height(height)
      .drawWithCache {
        onDrawBehind {
          drawRect(brush = gradient)
        }
      },
  )
}

private fun Modifier.lyricsEdgeFade(topRoom: () -> Dp): Modifier =
  graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
      val edge = minOf(0.22f, LyricsFade.toPx() / size.height)
      val top = (topRoom().toPx() / size.height).coerceIn(0f, 0.3f)
      // Smoothstep samples soften the start and end of each fade.
      val mask =
        Brush.verticalGradient(
          top to Color.Transparent,
          top + edge * 0.25f to Color.White.copy(alpha = 0.15625f),
          top + edge * 0.5f to Color.White.copy(alpha = 0.5f),
          top + edge * 0.75f to Color.White.copy(alpha = 0.84375f),
          top + edge to Color.White,
          1f - edge to Color.White,
          1f - edge * 0.75f to Color.White.copy(alpha = 0.84375f),
          1f - edge * 0.5f to Color.White.copy(alpha = 0.5f),
          1f - edge * 0.25f to Color.White.copy(alpha = 0.15625f),
          1f to Color.Transparent,
        )
      onDrawWithContent {
        drawContent()
        drawRect(mask, blendMode = BlendMode.DstIn)
      }
    }

/**
 * The backing voice of a line: smaller and dimmer than the lead, swept word by
 * word on its own timings when the source has them and shown whole when it has
 * not.
 */
@Composable
private fun BackingVoice(
  backing: SyncedLine,
  positionMs: State<Long>,
  activeColor: Color,
  textAlign: TextAlign,
) {
  val size = 18.sp
  val words = backing.words
  if (words.isNullOrEmpty()) {
    Text(
      text = backing.line,
      color = activeColor.copy(alpha = 0.6f),
      fontSize = size,
      fontWeight = FontWeight.Bold,
      fontFamily = fontFamilyForText(backing.line),
      textAlign = textAlign,
      modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
    )
    return
  }
  SweepingLyricText(
    text = backing.line,
    words = words,
    endTimeMs = lyricWordEndTime(words, words.lastIndex, backing.endTime?.toLong()),
    positionMs = positionMs,
    activeColor = activeColor.copy(alpha = 0.78f),
    inactiveColor = activeColor.copy(alpha = 0.28f),
    fontSize = size,
    textAlign = textAlign,
    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
  )
}

/**
 * Interpolates the polled playback position with the display frame clock so letter reveals stay
 * fluid between position updates. Backward jumps (seeks) snap; forward extrapolation is capped so
 * a stalled poll cannot run ahead.
 */
@Composable
internal fun rememberSmoothedPositionMs(
  rawPositionMs: Long,
  isPlaying: Boolean,
  speed: Float,
): State<Long> {
  val smoothed = remember { mutableLongStateOf(rawPositionMs) }
  val latestRawPositionMs by rememberUpdatedState(rawPositionMs)

  LaunchedEffect(rawPositionMs, isPlaying) {
    if (!isPlaying) smoothed.longValue = rawPositionMs
  }

  LaunchedEffect(isPlaying, speed) {
    val playbackRate = speed.coerceIn(0.1f, 8f).toDouble()
    if (!isPlaying) {
      smoothed.longValue = latestRawPositionMs
      return@LaunchedEffect
    }

    var observedRawMs = latestRawPositionMs
    var anchorRawMs = observedRawMs.toDouble()
    var renderedMs =
      if (abs(smoothed.longValue - observedRawMs) > 400L) {
        observedRawMs.toDouble()
      } else {
        maxOf(smoothed.longValue.toDouble(), observedRawMs.toDouble())
      }
    var anchorFrameNanos = 0L
    var previousFrameNanos = 0L

    while (isActive) {
      withFrameNanos { frameNanos ->
        if (previousFrameNanos == 0L) {
          anchorFrameNanos = frameNanos
          previousFrameNanos = frameNanos
          smoothed.longValue = renderedMs.roundToLong()
          return@withFrameNanos
        }

        val rawMs = latestRawPositionMs
        var snappedToPoll = false
        if (rawMs != observedRawMs) {
          val anchorElapsedMs = (frameNanos - anchorFrameNanos) / 1_000_000.0
          val expectedRawMs = anchorRawMs + (anchorElapsedMs * playbackRate).coerceAtMost(800.0)
          if (rawMs < observedRawMs || abs(rawMs - expectedRawMs) > 400.0) {
            renderedMs = rawMs.toDouble()
            snappedToPoll = true
          }
          observedRawMs = rawMs
          anchorRawMs = rawMs.toDouble()
          anchorFrameNanos = frameNanos
        }

        val elapsedFromAnchorMs = (frameNanos - anchorFrameNanos) / 1_000_000.0
        val targetMs = anchorRawMs + (elapsedFromAnchorMs * playbackRate).coerceAtMost(800.0)
        val frameDeltaMs = ((frameNanos - previousFrameNanos) / 1_000_000.0).coerceIn(0.0, 50.0)
        val predictedMs = renderedMs + frameDeltaMs * playbackRate
        val correction = 1.0 - exp(-frameDeltaMs / 120.0)
        val correctedMs = predictedMs + (targetMs - predictedMs) * correction
        renderedMs = if (snappedToPoll) targetMs else maxOf(renderedMs, correctedMs)
        smoothed.longValue = renderedMs.roundToLong()
        previousFrameNanos = frameNanos
      }
    }
  }
  return smoothed
}

internal fun String.hasRtlDirection(): Boolean =
  firstNotNullOfOrNull { character ->
    when (Character.getDirectionality(character)) {
      Character.DIRECTIONALITY_LEFT_TO_RIGHT -> false
      Character.DIRECTIONALITY_RIGHT_TO_LEFT,
      Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
      -> true
      else -> null
    }
  } ?: false
