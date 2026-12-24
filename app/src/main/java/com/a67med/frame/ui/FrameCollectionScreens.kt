/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.dragElevation
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.ui.utils.rememberReorderFeedback
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.CollectionSortMode
import com.a67med.frame.library.CinemaCollection
import com.a67med.frame.library.CinemaCollectionRepository
import com.a67med.frame.library.CollectionEntry
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatRuntime
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDragHandle
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameLoadingState
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameSegmentedControl
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.theme.moved
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.LocalDate

/** Every film series and every group the user made from movies on this device. */
@Serializable
object FrameCollectionsScreen : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val repository = koinInject<CinemaCollectionRepository>()
    val tmdb = koinInject<FrameTmdbClient>()
    val scope = rememberCoroutineScope()
    val stored by repository.collections.collectAsState()
    val grid = rememberLazyGridState()
    val scrolled by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 8 } }
    var creating by rememberSaveable { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    FrameScreen(
      title = "Collections",
      onBack = { backStack.popSafely() },
      isScrolled = scrolled,
      snackbar = snackbar,
      actions = { FrameIconButton({ creating = true }, Icons.RoundedFilled.Add, "New collection") },
    ) { bars ->
      val all = stored
      if (all == null) {
        Box(Modifier.fillMaxSize().padding(bars), contentAlignment = Alignment.Center) { FrameLoadingState() }
        return@FrameScreen
      }
      val hidden = all.filter { it.hidden }
      val shown = all.filterNot { it.hidden }
      val groups = shown.filter { it.isManual || it.local.size > 1 }.sortedWith(compareByDescending<CinemaCollection> { it.next != null }.thenByDescending { it.local.size }.thenBy { it.name.lowercase() })
      val single = shown.filter { !it.isManual && it.local.size == 1 }.sortedBy { it.name.lowercase() }
      if (all.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(bars), contentAlignment = Alignment.Center) {
          FrameEmptyState(
            icon = Icons.RoundedFilled.Collections,
            title = "No collections yet",
            message =
              if (tmdb.hasApiKey()) {
                "Film series appear here once Frame has matched your movies. You can also make a collection yourself."
              } else {
                "Connect TMDB in Settings and Frame groups your movies by film series. You can also make a collection yourself."
              },
            primaryActionLabel = "New collection",
            onPrimaryAction = { creating = true },
          )
        }
        return@FrameScreen
      }
      LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        state = grid,
        contentPadding = frameListPadding(bars),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        items(groups, key = { it.id }, contentType = { "group" }) { group ->
          CollectionCard(group, { backStack.navigateTo(FrameCollectionScreen(group.id)) }, Modifier.then(frameItemMotion()))
        }
        if (single.isNotEmpty()) {
          item(key = "single", span = { GridItemSpan(maxLineSpan) }) {
            Text(
              "One movie so far",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = FrameTheme.colors.textPrimary,
              modifier = Modifier.padding(start = 4.dp, top = 10.dp),
            )
          }
          items(single, key = { it.id }, contentType = { "single" }) { group ->
            FrameMediaRow(
              title = group.name,
              subtitle = collectionFacts(group),
              supporting = group.local.first().title,
              supportingLines = 1,
              imageUrl = FrameTmdbClient.posterUrl(group.posterPath, "w185"),
              onClick = { backStack.navigateTo(FrameCollectionScreen(group.id)) },
              modifier = Modifier.then(frameItemMotion()),
            )
          }
        }
        if (hidden.isNotEmpty()) {
          item(key = "hidden", span = { GridItemSpan(maxLineSpan) }) {
            FrameGhostButton(onClick = { showHidden = !showHidden }) {
              Text(if (showHidden) "Close hidden collections" else "Hidden collections (${hidden.size})", style = MaterialTheme.typography.labelLarge)
            }
          }
          if (showHidden) {
            items(hidden, key = { it.id }, contentType = { "single" }) { group ->
              FrameMediaRow(
                title = group.name,
                subtitle = collectionFacts(group),
                imageUrl = FrameTmdbClient.posterUrl(group.posterPath, "w185"),
                dimmed = true,
                modifier = Modifier.then(frameItemMotion()),
                trailing = {
                  FrameSecondaryButton(onClick = { scope.launch { repository.setHidden(group.id, false) } }) {
                    Text("Show", style = MaterialTheme.typography.labelLarge)
                  }
                },
              )
            }
          }
        }
      }
    }
    if (creating) {
      NewCollection(
        onDismiss = { creating = false },
        onCreated = { id ->
          creating = false
          backStack.navigateTo(FrameCollectionScreen(id))
        },
      )
    }
  }
}

