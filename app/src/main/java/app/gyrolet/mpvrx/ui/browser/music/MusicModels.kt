/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.browser.music

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import app.gyrolet.mpvrx.R

@Immutable
enum class MusicTab(
  @StringRes val titleRes: Int,
) {
  SONGS(R.string.ui_songs),
  ALBUMS(R.string.ui_albums),
  ARTISTS(R.string.ui_artists),
  PLAYLISTS(R.string.ui_playlists),
  FOLDERS(R.string.search_category_folders),
}

/** Every section in the order the user gave them. One that was added since comes last. */
internal fun orderedMusicTabs(orderList: List<String>): List<MusicTab> {
  val known = orderList.mapNotNull { name -> MusicTab.entries.firstOrNull { it.name == name } }.distinct()
  return known + (MusicTab.entries - known.toSet())
}

/** The sections that are shown. There is always one. */
internal fun resolveVisibleMusicTabs(
  orderList: List<String>,
  enabledSet: Set<String>,
): List<MusicTab> = orderedMusicTabs(orderList).filter { it.name in enabledSet }.ifEmpty { listOf(MusicTab.SONGS) }

@Immutable
enum class MusicSortField(
  val displayName: String,
) {
  TITLE("Title"),
  ARTIST("Artist"),
  ALBUM("Album"),
  DURATION("Duration"),
  DATE_ADDED("Date Added"),
  TRACK_COUNT("Track Count"),
  YEAR("Year"),
}

internal val MusicTab.availableSortFields: List<MusicSortField>
  get() =
    when (this) {
      MusicTab.SONGS ->
        listOf(
          MusicSortField.TITLE,
          MusicSortField.ARTIST,
          MusicSortField.ALBUM,
          MusicSortField.DURATION,
          MusicSortField.DATE_ADDED,
          MusicSortField.YEAR,
        )
      MusicTab.ALBUMS ->
        listOf(
          MusicSortField.TITLE,
          MusicSortField.ARTIST,
          MusicSortField.TRACK_COUNT,
          MusicSortField.DATE_ADDED,
          MusicSortField.YEAR,
        )
      MusicTab.ARTISTS -> listOf(MusicSortField.TITLE, MusicSortField.TRACK_COUNT)
      MusicTab.PLAYLISTS, MusicTab.FOLDERS -> listOf(MusicSortField.TITLE, MusicSortField.TRACK_COUNT, MusicSortField.DATE_ADDED)
    }

@Immutable
enum class MusicSortOrder {
  ASCENDING,
  DESCENDING,
}

@Immutable
enum class MusicViewMode {
  LIST,
  GRID,
}
