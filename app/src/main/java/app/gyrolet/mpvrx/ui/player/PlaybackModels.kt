/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player

import app.gyrolet.mpvrx.utils.media.HttpUtils
import app.gyrolet.mpvrx.utils.media.fileExtension
import app.gyrolet.mpvrx.utils.storage.FileTypeUtils
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private val nextPlaybackQueueEntryId = AtomicLong(1L)

enum class RepeatMode {
  OFF,
  ONE,
  ALL,
}

enum class PlaybackPhase {
  UNINITIALIZED,
  INITIALIZING,
  IDLE,
  LOADING,
  READY,
  BACKGROUND,
  STOPPING,
  ERROR,
}

/** Metadata needed to reopen a saved network item without putting credentials in a URI. */
data class NetworkPlaybackSource(
  val connectionId: Long,
  val relativePath: String,
  /** Size already supplied by a fresh directory listing, or -1 when reopening a saved reference. */
  val fileSize: Long = -1L,
)

/**
 * One self-contained queue item. Keeping these values together prevents URI/title/network path
 * lists from drifting out of alignment when a queue is moved or played in the background.
 */
data class PlaybackItem(
  val stableId: String,
  val originalUri: String,
  val playableUri: String = originalUri,
  val title: String? = null,
  val artist: String? = null,
  val mimeType: String? = null,
  val headers: Map<String, String> = emptyMap(),
  val networkSource: NetworkPlaybackSource? = null,
  val playlistItemId: Int? = null,
  val artworkUri: String? = null,
  val durationSeconds: Int? = null,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
  /** File index inside a multi-file torrent; lets a series episode restart its stream. */
  /** UI identity for this queue entry; copies and moves retain it even for duplicate media. */
  val queueEntryId: Long = nextPlaybackQueueEntryId.getAndIncrement(),
  val frameLibrary: Boolean = false,
) {

  companion object {
    fun fromUri(
      uri: String,
      stableId: String? = null,
      playableUri: String = uri,
      title: String? = null,
      artist: String? = null,
      mimeType: String? = null,
      headers: Map<String, String> = emptyMap(),
      networkSource: NetworkPlaybackSource? = null,
      playlistItemId: Int? = null,
      artworkUri: String? = null,
      durationSeconds: Int? = null,
      videoWidth: Int = 0,
      videoHeight: Int = 0,
    ): PlaybackItem =
      PlaybackItem(
        stableId =
          stableId
            ?: networkSource?.let { PlaybackIdentity.forNetwork(it.connectionId, it.relativePath) }
            ?: PlaybackIdentity.forUri(uri),
        originalUri = uri,
        playableUri = playableUri,
        title = title,
        artist = artist,
        mimeType = mimeType,
        headers = headers,
        networkSource = networkSource,
        playlistItemId = playlistItemId,
        artworkUri = artworkUri,
        durationSeconds = durationSeconds,
        videoWidth = videoWidth,
        videoHeight = videoHeight,
      )
  }
}

internal enum class DeclaredPlaybackMediaKind {
  AUDIO,
  VIDEO,
  UNKNOWN,
}

internal fun PlaybackItem.declaredMediaKind(): DeclaredPlaybackMediaKind {
  if (mimeType?.startsWith("audio/", ignoreCase = true) == true) return DeclaredPlaybackMediaKind.AUDIO
  if (mimeType?.startsWith("video/", ignoreCase = true) == true) return DeclaredPlaybackMediaKind.VIDEO
  val extensions =
    sequenceOf(originalUri, playableUri, title)
      .filterNotNull()
      .map(String::fileExtension)
      .filter(String::isNotBlank)
      .toSet()
  if (extensions.any(FileTypeUtils.VIDEO_EXTENSIONS::contains)) return DeclaredPlaybackMediaKind.VIDEO
  if (extensions.any(FileTypeUtils.AUDIO_EXTENSIONS::contains)) return DeclaredPlaybackMediaKind.AUDIO
  if (sequenceOf(originalUri, playableUri).any { candidate ->
      candidate.contains("/Audio/", ignoreCase = true) ||
        candidate.contains("includeItemTypes=Audio", ignoreCase = true)
    }
  ) {
    return DeclaredPlaybackMediaKind.AUDIO
  }
  return DeclaredPlaybackMediaKind.UNKNOWN
}

