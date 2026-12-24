/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.FramePlaybackSync
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.posterProgress
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.Date

/** What can be done with an entry of the history. Removing one can be undone. */
@Stable
internal class HistoryActions(
  private val context: Context,
  private val scope: CoroutineScope,
  private val manager: SmartLibraryManager,
  private val sync: FramePlaybackSync,
  private val media: FrameMediaActions,
) {
  var opened by mutableStateOf<WatchProgressEntity?>(null)
  var isConfirmingClear by mutableStateOf(false)

  fun play(record: WatchProgressEntity) {
    scope.launch { manager.launchHistory(context, record) }
  }

  fun setWatched(
    record: WatchProgressEntity,
    watched: Boolean,
  ) {
    scope.launch { manager.setWatched(record, watched) }
  }

  /** Null removes everything. */
  fun remove(keys: Set<String>?) {
    scope.launch {
      try {
        val undo = sync.remove(keys)
        val what = if (keys == null) "History cleared" else if (keys.size == 1) "Removed from history" else "Removed ${countOf(keys.size, "entry", "entries")}"
        if (undo == null) {
          media.say(what)
        } else if (media.say(what, "Undo") && !sync.undo(undo)) {
          media.say("It was played again in the meantime, so nothing was restored")
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        media.say("Couldn’t update the history")
      }
    }
  }
}

@Composable
internal fun rememberHistoryActions(
  snackbar: SnackbarHostState,
  media: FrameMediaActions,
): HistoryActions {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val manager = koinInject<SmartLibraryManager>()
  val sync = koinInject<FramePlaybackSync>()
  val actions = remember(context, scope, manager, sync, media, snackbar) { HistoryActions(context, scope, manager, sync, media) }
  if (actions.isConfirmingClear) {
    FrameDialog(
      onDismissRequest = { actions.isConfirmingClear = false },
      title = "Clear the whole history?",
      subtitle = "Saved positions and watched marks are removed for everything. Your files, library and folders stay. This can’t be undone.",
      confirmLabel = "Clear history",
      confirmDestructive = true,
      onConfirm = {
        actions.isConfirmingClear = false
        actions.remove(null)
      },
    )
  }
  return actions
}

@Composable
internal fun HistoryList(
  records: List<WatchProgressEntity>,
  library: LibrarySnapshot,
  state: LazyListState,
  selected: List<String>,
  actions: HistoryActions,
  onToggle: (String) -> Unit,
  bottomPadding: Dp,
) {
  val colors = FrameTheme.colors
  val context = LocalContext.current
  val days = remember(records) { historyByDay(records) }
  val clock = remember(context) { DateFormat.getTimeFormat(context) }
  LazyColumn(
    state = state,
    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 2.dp, bottom = bottomPadding),
    verticalArrangement = Arrangement.spacedBy(2.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    days.forEachIndexed { index, (day, entries) ->
      item(key = "day:$day", contentType = "day") {
        Row(
          Modifier.fillMaxWidth().then(frameItemMotion()).padding(start = 6.dp, end = 0.dp, top = if (index == 0) 0.dp else 14.dp, bottom = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            day,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f).semantics { heading() },
          )
          if (index == 0) {
            FrameGhostButton({ actions.isConfirmingClear = true }) { Text("Clear history", style = MaterialTheme.typography.labelLarge) }
          }
        }
      }
      items(entries, key = { it.mediaKey }, contentType = { "entry" }) { record ->
        val media = library.mediaOf(record)
        val series = record.seriesTmdbId?.let(library.seriesById::get) ?: media?.let(library::showKeyOf)?.let(library::seriesOf)
        val isStarted = ContinueWatchingEligibility.isUnfinished(record)
        FrameMediaRow(
          title = series?.title?.takeIf(String::isNotBlank) ?: media?.title ?: record.title,
          subtitle = record.describe(media?.episodeTitle),
          supporting =
            listOfNotNull(
              clock.format(Date(record.lastWatchedAt)).takeIf { day == "Today" || day == "Yesterday" },
              when {
                record.watched -> "Watched"
                isStarted && record.durationMs > 0 -> formatTimeLeft(record.durationMs - record.positionMs)
                else -> null
              },
            ).joinToString(" · ").ifBlank { null },
          imageUrl = FrameTmdbClient.posterUrl(series?.posterPath ?: media?.posterPath ?: record.posterPath, "w185"),
          localUri = record.documentUri,
          watched = record.watched,
          progress = record.posterProgress(),
          plain = true,
          isSelected = if (selected.isEmpty()) null else record.mediaKey in selected,
          onClick = { if (selected.isEmpty()) actions.play(record) else onToggle(record.mediaKey) },
          onClickLabel = if (selected.isEmpty()) "Play" else null,
          onLongClick = { onToggle(record.mediaKey) },
          trailing =
            if (selected.isEmpty()) {
              {
                FrameIconButton(
                  { actions.opened = record },
                  Icons.RoundedFilled.MoreVert,
                  "Actions for ${record.title}",
                  containerColor = Color.Transparent,
                  tint = colors.textSecondary,
                )
              }
            } else {
              null
            },
          modifier = frameItemMotion(),
        )
      }
    }
  }
  actions.opened?.let { HistorySheet(it, library, actions, onToggle) }
}

/** The episode, or whatever else tells entries of the same name apart. */
private fun WatchProgressEntity.describe(episodeTitle: String?): String? {
  val code = episodeCode(seasonNumber, episodeNumber) ?: return subtitle.ifBlank { null }
  return listOfNotNull(code, episodeTitle?.takeIf(String::isNotBlank)).joinToString(" · ")
}

@Composable
private fun HistorySheet(
  record: WatchProgressEntity,
  library: LibrarySnapshot,
  actions: HistoryActions,
  onToggle: (String) -> Unit,
) {
  val backStack = LocalBackStack.current
  val media = library.mediaOf(record)
  val close = { actions.opened = null }

  fun run(action: () -> Unit) {
    close()
    action()
  }

  FrameSheet(onDismiss = close, title = record.title, subtitle = record.describe(media?.episodeTitle)) {
    FramePanel {
      FrameActionRow(
        if (ContinueWatchingEligibility.isUnfinished(record)) "Resume" else "Play",
        { run { actions.play(record) } },
        icon = Icons.RoundedFilled.PlayArrow,
      )
      if (media != null) {
        FrameActionRow("Details", { run { backStack.navigateTo(media.detailsScreen()) } }, icon = Icons.RoundedFilled.Info)
      }
      FrameActionRow(
        if (record.watched) "Mark as not watched" else "Mark as watched",
        { run { actions.setWatched(record, !record.watched) } },
        icon = if (record.watched) Icons.RoundedFilled.Restore else Icons.RoundedFilled.CheckCircle,
      )
      FrameActionRow("Select several", { run { onToggle(record.mediaKey) } }, icon = Icons.RoundedFilled.Checklist)
      FrameActionRow("Remove from history", { run { actions.remove(setOf(record.mediaKey)) } }, icon = Icons.RoundedFilled.Delete, destructive = true)
    }
  }
}
