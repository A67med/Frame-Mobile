/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.library.LibraryHealth
import com.a67med.frame.library.LibraryScanState
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatAgo
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameRangeSlider
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSegmentedControl
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import kotlin.math.roundToInt

@Composable
internal fun LibrarySortSheet(
  criteria: List<LibrarySortCriterion>,
  spec: LibrarySortSpec,
  onChange: (LibrarySortSpec) -> Unit,
  onDismiss: () -> Unit,
) {
  val current = spec.criterion.takeIf { it in criteria } ?: LibrarySortCriterion.ADDED_DATE
  FrameSheet(onDismiss = onDismiss, title = "Sort by") {
    FrameSegmentedControl(
      options = listOf(current.defaultAscending, !current.defaultAscending).map { it to current.directionLabel(it) },
      selected = spec.ascending,
      onSelected = { onChange(LibrarySortSpec(current, it)) },
    )
    FramePanel(Modifier.padding(top = 12.dp)) {
      criteria.forEachIndexed { index, criterion ->
        if (index > 0) FrameDivider()
        FrameActionRow(
          title = criterion.label,
          isSelected = criterion == current,
          onClick = {
            if (criterion != current) onChange(LibrarySortSpec(criterion, criterion.defaultAscending))
            onDismiss()
          },
        )
      }
    }
  }
}

