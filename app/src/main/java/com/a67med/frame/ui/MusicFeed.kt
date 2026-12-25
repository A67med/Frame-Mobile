/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.runtime.Immutable
import app.gyrolet.mpvrx.database.repository.PlaylistItemInput
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.domain.recentlyplayed.repository.RecentlyPlayedRepository
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.ui.browser.music.MusicSortOrder
import app.gyrolet.mpvrx.ui.browser.music.MusicTab
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.music.MusicAlbum
import com.a67med.frame.music.MusicArtist
import com.a67med.frame.music.MusicFolder
import com.a67med.frame.music.MusicLibrary
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicPlaylist
import com.a67med.frame.music.MusicResults
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.MusicSort
import com.a67med.frame.music.MusicSorts
import com.a67med.frame.music.PlaylistEntry
import com.a67med.frame.music.SmartPlaylist
import com.a67med.frame.music.SmartPlaylists
import com.a67med.frame.music.SmartSongs
import com.a67med.frame.music.SongHistory
import com.a67med.frame.music.SongRules
import com.a67med.frame.music.filter
import com.a67med.frame.music.searchMusic
import com.a67med.frame.music.sortedAlbums
import com.a67med.frame.music.sortedArtists
import com.a67med.frame.music.sortedFolders
import com.a67med.frame.music.sortedPlaylists
import com.a67med.frame.music.sortedSongs
import com.a67med.frame.music.toPlaylistItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** The sections of Music in their order. */
@Immutable
data class MusicSections(
  val library: MusicLibrary,
  val sorts: MusicSorts,
  val rules: SongRules,
  /** The songs that pass [rules]. */
  val songs: List<MusicSong>,
  val albums: List<MusicAlbum>,
  val artists: List<MusicArtist>,
  val folders: List<MusicFolder>,
)

/**
 * What the Music screens show. It outlives them, so that a list is there at once when the user comes
 * back to it, and every screen, the player and Search show the same playlists.
 */
