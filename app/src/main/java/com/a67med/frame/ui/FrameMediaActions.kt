/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.app.Activity
import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.CinemaCollectionRepository
import com.a67med.frame.library.ContinueItem
import com.a67med.frame.library.DeleteMovieResult
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.VersionTraits
import com.a67med.frame.library.countOf
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.movieFacts
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameRadioButton
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameTextField
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * What can be done with a title, the same on every screen: holding a poster on Home, in the Library,
 * in search results or in a collection opens one sheet with one set of actions.
 */
@Stable
class FrameMediaActions internal constructor(
  private val context: Context,
  /** Lives as long as the screen. A sheet's own scope ends when it closes, which would cut its work short. */
  internal val scope: CoroutineScope,
  private val manager: SmartLibraryManager,
  private val snackbar: SnackbarHostState,
  private val navigate: (Screen) -> Unit,
) {
  internal sealed interface Panel {
    data class Title(val media: LibraryMediaEntity, val continueItem: ContinueItem? = null) : Panel

    data class Show(val showKey: String, val continueItem: ContinueItem? = null) : Panel

    /** A video the user opened directly. Frame knows its progress and nothing else. */
    data class Direct(val item: ContinueItem) : Panel

    data class Versions(val media: LibraryMediaEntity) : Panel

    data class Match(val media: LibraryMediaEntity, val others: List<LibraryMediaEntity> = emptyList()) : Panel

    data class Collect(val movies: List<LibraryMediaEntity>) : Panel
  }

  internal var panel by mutableStateOf<Panel?>(null)

  /** Set by screens whose titles can be selected together. Gets [selectionKey] or a show key. */
  internal var onSelect: ((String) -> Unit)? = null

  /** Called when something is opened or played from this screen. */
  internal var onOpened: () -> Unit = {}

  /** The title this screen is the page of: [selectionKey] or a show key. Its actions don't lead to where one already is. */
  internal var pageOf: String? = null
  internal var deleting by mutableStateOf<LibraryMediaEntity?>(null)
  internal var isDeleting by mutableStateOf(false)
  internal var authorization: DeleteMovieResult.NeedsAuthorization? = null

  fun show(media: LibraryMediaEntity) {
    panel = Panel.Title(media)
  }

  fun showSeries(showKey: String) {
    panel = Panel.Show(showKey)
  }

  fun show(item: ContinueItem) {
    panel =
      when {
        item.media == null -> Panel.Direct(item)
        else -> Panel.Title(item.media, item)
      }
  }

  fun chooseVersion(media: LibraryMediaEntity) {
    panel = Panel.Versions(media)
  }

  /** [others] are further files of the same show that may take the same match. */
  fun match(
    media: LibraryMediaEntity,
    others: List<LibraryMediaEntity> = emptyList(),
  ) {
    panel = Panel.Match(media, others)
  }

  fun collect(movies: List<LibraryMediaEntity>) {
    if (movies.isNotEmpty()) panel = Panel.Collect(movies)
  }

  fun play(
    media: LibraryMediaEntity,
    fromStart: Boolean = false,
  ) {
    onOpened()
    scope.launch { manager.launchPlayback(context, media, resumeMs = if (fromStart) 0L else null) }
  }

  fun resume(item: ContinueItem) {
    onOpened()
    scope.launch { manager.resume(context, item) }
  }

  /** Goes on with a show: where it was left, with the next episode, or from the first one. */
  fun playShow(
    library: LibrarySnapshot,
    showKey: String,
  ) {
    val next = manager.continueWatching.value?.firstOrNull { it.showKey == showKey }
    if (next != null) resume(next) else nextEpisode(library, showKey)?.let(::play)
  }

  /** The episode [playShow] plays. */
  fun nextEpisode(
    library: LibrarySnapshot,
    showKey: String,
  ): LibraryMediaEntity? {
    manager.continueWatching.value?.firstOrNull { it.showKey == showKey }?.media?.let { return it }
    val episodes = library.shows[showKey].orEmpty()
    // Specials are not where a show starts.
    val regular = episodes.filter { (it.seasonNumber ?: 1) > 0 }.ifEmpty { episodes }
    return regular.firstOrNull { !library.isWatched(it) } ?: regular.firstOrNull()
  }

  fun open(media: LibraryMediaEntity) = navigate(media.detailsScreen())

  fun openSeries(
    showKey: String,
    episode: LibraryMediaEntity,
  ) = navigate(FrameSeriesDetailScreen(episode.seriesTmdbId, episode.title, showKey))

  fun setWatched(
    titles: List<LibraryMediaEntity>,
    watched: Boolean,
  ) {
    scope.launch {
      manager.setWatched(titles, watched)
      val what = titles.singleOrNull()?.let { "“${listOfNotNull(it.title, it.episodeCode()).joinToString(" ")}”" } ?: countOf(titles.size, "title")
      say(if (watched) "Marked $what as watched" else "Marked $what as not watched")
    }
  }

  fun removeFromContinue(item: ContinueItem) {
    manager.dismissFromContinueWatching(item)
    scope.launch {
      if (say("Removed “${item.title}” from Continue Watching", "Undo")) manager.undoDismissal(item)
    }
  }

  fun hide(movies: List<LibraryMediaEntity>) {
    scope.launch {
      val hidden = movies.filter { manager.hideMovie(it.id) }
      if (hidden.isEmpty()) return@launch
      val what = if (hidden.size == 1) "“${hidden.first().title}”" else countOf(hidden.size, "movie")
      if (say("Hid $what from the library", "Undo")) hidden.forEach { manager.unhideMovie(it.id) }
    }
  }

  fun refresh(media: LibraryMediaEntity) {
    scope.launch {
      say("Updating details…", wait = false)
      val updated = manager.refreshMetadata(media.id).getOrNull()
      say(if (updated?.tmdbId != null) "Details are up to date" else "Couldn’t update details. Try again when you’re online.")
    }
  }

  fun confirmDelete(media: LibraryMediaEntity) {
    if (!isDeleting) deleting = media
  }

  /** Shows a short message. True when the user chose its action. */
  suspend fun say(
    message: String,
    action: String? = null,
    wait: Boolean = true,
  ): Boolean {
    if (wait) return snackbar.say(message, action)
    scope.launch { snackbar.say(message) }
    return false
  }
}

