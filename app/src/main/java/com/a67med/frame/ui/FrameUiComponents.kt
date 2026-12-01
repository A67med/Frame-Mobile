/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.Locale

@Composable
fun rememberFrameCornerRadius(): Dp {
  val prefs = koinInject<FramePreferences>()
  val dpVal by prefs.cornerRadiusDp.collectAsState()
  return dpVal.coerceIn(0, 24).dp
}

@Composable
fun rememberFrameSpacingScale(): Float {
  val prefs = koinInject<FramePreferences>()
  val scale by prefs.spacingScale.collectAsState()
  return scale.coerceIn(0.85f, 1.20f)
}

@Composable
fun FrameBrandTopBar(
  title: String,
  showBrandMark: Boolean = false,
  onSearchClick: (() -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  TopAppBar(
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showBrandMark) {
          Image(
            painter = painterResource(id = R.drawable.ic_frame_mark),
            contentDescription = "Frame",
            modifier = Modifier.size(26.dp),
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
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
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      if (!eyebrow.isNullOrBlank()) {
        Text(
          text = eyebrow.uppercase(Locale.US),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
          letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing * 1.4f,
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!actionLabel.isNullOrBlank() && onActionClick != null) {
      TextButton(onClick = onActionClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
fun FramePosterCard(
  title: String,
  subtitle: String,
  posterUrl: String?,
  badgeText: String? = null,
  rating: Double? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val radius = rememberFrameCornerRadius()
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(radius))
        .clickable(onClick = onClick),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f)
          .clip(RoundedCornerShape(radius))
          .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
      FrameAsyncImage(
        url = posterUrl,
        contentDescription = title,
        modifier = Modifier.fillMaxSize(),
        placeholderContent = {
          Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Image(
              painter = painterResource(R.drawable.ic_frame_mark),
              contentDescription = null,
              modifier = Modifier.size(28.dp),
              alpha = 0.45f,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = title,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
      )

      if (!badgeText.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color.Black.copy(alpha = 0.72f),
          modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
          )
        }
      }

      if (rating != null && rating > 0.1) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color.Black.copy(alpha = 0.74f),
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
    }

    Spacer(Modifier.height(6.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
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
  val radius = rememberFrameCornerRadius()
  val imageUrl =
    FrameTmdbClient.backdropUrl(item.backdropPath, "w500")
      ?: FrameTmdbClient.posterUrl(item.posterPath, "w342")
  val fraction =
    if (item.durationMs > 0L) {
      (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0.03f, 0.98f)
    } else {
      0.15f
    }

  Surface(
    shape = RoundedCornerShape(radius),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    modifier = modifier.width(236.dp).clip(RoundedCornerShape(radius)).clickable(onClick = onClick),
  ) {
    Column {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
      ) {
        FrameAsyncImage(
          url = imageUrl,
          contentDescription = item.title,
          modifier = Modifier.fillMaxSize(),
          placeholderContent = {
            Image(
              painter = painterResource(R.drawable.ic_frame_mark),
              contentDescription = null,
              modifier = Modifier.size(32.dp),
              alpha = 0.4f,
            )
          },
        )
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                ),
              ),
        )
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.align(Alignment.Center).size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.PlayArrow,
              contentDescription = "Resume",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(24.dp),
            )
          }
        }
        LinearProgressIndicator(
          progress = { fraction },
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
          color = MaterialTheme.colorScheme.primary,
          trackColor = Color.White.copy(alpha = 0.25f),
        )
      }

      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
          Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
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
) {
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
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.size(64.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Image(
          painter = painterResource(R.drawable.ic_frame_mark),
          contentDescription = null,
          modifier = Modifier.size(34.dp),
        )
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
    )
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
      Spacer(Modifier.height(4.dp))
      Button(
        onClick = onPrimaryAction,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      ) {
        Text(primaryActionLabel)
      }
    }
    if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
      OutlinedButton(onClick = onSecondaryAction) {
        Text(secondaryActionLabel)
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
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    options.forEach { (value, label) ->
      FilterChip(
        selected = value == selected,
        onClick = { onSelected(value) },
        label = { Text(label) },
      )
    }
  }
}

@Composable
fun FrameDirectUrlDialog(
  onDismiss: () -> Unit,
  onPlayUrl: (url: String, title: String?) -> Unit,
) {
  var url by remember { mutableStateOf("") }
  var title by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Play Direct Video URL") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter a direct video stream URL (HTTP/HTTPS, HLS .m3u8, DASH, RTSP, or local network link).",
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
          val trimmed = url.trim()
          if (trimmed.isNotEmpty()) {
            onPlayUrl(trimmed, title.trim().ifEmpty { null })
            onDismiss()
          }
        },
        enabled = url.trim().isNotEmpty(),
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

