/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.DuplicateGroup
import com.a67med.frame.library.FrameLibraryHealth
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.VersionTraits
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatAgo
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameRadioButton
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSelection
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

/** What a file is and where it lies, for lists that are about files rather than titles. */
@Composable
internal fun LibraryMediaEntity.fileLine(folderNames: Map<Long, String> = emptyMap()): String {
  val context = LocalContext.current
  val place = relativePath.substringBeforeLast('/', "").ifBlank { null }
  return listOfNotNull(
    fileSize.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
    listOfNotNull(folderNames[folderId], place).joinToString(" / ").ifBlank { null },
  ).joinToString(" · ")
}

@Composable
internal fun CareText(text: String) {
  Text(text, style = MaterialTheme.typography.bodyMedium, color = FrameTheme.colors.textSecondary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
}

internal fun LazyListScope.careIntro(content: @Composable () -> Unit) {
  item(key = "intro", contentType = "intro") {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
  }
}

@Composable
internal fun CareEmpty(
  icon: AppIcon,
  title: String,
  message: String,
) {
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { FrameEmptyState(title, message, icon = icon) }
}

@Composable
internal fun rememberIsScrolled(state: LazyListState): Boolean {
  val scrolled by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 8 } }
  return scrolled
}

/** Files Frame could not name. A show is matched once for all of its episodes. */
@Serializable
object FrameUnidentifiedScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val manager = koinInject<SmartLibraryManager>()
    val preferences = koinInject<FramePreferences>()
    val health by koinInject<FrameLibraryHealth>().health.collectAsState()
    val scan by manager.scanState.collectAsState()
    val key by preferences.tmdbApiKey.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val actions = rememberFrameMediaActions(snackbar, onSelect = { selected = listOf(it) })
    val listState = rememberLazyListState()
    var editingKey by rememberSaveable { mutableStateOf(false) }
    val movies = health?.unidentifiedMovies.orEmpty()
    val shows = health?.unidentifiedShows.orEmpty().toList()
    val folderNames = remember(health) { health?.folders.orEmpty().associate { it.id to it.displayName } }
    LaunchedEffect(movies) { selected = selected.filter { key -> movies.any { it.selectionKey == key } } }

    fun toggle(key: String) {
      selected = if (key in selected) selected - key else selected + key
    }

    FrameScreen(
      title = "Not identified",
      subtitle = health?.takeIf { it.unidentifiedCount > 0 }?.let { countOf(movies.size + shows.sumOf { show -> show.second.size }, "file") },
      onBack = { backStack.popSafely() },
      isScrolled = rememberIsScrolled(listState),
      snackbar = snackbar,
      selection =
        if (selected.isEmpty()) {
          null
        } else {
          FrameSelection(selected.size, { selected = emptyList() }) {
            FrameIconButton({ selected = movies.map { it.selectionKey } }, Icons.RoundedFilled.Checklist, "Select all", containerColor = Color.Transparent)
            FrameIconButton(
              {
                val chosen = movies.filter { it.selectionKey in selected }
                selected = emptyList()
                actions.hide(chosen)
              },
              Icons.RoundedFilled.VisibilityOff,
              "Hide from the library",
              containerColor = Color.Transparent,
            )
          }
        },
    ) { bars ->
      when {
        health == null -> {}
        movies.isEmpty() && shows.isEmpty() ->
          CareEmpty(Icons.RoundedFilled.CheckCircle, "Everything is identified", "Files Frame can’t find details for are listed here.")
        else ->
          LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            careIntro {
              CareText("Frame reads titles from file names and looks them up at TMDB. Choose the right title for the files it couldn’t place, or hide the ones that aren’t films.")
              if (scan.isScanning) {
                FrameScanStatus(scan, manager::stopScan)
              } else {
                FrameSecondaryButton(
                  onClick = { if (key.isBlank()) editingKey = true else manager.startScan(forceRematchUnmatched = true) },
                  modifier = Modifier.heightIn(min = 44.dp),
                ) { Text(if (key.isBlank()) "Set up TMDB" else "Look everything up again", style = MaterialTheme.typography.labelLarge) }
              }
            }
            if (shows.isNotEmpty()) {
              item(key = "shows", contentType = "title") { FrameSectionHeader("Shows", horizontalPadding = 4.dp) }
              items(shows, key = { it.first }, contentType = { "row" }) { (showKey, episodes) ->
                val first = episodes.first()
                FrameMediaRow(
                  title = first.title,
                  subtitle = countOf(episodes.size, "episode"),
                  supporting = first.fileLine(folderNames),
                  supportingLines = 1,
                  localUri = first.documentUri,
                  placeholder = Icons.RoundedFilled.Tv,
                  onClick = { if (selected.isEmpty()) actions.match(first, episodes.drop(1)) },
                  onClickLabel = "Find details",
                  onLongClick = { if (selected.isEmpty()) actions.showSeries(showKey) },
                  trailing = { FindLabel(selected.isEmpty()) { actions.match(first, episodes.drop(1)) } },
                  modifier = frameItemMotion(),
                )
              }
            }
            if (movies.isNotEmpty()) {
              item(key = "movies", contentType = "title") { FrameSectionHeader("Movies and clips", horizontalPadding = 4.dp) }
              items(movies, key = { it.selectionKey }, contentType = { "row" }) { movie ->
                FrameMediaRow(
                  title = movie.title,
                  subtitle = movie.fileName,
                  supporting = movie.fileLine(folderNames),
                  supportingLines = 1,
                  localUri = movie.documentUri,
                  placeholder = Icons.RoundedFilled.Movie,
                  isSelected = if (selected.isEmpty()) null else movie.selectionKey in selected,
                  onClick = { if (selected.isEmpty()) actions.match(movie) else toggle(movie.selectionKey) },
                  onClickLabel = if (selected.isEmpty()) "Find details" else null,
                  onLongClick = { if (selected.isEmpty()) actions.show(movie) else toggle(movie.selectionKey) },
                  trailing = { FindLabel(selected.isEmpty()) { actions.match(movie) } },
                  modifier = frameItemMotion(),
                )
              }
            }
          }
      }
    }
    if (editingKey) TmdbDialog(onClose = { editingKey = false })
  }
}

