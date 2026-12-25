/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player.controls

import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.domain.thumbnail.EmbeddedArtworkResolver
import app.gyrolet.mpvrx.domain.thumbnail.getArtwork
import app.gyrolet.mpvrx.domain.thumbnail.isLocalArtworkSource
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AnimatedIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.DeclaredPlaybackMediaKind
import app.gyrolet.mpvrx.ui.player.EmbeddedMotionArtwork
import app.gyrolet.mpvrx.ui.player.InAppMusicSheetState
import app.gyrolet.mpvrx.ui.player.MotionArtworkImage
import app.gyrolet.mpvrx.ui.player.Panels
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerSheetDestination
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.player.RepeatMode
import app.gyrolet.mpvrx.ui.player.Sheets
import app.gyrolet.mpvrx.ui.player.controls.components.LyricStrip
import app.gyrolet.mpvrx.ui.player.controls.components.LyricsSourceLine
import app.gyrolet.mpvrx.ui.player.controls.components.LyricsView
import app.gyrolet.mpvrx.ui.player.declaredMediaKind
import app.gyrolet.mpvrx.ui.player.inAppMusicSheetDrag
import app.gyrolet.mpvrx.ui.player.playerSheetAnchor
import app.gyrolet.mpvrx.ui.player.rememberMotionArtworkDrawable
import app.gyrolet.mpvrx.ui.player.resolveUri
import app.gyrolet.mpvrx.ui.player.swipeDownToMiniPlayer
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import app.gyrolet.mpvrx.ui.utils.isMpvOptionOwnedByConfig
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import app.gyrolet.mpvrx.utils.media.HttpUtils
import app.gyrolet.mpvrx.utils.storage.FileTypeUtils
import com.a67med.frame.music.CoverArtArchiveRepository
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.ui.FrameAlbumScreen
import com.a67med.frame.ui.FrameArtistScreen
import com.a67med.frame.ui.FrameSegmentedTabsRow
import com.a67med.frame.ui.FrameTabRequests
import com.a67med.frame.ui.MusicQueueActions
import com.a67med.frame.ui.MusicQueueHeader
import com.a67med.frame.ui.MusicQueueHeaderHeight
import com.a67med.frame.ui.MusicQueueMessage
import com.a67med.frame.ui.MusicQueuePanel
import com.a67med.frame.ui.MusicQueueSheets
import com.a67med.frame.ui.label
import com.a67med.frame.ui.musicQueue
import com.a67med.frame.ui.rememberMusicQueueActions
import com.a67med.frame.ui.rememberMusicQueueList
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

internal data class AudioPresentationMetadata(
  val artwork: Bitmap?,
  val artist: String?,
  val motionArtwork: ByteArray? = null,
)

/**
 * One bounded native-metadata pipeline for the current song, swipe previews, and queue rows.
 *
 * Previously each consumer created its own MediaMetadataRetriever (and the current track created a
 * second retriever just for artist fallback), so entering Now Playing could parse the same file
 * several times and hold several native retrievers concurrently. The cache is byte-sized by
 * artwork memory, metadata-only/missing-art entries still consume a small fixed weight, and the
 * mutex intentionally serializes cache misses to cap native decoder/retriever pressure.
 */
private object AudioPresentationMetadataCache {
  private const val MAX_CACHE_KB = 16 * 1024
  private const val METADATA_ONLY_WEIGHT_KB = 64

  @Volatile private var loadMutex = Mutex()
  private var activeRevision = -1L

  fun invalidate(revision: Long) =
    synchronized(cache) {
      if (activeRevision != revision) {
        activeRevision = revision
        cache.evictAll()
        loadMutex = Mutex()
      }
    }

  private val cache =
    object : LruCache<String, AudioPresentationMetadata>(MAX_CACHE_KB) {
      override fun sizeOf(
        key: String,
        value: AudioPresentationMetadata,
      ): Int =
        maxOf(
          METADATA_ONLY_WEIGHT_KB,
          ((value.artwork?.byteCount ?: 0) + (value.motionArtwork?.size ?: 0)) / 1024,
        )
    }

  private fun cacheKey(
    pathOrUri: String,
    artworkUri: String?,
  ): String = "$pathOrUri\u0000${artworkUri.orEmpty()}"

  suspend fun resolve(
    context: android.content.Context,
    pathOrUri: String,
    artworkUri: String?,
    repository: app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository,
    generator: app.gyrolet.mpvrx.preferences.ThumbnailGenerator,
    revision: Long,
  ): AudioPresentationMetadata =
    withContext(Dispatchers.IO) {
      val key = "${cacheKey(pathOrUri, artworkUri)}|$generator|$revision"
      synchronized(cache) { cache.get(key) }?.let { return@withContext it }

      // An old native retriever may still be unwinding; Android artwork must not wait for it.
      if (
        isLocalArtworkSource(pathOrUri) &&
        generator != app.gyrolet.mpvrx.preferences.ThumbnailGenerator.Native &&
        generator != app.gyrolet.mpvrx.preferences.ThumbnailGenerator.MediaStore &&
        !pathOrUri.startsWith("content://", ignoreCase = true)
      ) {
        return@withContext AudioPresentationMetadata(
          artwork = repository.getArtwork(pathOrUri),
          artist = null,
        )
      }
      loadMutex.withLock {
        synchronized(cache) { cache.get(key) }?.let { return@withLock it }
        val cleanPath =
          when {
            pathOrUri.startsWith("file://") -> Uri.parse(pathOrUri).path ?: pathOrUri.removePrefix("file://")
            pathOrUri.startsWith("content://") -> {
              val uri = Uri.parse(pathOrUri)
              uri.resolveUri(context, allowFdFallback = false)
            }
            else -> pathOrUri
          }
        val nativeArtworkUri =
          artworkUri?.takeUnless {
            isLocalArtworkSource(pathOrUri) && Uri.parse(it).authority == android.provider.MediaStore.AUTHORITY
          }
        val explicitArtwork = EmbeddedArtworkResolver.decodeArtworkUri(context, nativeArtworkUri)
        val isNetworkStream =
          pathOrUri.startsWith("http://", ignoreCase = true) || pathOrUri.startsWith("https://", ignoreCase = true)
        val retriever = if (!isNetworkStream) MediaMetadataRetriever() else null
        val loaded =
          try {
            if (retriever != null) {
              if (cleanPath != null && java.io.File(cleanPath).canRead()) {
                retriever.setDataSource(cleanPath)
              } else if (pathOrUri.startsWith("content://")) {
                val uri = Uri.parse(pathOrUri)
                try {
                  context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                  }
                } catch (_: Exception) {
                  retriever.setDataSource(context, uri)
                }
              } else {
                retriever.setDataSource(context, Uri.parse(pathOrUri))
              }
            }

            // Priority: embedded artwork, folder cover.jpg, then animated folder cover.mp4.
            val pictureBytes = retriever?.embeddedPicture
            val embeddedArtwork =
              retriever?.let {
                EmbeddedArtworkResolver.decodeRetrieverArtwork(it, pictureBytes)
              }
                ?: if (isLocalArtworkSource(pathOrUri) &&
                  generator != app.gyrolet.mpvrx.preferences.ThumbnailGenerator.MediaStore
                ) {
                  repository.getArtwork(pathOrUri)
                } else {
                  null
                }
            val sidecarArtwork =
              if (embeddedArtwork == null) {
                EmbeddedArtworkResolver.decodeAudioSidecar(cleanPath ?: pathOrUri)
              } else {
                null
              }
            AudioPresentationMetadata(
              artwork = embeddedArtwork ?: sidecarArtwork ?: explicitArtwork,
              artist =
                retriever?.let {
                  it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?: it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?: it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR)
                    ?: it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                },
              motionArtwork = EmbeddedMotionArtwork.animatedBytes(pictureBytes),
            )
          } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
          } catch (error: Exception) {
            app.gyrolet.mpvrx.utils.logging.Log.w("AudioPresentation", "Could not read audio metadata", error)
            val fallbackArtwork =
              (if (isLocalArtworkSource(pathOrUri) &&
                generator != app.gyrolet.mpvrx.preferences.ThumbnailGenerator.MediaStore
              ) {
                repository.getArtwork(pathOrUri)
              } else {
                null
              }) ?: explicitArtwork ?: if (cleanPath != null && !isNetworkStream) {
                EmbeddedArtworkResolver.decodeSidecar(cleanPath)
              } else {
                null
              }
            AudioPresentationMetadata(
              artwork = fallbackArtwork,
              artist = null,
            )
          } finally {
            runCatching { retriever?.release() }
          }

        synchronized(cache) { if (activeRevision == revision) cache.put(key, loaded) }
        loaded
      }
    }
}