/** Shows a message in place of the one before it. True when the user chose its action. */
internal suspend fun SnackbarHostState.say(
  message: String,
  action: String? = null,
): Boolean {
  currentSnackbarData?.dismiss()
  return showSnackbar(
    message,
    actionLabel = action,
    withDismissAction = action != null,
    duration = if (action != null) SnackbarDuration.Long else SnackbarDuration.Short,
  ) == SnackbarResult.ActionPerformed
}

internal val LibraryMediaEntity.selectionKey: String get() = "movie:$id"

/** Holds the actions of one screen and draws their sheets. */
@Composable
fun rememberFrameMediaActions(
  snackbar: SnackbarHostState,
  onSelect: ((String) -> Unit)? = null,
  onOpened: () -> Unit = {},
  pageOf: String? = null,
): FrameMediaActions {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val manager = koinInject<SmartLibraryManager>()
  val backStack = LocalBackStack.current
  val opened by rememberUpdatedState(onOpened)
  val actions =
    remember(context, scope, manager, snackbar, backStack) {
      FrameMediaActions(context, scope, manager, snackbar) {
        opened()
        backStack.navigateTo(it)
      }
    }
  SideEffect {
    actions.onSelect = onSelect
    actions.onOpened = onOpened
    actions.pageOf = pageOf
  }
  val close = { actions.panel = null }
  when (val panel = actions.panel) {
    is FrameMediaActions.Panel.Title -> TitleSheet(actions, panel.media, panel.continueItem, close)
    is FrameMediaActions.Panel.Show -> ShowSheet(actions, panel.showKey, close)
    is FrameMediaActions.Panel.Direct -> DirectSheet(actions, panel.item, close)
    is FrameMediaActions.Panel.Versions -> VersionsSheet(actions, panel.media, close)
    is FrameMediaActions.Panel.Match -> FrameMatchSheet(panel.media, panel.others, close) { message -> scope.launch { actions.say(message) } }
    is FrameMediaActions.Panel.Collect -> CollectSheet(actions, panel.movies, close)
    null -> {}
  }
  DeleteFlow(actions, manager, scope)
  return actions
}