/** "3 of 5 movies here · 1 watched": how much of a series is on the device, never more than that. */
internal fun collectionFacts(collection: CinemaCollection): String {
  val local = collection.local.size
  val here = if (collection.missing.isEmpty()) countOf(local, "movie") else "$local of ${collection.entries.size} movies here"
  return listOfNotNull(here, collection.watchedCount.takeIf { it > 0 }?.let { "$it watched" }).joinToString(" · ")
}

/** A film series at a glance. The strip has one mark per movie, in viewing order. */
@Composable
internal fun CollectionCard(
  collection: CinemaCollection,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  Box(
    modifier
      .fillMaxWidth()
      .appPressFeedback(interaction, pressedScale = 0.98f, reduceMotion = frameMotion().reduced)
      .aspectRatio(16f / 9f)
      .clip(FrameRadius.PanelShape)
      .background(colors.surfacePanel)
      .combinedClickable(interaction, indication = null, onClick = onClick),
  ) {
    FrameAsyncImage(
      url = FrameTmdbClient.backdropUrl(collection.backdropPath) ?: FrameTmdbClient.posterUrl(collection.posterPath, "w500"),
      localUri = collection.local.firstOrNull()?.media?.documentUri,
      contentDescription = null,
      modifier = Modifier.fillMaxSize(),
    )
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.86f))))
    Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        collection.name,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = fontFamilyForText(collection.name),
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(collectionFacts(collection), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.82f))
      InstallmentStrip(collection, Modifier.padding(top = 7.dp), onArtwork = true)
    }
  }
}

/** Filled: watched. Light: on this device. Faint: not here. */
@Composable
internal fun InstallmentStrip(
  collection: CinemaCollection,
  modifier: Modifier = Modifier,
  onArtwork: Boolean = false,
) {
  if (collection.entries.size !in 2..24) return
  val colors = FrameTheme.colors
  val here = if (onArtwork) Color.White.copy(alpha = 0.72f) else colors.textSecondary
  val away = if (onArtwork) Color.White.copy(alpha = 0.24f) else colors.progressTrack
  Row(
    modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = collectionFacts(collection) },
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    collection.entries.forEach { entry ->
      val color =
        when {
          entry.media == null -> away
          entry.isWatched -> colors.accent
          else -> here
        }
      Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(color))
    }
  }
}

@Composable
private fun NewCollection(
  onDismiss: () -> Unit,
  onCreated: (Long) -> Unit,
) {
  val repository = koinInject<CinemaCollectionRepository>()
  val scope = rememberCoroutineScope()
  var name by rememberSaveable { mutableStateOf("") }
  var picking by rememberSaveable { mutableStateOf(false) }
  if (picking) {
    FrameMoviePickerSheet(
      title = name.trim(),
      confirm = ::addMoviesLabel,
      onDismiss = onDismiss,
      onPicked = { movies -> scope.launch { onCreated(repository.create(name, movies)) } },
    )
  } else {
    FrameDialog(
      onDismissRequest = onDismiss,
      title = "New collection",
      subtitle = "Put movies together in any order you like.",
      confirmLabel = "Choose movies",
      confirmEnabled = name.isNotBlank(),
      onConfirm = { picking = true },
    ) {
      FrameTextField(name, { name = it.take(80) }, placeholder = "Name", modifier = Modifier.fillMaxWidth())
    }
  }
}