@Composable
internal fun rememberAudioPresentationMetadata(
  pathOrUri: String?,
  artworkUri: String? = null,
): AudioPresentationMetadata? {
  val context = LocalContext.current
  val repository = koinInject<app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository>()
  val revision by repository.cacheRevision.collectAsState()
  val generator by koinInject<BrowserPreferences>().thumbnailGenerator.collectAsState()
  AudioPresentationMetadataCache.invalidate(revision)
  var metadata by remember(pathOrUri, artworkUri, generator, revision) {
    mutableStateOf<AudioPresentationMetadata?>(null)
  }
  LaunchedEffect(pathOrUri, artworkUri, generator, revision) {
    metadata =
      if (pathOrUri.isNullOrBlank()) {
        null
      } else {
        AudioPresentationMetadataCache.resolve(context, pathOrUri, artworkUri, repository, generator, revision)
      }
  }
  return metadata
}

@Composable
internal fun rememberAudioAlbumArt(
  pathOrUri: String?,
  artworkUri: String? = null,
): Bitmap? = rememberAudioPresentationMetadata(pathOrUri, artworkUri)?.artwork

@Composable
private fun CoverArtCardImage(
  bitmap: Bitmap?,
  artworkUrl: String? = null,
  contentScale: ContentScale = ContentScale.Crop,
  motionArtwork: ByteArray? = null,
  isPlaying: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val client = org.koin.compose.koinInject<okhttp3.OkHttpClient>()
  var remoteBitmap by remember(artworkUrl) {
    mutableStateOf<Bitmap?>(
      artworkUrl?.let {
        app.gyrolet.mpvrx.presentation.components.RemoteImageLoader
          .getFromMemory(it)
      },
    )
  }

  LaunchedEffect(artworkUrl) {
    if (artworkUrl.isNullOrBlank() ||
      (!artworkUrl.startsWith("http://", ignoreCase = true) && !artworkUrl.startsWith("https://", ignoreCase = true))
    ) {
      remoteBitmap = null
      return@LaunchedEffect
    }
    if (remoteBitmap == null) {
      remoteBitmap =
        withContext(Dispatchers.IO) {
          app.gyrolet.mpvrx.presentation.components.RemoteImageLoader
            .load(context, client, artworkUrl)
            ?: app.gyrolet.mpvrx.domain.thumbnail.EmbeddedArtworkResolver
              .decodeArtworkUri(context, artworkUrl)
        }
    }
  }

  val finalBitmap = bitmap ?: remoteBitmap
  val imageBitmap = remember(finalBitmap) { finalBitmap?.asImageBitmap() }
  val animatedDrawable = rememberMotionArtworkDrawable(motionArtwork)

  Box(modifier.fillMaxSize()) {
    if (imageBitmap != null) {
      Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = contentScale,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (animatedDrawable == null) {
      // The same quiet stand-in as on the pages of the music library.
      Box(
        modifier = Modifier.fillMaxSize().background(FrameTheme.colors.surfaceElevated),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Audiotrack,
          contentDescription = null,
          tint = FrameTheme.colors.textTertiary,
          modifier = Modifier.fillMaxSize(0.3f),
        )
      }
    }
    // Motion layers sit above the still cover; until the first decoded frame, the
    // embedded/folder artwork underneath remains visible.
    if (animatedDrawable != null) {
      MotionArtworkImage(
        drawable = animatedDrawable,
        isPlaying = isPlaying,
        fit = contentScale == ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AudioPlayerControls(
  viewModel: PlayerViewModel,
  mediaTitle: String?,
  onBackPress: () -> Unit,
  onOpenSheet: (Sheets) -> Unit,
  onOpenPanel: (Panels) -> Unit,
  onSwitchToVideo: () -> Unit,
  modifier: Modifier = Modifier,
  inAppSheet: InAppMusicSheetState? = null,
) {
  // The queue can move on while the app is in the background; catch the lyrics up on return.
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  androidx.compose.runtime.DisposableEffect(lifecycleOwner, viewModel) {
    val observer =
      androidx.lifecycle.LifecycleEventObserver { _, event ->
        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) viewModel.syncLyricsWithPlayback()
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  val speedConfigOwned = isMpvOptionOwnedByConfig("speed")
  val audioFiltersConfigOwned = isMpvOptionOwnedByConfig("af")
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val duration by PlaybackSession.propInt["duration"].collectAsState()
  val preciseDuration by viewModel.preciseDuration.collectAsState()
  val playbackState by PlaybackSession.state.collectAsStateWithLifecycle()
  val queueState by PlaybackSession.queue.collectAsStateWithLifecycle()
  val currentItem = playbackState.currentItem ?: queueState.currentItem
  val filePosition = viewModel.precisePosition.collectAsStateWithLifecycle()
  val playlistItems by viewModel.playlistItems.collectAsState()
  val isAudioOnly by viewModel.isAudioOnly.collectAsState()
  val playerPresentation by viewModel.playerPresentation.collectAsState()
  val switchedToAudio = playerPresentation == true
  val filteredPlaylist =
    remember(playlistItems, isAudioOnly, switchedToAudio) {
      if (isAudioOnly || switchedToAudio) playlistItems else playlistItems.filter { it.isAudio }
    }

  var showInPlaceLyrics by rememberSaveable { mutableStateOf(false) }
  // On phones held sideways the queue takes the place of the cover, like the lyrics.
  var showInPlaceQueue by rememberSaveable { mutableStateOf(false) }
  var restoreInPlaceLyrics by rememberSaveable { mutableStateOf(false) }
  var tabletDualPaneTab by rememberSaveable { mutableIntStateOf(0) }
  var isLyricsFullscreen by remember { mutableStateOf(false) }
  var lastUserInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

  val resetInactivityTimer = {
    lastUserInteractionTime = System.currentTimeMillis()
    if (isLyricsFullscreen) {
      isLyricsFullscreen = false
    }
  }

  val currentPath by PlaybackSession.propString["path"].collectAsState()
  val currentStreamFilename by PlaybackSession.propString["stream-open-filename"].collectAsState()
  val mediaPath = currentPath?.takeIf { it.isNotBlank() } ?: currentStreamFilename
  val currentMediaSource =
    currentItem?.originalUri?.takeIf { it.isNotBlank() }
      ?: currentItem?.playableUri?.takeIf { it.isNotBlank() }
      ?: mediaPath

  val playbackSpeed by PlaybackSession.propFloat["speed"].collectAsState()

  val currentArtworkUri =
    currentItem?.artworkUri?.takeIf { it.isNotBlank() }
      ?: filteredPlaylist
        .firstOrNull {
          it.isPlaying || it.path == mediaPath || it.uri.toString() == mediaPath
        }?.tvgLogo
        ?.takeIf { it.isNotBlank() }

  val currentAudioPresentation =
    rememberAudioPresentationMetadata(
      pathOrUri =
        currentMediaSource?.takeIf {
          isLocalArtworkSource(it) ||
            app.gyrolet.mpvrx.domain.network.NetworkPlaybackUri
              .parse(it) != null
        } ?: mediaPath?.takeIf { it.isNotBlank() } ?: currentMediaSource,
      artworkUri = currentArtworkUri,
    )
  val embeddedAlbumArt = currentAudioPresentation?.artwork

  val isYouTubeSource = HttpUtils.isYouTubeUrl(currentItem?.originalUri)
  val itemTitle =
    currentItem?.title?.takeIf {
      it.isNotBlank() && (!isYouTubeSource || !HttpUtils.isLikelyJunkTitle(it))
    }
  val controlsTitle =
    mediaTitle?.takeIf {
      it.isNotBlank() && (!isYouTubeSource || !HttpUtils.isLikelyJunkTitle(it))
    }
  var lastValidTitle by remember(currentItem?.stableId) {
    mutableStateOf(
      itemTitle?.stripAudioExtension()
        ?: controlsTitle?.stripAudioExtension()
        ?: "Untitled",
    )
  }
  LaunchedEffect(currentItem?.stableId, itemTitle, controlsTitle) {
    val updatedTitle = itemTitle ?: controlsTitle
    if (!updatedTitle.isNullOrBlank()) {
      lastValidTitle = updatedTitle.stripAudioExtension()
    }
  }

  val context = LocalContext.current
  val rawArtist by PlaybackSession.propString["metadata/by-key/Artist"].collectAsState()
  val rawArtistAlt by PlaybackSession.propString["metadata/artist"].collectAsState()
  val rawAlbumArtist by PlaybackSession.propString["metadata/by-key/album_artist"].collectAsState()
  val rawPerformer by PlaybackSession.propString["metadata/by-key/PERFORMER"].collectAsState()
  val rawAlbum by PlaybackSession.propString["metadata/by-key/Album"].collectAsState()
  val rawAlbumAlt by PlaybackSession.propString["metadata/album"].collectAsState()
  val retrievedArtist = currentAudioPresentation?.artist

  val displayArtist =
    remember(
      currentItem?.artist,
      rawArtist,
      rawArtistAlt,
      rawAlbumArtist,
      rawPerformer,
      retrievedArtist,
    ) {
      sequenceOf(
        currentItem?.artist,
        rawArtist,
        rawArtistAlt,
        rawAlbumArtist,
        rawPerformer,
        retrievedArtist,
      ).filterNotNull()
        .firstOrNull { it.isNotBlank() } ?: UNKNOWN_ARTIST
    }
  val displayAlbum =
    remember(rawAlbum, rawAlbumAlt) {
      sequenceOf(rawAlbum, rawAlbumAlt).filterNotNull().firstOrNull { it.isNotBlank() }
    }

  val audioPreferences = koinInject<AudioPreferences>()
  val coverArtArchive = koinInject<CoverArtArchiveRepository>()
  val coverArtArchiveEnabled by audioPreferences.musicCoverArtArchive.collectAsState()
  val coverArtFallback by produceState<Bitmap?>(
    initialValue = null,
    key1 = embeddedAlbumArt,
    key2 = lastValidTitle,
    key3 = displayArtist,
  ) {
    if (embeddedAlbumArt != null || !coverArtArchiveEnabled) {
      value = null
      return@produceState
    }
    value =
      coverArtArchive.getOrFetchArtwork(
        title = lastValidTitle,
        artist = displayArtist.takeUnless { it == UNKNOWN_ARTIST },
        album = displayAlbum,
        durationMs = (currentItem?.durationSeconds ?: 0).coerceAtLeast(0) * 1000L,
      )
  }
  val albumArtBitmap = embeddedAlbumArt ?: coverArtFallback
  val colorScheme = MaterialTheme.colorScheme
  val isPlaying = paused == false
  val currentDurSec =
    if (preciseDuration > 0f) {
      preciseDuration
    } else if ((duration ?: 0) > 0) {
      duration!!.toFloat()
    } else {
      currentItem?.durationSeconds?.takeIf { it > 0 }?.toFloat() ?: 0f
    }

  val repeatMode by viewModel.repeatMode.collectAsState()
  val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
  val playlistModeEnabled = viewModel.hasPlaylistSupport()
  val sheetShown by viewModel.sheetShown.collectAsState()

  val abLoop by viewModel.abLoopState.collectAsState()
  val abLoopA = abLoop.a
  val abLoopB = abLoop.b

  val playerPreferences = koinInject<PlayerPreferences>()
  val actionHaptics =
    app.gyrolet.mpvrx.ui.utils
      .rememberAppHaptics()
  val playlistRepository = koinInject<PlaylistRepository>()
  val coroutineScope = rememberCoroutineScope()
  val isAudioFile =
    when (currentItem?.declaredMediaKind()) {
      DeclaredPlaybackMediaKind.AUDIO -> true
      DeclaredPlaybackMediaKind.VIDEO -> false
      else -> isAudioOnly || !switchedToAudio
    }
  // Saved under the address of the song itself. The one mpv reports may only last as long as this playback.
  val isCurrentTrackFavorite by remember(currentMediaSource, isAudioFile) {
    playlistRepository.observeIsFavorite(currentMediaSource.orEmpty(), isAudio = isAudioFile)
  }.collectAsState(initial = false)

  val invertDuration by playerPreferences.invertDuration.collectAsState()

  // The pages of its album and artist, when the song is from the library.
  val tabRequests = koinInject<FrameTabRequests>()
  val musicLibrary by koinInject<MusicLibraryStore>().library.collectAsState()
  val (albumPage, artistPage) =
    remember(musicLibrary, currentMediaSource) {
      val song = currentMediaSource?.let { musicLibrary?.songAt(it) }
      val album = song?.let { musicLibrary?.albumOf(it) }?.let { FrameAlbumScreen(it.id) }
      val artist = song?.let { musicLibrary?.artistOf(it) }?.takeIf { it.id.isNotEmpty() }?.let { FrameArtistScreen(it.id) }
      album to artist
    }

  fun openPage(page: Screen) {
    if (viewModel.minimizeToMiniPlayer()) tabRequests.openPage(page)
  }

  LaunchedEffect(currentItem?.stableId) {
    viewModel.refreshPlaylistItems(forceMetadata = true)
  }

  val configuration = LocalConfiguration.current
  val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
  // Orientation-independent, as sw600dp and every other tablet check in the app are: screenWidthDp
  // is the width of the current rotation, so it makes any phone held sideways a tablet.
  val dualPaneForTablet by audioPreferences.dualPaneForTablet.collectAsState()
  val useDualPane = configuration.smallestScreenWidthDp >= 600 && dualPaneForTablet
  val dualPaneLandscape = !isPortrait && useDualPane
  val dualPanePortrait = isPortrait && useDualPane

  // The queue lies below the player in portrait, beside it on tablets and over the cover in landscape.
  val queueActions = rememberMusicQueueActions()
  val portraitQueueListState = rememberLazyListState()
  val portraitQueue = rememberMusicQueueList(portraitQueueListState)
  val isPortraitAtPlayerTop by remember {
    derivedStateOf {
      portraitQueueListState.firstVisibleItemIndex == 0 && portraitQueueListState.firstVisibleItemScrollOffset == 0
    }
  }
  val isPhoneLandscape = !isPortrait && !useDualPane
  val isSheetOpen = sheetShown != Sheets.None || queueActions.collection != null
  val motion = frameMotion()
  val reducedMotion = motion.reduced
  val queueHeaderPx = with(LocalDensity.current) { MusicQueueHeaderHeight.roundToPx() }
  val openPortraitQueue: () -> Unit = {
    showInPlaceLyrics = false
    coroutineScope.launch { portraitQueue.showCurrent(PORTRAIT_ITEMS_BEFORE_QUEUE, queueHeaderPx, animate = !reducedMotion) }
  }
  val closePortraitQueue: () -> Unit = {
    queueActions.stopSelecting()
    coroutineScope.launch {
      if (reducedMotion) portraitQueueListState.scrollToItem(0) else portraitQueueListState.animateScrollToItem(0)
    }
  }
  val playQueued: (PlaybackItem) -> Unit = { item ->
    val queue = PlaybackSession.queue.value
    val index = queue.items.indexOfFirst { it.queueEntryId == item.queueEntryId }
    when {
      index < 0 -> Unit
      index == queue.currentIndex -> viewModel.pauseUnpause()
      else -> viewModel.playPlaylistItem(index)
    }
  }

  // The player stays composed for a moment after its sheet is closed. Back must not reach it then.
  val isShown = inAppSheet?.isOpen ?: true
  BackHandler(enabled = isShown && isPortrait && !useDualPane && !showInPlaceLyrics && !isPortraitAtPlayerTop, onBack = closePortraitQueue)
  BackHandler(enabled = isShown && isPhoneLandscape && showInPlaceQueue) {
    queueActions.stopSelecting()
    showInPlaceQueue = false
  }
  BackHandler(enabled = isShown && (isLyricsFullscreen || showInPlaceLyrics)) {
    if (isLyricsFullscreen) resetInactivityTimer() else showInPlaceLyrics = false
  }
  BackHandler(enabled = isShown && queueActions.selected != null, onBack = queueActions::stopSelecting)

  LaunchedEffect(useDualPane) {
    if (useDualPane) {
      if (showInPlaceLyrics || restoreInPlaceLyrics) {
        tabletDualPaneTab = 1
        restoreInPlaceLyrics = true
        showInPlaceLyrics = false
      }
    } else {
      if (restoreInPlaceLyrics || tabletDualPaneTab == 1) {
        showInPlaceLyrics = true
        restoreInPlaceLyrics = false
      }
    }
  }

  // Lyrics that are left alone fill the screen. Without any, or while a sheet is open, the controls stay.
  val hasLyrics by remember(viewModel) {
    viewModel.lyricsUiState.map { it.lyrics?.isValid() == true }.distinctUntilChanged()
  }.collectAsState(false)
  var isTouched by remember { mutableStateOf(false) }
  val lyricsMayFill =
    showInPlaceLyrics && isPortrait && !useDualPane && isPlaying && hasLyrics && !isSheetOpen &&
      (!isTouched || isLyricsFullscreen)
  val fillsAfterMs =
    LocalAccessibilityManager.current
      ?.calculateRecommendedTimeoutMillis(LYRICS_FILL_AFTER_MS, containsIcons = true, containsControls = true)
      ?: LYRICS_FILL_AFTER_MS
  LaunchedEffect(lyricsMayFill, fillsAfterMs, lastUserInteractionTime) {
    isLyricsFullscreen = false
    if (lyricsMayFill) {
      delay(fillsAfterMs)
      isLyricsFullscreen = true
    }
  }
  // The lyrics take the place of the cover, so the page has to be back at the player for them.
  LaunchedEffect(showInPlaceLyrics) {
    if (showInPlaceLyrics && !isPortraitAtPlayerTop) closePortraitQueue()
  }

  val framePrefs = koinInject<com.a67med.frame.core.FramePreferences>()
  val dynamicAlbumColorsEnabled by framePrefs.musicDynamicAlbumColors.collectAsState()
  val frameColors = com.a67med.frame.theme.FrameTheme.colors

  val albumTintColor by produceState<Color>(
    initialValue = frameColors.background,
    key1 = albumArtBitmap,
    key2 = dynamicAlbumColorsEnabled,
  ) {
    if (!dynamicAlbumColorsEnabled || albumArtBitmap == null) {
      value = frameColors.background
      return@produceState
    }
    value =
      withContext(Dispatchers.Default) {
        runCatching {
          val palette = Palette.from(albumArtBitmap).maximumColorCount(12).generate()
          val raw =
            palette.getDarkVibrantColor(
              palette.getDarkMutedColor(
                palette.getMutedColor(palette.getDominantColor(0)),
              ),
            )
          if (raw == 0) {
            frameColors.background
          } else {
            // Restrained, very dark album-derived surface ensuring high foreground readability.
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(raw, hsl)
            hsl[1] = hsl[1].coerceAtMost(0.45f)
            hsl[2] = hsl[2].coerceIn(0.08f, 0.16f)
            Color(ColorUtils.HSLToColor(hsl))
          }
        }.getOrDefault(frameColors.background)
      }
  }

  val animatedAmbientTop: Color by animateColorAsState(
    targetValue = if (dynamicAlbumColorsEnabled) albumTintColor else frameColors.background,
    animationSpec = tween(durationMillis = if (AppMotion.playerReducedMotion()) 0 else 650),
    label = "album_bg_top_color",
  )

  val animatedAmbientBottom: Color by animateColorAsState(
    targetValue = frameColors.background,
    animationSpec = tween(durationMillis = if (AppMotion.playerReducedMotion()) 0 else 650),
    label = "album_bg_bottom_color",
  )
  val ambientModeEnabled = dynamicAlbumColorsEnabled
  // Visibility-independent insets keep the layout still while bars re-dispatch on resume.
  val stableInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
  val surface = colorScheme.surface
  val artworkRevision by koinInject<app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository>()
    .cacheRevision
    .collectAsState()
  var activeCoverOverride by remember(artworkRevision) { mutableStateOf<Bitmap?>(null) }
  // A swipe changes the track on release and its card then slides home. Until the new track's
  // own art arrives, that card keeps showing the cover it was dragged in with.
  val swipeHandoff = remember { ArtworkSwipeHandoff() }
  LaunchedEffect(queueState.currentItem?.queueEntryId, albumArtBitmap) {
    if (swipeHandoff.inFlight && (albumArtBitmap == null || albumArtBitmap === swipeHandoff.outgoingArtwork)) {
      return@LaunchedEffect
    }
    activeCoverOverride = null
  }
  val animatableOffsetX = remember { Animatable(0f) }
  val haptic = rememberAppHaptics()
  LaunchedEffect(queueState.currentItem?.queueEntryId, isPortrait) {
    if (!swipeHandoff.inFlight) animatableOffsetX.snapTo(0f)
  }
  val nextItem = remember(queueState) { PlaybackQueueReducer.peekNext(queueState) }
  val prevItem = remember(queueState) { PlaybackQueueReducer.peekPrevious(queueState) }
  // Read by the swipe gesture, which must not restart (and drop a drag in progress) whenever the
  // queue is republished, as it is several times while a new track's metadata and artwork load.
  val latestNextItem by rememberUpdatedState(nextItem)
  val latestPrevItem by rememberUpdatedState(prevItem)
  val latestAlbumArt by rememberUpdatedState(albumArtBitmap)
  val nextCoverBitmap = rememberAudioAlbumArt(nextItem?.originalUri, nextItem?.artworkUri)
  val prevCoverBitmap = rememberAudioAlbumArt(prevItem?.originalUri, prevItem?.artworkUri)
  val swipeNextCoverBitmap by rememberUpdatedState(nextCoverBitmap ?: albumArtBitmap)
  val swipePrevCoverBitmap by rememberUpdatedState(prevCoverBitmap ?: albumArtBitmap)
  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .then(
        if (inAppSheet == null) {
          Modifier.playerSheetAnchor(
            destination = PlayerSheetDestination.FULL,
            mediaId = currentItem?.stableId,
            backgroundColor = surface,
          )
        } else {
          Modifier
        },
      ).then(modifier)
      .background(surface)
      .drawWithCache {
        if (ambientModeEnabled &&
          (animatedAmbientTop != Color.Transparent || animatedAmbientBottom != Color.Transparent)
        ) {
          val topColor = animatedAmbientTop
          val bottomColor = animatedAmbientBottom
          val radialGradient =
            Brush.radialGradient(
              colors = listOf(topColor, bottomColor, Color.Transparent),
              center = Offset(size.width * 0.5f, size.height * 0.25f),
              radius = size.width * 1.3f,
            )
          val linearGradient =
            Brush.verticalGradient(
              colors =
                listOf(
                  topColor.copy(alpha = topColor.alpha * 0.65f),
                  bottomColor.copy(alpha = bottomColor.alpha * 0.35f),
                  Color.Transparent,
                ),
              startY = 0f,
              endY = size.height * 0.80f,
            )
          onDrawBehind {
            drawRect(radialGradient)
            drawRect(linearGradient)
          }
        } else {
          onDrawBehind {}
        }
      },
  ) {
    val allowSheetCollapse =
      !isSheetOpen &&
        !showInPlaceLyrics &&
        !isLyricsFullscreen &&
        when {
          useDualPane -> true
          isPortrait -> isPortraitAtPlayerTop
          else -> !showInPlaceQueue
        }
    BoxWithConstraints(
      modifier =
        Modifier
          .then(
            if (inAppSheet != null) {
              // The live sheet moves with the finger, so it tracks the drag itself in window space.
              // Disabled while scrolled into the integrated Queue or dragging a queue row so
              // downward swipes scroll back up to the player instead of collapsing the sheet.
              Modifier.inAppMusicSheetDrag(
                state = inAppSheet,
                collapsing = true,
                enabled = allowSheetCollapse,
              )
            } else {
              Modifier.swipeDownToMiniPlayer(
                mediaId = currentItem?.stableId,
                enabled = allowSheetCollapse,
                onMinimize = viewModel::minimizeToMiniPlayer,
              )
            },
          ).fillMaxSize()
          .windowInsetsPadding(
            when {
              useDualPane -> stableInsets
              // The queue passes behind the navigation bar, so the page itself keeps clear of it.
              isPortrait -> stableInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
              else -> WindowInsets(0, 0, 0, 0)
            },
          ).padding(
            horizontal =
              when {
                // On phones the page reaches the edges and its items bring their own margins.
                !useDualPane -> 0.dp
                dualPaneLandscape -> 24.dp
                else -> 16.dp
              },
          ).padding(
            top = if (isPortrait || useDualPane) 6.dp else 0.dp,
            bottom = if (useDualPane) 12.dp else 0.dp,
          ),
    ) {
      val availableHeight =
        maxHeight -
          with(LocalDensity.current) {
            (stableInsets.getTop(this) + stableInsets.getBottom(this)).toDp()
          }
      val isCompactLandscape = !isPortrait && availableHeight < 480.dp
      val isShortLandscape = !isPortrait && availableHeight < 320.dp
      val audioHeaderSize =
        if (isShortLandscape) {
          28.dp
        } else if (isCompactLandscape) {
          36.dp
        } else {
          48.dp
        }
      val headerBar = @Composable {
        var overflowOpen by remember { mutableStateOf(false) }
        val currentSpeed = playbackSpeed ?: 1f
        val speedText =
          if (abs(currentSpeed - currentSpeed.roundToInt()) < 0.01f) {
            "${currentSpeed.roundToInt()}x"
          } else {
            String.format(Locale.US, "%.2fx", currentSpeed).replace("0x", "x")
          }
        Box(modifier = Modifier.fillMaxWidth()) {
          ReactiveIconButton(
            onClick = {
              if (isLyricsFullscreen) {
                isLyricsFullscreen = false
              } else if (showInPlaceLyrics) {
                showInPlaceLyrics = false
              } else {
                onBackPress()
              }
            },
            modifier = Modifier.align(Alignment.CenterStart).size(audioHeaderSize),
          ) {
            Icon(
              imageVector =
                if (showInPlaceLyrics || isLyricsFullscreen) {
                  Icons.RoundedFilled.ArrowBack
                } else {
                  Icons.RoundedFilled.ExpandMore
                },
              contentDescription =
                stringResource(
                  if (showInPlaceLyrics || isLyricsFullscreen) R.string.back else R.string.ui_close,
                ),
              tint = frameColors.iconPrimary,
              modifier = Modifier.size(24.dp),
            )
          }

          Column(
            modifier =
              Modifier
                .align(Alignment.Center)
                .padding(horizontal = audioHeaderSize + 8.dp)
                .opensPage(albumPage, "Go to album", ::openPage)
                .heightIn(min = minOf(audioHeaderSize, 48.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              text = displayAlbum?.takeIf(String::isNotBlank) ?: stringResource(R.string.ui_now_playing),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = frameColors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            ReactiveIconButton(
              onClick = { overflowOpen = true },
              modifier = Modifier.size(audioHeaderSize),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.MoreVert,
                contentDescription = stringResource(R.string.player_sheets_more_title),
                tint = frameColors.iconPrimary,
                modifier = Modifier.size(22.dp),
              )
            }
            com.a67med.frame.theme.FrameDropdownMenu(
              expanded = overflowOpen,
              onDismissRequest = { overflowOpen = false },
            ) {
              com.a67med.frame.theme.FrameDropdownMenuItem(
                text = stringResource(R.string.ui_add_to_playlist),
                icon = Icons.RoundedFilled.PlaylistAdd,
                onClick = {
                  overflowOpen = false
                  currentItem?.let { queueActions.collection = MusicQueueActions.Collection(listOf(it), isWholeQueue = false) }
                },
              )
              if (albumPage != null) {
                com.a67med.frame.theme.FrameDropdownMenuItem(
                  text = "Go to album",
                  icon = Icons.RoundedFilled.Album,
                  onClick = {
                    overflowOpen = false
                    openPage(albumPage)
                  },
                )
              }
              if (artistPage != null) {
                com.a67med.frame.theme.FrameDropdownMenuItem(
                  text = "Go to artist",
                  icon = Icons.RoundedFilled.Artist,
                  onClick = {
                    overflowOpen = false
                    openPage(artistPage)
                  },
                )
              }
              com.a67med.frame.theme.FrameDropdownMenuItem(
                text = "Playback speed ($speedText)",
                icon = Icons.RoundedFilled.Speed,
                enabled = !speedConfigOwned,
                onClick = {
                  overflowOpen = false
                  onOpenSheet(Sheets.PlaybackSpeed)
                },
              )
              com.a67med.frame.theme.FrameDropdownMenuItem(
                text = stringResource(R.string.timer_title),
                icon = Icons.RoundedFilled.Timer,
                onClick = {
                  overflowOpen = false
                  onOpenSheet(Sheets.SleepTimer)
                },
              )
              com.a67med.frame.theme.FrameDropdownMenuItem(
                text = stringResource(R.string.btn_label_ab_loop),
                icon = Icons.RoundedFilled.Repeat,
                onClick = {
                  overflowOpen = false
                  viewModel.toggleABLoopExpanded()
                },
              )
              com.a67med.frame.theme.FrameDropdownMenuItem(
                text = stringResource(if (isAudioOnly) R.string.audio_information_title else R.string.ui_media_info),
                icon = Icons.RoundedFilled.Info,
                onClick = {
                  overflowOpen = false
                  onOpenSheet(if (isAudioOnly) Sheets.AudioProperties else Sheets.MediaInfo)
                },
              )
              if (!isAudioOnly) {
                com.a67med.frame.theme.FrameDropdownMenuItem(
                  text = stringResource(R.string.player_switch_to_video),
                  icon = Icons.RoundedFilled.Movie,
                  onClick = {
                    overflowOpen = false
                    onSwitchToVideo()
                  },
                )
              }
            }
          }
        }
      }

      @OptIn(ExperimentalFoundationApi::class)
      val coverView = @Composable { artworkModifier: Modifier ->
        BoxWithConstraints(
          modifier = artworkModifier.clipToBounds(),
          contentAlignment = Alignment.Center,
        ) {
          val containerWidthPx = constraints.maxWidth.toFloat()
          val currentOffset = animatableOffsetX.value

          val coverShape =
            if (isPortrait || useDualPane) {
              RoundedCornerShape(16.dp)
            } else {
              RoundedCornerShape(14.dp)
            }
          val coverSize =
            if (isPortrait || useDualPane) {
              Modifier.aspectRatio(1f, matchHeightConstraintsFirst = dualPaneLandscape)
            } else {
              Modifier.fillMaxSize()
            }
          val density = LocalDensity.current
          val gap = with(density) { 24.dp.toPx() }
          val stride = containerWidthPx + gap
          val swipeAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> =
            if (AppMotion.playerReducedMotion()) {
              tween(durationMillis = 0)
            } else {
              spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = 0.85f,
              )
            }

          Box(
            modifier =
              Modifier
                .fillMaxHeight()
                .fillMaxWidth(
                  if (useDualPane) {
                    (if (dualPanePortrait) 0.92f else 0.88f)
                  } else if (isPortrait) {
                    0.88f
                  } else {
                    1f
                  },
                ).pointerInput(
                  viewModel,
                  stride,
                  isPortrait,
                  containerWidthPx,
                ) {
                  if (containerWidthPx <= 0f) return@pointerInput
                  detectHorizontalDragGestures(
                    onDragStart = {
                      coroutineScope.launch { animatableOffsetX.stop() }
                    },
                    onDragEnd = {
                      val threshold = containerWidthPx * 0.25f
                      val dragVal = animatableOffsetX.value
                      val direction =
                        when {
                          dragVal < -threshold && latestNextItem != null -> 1
                          dragVal > threshold && latestPrevItem != null -> -1
                          else -> 0
                        }
                      if (direction == 0) {
                        coroutineScope.launch {
                          animatableOffsetX.animateTo(targetValue = 0f, animationSpec = swipeAnimationSpec)
                        }
                      } else {
                        haptic.pickup()
                        val token = swipeHandoff.begin(latestAlbumArt)
                        activeCoverOverride = if (direction > 0) swipeNextCoverBitmap else swipePrevCoverBitmap
                        coroutineScope.launch {
                          try {
                            animatableOffsetX.snapTo(dragVal + direction * stride)
                            if (direction > 0) {
                              if (viewModel.hasPlaylistSupport()) {
                                viewModel.playNext()
                              } else {
                                runCatching { PlaybackSession.command("playlist-next") }
                              }
                            } else {
                              if (viewModel.hasPlaylistSupport()) {
                                viewModel.playPrevious()
                              } else {
                                runCatching { PlaybackSession.command("playlist-prev") }
                              }
                            }
                            animatableOffsetX.animateTo(targetValue = 0f, animationSpec = swipeAnimationSpec)
                          } finally {
                            if (swipeHandoff.end(token)) activeCoverOverride = null
                          }
                        }
                      }
                    },
                    onDragCancel = {
                      coroutineScope.launch {
                        animatableOffsetX.animateTo(0f, swipeAnimationSpec)
                      }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                      change.consume()
                      coroutineScope.launch {
                        // Without a song on that side the cover gives way, but only a little.
                        val hasTarget = if (animatableOffsetX.value + dragAmount < 0f) latestNextItem != null else latestPrevItem != null
                        animatableOffsetX.snapTo(animatableOffsetX.value + if (hasTarget) dragAmount else dragAmount * 0.25f)
                      }
                    },
                  )
                },
            contentAlignment = Alignment.Center,
          ) {
            // 1. Previous Cover Art Card (Visible when dragging right -> currentOffset > 0)
            if (currentOffset > 0f) {
              Surface(
                modifier =
                  Modifier
                    .then(coverSize)
                    .offset { IntOffset((-stride + currentOffset).roundToInt(), 0) }
                    .clip(coverShape),
                shape = coverShape,
                color = Color.Transparent,
              ) {
                CoverArtCardImage(
                  bitmap = prevCoverBitmap,
                  artworkUrl =
                    prevItem?.artworkUri?.takeIf {
                      it.isNotBlank() && !isLocalArtworkSource(prevItem.originalUri)
                    },
                  contentScale = ContentScale.Crop,
                )
              }
            }

            // 2. Next Cover Art Card (Visible when dragging left -> currentOffset < 0)
            if (currentOffset < 0f) {
              Surface(
                modifier =
                  Modifier
                    .then(coverSize)
                    .offset { IntOffset((stride + currentOffset).roundToInt(), 0) }
                    .clip(coverShape),
                shape = coverShape,
                color = Color.Transparent,
              ) {
                CoverArtCardImage(
                  bitmap = nextCoverBitmap,
                  artworkUrl =
                    nextItem?.artworkUri?.takeIf {
                      it.isNotBlank() && !isLocalArtworkSource(nextItem.originalUri)
                    },
                  contentScale = ContentScale.Crop,
                )
              }
            }

            // 3. Current Cover Art Card
            Surface(
              modifier =
                Modifier
                  .then(coverSize)
                  .offset { IntOffset(currentOffset.roundToInt(), 0) }
                  .clip(coverShape),
              shape = coverShape,
              color = Color.Transparent,
            ) {
              CoverArtCardImage(
                bitmap = activeCoverOverride ?: albumArtBitmap,
                artworkUrl = currentArtworkUri?.takeUnless { isLocalArtworkSource(currentMediaSource) },
                contentScale = ContentScale.Crop,
                motionArtwork = currentAudioPresentation?.motionArtwork?.takeIf { activeCoverOverride == null },
                isPlaying = isPlaying,
              )
            }
          }
        }
      }

      val lyricsPage = @Composable { pageModifier: Modifier ->
        LyricsView(viewModel, pageModifier, isLyricsFullscreen, onTap = resetInactivityTimer)
      }

      @OptIn(ExperimentalFoundationApi::class)
      val trackMetadataView = @Composable {
        val displayTitle =
          remember(lastValidTitle, displayArtist) {
            cleanSongTitle(lastValidTitle, displayArtist)
          }
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.Start,
            ) {
              Text(
                text = displayTitle,
                style =
                  (if (isCompactLandscape) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall)
                    .copy(
                      fontWeight = FontWeight.Bold,
                      fontSize = if (isShortLandscape) 18.sp else if (isCompactLandscape) 20.sp else 22.sp,
                      lineHeight = if (isShortLandscape) 22.sp else if (isCompactLandscape) 25.sp else 28.sp,
                    ),
                fontFamily = fontFamilyForText(displayTitle),
                color = frameColors.textPrimary,
                maxLines = 1,
                minLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = displayArtist,
                style =
                  (if (isCompactLandscape) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge)
                    .copy(fontWeight = FontWeight.Normal),
                fontFamily = fontFamilyForText(displayArtist),
                color = frameColors.textSecondary,
                maxLines = 1,
                minLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                  Modifier
                    .opensPage(artistPage, "Go to artist", ::openPage)
                    .basicMarquee(iterations = Int.MAX_VALUE),
              )
            }
            ReactiveIconButton(
              onClick = {
                val path = currentMediaSource ?: return@ReactiveIconButton
                val newFavState = !isCurrentTrackFavorite
                coroutineScope.launch {
                  playlistRepository.toggleFavorite(
                    filePath = path,
                    fileName = displayTitle,
                    isAudio = isAudioFile,
                  )
                  actionHaptics.selection(newFavState)
                }
              },
              modifier = Modifier.size(44.dp),
            ) {
              AnimatedIcon(
                imageVector = if (isCurrentTrackFavorite) Icons.Filled.Favorite else Icons.RoundedFilled.FavoriteBorder,
                contentDescription =
                  stringResource(
                    if (isCurrentTrackFavorite) R.string.generic_remove_from_favorites else R.string.notification_add_to_favorites,
                  ),
                tint = if (isCurrentTrackFavorite) frameColors.accent else frameColors.textSecondary,
                modifier = Modifier.size(22.dp),
                reduceMotion = AppMotion.playerReducedMotion(),
              )
            }
          }
          if (abLoop.isExpanded || abLoopA != null || abLoopB != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = CircleShape,
                color = if (abLoopA != null) frameColors.selectedCapsule else frameColors.surfacePanel,
                modifier = Modifier.height(30.dp).clip(CircleShape).clickable(onClick = { viewModel.setLoopA() }),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                  Text(
                    text = if (abLoopA != null) "A ${formatSec(abLoopA.toLong())}" else "Set A",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (abLoopA != null) frameColors.iconActive else frameColors.textSecondary,
                  )
                }
              }
              Surface(
                shape = CircleShape,
                color = if (abLoopB != null) frameColors.selectedCapsule else frameColors.surfacePanel,
                modifier = Modifier.height(30.dp).clip(CircleShape).clickable(onClick = { viewModel.setLoopB() }),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                  Text(
                    text = if (abLoopB != null) "B ${formatSec(abLoopB.toLong())}" else "Set B",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (abLoopB != null) frameColors.iconActive else frameColors.textSecondary,
                  )
                }
              }
              Surface(
                shape = CircleShape,
                color = frameColors.surfacePanel,
                modifier =
                  Modifier.size(30.dp).clip(CircleShape).clickable(onClick = {
                    viewModel.clearABLoop()
                    viewModel.toggleABLoopExpanded()
                  }),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Close,
                    contentDescription = "Clear A-B loop",
                    tint = frameColors.textSecondary,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }
        }
      }

      // The words being sung or, once the lyrics themselves are in view, who wrote them down.
      val lyricLine = @Composable {
        AnimatedContent(
          targetState = if (useDualPane) tabletDualPaneTab == 1 else showInPlaceLyrics,
          transitionSpec = { motion.swap() },
          label = "lyricLine",
        ) { lyricsInView ->
          if (lyricsInView) {
            LyricsSourceLine(
              viewModel,
              onClick = {
                onOpenSheet(Sheets.LyricsProvider)
                resetInactivityTimer()
              },
            )
          } else {
            LyricStrip(
              viewModel,
              onClick = {
                if (useDualPane) {
                  tabletDualPaneTab = 1
                } else {
                  showInPlaceLyrics = true
                  showInPlaceQueue = false
                }
                resetInactivityTimer()
              },
            )
          }
        }
      }

      val seekbarView = @Composable {
        val position by PlaybackSession.propInt["time-pos"].collectAsStateWithLifecycle()
        val precisePosition by viewModel.precisePosition.collectAsStateWithLifecycle()
        val currentPosSec = if (precisePosition > 0f) precisePosition else position?.toFloat() ?: 0f

        androidx.compose.runtime.key(currentItem?.stableId) {
          app.gyrolet.mpvrx.ui.player.controls.components.FrameMusicProgressBar(
            positionSeconds = currentPosSec,
            durationSeconds = currentDurSec.coerceAtLeast(1f),
            isPlaying = isPlaying,
            invertDuration = invertDuration,
            onToggleInvertDuration = { playerPreferences.invertDuration.set(!invertDuration) },
            onScrub = { value -> viewModel.scrubTo(value) },
            onSeekFinished = viewModel::seekAudioTo,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      val playbackControlsRow = @Composable {
        val prevEnabled = playlistModeEnabled && prevItem != null
        val nextEnabled = playlistModeEnabled && nextItem != null
        val playSize = if (isShortLandscape) 48.dp else if (isCompactLandscape) 54.dp else 64.dp
        val skipSize = if (isCompactLandscape) 40.dp else 48.dp
        val auxSize = if (isCompactLandscape) 36.dp else 44.dp

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Shuffle
          ReactiveIconButton(
            onClick = {
              viewModel.toggleShuffle()
              actionHaptics.selection(!shuffleEnabled)
            },
            enabled = playlistModeEnabled,
            modifier = Modifier.size(auxSize),
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Icon(
                imageVector = Icons.RoundedFilled.Shuffle,
                contentDescription = stringResource(R.string.btn_label_shuffle),
                tint =
                  when {
                    !playlistModeEnabled -> frameColors.textTertiary
                    shuffleEnabled -> frameColors.accent
                    else -> frameColors.textSecondary
                  },
                modifier = Modifier.size(20.dp),
              )
              if (shuffleEnabled) {
                Box(Modifier.size(4.dp).clip(CircleShape).background(frameColors.accent))
              }
            }
          }

          // Previous
          ReactiveIconButton(
            onClick = {
              viewModel.playPrevious()
              actionHaptics.confirm()
            },
            enabled = prevEnabled,
            modifier = Modifier.size(skipSize),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.SkipPrevious,
              contentDescription = stringResource(R.string.pref_gesture_media_previous),
              tint = frameColors.iconPrimary.copy(alpha = if (prevEnabled) 1f else 0.32f),
              modifier = Modifier.size(28.dp),
            )
          }

          // Prominent Primary Play / Pause Button
          val playInteraction = remember { MutableInteractionSource() }
          Surface(
            modifier =
              Modifier
                .size(playSize)
                .appPressFeedback(playInteraction, pressedScale = 0.92f)
                .clip(CircleShape)
                .clickable(
                  interactionSource = playInteraction,
                  indication = null,
                  onClick = {
                    viewModel.pauseUnpause()
                    actionHaptics.confirm()
                  },
                ),
            shape = CircleShape,
            color = frameColors.accent,
            contentColor = frameColors.onAccent,
          ) {
            Box(contentAlignment = Alignment.Center) {
              AnimatedIcon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.Play,
                contentDescription = stringResource(if (isPlaying) R.string.ui_pause else R.string.ui_play),
                tint = frameColors.onAccent,
                modifier = Modifier.size(28.dp),
                reduceMotion = AppMotion.playerReducedMotion(),
              )
            }
          }

          // Next
          ReactiveIconButton(
            onClick = {
              viewModel.playNext()
              actionHaptics.confirm()
            },
            enabled = nextEnabled,
            modifier = Modifier.size(skipSize),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.SkipNext,
              contentDescription = stringResource(R.string.pref_gesture_media_next),
              tint = frameColors.iconPrimary.copy(alpha = if (nextEnabled) 1f else 0.32f),
              modifier = Modifier.size(28.dp),
            )
          }

          // Repeat
          ReactiveIconButton(
            onClick = {
              viewModel.cycleRepeatMode()
              actionHaptics.confirm()
            },
            modifier = Modifier.size(auxSize),
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Icon(
                imageVector = if (repeatMode == RepeatMode.ONE) Icons.RoundedFilled.RepeatOne else Icons.RoundedFilled.Repeat,
                contentDescription = stringResource(R.string.btn_label_repeat_mode),
                tint = if (repeatMode != RepeatMode.OFF) frameColors.accent else frameColors.textSecondary,
                modifier = Modifier.size(20.dp),
              )
              if (repeatMode != RepeatMode.OFF) {
                Box(Modifier.size(4.dp).clip(CircleShape).background(frameColors.accent))
              }
            }
          }
        }
      }

      val bottomActionRow = @Composable {
        val equalizerEnabled by audioPreferences.equalizerEnabled.collectAsState()
        val showPlaylistButton = !useDualPane
        val isPortraitIntegratedQueue = isPortrait && !useDualPane
        val isQueueActive = if (isPortraitIntegratedQueue) !isPortraitAtPlayerTop && !showInPlaceLyrics else showInPlaceQueue
        val isLyricsActive = if (useDualPane) tabletDualPaneTab == 1 else showInPlaceLyrics

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          com.a67med.frame.theme.FrameIconButton(
            onClick = {
              if (useDualPane) {
                tabletDualPaneTab = if (tabletDualPaneTab == 1) 0 else 1
              } else {
                showInPlaceLyrics = !showInPlaceLyrics
                showInPlaceQueue = false
              }
              resetInactivityTimer()
              actionHaptics.selection(!isLyricsActive)
            },
            icon = Icons.RoundedFilled.Lyrics,
            contentDescription = stringResource(R.string.player_lyrics_title),
            selected = isLyricsActive,
          )
          com.a67med.frame.theme.FrameIconButton(
            onClick = {
              onOpenSheet(Sheets.Equalizer)
              actionHaptics.confirm()
            },
            icon = Icons.RoundedFilled.Equalizer,
            contentDescription = stringResource(R.string.btn_label_equalizer),
            enabled = !audioFiltersConfigOwned,
            selected = equalizerEnabled && !audioFiltersConfigOwned,
          )
          com.a67med.frame.theme.FrameIconButton(
            onClick = {
              onOpenSheet(Sheets.AudioOutput)
              actionHaptics.confirm()
            },
            icon = Icons.RoundedFilled.MediaOutput,
            contentDescription = stringResource(R.string.pref_audio_output_title),
            selected = sheetShown == Sheets.AudioOutput,
          )
          if (showPlaylistButton) {
            com.a67med.frame.theme.FrameIconButton(
              onClick = {
                when {
                  !isPortraitIntegratedQueue -> {
                    showInPlaceQueue = !showInPlaceQueue
                    showInPlaceLyrics = false
                  }
                  isQueueActive -> closePortraitQueue()
                  else -> openPortraitQueue()
                }
                actionHaptics.selection(!isQueueActive)
              },
              icon = Icons.RoundedFilled.QueueMusic,
              contentDescription = "Queue",
              selected = isQueueActive,
            )
          }
        }
      }

      if (useDualPane) {
        Row(
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.spacedBy(if (dualPaneLandscape) 24.dp else 16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Column(
              modifier = Modifier.fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              headerBar()
              Spacer(modifier = Modifier.height(6.dp))
            }
            coverView(
              Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(
                  vertical = if (dualPanePortrait) 16.dp else 8.dp,
                  horizontal = if (dualPanePortrait) 8.dp else 16.dp,
                ),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Spacer(modifier = Modifier.height(4.dp))
              trackMetadataView()
              Spacer(modifier = Modifier.height(2.dp))
              lyricLine()
              seekbarView()
              Spacer(modifier = Modifier.height(if (dualPanePortrait) 18.dp else 12.dp))
              playbackControlsRow()
              Spacer(modifier = Modifier.height(if (dualPanePortrait) 18.dp else 14.dp))
              bottomActionRow()
            }
          }

          val sidePanelShape = RoundedCornerShape(24.dp)
          Surface(
            modifier =
              Modifier
                .weight(if (dualPaneLandscape) 1.1f else 1f)
                .fillMaxHeight()
                .padding(end = if (dualPaneLandscape) 16.dp else 12.dp)
                .clip(sidePanelShape),
            color = frameColors.surfacePanel.copy(alpha = 0.55f),
            contentColor = frameColors.textPrimary,
            shape = sidePanelShape,
          ) {
            PlayerSidePanel(
              viewModel = viewModel,
              tab = tabletDualPaneTab,
              onTab = { tabletDualPaneTab = it },
              queueActions = queueActions,
              isPaused = !isPlaying,
              onPlay = playQueued,
            )
          }
        }
      } else if (isPortrait) {
        // The player fills the window and the queue follows below it in the same list. The lyrics
        // only replace the cover, so the title and the controls stay where they are.
        val belowControls = with(LocalDensity.current) { stableInsets.getBottom(this).toDp() } + 12.dp
        LazyColumn(
          state = portraitQueueListState,
          contentPadding = PaddingValues(horizontal = PlayerSideMargin),
          userScrollEnabled = !showInPlaceLyrics,
          modifier =
            Modifier
              .fillMaxSize()
              // Songs fade out before they pass under the buttons of the navigation bar.
              .graphicsLayer {
                compositingStrategy =
                  if (portraitQueueListState.canScrollBackward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
              }.drawWithContent {
                drawContent()
                val inset = stableInsets.getBottom(this).toFloat()
                if (portraitQueueListState.canScrollBackward && inset > 0f) {
                  val top = size.height - inset - 24.dp.toPx()
                  drawRect(
                    Brush.verticalGradient(0f to Color.Black, 0.5f to Color.Transparent, startY = top, endY = size.height),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, size.height - top),
                    blendMode = BlendMode.DstIn,
                  )
                }
              },
        ) {
          item(key = "player", contentType = "player") {
            Column(
              modifier =
                Modifier
                  .fillParentMaxHeight()
                  .fillMaxWidth()
                  .padding(bottom = belowControls)
                  .pointerInput(Unit) {
                    awaitEachGesture {
                      awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                      isTouched = true
                      try {
                        while (awaitPointerEvent(PointerEventPass.Final).changes.any { it.pressed }) Unit
                      } finally {
                        isTouched = false
                      }
                    }
                  },
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              AnimatedVisibility(
                visible = !isLyricsFullscreen,
                enter = motion.expand(),
                exit = motion.collapse(),
              ) {
                Box(Modifier.padding(bottom = 16.dp)) { headerBar() }
              }

              AnimatedContent(
                targetState = showInPlaceLyrics,
                transitionSpec = { motion.swap() },
                label = "coverOrLyrics",
                modifier = Modifier.weight(1f).fillMaxWidth(),
              ) { lyricsInView ->
                if (lyricsInView) {
                  // The words may use the whole width, so that their fade has no visible sides.
                  lyricsPage(Modifier.fillMaxSize().reachSides(PlayerSideMargin))
                } else {
                  coverView(Modifier.fillMaxSize())
                }
              }

              AnimatedVisibility(
                visible = !isLyricsFullscreen,
                enter = motion.expand(),
                exit = motion.collapse(),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Spacer(modifier = Modifier.height(4.dp))
                  trackMetadataView()
                  Spacer(modifier = Modifier.height(2.dp))
                  lyricLine()
                  seekbarView()
                  Spacer(modifier = Modifier.height(22.dp))
                  playbackControlsRow()
                  Spacer(modifier = Modifier.height(16.dp))
                  bottomActionRow()
                  NextSongHint(nextItem, onClick = openPortraitQueue)
                }
              }
            }
          }

          stickyHeader(key = "queueHeader", contentType = "queueHeader") {
            val isPinned by remember { derivedStateOf { portraitQueueListState.firstVisibleItemIndex > 0 } }
            val ground by animateFloatAsState(if (isPinned) 1f else 0f, tween(if (reducedMotion) 0 else 140), label = "queueHeaderGround")
            MusicQueueHeader(
              list = portraitQueue,
              actions = queueActions,
              onShowCurrent = openPortraitQueue,
              // Songs pass behind the header, so it brings the colour the page has up here.
              modifier =
                Modifier.drawBehind {
                  if (ground > 0f) {
                    val color = if (ambientModeEnabled) animatedAmbientTop.copy(alpha = 0.55f).compositeOver(surface) else surface
                    drawRect(
                      Brush.verticalGradient(0f to color, 0.82f to color, 1f to color.copy(alpha = 0f)),
                      topLeft = Offset(-PlayerSideMargin.toPx(), 0f),
                      size = Size(size.width + PlayerSideMargin.toPx() * 2, size.height + 8.dp.toPx()),
                      alpha = ground,
                    )
                  }
                },
            )
          }

          musicQueue(portraitQueue, queueActions, isPaused = !isPlaying, onPlay = playQueued)
          // Padding of the list would make the player page shorter and leave half a header in view below it.
          item(key = "end", contentType = "end") { Spacer(Modifier.height(16.dp + belowControls)) }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxSize(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AnimatedContent(
            targetState =
              when {
                showInPlaceLyrics -> SidePane.LYRICS
                showInPlaceQueue -> SidePane.QUEUE
                else -> SidePane.COVER
              },
            transitionSpec = { motion.swap() },
            label = "landscapePane",
            modifier = Modifier.weight(0.42f).fillMaxHeight(),
          ) { pane ->
            // Only the cover may lie below the camera cutout.
            val clear =
              Modifier
                .fillMaxSize()
                .windowInsetsPadding(stableInsets.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                .padding(start = 8.dp)
            when (pane) {
              SidePane.COVER -> coverView(Modifier.fillMaxSize())
              SidePane.LYRICS -> lyricsPage(clear)
              SidePane.QUEUE -> MusicQueuePanel(queueActions, isPaused = !isPlaying, onPlay = playQueued, title = "Queue", modifier = clear)
            }
          }
          Column(
            modifier =
              Modifier
                .weight(0.58f)
                .fillMaxHeight()
                // The art pane owns the start edge, so this pane only insets its own edges.
                .windowInsetsPadding(stableInsets.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                .padding(
                  horizontal = if (isCompactLandscape) 12.dp else 24.dp,
                  vertical = if (isCompactLandscape) 4.dp else 8.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // Rows keep their natural, content-independent heights and share the spare height evenly;
            // only the text rows may shrink when the window is too short.
            Box(Modifier.fillMaxWidth().height(audioHeaderSize), contentAlignment = Alignment.Center) { headerBar() }
            Box(Modifier.weight(1f, fill = false).fillMaxWidth()) { trackMetadataView() }
            if (!isShortLandscape) {
              Box(Modifier.weight(0.4f, fill = false).fillMaxWidth(), contentAlignment = Alignment.CenterStart) { lyricLine() }
            }
            seekbarView()
            playbackControlsRow()
            bottomActionRow()
          }
        }
      }

      val besideMessage =
        when {
          useDualPane -> WindowInsets(0, 0, 0, 0)
          isPortrait -> stableInsets.only(WindowInsetsSides.Bottom)
          else -> stableInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
        }
      MusicQueueMessage(
        queueActions,
        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(besideMessage).padding(horizontal = 16.dp, vertical = 12.dp),
      )
    }
  }

  MusicQueueSheets(queueActions)
}