@Composable
private fun rememberLibrary(): LibrarySnapshot {
  val store = koinInject<FrameLibraryStore>()
  val library by store.snapshot.collectAsState()
  return library
}

@Composable
private fun TitleSheet(
  actions: FrameMediaActions,
  opened: LibraryMediaEntity,
  continueItem: ContinueItem?,
  close: () -> Unit,
) {
  val library = rememberLibrary()
  // The row may change while the sheet is open, for example when it gets matched.
  val media = library.mediaById(opened.id) ?: opened
  val progress = library.progressOf(media)
  val isEpisode = media.mediaKind == LocalMediaKind.EPISODE.name
  val versions = library.versions.of(media)
  val showKey = library.showKeyOf(media)
  val inProgress = library.isInProgress(media)
  val left = progress?.takeIf { inProgress && it.durationMs > 0 }?.let { formatTimeLeft(it.durationMs - it.positionMs) }

  fun run(action: () -> Unit) {
    close()
    action()
  }

  FrameSheet(
    onDismiss = close,
    title = if (isEpisode) library.seriesOf(showKey.orEmpty())?.title ?: media.title else media.title,
    subtitle =
      if (isEpisode) {
        listOfNotNull(media.episodeCode(), media.episodeTitle).joinToString(" · ")
      } else {
        media.movieFacts(withGenre = true).ifBlank { media.fileName }
      },
  ) {
    FramePanel {
      FrameActionRow(
        title = if (inProgress) "Resume" else "Play",
        subtitle = left,
        icon = Icons.RoundedFilled.PlayArrow,
        onClick = { run { if (continueItem != null) actions.resume(continueItem) else actions.play(media) } },
      )
      if (inProgress) {
        FrameActionRow("Play from the start", { run { actions.play(media, fromStart = true) } }, icon = Icons.RoundedFilled.Replay)
      }
      if (actions.pageOf == null || actions.pageOf != (if (isEpisode) showKey else media.selectionKey)) {
        FrameActionRow(
          title = if (isEpisode) "All episodes" else "Details",
          icon = Icons.RoundedFilled.Info,
          onClick = { run { if (isEpisode && showKey != null) actions.openSeries(showKey, media) else actions.open(media) } },
        )
      }
      FrameActionRow(
        title = if (progress?.watched == true) "Mark as not watched" else "Mark as watched",
        icon = Icons.RoundedFilled.CheckCircle,
        onClick = { run { actions.setWatched(listOf(media), progress?.watched != true) } },
      )
      if (continueItem != null) {
        FrameActionRow(
          title = "Remove from Continue Watching",
          subtitle = "It comes back when you play it again",
          icon = Icons.RoundedFilled.Close,
          onClick = { run { actions.removeFromContinue(continueItem) } },
        )
      }
      actions.onSelect?.takeIf { !isEpisode }?.let { select ->
        FrameActionRow("Select several", { run { select(media.selectionKey) } }, icon = Icons.RoundedFilled.Checklist)
      }
    }
    FramePanel(Modifier.padding(top = 12.dp)) {
      if (versions.size > 1) {
        FrameActionRow(
          title = "Choose version",
          subtitle = "${countOf(versions.size, "file")} of this ${if (isEpisode) "episode" else "movie"}",
          icon = Icons.RoundedFilled.Layers,
          onClick = { actions.chooseVersion(media) },
        )
      }
      if (!isEpisode) {
        FrameActionRow("Add to a collection", { actions.collect(listOf(media)) }, icon = Icons.RoundedFilled.Collections)
      }
      FrameActionRow(
        title = if (media.tmdbId == null) "Find details" else "Correct the match",
        subtitle = media.fileName,
        icon = Icons.RoundedFilled.Edit,
        onClick = {
          val others = showKey?.let { library.shows[it] }.orEmpty().filter { it.id != media.id }
          actions.match(media, others)
        },
      )
      if (media.tmdbId != null) {
        FrameActionRow("Update details", { run { actions.refresh(media) } }, icon = Icons.RoundedFilled.Refresh)
      }
    }
    if (!isEpisode) {
      FramePanel(Modifier.padding(top = 12.dp)) {
        FrameActionRow(
          title = "Hide from the library",
          subtitle = "The file and its progress stay",
          icon = Icons.RoundedFilled.VisibilityOff,
          onClick = { run { actions.hide(listOf(media)) } },
        )
        FrameActionRow(
          title = "Delete from this device",
          icon = Icons.RoundedFilled.Delete,
          destructive = true,
          onClick = { run { actions.confirmDelete(media) } },
        )
      }
    }
  }
}