@Composable
private fun FindLabel(
  isVisible: Boolean,
  onClick: () -> Unit,
) {
  if (isVisible) FrameGhostButton(onClick, contentColor = FrameTheme.colors.accent) { Text("Find", style = MaterialTheme.typography.labelLarge) }
}

/** The same file twice, and different versions of a title. What goes is the user's decision alone. */
@Serializable
object FrameDuplicatesScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val manager = koinInject<SmartLibraryManager>()
    val health by koinInject<FrameLibraryHealth>().health.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val actions = rememberFrameMediaActions(snackbar)
    val listState = rememberLazyListState()
    var kind by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val all = health?.duplicates.orEmpty()
    val copies = all.count { it.isCopy }
    val hasBoth = copies in 1 until all.size
    val shown = if (kind == null || !hasBoth) all else all.filter { it.isCopy == kind }
    val folderNames = remember(health) { health?.folders.orEmpty().associate { it.id to it.displayName } }

    FrameScreen(
      title = "Duplicates",
      subtitle = if (all.isEmpty()) null else "${countOf(all.size, "title")} in more than one file",
      onBack = { backStack.popSafely() },
      isScrolled = rememberIsScrolled(listState),
      snackbar = snackbar,
    ) { bars ->
      when {
        health == null -> {}
        all.isEmpty() ->
          CareEmpty(Icons.RoundedFilled.Layers, "No duplicates", "When the same movie or episode is in your folders more than once, you can compare the files here.")
        else ->
          LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
            careIntro {
              CareText("Frame shows these as one title. Choose which file it plays, or remove files you don’t need. Nothing is deleted without you.")
              if (hasBoth) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FrameChip("All", kind == null, { kind = null }, count = all.size)
                  FrameChip("Same file", kind == true, { kind = true }, count = copies)
                  FrameChip("Versions", kind == false, { kind = false }, count = all.size - copies)
                }
              }
            }
            items(shown, key = { it.key }, contentType = { "group" }) { group ->
              DuplicatePanel(
                group = group,
                folderNames = folderNames,
                spare = Formatter.formatShortFileSize(context, group.spareBytes),
                onChoose = { file -> scope.launch { manager.setPreferredVersion(file.id, group.files.map { it.id }) } },
                onMore = actions::show,
                modifier = frameItemMotion(),
              )
            }
            if (shown.any { group -> group.files.any { it.mediaKind == LocalMediaKind.EPISODE.name } }) {
              item(key = "note") { CareText("Frame deletes movie files only. Extra episode files can be removed with a file manager.") }
            }
          }
      }
    }
  }
}

@Composable
private fun DuplicatePanel(
  group: DuplicateGroup,
  folderNames: Map<Long, String>,
  spare: String,
  onChoose: (LibraryMediaEntity) -> Unit,
  onMore: (LibraryMediaEntity) -> Unit,
  modifier: Modifier,
) {
  // Files without details are not known to be one title, so there is no version to choose.
  val isOneTitle = group.key.startsWith("title:")
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FrameSectionHeader(
      group.title,
      subtitle = if (group.isCopy) "The same file ${countOf(group.files.size, "time")} · $spare to spare" else "${group.files.size} versions",
      horizontalPadding = 4.dp,
    )
    FramePanel {
      group.files.forEachIndexed { index, file ->
        if (index > 0) FrameDivider()
        val traits = VersionTraits.of(file.fileName).labels.joinToString(" · ")
        FrameActionRow(
          title = if (group.isCopy || traits.isBlank()) file.fileName else traits,
          subtitle = listOfNotNull(if (group.isCopy || traits.isBlank()) null else file.fileName, file.fileLine(folderNames)).joinToString("\n"),
          isSelected = if (isOneTitle) index == 0 else null,
          onClick = if (isOneTitle) ({ onChoose(file) }) else null,
          trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (isOneTitle) FrameRadioButton(selected = index == 0, onClick = null)
              FrameIconButton({ onMore(file) }, Icons.RoundedFilled.MoreVert, "Actions for ${file.fileName}", containerColor = Color.Transparent)
            }
          },
        )
      }
    }
  }
}

