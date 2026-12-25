/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gyrolet.mpvrx.database.repository.PlaylistItemInput
import app.gyrolet.mpvrx.presentation.components.RemoteImage
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.controls.rememberAudioAlbumArt
import app.gyrolet.mpvrx.ui.utils.AppHaptics
import app.gyrolet.mpvrx.ui.utils.ReorderFeedback
import app.gyrolet.mpvrx.ui.utils.dragElevation
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import app.gyrolet.mpvrx.ui.utils.rememberReorderFeedback
import app.gyrolet.mpvrx.utils.storage.FileTypeUtils
import com.a67med.frame.library.countOf
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.formatLength
import com.a67med.frame.music.joinFacts
import com.a67med.frame.music.queueFacts
import com.a67med.frame.music.songCount
import com.a67med.frame.music.toPlaylistItem
import com.a67med.frame.theme.FrameDragHandle
import com.a67med.frame.theme.FrameDropdownMenu
import com.a67med.frame.theme.FrameDropdownMenuItem
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSelection
import com.a67med.frame.theme.FrameSelectionTools
import com.a67med.frame.theme.FrameSwipeToRemove
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.theme.moved
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What the user is doing with the queue. The player holds one, so that turning the phone keeps it. */
@Stable
internal class MusicQueueActions(
  private val haptics: AppHaptics,
) {
  class Message(
    val text: String,
    val removed: List<PlaybackQueueReducer.RemovedEntry> = emptyList(),
  )

  class Collection(
    val items: List<PlaybackItem>,
    val isWholeQueue: Boolean,
  )

  /** Null outside of selecting. */
  var selected by mutableStateOf<Set<Long>?>(null)
    private set

  var message by mutableStateOf<Message?>(null)

  /** Songs that wait for a playlist to be chosen. */
  var collection by mutableStateOf<Collection?>(null)

  fun select(ids: Set<Long>) {
    haptics.tick()
    selected = ids
  }

  fun toggle(id: Long) = select(selected.orEmpty().let { if (id in it) it - id else it + id })

  fun stopSelecting() {
    selected = null
  }

  /** The current song stays, so that nothing stops. */
  fun remove(ids: Set<Long>) {
    stopSelecting()
    val removed = PlaybackSession.removeQueueEntries(ids)
    if (removed.isEmpty()) return
    haptics.tick()
    val what = if (removed.size == 1) "“${removed.first().item.label}”" else songCount(removed.size)
    message = Message("Removed $what", removed)
  }

  fun undo(message: Message) {
    this.message = null
    if (PlaybackSession.restoreQueueEntries(message.removed)) haptics.confirm()
  }

  fun playNext(ids: Set<Long>) {
    stopSelecting()
    if (PlaybackSession.playQueueEntriesNext(ids)) {
      haptics.confirm()
      message = Message(if (ids.size == 1) "Plays next" else "${songCount(ids.size)} play next")
    }
  }

  fun addToPlaylist(ids: Set<Long>) {
    val items = PlaybackQueueReducer.inPlayOrder(PlaybackSession.queue.value).filter { it.queueEntryId in ids }
    if (items.isNotEmpty()) collection = Collection(items, isWholeQueue = false)
  }

  fun saveQueue() {
    collection = Collection(PlaybackQueueReducer.inPlayOrder(PlaybackSession.queue.value), isWholeQueue = true)
  }
}

internal val PlaybackItem.label: String
  get() = FileTypeUtils.stripExtension(title?.takeIf(String::isNotBlank) ?: originalUri.substringAfterLast('/')).ifBlank { "Untitled" }

/** Also how far below the top edge a song has to stop to be seen. */
internal val MusicQueueHeaderHeight = 56.dp

/** The queue as one list shows it: in the order it plays, also while a row is being moved. */
@Stable
internal class MusicQueueList(
  val state: LazyListState,
  val reorder: ReorderableLazyListState,
  val feedback: ReorderFeedback,
  private val shown: () -> List<PlaybackItem>,
  private val latest: () -> PlaybackQueueState,
  val onDropped: (entryId: Long) -> Unit,
) {
  val items: List<PlaybackItem> get() = shown()
  val queue: PlaybackQueueState get() = latest()

  /** Lists from the web keep the order their source gives them. */
  val canEdit: Boolean get() = !queue.isM3u

  /** Whether the current song is out of sight. */
  val hasLostCurrent: Boolean by derivedStateOf {
    val current = queue.currentItem?.queueEntryId
    current != null && state.layoutInfo.visibleItemsInfo.let { visible -> visible.isNotEmpty() && visible.none { it.key == current } }
  }

  val isDragging: Boolean get() = reorder.isAnyItemDragging

  suspend fun showCurrent(
    itemsBefore: Int,
    headerPx: Int,
    animate: Boolean,
  ) {
    val current = queue.currentItem?.queueEntryId ?: return
    val index = items.indexOfFirst { it.queueEntryId == current }
    if (index < 0) return
    if (animate) state.animateScrollToItem(index + itemsBefore, -headerPx) else state.scrollToItem(index + itemsBefore, -headerPx)
  }
}

