/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Adaptive MX Player-Inspired Side Panel (Landscape) & Bottom Drawer (Portrait).
 */

@file:Suppress("DEPRECATION")

package app.gyrolet.mpvrx.presentation.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.liquidglass.LocalPlayerGlassSurfaceActive
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalMotionPolicy
import app.gyrolet.mpvrx.ui.theme.MotionPolicy
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// The video player owns one surface while individual sections supply headers and bodies.
internal val LocalVideoPanelDismiss = compositionLocalOf<(() -> Unit)?> { null }

internal fun videoPanelMotion(reducedMotion: Boolean) =
  tween<Float>(durationMillis = if (reducedMotion) 90 else PlayerPanelTokens.duration, easing = FastOutSlowInEasing)

/**
 * Adaptive Frame player panel:
 * - Landscape / wide viewports: MX Player-inspired right-edge side panel keeping video clearly visible.
 * - Portrait: compact opaque dark Frame bottom sheet.
 * Zero Liquid Glass; never auto-pauses playback; dismisses on outside tap, swipe, close button, or Back.
 */
@Composable
fun PlayerSheet(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  tonalElevation: Dp = 0.dp,
  customMaxWidth: Dp? = null,
  surfaceColor: Color? = null,
  isSwipeActive: Boolean = false,
  swipeOffset: Float = 0f,
  title: String? = null,
  actions: @Composable RowScope.() -> Unit = {},
  useFrostedGlass: Boolean = false,
  scrimAlpha: Float = 0.34f,
  dragToDismiss: Boolean = true,
  confirmDismiss: () -> Boolean = { true },
  leadingIcon: AppIcon? = null,
  subtitle: String? = null,
  showDragHandle: Boolean = true,
  scrollHeaderActions: Boolean = false,
  videoPageKey: Any? = null,
  /** Leads back to the panel that opened this one. An arrow takes the place of the icon. */
  onBack: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  val header: @Composable (() -> Unit) -> Unit = { dismiss ->
    if (onBack != null) BackHandler(onBack = onBack)
    if (title != null) {
      PlayerSheetHeader(
        title = title,
        subtitle = subtitle,
        actions = {
          actions()
          PlayerSheetCloseButton(onClick = dismiss)
        },
        leadingContent = {
          if (onBack != null) PlayerSheetAction(Icons.RoundedFilled.ArrowBack, stringResource(R.string.back), onBack) else SheetHeaderIcon(leadingIcon)
        },
        scrollActions = scrollHeaderActions,
      )
    }
  }
  if (LocalVideoPanelDismiss.current != null) {
    Column(modifier.fillMaxSize().semantics { if (!title.isNullOrBlank()) paneTitle = title }) {
      header(onDismissRequest)
      Box(Modifier.fillMaxWidth().weight(1f)) { content() }
    }
    return
  }

  val configuration = LocalConfiguration.current
  val isSidePanel =
    configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
      configuration.screenWidthDp >= 600
  val frameColors = FrameTheme.colors
  val window = sheetWindow()
  val reducedMotion = AppMotion.playerReducedMotion()
  val fadeOnly = videoPageKey != null && reducedMotion && !isSwipeActive
  val currentSheetSpec by rememberUpdatedState<FiniteAnimationSpec<Float>>(
    when {
      videoPageKey != null -> videoPanelMotion(reducedMotion)
      reducedMotion -> AppMotion.ReducedAlpha
      else -> AppMotion.noBounce(420f)
    },
  )
  val sheetAnimationSpec =
    remember {
      object : FiniteAnimationSpec<Float> {
        override fun <Vector : AnimationVector> vectorize(
          converter: TwoWayConverter<Float, Vector>,
        ): VectorizedFiniteAnimationSpec<Vector> = currentSheetSpec.vectorize(converter)
      }
    }
  val density = LocalDensity.current
  val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
  val latestConfirmDismiss by rememberUpdatedState(confirmDismiss)
  var opened by remember(isSidePanel) { mutableStateOf(false) }
  var closing by remember(isSidePanel, videoPageKey) { mutableStateOf(false) }
  var dismissalDelivered by remember(isSidePanel) { mutableStateOf(false) }
  var sheetTravelPx by remember(isSidePanel) { mutableStateOf(0) }
  val deliverDismissal: () -> Unit = {
    if (!dismissalDelivered) {
      dismissalDelivered = true
      latestOnDismissRequest()
    }
  }
  val isImeVisible = WindowInsets.ime.getBottom(density) > 0
  val decayAnimationSpec = rememberSplineBasedDecay<Float>()
  val anchoredDraggableState =
    remember(isSidePanel) {
      AnchoredDraggableState(
        initialValue = 1,
        snapAnimationSpec = sheetAnimationSpec,
        decayAnimationSpec = decayAnimationSpec,
        positionalThreshold = { with(density) { 56.dp.toPx() } },
        velocityThreshold = { with(density) { 125.dp.toPx() } },
      )
    }

  val surfaceAlpha: () -> Float = {
    when {
      sheetTravelPx <= 0 -> 0f
      fadeOnly -> (1f - anchoredDraggableState.offset / sheetTravelPx).coerceIn(0f, 1f)
      else -> 1f
    }
  }

  val sheetOffscreen: () -> Boolean = {
    val offset = anchoredDraggableState.offset
    sheetTravelPx > 0 && offset.isFinite() && offset >= sheetTravelPx - 1f
  }

  val effectiveScrim = if (isSidePanel) scrimAlpha.coerceAtMost(0.28f) else scrimAlpha.coerceAtMost(0.45f)
  val scaledSwipeOffset = swipeOffset * 2f
  val currentIsSwipeActive by rememberUpdatedState(isSwipeActive)
  val currentScaledSwipeOffset by rememberUpdatedState(scaledSwipeOffset)
  val closedAnchor = anchoredDraggableState.anchors.positionOf(1)
  val swipeProgress = if (closedAnchor > 0) (-scaledSwipeOffset / closedAnchor).coerceIn(0f, 1f) else 0f
  val targetAlpha =
    when {
      closing -> 0f
      isSwipeActive -> effectiveScrim * swipeProgress
      anchoredDraggableState.targetValue == 0 -> effectiveScrim
      else -> 0f
    }
  val alpha by animateFloatAsState(
    targetAlpha,
    animationSpec = when {
      videoPageKey != null -> currentSheetSpec
      reducedMotion -> AppMotion.ReducedAlpha
      else -> AppMotion.Effect.Alpha
    },
    label = "panel_scrim_alpha",
  )

  val internalOnDismissRequest: () -> Unit = {
    if (!closing && !dismissalDelivered && latestConfirmDismiss()) closing = true
  }
  val closeLabel = stringResource(R.string.ui_close)
  val scrimBlocksTouches = !closing && !dismissalDelivered && !(opened && anchoredDraggableState.targetValue == 1)
  val scrimInteractionSource = remember { MutableInteractionSource() }
  val panelSurfaceColor = surfaceColor ?: frameColors.surfaceSecondary

  Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
    // Restrained background dimming scrim; outside tap closes panel.
    Box(
      Modifier
        .matchParentSize()
        .background(Color.Black.copy(alpha))
        .focusProperties { canFocus = false }
        .then(
          if (scrimBlocksTouches) {
            Modifier.clickable(
              interactionSource = scrimInteractionSource,
              indication = null,
              onClickLabel = closeLabel,
              onClick = internalOnDismissRequest,
            )
          } else {
            Modifier
          },
        ),
    )

    if (isSidePanel) {
      // Landscape MX Player-inspired right-edge side panel.
      BoxWithConstraints(
        modifier =
          Modifier
            .fillMaxSize()
            .imePadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
            .padding(vertical = 10.dp, horizontal = 10.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        val sidePanelWidth =
          (customMaxWidth ?: 356.dp)
            .coerceAtMost((maxWidth * 0.46f).coerceAtLeast(292.dp))
            .coerceAtMost(400.dp)
        val panelShape = RoundedCornerShape(20.dp)
        val dragEnabled = dragToDismiss && opened && !closing

        Surface(
          modifier =
            Modifier
              .width(sidePanelWidth)
              .fillMaxHeight()
              .onSizeChanged { size ->
                if (size.width <= 0) return@onSizeChanged
                val travel = size.width + with(density) { 20.dp.roundToPx() }
                sheetTravelPx = travel
                val anchors =
                  DraggableAnchors {
                    0 at 0f
                    1 at travel.toFloat()
                  }
                anchoredDraggableState.updateAnchors(
                  anchors,
                  newTarget =
                    if (anchoredDraggableState.isAnimationRunning) {
                      anchoredDraggableState.targetValue
                    } else {
                      anchoredDraggableState.settledValue
                    },
                )
              }
              .offset {
                val baseOffset = if (fadeOnly) 0f else anchoredDraggableState.offset.takeIf { it.isFinite() } ?: 0f
                IntOffset(baseOffset.roundToInt(), 0)
              }
              .graphicsLayer { this.alpha = surfaceAlpha() }
              .pointerInput(Unit) {}
              .semantics {
                if (!title.isNullOrBlank()) paneTitle = title
                dismiss(closeLabel) {
                  internalOnDismissRequest()
                  true
                }
              }
              .anchoredDraggable(
                state = anchoredDraggableState,
                orientation = Orientation.Horizontal,
                enabled = dragEnabled,
              )
              .then(modifier),
          shape = panelShape,
          color = panelSurfaceColor,
          tonalElevation = 0.dp,
          border = BorderStroke(1.dp, frameColors.borderSubtle),
        ) {
          BackHandler(enabled = !closing && !dismissalDelivered, onBack = internalOnDismissRequest)
          CompositionLocalProvider(
            LocalVideoPanelDismiss provides internalOnDismissRequest.takeIf { videoPageKey != null },
            LocalPlayerGlassSurfaceActive provides false,
            LocalMotionPolicy provides MotionPolicy(reduceMotion = reducedMotion),
            androidx.compose.material3.LocalContentColor provides frameColors.textPrimary,
          ) {
            Column(modifier = Modifier.fillMaxSize()) {
              header(internalOnDismissRequest)
              Box(Modifier.fillMaxWidth().weight(1f)) {
                content()
              }
            }
          }
        }
      }
    } else {
      // Portrait compact opaque dark Frame bottom sheet.
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .imePadding()
            .windowInsetsPadding(
              CenteredSheetInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ),
        contentAlignment = Alignment.BottomCenter,
      ) {
        val sheetShape = bottomAttachedSheetShape()
        val canDrag = dragToDismiss
        val dragEnabled = canDrag && opened && !closing
        Surface(
          modifier =
            Modifier
              .onSizeChanged {
                if (it.height <= 0) return@onSizeChanged
                sheetTravelPx = it.height
                val anchors =
                  DraggableAnchors {
                    0 at 0f
                    1 at it.height.toFloat()
                  }
                anchoredDraggableState.updateAnchors(
                  anchors,
                  newTarget =
                    if (anchoredDraggableState.isAnimationRunning) {
                      anchoredDraggableState.targetValue
                    } else {
                      anchoredDraggableState.settledValue
                    },
                )
              }
              .sizeIn(maxWidth = window.maxWidth(customMaxWidth))
              .fillMaxWidth()
              .then(modifier)
              .offset {
                val baseOffset = if (fadeOnly) 0f else anchoredDraggableState.offset.takeIf { it.isFinite() } ?: 0f
                IntOffset(0, baseOffset.roundToInt())
              }
              .graphicsLayer { this.alpha = surfaceAlpha() }
              .pointerInput(Unit) {}
              .semantics {
                if (!title.isNullOrBlank()) paneTitle = title
                dismiss(closeLabel) {
                  internalOnDismissRequest()
                  true
                }
              }
              .then(
                if (dragEnabled) {
                  Modifier.nestedScroll(
                    remember(anchoredDraggableState) { anchoredDraggableState.preUpPostDownNestedScrollConnection() },
                  )
                } else {
                  Modifier
                },
              )
              .anchoredDraggable(
                state = anchoredDraggableState,
                orientation = Orientation.Vertical,
                enabled = dragEnabled,
              ),
          shape = sheetShape,
          color = panelSurfaceColor,
          tonalElevation = 0.dp,
          border = BorderStroke(1.dp, frameColors.borderSubtle),
        ) {
          BackHandler(enabled = !closing && !dismissalDelivered, onBack = internalOnDismissRequest)
          CompositionLocalProvider(
            LocalVideoPanelDismiss provides internalOnDismissRequest.takeIf { videoPageKey != null },
            LocalPlayerGlassSurfaceActive provides false,
            LocalMotionPolicy provides MotionPolicy(reduceMotion = reducedMotion),
            androidx.compose.material3.LocalContentColor provides frameColors.textPrimary,
          ) {
            ResponsiveSheetContent(
              window = window,
              modifier =
                Modifier
                  .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                  .padding(bottom = if (isImeVisible) 0.dp else 4.dp),
            ) { resize ->
              SheetOpeningHandle(
                resize = resize,
                showDragHandle = showDragHandle && canDrag,
                gesturesEnabled = canDrag,
                resizeEnabled = opened && !closing,
              )
              header(internalOnDismissRequest)
              Box(Modifier.fillMaxWidth().weight(1f, fill = videoPageKey != null)) {
                content()
              }
            }
          }
        }
      }
    }

    val openedWithSwipe = remember(isSidePanel) { isSwipeActive && !isSidePanel }
    LaunchedEffect(anchoredDraggableState, closing) {
      if (closing) {
        snapshotFlow { anchoredDraggableState.offset.isFinite() }.first { it }
        launch {
          anchoredDraggableState.animateTo(1)
          deliverDismissal()
        }
        snapshotFlow { sheetOffscreen() }.first { it }
        deliverDismissal()
        return@LaunchedEffect
      }
      if (opened && anchoredDraggableState.offset == 0f) return@LaunchedEffect
      var swiped = openedWithSwipe
      val (_, finalSwipeOffset, closedOffset) =
        snapshotFlow {
          Triple(currentIsSwipeActive && !isSidePanel, currentScaledSwipeOffset, anchoredDraggableState.anchors.positionOf(1))
        }.first { (swipeActive, dragOffset, closed) ->
          swiped = swiped || swipeActive
          val offset = anchoredDraggableState.offset
          if (!closed.isFinite() || !offset.isFinite()) return@first false
          if (swiped) {
            anchoredDraggableState.dispatchRawDelta((closed + dragOffset).coerceIn(0f, closed) - offset)
          }
          !swipeActive
        }
      if (swiped && -finalSwipeOffset <= closedOffset * 0.1f && latestConfirmDismiss()) {
        closing = true
      } else {
        anchoredDraggableState.animateTo(0)
        opened = true
      }
    }

    LaunchedEffect(anchoredDraggableState, videoPageKey) {
      while (true) {
        snapshotFlow {
          opened &&
            !closing &&
            !dismissalDelivered &&
            (
              anchoredDraggableState.settledValue == 1 ||
                (
                  anchoredDraggableState.isAnimationRunning &&
                    anchoredDraggableState.targetValue == 1 &&
                    sheetOffscreen()
                )
            )
        }.first { it }
        if (latestConfirmDismiss()) {
          deliverDismissal()
          return@LaunchedEffect
        }
        try {
          anchoredDraggableState.animateTo(0)
        } catch (e: CancellationException) {
          ensureActive()
        }
      }
    }
  }
}