internal fun PlaybackItem.isDefinitelyAudioOnly(): Boolean = declaredMediaKind() == DeclaredPlaybackMediaKind.AUDIO

internal enum class PlaybackVideoSelection {
  DISABLED,
  IMMEDIATE,
}

internal fun PlaybackItem.videoSelection(): PlaybackVideoSelection =
  when (declaredMediaKind()) {
    DeclaredPlaybackMediaKind.AUDIO -> PlaybackVideoSelection.DISABLED
    DeclaredPlaybackMediaKind.VIDEO,
    DeclaredPlaybackMediaKind.UNKNOWN,
    -> PlaybackVideoSelection.IMMEDIATE
  }

data class PlaybackQueueState(
  val items: List<PlaybackItem> = emptyList(),
  val currentIndex: Int = -1,
  val isExplicitQueue: Boolean = false,
  val isM3u: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.OFF,
  val shuffleEnabled: Boolean = false,
  val shuffleOrder: List<Int> = emptyList(),
  val shufflePosition: Int = -1,
) {
  val currentItem: PlaybackItem?
    get() = items.getOrNull(currentIndex)

  val hasItems: Boolean
    get() = items.isNotEmpty()
}

internal object PlaybackQueueReducer {
  fun replace(
    previous: PlaybackQueueState,
    items: List<PlaybackItem>,
    requestedIndex: Int,
    isExplicitQueue: Boolean,
    isM3u: Boolean,
    shuffleOrder: List<Int> = emptyList(),
  ): PlaybackQueueState {
    if (items.isEmpty()) {
      return previous.copy(
        items = emptyList(),
        currentIndex = -1,
        isExplicitQueue = false,
        isM3u = false,
        shuffleOrder = emptyList(),
        shufflePosition = -1,
      )
    }

    val index = requestedIndex.coerceIn(items.indices)
    val replaced =
      previous.copy(
        items = items.toList(),
        currentIndex = index,
        isExplicitQueue = isExplicitQueue,
        isM3u = isM3u,
      )
    if (shuffleOrder.size == items.size && shuffleOrder.toSet() == items.indices.toSet()) {
      return replaced.copy(shuffleEnabled = true, shuffleOrder = shuffleOrder, shufflePosition = shuffleOrder.indexOf(index))
    }
    return rebuildShuffle(replaced)
  }

  fun select(
    previous: PlaybackQueueState,
    index: Int,
  ): PlaybackQueueState? {
    if (index !in previous.items.indices) return null
    val selected = previous.copy(currentIndex = index)
    if (!selected.shuffleEnabled) return selected

    val existingPosition = selected.shuffleOrder.indexOf(index)
    return if (existingPosition >= 0) {
      selected.copy(shufflePosition = existingPosition)
    } else {
      rebuildShuffle(selected)
    }
  }

  /** An entry that was taken out of the queue, with the places it had in the list and in the shuffle order. */
  data class RemovedEntry(
    val item: PlaybackItem,
    val index: Int,
    val shufflePosition: Int,
  )

  data class QueueRemoval(
    val state: PlaybackQueueState,
    val removed: List<RemovedEntry>,
  )

  fun move(
    previous: PlaybackQueueState,
    from: Int,
    to: Int,
  ): PlaybackQueueState? {
    if (from !in previous.items.indices || to !in previous.items.indices) return null
    if (from == to) return previous

    val reordered = previous.items.toMutableList()
    reordered.add(to, reordered.removeAt(from))
    val newCurrentIndex =
      when {
        from == previous.currentIndex -> to
        from < previous.currentIndex && to >= previous.currentIndex -> previous.currentIndex - 1
        from > previous.currentIndex && to <= previous.currentIndex -> previous.currentIndex + 1
        else -> previous.currentIndex
      }

    if (!previous.shuffleEnabled || previous.shuffleOrder.size != previous.items.size) {
      return rebuildShuffle(previous.copy(items = reordered, currentIndex = newCurrentIndex))
    }

    val remappedShuffle =
      previous.shuffleOrder.map { idx ->
        when {
          idx == from -> to
          from < to && idx in (from + 1)..to -> idx - 1
          from > to && idx in to until from -> idx + 1
          else -> idx
        }
      }
    val nextShufflePos =
      remappedShuffle.indexOf(newCurrentIndex).takeIf { it >= 0 }
        ?: previous.shufflePosition.coerceIn(0, remappedShuffle.lastIndex)
    return previous.copy(
      items = reordered,
      currentIndex = newCurrentIndex,
      shuffleOrder = remappedShuffle,
      shufflePosition = nextShufflePos,
    )
  }