@Composable
private fun ShowSheet(
  actions: FrameMediaActions,
  showKey: String,
  close: () -> Unit,
) {
  val library = rememberLibrary()
  val manager = koinInject<SmartLibraryManager>()
  val continueItems by manager.continueWatching.collectAsState()
  val episodes = library.shows[showKey].orEmpty()
  val first = episodes.firstOrNull()
  // The show can leave the library while its sheet is open, for example after a new match.
  if (first == null) {
    LaunchedEffect(Unit) { close() }
    return
  }
  val next = continueItems?.firstOrNull { it.showKey == showKey }
  val watched = episodes.count(library::isWatched)

  fun run(action: () -> Unit) {
    close()
    action()
  }

  FrameSheet(
    onDismiss = close,
    title = library.seriesOf(showKey)?.title ?: first.title,
    subtitle = "${countOf(episodes.size, "episode")} · $watched watched",
  ) {
    FramePanel {
      if (next != null) {
        FrameActionRow(
          title = if (next.isNextEpisode) "Play next episode" else "Resume",
          subtitle = listOfNotNull(next.subtitle, next.remainingMs?.let(::formatTimeLeft)).joinToString(" · "),
          icon = Icons.RoundedFilled.PlayArrow,
          onClick = { run { actions.resume(next) } },
        )
      } else {
        FrameActionRow("Play", { run { actions.playShow(library, showKey) } }, icon = Icons.RoundedFilled.PlayArrow)
      }
      if (actions.pageOf != showKey) {
        FrameActionRow("All episodes", { run { actions.openSeries(showKey, first) } }, icon = Icons.RoundedFilled.ViewList)
      }
      if (watched < episodes.size) {
        FrameActionRow("Mark all as watched", { run { actions.setWatched(episodes, true) } }, icon = Icons.RoundedFilled.CheckCircle)
      }
      if (watched > 0) {
        FrameActionRow("Mark all as not watched", { run { actions.setWatched(episodes, false) } }, icon = Icons.RoundedFilled.Restore)
      }
      actions.onSelect?.let { select ->
        FrameActionRow("Select several", { run { select(showKey) } }, icon = Icons.RoundedFilled.Checklist)
      }
      FrameActionRow(
        title = if (first.seriesTmdbId == null) "Find details" else "Correct the match",
        icon = Icons.RoundedFilled.Edit,
        onClick = { actions.match(first, episodes.drop(1)) },
      )
    }
  }
}

@Composable
private fun DirectSheet(
  actions: FrameMediaActions,
  item: ContinueItem,
  close: () -> Unit,
) {
  FrameSheet(onDismiss = close, title = item.title, subtitle = item.remainingMs?.let(::formatTimeLeft)) {
    FramePanel {
      FrameActionRow("Resume", {
        close()
        actions.resume(item)
      }, icon = Icons.RoundedFilled.PlayArrow)
      FrameActionRow("Remove from Continue Watching", {
        close()
        actions.removeFromContinue(item)
      }, subtitle = "It comes back when you play it again", icon = Icons.RoundedFilled.Close)
    }
  }
}

