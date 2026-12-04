/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.browser.playlist

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.domain.media.model.Video
import app.gyrolet.mpvrx.domain.media.model.VideoFolder
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.preferences.MediaLayoutMode
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.browser.cards.FolderCard
import app.gyrolet.mpvrx.ui.browser.cards.MediaSelectionGridGap
import app.gyrolet.mpvrx.ui.browser.cards.MediaSelectionListGap
import app.gyrolet.mpvrx.ui.browser.cards.VideoCard
import app.gyrolet.mpvrx.ui.browser.cards.mediaSelectionNeighbors
import app.gyrolet.mpvrx.ui.browser.cards.rememberVideoCardUiConfig
import app.gyrolet.mpvrx.ui.browser.components.BrowserTopBar
import app.gyrolet.mpvrx.ui.browser.dialogs.FolderSortDialog
import app.gyrolet.mpvrx.ui.browser.dialogs.VideoSortDialog
import app.gyrolet.mpvrx.ui.browser.folderlist.FolderListViewModel
import app.gyrolet.mpvrx.ui.browser.selection.rememberSelectionManager
import app.gyrolet.mpvrx.ui.browser.states.EmptyState
import app.gyrolet.mpvrx.ui.browser.videolist.VideoListViewModel
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.utils.sort.SortUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import app.gyrolet.mpvrx.ui.components.AppToast as Toast
import app.gyrolet.mpvrx.ui.utils.NavigationBackHandler as BackHandler

/** Where the picker sources its videos from. */

/**
 * In-app file picker for adding videos to a playlist.
 *
 * The local source browses storage folders (same folder browsing/sort experience as
 * [app.gyrolet.mpvrx.ui.browser.folderlist.FolderListScreen]), drills into one and multi-selects
 * videos using the app's own [rememberSelectionManager] + [BrowserTopBar] (same as
 * [app.gyrolet.mpvrx.ui.browser.videolist.VideoListScreen]), then adds them to the playlist via
 * [PlaylistDetailViewModel.addVideosToPlaylist] — mirrors
 *
 * The network source lists saved connections and hands off to [NetworkBrowserScreen] with
 * `targetPlaylistId`, which owns the selection state and writes the picked files to the playlist.
 */
