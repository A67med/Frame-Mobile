/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.PlayerSheetAction
import app.gyrolet.mpvrx.presentation.components.videoPanelMotion
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.player.Sheets
import app.gyrolet.mpvrx.ui.player.SubtitleEntry
import app.gyrolet.mpvrx.ui.player.SubtitleFileBrowser
import app.gyrolet.mpvrx.ui.player.SubtitleFolder
import app.gyrolet.mpvrx.ui.theme.AppMotion
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class FolderPage(
  val folder: SubtitleFolder?,
  val entries: List<SubtitleEntry>,
  val error: Boolean = false,
)

@Composable
internal fun SubtitleFilesSheet(
  viewModel: PlayerViewModel,
  onReturn: () -> Unit,
  onDismissRequest: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  val session = remember { PlaybackSession.state.value }
  val scope = rememberCoroutineScope()
  val colors = FrameTheme.colors
  val locations = stringResource(R.string.tv_picker_storage_locations)
  var browser by remember { mutableStateOf<SubtitleFileBrowser?>(null) }
  var roots by remember { mutableStateOf(emptyList<SubtitleFolder>()) }
  var folder by remember { mutableStateOf<SubtitleFolder?>(null) }
  var page by remember { mutableStateOf<FolderPage?>(null) }
  var adding by remember { mutableStateOf(false) }
  var loadFailed by remember { mutableStateOf(false) }

  fun navigate(target: SubtitleFolder?) {
    loadFailed = false
    folder = target
  }

  fun select(uri: Uri) {
    if (adding) return
    adding = true
    loadFailed = false
    scope.launch {
      try {
        val loaded = withContext(Dispatchers.IO) {
          viewModel.addSubtitleSuspend(uri, select = true, silent = true, browserGeneration = session.generation)
        }
        if (loaded && viewModel.sheetShown.value == Sheets.SubtitleFiles) onReturn() else loadFailed = true
      } finally {
        adding = false
      }
    }
  }

  LaunchedEffect(Unit) {
    try {
      val (source, start) = withContext(Dispatchers.IO) {
        val source = SubtitleFileBrowser(context, viewModel::isValidSubtitleFile)
        source to source.locations(requireNotNull(session.currentItem))
      }
      roots = start.first
      folder = start.second
      browser = source
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      page = FolderPage(null, emptyList(), error = true)
    }
  }

  LaunchedEffect(browser, folder) {
    val source = browser ?: return@LaunchedEffect
    val target = folder
    page = try {
      val entries = if (target == null) roots.map { SubtitleEntry(it.uri, it.name, true) }
      else withContext(Dispatchers.IO) { source.children(target) }
      FolderPage(target, entries)
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      FolderPage(target, emptyList(), error = true)
    }
  }

  PlayerSheet(
    title = stringResource(R.string.player_subtitle_files),
    leadingIcon = Icons.RoundedFilled.FolderOpen,
    onDismissRequest = onDismissRequest,
    actions = {
      PlayerSheetAction(Icons.RoundedFilled.ArrowBack, stringResource(R.string.btn_label_subtitles), onReturn)
      PlayerSheetAction(Icons.RoundedFilled.SdCard, locations, { navigate(null) }, enabled = !adding && folder != null)
    },
  ) {
    val sheetShown by viewModel.sheetShown.collectAsState()
    BackHandler(enabled = sheetShown == Sheets.SubtitleFiles) {
      if (folder != null) navigate(folder?.parent) else onReturn()
    }
    Column(Modifier.fillMaxSize()) {
      if (loadFailed) {
        Text(
          stringResource(R.string.player_subtitle_load_error),
          Modifier.padding(PlayerPanelTokens.inset),
          color = colors.error,
          style = MaterialTheme.typography.bodySmall,
        )
      }
      Box(Modifier.fillMaxWidth().weight(1f)) {
        Crossfade(
          targetState = page,
          animationSpec = videoPanelMotion(AppMotion.playerReducedMotion()),
          label = "subtitle_folders",
        ) { current ->
          if (current == null) return@Crossfade
          val parent = current.folder
          val enabled = current === page && parent == folder && !adding
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PlayerPanelTokens.contentPadding,
            verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
          ) {
            item {
              Text(
                parent?.breadcrumb ?: locations,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary,
              )
            }
            if (parent != null) {
              item {
                FileRow(Icons.RoundedFilled.DriveFolderUpload, "...  " + (parent.parent?.name ?: locations), enabled) {
                  navigate(parent.parent)
                }
              }
            }
            if (current.error || current.entries.isEmpty()) {
              item {
                Text(
                  stringResource(
                    when {
                      current.error -> R.string.player_subtitle_directory_error
                      parent == null -> R.string.player_subtitle_no_storage
                      else -> R.string.player_subtitle_folder_empty
                    },
                  ),
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.textSecondary,
                )
              }
            }
            items(current.entries, key = { it.uri.toString() }) { entry ->
              FileRow(
                if (entry.directory) Icons.RoundedFilled.Folder else Icons.RoundedFilled.InsertDriveFile,
                entry.name,
                enabled,
              ) {
                when {
                  !entry.directory -> select(entry.uri)
                  parent == null -> roots.firstOrNull { it.uri == entry.uri }?.let(::navigate)
                  else -> navigate(SubtitleFolder(entry.uri, entry.name, parent))
                }
              }
            }
          }
        }
        if (adding || page == null || page?.folder != folder) {
          CircularProgressIndicator(Modifier.align(Alignment.Center).size(PlayerPanelTokens.icon), strokeWidth = 2.dp)
        }
      }
    }
  }
}

@Composable
private fun FileRow(icon: AppIcon, name: String, enabled: Boolean, onClick: () -> Unit) {
  val colors = FrameTheme.colors
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = FrameRadius.CardShape,
    color = colors.surfacePanel,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      Icon(
        icon,
        null,
        modifier = Modifier.size(PlayerPanelTokens.icon),
        tint = if (icon == Icons.RoundedFilled.InsertDriveFile) colors.iconPrimary else colors.accent,
      )
      Text(name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
  }
}
