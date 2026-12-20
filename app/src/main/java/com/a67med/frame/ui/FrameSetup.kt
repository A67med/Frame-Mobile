// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a67med.frame.library.SmartLibraryManager
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun FrameSetup(finish: () -> Unit) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  var editing by rememberSaveable { mutableStateOf(false) }
  var folderStatus by rememberSaveable { mutableStateOf("") }
  var adding by remember { mutableStateOf(false) }
  val library = koinInject<SmartLibraryManager>()
  val scope = rememberCoroutineScope()
  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    if (uri != null) {
      adding = true
      scope.launch {
        try {
          library.addSelectedFolder(uri).onSuccess {
            folderStatus = "Folder added"
            library.scanAllFolders(forceRematchUnmatched = true)
          }.onFailure { folderStatus = "Could not save access to this folder." }
        } finally { adding = false }
      }
    }
  }
  BackHandler { if (!adding) { if (step == 0) finish() else step-- } }
  Column(
    Modifier
      .fillMaxSize()
      .safeDrawingPadding()
      .verticalScroll(rememberScrollState())
      .padding(24.dp),
    verticalArrangement = Arrangement.Center,
  ) {
    Text(listOf("Welcome to Frame", "Add your library", "Movie metadata", "Online subtitles")[step], style = MaterialTheme.typography.headlineLarge)
    Text(listOf("Keep your movies and shows together and resume where you left off.",
      "Choose a folder containing your movies or TV episodes.", "Connect TMDB for posters, cast and Radar.",
      "Connect OpenSubtitles to search for subtitles during playback.")[step], Modifier.padding(vertical = 16.dp))
    when (step) {
      1 -> {
        OutlinedButton(enabled = !adding, onClick = { picker.launch(null) }) { Text("Choose folder") }
        if (folderStatus.isNotEmpty()) Text(folderStatus)
      }
      2, 3 -> OutlinedButton(onClick = { editing = true }) { Text(if (step == 2) "Configure TMDB" else "Configure OpenSubtitles") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Button(enabled = !adding, onClick = { if (step == 3) finish() else step++ }) { Text(if (step == 3) "Finish" else "Continue") }
      TextButton(enabled = !adding, onClick = finish) { Text("Skip setup") }
    }
  }
  if (editing && step == 2) TmdbDialog { editing = false }
  if (editing && step == 3) OpenSubtitlesDialog { editing = false }
}
