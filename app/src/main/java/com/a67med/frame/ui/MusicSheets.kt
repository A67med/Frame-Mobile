/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.availableSortFields
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.searchKey
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.library.countOf
import com.a67med.frame.music.MusicScanState
import com.a67med.frame.music.MusicSort
import com.a67med.frame.music.MusicSource
import com.a67med.frame.music.SongAdded
import com.a67med.frame.music.SongPlayed
import com.a67med.frame.music.SongRuleChoices
import com.a67med.frame.music.SongRules
import com.a67med.frame.music.canNamePlaylist
import com.a67med.frame.music.directionLabel
import com.a67med.frame.music.label
import com.a67med.frame.music.songCount
import com.a67med.frame.music.startsAscending
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSegmentedControl
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import org.koin.compose.koinInject

private enum class CoverScale(
  val label: String,
  val row: Int,
  val card: Int,
) {
  SMALL("Small", 40, 108),
  MEDIUM("Medium", 48, 145),
  LARGE("Large", 64, 200),
}

/** The order of one section, and how large its covers are. */
@Composable
internal fun MusicSortSheet(
  tab: MusicTab,
  sort: MusicSort,
  hasCards: Boolean,
  onChange: (MusicSort) -> Unit,
  onDismiss: () -> Unit,
) {
  val preferences = koinInject<BrowserPreferences>()
  val size = if (hasCards) preferences.musicGridCoverArtSize else preferences.musicCoverArtSize
  val stored by size.collectAsState()

  fun CoverScale.value() = if (hasCards) card else row
  FrameSheet(onDismiss = onDismiss, title = "Sort by") {
    FrameSegmentedControl(
      options = listOf(sort.field.startsAscending, !sort.field.startsAscending).map { it to sort.field.directionLabel(it) },
      selected = sort.isAscending,
      onSelected = { onChange(sort.copy(isAscending = it)) },
    )
    FramePanel(Modifier.padding(top = 12.dp)) {
      tab.availableSortFields.forEachIndexed { index, field ->
        if (index > 0) FrameDivider()
        FrameActionRow(
          title = field.label(tab),
          isSelected = field == sort.field,
          onClick = {
            if (field != sort.field) onChange(MusicSort(field, field.startsAscending))
            onDismiss()
          },
        )
      }
    }
    Text(
      "Cover size",
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = FrameTheme.colors.textPrimary,
      modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
    FrameSegmentedControl(
      options = CoverScale.entries.map { it to it.label },
      selected = CoverScale.entries.minBy { kotlin.math.abs(it.value() - stored) },
      onSelected = { size.set(it.value()) },
    )
  }
}

/** Every filter of the Songs page at once. Each change shows behind the sheet and in the number below. */
@Composable
internal fun SongFilterSheet(
  rules: SongRules,
  choices: SongRuleChoices,
  resultCount: Int,
  onChange: (SongRules) -> Unit,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
) {
  FrameSheet(
    onDismiss = onDismiss,
    title = "Filters",
    headerAction = {
      FrameGhostButton(onSave, enabled = !rules.isEmpty, contentColor = FrameTheme.colors.accent) {
        Text("Save as smart playlist", style = MaterialTheme.typography.labelLarge)
      }
    },
    footer = {
      FrameSecondaryButton({ onChange(SongRules.None) }, enabled = !rules.isEmpty, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
        Text("Clear", style = MaterialTheme.typography.labelLarge)
      }
      FrameButton(onDismiss, modifier = Modifier.weight(1.6f).heightIn(min = 48.dp)) {
        Text(
          "Show ${songCount(resultCount)}",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
      }
    },
  ) { SongRuleGroups(rules, choices, onChange) }
}

/** What songs can be chosen by. The filters and the smart playlist editor both use it. */
@Composable
internal fun SongRuleGroups(
  rules: SongRules,
  choices: SongRuleChoices,
  onChange: (SongRules) -> Unit,
) {
  FilterGroup("Favorites") {
    Choice("Only favorites", rules.favoritesOnly) { onChange(rules.copy(favoritesOnly = !rules.favoritesOnly)) }
  }
  NameRule("Genre", "Search genres", choices.genres, rules.genres) { onChange(rules.copy(genres = it)) }
  NameRule("Artist", "Search artists", choices.artists, rules.artists) { onChange(rules.copy(artists = it)) }
  NameRule("Album", "Search albums", choices.albums, rules.albums) { onChange(rules.copy(albums = it)) }
  choices.years?.let { years ->
    YearRange(years, rules.yearFrom, rules.yearTo) { from, to -> onChange(rules.copy(yearFrom = from, yearTo = to)) }
  }
  if (choices.lengths.isNotEmpty()) {
    FilterGroup("Length") {
      choices.lengths.forEach { length ->
        Choice(length.label, length in rules.lengths) { onChange(rules.copy(lengths = rules.lengths.toggled(length))) }
      }
    }
  }
  FilterGroup("Added") {
    FrameChip("Any time", rules.added == null, { onChange(rules.copy(added = null)) })
    SongAdded.entries.forEach { period -> FrameChip(period.label, rules.added == period, { onChange(rules.copy(added = period)) }) }
  }
  FilterGroup("Last played") {
    FrameChip("Any time", rules.played == null, { onChange(rules.copy(played = null)) })
    SongPlayed.entries.forEach { period -> FrameChip(period.label, rules.played == period, { onChange(rules.copy(played = period)) }) }
  }
  if (choices.formats.isNotEmpty()) {
    FilterGroup("Format") {
      choices.formats.forEach { (format, count) ->
        FrameChip(format, format in rules.formats, { onChange(rules.copy(formats = rules.formats.toggled(format))) }, count = count, role = Role.Checkbox)
      }
    }
  }
  if (choices.folders.size > 1 || rules.folders.isNotEmpty()) {
    NameRule("Folder", "Search folders", choices.folders, rules.folders, label = { it.substringAfterLast('/') }) { onChange(rules.copy(folders = it)) }
  }
}

/** The chosen names and the most frequent ones. A library can have thousands, so the others are in a list with a search. */
@Composable
private fun NameRule(
  title: String,
  searchLabel: String,
  choices: List<Pair<String, Int>>,
  chosen: Set<String>,
  label: (String) -> String = { it },
  onChange: (Set<String>) -> Unit,
) {
  if (choices.isEmpty() && chosen.isEmpty()) return
  var isPicking by rememberSaveable { mutableStateOf(false) }
  FilterGroup(title) {
    val known = remember(choices) { choices.toMap() }
    // Names keep their place while they are tapped, so nothing moves under the finger.
    val shown = remember(choices, isPicking) { (chosen + choices.take(FEW).map { it.first }).toList() }
    (shown + (chosen - shown.toSet())).forEach { name ->
      FrameChip(label(name), name in chosen, { onChange(chosen.toggled(name)) }, count = known[name], role = Role.Checkbox)
    }
    if (choices.size > FEW) FrameChip("All ${choices.size}", selected = false, onClick = { isPicking = true }, role = Role.Button)
  }
  if (isPicking) NamePicker(title, searchLabel, choices, chosen, onChange) { isPicking = false }
}

private const val FEW = 8

@Composable
private fun NamePicker(
  title: String,
  searchLabel: String,
  choices: List<Pair<String, Int>>,
  chosen: Set<String>,
  onChange: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  var search by rememberSaveable { mutableStateOf("") }
  val byName = remember(choices) { choices.sortedBy { searchKey(it.first) } }
  val shown = remember(byName, search) { searchKey(search).let { key -> if (key.isEmpty()) byName else byName.filter { key in searchKey(it.first) } } }
  FrameSheet(
    onDismiss = onDismiss,
    title = title,
    subtitle = if (chosen.isEmpty()) null else "${chosen.size} chosen",
    scrollable = false,
    footer = { FrameButton(onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Done", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) } },
  ) {
    FrameSearchField(search, { search = it }, searchLabel, Modifier.fillMaxWidth().padding(bottom = 8.dp))
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
      items(shown, key = { it.first }) { (name, count) ->
        FrameActionRow(name, { onChange(chosen.toggled(name)) }, subtitle = songCount(count), isSelected = name in chosen)
      }
    }
    if (shown.isEmpty()) {
      Text("Nothing matches “${search.trim()}”.", style = MaterialTheme.typography.bodyMedium, color = FrameTheme.colors.textSecondary, modifier = Modifier.padding(vertical = 24.dp))
    }
  }
}

/** Begins a playlist: one to fill by hand, or one that fills itself. */
@Composable
internal fun NewPlaylistSheet(
  onCreate: (String) -> Unit,
  onSmart: () -> Unit,
  onDismiss: () -> Unit,
) {
  var name by rememberSaveable { mutableStateOf("") }
  FrameSheet(onDismiss = onDismiss, title = "New playlist") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      FrameTextField(name, { name = it.take(80) }, placeholder = "Name", modifier = Modifier.weight(1f))
      FrameButton({ onCreate(name) }, enabled = canNamePlaylist(name)) { Text("Create", style = MaterialTheme.typography.labelLarge) }
    }
    FramePanel(Modifier.padding(top = 14.dp)) {
      FrameActionRow("Smart playlist", onSmart, subtitle = "Fills itself by rules you choose, such as genre or year", icon = Icons.RoundedFilled.AutoAwesome)
    }
  }
}

/** Where the music library is looked after. */
@Composable
internal fun MusicManageSheet(
  scan: MusicScanState,
  sources: List<MusicSource>,
  copies: Int,
  hiddenPlaylists: Int,
  onScan: () -> Unit,
  onStopScan: () -> Unit,
  onAddFolder: () -> Unit,
  onShowHiddenPlaylists: () -> Unit,
  onOpen: (Screen) -> Unit,
  onDismiss: () -> Unit,
) {
  FrameSheet(onDismiss = onDismiss, title = "Manage music") {
    MusicScanCard(scan, songs = sources.sumOf { it.songCount }, hasFolders = sources.isNotEmpty(), onScan = onScan, onStop = onStopScan)
    FramePanel(Modifier.padding(top = 12.dp)) {
      val lost = sources.count { it.access != FolderAccess.AVAILABLE }
      FrameActionRow(
        title = "Folders",
        subtitle = if (sources.isEmpty()) "Choose where your music is" else sources.joinToString(limit = 3) { it.name },
        icon = Icons.RoundedFilled.FolderOpen,
        trailing = if (lost > 0) ({ FrameStatusLabel("$lost not readable", FrameTone.WARNING) }) else null,
        onClick = { if (sources.isEmpty()) onAddFolder() else onOpen(FrameMusicSettingsScreen) },
      )
      FrameDivider()
      CareRow("Duplicates", "The same song in more than one file", Icons.RoundedFilled.Layers, copies) { onOpen(FrameMusicDuplicatesScreen) }
    }
    FramePanel(Modifier.padding(top = 12.dp)) {
      FrameActionRow("New smart playlist", { onOpen(FrameSmartPlaylistEditScreen()) }, subtitle = "Fills itself by rules you choose", icon = Icons.RoundedFilled.AutoAwesome)
      if (hiddenPlaylists > 0) {
        FrameDivider()
        FrameActionRow(
          "Show hidden smart playlists",
          onShowHiddenPlaylists,
          subtitle = countOf(hiddenPlaylists, "playlist"),
          icon = Icons.RoundedFilled.Visibility,
        )
      }
      FrameDivider()
      FrameActionRow("Music settings", { onOpen(FrameMusicSettingsScreen) }, subtitle = "Playback, sections, artwork and lyrics", icon = Icons.RoundedFilled.Tune)
    }
  }
}

/** Looks for new songs, or shows how far that is. */
@Composable
internal fun MusicScanCard(
  scan: MusicScanState,
  songs: Int,
  hasFolders: Boolean,
  onScan: () -> Unit,
  onStop: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  FramePanel(modifier) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
      if (scan.isScanning) {
        FrameScanStatus(scan.message, scan.progress, onStop)
      } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
              if (scan.wasStopped) "Scan stopped" else if (hasFolders) songCount(songs) else "No folders yet",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.textPrimary,
            )
            Text(
              if (scan.wasStopped) "What was found is kept. The next scan goes on from there." else "Frame looks for changes when you open Music",
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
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

internal val MusicScanState.message: String get() = if (total == 0) "Looking through your folders" else "Reading $read of ${songCount(total)}"
