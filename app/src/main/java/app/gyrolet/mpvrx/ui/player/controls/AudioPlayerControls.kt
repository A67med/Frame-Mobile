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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.database.repository.PlaylistRepository
import app.gyrolet.mpvrx.domain.media.model.Video
import app.gyrolet.mpvrx.domain.thumbnail.EmbeddedArtworkResolver
import app.gyrolet.mpvrx.domain.thumbnail.getArtwork
import app.gyrolet.mpvrx.domain.thumbnail.isLocalArtworkSource
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.BrowserPreferences
import app.gyrolet.mpvrx.preferences.PlayerButton
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.AudioFormatArtworkBadge
import app.gyrolet.mpvrx.presentation.components.RemoteImage
import app.gyrolet.mpvrx.ui.browser.dialogs.AddToPlaylistDialog
import app.gyrolet.mpvrx.ui.browser.dialogs.toPlaylistCandidates
import app.gyrolet.mpvrx.ui.icons.AnimatedIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.liquidglass.LocalKyantPlayerBackdrop
import app.gyrolet.mpvrx.ui.liquidglass.outsideShadow
import app.gyrolet.mpvrx.ui.player.AudioQuality
import app.gyrolet.mpvrx.ui.player.DeclaredPlaybackMediaKind
import app.gyrolet.mpvrx.ui.player.EmbeddedMotionArtwork
import app.gyrolet.mpvrx.ui.player.InAppMusicSheetState
import app.gyrolet.mpvrx.ui.player.MotionArtworkImage
import app.gyrolet.mpvrx.ui.player.Panels
import app.gyrolet.mpvrx.ui.player.PlaybackItem
import app.gyrolet.mpvrx.ui.player.PlaybackPhase
import app.gyrolet.mpvrx.ui.player.PlaybackQueueReducer
import app.gyrolet.mpvrx.ui.player.PlaybackQueueState
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerSheetDestination
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.player.RepeatMode
import app.gyrolet.mpvrx.ui.player.Sheets
import app.gyrolet.mpvrx.ui.player.controls.components.AbLoopIcon
import app.gyrolet.mpvrx.ui.player.controls.components.SeekbarWithTimers
import app.gyrolet.mpvrx.ui.player.controls.components.SweepingLyricText
import app.gyrolet.mpvrx.ui.player.controls.components.hasRtlDirection
import app.gyrolet.mpvrx.ui.player.controls.components.lyricCharacterPosition
import app.gyrolet.mpvrx.ui.player.controls.components.lyricSweepX
import app.gyrolet.mpvrx.ui.player.controls.components.lyricWordEndTime
import app.gyrolet.mpvrx.ui.player.controls.components.lyricWordSpans
import app.gyrolet.mpvrx.ui.player.controls.components.rememberSmoothedPositionMs
import app.gyrolet.mpvrx.ui.player.controls.components.sheets.AudioOutputGlyph
import app.gyrolet.mpvrx.ui.player.controls.components.sheets.PlaylistItem
import app.gyrolet.mpvrx.ui.player.controls.components.stableNumericWidth
import app.gyrolet.mpvrx.ui.player.controls.components.withTabularDigits
import app.gyrolet.mpvrx.ui.player.declaredMediaKind
import app.gyrolet.mpvrx.ui.player.inAppMusicSheetDrag
import app.gyrolet.mpvrx.ui.player.playerSheetAnchor
import app.gyrolet.mpvrx.ui.player.rememberMotionArtworkDrawable
import app.gyrolet.mpvrx.ui.player.resolveAudioFormatInfo
import app.gyrolet.mpvrx.ui.player.resolveUri
import app.gyrolet.mpvrx.ui.player.swipeDownToMiniPlayer
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.DarkMode
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import app.gyrolet.mpvrx.ui.utils.ReorderFeedback
import app.gyrolet.mpvrx.ui.utils.dragElevation
import app.gyrolet.mpvrx.ui.utils.isMpvOptionOwnedByConfig
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import app.gyrolet.mpvrx.ui.utils.rememberReorderFeedback
import app.gyrolet.mpvrx.utils.media.HttpUtils
import com.a67med.frame.music.CoverArtArchiveRepository
import com.a67med.frame.theme.FrameTheme
import com.kyant.backdrop.Backdrop
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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

private fun extractArtworkAccentArgb(
  bitmap: Bitmap,
  fallbackArgb: Int,
): Int {
  val extracted =
    Palette
      .from(bitmap)
      .maximumColorCount(16)
      .clearFilters()
      .generate()
  val maximumPopulation = extracted.swatches.maxOfOrNull { it.population }?.coerceAtLeast(1) ?: 1
  val best =
    extracted.swatches
      .filter { it.hsl[1] >= 0.18f && it.hsl[2] in 0.12f..0.88f }
      .ifEmpty { extracted.swatches.filter { it.hsl[2] in 0.08f..0.92f }.ifEmpty { extracted.swatches } }
      .maxByOrNull { swatch ->
        val population = swatch.population.toFloat() / maximumPopulation
        val centeredLightness = 1f - abs(swatch.hsl[2] - 0.52f)
        swatch.hsl[1] * 0.58f + population * 0.27f + centeredLightness * 0.15f
      }
  return best?.rgb ?: fallbackArgb
}

@Composable
private fun Modifier.audioPlaybackGestures(
  viewModel: PlayerViewModel,
  onTap: () -> Unit,
  onHold: () -> Unit,
  enablePlaybackDoubleTap: Boolean = true,
): Modifier {
  val tap by rememberUpdatedState(onTap)
  val hold by rememberUpdatedState(onHold)
  return this
    .semantics {
      onClick {
        tap()
        true
      }
      onLongClick {
        hold()
        true
      }
    }.pointerInput(viewModel, enablePlaybackDoubleTap) {
      detectTapGestures(
        onTap = { tap() },
        onLongPress = { hold() },
        onDoubleTap =
          if (enablePlaybackDoubleTap) {
            { position: Offset ->
              when {
                position.x < size.width / 3f -> viewModel.handleLeftTap()
                position.x > size.width * 2f / 3f -> viewModel.handleRightTap()
                else -> viewModel.handleCenterTap()
              }
            }
          } else {
            null
          },
      )
    }
}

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
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Audiotrack,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(64.dp),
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

private fun Modifier.artworkHeaderVignette(
  surfaceColor: Color,
  height: Dp,
): Modifier =
  drawWithCache {
    val shade =
      Brush.verticalGradient(
        0f to surfaceColor.copy(alpha = 0.26f),
        0.25f to surfaceColor.copy(alpha = 0.22f),
        0.5f to surfaceColor.copy(alpha = 0.13f),
        0.75f to surfaceColor.copy(alpha = 0.04f),
        1f to surfaceColor.copy(alpha = 0f),
        endY = height.toPx().coerceAtMost(size.height),
      )
    onDrawWithContent {
      drawContent()
      drawRect(shade)
    }
  }