class FrameMusicFeed(
  store: MusicLibraryStore,
  private val playlistRepository: PlaylistRepository,
  recents: RecentlyPlayedRepository,
  private val preferences: FramePreferences,
  browserPreferences: BrowserPreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val library = store.library.filterNotNull()
  private val searchText = MutableStateFlow("")

  /** Emits again each midnight, because “last 7 days” and mixes change with the day. */
  private val day: Flow<Long> =
    flow {
      while (true) {
        emit(System.currentTimeMillis())
        val now = ZonedDateTime.now()
        delay(Duration.between(now, LocalDate.now().plusDays(1).atStartOfDay(now.zone)).toMillis().coerceAtLeast(60_000L))
      }
    }

  private val sorts: Flow<MusicSorts> =
    combine(preferences.musicSorts.changes(), browserPreferences.musicSortField.changes(), browserPreferences.musicSortOrder.changes()) { stored, field, order ->
      MusicSorts.decode(stored, legacy = MusicSort(field, order == MusicSortOrder.ASCENDING))
    }.distinctUntilChanged()

  @OptIn(ExperimentalCoroutinesApi::class)
  private val stored =
    playlistRepository
      .observeAllPlaylists(isAudio = true)
      .mapLatest { all -> all.map { it to playlistRepository.getPlaylistItems(it.id) } }
      .distinctUntilChanged()
      .flowOn(Dispatchers.IO)
      .shareIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), replay = 1)

  /** Favorites and the playlists the user made. Null until they were read. */
  val playlists: StateFlow<List<MusicPlaylist>?> =
    combine(stored, library, sorts) { stored, library, sorts ->
      stored.map { (playlist, items) -> MusicPlaylist.of(playlist, items, library) }.sortedPlaylists(sorts[MusicTab.PLAYLISTS])
    }.conflate().stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null)

  val history: StateFlow<SongHistory?> =
    combine(stored, recents.observeRecentlyPlayed(MOST_RECENTS)) { stored, recents ->
      SongHistory(
        favorites = stored.filter { (playlist, _) -> playlistRepository.isProtectedPlaylist(playlist) }.flatMapTo(hashSetOf()) { (_, items) -> items.map { it.filePath } },
        playedAt = recents.associate { it.filePath to it.timestamp },
      )
    }.stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null)

  private val ownSmart: Flow<List<SmartPlaylist>> = preferences.smartPlaylists.changes().map(SmartPlaylists::decode).distinctUntilChanged()

  /** Those the user made, then Frame's own that are not hidden and hold songs. */
  val smartPlaylists: StateFlow<List<SmartSongs>?> =
    combine(library, history.filterNotNull(), ownSmart, preferences.hiddenSmartPlaylists.changes(), day) { library, history, own, hidden, now ->
      own.map { SmartSongs(it, it.songs(library, history, now)) } +
        SmartPlaylists.builtIn(library).filterNot { it.id in hidden }.map { SmartSongs(it, it.songs(library, history, now)) }.filter { it.songs.isNotEmpty() }
    }.conflate().stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null)

  /** Null until the library was read. */
  val sections: StateFlow<MusicSections?> =
    combine(library, sorts, preferences.songRules.changes().map(SongRules::decode).distinctUntilChanged(), history.filterNotNull(), day) { library, sorts, rules, history, now ->
      MusicSections(
        library = library,
        sorts = sorts,
        rules = rules,
        songs = library.songs.filter(rules.filter(history, now)).sortedSongs(sorts[MusicTab.SONGS]),
        albums = library.albums.sortedAlbums(sorts[MusicTab.ALBUMS]),
        artists = library.artists.sortedArtists(sorts[MusicTab.ARTISTS]),
        folders = library.folders.sortedFolders(sorts[MusicTab.FOLDERS]),
      )
    }.conflate().stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null)

  /** What Music finds for its search field. Null while nothing is searched. */
  val results: StateFlow<MusicResults?> =
    combine(searchText, library, playlists, smartPlaylists) { text, library, playlists, smart ->
      if (text.isBlank()) null else searchMusic(text, library, playlists.orEmpty(), smart.orEmpty())
    }.conflate().stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null)

  fun search(text: String) {
    searchText.value = text
  }

  fun setSort(
    tab: MusicTab,
    sort: MusicSort,
  ) {
    val current = sections.value?.sorts ?: MusicSorts.decode(preferences.musicSorts.get())
    preferences.musicSorts.set(current.with(tab, sort).encode())
  }

  fun setRules(rules: SongRules) = preferences.songRules.set(rules.encode())

  /** Puts songs into a new playlist. */
  suspend fun createPlaylist(
    name: String,
    items: List<PlaylistItemInput> = emptyList(),
  ): Int =
    scope
      .async(Dispatchers.IO) {
        val id = playlistRepository.createPlaylist(name.trim(), isAudio = true).toInt()
        playlistRepository.addItemsToPlaylist(id, items)
        id
      }.await()

  /** Adds what the playlist does not hold yet. */
  suspend fun addToPlaylist(
    id: Int,
    items: List<PlaylistItemInput>,
  ) = change { playlistRepository.addItemsToPlaylist(id, items) }

  suspend fun rename(
    playlist: MusicPlaylist,
    name: String,
  ) = change { playlistRepository.getPlaylistById(playlist.id)?.let { playlistRepository.updatePlaylist(it.copy(name = name.trim())) } }

  /** Deletes the lists only. Their songs stay. */
  suspend fun delete(playlists: List<MusicPlaylist>) =
    change { playlists.forEach { playlist -> playlistRepository.getPlaylistById(playlist.id)?.let { playlistRepository.deletePlaylist(it) } } }

  suspend fun removeEntries(entries: List<PlaylistEntry>) = change { playlistRepository.removeItemsFromPlaylist(entries.map { it.item }) }

  suspend fun restoreEntries(entries: List<PlaylistEntry>) = change { playlistRepository.restorePlaylistItems(entries.map { it.item }) }

  suspend fun reorder(
    playlistId: Int,
    entryIds: List<Int>,
  ) = change { playlistRepository.reorderPlaylistItems(playlistId, entryIds) }

  suspend fun setFavorite(
    songs: List<MusicSong>,
    isFavorite: Boolean,
  ) = change { playlistRepository.setFavorites(songs.map { it.toPlaylistItem() }, isFavorite) }

  /** Finishes what was started, even if the screen that asked for it closes. */
  private suspend fun change(work: suspend () -> Unit) = scope.async(Dispatchers.IO) { work() }.await()

  /** Adds a smart playlist, or replaces the one with the same id. */
  @Synchronized
  fun save(playlist: SmartPlaylist) {
    val own = SmartPlaylists.decode(preferences.smartPlaylists.get())
    val updated = if (own.any { it.id == playlist.id }) own.map { if (it.id == playlist.id) playlist else it } else own + playlist
    preferences.smartPlaylists.set(SmartPlaylists.encode(updated))
  }

  /** Removes one the user made; hides one of Frame's. */
  @Synchronized
  fun remove(playlist: SmartPlaylist) {
    if (playlist.isBuiltIn) {
      preferences.hiddenSmartPlaylists.set(preferences.hiddenSmartPlaylists.get() + playlist.id)
    } else {
      preferences.smartPlaylists.set(SmartPlaylists.encode(SmartPlaylists.decode(preferences.smartPlaylists.get()).filterNot { it.id == playlist.id }))
    }
  }

  @Synchronized
  fun showAgain(playlist: SmartPlaylist) = preferences.hiddenSmartPlaylists.set(preferences.hiddenSmartPlaylists.get() - playlist.id)

  fun showHiddenSmartPlaylists() = preferences.hiddenSmartPlaylists.set(emptySet())

  /** Everything a search from outside of Music needs, once it is known. */
  suspend fun searchNow(query: String): MusicResults = searchMusic(query, library.first(), playlists.filterNotNull().first(), smartPlaylists.filterNotNull().first())

  private companion object {
    /** Long enough for a look at the player or another tab. */
    const val KEEP_MS = 15_000L
    const val MOST_RECENTS = 2_000
  }
}