/** Every file of one title. The chosen one is what Play uses from then on. */
@Composable
private fun VersionsSheet(
  actions: FrameMediaActions,
  media: LibraryMediaEntity,
  close: () -> Unit,
) {
  val library = rememberLibrary()
  val manager = koinInject<SmartLibraryManager>()
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val versions = library.versions.of(library.mediaById(media.id) ?: media)
  val main = versions.first()
  FrameSheet(
    onDismiss = close,
    title = "Versions",
    subtitle = "Choose the file Frame plays for “${media.title}”. Progress is shared between them.",
  ) {
    FramePanel {
      versions.forEachIndexed { index, version ->
        if (index > 0) FrameDivider()
        val traits = VersionTraits.of(version.fileName).labels
        FrameActionRow(
          title = traits.joinToString(" · ").ifBlank { "Version ${index + 1}" },
          subtitle = "${Formatter.formatShortFileSize(context, version.fileSize)} · ${version.relativePath.ifBlank { version.fileName }}",
          onClick = { scope.launch { manager.setPreferredVersion(version.id, versions.map { it.id }) } },
          isSelected = version.id == main.id,
          trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              FrameRadioButton(selected = version.id == main.id, onClick = null)
              FramePlayDot(onClick = {
                close()
                actions.play(version)
              }, contentDescription = "Play this version")
            }
          },
        )
      }
    }
  }
}

@Composable
private fun CollectSheet(
  actions: FrameMediaActions,
  movies: List<LibraryMediaEntity>,
  close: () -> Unit,
) {
  val repository = koinInject<CinemaCollectionRepository>()
  val collections by repository.collections.collectAsState()
  var name by rememberSaveable { mutableStateOf("") }
  FrameSheet(
    onDismiss = close,
    title = "Add to a collection",
    subtitle = if (movies.size == 1) movies.first().title else countOf(movies.size, "movie"),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      FrameTextField(name, { name = it.take(80) }, placeholder = "New collection", modifier = Modifier.weight(1f))
      FrameButton(
        enabled = name.isNotBlank(),
        onClick = {
          close()
          actions.scope.launch {
            repository.create(name, movies)
            actions.say("Created “${name.trim()}”")
          }
        },
      ) { Text("Create", style = MaterialTheme.typography.labelLarge) }
    }
    val existing = collections.orEmpty().filterNot { it.hidden }.sortedByDescending { it.isManual }
    if (existing.isNotEmpty()) {
      FramePanel(Modifier.padding(top = 14.dp)) {
        existing.forEachIndexed { index, collection ->
          if (index > 0) FrameDivider()
          val present = collection.entries.mapNotNullTo(hashSetOf()) { it.media?.id }
          val holdsAll = movies.all { it.id in present }
          FrameActionRow(
            title = collection.name,
            subtitle = if (holdsAll) "Already here" else countOf(collection.local.size, "movie"),
            icon = Icons.RoundedFilled.Collections,
            enabled = !holdsAll,
            onClick = {
              close()
              actions.scope.launch {
                repository.add(collection, movies)
                actions.say("Added to “${collection.name}”")
              }
            },
          )
        }
      }
    }
  }
}