  fun moveByEntryId(
    previous: PlaybackQueueState,
    fromEntryId: Long,
    toIndex: Int,
  ): PlaybackQueueState? {
    if (previous.items.isEmpty()) return null
    val from = previous.items.indexOfFirst { it.queueEntryId == fromEntryId }
    if (from < 0) return null
    return move(previous, from, toIndex.coerceIn(previous.items.indices))
  }

  /** The entries in the order they play. */
  fun inPlayOrder(state: PlaybackQueueState): List<PlaybackItem> = state.shuffledItems() ?: state.items

  /** Moves an entry to another place in the order of play. A shuffled queue keeps its own order beneath. */
  fun moveInPlayOrder(
    previous: PlaybackQueueState,
    entryId: Long,
    toPosition: Int,
  ): PlaybackQueueState? {
    val order = previous.shuffledItems() ?: return moveByEntryId(previous, entryId, toPosition)
    val from = order.indexOfFirst { it.queueEntryId == entryId }
    if (from < 0) return null
    val moved = order.toMutableList()
    moved.add(toPosition.coerceIn(order.indices), moved.removeAt(from))
    return previous.arranged(previous.items, moved)
  }

  /** Takes entries out of the queue. The one that plays stays, so playback is never interrupted. */
  fun removeEntries(
    previous: PlaybackQueueState,
    entryIds: Set<Long>,
  ): QueueRemoval? {
    val shufflePositions = previous.shuffleOrder.withIndex().associate { (position, index) -> index to position }
    val removed =
      previous.items.mapIndexedNotNull { index, item ->
        if (index == previous.currentIndex || item.queueEntryId !in entryIds) null else RemovedEntry(item, index, shufflePositions[index] ?: -1)
      }
    if (removed.isEmpty()) return null
    val gone = removed.mapTo(hashSetOf()) { it.item.queueEntryId }
    val state =
      previous.arranged(
        items = previous.items.filterNot { it.queueEntryId in gone },
        order = previous.shuffledItems()?.filterNot { it.queueEntryId in gone },
      )
    return QueueRemoval(state, removed)
  }

  /** Puts entries back where they were, however the rest of the queue has changed since. */
  fun restoreEntries(
    previous: PlaybackQueueState,
    removed: List<RemovedEntry>,
  ): PlaybackQueueState? {
    val present = previous.items.mapTo(hashSetOf()) { it.queueEntryId }
    val missing = removed.filterNot { it.item.queueEntryId in present }
    if (missing.isEmpty()) return null
    val items = previous.items.toMutableList()
    missing.sortedBy { it.index }.forEach { items.add(it.index.coerceIn(0, items.size), it.item) }
    val order = previous.shuffledItems()?.toMutableList()
    order?.let {
      missing.sortedBy { it.shufflePosition }.forEach { entry ->
        order.add((if (entry.shufflePosition >= 0) entry.shufflePosition else order.size).coerceIn(0, order.size), entry.item)
      }
    }
    return previous.arranged(items, order)
  }

  /** Lets entries play right after the current one, in the order they already have among themselves. */
  fun moveNext(
    previous: PlaybackQueueState,
    entryIds: Set<Long>,
  ): PlaybackQueueState? {
    val current = previous.currentItem ?: return null
    val order = previous.shuffledItems()
    val playing = order ?: previous.items
    val (moving, rest) = playing.partition { it.queueEntryId in entryIds && it.queueEntryId != current.queueEntryId }
    if (moving.isEmpty()) return null
    val at = rest.indexOfFirst { it.queueEntryId == current.queueEntryId } + 1
    val arranged = rest.subList(0, at) + moving + rest.subList(at, rest.size)
    return if (order != null) previous.arranged(previous.items, arranged) else previous.arranged(arranged, null)
  }

  /** Later entries of something that is already in the queue. The current entry counts as the first one. */
  fun repeatedEntries(state: PlaybackQueueState): Set<Long> {
    val seen = hashSetOf<String>()
    state.currentItem?.let { seen += it.stableId }
    return state.items.filterIndexed { index, item -> index != state.currentIndex && !seen.add(item.stableId) }.mapTo(hashSetOf()) { it.queueEntryId }
  }

