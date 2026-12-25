/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.LibraryDao
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class SetupKey { TMDB, OPENSUBTITLES }

/** What a new installation shows once. Everything on it is optional and can be changed later. */
@Composable
internal fun FrameSetup(finish: () -> Unit) {
  val colors = FrameTheme.colors
  val library = koinInject<SmartLibraryManager>()
  val dao = koinInject<LibraryDao>()
  val music = koinInject<MusicLibraryStore>()
  val preferences = koinInject<FramePreferences>()
  val scope = rememberCoroutineScope()
  val snackbar = remember { SnackbarHostState() }

  val videoFolders by remember(dao) { dao.observeFolders() }.collectAsState(emptyList())
  val videoScan by library.scanState.collectAsState()
  val musicFolders by music.sources.collectAsState(emptyList())
  val musicScan by music.scan.collectAsState()
  val tmdbKey by preferences.tmdbApiKey.collectAsState()
  val openSubtitlesKey by preferences.openSubtitlesApiKey.collectAsState()
  var editing by rememberSaveable { mutableStateOf<SetupKey?>(null) }

  fun sayNoAccess() {
    scope.launch { snackbar.say("Couldn’t save access to that folder") }
  }

  val addVideos =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        scope.launch {
          library
            .addSelectedFolder(uri)
            .onSuccess { library.startScan(forceRematchUnmatched = true, folderIds = setOf(it.id)) }
            .onFailure { sayNoAccess() }
        }
      }
    }
  val addMusic =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) music.addFolder(uri).onFailure { sayNoAccess() }
    }

  Surface(color = colors.background, contentColor = colors.textPrimary, modifier = Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
      Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
          verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
          Welcome()
          FramePanel(title = "Your media") {
            SetupRow(
              title = "Movies and shows",
              text =
                when {
                  videoScan.isScanning -> if (videoScan.scannedCount > 0) "Looking through it, ${countOf(videoScan.scannedCount, "video")} so far" else "Looking through it"
                  videoFolders.isEmpty() -> "Choose the folder they are in"
                  else -> listOf(namesOf(videoFolders.map { it.displayName }), countOf(videoFolders.sumOf { it.mediaCount }, "video")).joinToString(" · ")
                },
              icon = Icons.RoundedFilled.FolderOpen,
              isDone = videoFolders.isNotEmpty(),
              onClick = { addVideos.launch(null) },
            )
            FrameDivider()
            SetupRow(
              title = "Music",
              text =
                when {
                  musicFolders.isEmpty() -> "Choose the folder your songs are in"
                  musicScan.isScanning -> "Reading your songs"
                  else -> listOf(namesOf(musicFolders.map { it.name }), countOf(musicFolders.sumOf { it.songCount }, "song")).joinToString(" · ")
                },
              icon = Icons.RoundedFilled.Audiotrack,
              isDone = musicFolders.isNotEmpty(),
              onClick = { addMusic.launch(null) },
            )
          }
          FramePanel(title = "Online, with free keys of your own") {
            SetupRow(
              title = "Posters and details",
              text = if (tmdbKey.isBlank()) "From TMDB, for movies, shows and Radar" else "TMDB key saved",
              icon = Icons.RoundedFilled.Movie,
              isDone = tmdbKey.isNotBlank(),
              onClick = { editing = SetupKey.TMDB },
            )
            FrameDivider()
            SetupRow(
              title = "Subtitles",
              text = if (openSubtitlesKey.isBlank()) "From OpenSubtitles, while you watch" else "OpenSubtitles key saved",
              icon = Icons.RoundedFilled.Subtitles,
              isDone = openSubtitlesKey.isNotBlank(),
              onClick = { editing = SetupKey.OPENSUBTITLES },
            )
          }
          Text(
            "You can skip any of this and change it later in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp),
          )
        }
        FinishButton(hasMedia = videoFolders.isNotEmpty() || musicFolders.isNotEmpty(), finish)
      }
      SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp))
    }
  }

  when (editing) {
    SetupKey.TMDB -> TmdbDialog { editing = null }
    SetupKey.OPENSUBTITLES -> OpenSubtitlesDialog { editing = null }
    null -> Unit
  }
}

@Composable
private fun Welcome() {
  Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // The drawing is made for the splash screen, where the mark takes up a third of it.
    Box(Modifier.padding(bottom = 10.dp).size(56.dp), contentAlignment = Alignment.Center) {
      Image(painterResource(R.drawable.ic_frame_splash_icon), contentDescription = null, modifier = Modifier.requiredSize(176.dp))
    }
    Text(
      "Welcome to Frame",
      style = MaterialTheme.typography.headlineLarge,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      "Your movies, shows and music in one place, played from the folders you choose. No account, no ads, and your files stay where they are.",
      style = MaterialTheme.typography.bodyLarge,
      color = FrameTheme.colors.textSecondary,
    )
  }
}

@Composable
private fun SetupRow(
  title: String,
  text: String,
  icon: AppIcon,
  isDone: Boolean,
  onClick: () -> Unit,
) {
  val motion = frameMotion()
  FrameActionRow(
    title = title,
    subtitle = text,
    icon = icon,
    onClick = onClick,
    trailing = {
      AnimatedContent(isDone, transitionSpec = { motion.swap() }, label = "done") { done ->
        Icon(
          if (done) Icons.RoundedFilled.CheckCircle else Icons.RoundedFilled.Add,
          contentDescription = if (done) "Done" else null,
          tint = if (done) FrameTheme.colors.accent else FrameTheme.colors.iconInactive,
          modifier = Modifier.size(22.dp),
        )
      }
    },
  )
}

@Composable
private fun ColumnScope.FinishButton(
  hasMedia: Boolean,
  finish: () -> Unit,
) {
  val modifier = Modifier.align(Alignment.CenterHorizontally).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 50.dp)
  if (hasMedia) {
    FrameButton(finish, modifier) { Text("Open Frame", style = MaterialTheme.typography.labelLarge) }
  } else {
    FrameSecondaryButton(finish, modifier) { Text("Skip for now", style = MaterialTheme.typography.labelLarge) }
  }
}

/** “Films”, “Films and Shows”, “Films and 2 more” */
internal fun namesOf(names: List<String>): String =
  when (names.size) {
    0 -> ""
    1 -> names[0]
    2 -> "${names[0]} and ${names[1]}"
    else -> "${names[0]} and ${names.size - 1} more"
  }