@Serializable
data class FrameCollectionScreen(
  val id: Long,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val repository = koinInject<CinemaCollectionRepository>()
    val scope = rememberCoroutineScope()
    val stored by repository.collections.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val actions = rememberFrameMediaActions(snackbar)
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val collection = stored?.firstOrNull { it.id == id }
    if (collection == null) {
      FrameScreen("", { backStack.popSafely() }) { bars ->
        Box(Modifier.fillMaxSize().padding(bars), contentAlignment = Alignment.Center) {
          if (stored == null) {
            FrameLoadingState()
          } else {
            FrameEmptyState(icon = Icons.RoundedFilled.Collections, title = "This collection is gone", message = "None of its movies are in your library any more.")
          }
        }
      }
      return
    }

    val today = remember { LocalDate.now() }
    val next = collection.next
    DetailFrame(
      title = collection.name,
      onBack = { backStack.popSafely() },
      imageUrl = FrameTmdbClient.backdropUrl(collection.backdropPath, "w1280") ?: FrameTmdbClient.posterUrl(collection.posterPath, "w500"),
      localUri = collection.local.firstOrNull()?.media?.documentUri,
      snackbar = snackbar,
      actions = { DetailTopButton(Icons.RoundedFilled.MoreVert, "Collection options") { showMenu = true } },
      heading = {
        val years = collection.entries.mapNotNull { it.year.toIntOrNull() }
        DetailHeading(
          title = collection.name,
          facts =
            listOfNotNull(
              collectionFacts(collection),
              if (years.isNotEmpty()) (if (years.min() == years.max()) years.min().toString() else "${years.min()}–${years.max()}") else null,
            ).joinToString(" · "),
          genres = if (collection.isManual) "Your collection" else "",
        )
        InstallmentStrip(collection, Modifier.padding(top = 12.dp))
      },
    ) {
      if (next?.media != null) {
        item(key = "play", contentType = "actions") {
          FrameButton(
            onClick = { actions.play(next.media) },
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp).heightIn(min = 50.dp),
          ) {
            Icon(Icons.RoundedFilled.PlayArrow, null, Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Text(
              "${if (next.fraction > 0f) "Resume" else "Play"} ${next.title}",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      if (collection.overview.isNotBlank()) {
        item(key = "overview", contentType = "text") { DetailText(collection.overview, Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp)) }
      }
      if (collection.entries.size > 1) {
        item(key = "order", contentType = "order") {
          Column(Modifier.padding(20.dp, 20.dp, 20.dp, 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FrameSegmentedControl(
              options = listOf(CollectionSortMode.RELEASE to "Release order", CollectionSortMode.CUSTOM to "Your order"),
              selected = collection.sortMode,
              onSelected = { scope.launch { repository.setSortMode(id, it) } },
            )
            if (collection.sortMode == CollectionSortMode.CUSTOM) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  "TMDB has no story order, so this one is yours to arrange.",
                  style = MaterialTheme.typography.bodySmall,
                  color = FrameTheme.colors.textSecondary,
                  modifier = Modifier.weight(1f),
                )
                FrameGhostButton(onClick = { backStack.navigateTo(FrameCollectionOrderScreen(id)) }) {
                  Text("Arrange", style = MaterialTheme.typography.labelLarge)
                }
              }
            }
          }
        }
      }
      itemsIndexed(collection.entries, key = { _, entry -> entry.key }, contentType = { _, _ -> "entry" }) { index, entry ->
        CollectionRow(
          index = index,
          entry = entry,
          isReleased = entry.isReleased(today),
          actions = actions,
          onOpen = {
            if (entry.media != null) actions.open(entry.media) else entry.tmdbId?.let { backStack.navigateTo(FrameMovieDetailScreen(tmdbId = it)) }
          },
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp).then(frameItemMotion()),
        )
      }
      item(key = "add", contentType = "add") {
        FrameSecondaryButton(onClick = { adding = true }, modifier = Modifier.padding(20.dp, 12.dp)) {
          Icon(Icons.RoundedFilled.Add, null, Modifier.size(17.dp))
          Spacer(Modifier.width(8.dp))
          Text("Add movies", style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    if (showMenu) {
      CollectionMenu(
        collection = collection,
        onDismiss = { showMenu = false },
        onArrange = { backStack.navigateTo(FrameCollectionOrderScreen(id)) },
        onRename = { renaming = true },
        onDelete = { deleting = true },
        onHide = {
          scope.launch { repository.setHidden(id, true) }
          backStack.popSafely()
        },
        onRestore = {
          scope.launch {
            repository.restoreRemoved(id)
            actions.say("Showing every movie of this series")
          }
        },
      )
    }
    if (adding) {
      val present = remember(collection) { collection.entries.mapNotNullTo(hashSetOf()) { it.media?.id } }
      FrameMoviePickerSheet(
        title = "Add to ${collection.name}",
        confirm = ::addMoviesLabel,
        onDismiss = { adding = false },
        isOffered = { it.id !in present },
        onPicked = { movies ->
          adding = false
          scope.launch { repository.add(collection, movies) }
        },
      )
    }
    if (renaming) {
      var name by rememberSaveable { mutableStateOf(collection.name) }
      FrameDialog(
        onDismissRequest = { renaming = false },
        title = "Rename collection",
        confirmLabel = "Save",
        confirmEnabled = name.isNotBlank(),
        onConfirm = {
          renaming = false
          scope.launch { repository.rename(id, name) }
        },
      ) { FrameTextField(name, { name = it.take(80) }, placeholder = "Name", modifier = Modifier.fillMaxWidth()) }
    }
    if (deleting) {
      FrameDialog(
        onDismissRequest = { deleting = false },
        title = "Delete “${collection.name}”?",
        subtitle = "Only the collection goes. The movies stay in your library and on this device.",
        confirmLabel = "Delete collection",
        confirmDestructive = true,
        onConfirm = {
          deleting = false
          scope.launch { repository.delete(id) }
          backStack.popSafely()
        },
      )
    }
  }
}

@Composable
private fun CollectionRow(
  index: Int,
  entry: CollectionEntry,
  isReleased: Boolean,
  actions: FrameMediaActions,
  onOpen: () -> Unit,
  modifier: Modifier,
) {
  val media = entry.media
  FrameMediaRow(
    title = entry.title,
    subtitle = listOfNotNull("${index + 1}", entry.year.takeIf(String::isNotBlank), media?.runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntime)).joinToString(" · "),
    imageUrl = FrameTmdbClient.posterUrl(entry.posterPath, "w185"),
    localUri = media?.documentUri,
    watched = entry.isWatched,
    progress = entry.fraction.takeIf { it > 0f },
    status =
      when {
        media != null -> null
        !isReleased -> "Not released yet" to FrameTone.NEUTRAL
        else -> "Not on this device" to FrameTone.NEUTRAL
      },
    dimmed = media == null,
    sharedElementKey = media?.posterKey ?: entry.tmdbId?.let { "poster-movie-$it" },
    onClick = onOpen,
    onClickLabel = "Details",
    onLongClick = if (media != null) ({ actions.show(media) }) else null,
    modifier = modifier,
    trailing = if (media != null) ({ FramePlayDot({ actions.play(media) }, "Play ${entry.title}") }) else null,
  )
}

@Composable
private fun CollectionMenu(
  collection: CinemaCollection,
  onDismiss: () -> Unit,
  onArrange: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  onHide: () -> Unit,
  onRestore: () -> Unit,
) {
  fun run(action: () -> Unit) {
    onDismiss()
    action()
  }
  FrameSheet(onDismiss, collection.name, collectionFacts(collection)) {
    FramePanel {
      FrameActionRow("Arrange and remove movies", { run(onArrange) }, icon = Icons.RoundedFilled.Reorder)
      if (collection.isManual) {
        FrameActionRow("Rename", { run(onRename) }, icon = Icons.RoundedFilled.Edit)
        FrameActionRow("Delete collection", { run(onDelete) }, subtitle = "Your movies stay", icon = Icons.RoundedFilled.Delete, destructive = true)
      } else {
        FrameActionRow("Bring back removed movies", { run(onRestore) }, icon = Icons.RoundedFilled.Restore)
        FrameActionRow("Hide this collection", { run(onHide) }, subtitle = "Its movies stay in the library", icon = Icons.RoundedFilled.VisibilityOff)
      }
    }
  }
}

/** Puts the movies of a collection in the user's order and takes out the ones that do not belong. */
@Serializable
data class FrameCollectionOrderScreen(
  val id: Long,
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val repository = koinInject<CinemaCollectionRepository>()
    val scope = rememberCoroutineScope()
    val stored by repository.collections.collectAsState()
    val collection = stored?.firstOrNull { it.id == id }
    var draft by remember { mutableStateOf<List<CollectionEntry>>(emptyList()) }
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(collection?.entries) { if (!isDragging) draft = collection?.entries.orEmpty() }
    val listState = rememberLazyListState()
    val feedback = rememberReorderFeedback()
    val reorder =
      rememberReorderableLazyListState(listState) { from, to ->
        isDragging = true
        draft = draft.moved(draft.indexOfFirst { it.key == from.key }, draft.indexOfFirst { it.key == to.key })
        feedback.move(from.index, to.index)
      }

    fun save() {
      isDragging = false
      scope.launch { repository.setOrder(id, draft.map { it.key }) }
    }

    FrameScreen("Arrange", { backStack.popSafely() }, subtitle = collection?.name) { bars ->
      LazyColumn(
        state = listState,
        contentPadding = frameListPadding(bars),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        items(draft, key = { it.key }) { entry ->
          ReorderableItem(reorder, key = entry.key) { dragging ->
            val index = draft.indexOfFirst { it.key == entry.key }
            FrameMediaRow(
              title = entry.title,
              subtitle = listOfNotNull("${index + 1}", entry.year.takeIf(String::isNotBlank)).joinToString(" · "),
              imageUrl = FrameTmdbClient.posterUrl(entry.posterPath, "w185"),
              localUri = entry.media?.documentUri,
              dimmed = entry.media == null,
              modifier = Modifier.shadow(dragElevation(dragging), FrameRadius.CardShape),
              trailing = {
                if (collection != null) {
                  FrameIconButton(
                    onClick = { scope.launch { repository.remove(collection, entry) } },
                    icon = Icons.RoundedFilled.Close,
                    contentDescription = "Remove ${entry.title}",
                    containerColor = Color.Transparent,
                    tint = FrameTheme.colors.textSecondary,
                  )
                }
                FrameDragHandle(
                  label = entry.title,
                  feedback = feedback,
                  canMoveUp = index > 0,
                  canMoveDown = index < draft.lastIndex,
                  onMove = { up ->
                    draft = draft.moved(index, if (up) index - 1 else index + 1)
                    save()
                  },
                  onDropped = ::save,
                )
              },
            )
          }
        }
      }
    }
  }
}