  /** Everything that would still play after the current entry. */
  fun upcomingEntries(state: PlaybackQueueState): Set<Long> {
    val shuffled = state.shuffledItems()
    val position = if (shuffled != null) state.shufflePosition else state.currentIndex
    return (shuffled ?: state.items).drop(position + 1).mapTo(linkedSetOf()) { it.queueEntryId }
  }

  /** The entries in the order they play, or null while the queue plays as listed. */
  private fun PlaybackQueueState.shuffledItems(): List<PlaybackItem>? =
    if (shuffleEnabled && shuffleOrder.size == items.size) shuffleOrder.map { items[it] } else null

  /** The same queue with other places for its entries, still playing the same one. */
  private fun PlaybackQueueState.arranged(
    items: List<PlaybackItem>,
    order: List<PlaybackItem>?,
  ): PlaybackQueueState {
    val playing = currentItem?.queueEntryId
    val indexes = items.withIndex().associate { (index, item) -> item.queueEntryId to index }
    val arranged = copy(items = items, currentIndex = indexes[playing] ?: -1, isExplicitQueue = true)
    if (order == null) return rebuildShuffle(arranged)
    val newOrder = order.map { indexes.getValue(it.queueEntryId) }
    return arranged.copy(shuffleOrder = newOrder, shufflePosition = newOrder.indexOf(arranged.currentIndex))
  }

  fun insertNext(
    previous: PlaybackQueueState,
    additions: List<PlaybackItem>,
  ): PlaybackQueueState? = insert(previous, additions, playNext = true)

  fun append(
    previous: PlaybackQueueState,
    additions: List<PlaybackItem>,
  ): PlaybackQueueState? = insert(previous, additions, playNext = false)

  fun setRepeatMode(
    previous: PlaybackQueueState,
    repeatMode: RepeatMode,
  ): PlaybackQueueState = previous.copy(repeatMode = repeatMode)

  fun setShuffleEnabled(
    previous: PlaybackQueueState,
    enabled: Boolean,
  ): PlaybackQueueState =
    if (previous.shuffleEnabled == enabled) {
      previous
    } else if (enabled) {
      rebuildShuffle(previous.copy(shuffleEnabled = true))
    } else {
      previous.copy(
        shuffleEnabled = false,
        shuffleOrder = emptyList(),
        shufflePosition = -1,
      )
    }

  fun next(previous: PlaybackQueueState): PlaybackQueueState? = advance(previous, forward = true)

  fun previous(previous: PlaybackQueueState): PlaybackQueueState? = advance(previous, forward = false)

  fun hasNext(previous: PlaybackQueueState): Boolean = peek(previous, forward = true) != null

  fun hasPrevious(previous: PlaybackQueueState): Boolean = peek(previous, forward = false) != null

  fun peekNext(previous: PlaybackQueueState): PlaybackItem? = peek(previous, forward = true)

  fun peekPrevious(previous: PlaybackQueueState): PlaybackItem? = peek(previous, forward = false)

  private fun advance(
    previous: PlaybackQueueState,
    forward: Boolean,
  ): PlaybackQueueState? {
    if (previous.items.isEmpty()) return null

    val prepared =
      if (previous.shuffleEnabled && previous.shuffleOrder.size != previous.items.size) {
        rebuildShuffle(previous)
      } else {
        previous
      }

    val nextIndex = peekIndex(prepared, forward) ?: return null
    return if (prepared.shuffleEnabled) {
      prepared.copy(
        currentIndex = prepared.shuffleOrder[nextIndex],
        shufflePosition = nextIndex,
      )
    } else {
      prepared.copy(currentIndex = nextIndex)
    }
  }

  private fun peek(
    previous: PlaybackQueueState,
    forward: Boolean,
  ): PlaybackItem? {
    if (previous.items.isEmpty()) return null
    val prepared =
      if (previous.shuffleEnabled && previous.shuffleOrder.size != previous.items.size) {
        rebuildShuffle(previous)
      } else {
        previous
      }
    val nextIndex = peekIndex(prepared, forward) ?: return null
    val itemIndex = if (prepared.shuffleEnabled) prepared.shuffleOrder[nextIndex] else nextIndex
    return prepared.items.getOrNull(itemIndex)
  }