@Serializable
data class PlaylistAddVideosScreen(
  val playlistId: Int,
  val isAudio: Boolean = false,
) : Screen {
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var contentWidthDp by remember { mutableStateOf<Int?>(null) }

    val browserPreferences = koinInject<BrowserPreferences>()
    val videoCardUiConfig = rememberVideoCardUiConfig()
    val showSubtitleIndicator by browserPreferences.showSubtitleIndicator.collectAsState()
    val folderLayoutMode by browserPreferences.folderViewFolderLayoutMode.collectAsState()
    val videoLayoutMode by browserPreferences.folderViewVideoLayoutMode.collectAsState()
    val manualGrid by browserPreferences.manualGridColumnsEnabled.collectAsState()
    val landscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val folderColumnPreference =
      if (landscape) {
        browserPreferences.folderGridColumnsLandscape
      } else {
        browserPreferences.folderGridColumnsPortrait
      }
    val videoColumnPreference =
      if (landscape) {
        browserPreferences.videoGridColumnsLandscape
      } else {
        browserPreferences.videoGridColumnsPortrait
      }
    val requestedFolderColumns by folderColumnPreference.collectAsState()
    val requestedVideoColumns by videoColumnPreference.collectAsState()
    val videoListState = rememberLazyListState()
    val videoGridState = rememberLazyGridState()

    val playlistDetailViewModel: PlaylistDetailViewModel =
      viewModel(
        key = "PlaylistDetailViewModel_$playlistId",
        factory = PlaylistDetailViewModel.factory(application, playlistId),
      )

    // Folder list step (mirrors FolderListScreen's browsing + sort)
    val folderListViewModel: FolderListViewModel =
      viewModel(factory = FolderListViewModel.factory(application))
    val videoFolders by folderListViewModel.videoFolders.collectAsState()
    val folderSortType by browserPreferences.folderSortType.collectAsState()
    val folderSortOrder by browserPreferences.folderSortOrder.collectAsState()
    val sortedFolders =
      remember(videoFolders, folderSortType, folderSortOrder) {
        SortUtils.sortFolders(videoFolders, folderSortType, folderSortOrder)
      }

    var selectedFolder by remember { mutableStateOf<VideoFolder?>(null) }
    val folder = selectedFolder

    var sortDialogOpen by remember { mutableStateOf(false) }

    // Video list step (mirrors VideoListScreen's browsing, sort and selection)
    val videoListViewModel: VideoListViewModel? =
      if (folder != null) {
        viewModel(
          key = "PlaylistAddVideosVideos_${folder.bucketId}_$isAudio",
          factory = VideoListViewModel.factory(application, folder.bucketId, includeAudio = isAudio),
        )
      } else {
        null
      }
    val currentVideos: List<Video> =
      if (videoListViewModel != null) {
        videoListViewModel.videos.collectAsState().value
      } else {
        emptyList()
      }
    val videoSortType by browserPreferences.videoSortType.collectAsState()
    val videoSortOrder by browserPreferences.videoSortOrder.collectAsState()
    val sortedVideos =
      remember(currentVideos, videoSortType, videoSortOrder, isAudio) {
        val filtered = currentVideos.filter { it.isAudio == isAudio }
        SortUtils.sortVideos(filtered, videoSortType, videoSortOrder)
      }

    // Selection manager for multi-select videos step
    val selectionManager =
      if (folder != null) {
        rememberSelectionManager(
          items = sortedVideos,
          getId = { it.id },
          onDeleteItems = { _, _ -> Pair(0, 0) },
        )
      } else {
        null
      }

    fun addSelectedToPlaylist() {
      val videos = selectionManager?.getSelectedItems() ?: emptyList()
      if (videos.isEmpty()) return
      scope.launch {
        playlistDetailViewModel.addVideosToPlaylist(videos)
        withContext(Dispatchers.Main) {
          Toast
            .makeText(
              context,
              context.getString(
                if (isAudio) R.string.playlist_add_songs_success else R.string.playlist_add_videos_success,
                videos.size,
              ),
              Toast.LENGTH_SHORT,
            ).show()
          backstack.popSafely()
        }
      }
    }

    // The local video step replaces the source tabs with the folder's name.
    val onLocalVideoStep = folder != null

    BackHandler {
      when {
        selectionManager?.isInSelectionMode == true -> selectionManager.clear()
        onLocalVideoStep -> selectedFolder = null
        else -> backstack.popSafely()
      }
    }

    Scaffold(
      containerColor =
        app.gyrolet.mpvrx.ui.theme
          .wallpaperAwareBackgroundColor(),
      topBar = {
        if (onLocalVideoStep) {
          BrowserTopBar(
            title = folder.name,
            isInSelectionMode = selectionManager?.isInSelectionMode == true,
            selectedCount = selectionManager?.selectedCount ?: 0,
            totalCount = sortedVideos.size,
            onCancelSelection = { selectionManager?.clear() },
            onBackClick = { selectedFolder = null },
            onSortClick = { sortDialogOpen = true },
            onSelectAll = { selectionManager?.selectAll() },
            onInvertSelection = { selectionManager?.invertSelection() },
            onDeselectAll = { selectionManager?.clear() },
          )
        } else {
          Column {
            BrowserTopBar(
              title =
                stringResource(
                  if (isAudio) R.string.playlist_add_songs_title else R.string.playlist_add_videos_title,
                ),
              isInSelectionMode = false,
              selectedCount = 0,
              totalCount = sortedFolders.size,
              onCancelSelection = {},
              onBackClick = { backstack.popSafely() },
              onSortClick = { sortDialogOpen = true },
            )
          }
        }
      },
      bottomBar = {
        // The selection manager belongs to the local folder step; showing its count while the
        // network source is on screen would offer to add videos the user can no longer see.
        val selectedCount = selectionManager?.selectedCount ?: 0
        if (selectedCount > 0) {
          Surface(tonalElevation = 3.dp) {
            Button(
              onClick = { addSelectedToPlaylist() },
              modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
              Text(
                stringResource(
                  if (isAudio) R.string.playlist_add_songs_button else R.string.playlist_add_videos_button,
                  selectedCount,
                ),
              )
            }
          }
        }
      },
    ) { padding ->
      if (folder == null) {
        if (sortedFolders.isEmpty()) {
          EmptyState(
            icon = Icons.RoundedFilled.Folder,
            title =
              stringResource(
                if (isAudio) {
                  R.string.playlist_add_songs_empty_folder_title
                } else {
                  R.string.playlist_add_videos_empty_title
                },
              ),
            message =
              stringResource(
                if (isAudio) {
                  R.string.playlist_add_songs_empty_folder_message
                } else {
                  R.string.playlist_add_videos_empty_message
                },
              ),
            modifier = Modifier.padding(padding),
          )
        } else if (folderLayoutMode == MediaLayoutMode.GRID) {
          BoxWithConstraints(
            modifier =
              Modifier.fillMaxSize().padding(padding).onSizeChanged {
                contentWidthDp =
                  with(density) {
                    it.width
                      .toDp()
                      .value
                      .toInt()
                  }
              },
          ) {
            val maximumColumns = playlistGridColumnLimit(maxWidth.value.toInt(), true)
            val columns =
              if (manualGrid &&
                requestedFolderColumns > 0
              ) {
                requestedFolderColumns.coerceIn(1, maximumColumns)
              } else {
                maximumColumns
              }
            LazyVerticalGrid(
              columns = GridCells.Fixed(columns),
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              items(
                count = sortedFolders.size,
                key = { sortedFolders[it].bucketId },
                contentType = { "folder" },
              ) { index ->
                val videoFolder = sortedFolders[index]
                FolderCard(
                  folder = videoFolder,
                  isGridMode = true,
                  onClick = { selectedFolder = videoFolder },
                  onThumbClick = { selectedFolder = videoFolder },
                )
              }
            }
          }
        } else {
          LazyColumn(modifier = Modifier.padding(padding)) {
            items(
              items = sortedFolders,
              key = { it.bucketId },
              contentType = { "folder" },
            ) { videoFolder ->
              FolderCard(
                folder = videoFolder,
                onClick = { selectedFolder = videoFolder },
                onThumbClick = { selectedFolder = videoFolder },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
              )
            }
          }
        }
      } else if (sortedVideos.isEmpty()) {
        EmptyState(
          icon = Icons.RoundedFilled.Folder,
          title =
            stringResource(
              if (isAudio) R.string.playlist_add_songs_empty_title else R.string.playlist_add_videos_empty_title,
            ),
          message =
            stringResource(
              if (isAudio) R.string.playlist_add_songs_empty_message else R.string.playlist_add_videos_empty_message,
            ),
          modifier = Modifier.padding(padding),
        )
      } else if (videoLayoutMode == MediaLayoutMode.GRID) {
        BoxWithConstraints(
          modifier =
            Modifier.fillMaxSize().padding(padding).onSizeChanged {
              contentWidthDp =
                with(density) {
                  it.width
                    .toDp()
                    .value
                    .toInt()
                }
            },
        ) {
          val maximumColumns = playlistGridColumnLimit(maxWidth.value.toInt())
          val columns =
            if (manualGrid &&
              requestedVideoColumns > 0
            ) {
              requestedVideoColumns.coerceIn(1, maximumColumns)
            } else {
              maximumColumns
            }
          LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = videoGridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
            verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
          ) {
            items(count = sortedVideos.size, key = { sortedVideos[it].id }, contentType = { "video" }) { index ->
              val video = sortedVideos[index]
              val neighbors =
                mediaSelectionNeighbors(index, sortedVideos.size, columns) { n ->
                  selectionManager?.isSelected(sortedVideos[n]) ==
                    true
                }
              VideoCard(
                video = video,
                isGridMode = true,
                gridColumns = columns,
                showSubtitleIndicator = showSubtitleIndicator,
                isSelected = selectionManager?.isSelected(video) == true,
                selectionNeighbors = neighbors,
                onClick = { selectionManager?.toggle(video) },
                onThumbClick = { selectionManager?.toggle(video) },
                onLongClick = { selectionManager?.handleLongClick(video) },
                uiConfig = videoCardUiConfig,
              )
            }
          }
        }
      } else {
        LazyColumn(
          state = videoListState,
          modifier = Modifier.padding(padding),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap),
        ) {
          items(
            count = sortedVideos.size,
            key = { sortedVideos[it].id },
            contentType = { "video" },
          ) { index ->
            val video = sortedVideos[index]
            val neighbors =
              mediaSelectionNeighbors(index, sortedVideos.size, 1) { n ->
                selectionManager?.isSelected(sortedVideos[n]) ==
                  true
              }
            VideoCard(
              video = video,
              isSelected = selectionManager?.isSelected(video) == true,
              selectionNeighbors = neighbors,
              onClick = { selectionManager?.toggle(video) },
              onThumbClick = { selectionManager?.toggle(video) },
              onLongClick = { selectionManager?.handleLongClick(video) },
              uiConfig = videoCardUiConfig,
              showSubtitleIndicator = showSubtitleIndicator,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

      if (folder == null) {
        FolderSortDialog(
          isOpen = sortDialogOpen,
          onDismiss = { sortDialogOpen = false },
          sortType = folderSortType,
          sortOrder = folderSortOrder,
          onSortTypeChange = { browserPreferences.folderSortType.set(it) },
          onSortOrderChange = { browserPreferences.folderSortOrder.set(it) },
          embeddedAlbumView = true,
          pickerMode = true,
          availableWidthDp = contentWidthDp,
        )
      } else {
        VideoSortDialog(
          isOpen = sortDialogOpen,
          onDismiss = { sortDialogOpen = false },
          sortType = videoSortType,
          sortOrder = videoSortOrder,
          onSortTypeChange = { browserPreferences.videoSortType.set(it) },
          onSortOrderChange = { browserPreferences.videoSortOrder.set(it) },
          enableViewModeOptions = false,
          pickerMode = true,
          availableWidthDp = contentWidthDp,
        )
      }
  }
}
