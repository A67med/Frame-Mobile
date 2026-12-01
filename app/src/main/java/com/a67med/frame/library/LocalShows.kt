/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind

internal fun LibraryMediaEntity.localShowNameKey(): String =
  "${parsedTitle.trim().lowercase()}|${parsedYear ?: ""}"

internal fun localShowGroups(media: List<LibraryMediaEntity>): Map<String, List<LibraryMediaEntity>> {
  val episodes = media.filter { it.available && it.mediaKind == LocalMediaKind.EPISODE.name }
  val knownIds = episodes.filter { it.seriesTmdbId != null }
    .groupBy(LibraryMediaEntity::localShowNameKey)
    .mapValues { (_, matches) -> matches.mapNotNull { it.seriesTmdbId }.distinct().singleOrNull() }
  return episodes
    .groupBy { episode ->
      val key = episode.localShowNameKey()
      val id = episode.seriesTmdbId ?: knownIds[key]
      if (id != null) "tmdb:$id" else "local:$key"
    }.mapValues { (_, entries) ->
      entries.sortedWith(
        compareBy<LibraryMediaEntity> { it.seasonNumber ?: Int.MAX_VALUE }
          .thenBy { it.episodeNumber ?: Int.MAX_VALUE }
          .thenBy { it.fileName },
      )
    }
}
