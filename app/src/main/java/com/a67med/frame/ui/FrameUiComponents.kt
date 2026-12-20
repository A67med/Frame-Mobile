/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.gyrolet.mpvrx.ui.browser.NavigationGlassSurface
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.Locale

@Composable
fun rememberFrameCornerRadius(): Dp = com.a67med.frame.theme.FrameRadius.Sm

@Composable
fun rememberFrameSpacingScale(): Float = 1.0f

private val markPaths = listOf(
  "M12,46V24A12,12 0 0,1 24,12H62V26H26V46Z",
  "M88,54V76A12,12 0 0,1 76,88H38V74H74V54Z",
  "M41,36.6C41,34.4 43.4,33 45.3,34.2L66.2,47.4C68,48.5 68,51.2 66.2,52.3L45.3,65.8C43.4,67 41,65.6 41,63.4Z",
).map { PathParser().parsePathString(it).toPath() }

@Composable
internal fun FrameMark(modifier: Modifier = Modifier) {
  val foreground = MaterialTheme.colorScheme.onSurface
  val accent = MaterialTheme.colorScheme.primary
  Canvas(modifier) {
    scale(size.width / 100f, size.height / 100f, androidx.compose.ui.geometry.Offset.Zero) {
      markPaths.forEachIndexed { index, path -> drawPath(path, if (index == 2) accent else foreground) }
    }
  }
}

/**
 * Music-specific variation of the Frame logo (Variant A — Equalizer Pulse):
 * keeps the exact original Frame corner brackets and adapts only the center glyph into
 * three rounded vertical audio pulse bars in the active theme accent color.
 */
@Composable
fun FrameMusicMark(modifier: Modifier = Modifier) {
  val foreground = MaterialTheme.colorScheme.onSurface
  val accent = MaterialTheme.colorScheme.primary
  Canvas(modifier) {
    scale(size.width / 100f, size.height / 100f, androidx.compose.ui.geometry.Offset.Zero) {
      drawPath(markPaths[0], foreground)
      drawPath(markPaths[1], foreground)
      val barRadius = androidx.compose.ui.geometry.CornerRadius(3.5f, 3.5f)
      drawRoundRect(
        color = accent,
        topLeft = androidx.compose.ui.geometry.Offset(35.5f, 42f),
        size = androidx.compose.ui.geometry.Size(7f, 16f),
        cornerRadius = barRadius,
      )
      drawRoundRect(
        color = accent,
        topLeft = androidx.compose.ui.geometry.Offset(46.5f, 31f),
        size = androidx.compose.ui.geometry.Size(7f, 38f),
        cornerRadius = barRadius,
      )
      drawRoundRect(
        color = accent,
        topLeft = androidx.compose.ui.geometry.Offset(57.5f, 38f),
        size = androidx.compose.ui.geometry.Size(7f, 24f),
        cornerRadius = barRadius,
      )
    }
  }
}

@Composable
internal fun FrameFeature(title: String, metadata: String, overview: String, imageUrl: String?, localUri: String? = null,
  minHeight: Dp = 248.dp, contentTop: Dp = 78.dp, action: @Composable () -> Unit) {
  val colors = com.a67med.frame.theme.FrameTheme.colors
  Box(Modifier.fillMaxWidth().heightIn(min = minHeight)) {
    FrameAsyncImage(imageUrl, null, Modifier.matchParentSize(), localUri = localUri, placeholderColor = colors.surfacePanel)
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
      colors.background.copy(alpha = 0.22f), colors.background.copy(alpha = 0.72f), colors.background))))
    Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, top = contentTop, bottom = 14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (metadata.isNotBlank()) Text(metadata, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
      Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
        color = colors.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
      if (overview.isNotBlank()) Text(overview, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium)
      action()
    }
  }
}

@Composable
fun FrameBrandTopBar(
  title: String,
  onSearchClick: (() -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  val headingScale by koinInject<FramePreferences>().headingScale.collectAsState()
  TopAppBar(
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge.let { it.copy(fontSize = it.fontSize * headingScale) },
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    actions = {
      actions()
      if (onSearchClick != null) {
        IconButton(onClick = onSearchClick) {
          Icon(
            imageVector = Icons.RoundedFilled.Search,
            contentDescription = "Search",
          )
        }
      }
    },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
      ),
  )
}

@Composable
fun FrameSectionHeader(
  title: String,
  eyebrow: String? = null,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val headingScale by koinInject<FramePreferences>().headingScale.collectAsState()
  val frameColors = com.a67med.frame.theme.FrameTheme.colors
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      if (!eyebrow.isNullOrBlank()) {
        Text(
          text = eyebrow.uppercase(Locale.US),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = frameColors.textSecondary,
          letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing * 1.2f,
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.let { it.copy(fontSize = it.fontSize * headingScale) },
        fontWeight = FontWeight.SemiBold,
        color = frameColors.textPrimary,
        modifier = Modifier.semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!actionLabel.isNullOrBlank() && onActionClick != null) {
      Box(
        modifier =
          Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .clickable(onClick = onActionClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Medium,
          color = frameColors.textSecondary,
        )
      }
    }
  }
}

