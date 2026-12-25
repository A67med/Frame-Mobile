/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.FolderAccess
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.library.DocumentKey
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatAgo
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameIconTile
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

/** The folders Frame looks into, whether it can read them, and the ones it leaves out. */
@Serializable
object FrameSourceFoldersScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val dao = koinInject<LibraryDao>()
    val manager = koinInject<SmartLibraryManager>()
    val preferences = koinInject<FramePreferences>()
    val loaded by remember(dao) { dao.observeFolders() }.collectAsState(null)
    val excluded by preferences.excludedFolders.collectAsState()
    val scan by manager.scanState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var removingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reconnectingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val folders = loaded.orEmpty()

    fun say(message: String) {
      scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(message)
      }
    }

    val add =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
          scope.launch {
            manager
              .addSelectedFolder(uri)
              .onSuccess { manager.startScan(forceRematchUnmatched = true, folderIds = setOf(it.id)) }
              .onFailure { say("Couldn’t save access to that folder") }
          }
        }
      }
    val reconnect =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val folder = folders.firstOrNull { it.id == reconnectingId }
        reconnectingId = null
        if (uri == null || folder == null) return@rememberLauncherForActivityResult
        if (DocumentKey.from(uri) != DocumentKey.from(folder.treeUri.toUri())) {
          say("That is a different folder. Choose “${folder.displayName}” to get it back.")
          return@rememberLauncherForActivityResult
        }
        scope.launch {
          manager
            .addSelectedFolder(uri)
            .onSuccess { manager.startScan(folderIds = setOf(it.id)) }
            .onFailure { say("Couldn’t save access to that folder") }
        }
      }
    val exclude =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { manager.setFolderExcluded(uri, true).onFailure { say("Couldn’t leave out that folder") } }
      }

    FrameScreen(
      title = "Video folders",
      onBack = { backStack.popSafely() },
      isScrolled = scrolled,
      snackbar = snackbar,
      actions = { FrameIconButton({ add.launch(null) }, Icons.RoundedFilled.Add, "Add a folder", containerColor = Color.Transparent) },
    ) { bars ->
      LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        if (loaded != null && folders.isEmpty()) {
          item(key = "empty") {
            FrameEmptyState(
              icon = Icons.RoundedFilled.FolderOpen,
              title = "No folders yet",
              message = "Choose where your movies and shows are. Frame reads them there and never moves or changes them.",
              primaryActionLabel = "Choose a folder",
              onPrimaryAction = { add.launch(null) },
            )
          }
        }
        if (folders.isNotEmpty()) {
          item(key = "scan") {
            FrameScanCard(
              scan = scan,
              lastScanAt = folders.maxOf { it.lastScannedAt },
              hasFolders = true,
              onScan = { manager.startScan(forceRematchUnmatched = true) },
              onStop = manager::stopScan,
            )
          }
          items(folders, key = { it.id }) { folder ->
            FolderCard(
              folder = folder,
              facts = folder.facts(folders.maxOf { it.lastScannedAt }),
              onOpen = { openedId = folder.id },
              onReconnect = {
                reconnectingId = folder.id
                reconnect.launch(folder.treeUri.toUri())
              },
              onCheck = { manager.startScan(folderIds = setOf(folder.id)) },
              isScanning = scan.isScanning,
              modifier = frameItemMotion(),
            )
          }
          item(key = "add") {
            FrameSecondaryButton({ add.launch(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
              Icon(Icons.RoundedFilled.Add, null, Modifier.size(18.dp))
              Text("Add a folder", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
        item(key = "excluded") {
          FramePanel(Modifier.padding(top = 14.dp), title = "Left out") {
            excluded.sorted().forEach { uri ->
              FrameActionRow(
                title = manager.folderName(uri),
                subtitle = "Skipped, with everything in it",
                icon = Icons.RoundedFilled.VisibilityOff,
                onClick = null,
                trailing = {
                  FrameGhostButton({ scope.launch { manager.setFolderExcluded(uri.toUri(), false).onFailure { say("Couldn’t change that folder") } } }) {
                    Text("Include", style = MaterialTheme.typography.labelLarge)
                  }
                },
              )
              FrameDivider()
            }
            FrameActionRow(
              title = "Leave out a folder",
              subtitle = "For a folder inside the ones above, such as samples or recordings",
              icon = Icons.RoundedFilled.Add,
              onClick = { exclude.launch(null) },
            )
          }
        }
      }
    }

    folders.firstOrNull { it.id == openedId }?.let { folder ->
      FrameSheet(onDismiss = { openedId = null }, title = folder.displayName, subtitle = folder.facts()) {
        FramePanel {
          if (folder.access == FolderAccess.PERMISSION_LOST) {
            FrameActionRow("Give access again", {
              openedId = null
              reconnectingId = folder.id
              reconnect.launch(folder.treeUri.toUri())
            }, icon = Icons.RoundedFilled.Key)
          } else {
            FrameActionRow("Scan this folder", {
              openedId = null
              manager.startScan(forceRematchUnmatched = true, folderIds = setOf(folder.id))
            }, icon = Icons.RoundedFilled.FolderSearch, enabled = !scan.isScanning)
          }
          FrameActionRow("Remove from Frame", {
            openedId = null
            removingId = folder.id
          }, subtitle = "The files stay on your device", icon = Icons.RoundedFilled.Delete, destructive = true)
        }
      }
    }

    folders.firstOrNull { it.id == removingId }?.let { folder ->
      FrameDialog(
        onDismissRequest = { removingId = null },
        title = "Remove “${folder.displayName}”?",
        subtitle = "Its ${countOf(folder.mediaCount, "video")} no longer appear in the library. The files and your history stay, and adding the folder again brings everything back.",
        confirmLabel = "Remove",
        confirmDestructive = true,
        onConfirm = {
          removingId = null
          scope.launch { manager.removeFolder(folder.id) }
        },
      )
    }
  }
}

/** The page already says when the [lastScan] was, so beside it only a folder which that scan left out gives a time of its own. */
private fun LibraryFolderEntity.facts(lastScan: Long? = null): String {
  val scanned =
    when {
      lastScannedAt <= 0L -> "not scanned yet"
      lastScan != null && lastScan - lastScannedAt < SAME_SCAN_MS -> null
      else -> "scanned ${formatAgo(lastScannedAt)}"
    }
  return listOfNotNull(countOf(mediaCount, "video"), scanned).joinToString(" · ")
}

private const val SAME_SCAN_MS = 5 * 60_000L

@Composable
private fun FolderCard(
  folder: LibraryFolderEntity,
  facts: String,
  onOpen: () -> Unit,
  onReconnect: () -> Unit,
  onCheck: () -> Unit,
  isScanning: Boolean,
  modifier: Modifier,
) {
  val colors = FrameTheme.colors
  FramePanel(modifier) {
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        FrameIconTile(if (folder.access == FolderAccess.AVAILABLE) Icons.RoundedFilled.FolderOpen else Icons.RoundedFilled.LinkOff)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(folder.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(facts, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
          when (folder.access) {
            FolderAccess.AVAILABLE -> {}
            FolderAccess.PERMISSION_LOST -> FrameStatusLabel("Access was withdrawn", FrameTone.WARNING, Modifier.padding(top = 3.dp))
            FolderAccess.UNREACHABLE -> FrameStatusLabel("Storage not connected", FrameTone.WARNING, Modifier.padding(top = 3.dp))
          }
        }
        FrameIconButton(onOpen, Icons.RoundedFilled.MoreVert, "Actions for ${folder.displayName}", containerColor = Color.Transparent, tint = colors.textSecondary)
      }
      if (folder.access != FolderAccess.AVAILABLE) {
        val isLost = folder.access == FolderAccess.PERMISSION_LOST
        Text(
          if (isLost) {
            "Android no longer lets Frame read this folder. Choose it again to bring its videos back."
          } else {
            "The drive or card is missing, or the folder was deleted. Its videos come back when it does."
          },
          style = MaterialTheme.typography.bodyMedium,
          color = colors.textSecondary,
          modifier = Modifier.padding(top = 10.dp, end = 8.dp),
        )
        FrameButton(
          onClick = if (isLost) onReconnect else onCheck,
          enabled = isLost || !isScanning,
          modifier = Modifier.padding(top = 10.dp).heightIn(min = 44.dp),
        ) { Text(if (isLost) "Give access again" else "Check again", style = MaterialTheme.typography.labelLarge) }
      }
    }
  }
}