/** The player itself and the header of the queue. */
private const val PORTRAIT_ITEMS_BEFORE_QUEUE = 2

/** Lyrics nobody touches fill the screen after this long. */
private const val LYRICS_FILL_AFTER_MS = 5_000L

private val PlayerSideMargin = 16.dp

/** What lies beside the controls when the phone is held sideways. */
private enum class SidePane { COVER, LYRICS, QUEUE }

/** Draws over the side margins of the page while the layout around it stays as it is. */
private fun Modifier.reachSides(margin: Dp): Modifier =
  layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
  }

/** What comes after the current song. It keeps its place when nothing does, so that the player never moves. */
@Composable
private fun NextSongHint(
  next: PlaybackItem?,
  onClick: () -> Unit,
) {
  val colors = FrameTheme.colors
  Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
    if (next == null) return@Box
    Row(
      Modifier
        .clip(CircleShape)
        .clickable(onClickLabel = "Open the queue", onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val text = "Next: ${next.label}"
      Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontFamily = fontFamilyForText(text),
        color = colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      Icon(Icons.RoundedFilled.ExpandMore, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
    }
  }
}

/** Beside the player on tablets: the queue or the lyrics. */
@Composable
private fun PlayerSidePanel(
  viewModel: PlayerViewModel,
  tab: Int,
  onTab: (Int) -> Unit,
  queueActions: MusicQueueActions,
  isPaused: Boolean,
  onPlay: (PlaybackItem) -> Unit,
) {
  val motion = frameMotion()
  Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp)) {
    FrameSegmentedTabsRow(
      items = PlayerPanelTabs,
      selectedIndex = tab.coerceIn(PlayerPanelTabs.indices),
      labelSelector = { it },
      onSelect = { index, _ -> onTab(index) },
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    )
    AnimatedContent(
      targetState = tab,
      transitionSpec = { motion.slide(forward = targetState > initialState) },
      label = "playerPanel",
      modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
    ) { shown ->
      if (shown == 1) {
        LyricsView(viewModel)
      } else {
        MusicQueuePanel(queueActions, isPaused, onPlay, Modifier.fillMaxSize())
      }
    }
  }
}