@Composable
internal fun PlayerSheetCloseButton(onClick: () -> Unit) {
  val colors = FrameTheme.colors
  IconButton(
    onClick = onClick,
    modifier = Modifier.size(if (LocalVideoPanelDismiss.current != null) PlayerPanelTokens.row else 36.dp).clip(CircleShape),
  ) {
    Icon(
      imageVector = Icons.RoundedFilled.Close,
      contentDescription = stringResource(R.string.ui_close),
      modifier = Modifier.size(18.dp),
      tint = colors.textSecondary,
    )
  }
}

@Composable
fun PlayerSheetDragHandle(
  modifier: Modifier = Modifier,
  visible: Boolean = true,
  compact: Boolean = false,
) {
  Box(
    modifier
      .fillMaxWidth()
      .padding(top = if (compact) 8.dp else 10.dp, bottom = if (compact) 4.dp else 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier
        .size(width = 36.dp, height = 4.dp)
        .background(
          if (visible) FrameTheme.colors.textSecondary.copy(alpha = 0.4f) else Color.Transparent,
          RoundedCornerShape(2.dp),
        ),
    )
  }
}

@Composable
internal fun SheetHeaderIcon(icon: AppIcon?) {
  if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = FrameTheme.colors.accent)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun bottomAttachedSheetShape(): Shape =
  RoundedCornerShape(
    topStart = FrameRadius.Xl,
    topEnd = FrameRadius.Xl,
    bottomStart = 0.dp,
    bottomEnd = 0.dp,
  )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerSheetHeader(
  title: String,
  modifier: Modifier = Modifier,
  leadingContent: (@Composable () -> Unit)? = null,
  subtitle: String? = null,
  titleContent: (@Composable () -> Unit)? = null,
  scrollActions: Boolean = false,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = FrameTheme.colors
  val video = LocalVideoPanelDismiss.current != null
  val insets = if (video) Modifier.padding(start = PlayerPanelTokens.inset, end = 4.dp, top = 2.dp, bottom = 2.dp)
  else Modifier.padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
  Column(modifier.fillMaxWidth()) {
    BoxWithConstraints(Modifier.fillMaxWidth().then(insets)) {
      val actionMaxWidth = maxWidth * 0.58f
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        leadingContent?.invoke()
        if (title.isNotBlank() || titleContent != null || subtitle != null) {
          val titleWidth = if (scrollActions) Modifier.widthIn(max = 128.dp) else Modifier.weight(1f)
          Column(titleWidth.padding(vertical = 4.dp)) {
            if (titleContent != null) {
              titleContent()
            } else if (title.isNotBlank()) {
              Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (subtitle != null) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        } else {
          Spacer(Modifier.weight(1f))
        }
        Row(
          modifier =
            (if (scrollActions) Modifier.weight(1f) else Modifier.widthIn(max = actionMaxWidth))
              .horizontalScroll(rememberScrollState(), reverseScrolling = true),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
          content = actions,
        )
      }
    }
    HorizontalDivider(color = colors.divider)
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerSheetSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge,
    color = FrameTheme.colors.textSecondary,
    modifier =
      modifier
        .fillMaxWidth()
        .then(
          if (LocalVideoPanelDismiss.current != null) Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
          else Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        )
        .semantics { heading() },
  )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerSheetAction(
  icon: AppIcon,
  label: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  highlighted: Boolean = false,
) {
  val colors = FrameTheme.colors
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
    tooltip = { PlainTooltip { Text(label) } },
    state = rememberTooltipState(),
  ) {
    IconButton(
      onClick = onClick,
      enabled = enabled,
      shapes = IconButtonDefaults.shapes(),
      modifier = Modifier.size(if (LocalVideoPanelDismiss.current != null) PlayerPanelTokens.row else 40.dp).clip(CircleShape),
    ) {
      Icon(
        icon,
        contentDescription = label,
        modifier = Modifier.size(PlayerPanelTokens.actionIcon),
        tint =
          when {
            !enabled -> colors.textTertiary
            highlighted -> colors.accent
            else -> colors.iconPrimary
          },
      )
    }
  }
}

private fun <T> AnchoredDraggableState<T>.preUpPostDownNestedScrollConnection() =
  object : NestedScrollConnection {
    override fun onPreScroll(
      available: Offset,
      source: NestedScrollSource,
    ): Offset {
      val delta = available.toFloat()
      return if (delta < 0 && source == NestedScrollSource.UserInput) {
        dispatchRawDelta(delta).toOffset()
      } else {
        Offset.Zero
      }
    }

    override fun onPostScroll(
      consumed: Offset,
      available: Offset,
      source: NestedScrollSource,
    ): Offset =
      if (source == NestedScrollSource.UserInput) {
        dispatchRawDelta(available.toFloat()).toOffset()
      } else {
        Offset.Zero
      }

    override suspend fun onPreFling(available: Velocity): Velocity {
      val toFling = available.toFloat()
      return if (toFling < 0 && offset > anchors.minPosition()) {
        settle(toFling)
        available
      } else {
        Velocity.Zero
      }
    }

    override suspend fun onPostFling(
      consumed: Velocity,
      available: Velocity,
    ): Velocity {
      val toFling = available.toFloat()
      return if (toFling > 0) {
        settle(toFling)
        available
      } else {
        Velocity.Zero
      }
    }

    private fun Float.toOffset(): Offset = Offset(0f, this)

    @JvmName("velocityToFloat")
    private fun Velocity.toFloat() = y

    private fun Offset.toFloat(): Float = y
  }
