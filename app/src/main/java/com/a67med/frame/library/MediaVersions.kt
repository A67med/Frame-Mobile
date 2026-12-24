/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.data.WatchProgressEntity

/**
 * Several files of one movie or episode, shown as one title.
 *
 * Only files matched to the same movie, or to the same episode of the same show, are versions of each
 * other. Files Frame could not identify always stay separate, however alike their names are.
 */
class MediaVersions private constructor(
  /** One row per title, in the order of the library: the version Frame plays. */
  val titles: List<LibraryMediaEntity>,
  private val versionsById: Map<Long, List<LibraryMediaEntity>>,
) {
  /** Every version of the title [media] belongs to, the one Frame plays first. */
  fun of(media: LibraryMediaEntity): List<LibraryMediaEntity> = versionsById[media.id] ?: listOf(media)

  /** The version Frame plays for the title [media] belongs to. */
  fun mainOf(media: LibraryMediaEntity): LibraryMediaEntity = versionsById[media.id]?.first() ?: media

  /** Titles held by more than one file, each with all its files. */
  val titlesWithSeveralFiles: List<List<LibraryMediaEntity>> by lazy {
    titles.mapNotNull { versionsById[it.id] }
  }

  companion object {
    fun resolve(
      media: List<LibraryMediaEntity>,
      progressOf: (LibraryMediaEntity) -> WatchProgressEntity? = { null },
    ): MediaVersions {
      val showKeys = HashMap<Long, String>()
      for ((key, episodes) in localShowGroups(media)) episodes.forEach { showKeys[it.id] = key }
      val groups = LinkedHashMap<String, MutableList<LibraryMediaEntity>>()
      for (item in media) groups.getOrPut(titleKey(item, showKeys[item.id])) { mutableListOf() }.add(item)

      val titles = ArrayList<LibraryMediaEntity>(groups.size)
      val versionsById = HashMap<Long, List<LibraryMediaEntity>>()
      for (group in groups.values) {
        val sorted =
          if (group.size == 1) {
            group
          } else {
            val lastPlayed = group.associate { it.id to (progressOf(it)?.lastWatchedAt ?: 0L) }
            group.sortedWith(
              compareByDescending<LibraryMediaEntity> { it.preferredVersion }
                .thenByDescending { lastPlayed.getValue(it.id) }
                .thenByDescending { VersionTraits.of(it.fileName).lines }
                .thenByDescending { it.fileSize }
                .thenBy { it.id },
            )
          }
        titles.add(sorted.first())
        if (sorted.size > 1) sorted.forEach { versionsById[it.id] = sorted }
      }
      return MediaVersions(titles, versionsById)
    }

    private fun titleKey(
      item: LibraryMediaEntity,
      showKey: String?,
    ): String =
      when {
        item.mediaKind == LocalMediaKind.MOVIE.name && item.tmdbId != null -> "movie:${item.tmdbId}"
        showKey != null && item.seasonNumber != null && item.episodeNumber != null ->
          "$showKey|${item.seasonNumber}|${item.episodeNumber}"
        else -> "file:${item.id}"
      }
  }
}

/**
 * The record that describes a title held by several files: the one being watched if it is the newer
 * one, otherwise the finished one.
 */
internal fun titleProgress(records: List<WatchProgressEntity>): WatchProgressEntity? {
  if (records.size <= 1) return records.firstOrNull()
  val unfinished = records.filter(ContinueWatchingEligibility::isUnfinished).maxByOrNull { it.lastWatchedAt }
  val watched = records.filter { it.watched }.maxByOrNull { it.lastWatchedAt }
  return when {
    unfinished == null -> watched ?: records.maxByOrNull { it.lastWatchedAt }
    watched == null || unfinished.lastWatchedAt > watched.lastWatchedAt -> unfinished
    else -> watched
  }
}

/** What a file name says about picture and source. Frame reads names here, not the video itself. */
data class VersionTraits(
  val lines: Int,
  val labels: List<String>,
) {
  companion object {
    private val resolutions =
      listOf(
        2160 to Regex("""(?i)(?<![a-z0-9])(2160p|4k|uhd)(?![a-z0-9])"""),
        1440 to Regex("""(?i)(?<![a-z0-9])1440p(?![a-z0-9])"""),
        1080 to Regex("""(?i)(?<![a-z0-9])1080[pi](?![a-z0-9])"""),
        720 to Regex("""(?i)(?<![a-z0-9])720p(?![a-z0-9])"""),
        576 to Regex("""(?i)(?<![a-z0-9])576[pi](?![a-z0-9])"""),
        480 to Regex("""(?i)(?<![a-z0-9])480[pi](?![a-z0-9])"""),
      )

    private val others =
      listOf(
        "Dolby Vision" to """dv|dovi|dolby[ ._-]?vision""",
        "HDR" to """hdr10\+?|hdr""",
        "Remux" to "remux",
        "Blu-ray" to """blu[ ._-]?ray|bdrip|brrip""",
        "WEB" to """web[ ._-]?dl|web[ ._-]?rip|web""",
        "DVD" to """dvd[ ._-]?rip|dvd""",
        "HDTV" to "hdtv",
        "Extended" to "extended",
        "Director’s cut" to """directors?['’]?s?[ ._-]?cut""",
        "Unrated" to "unrated",
        "IMAX" to "imax",
        "Theatrical" to "theatrical",
        "Remastered" to "remastered",
        "HEVC" to """x265|h[ ._-]?265|hevc""",
        "AV1" to "av1",
        "H.264" to """x264|h[ ._-]?264|avc""",
      ).map { (label, pattern) -> label to Regex("(?i)(?<![a-z0-9])(?:$pattern)(?![a-z0-9])") }

    fun of(fileName: String): VersionTraits {
      val name = fileName.substringBeforeLast('.')
      val lines = resolutions.firstOrNull { it.second.containsMatchIn(name) }?.first ?: 0
      val labels =
        buildList {
          if (lines > 0) add(if (lines == 2160) "4K" else "${lines}p")
          others.forEach { (label, pattern) -> if (pattern.containsMatchIn(name)) add(label) }
        }
      return VersionTraits(lines, labels)
    }
  }
}

/** The part watched so far, for the line under a poster. Null when nothing is left to continue. */
fun WatchProgressEntity.posterProgress(): Float? =
  if (!watched && durationMs > 0 && positionMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null
