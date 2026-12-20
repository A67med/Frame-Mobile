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
    return rebuildShuffle(
      previous.copy(
        items = items.toList(),
        currentIndex = index,
        isExplicitQueue = isExplicitQueue,
        isM3u = isM3u,
      ),
    )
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

  data class QueueRemovalResult(
    val state: PlaybackQueueState,
    val removedItem: PlaybackItem,
    val removedIndex: Int,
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

  /**
   * Removes a single queue entry by its stable [queueEntryId] without ever removing or
   * interrupting the currently playing entry. Preserves shuffle order surgically.
   */
  fun removeByEntryId(
    previous: PlaybackQueueState,
    queueEntryId: Long,
  ): QueueRemovalResult? {
    val index = previous.items.indexOfFirst { it.queueEntryId == queueEntryId }
    if (index < 0 || index == previous.currentIndex) return null

    val removedItem = previous.items[index]
    val remaining = ArrayList<PlaybackItem>(previous.items.size - 1)
    for (i in previous.items.indices) {
      if (i != index) remaining.add(previous.items[i])
    }
    val newCurrentIndex =
      if (index < previous.currentIndex) previous.currentIndex - 1 else previous.currentIndex

    val updated =
      if (previous.shuffleEnabled) {
        if (previous.shuffleOrder.size == previous.items.size) {
          var removedShufflePos = -1
          val newShuffleOrder = ArrayList<Int>(previous.shuffleOrder.size - 1)
          for (pos in previous.shuffleOrder.indices) {
            val mapped = previous.shuffleOrder[pos]
            if (mapped == index) {
              removedShufflePos = pos
            } else {
              newShuffleOrder.add(if (mapped > index) mapped - 1 else mapped)
            }
          }
          val newShufflePos =
            if (removedShufflePos in 0 until previous.shufflePosition) {
              previous.shufflePosition - 1
            } else {
              previous.shufflePosition.coerceIn(0, (newShuffleOrder.lastIndex).coerceAtLeast(0))
            }
          previous.copy(
            items = remaining,
            currentIndex = newCurrentIndex,
            isExplicitQueue = true,
            shuffleOrder = newShuffleOrder,
            shufflePosition = if (newShuffleOrder.isEmpty()) -1 else newShufflePos,
          )
        } else {
          rebuildShuffle(
            previous.copy(
              items = remaining,
              currentIndex = newCurrentIndex,
              isExplicitQueue = true,
            ),
          )
        }
      } else {
        previous.copy(
          items = remaining,
          currentIndex = newCurrentIndex,
          isExplicitQueue = true,
        )
      }

    return QueueRemovalResult(
      state = updated,
      removedItem = removedItem,
      removedIndex = index,
    )
  }

  /**
   * Restores a previously removed [PlaybackItem] back into the queue at [targetIndex] without
   * interrupting the active track or duplicating an already-present entry.
   */
  fun restoreItem(
    previous: PlaybackQueueState,
    item: PlaybackItem,
    targetIndex: Int,
  ): PlaybackQueueState? {
    if (previous.items.any { it.queueEntryId == item.queueEntryId }) return null
    val insertIndex = targetIndex.coerceIn(0, previous.items.size)
    val updatedItems = ArrayList<PlaybackItem>(previous.items.size + 1)
    updatedItems.addAll(previous.items)
    updatedItems.add(insertIndex, item)
    val newCurrentIndex =
      if (previous.currentIndex >= 0 && insertIndex <= previous.currentIndex) {
        previous.currentIndex + 1
      } else {
        previous.currentIndex
      }

    return if (previous.shuffleEnabled) {
      if (previous.shuffleOrder.size == previous.items.size) {
        val shiftedOrder =
          previous.shuffleOrder.mapTo(ArrayList(previous.shuffleOrder.size + 1)) { idx ->
            if (idx >= insertIndex) idx + 1 else idx
          }
        val shuffleInsertPos =
          if (previous.shufflePosition >= 0) {
            (previous.shufflePosition + 1).coerceIn(0, shiftedOrder.size)
          } else {
            shiftedOrder.size
          }
        shiftedOrder.add(shuffleInsertPos, insertIndex)
        previous.copy(
          items = updatedItems,
          currentIndex = newCurrentIndex,
          isExplicitQueue = true,
          shuffleOrder = shiftedOrder,
        )
      } else {
        rebuildShuffle(
          previous.copy(
            items = updatedItems,
            currentIndex = newCurrentIndex,
            isExplicitQueue = true,
          ),
        )
      }
    } else {
      previous.copy(
        items = updatedItems,
        currentIndex = newCurrentIndex,
        isExplicitQueue = true,
      )
    }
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