private val PlayerPanelTabs = listOf("Queue", "Lyrics")

private fun formatSec(totalSeconds: Long): String {
  val secs = totalSeconds.coerceAtLeast(0L)
  val hours = secs / 3600
  val minutes = (secs % 3600) / 60
  val remainingSecs = secs % 60
  return if (hours > 0) {
    String.format(Locale.US, "%d:%02d:%02d", hours, minutes, remainingSecs)
  } else {
    String.format(Locale.US, "%d:%02d", minutes, remainingSecs)
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReactiveIconButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onLongClick: (() -> Unit)? = null,
  enabled: Boolean = true,
  onLongClickLabel: String? = null,
  content: @Composable () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val reducedMotion =
    app.gyrolet.mpvrx.ui.theme.AppMotion
      .playerReducedMotion()

  if (onLongClick != null) {
    Box(
      modifier =
        modifier
          .appPressFeedback(interactionSource, enabled, pressedScale = 0.96f, reduceMotion = reducedMotion)
          .clip(CircleShape)
          .combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = false, radius = 24.dp),
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = onLongClickLabel,
          ).padding(8.dp),
      contentAlignment = Alignment.Center,
    ) {
      content()
    }
  } else {
    IconButton(
      onClick = onClick,
      enabled = enabled,
      interactionSource = interactionSource,
      modifier =
        modifier
          .appPressFeedback(interactionSource, enabled, pressedScale = 0.96f, reduceMotion = reducedMotion),
    ) {
      content()
    }
  }
}

