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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
object FrameSourceFoldersScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val dao = koinInject<LibraryDao>()
    val manager = koinInject<SmartLibraryManager>()
    val prefs = koinInject<FramePreferences>()
    val folders by remember(dao) { dao.observeFolders() }.collectAsState(emptyList())
    val exclusions by prefs.excludedFolders.collectAsState()
    val scan by manager.scanState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val add = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) scope.launch {
        manager.addSelectedFolder(uri)
          .onSuccess { manager.scanAllFolders(forceRematchUnmatched = true) }
          .onFailure { snackbar.showSnackbar("Couldn’t save access to that folder") }
      }
    }
    val exclude = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) scope.launch {
        manager.setFolderExcluded(uri, true)
          .onFailure { snackbar.showSnackbar("Couldn’t exclude that folder") }
      }
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Library & storage") },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
        )
      },
      snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(vertical = 12.dp),
      ) {
        item {
          Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { add.launch(null) }) { Text("Add folder") }
            OutlinedButton(
              enabled = folders.isNotEmpty() && !scan.isScanning,
              onClick = { scope.launch { manager.scanAllFolders(forceRematchUnmatched = true) } },
            ) { Text("Refresh") }
          }
          if (scan.isScanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
          scan.lastError?.let {
            Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error)
          }
          FrameSectionHeader("Source folders")
        }
        if (folders.isEmpty()) {
          item {
            FrameEmptyState(
              icon = Icons.RoundedFilled.FolderOpen,
              title = "No source folders yet",
              message = "Add folders where your movies and TV shows live so Frame can index them automatically.",
              primaryActionLabel = "Add folder",
              onPrimaryAction = { add.launch(null) },
            )
          }
        }
        items(folders, key = { it.id }) { folder ->
          ListItem(
            leadingContent = { Icon(Icons.RoundedFilled.FolderOpen, null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(folder.displayName) },
            supportingContent = {
              Text(if (folder.isAvailable) "${folder.mediaCount} videos" else "Folder inaccessible. Re-select it to restore access.")
            },
            trailingContent = {
              TextButton(onClick = { scope.launch { manager.removeFolder(folder.id) } }) { Text("Remove") }
            },
          )
        }
        item {
          Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Excluded folders", style = MaterialTheme.typography.titleMedium)
            Text("Frame skips these folders and everything inside them.", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { exclude.launch(null) }) { Text("Exclude a folder") }
          }
        }
        items(exclusions.sorted(), key = { it }) { uri ->
          ListItem(
            headlineContent = { Text(manager.folderName(uri)) },
            trailingContent = {
              TextButton(onClick = { scope.launch { manager.setFolderExcluded(uri.toUri(), false) } }) { Text("Include") }
            },
          )
        }
      }
    }
  }
}