/** Every filter at once. Each change shows in the library behind the sheet and in the number below. */
@Composable
internal fun LibraryFilterSheet(
  filters: LibraryFilters,
  choices: FilterChoices,
  folderNames: Map<Long, String>,
  isForShows: Boolean,
  unidentifiedOnly: Boolean,
  resultCount: Int,
  isFiltered: Boolean,
  onChange: (LibraryFilters) -> Unit,
  onUnidentifiedOnlyChange: (Boolean) -> Unit,
  onClear: () -> Unit,
  onDismiss: () -> Unit,
) {
  FrameSheet(
    onDismiss = onDismiss,
    title = "Filters",
    footer = {
      FrameSecondaryButton(onClear, enabled = isFiltered, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
        Text("Clear", style = MaterialTheme.typography.labelLarge)
      }
      FrameButton(onDismiss, modifier = Modifier.weight(1.6f).heightIn(min = 48.dp)) {
        Text(
          "Show ${countOf(resultCount, if (isForShows) "show" else "movie")}",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
      }
    },
  ) {
    FilterGroup("Progress") {
      WatchState.entries.forEach { state ->
        Choice(state.label, state in filters.states) { onChange(filters.copy(states = filters.states.toggled(state))) }
      }
    }
    if (choices.genres.isNotEmpty() || filters.genres.isNotEmpty()) {
      var showsAll by rememberSaveable { mutableStateOf(false) }
      FilterGroup("Genre") {
        val shown = if (showsAll) choices.genres else choices.genres.filterIndexed { index, (name, _) -> index < 9 || name in filters.genres }
        shown.forEach { (name, count) ->
          FrameChip(
            label = name,
            count = count,
            selected = name in filters.genres,
            role = Role.Checkbox,
            onClick = { onChange(filters.copy(genres = filters.genres.toggled(name))) },
          )
        }
        val rest = choices.genres.size - shown.size
        if (rest > 0) FrameChip("$rest more", selected = false, onClick = { showsAll = true }, role = Role.Button)
      }
    }
    choices.years?.let { years -> YearRange(years, filters.yearFrom, filters.yearTo) { from, to -> onChange(filters.copy(yearFrom = from, yearTo = to)) } }
    if (choices.hasRatings) {
      FilterGroup("Rating") {
        listOf(0, 5, 6, 7, 8).forEach { rating ->
          FrameChip(if (rating == 0) "Any" else "★ $rating and up", filters.minRating == rating, { onChange(filters.copy(minRating = rating)) })
        }
      }
    }
    if (!isForShows && choices.lengths.isNotEmpty()) {
      FilterGroup("Length") {
        choices.lengths.forEach { range ->
          Choice(range.label, range in filters.lengths) { onChange(filters.copy(lengths = filters.lengths.toggled(range))) }
        }
      }
    }
    if (choices.qualities.isNotEmpty()) {
      FilterGroup("Picture", hint = "From the file name") {
        choices.qualities.forEach { quality ->
          Choice(quality.label, quality in filters.qualities) { onChange(filters.copy(qualities = filters.qualities.toggled(quality))) }
        }
      }
    }
    FilterGroup("Added") {
      FrameChip("Any time", filters.added == null, { onChange(filters.copy(added = null)) })
      AddedPeriod.entries.forEach { period ->
        FrameChip(period.label, filters.added == period, { onChange(filters.copy(added = period)) })
      }
    }
    FilterGroup("Last played") {
      FrameChip("Any time", filters.played == null, { onChange(filters.copy(played = null)) })
      PlayedPeriod.entries.forEach { period ->
        FrameChip(period.label, filters.played == period, { onChange(filters.copy(played = period)) })
      }
    }
    if (choices.folders.size > 1 || filters.folders.isNotEmpty()) {
      FilterGroup("Folder") {
        choices.folders.sortedBy { folderNames[it]?.lowercase() }.forEach { id ->
          Choice(folderNames[id] ?: "Folder", id in filters.folders) { onChange(filters.copy(folders = filters.folders.toggled(id))) }
        }
      }
    }
    if (!isForShows) {
      FilterGroup("Details") {
        Choice("Not identified", unidentifiedOnly) { onUnidentifiedOnlyChange(!unidentifiedOnly) }
      }
    }
  }
}

internal fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

@Composable
internal fun Choice(
  label: String,
  isChosen: Boolean,
  onClick: () -> Unit,
) = FrameChip(label, isChosen, onClick, role = Role.Checkbox)

@Composable
internal fun FilterGroup(
  title: String,
  hint: String? = null,
  content: @Composable () -> Unit,
) {
  val colors = FrameTheme.colors
  Column(Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
      if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
    // Every chip already brings the room its touch target needs above and below.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
  }
}

/** Null for either end means that it is open. */
@Composable
internal fun YearRange(
  years: IntRange,
  yearFrom: Int?,
  yearTo: Int?,
  onChange: (from: Int?, to: Int?) -> Unit,
) {
  val colors = FrameTheme.colors
  val stored = (yearFrom ?: years.first).coerceIn(years).toFloat()..(yearTo ?: years.last).coerceIn(years).toFloat()
  // Follows the finger. The list is filtered when the finger is lifted.
  var range by remember(stored.start, stored.endInclusive) { mutableStateOf(stored) }
  val from = range.start.roundToInt()
  val to = range.endInclusive.roundToInt()
  Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        "Year",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = colors.textPrimary,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
      Text(
        if (from == years.first && to == years.last) "Any" else if (from == to) "$from" else "$from–$to",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
      )
    }
    FrameRangeSlider(
      value = range,
      onValueChange = { range = it },
      valueRange = years.first.toFloat()..years.last.toFloat(),
      steps = (years.last - years.first - 1).coerceAtLeast(0),
      onValueChangeFinished = { onChange(from.takeIf { it > years.first }, to.takeIf { it < years.last }) },
      modifier = Modifier.semantics { contentDescription = "Years" },
    )
  }
}

