/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import app.gyrolet.mpvrx.ui.browser.music.MusicSortField
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import app.gyrolet.mpvrx.ui.browser.music.availableSortFields
import com.a67med.frame.core.searchKey

data class MusicSort(
  val field: MusicSortField = MusicSortField.TITLE,
  val isAscending: Boolean = true,
)

/** Names start with A; dates, years and counts are most useful with the highest first. */
internal val MusicSortField.startsAscending: Boolean
  get() = this == MusicSortField.TITLE || this == MusicSortField.ARTIST || this == MusicSortField.ALBUM

/** How a section names a way of sorting. */
internal fun MusicSortField.label(tab: MusicTab): String =
  when (this) {
    MusicSortField.TITLE -> if (tab == MusicTab.SONGS || tab == MusicTab.ALBUMS) "Title" else "Name"
    MusicSortField.ARTIST -> "Artist"
    MusicSortField.ALBUM -> "Album"
    MusicSortField.DURATION -> "Length"
    MusicSortField.DATE_ADDED -> if (tab == MusicTab.PLAYLISTS) "Last changed" else "Date added"
    MusicSortField.TRACK_COUNT -> "Number of songs"
    MusicSortField.YEAR -> "Year"
  }

internal fun MusicSortField.directionLabel(isAscending: Boolean): String =
  when (this) {
    MusicSortField.TITLE, MusicSortField.ARTIST, MusicSortField.ALBUM -> if (isAscending) "A to Z" else "Z to A"
    MusicSortField.DURATION -> if (isAscending) "Shortest first" else "Longest first"
    MusicSortField.DATE_ADDED, MusicSortField.YEAR -> if (isAscending) "Oldest first" else "Newest first"
    MusicSortField.TRACK_COUNT -> if (isAscending) "Fewest first" else "Most first"
  }

/** Every section of Music keeps its own order. */
data class MusicSorts(
  private val byTab: Map<MusicTab, MusicSort> = emptyMap(),
) {
  operator fun get(tab: MusicTab): MusicSort = byTab[tab]?.takeIf { it.field in tab.availableSortFields } ?: MusicSort()

  fun with(
    tab: MusicTab,
    sort: MusicSort,
  ) = MusicSorts(byTab + (tab to sort))

  fun encode(): String = byTab.entries.joinToString(";") { (tab, sort) -> "${tab.name}=${sort.field.name}${if (sort.isAscending) '+' else '-'}" }

  companion object {
    /** [legacy] is the single order of versions before 1.2.0, which applied to the section it fits. */
    fun decode(
      stored: String,
      legacy: MusicSort = MusicSort(),
    ): MusicSorts {
      if (stored.isBlank()) return MusicSorts(MusicTab.entries.filter { legacy.field in it.availableSortFields }.associateWith { legacy })
      return MusicSorts(
        stored
          .split(';')
          .mapNotNull { part ->
            val tab = MusicTab.entries.firstOrNull { it.name == part.substringBefore('=') } ?: return@mapNotNull null
            val field = MusicSortField.entries.firstOrNull { it.name == part.substringAfter('=').dropLast(1) } ?: return@mapNotNull null
            tab to MusicSort(field, part.endsWith('+'))
          }.toMap(),
      )
    }
  }
}

/** Sorts by a key that is worked out once for each item. What has no key comes last either way. */
private fun <T, K : Comparable<K>> List<T>.sortedByKey(
  isAscending: Boolean,
  then: Comparator<T>? = null,
  key: (T) -> K?,
): List<T> {
  val (known, unknown) = map { key(it) to it }.partition { it.first != null }
  val byKey = Comparator<Pair<K?, T>> { a, b -> a.first!!.compareTo(b.first!!) }
  val order = if (isAscending) byKey else byKey.reversed()
  val complete = if (then == null) order else order.thenComparator { a, b -> then.compare(a.second, b.second) }
  val rest = unknown.map { it.second }.let { if (then == null) it else it.sortedWith(then) }
  return known.sortedWith(complete).map { it.second } + rest
}

private fun nameKey(text: String): String? = searchKey(text).ifEmpty { null }

/** The songs are given by title, so equal ones stay in that order. */
fun List<MusicSong>.sortedSongs(sort: MusicSort): List<MusicSong> =
  when (sort.field) {
    MusicSortField.TITLE, MusicSortField.TRACK_COUNT -> sortedByKey(sort.isAscending) { nameKey(it.title) }
    MusicSortField.ARTIST ->
      sortedByKey(sort.isAscending, compareBy<MusicSong> { searchKey(it.album) }.then(albumOrder)) { nameKey(it.mainArtist) }
    MusicSortField.ALBUM -> sortedByKey(sort.isAscending, albumOrder) { nameKey(albumTitleOf(it)) }
    MusicSortField.DURATION -> sortedByKey(sort.isAscending) { song -> song.durationMs.takeIf { it > 0L } }
    MusicSortField.DATE_ADDED -> sortedByKey(sort.isAscending) { it.addedAt }
    MusicSortField.YEAR -> sortedByKey(sort.isAscending) { song -> song.year.takeIf { it > 0 } }
  }

fun List<MusicAlbum>.sortedAlbums(sort: MusicSort): List<MusicAlbum> =
  when (sort.field) {
    MusicSortField.ARTIST -> sortedByKey(sort.isAscending, compareBy { it.year }) { nameKey(it.artist) }
    MusicSortField.YEAR -> sortedByKey(sort.isAscending) { album -> album.year.takeIf { it > 0 } }
    MusicSortField.TRACK_COUNT -> sortedByKey(sort.isAscending) { it.songs.size }
    MusicSortField.DATE_ADDED -> sortedByKey(sort.isAscending) { album -> album.songs.maxOf { it.addedAt } }
    else -> sortedByKey(sort.isAscending) { nameKey(it.title) }
  }

/** Songs without an artist stay at the end. */
fun List<MusicArtist>.sortedArtists(sort: MusicSort): List<MusicArtist> =
  when (sort.field) {
    MusicSortField.TRACK_COUNT -> sortedByKey(sort.isAscending) { it.songs.size }
    else -> sortedByKey(sort.isAscending) { it.id.ifEmpty { null } }
  }

fun List<MusicFolder>.sortedFolders(sort: MusicSort): List<MusicFolder> =
  when (sort.field) {
    MusicSortField.TRACK_COUNT -> sortedByKey(sort.isAscending) { it.songs.size }
    MusicSortField.DATE_ADDED -> sortedByKey(sort.isAscending) { folder -> folder.songs.maxOf { it.addedAt } }
    else -> sortedByKey(sort.isAscending) { nameKey(it.name) }
  }

/** Favorites keep their place at the top. */
fun List<MusicPlaylist>.sortedPlaylists(sort: MusicSort): List<MusicPlaylist> {
  val (favorites, own) = partition { it.isFavorites }
  val sorted =
    when (sort.field) {
      MusicSortField.DATE_ADDED -> own.sortedByKey(sort.isAscending) { it.updatedAt }
      MusicSortField.TRACK_COUNT -> own.sortedByKey(sort.isAscending) { it.entries.size }
      else -> own.sortedByKey(sort.isAscending) { nameKey(it.name) }
    }
  return favorites + sorted
}

/** What the fast scroller shows while a list is dragged past this name. */
internal fun initialOf(name: String): String {
  val first = searchKey(name).firstOrNull(Char::isLetterOrDigit) ?: return "#"
  return if (first.isDigit()) "#" else first.uppercase()
}