/** Files a finished scan did not find any more. Their history stays, whatever is decided here. */
@Serializable
object FrameMissingFilesScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val manager = koinInject<SmartLibraryManager>()
    val health by koinInject<FrameLibraryHealth>().health.collectAsState()
    val scan by manager.scanState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var selected by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }
    var forgetting by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }
    val missing = health?.missing.orEmpty()
    val lost = health?.foldersToReconnect.orEmpty()
    val folderNames = remember(health) { health?.folders.orEmpty().associate { it.id to it.displayName } }
    LaunchedEffect(missing) { selected = selected.filter { id -> missing.any { it.id == id } } }

    fun toggle(id: Long) {
      selected = if (id in selected) selected - id else selected + id
    }

    FrameScreen(
      title = "Missing files",
      subtitle = if (missing.isEmpty()) null else countOf(missing.size, "file"),
      onBack = { backStack.popSafely() },
      isScrolled = rememberIsScrolled(listState),
      snackbar = snackbar,
      selection =
        if (selected.isEmpty()) {
          null
        } else {
          FrameSelection(selected.size, { selected = emptyList() }) {
            FrameIconButton({ selected = missing.map { it.id } }, Icons.RoundedFilled.Checklist, "Select all", containerColor = Color.Transparent)
            FrameIconButton({ forgetting = selected }, Icons.RoundedFilled.Delete, "Forget these files", containerColor = Color.Transparent)
          }
        },
    ) { bars ->
      when {
        health == null -> {}
        missing.isEmpty() && lost.isEmpty() ->
          CareEmpty(Icons.RoundedFilled.CheckCircle, "Nothing is missing", "Files that disappear from your folders are listed here, so you can bring them back or forget them.")
        else ->
          LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            careIntro {
              if (lost.isNotEmpty()) {
                FramePanel {
                  FrameActionRow(
                    title = if (lost.size == 1) "“${lost.first().displayName}” can’t be read" else "${lost.size} folders can’t be read",
                    subtitle = "Their files aren’t missing. They come back with the folder.",
                    icon = Icons.RoundedFilled.LinkOff,
                    trailing = { com.a67med.frame.theme.FrameStatusLabel("Check", FrameTone.WARNING) },
                    onClick = { backStack.navigateTo(FrameSourceFoldersScreen) },
                  )
                }
              }
              if (missing.isNotEmpty()) {
                CareText("These files were moved out of your folders, renamed beyond recognition or deleted. Put them back and scan, or forget them. Your history stays either way.")
                if (scan.isScanning) {
                  FrameScanStatus(scan, manager::stopScan)
                } else {
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FrameButton({ manager.startScan() }, modifier = Modifier.heightIn(min = 44.dp)) { Text("Check again", style = MaterialTheme.typography.labelLarge) }
                    FrameSecondaryButton({ forgetting = missing.map { it.id } }, modifier = Modifier.heightIn(min = 44.dp)) {
                      Text("Forget all", style = MaterialTheme.typography.labelLarge)
                    }
                  }
                }
              }
            }
            items(missing, key = { it.id }, contentType = { "row" }) { file ->
              FrameMediaRow(
                title = listOfNotNull(file.title, com.a67med.frame.library.episodeCode(file.seasonNumber, file.episodeNumber)).joinToString(" · "),
                subtitle = file.fileName,
                supporting = listOfNotNull(file.missingSince?.let { "Noticed ${formatAgo(it)}" }, file.fileLine(folderNames).ifBlank { null }).joinToString(" · "),
                imageUrl = FrameTmdbClient.posterUrl(file.posterPath, "w185"),
                placeholder = Icons.RoundedFilled.FileMissing,
                dimmed = true,
                isSelected = if (selected.isEmpty()) null else file.id in selected,
                onClick = { toggle(file.id) },
                onClickLabel = "Select",
                modifier = frameItemMotion(),
              )
            }
          }
      }
    }

    if (forgetting.isNotEmpty()) {
      FrameDialog(
        onDismissRequest = { forgetting = emptyList() },
        title = if (forgetting.size == 1) "Forget this file?" else "Forget ${forgetting.size} files?",
        subtitle = "Frame removes the entries and the details you chose for them. If the files come back, they are found as new.",
        confirmLabel = "Forget",
        confirmDestructive = true,
        onConfirm = {
          val ids = forgetting
          forgetting = emptyList()
          selected = emptyList()
          scope.launch {
            manager.forgetMissing(ids)
            snackbar.showSnackbar(if (ids.size == 1) "Forgot 1 file" else "Forgot ${ids.size} files")
          }
        },
      )
    }
  }
}