@Composable
fun FrameAdaptiveGlassSurface(
  shape: androidx.compose.ui.graphics.Shape,
  modifier: Modifier = Modifier,
  containerColor: Color = com.a67med.frame.theme.FrameTheme.colors.surfacePanel,
  borderColor: Color = com.a67med.frame.theme.FrameTheme.colors.borderSubtle,
  onDarkBackdrop: Boolean = false,
  cornerRadiusDp: Float = 999f,
  content: @Composable () -> Unit,
) {
  val colors = com.a67med.frame.theme.FrameTheme.colors
  val resolvedBg = if (onDarkBackdrop) colors.surfaceSecondary.copy(alpha = 0.92f) else containerColor
  val resolvedBorder = if (onDarkBackdrop) colors.borderSubtle else borderColor
  Box(
    modifier =
      modifier
        .clip(shape)
        .background(resolvedBg)
        .border(1.dp, resolvedBorder, shape),
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

@Composable
fun FramePosterCard(
  title: String,
  subtitle: String,
  posterUrl: String?,
  badgeText: String? = null,
  localUri: String? = null,
  rating: Double? = null,
  progress: Float? = null,
  watched: Boolean = false,
  sharedElementKey: String? = null,
  onLongClick: (() -> Unit)? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(rememberFrameCornerRadius())
  val style by koinInject<FramePreferences>().surfaceStyle.collectAsState()
  val scheme = MaterialTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  Column(
    modifier =
      modifier
        .appPressFeedback(interactionSource, enabled = true, pressedScale = 0.965f, reduceMotion = reduceMotion)
        .combinedClickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
          onLongClick = onLongClick,
          onLongClickLabel = if (onLongClick != null) "Media actions" else null,
        ),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f)
          .posterSharedElement(sharedElementKey)
          .clip(shape)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
      FrameAsyncImage(
        url = posterUrl,
        localUri = localUri,
        contentDescription = title,
        maxDimensionPx = 640,
        modifier = Modifier.fillMaxSize(),
        placeholderContent = {
          FrameMark(Modifier.size(30.dp))
        },
      )

      if (style == "gradient") Box(Modifier.matchParentSize().background(
        Brush.verticalGradient(listOf(Color.Transparent, scheme.surface.copy(alpha = 0.58f)))))
      if (style == "glass") Box(Modifier.matchParentSize().border(1.dp, scheme.onSurface.copy(alpha = 0.30f), shape))
      if (!badgeText.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = scheme.surface.copy(alpha = 0.9f),
          modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurface,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
          )
        }
      }

      if (watched) {
        Box(
          modifier =
            Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .size(20.dp)
              .clip(CircleShape)
              .background(scheme.primary.copy(alpha = 0.92f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Check,
            contentDescription = "Watched",
            tint = scheme.onPrimary,
            modifier = Modifier.size(13.dp),
          )
        }
      } else if (rating != null && rating > 0.1) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = scheme.surface.copy(alpha = 0.9f),
          modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        ) {
          Text(
            text = String.format(Locale.US, "%.1f", rating),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      if (progress != null && progress > 0f) {
        LinearProgressIndicator(
          progress = { progress.coerceIn(0f, 1f) },
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
      }
    }

    Spacer(Modifier.height(6.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (subtitle.isNotBlank()) {
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun FrameContinueWatchingCard(
  item: WatchProgressEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(rememberFrameCornerRadius())
  val frameColors = com.a67med.frame.theme.FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val remaining =
    remember(item.positionMs, item.durationMs) {
      com.a67med.frame.widget.FrameVideoWidgetSelector.formatRemainingTime(item.positionMs, item.durationMs)
    }
  val episodeTag =
    remember(item.seasonNumber, item.episodeNumber) {
      val s = item.seasonNumber
      val e = item.episodeNumber
      if (s != null && e != null) "S%02dE%02d".format(s, e) else null
    }
  val cleanSubtitle =
    remember(item.subtitle, episodeTag) {
      val raw = item.subtitle.trim()
      when {
        raw.isEmpty() -> null
        episodeTag != null && raw.equals(episodeTag, ignoreCase = true) -> null
        else -> raw
      }
    }
  val metaLine =
    remember(cleanSubtitle, remaining) {
      listOfNotNull(cleanSubtitle, remaining.takeIf(String::isNotBlank)).joinToString(" · ")
    }
  Column(
    modifier =
      modifier
        .width(214.dp)
        .appPressFeedback(interactionSource, enabled = true, pressedScale = 0.965f, reduceMotion = reduceMotion)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClickLabel = "Resume ${item.title}",
          onClick = onClick,
        ),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f)
        .clip(shape)
        .background(frameColors.surfacePanel)
        .border(1.dp, frameColors.borderSubtle.copy(alpha = 0.65f), shape),
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.backdropUrl(item.backdropPath, "w780") ?: FrameTmdbClient.posterUrl(item.posterPath),
        contentDescription = "Resume ${item.title}",
        modifier = Modifier.fillMaxSize(),
        localUri = item.documentUri,
        placeholderContent = { FrameMark(Modifier.size(30.dp)) },
      )
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(44.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
      )
      if (episodeTag != null) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color.Black.copy(alpha = 0.68f),
          modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        ) {
          Text(
            text = episodeTag,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 8.dp, bottom = 9.dp)
            .size(28.dp)
            .clip(CircleShape)
            .background(frameColors.accent.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PlayArrow,
          contentDescription = null,
          tint = frameColors.onAccent,
          modifier = Modifier.size(16.dp),
        )
      }
      item.posterProgress()?.let { progress ->
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
          color = frameColors.progressActive,
          trackColor = frameColors.progressTrack.copy(alpha = 0.85f),
        )
      }
    }
    Text(
      text = item.title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = frameColors.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (metaLine.isNotBlank()) {
      Text(
        text = metaLine,
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

internal fun WatchProgressEntity.posterProgress(): Float? =
  if (!watched && durationMs > 0 && positionMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null

@Composable
fun FrameLocalPosterCard(
  media: LibraryMediaEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  title: String = media.title,
  subtitle: String = media.releaseDate?.take(4) ?: media.parsedYear?.toString().orEmpty(),
  posterPath: String? = media.posterPath,
  progress: Float? = null,
  watched: Boolean = false,
  sharedElementKey: String? = null,
  onHideFromLibrary: (() -> Unit)? = null,
  onDeleteFromDevice: (() -> Unit)? = null,
) {
  val manager = koinInject<SmartLibraryManager>()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isEpisode = media.mediaKind == LocalMediaKind.EPISODE.name
  var showMenu by remember { mutableStateOf(false) }
  var match by remember { mutableStateOf(false) }
  Box(modifier) {
    FramePosterCard(
      title = title,
      subtitle = subtitle,
      posterUrl = FrameTmdbClient.posterUrl(posterPath),
      localUri = media.documentUri,
      progress = progress,
      watched = watched,
      sharedElementKey = sharedElementKey,
      onClick = onClick,
      onLongClick = { showMenu = true },
    )
    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
      DropdownMenuItem(
        text = { Text(if (isEpisode) "Open episodes" else "Play or resume") },
        onClick = {
          showMenu = false
          if (isEpisode) onClick() else scope.launch { manager.launchPlayback(context, media) }
        },
      )
      DropdownMenuItem(
        text = { Text(if (isEpisode) "Correct episode match" else "Correct metadata match") },
        onClick = {
          showMenu = false
          match = true
        },
      )
      if (!isEpisode) {
        DropdownMenuItem(
          text = { Text("Mark as watched") },
          onClick = {
            showMenu = false
            scope.launch { manager.markWatched(media) }
          },
        )
        if (onHideFromLibrary != null) {
          DropdownMenuItem(
            text = { Text("Hide from Library") },
            onClick = {
              showMenu = false
              onHideFromLibrary()
            },
          )
        }
        if (onDeleteFromDevice != null) {
          DropdownMenuItem(
            text = {
              Text(
                text = "Delete from device",
                color = MaterialTheme.colorScheme.error,
              )
            },
            onClick = {
              showMenu = false
              onDeleteFromDevice()
            },
          )
        }
      }
    }
  }
  if (match) {
    FrameManualMatchDialog(
      media = media,
      onDismiss = { match = false },
      onMatchSelected = { kind, id, season, episode ->
        scope.launch { manager.manualMatchMedia(media.id, kind, id, season, episode) }
      },
      onClearMatch = { scope.launch { manager.manualMatchMedia(media.id, LocalMediaKind.UNMATCHED, 0) } },
    )
  }
}

@Composable
fun FrameEmptyState(
  title: String,
  message: String,
  primaryActionLabel: String? = null,
  onPrimaryAction: (() -> Unit)? = null,
  secondaryActionLabel: String? = null,
  onSecondaryAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
) {
  val frameColors = com.a67med.frame.theme.FrameTheme.colors
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 28.dp, vertical = 36.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = frameColors.surfacePanel,
      border = androidx.compose.foundation.BorderStroke(1.dp, frameColors.borderSubtle),
      modifier = Modifier.size(64.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        if (icon != null) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = frameColors.accent,
            modifier = Modifier.size(28.dp),
          )
        } else {
          FrameMark(Modifier.size(34.dp))
        }
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = frameColors.textPrimary,
      textAlign = TextAlign.Center,
    )
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = frameColors.textSecondary,
      textAlign = TextAlign.Center,
    )
    if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
      Spacer(Modifier.height(4.dp))
      com.a67med.frame.theme.FrameButton(
        onClick = onPrimaryAction,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
      ) {
        Text(primaryActionLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
      }
    }
    if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
      com.a67med.frame.theme.FrameSecondaryButton(
        onClick = onSecondaryAction,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
      ) {
        Text(secondaryActionLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
      }
    }
  }
}