  private fun peekIndex(
    state: PlaybackQueueState,
    forward: Boolean,
  ): Int? {
    val position = if (state.shuffleEnabled) state.shufflePosition else state.currentIndex
    val lastIndex = if (state.shuffleEnabled) state.shuffleOrder.lastIndex else state.items.lastIndex
    if (position !in 0..lastIndex) return null

    return if (forward) {
      when {
        position < lastIndex -> position + 1
        state.repeatMode == RepeatMode.ALL -> 0
        else -> null
      }
    } else {
      when {
        position > 0 -> position - 1
        state.repeatMode == RepeatMode.ALL -> lastIndex
        else -> null
      }
    }
  }

  private fun insert(
    previous: PlaybackQueueState,
    additions: List<PlaybackItem>,
    playNext: Boolean,
  ): PlaybackQueueState? {
    if (additions.isEmpty() || previous.currentIndex !in previous.items.indices) return null

    if (!previous.shuffleEnabled) {
      val insertionIndex = if (playNext) previous.currentIndex + 1 else previous.items.size
      val items = previous.items.toMutableList().apply { addAll(insertionIndex, additions) }
      return previous.copy(
        items = items,
        isExplicitQueue = true,
        isM3u = false,
      )
    }

    val prepared =
      if (previous.shuffleOrder.size == previous.items.size) {
        previous
      } else {
        rebuildShuffle(previous)
      }
    val firstAddedIndex = prepared.items.size
    val addedIndexes = additions.indices.map { firstAddedIndex + it }
    val insertionPosition =
      if (playNext) {
        (prepared.shufflePosition + 1).coerceIn(0, prepared.shuffleOrder.size)
      } else {
        prepared.shuffleOrder.size
      }
    val shuffleOrder = prepared.shuffleOrder.toMutableList().apply { addAll(insertionPosition, addedIndexes) }
    return prepared.copy(
      items = prepared.items + additions,
      isExplicitQueue = true,
      isM3u = false,
      shuffleOrder = shuffleOrder,
    )
  }

  private fun rebuildShuffle(state: PlaybackQueueState): PlaybackQueueState {
    if (!state.shuffleEnabled || state.items.isEmpty()) {
      return state.copy(shuffleOrder = emptyList(), shufflePosition = -1)
    }
    val currentIndex = state.currentIndex.coerceIn(state.items.indices)
    val remaining =
      state.items.indices
        .filter { it != currentIndex }
        .shuffled()
    return state.copy(
      currentIndex = currentIndex,
      shuffleOrder = listOf(currentIndex) + remaining,
      shufflePosition = 0,
    )
  }
}

object PlaybackIdentity {
  private const val VERSION_PREFIX = "media:v2:"

  fun forNetwork(
    connectionId: Long,
    relativePath: String,
  ): String = digest("network\u0000$connectionId\u0000${normalizeNetworkPath(relativePath)}")

  fun forUri(uri: String): String = digest("uri\u0000${canonicalizeUri(uri)}")

  /** Gives every URI representation of the same local file one playback-state key. */
  fun forLocalPath(path: String): String = digest("local\u0000${normalizeLocalPath(path)}")

  private fun digest(value: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return VERSION_PREFIX +
      bytes.joinToString(separator = "") { byte ->
        (byte.toInt() and 0xff).toString(16).padStart(2, '0')
      }
  }

  private fun normalizeNetworkPath(path: String): String {
    val normalized =
      path.replace('\\', '/').split('/').fold(mutableListOf<String>()) { parts, part ->
        when (part) {
          "", "." -> Unit
          ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
          else -> parts += part
        }
        parts
      }
    return normalized.joinToString("/")
  }

  private fun normalizeLocalPath(path: String): String =
    runCatching { URI(null, null, path.replace('\\', '/'), null).normalize().path }
      .getOrDefault(path.replace('\\', '/'))
      .trim()

  private fun canonicalizeUri(raw: String): String {
    val parsed = runCatching { URI(raw) }.getOrNull() ?: return raw.trim()
    val scheme = parsed.scheme?.lowercase(Locale.ROOT)
    if (scheme != "http" && scheme != "https") return parsed.normalize().toString()

    val host = parsed.host?.lowercase(Locale.ROOT)
    val port =
      parsed.port.takeUnless { port ->
        port == -1 || (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
      } ?: -1
    return runCatching {
      URI(
        scheme,
        null,
        host,
        port,
        parsed.path.ifBlank { "/" },
        parsed.query,
        null,
      ).normalize().toString()
    }.getOrDefault(raw.trim())
  }
}