@Composable
private fun ImmersiveArtworkBackground(
  bitmap: Bitmap?,
  artworkUrl: String?,
  motionArtwork: ByteArray?,
  isPlaying: Boolean,
  landscape: Boolean,
  swipeOffset: androidx.compose.runtime.State<Float>,
  previousBitmap: Bitmap?,
  previousArtworkUrl: String?,
  nextBitmap: Bitmap?,
  nextArtworkUrl: String?,
  hasPrevious: Boolean,
  hasNext: Boolean,
) {
  val reducedMotion = AppMotion.playerReducedMotion()
  val direction by remember(swipeOffset) {
    derivedStateOf {
      when {
        swipeOffset.value > 0f -> 1
        swipeOffset.value < 0f -> -1
        else -> 0
      }
    }
  }
  BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val artworkHeight = if (landscape) maxHeight else minOf(maxHeight * 0.64f, maxWidth * 1.7f)
    val viewportWidth = constraints.maxWidth.toFloat()
    Box(
      Modifier
        .fillMaxWidth()
        .height(artworkHeight)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
          val artworkMask =
            if (landscape) {
              val rtl = layoutDirection == LayoutDirection.Rtl
              Brush.horizontalGradient(
                0f to Color.White,
                0.22f to Color.White,
                0.50f to Color.White.copy(alpha = 0.12f),
                1f to Color.Transparent,
                startX = if (rtl) size.width else 0f,
                endX = if (rtl) 0f else size.width,
              )
            } else {
              Brush.verticalGradient(
                0f to Color.White,
                0.48f to Color.White,
                1f to Color.Transparent,
              )
            }
          onDrawWithContent {
            drawContent()
            drawRect(artworkMask, blendMode = BlendMode.DstIn)
          }
        },
    ) {
      if (direction > 0 && hasPrevious) {
        Box(
          Modifier.fillMaxSize().graphicsLayer {
            translationX = -viewportWidth + swipeOffset.value.coerceIn(0f, viewportWidth)
          },
        ) {
          CoverArtCardImage(bitmap = previousBitmap, artworkUrl = previousArtworkUrl)
        }
      }
      if (direction < 0 && hasNext) {
        Box(
          Modifier.fillMaxSize().graphicsLayer {
            translationX = viewportWidth + swipeOffset.value.coerceIn(-viewportWidth, 0f)
          },
        ) {
          CoverArtCardImage(bitmap = nextBitmap, artworkUrl = nextArtworkUrl)
        }
      }
      Box(
        Modifier.fillMaxSize().graphicsLayer {
          translationX =
            swipeOffset.value.coerceIn(
              if (hasNext) -viewportWidth else 0f,
              if (hasPrevious) viewportWidth else 0f,
            )
        },
      ) {
        CoverArtCardImage(
          bitmap = bitmap,
          artworkUrl = artworkUrl,
          motionArtwork = motionArtwork.takeUnless { reducedMotion },
          isPlaying = isPlaying && !reducedMotion,
        )
      }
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
  sheetBackdrop: Backdrop? = null,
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

  BackHandler(enabled = isLyricsFullscreen || showInPlaceLyrics) {
    if (isLyricsFullscreen) {
      resetInactivityTimer()
    } else if (showInPlaceLyrics) {
      showInPlaceLyrics = false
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

  // Use the active decoder's metadata; the indicator must never start an artwork/file probe.
  val audioCodec by PlaybackSession.propString["current-tracks/audio/codec"].collectAsState()
  val audioCodecProfile by PlaybackSession.propString["current-tracks/audio/codec-profile"].collectAsState()
  val sampleRate by PlaybackSession.propInt["audio-params/samplerate"].collectAsState()
  val bitsPerSample by PlaybackSession.propString["metadata/by-key/BITS_PER_SAMPLE"].collectAsState()
  val bitsPerSampleAlt by PlaybackSession.propString["metadata/by-key/bits_per_sample"].collectAsState()
  val audioTracks by viewModel.audioTracks.collectAsStateWithLifecycle()
  val selectedAudioTrack = audioTracks.firstOrNull { it.isSelected }
  val audioFormatInfo =
    remember(
      playbackState.generation,
      playbackState.phase,
      audioCodec,
      audioCodecProfile,
      sampleRate,
      bitsPerSample,
      bitsPerSampleAlt,
      selectedAudioTrack,
      audioTracks.size,
    ) {
      if (playbackState.phase != PlaybackPhase.READY && playbackState.phase != PlaybackPhase.BACKGROUND) {
        null
      } else {
        resolveAudioFormatInfo(
          codec = audioCodec?.takeIf(String::isNotBlank) ?: selectedAudioTrack?.codec,
          profile = audioCodecProfile?.takeIf(String::isNotBlank) ?: selectedAudioTrack?.codecProfile,
          sampleRate = selectedAudioTrack?.demuxSampleRate?.toInt()?.takeIf { it > 0 } ?: sampleRate,
          bitsPerSample =
            if (audioTracks.size <=
              1
            ) {
              bitsPerSample?.takeIf(String::isNotBlank) ?: bitsPerSampleAlt
            } else {
              null
            },
          bitrate = selectedAudioTrack?.effectiveBitrate,
          trackMetadata = selectedAudioTrack?.metadata,
        )
      }
    }
  val qualityLabel =
    stringResource(
      when (audioFormatInfo?.quality ?: AudioQuality.Unknown) {
        AudioQuality.HiRes -> R.string.audio_quality_hi_res
        AudioQuality.Lossless -> R.string.audio_quality_lossless
        AudioQuality.Lossy -> R.string.audio_quality_lossy
        AudioQuality.Dsd -> R.string.audio_quality_dsd
        AudioQuality.Unknown -> R.string.audio_quality_audio
      },
    )
  var showAudioFormatDetails by remember(currentItem?.stableId, mediaPath, selectedAudioTrack?.id) {
    mutableStateOf(false)
  }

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
        ?: "Audio Track",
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
        .firstOrNull { it.isNotBlank() } ?: "Unknown Artist"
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
        artist = displayArtist.takeUnless { it == "Unknown Artist" },
        album = displayAlbum,
        durationMs = (currentItem?.durationSeconds ?: 0).coerceAtLeast(0) * 1000L,
      )
  }
  val immersiveArtworkEnabled = false
  val albumArtBitmap = embeddedAlbumArt ?: coverArtFallback
  val appearancePreferences = koinInject<AppearancePreferences>()
  val colorScheme = MaterialTheme.colorScheme
  val artworkAccentArgb by produceState(
    initialValue = colorScheme.primary.toArgb(),
    key1 = albumArtBitmap,
    key2 = colorScheme.primary,
  ) {
    val fallback = colorScheme.primary.toArgb()
    val artwork = albumArtBitmap
    value =
      if (artwork == null) {
        fallback
      } else {
        withContext(Dispatchers.Default) {
          runCatching { extractArtworkAccentArgb(artwork, fallback) }.getOrDefault(fallback)
        }
      }
  }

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
  var addToPlaylistDialogOpen by rememberSaveable { mutableStateOf(false) }
  val sheetShown by viewModel.sheetShown.collectAsState()
  val isSheetOpen = sheetShown != Sheets.None || (addToPlaylistDialogOpen && !mediaPath.isNullOrBlank())

  val abLoop by viewModel.abLoopState.collectAsState()
  val abLoopA = abLoop.a
  val abLoopB = abLoop.b

  val playerPreferences = koinInject<PlayerPreferences>()
  val actionHaptics =
    app.gyrolet.mpvrx.ui.utils
      .rememberAppHaptics()
  val playlistRepository = koinInject<PlaylistRepository>()
  val coroutineScope = rememberCoroutineScope()
  val activeTrackPath = mediaPath?.takeIf { it.isNotBlank() } ?: currentMediaSource

  val isCurrentTrackFavorite by remember(activeTrackPath, mediaPath) {
    playlistRepository.observeIsFavorite(
      (
        mediaPath?.takeIf {
          it.isNotBlank()
        } ?: activeTrackPath
      ).orEmpty(),
      isAudio = true,
    )
  }.collectAsState(initial = false)

  val seekbarStyle by appearancePreferences.seekbarStyle.collectAsState()
  val invertDuration by playerPreferences.invertDuration.collectAsState()
  val showChapterIndicators by playerPreferences.showChapterIndicators.collectAsState()
  val chapters by viewModel.playbackChapters.collectAsState()
  val seekbarChapters =
    remember(chapters, showChapterIndicators) {
      if (showChapterIndicators) chapters.toImmutableList() else persistentListOf()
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

  // Integrated portrait queue scroll & undo state (lazy, keyed by stable queueEntryId).
  val portraitQueueListState = rememberLazyListState()
  val isPortraitAtPlayerTop by remember {
    derivedStateOf {
      portraitQueueListState.firstVisibleItemIndex == 0 && portraitQueueListState.firstVisibleItemScrollOffset == 0
    }
  }
  var isPortraitQueueDragging by remember { mutableStateOf(false) }
  var pendingQueueUndo by remember { mutableStateOf<PlaybackQueueReducer.QueueRemovalResult?>(null) }

  LaunchedEffect(pendingQueueUndo) {
    if (pendingQueueUndo != null) {
      kotlinx.coroutines.delay(4_500L)
      pendingQueueUndo = null
    }
  }

  BackHandler(enabled = isPortrait && !useDualPane && !showInPlaceLyrics && !isLyricsFullscreen && !isPortraitAtPlayerTop) {
    coroutineScope.launch { portraitQueueListState.animateScrollToItem(0) }
  }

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

  LaunchedEffect(showInPlaceLyrics, isPlaying, useDualPane, lastUserInteractionTime) {
    if (showInPlaceLyrics && !useDualPane && isPlaying) {
      kotlinx.coroutines.delay(5000L)
      isLyricsFullscreen = true
    } else {
      isLyricsFullscreen = false
    }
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
  // In-place lyrics run flush against the screen edges, so the root padding moves onto
  // the header and the footer instead of boxing the lyrics in.
  val flushInPlaceLyrics = showInPlaceLyrics && isPortrait && !useDualPane
  val controlsSidePadding = if (flushInPlaceLyrics) 16.dp else 0.dp
  // The header keeps the side and top padding the root gives up while the lyrics are flush.
  val headerContentPadding =
    if (flushInPlaceLyrics) Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp) else Modifier
  // Visibility-independent insets keep the layout still while bars re-dispatch on resume.
  val stableInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
  val showImmersiveArtwork =
    !useDualPane &&
      immersiveArtworkEnabled &&
      !showInPlaceLyrics &&
      (
        albumArtBitmap != null ||
          !currentArtworkUri.isNullOrBlank() ||
          currentAudioPresentation?.motionArtwork != null
      )
  // PlayerActivity uses light status-bar icons; the in-app player follows the app's bar style.
  val useLightImmersiveHeaderContent =
    if (showImmersiveArtwork && inAppSheet != null) {
      val darkMode by appearancePreferences.darkMode.collectAsState()
      val systemDark = isSystemInDarkTheme()
      darkMode == DarkMode.Dark || (darkMode == DarkMode.System && systemDark)
    } else {
      true
    }
  val immersiveHeaderContentColor = if (useLightImmersiveHeaderContent) Color.White else Color.Black
  val immersiveSurface by animateColorAsState(
    targetValue =
      if (showImmersiveArtwork) {
        Color(ColorUtils.blendARGB(colorScheme.surface.toArgb(), artworkAccentArgb, 0.10f))
      } else {
        colorScheme.surface
      },
    animationSpec = tween(durationMillis = if (AppMotion.playerReducedMotion()) 0 else 380),
    label = "immersive_artwork_surface",
  )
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
  LaunchedEffect(queueState.currentItem?.queueEntryId, showImmersiveArtwork, isPortrait) {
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
            backgroundColor = immersiveSurface,
          )
        } else {
          Modifier
        },
      ).then(modifier)
      .background(immersiveSurface)
      .drawWithCache {
        if (ambientModeEnabled &&
          (animatedAmbientTop != Color.Transparent || animatedAmbientBottom != Color.Transparent)
        ) {
          val topColor = animatedAmbientTop
          val bottomColor = animatedAmbientBottom
          val radialGradient =
            Brush.radialGradient(
              colors = listOf(topColor, bottomColor, Color.Transparent),
              center = Offset(size.width * 0.5f, size.height * if (showImmersiveArtwork) 0.55f else 0.25f),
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
              startY = if (showImmersiveArtwork) size.height * 0.35f else 0f,
              endY = size.height * if (showImmersiveArtwork) 1f else 0.80f,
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
    val immersiveViewportWidthPx = constraints.maxWidth.toFloat()
    if (showImmersiveArtwork) {
      ImmersiveArtworkBackground(
        bitmap = activeCoverOverride ?: albumArtBitmap,
        artworkUrl = currentArtworkUri?.takeUnless { isLocalArtworkSource(currentMediaSource) },
        motionArtwork = currentAudioPresentation?.motionArtwork?.takeIf { activeCoverOverride == null },
        isPlaying = isPlaying,
        landscape = !isPortrait,
        swipeOffset = animatableOffsetX.asState(),
        previousBitmap = swipePrevCoverBitmap,
        previousArtworkUrl =
          prevItem?.artworkUri?.takeIf {
            it.isNotBlank() && !isLocalArtworkSource(prevItem.originalUri)
          },
        nextBitmap = swipeNextCoverBitmap,
        nextArtworkUrl =
          nextItem?.artworkUri?.takeIf {
            it.isNotBlank() && !isLocalArtworkSource(nextItem.originalUri)
          },
        hasPrevious = prevItem != null,
        hasNext = nextItem != null,
      )
    }
    if (showImmersiveArtwork) {
      val topInset = with(LocalDensity.current) { stableInsets.getTop(this).toDp() }
      val protectedHeight = topInset + 54.dp
      val vignetteHeight = protectedHeight + if (isPortrait) 112.dp else 72.dp
      val fadeStart = protectedHeight / vignetteHeight
      val shadeColor = if (useLightImmersiveHeaderContent) Color.Black else Color.White
      val vignette =
        remember(shadeColor, fadeStart) {
          Brush.verticalGradient(
            0f to shadeColor.copy(alpha = 0.78f),
            fadeStart to shadeColor.copy(alpha = 0.68f),
            (fadeStart + (1f - fadeStart) * 0.5f) to shadeColor.copy(alpha = 0.24f),
            1f to shadeColor.copy(alpha = 0f),
          )
        }
      Box(Modifier.fillMaxWidth().height(vignetteHeight).background(vignette))
    } else if (!showInPlaceLyrics) {
      val headerFadeHeight = with(LocalDensity.current) { stableInsets.getTop(this).toDp() } + 144.dp
      Box(
        Modifier
          .fillMaxWidth()
          .height(headerFadeHeight)
          .artworkHeaderVignette(immersiveSurface, headerFadeHeight),
      )
    }
    val allowSheetCollapse =
      !isSheetOpen &&
        !showInPlaceLyrics &&
        !isLyricsFullscreen &&
        (!isPortrait || useDualPane || (isPortraitAtPlayerTop && !isPortraitQueueDragging))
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
            if (!isPortrait && !useDualPane) {
              WindowInsets(0, 0, 0, 0)
            } else {
              stableInsets
            },
          ).padding(
            horizontal =
              if ((!isPortrait && !useDualPane) || flushInPlaceLyrics) {
                0.dp
              } else if (useDualPane) {
                if (dualPaneLandscape) 24.dp else 16.dp
              } else {
                16.dp
              },
          ).padding(
            top = if ((!isPortrait && !useDualPane) || flushInPlaceLyrics) 0.dp else 6.dp,
            bottom = if (isPortrait || useDualPane) 12.dp else 0.dp,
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
                .padding(horizontal = audioHeaderSize + 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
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
                  addToPlaylistDialogOpen = true
                },
              )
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
      val centerArtworkView = @Composable { artworkModifier: Modifier ->
        BoxWithConstraints(
          modifier =
            artworkModifier
              .clipToBounds()
              .then(
                if (showInPlaceLyrics) {
                  Modifier
                } else {
                  Modifier.audioPlaybackGestures(
                    viewModel,
                    onTap = resetInactivityTimer,
                    onHold = {},
                    enablePlaybackDoubleTap = false,
                  )
                },
              ),
          contentAlignment = Alignment.Center,
        ) {
          val containerWidthPx = constraints.maxWidth.toFloat()
          val currentOffset = animatableOffsetX.value

          if (showInPlaceLyrics && !useDualPane) {
            app.gyrolet.mpvrx.ui.player.controls.components.LyricsView(
              viewModel = viewModel,
              modifier = Modifier.fillMaxSize(),
              isLyricsFullscreen = isLyricsFullscreen,
              onTap = resetInactivityTimer,
            )
          } else {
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
            val swipeWidth = if (showImmersiveArtwork) immersiveViewportWidthPx else containerWidthPx
            val stride = if (showImmersiveArtwork) swipeWidth else swipeWidth + gap
            val swipeAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> =
              if (AppMotion.playerReducedMotion()) {
                tween(durationMillis = 0)
              } else {
                spring(
                  stiffness = Spring.StiffnessMediumLow,
                  dampingRatio = if (showImmersiveArtwork) 1f else 0.85f,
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
                    showImmersiveArtwork,
                    isPortrait,
                    containerWidthPx,
                  ) {
                    if (swipeWidth <= 0f) return@pointerInput
                    detectHorizontalDragGestures(
                      onDragStart = {
                        coroutineScope.launch { animatableOffsetX.stop() }
                      },
                      onDragEnd = {
                        val threshold =
                          (if (showImmersiveArtwork && !isPortrait) containerWidthPx else swipeWidth) * 0.25f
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
                          val target = animatableOffsetX.value + dragAmount
                          animatableOffsetX.snapTo(
                            if (showImmersiveArtwork) {
                              target.coerceIn(
                                if (latestNextItem != null) -stride else 0f,
                                if (latestPrevItem != null) stride else 0f,
                              )
                            } else {
                              target
                            },
                          )
                        }
                      },
                    )
                  },
              contentAlignment = Alignment.Center,
            ) {
              // 1. Previous Cover Art Card (Visible when dragging right -> currentOffset > 0)
              if (!showImmersiveArtwork && currentOffset > 0f) {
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
                    modifier = Modifier.artworkHeaderVignette(immersiveSurface, 120.dp),
                  )
                }
              }

              // 2. Next Cover Art Card (Visible when dragging left -> currentOffset < 0)
              if (!showImmersiveArtwork && currentOffset < 0f) {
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
                    modifier = Modifier.artworkHeaderVignette(immersiveSurface, 120.dp),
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
                Box(Modifier.fillMaxSize()) {
                  if (!showImmersiveArtwork) {
                    CoverArtCardImage(
                      bitmap = activeCoverOverride ?: albumArtBitmap,
                      artworkUrl = currentArtworkUri?.takeUnless { isLocalArtworkSource(currentMediaSource) },
                      contentScale = ContentScale.Crop,
                      motionArtwork =
                        currentAudioPresentation?.motionArtwork?.takeIf {
                          activeCoverOverride == null
                        },
                      isPlaying = isPlaying,
                      modifier = Modifier.artworkHeaderVignette(immersiveSurface, 120.dp),
                    )
                  }
                }
              }
            }
          }
        }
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
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
              )
            }
            ReactiveIconButton(
              onClick = {
                val path = mediaPath?.takeIf { it.isNotBlank() } ?: activeTrackPath ?: return@ReactiveIconButton
                val newFavState = !isCurrentTrackFavorite
                coroutineScope.launch {
                  playlistRepository.toggleFavorite(
                    filePath = path,
                    fileName = displayTitle,
                    isAudio =
                      when (currentItem?.declaredMediaKind()) {
                        DeclaredPlaybackMediaKind.AUDIO -> true
                        DeclaredPlaybackMediaKind.VIDEO -> false
                        else -> isAudioOnly || !switchedToAudio
                      },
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
                    contentDescription = "Clear A-B Loop",
                    tint = frameColors.textSecondary,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }
        }
      }

      val lyricsSourceLineView = @Composable {
        val lyricsState by viewModel.lyricsUiState.collectAsState()
        app.gyrolet.mpvrx.ui.player.controls.components.LyricsSourceLine(
          preferredProvider = lyricsState.preferredProvider,
          onlineProvider = lyricsState.onlineProvider,
          isLoading = lyricsState.isLoading,
          onOpenSheet = {
            onOpenSheet(Sheets.LyricsProvider)
            resetInactivityTimer()
          },
        )
      }

      val currentLyricStripView = @Composable {
        val lyricsState by viewModel.lyricsUiState.collectAsState()
        val activeLyrics = lyricsState.lyrics
        val syncedLines = activeLyrics?.synced
        val activeIndex = lyricsState.activeLineIndex
        val precisePosition by viewModel.precisePosition.collectAsStateWithLifecycle()
        val paused by PlaybackSession.propBoolean["pause"].collectAsState()
        val playbackSpeed by PlaybackSession.propFloat["speed"].collectAsState()

        val currentPosMs =
          remember(precisePosition, lyricsState.syncOffsetMs) {
            (precisePosition * 1000).toLong() + lyricsState.syncOffsetMs
          }
        val smoothPositionMs = rememberSmoothedPositionMs(currentPosMs, paused == false, playbackSpeed ?: 1f)

        val currentLine = syncedLines?.getOrNull(activeIndex)
        val hasSyncedLyrics = !syncedLines.isNullOrEmpty()
        val isInstrumentalGap =
          hasSyncedLyrics &&
            (
              currentLine == null ||
                currentLine.line.isBlank() ||
                currentLine.line.trim().equals("[instrumental]", ignoreCase = true) ||
                currentLine.line.trim().equals("instrumental", ignoreCase = true)
            )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Start,
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable {
                if (useDualPane) {
                  tabletDualPaneTab = 1
                } else {
                  showInPlaceLyrics = true
                }
                resetInactivityTimer()
              }.padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
          Box(
            modifier = Modifier.weight(1f, fill = false),
            contentAlignment = Alignment.CenterStart,
          ) {
            if (lyricsState.isLoading) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
              ) {
                CircularProgressIndicator(
                  modifier = Modifier.size(14.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                val loadingLine =
                  app.gyrolet.mpvrx.ui.player.controls.components.rememberPlaceholderLine(
                    app.gyrolet.mpvrx.ui.player.controls.components.LyricsPlaceholders.LOADING,
                    app.gyrolet.mpvrx.ui.player.controls.components.PLACEHOLDER_ROTATE_MS,
                  )
                Text(
                  text = loadingLine,
                  style =
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Medium,
                      fontFamily = fontFamilyForText(loadingLine),
                    ),
                  color = FrameTheme.colors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Start,
                )
              }
            } else if (hasSyncedLyrics) {
              if (isInstrumentalGap) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Start,
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Audiotrack,
                    contentDescription = null,
                    tint = FrameTheme.colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  // Before the first line it is the intro, which deserves more than a label.
                  val gapLabel =
                    if (activeIndex <= 0) {
                      app.gyrolet.mpvrx.ui.player.controls.components.rememberPlaceholderLine(
                        app.gyrolet.mpvrx.ui.player.controls.components.LyricsPlaceholders.INTRO,
                      )
                    } else {
                      stringResource(R.string.instrumental)
                    }
                  Text(
                    text = gapLabel,
                    style =
                      MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = fontFamilyForText(gapLabel),
                      ),
                    color = FrameTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                  )
                }
              } else {
                val displayText = currentLine?.line?.trim() ?: ""

                AnimatedContent(
                  targetState = Triple(currentLine, syncedLines.getOrNull(activeIndex + 1)?.time, displayText),
                  transitionSpec = {
                    (
                      fadeIn(animationSpec = tween(300, easing = FastOutSlowInEasing)) +
                        slideInVertically(animationSpec = tween(300, easing = FastOutSlowInEasing)) { height ->
                          (
                            height *
                              0.4f
                          ).toInt()
                        }
                    ).togetherWith(
                      fadeOut(animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                        slideOutVertically(animationSpec = tween(280, easing = FastOutSlowInEasing)) { height ->
                          -(
                            height *
                              0.4f
                          ).toInt()
                        },
                    ).using(
                      SizeTransform(clip = false),
                    )
                  },
                  label = "currentLyricTransition",
                  contentAlignment = Alignment.CenterStart,
                  modifier = Modifier.fillMaxWidth(),
                ) { (line, nextLineTime, text) ->
                  val words = if (line != null && text == line.line.trim()) line.words else null
                  val scrollState = rememberScrollState()
                  val lyricLayout = remember(line, text) { mutableStateOf<TextLayoutResult?>(null) }
                  val isRtl = text.hasRtlDirection()
                  val lineStartMs = line?.time?.toLong() ?: 0L
                  val lineEndMs = nextLineTime?.toLong()?.takeIf { it > lineStartMs } ?: (lineStartMs + 8_000L)
                  val sweepEndMs =
                    if (!words.isNullOrEmpty()) {
                      lyricWordEndTime(
                        words,
                        words.lastIndex,
                        line?.endTime?.toLong(),
                        nextLineTime?.toLong()?.coerceAtMost(lineStartMs + 8_000L),
                      )
                    } else {
                      lineEndMs
                    }
                  val spans =
                    remember(text, words, sweepEndMs) {
                      lyricWordSpans(text, words.orEmpty(), sweepEndMs)
                    }

                  LaunchedEffect(line, nextLineTime, text, scrollState, spans, isRtl) {
                    snapshotFlow {
                      val maxScroll = scrollState.maxValue
                      val viewportWidth = scrollState.viewportSize
                      if (maxScroll <= 0 || maxScroll == Int.MAX_VALUE || viewportWidth <= 0) {
                        0
                      } else {
                        val positionMs = smoothPositionMs.value
                        val highlightPosition =
                          if (!words.isNullOrEmpty()) {
                            val layout = lyricLayout.value
                            if (layout == null || spans.isEmpty()) {
                              0f
                            } else {
                              val head = lyricCharacterPosition(text.length, spans, positionMs)
                              val x = lyricSweepX(layout, head, isRtl)
                              if (isRtl) layout.size.width - x else x
                            }
                          } else {
                            val progress =
                              ((positionMs - lineStartMs).toFloat() / (lineEndMs - lineStartMs))
                                .coerceIn(0f, 1f)
                            (maxScroll.toFloat() + viewportWidth) * progress
                          }
                        (highlightPosition - viewportWidth * 0.65f).roundToInt().coerceIn(0, maxScroll)
                      }
                    }.collect { offset ->
                      scrollState.scrollTo(offset)
                    }
                  }

                  if (!words.isNullOrEmpty()) {
                    val activeColor = MaterialTheme.colorScheme.onSurface
                    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                    CompositionLocalProvider(
                      LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    ) {
                      SweepingLyricText(
                        text = text,
                        words = words,
                        endTimeMs = sweepEndMs,
                        positionMs = smoothPositionMs,
                        activeColor = activeColor,
                        inactiveColor = inactiveColor,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Start,
                        modifier =
                          Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState, enabled = false),
                        maxLines = 1,
                        softWrap = false,
                        onTextLayout = { lyricLayout.value = it },
                      )
                    }
                  } else {
                    Text(
                      text = text,
                      modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState, enabled = false),
                      style =
                        MaterialTheme.typography.bodyMedium.copy(
                          fontSize = 15.sp,
                          fontWeight = FontWeight.SemiBold,
                          fontFamily = fontFamilyForText(text),
                        ),
                      color = FrameTheme.colors.textPrimary,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Clip,
                      textAlign = TextAlign.Start,
                    )
                  }
                }
              }
            } else if (!activeLyrics?.plain.isNullOrEmpty()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Audiotrack,
                  contentDescription = null,
                  tint = FrameTheme.colors.textSecondary,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.player_lyrics_title),
                  style =
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Medium,
                      fontFamily = fontFamilyForText(stringResource(R.string.player_lyrics_title)),
                    ),
                  color = FrameTheme.colors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Start,
                )
              }
            } else {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Lyrics,
                  contentDescription = null,
                  tint = FrameTheme.colors.textSecondary.copy(alpha = 0.7f),
                  modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                val emptyLine =
                  app.gyrolet.mpvrx.ui.player.controls.components.rememberPlaceholderLine(
                    app.gyrolet.mpvrx.ui.player.controls.components.LyricsPlaceholders.EMPTY,
                  )
                Text(
                  text = emptyLine,
                  style =
                    MaterialTheme.typography.bodyMedium.copy(
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Normal,
                      fontFamily = fontFamilyForText(emptyLine),
                    ),
                  color = FrameTheme.colors.textSecondary.copy(alpha = 0.75f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Start,
                )
              }
            }
          }

          Spacer(Modifier.width(6.dp))
          Icon(
            imageVector = Icons.RoundedFilled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp),
          )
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
        val isQueueActive =
          if (isPortraitIntegratedQueue) {
            !isPortraitAtPlayerTop && !showInPlaceLyrics
          } else {
            showPlaylistButton && sheetShown == Sheets.Playlist
          }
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
                if (isPortraitIntegratedQueue) {
                  if (showInPlaceLyrics) {
                    showInPlaceLyrics = false
                    coroutineScope.launch { portraitQueueListState.animateScrollToItem(1) }
                  } else if (isPortraitAtPlayerTop) {
                    coroutineScope.launch { portraitQueueListState.animateScrollToItem(1) }
                  } else {
                    coroutineScope.launch { portraitQueueListState.animateScrollToItem(0) }
                  }
                } else {
                  onOpenSheet(Sheets.Playlist)
                }
                actionHaptics.confirm()
              },
              icon = Icons.RoundedFilled.QueueMusic,
              contentDescription = stringResource(R.string.player_up_next_title),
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
              modifier = Modifier.fillMaxWidth().padding(horizontal = controlsSidePadding),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              headerBar()
              Spacer(modifier = Modifier.height(6.dp))
            }
            centerArtworkView(
              Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(
                  vertical = if (dualPanePortrait) 16.dp else 8.dp,
                  horizontal = if (dualPanePortrait) 8.dp else 16.dp,
                ),
            )
            Column(
              modifier = Modifier.padding(horizontal = controlsSidePadding),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Spacer(modifier = Modifier.height(4.dp))
              trackMetadataView()
              if (tabletDualPaneTab != 1) {
                Spacer(modifier = Modifier.height(4.dp))
                currentLyricStripView()
                Spacer(modifier = Modifier.height(4.dp))
              } else {
                Spacer(modifier = Modifier.height(4.dp))
                lyricsSourceLineView()
                Spacer(modifier = Modifier.height(4.dp))
              }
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
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f),
            shape = sidePanelShape,
          ) {
            DualPaneSidePanel(
              viewModel = viewModel,
              queueState = queueState,
              selectedTab = tabletDualPaneTab,
              onTabSelected = { tabletDualPaneTab = it },
              onTrackRemoved = { removed -> pendingQueueUndo = removed },
            )
          }
        }
      } else if (isPortrait) {
        if (showInPlaceLyrics) {
          Column(
            modifier =
              Modifier
                .fillMaxSize()
                .clickable(
                  enabled = true,
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                ) { resetInactivityTimer() },
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            androidx.compose.animation.AnimatedVisibility(
              visible = !isLyricsFullscreen,
              enter =
                fadeIn(animationSpec = tween(300)) +
                  androidx.compose.animation.expandVertically(animationSpec = tween(300)),
              exit =
                fadeOut(animationSpec = tween(300)) +
                  androidx.compose.animation.shrinkVertically(animationSpec = tween(300)),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().then(headerContentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                headerBar()
              }
            }

            centerArtworkView(Modifier.weight(1f).fillMaxWidth())

            androidx.compose.animation.AnimatedVisibility(
              visible = !isLyricsFullscreen,
              enter =
                fadeIn(animationSpec = tween(300)) +
                  androidx.compose.animation.expandVertically(animationSpec = tween(300)),
              exit =
                fadeOut(animationSpec = tween(300)) +
                  androidx.compose.animation.shrinkVertically(animationSpec = tween(300)),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = controlsSidePadding),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Spacer(modifier = Modifier.height(4.dp))
                trackMetadataView()
                Spacer(modifier = Modifier.height(6.dp))
                lyricsSourceLineView()
                Spacer(modifier = Modifier.height(4.dp))
                seekbarView()
                Spacer(modifier = Modifier.height(22.dp))
                playbackControlsRow()
                Spacer(modifier = Modifier.height(18.dp))
                bottomActionRow()
              }
            }
          }
        } else {
          // Integrated scrollable portrait player + active Queue directly beneath it (single LazyColumn).
          val canReorderQueue = !queueState.isM3u && queueState.items.size > 1
          val currentQueueEntryId = queueState.currentItem?.queueEntryId
          var dragPreviewItems by remember { mutableStateOf<List<PlaybackItem>?>(null) }
          var draggedEntryId by remember { mutableLongStateOf(-1L) }
          var dragTargetQueueIndex by remember { mutableIntStateOf(-1) }
          val reorderFeedback = rememberReorderFeedback()

          val queueMembershipKey = remember(queueState.items) { queueState.items.map { it.queueEntryId } }
          LaunchedEffect(queueMembershipKey) {
            if (draggedEntryId == -1L || draggedEntryId !in queueMembershipKey) {
              dragPreviewItems = null
              draggedEntryId = -1L
              dragTargetQueueIndex = -1
            }
          }
          DisposableEffect(Unit) {
            onDispose {
              dragPreviewItems = null
              draggedEntryId = -1L
              dragTargetQueueIndex = -1
            }
          }

          val displayedQueueItems = dragPreviewItems ?: queueState.items

          val reorderablePortraitState =
            rememberReorderableLazyListState(portraitQueueListState) { from, to ->
              if (!canReorderQueue) return@rememberReorderableLazyListState
              val fromQueue = from.index - INTEGRATED_QUEUE_HEADER_COUNT
              val toQueue = to.index - INTEGRATED_QUEUE_HEADER_COUNT
              val working = (dragPreviewItems ?: queueState.items)
              if (fromQueue !in working.indices || toQueue !in working.indices) return@rememberReorderableLazyListState
              if (draggedEntryId == -1L) {
                draggedEntryId = working[fromQueue].queueEntryId
              }
              dragTargetQueueIndex = toQueue
              dragPreviewItems =
                working.toMutableList().apply {
                  add(toQueue, removeAt(fromQueue))
                }
              reorderFeedback.move(fromQueue, toQueue)
            }

          LazyColumn(
            state = portraitQueueListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item(key = INTEGRATED_PLAYER_HERO_KEY, contentType = "player_hero") {
              Column(
                modifier =
                  Modifier
                    .fillParentMaxHeight()
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  headerBar()
                  Spacer(modifier = Modifier.height(16.dp))
                }

                centerArtworkView(Modifier.weight(1f).fillMaxWidth())

                Column(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Spacer(modifier = Modifier.height(4.dp))
                  trackMetadataView()
                  Spacer(modifier = Modifier.height(6.dp))
                  currentLyricStripView()
                  Spacer(modifier = Modifier.height(4.dp))
                  seekbarView()
                  Spacer(modifier = Modifier.height(22.dp))
                  playbackControlsRow()
                  Spacer(modifier = Modifier.height(16.dp))
                  bottomActionRow()
                  if (displayedQueueItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                      modifier =
                        Modifier
                          .clip(CircleShape)
                          .clickable {
                            actionHaptics.tick()
                            coroutineScope.launch { portraitQueueListState.animateScrollToItem(1) }
                          }.padding(horizontal = 12.dp, vertical = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Text(
                        text = "Up Next · ${displayedQueueItems.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = frameColors.textSecondary,
                      )
                      Icon(
                        imageVector = Icons.RoundedFilled.ExpandMore,
                        contentDescription = "Scroll to queue",
                        tint = frameColors.textSecondary,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                }
              }
            }

            item(key = INTEGRATED_QUEUE_HEADER_KEY, contentType = "queue_header") {
              Column(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .align(Alignment.CenterHorizontally)
                      .width(36.dp)
                      .height(4.dp)
                      .clip(CircleShape)
                      .background(frameColors.borderSubtle),
                )
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text(
                      text = stringResource(R.string.player_up_next_title),
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = frameColors.textPrimary,
                    )
                    Surface(
                      shape = CircleShape,
                      color = frameColors.selectedCapsule,
                    ) {
                      Text(
                        text = "${displayedQueueItems.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = frameColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                      )
                    }
                  }
                  if (displayedQueueItems.size > 10 && queueState.currentIndex in displayedQueueItems.indices) {
                    Surface(
                      onClick = {
                        val target = (queueState.currentIndex + INTEGRATED_QUEUE_HEADER_COUNT).coerceAtLeast(1)
                        coroutineScope.launch { portraitQueueListState.animateScrollToItem(target) }
                      },
                      shape = CircleShape,
                      color = frameColors.surfacePanel,
                      border = BorderStroke(1.dp, frameColors.borderSubtle),
                    ) {
                      Text(
                        text = "Now playing",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = frameColors.accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                      )
                    }
                  }
                }
              }
            }

            if (displayedQueueItems.isEmpty()) {
              item(key = "__frame_queue_empty__", contentType = "queue_empty") {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "No tracks in queue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = frameColors.textSecondary,
                  )
                }
              }
            } else {
              items(
                count = displayedQueueItems.size,
                key = { index -> displayedQueueItems[index].queueEntryId },
                contentType = { "queue_row" },
              ) { queueIndex ->
                val queueItem = displayedQueueItems[queueIndex]
                val isCurrent = queueItem.queueEntryId == currentQueueEntryId
                val allowRemove = !isCurrent && !queueState.isM3u

                val rowContent: @Composable (ReorderableCollectionItemScope?, Boolean) -> Unit = { dragScope, dragging ->
                  SwipeableSessionQueueRow(
                    item = queueItem,
                    isPlaying = isCurrent,
                    isPlaybackActive = isPlaying,
                    canRemove = allowRemove,
                    onClick = {
                      val liveIndex =
                        PlaybackSession.queue.value.items.indexOfFirst { it.queueEntryId == queueItem.queueEntryId }
                      if (liveIndex >= 0) viewModel.playPlaylistItem(liveIndex)
                    },
                    onRemove = {
                      val removed = PlaybackSession.removeQueueEntry(queueItem.queueEntryId)
                      if (removed != null) {
                        actionHaptics.tick()
                        pendingQueueUndo = removed
                        true
                      } else {
                        false
                      }
                    },
                    dragScope = dragScope,
                    isDragging = dragging,
                    reorderFeedback = reorderFeedback,
                    modifier = Modifier.animateItem(),
                  )
                }

                if (canReorderQueue) {
                  ReorderableItem(
                    reorderablePortraitState,
                    key = queueItem.queueEntryId,
                    animateItemModifier = Modifier,
                  ) { isDragging ->
                    val wasDragging = remember { mutableStateOf(false) }
                    LaunchedEffect(isDragging) {
                      isPortraitQueueDragging = isDragging
                      if (wasDragging.value && !isDragging) {
                        val movedId = draggedEntryId
                        val targetIdx = dragTargetQueueIndex
                        if (movedId != -1L && targetIdx >= 0) {
                          PlaybackSession.moveQueueEntry(movedId, targetIdx)
                        }
                        dragPreviewItems = null
                        draggedEntryId = -1L
                        dragTargetQueueIndex = -1
                      }
                      wasDragging.value = isDragging
                    }
                    rowContent(this, isDragging)
                  }
                } else {
                  rowContent(null, false)
                }
              }
            }
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxSize(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          centerArtworkView(
            Modifier
              .weight(0.42f)
              .fillMaxHeight(),
          )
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
              Box(
                Modifier
                  .weight(0.4f, fill = false)
                  .fillMaxWidth()
                  .height(with(LocalDensity.current) { 36.sp.toDp() }),
                contentAlignment = Alignment.CenterStart,
              ) { currentLyricStripView() }
            }
            seekbarView()
            playbackControlsRow()
            bottomActionRow()
          }
        }
      }

      // Floating Undo pill for queue entry removals (never blocks playback or player controls)
      AnimatedVisibility(
        visible = pendingQueueUndo != null,
        enter =
          if (AppMotion.playerReducedMotion()) {
            fadeIn(tween(0))
          } else {
            slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(160))
          },
        exit =
          if (AppMotion.playerReducedMotion()) {
            fadeOut(tween(0))
          } else {
            slideOutVertically(tween(160)) { it } + fadeOut(tween(120))
          },
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 8.dp, vertical = 12.dp),
      ) {
        pendingQueueUndo?.let { removed ->
          val removedTitle =
            (removed.removedItem.title ?: "Track").stripAudioExtension()
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = frameColors.surfaceElevated,
            border = BorderStroke(1.dp, frameColors.borderSubtle),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Removed \"$removedTitle\"",
                style = MaterialTheme.typography.bodySmall,
                color = frameColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Surface(
                onClick = {
                  PlaybackSession.restoreQueueEntry(removed.removedItem, removed.removedIndex)
                  pendingQueueUndo = null
                  actionHaptics.confirm()
                },
                shape = CircleShape,
                color = frameColors.selectedCapsule,
              ) {
                Text(
                  text = "Undo",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.accent,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  // A sibling of the captured controls: the sheet must never sample its own glass surface.
  if (addToPlaylistDialogOpen && !mediaPath.isNullOrBlank()) {
    val displayTitle =
      remember(lastValidTitle, displayArtist) {
        cleanSongTitle(lastValidTitle, displayArtist)
      }
    val videoForPlaylist =
      remember(mediaPath, displayTitle) {
        Video(
          id = mediaPath.hashCode().toLong(),
          title = displayTitle,
          displayName = displayTitle,
          path = mediaPath,
          uri = Uri.parse(mediaPath),
          duration = duration?.toLong() ?: currentItem?.durationSeconds?.toLong() ?: 0L,
          durationFormatted = "",
          size = 0L,
          sizeFormatted = "",
          dateModified = 0L,
          dateAdded = 0L,
          mimeType = "audio/*",
          bucketId = "",
          bucketDisplayName = "",
          width = 0,
          height = 0,
          fps = 0f,
          resolution = "",
          isAudio = true,
        )
      }

    CompositionLocalProvider(LocalKyantPlayerBackdrop provides sheetBackdrop) {
      AddToPlaylistDialog(
        isOpen = true,
        candidates = listOf(videoForPlaylist).toPlaylistCandidates(),
        onDismiss = { addToPlaylistDialogOpen = false },
        onSuccess = { addToPlaylistDialogOpen = false },
        usePlayerSheet = true,
      )
    }
  }
}

private const val INTEGRATED_PLAYER_HERO_KEY = "__frame_player_hero__"
private const val INTEGRATED_QUEUE_HEADER_KEY = "__frame_queue_header__"
private const val INTEGRATED_QUEUE_HEADER_COUNT = 2

@Composable
private fun DualPaneSidePanel(
  viewModel: PlayerViewModel,
  queueState: PlaybackQueueState,
  selectedTab: Int = 0,
  onTabSelected: (Int) -> Unit = {},
  onTrackRemoved: (PlaybackQueueReducer.QueueRemovalResult) -> Unit = {},
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(16.dp),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      androidx.compose.material3.FilterChip(
        selected = selectedTab == 0,
        onClick = { onTabSelected(0) },
        label = {
          Text(
            text = stringResource(R.string.player_up_next_title),
            fontWeight = FontWeight.Bold,
          )
        },
        border = null,
        shape = RoundedCornerShape(12.dp),
        colors =
          androidx.compose.material3.FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
      )
      androidx.compose.material3.FilterChip(
        selected = selectedTab == 1,
        onClick = { onTabSelected(1) },
        label = { Text(stringResource(R.string.player_lyrics_title), fontWeight = FontWeight.Bold) },
        border = null,
        shape = RoundedCornerShape(12.dp),
        colors =
          androidx.compose.material3.FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
      )
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (selectedTab == 0) {
        UpNextPlaylistContent(
          viewModel = viewModel,
          queueState = queueState,
          onTrackRemoved = onTrackRemoved,
        )
      } else {
        app.gyrolet.mpvrx.ui.player.controls.components.LyricsView(
          viewModel = viewModel,
          showTitleHeader = false,
        )
      }
    }
  }
}

@Composable
private fun UpNextPlaylistContent(
  viewModel: PlayerViewModel,
  queueState: PlaybackQueueState,
  onTrackRemoved: (PlaybackQueueReducer.QueueRemovalResult) -> Unit = {},
) {
  val lazyListState = rememberLazyListState()
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val isPlaybackActive = paused != true
  val canReorder = !queueState.isM3u && queueState.items.size > 1
  val currentEntryId = queueState.currentItem?.queueEntryId

  var dragPreviewItems by remember { mutableStateOf<List<PlaybackItem>?>(null) }
  var draggedEntryId by remember { mutableLongStateOf(-1L) }
  var dragTargetIndex by remember { mutableIntStateOf(-1) }
  val queueMembershipKey = remember(queueState.items) { queueState.items.map { it.queueEntryId } }
  LaunchedEffect(queueMembershipKey) {
    if (draggedEntryId == -1L || draggedEntryId !in queueMembershipKey) {
      dragPreviewItems = null
      draggedEntryId = -1L
      dragTargetIndex = -1
    }
  }
  DisposableEffect(Unit) {
    onDispose {
      dragPreviewItems = null
      draggedEntryId = -1L
      dragTargetIndex = -1
    }
  }
  val displayItems = dragPreviewItems ?: queueState.items

  LaunchedEffect(currentEntryId) {
    val activeIdx = queueState.currentIndex
    if (activeIdx in displayItems.indices) {
      lazyListState.animateScrollToItem(activeIdx)
    }
  }

  val reorderFeedback = rememberReorderFeedback()
  val reorderableLazyListState =
    rememberReorderableLazyListState(lazyListState) { from, to ->
      if (!canReorder) return@rememberReorderableLazyListState
      val working = dragPreviewItems ?: queueState.items
      if (from.index !in working.indices || to.index !in working.indices) return@rememberReorderableLazyListState
      if (draggedEntryId == -1L) {
        draggedEntryId = working[from.index].queueEntryId
      }
      dragTargetIndex = to.index
      dragPreviewItems =
        working.toMutableList().apply {
          add(to.index, removeAt(from.index))
        }
      reorderFeedback.move(from.index, to.index)
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp, start = 4.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Coming up next",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
      ) {
        Text(
          text = "${displayItems.size} tracks",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    if (displayItems.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "No songs in queue",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(
          count = displayItems.size,
          key = { index -> displayItems[index].queueEntryId },
          contentType = { "queue_row" },
        ) { index ->
          val item = displayItems[index]
          val isCurrent = item.queueEntryId == currentEntryId
          val allowRemove = !isCurrent && !queueState.isM3u

          if (canReorder) {
            ReorderableItem(
              reorderableLazyListState,
              key = item.queueEntryId,
              animateItemModifier = Modifier,
            ) { isDragging ->
              val isDraggingPrev = remember { mutableStateOf(false) }
              LaunchedEffect(isDragging) {
                if (isDraggingPrev.value && !isDragging) {
                  val movedId = draggedEntryId
                  val targetIdx = dragTargetIndex
                  if (movedId != -1L && targetIdx >= 0) {
                    PlaybackSession.moveQueueEntry(movedId, targetIdx)
                  }
                  dragPreviewItems = null
                  draggedEntryId = -1L
                  dragTargetIndex = -1
                }
                isDraggingPrev.value = isDragging
              }

              SwipeableSessionQueueRow(
                item = item,
                isPlaying = isCurrent,
                isPlaybackActive = isPlaybackActive,
                canRemove = allowRemove,
                onClick = {
                  val liveIdx = PlaybackSession.queue.value.items.indexOfFirst { it.queueEntryId == item.queueEntryId }
                  if (liveIdx >= 0) viewModel.playPlaylistItem(liveIdx)
                },
                onRemove = {
                  val removed = PlaybackSession.removeQueueEntry(item.queueEntryId)
                  if (removed != null) {
                    onTrackRemoved(removed)
                    true
                  } else {
                    false
                  }
                },
                dragScope = this,
                isDragging = isDragging,
                reorderFeedback = reorderFeedback,
                modifier = Modifier.animateItem(),
              )
            }
          } else {
            SwipeableSessionQueueRow(
              item = item,
              isPlaying = isCurrent,
              isPlaybackActive = isPlaybackActive,
              canRemove = allowRemove,
              onClick = {
                val liveIdx = PlaybackSession.queue.value.items.indexOfFirst { it.queueEntryId == item.queueEntryId }
                if (liveIdx >= 0) viewModel.playPlaylistItem(liveIdx)
              },
              onRemove = {
                val removed = PlaybackSession.removeQueueEntry(item.queueEntryId)
                if (removed != null) {
                  onTrackRemoved(removed)
                  true
                } else {
                  false
                }
              },
              dragScope = null,
              isDragging = false,
              reorderFeedback = null,
              modifier = Modifier.animateItem(),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableSessionQueueRow(
  item: PlaybackItem,
  isPlaying: Boolean,
  isPlaybackActive: Boolean,
  canRemove: Boolean,
  onClick: () -> Unit,
  onRemove: () -> Boolean,
  dragScope: ReorderableCollectionItemScope?,
  isDragging: Boolean,
  reorderFeedback: ReorderFeedback?,
  modifier: Modifier = Modifier,
) {
  if (!canRemove || isDragging) {
    SessionQueueItemRow(
      item = item,
      isPlaying = isPlaying,
      isPlaybackActive = isPlaybackActive,
      onClick = onClick,
      scope = dragScope,
      isDragging = isDragging,
      reorderFeedback = reorderFeedback,
      modifier = modifier,
    )
    return
  }

  val frameColors = FrameTheme.colors
  val latestOnRemove by rememberUpdatedState(onRemove)
  val dismissState =
    rememberSwipeToDismissBoxState(
      confirmValueChange = { target ->
        if (target == SwipeToDismissBoxValue.Settled) {
          false
        } else {
          latestOnRemove()
        }
      },
    )

  SwipeToDismissBox(
    state = dismissState,
    modifier = modifier,
    enableDismissFromStartToEnd = true,
    enableDismissFromEndToStart = true,
    backgroundContent = {
      val align =
        when (dismissState.dismissDirection) {
          SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
          else -> Alignment.CenterEnd
        }
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(frameColors.errorContainer)
            .padding(horizontal = 18.dp),
        contentAlignment = align,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Delete,
          contentDescription = "Remove from queue",
          tint = frameColors.error,
          modifier = Modifier.size(20.dp),
        )
      }
    },
  ) {
    SessionQueueItemRow(
      item = item,
      isPlaying = isPlaying,
      isPlaybackActive = isPlaybackActive,
      onClick = onClick,
      scope = dragScope,
      isDragging = false,
      reorderFeedback = reorderFeedback,
    )
  }
}

@Composable
private fun SessionQueueItemRow(
  item: PlaybackItem,
  isPlaying: Boolean,
  isPlaybackActive: Boolean,
  onClick: () -> Unit,
  scope: ReorderableCollectionItemScope?,
  isDragging: Boolean = false,
  reorderFeedback: ReorderFeedback? = null,
  modifier: Modifier = Modifier,
) {
  val frameColors = FrameTheme.colors
  val bgColor = if (isPlaying) frameColors.selectedCapsule else frameColors.surfacePanel
  val sourcePath = item.originalUri.ifBlank { item.playableUri }
  val artworkUri = item.artworkUri
  val itemCoverArt =
    rememberAudioAlbumArt(
      pathOrUri = sourcePath,
      artworkUri = artworkUri,
    )
  val rawTitle =
    remember(item.title, sourcePath) {
      item.title?.takeIf(String::isNotBlank)
        ?: Uri.parse(sourcePath).lastPathSegment?.substringAfterLast('/')
        ?: "Track"
    }
  val cleanTitle = remember(rawTitle) { rawTitle.stripAudioExtension() }
  val durationText =
    remember(item.durationSeconds) {
      item.durationSeconds?.takeIf { it > 0 }?.let { formatSec(it.toLong()) }.orEmpty()
    }

  Surface(
    onClick = onClick,
    modifier =
      modifier
        .fillMaxWidth()
        .outsideShadow(
          RoundedCornerShape(14.dp),
          radius =
            dragElevation(
              isDragging,
              app.gyrolet.mpvrx.ui.theme.AppMotion
                .playerReducedMotion(),
            ),
        ),
    shape = RoundedCornerShape(14.dp),
    color = bgColor,
    border =
      if (isPlaying) {
        BorderStroke(1.dp, frameColors.accent.copy(alpha = 0.4f))
      } else {
        BorderStroke(1.dp, frameColors.borderSubtle.copy(alpha = 0.5f))
      },
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (scope != null) {
        Icon(
          imageVector = Icons.RoundedFilled.DragHandle,
          contentDescription = "Reorder",
          tint = frameColors.textSecondary,
          modifier =
            with(scope) {
              Modifier
                .size(22.dp)
                .draggableHandle(
                  interactionSource = reorderFeedback?.interactions,
                  onDragStarted = { reorderFeedback?.start() },
                )
            },
        )
        Spacer(modifier = Modifier.width(8.dp))
      }

      Surface(
        modifier = Modifier.size(44.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (isPlaying) frameColors.selectedCapsule else frameColors.surfaceSecondary,
      ) {
        val itemImageBitmap = remember(itemCoverArt) { itemCoverArt?.asImageBitmap() }
        val hasRemoteImage =
          !artworkUri.isNullOrBlank() &&
            (
              artworkUri.startsWith("http://", ignoreCase = true) ||
                artworkUri.startsWith("https://", ignoreCase = true)
            )
        if (itemImageBitmap != null || hasRemoteImage) {
          if (itemImageBitmap != null) {
            Image(
              bitmap = itemImageBitmap,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            RemoteImage(
              url = artworkUri.orEmpty(),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
          if (isPlaying) {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .background(Color.Black.copy(alpha = 0.55f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (isPlaybackActive) Icons.RoundedFilled.Equalizer else Icons.RoundedFilled.Pause,
                contentDescription = null,
                tint = frameColors.accent,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        } else {
          if (isPlaying) {
            Box(
              modifier = Modifier.fillMaxSize(),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (isPlaybackActive) Icons.RoundedFilled.Equalizer else Icons.RoundedFilled.Pause,
                contentDescription = null,
                tint = frameColors.accent,
                modifier = Modifier.size(18.dp),
              )
            }
          } else {
            Box(
              modifier = Modifier.fillMaxSize(),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Audiotrack,
                contentDescription = null,
                tint = frameColors.textSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = cleanTitle,
          style = MaterialTheme.typography.bodyMedium,
          fontFamily = fontFamilyForText(cleanTitle),
          fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
          color = if (isPlaying) frameColors.accent else frameColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val artistText = item.artist?.trim().orEmpty()
        if (artistText.isNotBlank() || durationText.isNotBlank()) {
          val subtitle = listOf(artistText, durationText).filter { it.isNotBlank() }.joinToString(" • ")
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = fontFamilyForText(subtitle),
            color = frameColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioSeekButton(
  forward: Boolean,
  seconds: Int,
  enabled: Boolean,
  modifier: Modifier = Modifier.size(48.dp),
  onClick: () -> Unit,
) {
  val duration = pluralStringResource(R.plurals.seconds, seconds, seconds)
  val label = stringResource(if (forward) R.string.player_seek_forward else R.string.player_seek_backward, duration)
  val tint =
    if (enabled) {
      MaterialTheme.colorScheme.onSurface
    } else {
      MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
    tooltip = { PlainTooltip { Text(label) } },
    state = rememberTooltipState(),
  ) {
    ReactiveIconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
      Icon(
        imageVector = if (forward) Icons.RoundedFilled.FastForward else Icons.RoundedFilled.FastRewind,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(28.dp),
      )
    }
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

@Composable
private fun ExpressiveTransportSideButton(
  onClick: () -> Unit,
  size: Dp,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  active: Boolean = false,
  content: @Composable () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val reducedMotion = AppMotion.playerReducedMotion()
  val cornerSpec = if (reducedMotion) AppMotion.ReducedDp else AppMotion.Spatial.SnappyDp
  val cornerRadius by animateDpAsState(
    targetValue = if (pressed || active) 16.dp else size / 2,
    animationSpec = cornerSpec,
    label = "transportSideCorner",
  )
  val containerColor by animateColorAsState(
    targetValue =
      when {
        // A disabled button dims as a whole, not just its icon.
        !enabled -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.38f)
        active -> MaterialTheme.colorScheme.primaryContainer
        pressed -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
      },
    animationSpec =
      if (reducedMotion) {
        androidx.compose.animation.core
          .snap()
      } else {
        AppMotion.Effect.Color
      },
    label = "transportSideColor",
  )
  val shape = RoundedCornerShape(cornerRadius)

  Surface(
    onClick = onClick,
    shape = shape,
    color = containerColor,
    enabled = enabled,
    interactionSource = interactionSource,
    modifier =
      modifier
        .size(size)
        .appPressFeedback(interactionSource, enabled, pressedScale = 0.90f, reduceMotion = reducedMotion),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      content()
    }
  }
}

@Composable
private fun ExpressivePlayPauseButton(
  isPlaying: Boolean,
  height: Dp,
  compact: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val reducedMotion = AppMotion.playerReducedMotion()
  val cornerSpec = if (reducedMotion) AppMotion.ReducedDp else AppMotion.Spatial.SnappyDp
  val cornerRadius by animateDpAsState(
    targetValue =
      when {
        pressed -> 14.dp
        isPlaying -> if (compact) 18.dp else 22.dp
        else -> height / 2
      },
    animationSpec = cornerSpec,
    label = "playPauseCorner",
  )
  val shape = RoundedCornerShape(cornerRadius)

  Surface(
    onClick = onClick,
    shape = shape,
    color = MaterialTheme.colorScheme.primary,
    shadowElevation = 6.dp,
    interactionSource = interactionSource,
    modifier =
      modifier
        .height(height)
        .appPressFeedback(interactionSource, enabled = true, pressedScale = 0.94f, reduceMotion = reducedMotion),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      content()
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.ExpressiveConnectedBarButton(
  index: Int,
  itemCount: Int,
  height: Dp,
  selected: Boolean,
  onClick: () -> Unit,
  enabled: Boolean = true,
  onLongClick: (() -> Unit)? = null,
  onLongClickLabel: String? = null,
  content: @Composable (Color) -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val reducedMotion = AppMotion.playerReducedMotion()
  val cornerSpec = if (reducedMotion) AppMotion.ReducedDp else AppMotion.Spatial.SnappyDp
  val weightSpec = if (reducedMotion) AppMotion.ReducedAlpha else AppMotion.Spatial.ExpressiveFast
  val startCorner by animateDpAsState(
    targetValue =
      when {
        index == 0 -> if (pressed) 16.dp else height / 2
        pressed || selected -> 14.dp
        else -> 6.dp
      },
    animationSpec = cornerSpec,
    label = "connectedStartCorner",
  )
  val endCorner by animateDpAsState(
    targetValue =
      when {
        index == itemCount - 1 -> if (pressed) 16.dp else height / 2
        pressed || selected -> 14.dp
        else -> 6.dp
      },
    animationSpec = cornerSpec,
    label = "connectedEndCorner",
  )
  val weight by animateFloatAsState(
    targetValue =
      when {
        pressed -> 1.15f
        selected -> 1.06f
        else -> 1f
      },
    animationSpec = weightSpec,
    label = "connectedWeight",
  )
  val containerColor by animateColorAsState(
    targetValue =
      if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
      },
    animationSpec =
      if (reducedMotion) {
        androidx.compose.animation.core
          .snap()
      } else {
        AppMotion.Effect.Color
      },
    label = "connectedContainerColor",
  )
  val contentColor by animateColorAsState(
    targetValue =
      when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      },
    animationSpec =
      if (reducedMotion) {
        androidx.compose.animation.core
          .snap()
      } else {
        AppMotion.Effect.Color
      },
    label = "connectedContentColor",
  )
  val shape =
    RoundedCornerShape(
      topStart = startCorner,
      bottomStart = startCorner,
      topEnd = endCorner,
      bottomEnd = endCorner,
    )

  Box(
    modifier =
      Modifier
        .weight(weight)
        .height(height)
        .appPressFeedback(interactionSource, enabled, pressedScale = 0.92f, reduceMotion = reducedMotion)
        .clip(shape)
        .background(containerColor)
        .then(
          if (onLongClick != null) {
            Modifier.combinedClickable(
              interactionSource = interactionSource,
              indication = ripple(bounded = true),
              enabled = enabled,
              onClick = onClick,
              onLongClick = onLongClick,
              onLongClickLabel = onLongClickLabel,
            )
          } else {
            Modifier.clickable(
              interactionSource = interactionSource,
              indication = ripple(bounded = true),
              enabled = enabled,
              onClick = onClick,
            )
          },
        ),
    contentAlignment = Alignment.Center,
  ) {
    content(contentColor)
  }
}

internal fun cleanSongTitle(
  title: String,
  artist: String?,
): String {
  val titleWithoutExt = title.stripAudioExtension()
  if (!artist.isNullOrBlank() && artist != "Unknown Artist") {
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

private fun String.stripAudioExtension(): String {
  val dotIndex = lastIndexOf('.')
  if (dotIndex <= 0) return this
  val ext = substring(dotIndex + 1)
  return if (ext.length in 2..5 && ext.none { it.isWhitespace() }) substring(0, dotIndex) else this
}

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