@Composable
fun <T> FrameFilterChipsRow(
  options: List<Pair<T, String>>,
  selected: T,
  onSelected: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  com.a67med.frame.theme.FrameSegmentedControl(
    options = options,
    selected = selected,
    onSelected = onSelected,
    modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
  )
}

@Composable
fun FrameDirectUrlDialog(
  onDismiss: () -> Unit,
  onPlayUrl: (url: String, title: String?) -> Unit,
) {
  var url by remember { mutableStateOf("") }
  var title by remember { mutableStateOf("") }
  val validUrl = remember(url) {
    val parsed = android.net.Uri.parse(url.trim())
    parsed.scheme?.lowercase() in setOf("http", "https", "rtsp", "rtsps") && !parsed.host.isNullOrBlank()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Play Direct Video URL") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter an HTTP, HTTPS or RTSP video URL. HLS and DASH links are supported.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("Stream URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onPlayUrl(url.trim(), title.trim().ifEmpty { null })
          onDismiss()
        },
        enabled = validUrl,
      ) {
        Text("Play")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun FrameManualMatchDialog(
  media: LibraryMediaEntity,
  onDismiss: () -> Unit,
  onMatchSelected: (kind: LocalMediaKind, tmdbId: Int, season: Int?, episode: Int?) -> Unit,
  onClearMatch: () -> Unit,
) {
  val tmdbClient = koinInject<FrameTmdbClient>()
  val scope = rememberCoroutineScope()
  var query by remember { mutableStateOf(media.parsedTitle) }
  var isTvMode by remember { mutableStateOf(media.mediaKind == LocalMediaKind.EPISODE.name) }
  var seasonText by remember { mutableStateOf((media.seasonNumber ?: 1).toString()) }
  var episodeText by remember { mutableStateOf((media.episodeNumber ?: 1).toString()) }
  var results by remember { mutableStateOf<List<TmdbMediaSummary>>(emptyList()) }
  var isSearching by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Match Metadata") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = media.fileName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = !isTvMode, onClick = { isTvMode = false }, label = { Text("Movie") })
          FilterChip(selected = isTvMode, onClick = { isTvMode = true }, label = { Text("TV Episode") })
        }
        if (isTvMode) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = seasonText,
              onValueChange = { seasonText = it.filter(Char::isDigit) },
              label = { Text("Season") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = episodeText,
              onValueChange = { episodeText = it.filter(Char::isDigit) },
              label = { Text("Episode") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search TMDB") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              scope.launch {
                isSearching = true
                errorText = null
                val res =
                  if (isTvMode) {
                    tmdbClient.searchTv(query.trim())
                  } else {
                    tmdbClient.searchMovies(query.trim())
                  }
                isSearching = false
                res
                  .onSuccess { results = it.results.take(15) }
                  .onFailure { errorText = it.message ?: "Search failed" }
              }
            },
            enabled = query.isNotBlank() && !isSearching,
          ) {
            Text("Find")
          }
        }

        if (isSearching) {
          Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
          }
        }
        if (!errorText.isNullOrBlank()) {
          Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().height(220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(results, key = { it.id }) { hit ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    onMatchSelected(
                      if (isTvMode) LocalMediaKind.EPISODE else LocalMediaKind.MOVIE,
                      hit.id,
                      if (isTvMode) seasonText.toIntOrNull() ?: 1 else null,
                      if (isTvMode) episodeText.toIntOrNull() ?: 1 else null,
                    )
                    onDismiss()
                  },
            ) {
              Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                FrameAsyncImage(
                  url = FrameTmdbClient.posterUrl(hit.posterPath, "w154"),
                  contentDescription = hit.displayTitle,
                  modifier = Modifier.width(38.dp).height(56.dp).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(hit.displayTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    hit.displayDate?.take(4) ?: "Unknown year",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = {
        onClearMatch()
        onDismiss()
      }) {
        Text("Unmatch")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}