/** Makes a name in the player lead to its page. Nothing happens for a song outside the library. */
private fun Modifier.opensPage(
  page: Screen?,
  label: String,
  onOpen: (Screen) -> Unit,
): Modifier = if (page == null) this else clip(FrameRadius.PosterShape).clickable(role = Role.Button, onClickLabel = label) { onOpen(page) }

private const val UNKNOWN_ARTIST = "Unknown artist"

internal fun cleanSongTitle(
  title: String,
  artist: String?,
): String {
  val titleWithoutExt = title.stripAudioExtension()
  if (!artist.isNullOrBlank() && artist != UNKNOWN_ARTIST) {
    val prefixes = listOf("$artist - ", "$artist – ", "$artist — ", "$artist- ", "$artist : ")
    for (prefix in prefixes) {
      if (titleWithoutExt.startsWith(prefix, ignoreCase = true)) {
        return titleWithoutExt.substring(prefix.length).trim()
      }
    }
    val suffixes = listOf(" - $artist", " – $artist", " — $artist", " -$artist")
    for (suffix in suffixes) {
      if (titleWithoutExt.endsWith(suffix, ignoreCase = true)) {
        return titleWithoutExt.substring(0, titleWithoutExt.length - suffix.length).trim()
      }
    }
  }
  return titleWithoutExt
}

/** Titles may have a dot of their own, so only the end of a file name goes. */
private fun String.stripAudioExtension(): String = FileTypeUtils.stripExtension(this)

/** The latest artwork swipe that has changed the track while its card still slides home. */
private class ArtworkSwipeHandoff {
  var inFlight = false
    private set

  /** The cover shown before the swipe; the track's art still being this means it has not loaded yet. */
  var outgoingArtwork: Bitmap? = null
    private set

  private var token = 0

  fun begin(outgoing: Bitmap?): Int {
    inFlight = true
    outgoingArtwork = outgoing
    return ++token
  }

  /** Ends the swipe [token] started; false when a later swipe has taken over. */
  fun end(token: Int): Boolean {
    if (token != this.token) return false
    inFlight = false
    outgoingArtwork = null
    return true
  }
}
