/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameStorage
import com.a67med.frame.core.StoredKind
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

/** How much room Frame's own files take, and the way to get it back. */
@Serializable
object FrameStorageScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val context = LocalContext.current
    val storage = koinInject<FrameStorage>()
    val isOffline by koinInject<FramePreferences>().offlineModeOnly.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val colors = FrameTheme.colors
    val motion = frameMotion()
    var sizes by remember { mutableStateOf<Map<StoredKind, Long>?>(null) }
    var measured by remember { mutableIntStateOf(0) }
    var asked by rememberSaveable { mutableStateOf<StoredKind?>(null) }

    fun text(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    LaunchedEffect(measured) { sizes = storage.sizes() }

    fun clear(kind: StoredKind) {
      val bytes = sizes?.get(kind) ?: 0
      scope.launch {
        val message =
          try {
            storage.clear(kind)
            "Freed ${text(bytes)}"
          } catch (cancelled: CancellationException) {
            throw cancelled
          } catch (_: Exception) {
            "Not everything could be cleared. Try again."
          }
        measured++
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(message)
      }
    }

    FrameScreen(title = "Storage", onBack = { backStack.popSafely() }, isScrolled = rememberIsScrolled(listState), snackbar = snackbar) { bars ->
      LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "total") {
          Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AnimatedContent(sizes?.values?.sum(), transitionSpec = { motion.swap() }, label = "total") { total ->
              Text(total?.let(::text) ?: "…", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            }
            Text(
              "kept by Frame, besides your library. Your own files are never part of this.",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.textSecondary,
            )
          }
        }
        for ((title, kinds) in groups) {
          item(key = title) {
            FramePanel(title = title) {
              kinds.forEachIndexed { index, kind ->
                if (index > 0) FrameDivider()
                val bytes = sizes?.get(kind)
                FrameActionRow(
                  title = kind.title,
                  subtitle = kind.detail,
                  icon = kind.icon,
                  enabled = bytes != null && bytes > 0,
                  onClick = { asked = kind },
                  trailing = {
                    Text(bytes?.let(::text) ?: "…", style = MaterialTheme.typography.labelLarge, color = if (bytes == 0L) colors.textTertiary else colors.textSecondary)
                  },
                )
              }
            }
          }
        }
      }
    }

    asked?.let { kind ->
      FrameDialog(
        onDismissRequest = { asked = null },
        title = kind.question,
        subtitle = if (isOffline && kind in fetchedAgain) "${kind.consequence} Offline mode is on, so nothing is fetched until you turn it off." else kind.consequence,
        confirmLabel = if (kind == StoredKind.SUBTITLES) "Delete" else "Clear",
        confirmDestructive = kind == StoredKind.SUBTITLES,
        onConfirm = {
          asked = null
          clear(kind)
        },
      )
    }
  }

  private val groups =
    listOf(
      "Fetched again when needed" to listOf(StoredKind.ARTWORK, StoredKind.DETAILS, StoredKind.LYRICS),
      "Subtitles" to listOf(StoredKind.SUBTITLES, StoredKind.TRANSLATIONS),
    )
  private val fetchedAgain = groups.first().second
}

private val StoredKind.title: String
  get() =
    when (this) {
      StoredKind.ARTWORK -> "Artwork and thumbnails"
      StoredKind.DETAILS -> "Details"
      StoredKind.LYRICS -> "Lyrics"
      StoredKind.TRANSLATIONS -> "Unfinished translations"
      StoredKind.SUBTITLES -> "Downloaded and translated subtitles"
    }

private val StoredKind.detail: String
  get() =
    when (this) {
      StoredKind.ARTWORK -> "Posters, covers and stills"
      StoredKind.DETAILS -> "About movies, shows, songs and Radar"
      StoredKind.LYRICS -> "Found online"
      StoredKind.TRANSLATIONS -> "Let a stopped translation go on. Forgotten after a month."
      StoredKind.SUBTITLES -> "In Frame’s own folder"
    }

private val StoredKind.icon: AppIcon
  get() =
    when (this) {
      StoredKind.ARTWORK -> Icons.RoundedFilled.Collections
      StoredKind.DETAILS -> Icons.RoundedFilled.Info
      StoredKind.LYRICS -> Icons.RoundedFilled.Lyrics
      StoredKind.TRANSLATIONS -> Icons.RoundedFilled.Translate
      StoredKind.SUBTITLES -> Icons.RoundedFilled.Subtitles
    }

private val StoredKind.question: String
  get() =
    when (this) {
      StoredKind.ARTWORK -> "Clear artwork and thumbnails?"
      StoredKind.DETAILS -> "Clear details?"
      StoredKind.LYRICS -> "Clear lyrics?"
      StoredKind.TRANSLATIONS -> "Clear unfinished translations?"
      StoredKind.SUBTITLES -> "Delete these subtitles?"
    }

private val StoredKind.consequence: String
  get() =
    when (this) {
      StoredKind.ARTWORK -> "Pictures are fetched or made again as you see them."
      StoredKind.DETAILS -> "What your movies, shows and songs are matched to stays. Everything else about them is looked up again."
      StoredKind.LYRICS -> "They are looked up again when you open them. Lyrics inside your files stay."
      StoredKind.TRANSLATIONS -> "Translations that were stopped start from the beginning. Finished ones stay."
      StoredKind.SUBTITLES -> "Videos that use them play without them from now on. Subtitles in your own folders stay."
    }