@Composable
private fun DeleteFlow(
  actions: FrameMediaActions,
  manager: SmartLibraryManager,
  scope: CoroutineScope,
) {
  val mediaStore =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      val pending = actions.authorization ?: return@rememberLauncherForActivityResult
      actions.authorization = null
      scope.launch {
        actions.isDeleting = true
        try {
          if (result.resultCode != Activity.RESULT_OK) {
            actions.say("Nothing was deleted")
            return@launch
          }
          when (val done = manager.completeAuthorizedMovieDeletion(pending.mediaId)) {
            is DeleteMovieResult.Deleted -> actions.say("Deleted “${pending.title}”")
            is DeleteMovieResult.Failed -> actions.say(done.message)
            is DeleteMovieResult.NeedsAuthorization -> actions.say("Couldn’t finish deleting “${pending.title}”")
          }
        } finally {
          actions.isDeleting = false
        }
      }
    }

  val folderAccess =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val pending = actions.authorization ?: return@rememberLauncherForActivityResult
      actions.authorization = null
      scope.launch {
        if (uri == null) {
          actions.say("Nothing was deleted")
          return@launch
        }
        actions.isDeleting = true
        try {
          if (!manager.upgradeFolderWritePermission(pending.folderTreeUri, uri).getOrDefault(false)) {
            actions.say("Choose ${pending.folderDisplayName?.let { "“$it”" } ?: "the movie’s folder"} to allow deleting “${pending.title}”")
            return@launch
          }
          when (val retried = manager.deleteMovieFromDevice(pending.mediaId)) {
            is DeleteMovieResult.Deleted -> actions.say("Deleted “${pending.title}”")
            is DeleteMovieResult.Failed -> actions.say(retried.message)
            is DeleteMovieResult.NeedsAuthorization ->
              if (retried.mediaStoreIntentSender != null) {
                actions.authorization = retried
                mediaStore.launch(IntentSenderRequest.Builder(retried.mediaStoreIntentSender).build())
              } else {
                actions.say("Storage didn’t allow deleting “${pending.title}”")
              }
          }
        } finally {
          actions.isDeleting = false
        }
      }
    }

  val target = actions.deleting ?: return
  FrameDialog(
    onDismissRequest = { actions.deleting = null },
    title = "Delete “${target.title}”?",
    subtitle = "${target.fileName} is removed from this device for good. Subtitles, other files and your watch history stay.",
    confirmLabel = "Delete",
    confirmDestructive = true,
    onConfirm = {
      actions.deleting = null
      scope.launch {
        actions.isDeleting = true
        try {
          when (val outcome = manager.deleteMovieFromDevice(target.id)) {
            is DeleteMovieResult.Deleted -> actions.say("Deleted “${target.title}”")
            is DeleteMovieResult.Failed -> actions.say(outcome.message)
            is DeleteMovieResult.NeedsAuthorization -> {
              actions.authorization = outcome
              when {
                outcome.mediaStoreIntentSender != null ->
                  mediaStore.launch(IntentSenderRequest.Builder(outcome.mediaStoreIntentSender).build())
                outcome.folderTreeUri != null -> folderAccess.launch(outcome.folderTreeUri)
                else -> {
                  actions.authorization = null
                  actions.say("Frame needs write access to delete “${target.title}”")
                }
              }
            }
          }
        } finally {
          actions.isDeleting = false
        }
      }
    },
  )
}

private val STREAM_LINK = Regex("""(https?|rtsps?)://[^\s/?#]+\S*""", RegexOption.IGNORE_CASE)

/** An address the player can open. */
internal fun isStreamLink(text: String): Boolean = STREAM_LINK.matches(text.trim())

/** Plays a video from the network without adding it to the library. */
@Composable
fun FrameDirectUrlDialog(
  onDismiss: () -> Unit,
  onPlayUrl: (url: String, title: String?) -> Unit,
) {
  var url by rememberSaveable { mutableStateOf("") }
  var title by rememberSaveable { mutableStateOf("") }
  FrameDialog(
    onDismissRequest = onDismiss,
    title = "Play from a link",
    subtitle = "HTTP, HTTPS or RTSP, including HLS and DASH streams.",
    confirmLabel = "Play",
    confirmEnabled = isStreamLink(url),
    onConfirm = {
      onPlayUrl(url.trim(), title.trim().ifEmpty { null })
      onDismiss()
    },
  ) {
    FrameTextField(url, { url = it }, placeholder = "https://", label = "Video link", modifier = Modifier.fillMaxWidth())
    FrameTextField(title, { title = it }, placeholder = "Optional", label = "Name", modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
  }
}