@Composable
internal fun rememberMusicQueueList(state: LazyListState): MusicQueueList {
  val queue by PlaybackSession.queue.collectAsStateWithLifecycle()
  val live = remember(queue.items, queue.shuffleEnabled, queue.shuffleOrder) { PlaybackQueueReducer.inPlayOrder(queue) }
  val latestLive by rememberUpdatedState(live)
  val latestQueue by rememberUpdatedState(queue)
  val feedback = rememberReorderFeedback()
  var draft by remember { mutableStateOf<List<PlaybackItem>?>(null) }
  val reorder =
    rememberReorderableLazyListState(state, scrollThresholdPadding = PaddingValues(top = MusicQueueHeaderHeight)) { from, to ->
      val order = draft ?: latestLive
      val start = order.indexOfFirst { it.queueEntryId == from.key }
      val end = order.indexOfFirst { it.queueEntryId == to.key }
      if (start < 0 || end < 0) return@rememberReorderableLazyListState
      draft = order.moved(start, end)
      feedback.move(start, end)
    }
  // The draft stays until the player has taken the new order over. Songs may change during a drag.
  LaunchedEffect(live) {
    val order = draft ?: return@LaunchedEffect
    draft =
      if (reorder.isAnyItemDragging) {
        val places = order.withIndex().associate { (index, item) -> item.queueEntryId to index }
        live.sortedBy { places[it.queueEntryId] ?: Int.MAX_VALUE }
      } else {
        null
      }
  }
  return remember(state, reorder, feedback) {
    MusicQueueList(
      state = state,
      reorder = reorder,
      feedback = feedback,
      shown = { draft ?: latestLive },
      latest = { latestQueue },
      onDropped = { id ->
        val position = draft?.indexOfFirst { it.queueEntryId == id } ?: -1
        if (position < 0 || !PlaybackSession.moveQueueEntry(id, position)) draft = null
      },
    )
  }
}