/** Where the library is looked after: what needs attention, the folders, and its other views. */
@Composable
internal fun LibraryManageSheet(
  health: LibraryHealth?,
  scan: LibraryScanState,
  onScan: () -> Unit,
  onStopScan: () -> Unit,
  onOpen: (Screen) -> Unit,
  onOpenFile: () -> Unit,
  onDismiss: () -> Unit,
) {
  FrameSheet(onDismiss = onDismiss, title = "Manage library") {
    val folders = health?.folders.orEmpty()
    val lastScan = folders.maxOfOrNull { it.lastScannedAt } ?: 0L
    FrameScanCard(scan, lastScan, hasFolders = folders.isNotEmpty(), onScan = onScan, onStop = onStopScan)
    FramePanel(Modifier.padding(top = 12.dp)) {
      val lost = health?.foldersToReconnect?.size ?: 0
      FrameActionRow(
        title = "Folders",
        subtitle = if (folders.isEmpty()) "Choose where your movies and shows are" else countOf(folders.size, "folder"),
        icon = Icons.RoundedFilled.FolderOpen,
        trailing = if (lost > 0) ({ FrameStatusLabel("$lost not readable", FrameTone.WARNING) }) else null,
        onClick = { onOpen(FrameSourceFoldersScreen) },
      )
      FrameDivider()
      CareRow("Not identified", "Files without details", Icons.RoundedFilled.Label, health?.unidentifiedCount) { onOpen(FrameUnidentifiedScreen) }
      FrameDivider()
      CareRow("Duplicates", "Copies and versions of one title", Icons.RoundedFilled.Layers, health?.duplicates?.size) { onOpen(FrameDuplicatesScreen) }
      FrameDivider()
      CareRow("Missing files", "In the library, but no longer found", Icons.RoundedFilled.FileMissing, health?.missing?.size) { onOpen(FrameMissingFilesScreen) }
      FrameDivider()
      FrameActionRow("Hidden movies", { onOpen(FrameHiddenMoviesScreen) }, icon = Icons.RoundedFilled.VisibilityOff)
    }
    FramePanel(Modifier.padding(top = 12.dp)) {
      FrameActionRow("Collections", { onOpen(FrameCollectionsScreen) }, icon = Icons.RoundedFilled.Collections)
      FrameDivider()
      FrameActionRow("Insights", { onOpen(FrameInsightsScreen) }, icon = Icons.RoundedFilled.Insights)
      FrameDivider()
      FrameActionRow("Open a video", onOpenFile, subtitle = "Without adding it to the library", icon = Icons.RoundedFilled.PlayCircle)
    }
  }
}

@Composable
internal fun CareRow(
  title: String,
  subtitle: String,
  icon: app.gyrolet.mpvrx.ui.icons.AppIcon,
  count: Int?,
  onClick: () -> Unit,
) {
  FrameActionRow(
    title = title,
    subtitle = subtitle,
    icon = icon,
    trailing =
      count?.takeIf { it > 0 }?.let {
        { Text("$it", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = FrameTheme.colors.textPrimary) }
      },
    onClick = onClick,
  )
}

/** Starts a scan, or shows how far the running one is. */
@Composable
internal fun FrameScanCard(
  scan: LibraryScanState,
  lastScanAt: Long,
  hasFolders: Boolean,
  onScan: () -> Unit,
  onStop: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  FramePanel(modifier) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
      if (scan.isScanning) {
        FrameScanStatus(scan, onStop)
      } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val error = scan.lastError
            Text(
              when {
                error != null -> "The last scan had a problem"
                scan.wasStopped -> "Scan stopped"
                lastScanAt <= 0L -> "Not scanned yet"
                else -> "Scanned ${formatAgo(lastScanAt)}"
              },
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.textPrimary,
            )
            Text(
              error ?: if (scan.wasStopped) "What was found is kept. The next scan goes on from there." else "Unchanged files are skipped",
              style = MaterialTheme.typography.bodySmall,
              color = if (error != null) colors.error else colors.textSecondary,
            )
          }
          FrameSecondaryButton(onScan, enabled = hasFolders, modifier = Modifier.heightIn(min = 44.dp)) {
            Text("Scan now", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}

/** A scan at work, with a way to stop it. What it already found stays. */
@Composable
internal fun FrameScanStatus(
  scan: LibraryScanState,
  onStop: () -> Unit,
  modifier: Modifier = Modifier,
) = FrameScanStatus(scan.statusMessage.ifBlank { "Scanning" }, scan.progress, onStop, modifier)

@Composable
internal fun FrameScanStatus(
  message: String,
  /** Null while it is not known how much there is to do. */
  progress: Float?,
  onStop: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      FrameGhostButton(onStop) { Text("Stop", style = MaterialTheme.typography.labelLarge) }
    }
    if (progress != null) {
      LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().clip(CircleShape), colors.accent, colors.progressTrack)
    } else {
      LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), colors.accent, colors.progressTrack)
    }
  }
}