/** The title of the queue, or the tools for the selected songs. */
@Composable
internal fun MusicQueueHeader(
  list: MusicQueueList,
  actions: MusicQueueActions,
  isPaused: Boolean,
  onShowCurrent: () -> Unit,
  modifier: Modifier = Modifier,
  title: String? = "Queue",
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val queue = list.queue
  val selected = actions.selected
  AnimatedContent(selected != null, transitionSpec = { motion.swap() }, modifier = modifier.fillMaxWidth(), label = "queueHeader") { isSelecting ->
    Row(Modifier.fillMaxWidth().heightIn(min = MusicQueueHeaderHeight), verticalAlignment = Alignment.CenterVertically) {
      if (isSelecting) {
        val ids = selected.orEmpty()
        val hasSelection = ids.isNotEmpty()
        val upcoming = remember(queue, ids) { ids - setOfNotNull(queue.currentItem?.queueEntryId) }
        FrameSelectionTools(
          FrameSelection(ids.size, actions::stopSelecting) {
            FrameIconButton({ actions.playNext(upcoming) }, Icons.RoundedFilled.PlayNext, "Play next", enabled = upcoming.isNotEmpty())
            FrameIconButton({ actions.addToPlaylist(ids) }, Icons.RoundedFilled.PlaylistAdd, "Add to playlist", enabled = hasSelection)
            FrameIconButton({ actions.remove(upcoming) }, Icons.RoundedFilled.PlaylistRemove, "Remove from the queue", enabled = upcoming.isNotEmpty())
            FrameIconButton(
              onClick = { actions.select(if (ids.size == list.items.size) emptySet() else list.items.mapTo(linkedSetOf()) { it.queueEntryId }) },
              icon = Icons.RoundedFilled.Checklist,
              contentDescription = if (ids.size == list.items.size) "Select none" else "Select all",
            )
          },
          containerColor = Color.Transparent,
        )
      } else {
        Column(Modifier.weight(1f).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          if (title != null) {
            Text(
              title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = colors.textPrimary,
              modifier = Modifier.semantics { heading() },
            )
          }
          Text(
            remember(queue) { queueFacts(queue) },
            style = if (title == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        AnimatedVisibility(list.hasLostCurrent, enter = motion.appear(), exit = motion.disappear()) {
          Box(
            Modifier
              .size(44.dp)
              .clip(CircleShape)
              .clickable(onClick = onShowCurrent)
              .semantics {
                contentDescription = "Go to the current song"
                role = Role.Button
              },
            contentAlignment = Alignment.Center,
          ) { PlayingBars(isPaused, Modifier.size(18.dp)) }
        }
        if (list.canEdit) QueueMenu(queue, actions)
      }
    }
  }
}

@Composable
private fun QueueMenu(
  queue: PlaybackQueueState,
  actions: MusicQueueActions,
) {
  var isOpen by remember { mutableStateOf(false) }
  Box {
    FrameIconButton({ isOpen = true }, Icons.RoundedFilled.MoreVert, "Queue options")
    FrameDropdownMenu(isOpen, { isOpen = false }) {
      val repeated = remember(queue.items, isOpen) { if (isOpen) PlaybackQueueReducer.repeatedEntries(queue) else emptySet() }
      val upcoming = remember(queue, isOpen) { if (isOpen) PlaybackQueueReducer.upcomingEntries(queue) else emptySet() }

      fun run(action: () -> Unit) {
        isOpen = false
        action()
      }
      FrameDropdownMenuItem("Select songs", { run { actions.select(emptySet()) } }, Icons.RoundedFilled.Checklist)
      FrameDropdownMenuItem("Save as playlist", { run(actions::saveQueue) }, Icons.RoundedFilled.PlaylistAdd)
      if (repeated.isNotEmpty()) {
        FrameDropdownMenuItem("Remove ${countOf(repeated.size, "repeated song")}", { run { actions.remove(repeated) } }, Icons.RoundedFilled.Files)
      }
      if (upcoming.isNotEmpty()) {
        FrameDropdownMenuItem("Clear what comes next", { run { actions.remove(upcoming) } }, Icons.RoundedFilled.PlaylistRemove)
      }
    }
  }
}

/** The songs of the queue. Keys are the ids of the entries, so that a song may be in it twice. */
internal fun LazyListScope.musicQueue(
  list: MusicQueueList,
  actions: MusicQueueActions,
  isPaused: Boolean,
  onPlay: (PlaybackItem) -> Unit,
) {
  val items = list.items
  items(items.size, key = { items[it].queueEntryId }, contentType = { "queueSong" }) { index ->
    QueueRow(items[index], index, items.size, list, actions, isPaused, onPlay)
  }
}

@Composable
private fun LazyItemScope.QueueRow(
  item: PlaybackItem,
  index: Int,
  count: Int,
  list: MusicQueueList,
  actions: MusicQueueActions,
  isPaused: Boolean,
  onPlay: (PlaybackItem) -> Unit,
) {
  val id = item.queueEntryId
  val isCurrent = list.queue.currentItem?.queueEntryId == id
  val selected = actions.selected
  val content: @Composable (ReorderableCollectionItemScope?, Boolean) -> Unit = { dragScope, isDragging ->
    FrameSwipeToRemove(
      enabled = list.canEdit && !isCurrent && selected == null && !isDragging,
      label = "Remove from the queue",
      icon = Icons.RoundedFilled.PlaylistRemove,
      onRemove = { actions.remove(setOf(id)) },
    ) { row, isSwiped ->
      FrameSongRow(
        modifier = row,
        title = item.label,
        subtitle = joinFacts(item.artist, formatLength((item.durationSeconds ?: 0) * 1000L)),
        isPlaying = if (isCurrent) !isPaused else null,
        isSelected = selected?.contains(id),
        isLifted = isDragging || isSwiped,
        onClick = { if (selected != null) actions.toggle(id) else onPlay(item) },
        onLongClick = if (list.canEdit) ({ actions.toggle(id) }) else null,
        trailing =
          dragScope?.let { scope ->
            {
              with(scope) {
                FrameDragHandle(
                  label = item.label,
                  feedback = list.feedback,
                  canMoveUp = index > 0,
                  canMoveDown = index < count - 1,
                  onMove = { up -> PlaybackSession.moveQueueEntry(id, if (up) index - 1 else index + 1) },
                  onDropped = { list.onDropped(id) },
                )
              }
            }
          },
        cover = { QueueCover(item, if (isCurrent) !isPaused else null) },
      )
    }
  }
  if (list.canEdit && count > 1) {
    ReorderableItem(list.reorder, key = id, animateItemModifier = frameItemMotion()) { isDragging ->
      Box(Modifier.shadow(dragElevation(isDragging), FrameRadius.CardShape)) { content(this@ReorderableItem, isDragging) }
    }
  } else {
    Box(frameItemMotion()) { content(null, false) }
  }
}

/** The queue on its own, beside the player. It follows the current song for as long as that one is in sight. */
@Composable
internal fun MusicQueuePanel(
  actions: MusicQueueActions,
  isPaused: Boolean,
  onPlay: (PlaybackItem) -> Unit,
  modifier: Modifier = Modifier,
  title: String? = null,
) {
  val state = rememberLazyListState()
  val list = rememberMusicQueueList(state)
  val scope = rememberCoroutineScope()
  val animate = !frameMotion().reduced
  val current = list.queue.currentItem?.queueEntryId
  var followed by remember { mutableStateOf<Long?>(null) }
  LaunchedEffect(current) {
    val previous = followed
    followed = current
    when {
      previous == null -> list.showCurrent(itemsBefore = 0, headerPx = 0, animate = false)
      actions.selected == null && !list.isDragging && !state.isScrollInProgress && state.layoutInfo.visibleItemsInfo.any { it.key == previous } ->
        list.showCurrent(itemsBefore = 0, headerPx = 0, animate = animate)
    }
  }
  Column(modifier) {
    MusicQueueHeader(list, actions, isPaused, onShowCurrent = { scope.launch { list.showCurrent(0, 0, animate) } }, title = title)
    LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state, contentPadding = PaddingValues(bottom = 72.dp)) {
      musicQueue(list, actions, isPaused, onPlay)
    }
  }
}

/** Songs of the library share their cover with every other list. The rest bring their own. */
@Composable
private fun BoxScope.QueueCover(
  item: PlaybackItem,
  isPlaying: Boolean?,
) {
  val library by koinInject<MusicLibraryStore>().library.collectAsState()
  val song = remember(library, item.originalUri) { library?.songAt(item.originalUri) }
  if (song != null) return SongRowCover(song, isPlaying)
  val picture = rememberAudioAlbumArt(item.originalUri.ifBlank { item.playableUri }, item.artworkUri)
  val address = item.artworkUri?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
  val shape = Modifier.fillMaxSize().clip(FrameRadius.PosterShape)
  when {
    picture != null -> Image(remember(picture) { picture.asImageBitmap() }, contentDescription = null, contentScale = ContentScale.Crop, modifier = shape)
    address != null -> RemoteImage(url = address, contentDescription = null, contentScale = ContentScale.Crop, modifier = shape)
    else -> MusicCover(null, CoverSize.ROW, Modifier.fillMaxSize())
  }
  PlayingOverlay(isPlaying)
}

/** Short messages of the player, with “Undo” after removing songs. */
@Composable
internal fun MusicQueueMessage(
  actions: MusicQueueActions,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val accessibility = LocalAccessibilityManager.current
  val message = actions.message
  LaunchedEffect(message) {
    if (message == null) return@LaunchedEffect
    val canUndo = message.removed.isNotEmpty()
    val time = if (canUndo) UNDO_MS else MESSAGE_MS
    delay(accessibility?.calculateRecommendedTimeoutMillis(time, containsIcons = false, containsText = true, containsControls = canUndo) ?: time)
    if (actions.message === message) actions.message = null
  }
  // Keeps the text while the message leaves.
  var shown by remember { mutableStateOf<MusicQueueActions.Message?>(null) }
  if (message != null) shown = message
  AnimatedVisibility(message != null, modifier, enter = motion.rise(), exit = motion.sink()) {
    val current = shown ?: return@AnimatedVisibility
    Surface(
      shape = FrameRadius.CardShape,
      color = colors.surfaceElevated,
      contentColor = colors.textPrimary,
      border = BorderStroke(1.dp, colors.borderSubtle),
      shadowElevation = 6.dp,
      modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
    ) {
      Row(
        Modifier.heightIn(min = 52.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          current.text,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (current.removed.isNotEmpty()) {
          FrameGhostButton({ actions.undo(current) }) {
            Text("Undo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.accent)
          }
        }
      }
    }
  }
}

private const val UNDO_MS = 5_000L
private const val MESSAGE_MS = 2_200L

@Composable
internal fun MusicQueueSheets(actions: MusicQueueActions) {
  val collection = actions.collection ?: return
  val library by koinInject<MusicLibraryStore>().library.collectAsState()
  val items =
    remember(collection, library) {
      collection.items.map { item ->
        library?.songAt(item.originalUri)?.toPlaylistItem() ?: PlaylistItemInput(filePath = item.originalUri, fileName = item.label)
      }
    }
  FramePlaylistSheet(
    items = items,
    title = if (collection.isWholeQueue) "Save as playlist" else "Add to playlist",
    subtitle = if (items.size == 1) collection.items.first().label else songCount(items.size),
    onDismiss = { actions.collection = null },
    onDone = { message ->
      actions.stopSelecting()
      actions.message = MusicQueueActions.Message(message)
    },
  )
}

@Composable
internal fun rememberMusicQueueActions(): MusicQueueActions {
  val haptics = rememberAppHaptics()
  return remember(haptics) { MusicQueueActions(haptics) }
}
