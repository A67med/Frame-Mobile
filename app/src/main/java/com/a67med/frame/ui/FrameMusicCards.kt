/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import com.a67med.frame.core.searchKey
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicCovers
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.hasArtwork
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import org.koin.compose.koinInject
import kotlin.math.PI
import kotlin.math.sin

/** The cover of [song] once it is loaded. What is in memory already is there from the first frame. */
@Composable
internal fun rememberSongCover(
  song: MusicSong?,
  size: CoverSize,
): ImageBitmap? {
  val covers = koinInject<MusicCovers>()
  val revision by covers.revision.collectAsState()
  var cover by remember(song, size, revision) { mutableStateOf(song?.let { covers.peek(it, size) }?.asImageBitmap()) }
  LaunchedEffect(song, size, revision) {
    if (cover == null && song != null && song.hasArtwork) cover = covers.load(song, size)?.asImageBitmap()
  }
  return cover
}

/** A cover with a quiet stand-in for songs that have none. */
@Composable
internal fun MusicCover(
  song: MusicSong?,
  size: CoverSize,
  modifier: Modifier = Modifier,
  shape: Shape = FrameRadius.PosterShape,
  icon: AppIcon = Icons.RoundedFilled.Audiotrack,
  standIn: (@Composable () -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  val cover = rememberSongCover(song, size)
  val shown by animateFloatAsState(if (cover != null) 1f else 0f, frameMotion().fade(), label = "cover")
  Box(modifier.clip(shape).background(colors.surfaceElevated), contentAlignment = Alignment.Center) {
    if (cover == null || shown < 1f) {
      if (standIn != null) {
        standIn()
      } else {
        Icon(icon, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.fillMaxSize(0.38f))
      }
    }
    if (cover != null) {
      Image(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = shown })
    }
  }
}

/** Only the colors of a cover, as the ground of a page. */
@Composable
internal fun SoftCover(
  song: MusicSong?,
  modifier: Modifier = Modifier,
) {
  val cover = rememberSongCover(song, CoverSize.ROW)
  val soft = remember(cover) { cover?.let { softened(it.asAndroidBitmap()).asImageBitmap() } }
  val shown by animateFloatAsState(if (soft != null) 1f else 0f, frameMotion().fade(), label = "softCover")
  if (soft != null) {
    Image(soft, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = modifier.graphicsLayer { alpha = shown })
  }
}

/** Blurs a few pixels instead of the whole picture. This works on every version of Android and costs next to nothing. */
private fun softened(cover: Bitmap): Bitmap {
  val side = 24
  val small = Bitmap.createScaledBitmap(cover, side, side, true).copy(Bitmap.Config.ARGB_8888, true)
  val pixels = IntArray(side * side)
  small.getPixels(pixels, 0, side, 0, 0, side, side)
  repeat(3) { softenPixels(pixels, side) }
  small.setPixels(pixels, 0, side, 0, 0, side, side)
  return small
}

/** Every pixel becomes the average of those around it. The edge repeats itself. */
internal fun softenPixels(
  pixels: IntArray,
  side: Int,
  reach: Int = 2,
) {
  val count = (2 * reach + 1) * (2 * reach + 1)
  val source = pixels.copyOf()
  for (y in 0 until side) {
    for (x in 0 until side) {
      var red = 0
      var green = 0
      var blue = 0
      for (dy in -reach..reach) {
        for (dx in -reach..reach) {
          val pixel = source[(y + dy).coerceIn(0, side - 1) * side + (x + dx).coerceIn(0, side - 1)]
          red += pixel shr 16 and 0xFF
          green += pixel shr 8 and 0xFF
          blue += pixel and 0xFF
        }
      }
      pixels[y * side + x] = 0xFF shl 24 or (red / count shl 16) or (green / count shl 8) or (blue / count)
    }
  }
}

/** Four covers from [songs], or one when they do not have that many different ones. */
@Composable
internal fun MusicCollage(
  songs: List<MusicSong>,
  size: CoverSize,
  modifier: Modifier = Modifier,
  shape: Shape = FrameRadius.PosterShape,
  icon: AppIcon = Icons.RoundedFilled.QueueMusic,
  /** Marks playlists that fill themselves. */
  isAutomatic: Boolean = false,
) {
  val colors = FrameTheme.colors
  val picks = remember(songs) { coversOf(songs) }
  Box(modifier.clip(shape).background(colors.surfaceElevated)) {
    if (picks.size < 4) {
      MusicCover(picks.firstOrNull(), size, Modifier.fillMaxSize(), shape = shape, icon = icon)
    } else {
      Column(Modifier.fillMaxSize()) {
        for (row in 0..1) {
          Row(Modifier.fillMaxWidth().weight(1f)) {
            for (column in 0..1) {
              MusicCover(picks[row * 2 + column], if (size == CoverSize.PAGE) CoverSize.CARD else CoverSize.ROW, Modifier.weight(1f).fillMaxSize(), shape = NoCorners)
            }
          }
        }
      }
    }
    if (isAutomatic) {
      Box(
        Modifier
          .align(Alignment.TopStart)
          .padding(if (size == CoverSize.ROW) 3.dp else 7.dp)
          .size(if (size == CoverSize.ROW) 17.dp else 24.dp)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.62f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.RoundedFilled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (size == CoverSize.ROW) 11.dp else 14.dp))
      }
    }
  }
}

private val NoCorners = androidx.compose.ui.graphics.RectangleShape

/** One song for each of up to four albums, taken in the order of the list. */
internal fun coversOf(songs: List<MusicSong>): List<MusicSong> =
  songs
    .asSequence()
    .filter { it.hasArtwork }
    .distinctBy { if (it.album.isBlank()) it.path else searchKey(it.album) }
    .take(4)
    .toList()

/** Artists are round, everything else is square. Without a cover the initials stand in. */
@Composable
internal fun ArtistCover(
  name: String,
  songs: List<MusicSong>,
  size: CoverSize,
  modifier: Modifier = Modifier,
) {
  MusicCover(
    song = remember(songs) { songs.firstOrNull { it.hasArtwork } },
    size = size,
    modifier = modifier,
    shape = CircleShape,
    standIn = {
      val initials = remember(name) { initialsOf(name) }
      if (initials.isEmpty()) {
        Icon(Icons.RoundedFilled.Person, contentDescription = null, tint = FrameTheme.colors.textTertiary, modifier = Modifier.fillMaxSize(0.38f))
      } else {
        Text(
          initials,
          style = if (size == CoverSize.ROW) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
          fontFamily = fontFamilyForText(initials),
          fontWeight = FontWeight.SemiBold,
          color = FrameTheme.colors.textSecondary,
        )
      }
    },
  )
}

internal fun initialsOf(name: String): String =
  name
    .split(' ', '-', '_')
    .mapNotNull { word -> word.firstOrNull(Char::isLetterOrDigit)?.uppercase() }
    .let { if (it.size > 2) listOf(it.first(), it.last()) else it }
    .joinToString("")

/** Bars that move while a song plays and rest while it is paused. */
@Composable
internal fun PlayingBars(
  isPaused: Boolean,
  modifier: Modifier = Modifier,
  color: Color = FrameTheme.colors.accent,
) {
  val motion = frameMotion()
  val height = animateFloatAsState(if (isPaused) 0.18f else 1f, motion.fade(), label = "barHeight")
  val turn =
    if (isPaused || motion.reduced) {
      null
    } else {
      rememberInfiniteTransition(label = "bars")
        .animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(1_300, easing = LinearEasing)), label = "barTurn")
    }
  Canvas(modifier.clearAndSetSemantics {}) {
    val turned = turn?.value ?: 1f
    val width = size.width / 5f
    for (bar in 0..2) {
      // Whole turns only, so that the movement has no seam.
      val level = 0.62f + 0.38f * sin(turned * (bar % 2 + 1) + bar * 2f)
      val barHeight = (size.height * level * height.value).coerceAtLeast(width)
      drawRoundRect(color, Offset(bar * width * 2f, size.height - barHeight), Size(width, barHeight), CornerRadius(width / 2f))
    }
  }
}

/** A song in a list. The library, albums, playlists, the queue and search results all use this row. */
@Composable
internal fun FrameSongRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  /** Null unless this is the current song: then whether it plays or is paused. */
  isPlaying: Boolean? = null,
  /** Null outside of selecting. */
  isSelected: Boolean? = null,
  dimmed: Boolean = false,
  /** The row is being moved, so nothing behind it may show through. */
  isLifted: Boolean = false,
  coverSize: Dp = 50.dp,
  onLongClick: (() -> Unit)? = null,
  trailing: (@Composable RowScope.() -> Unit)? = null,
  cover: @Composable BoxScope.() -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val interaction = remember { MutableInteractionSource() }
  val ground by animateColorAsState(
    when {
      isLifted -> colors.surfaceElevated
      isSelected == true -> colors.accentContainer
      isPlaying != null -> colors.selectedCapsule
      else -> colors.selectedCapsule.copy(alpha = 0f)
    },
    motion.fade(),
    label = "songGround",
  )
  val primary =
    when {
      isSelected == true -> colors.onAccentContainer
      isPlaying != null -> colors.accent
      dimmed -> colors.textSecondary
      else -> colors.textPrimary
    }
  val secondary = if (isSelected == true) colors.onAccentContainer.copy(alpha = 0.82f) else colors.textSecondary
  Row(
    modifier
      .fillMaxWidth()
      .appPressFeedback(interaction, pressedScale = 0.985f, reduceMotion = motion.reduced)
      .clip(FrameRadius.CardShape)
      .background(ground)
      .combinedClickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) "Actions" else null,
      ).semantics {
        if (isSelected != null) selected = isSelected
        if (isPlaying != null) stateDescription = if (isPlaying) "Playing" else "Paused"
      }.heightIn(min = maxOf(56.dp, coverSize + 12.dp))
      .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(Modifier.size(coverSize).alpha(if (dimmed) 0.45f else 1f), contentAlignment = Alignment.Center, content = cover)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        fontFamily = fontFamilyForText(title),
        fontWeight = FontWeight.Medium,
        color = primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle.isNotBlank()) {
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          fontFamily = fontFamilyForText(subtitle),
          color = secondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (isSelected != null) {
      SelectionMark(isSelected, Modifier.padding(end = 10.dp))
    } else if (trailing != null) {
      trailing()
    }
  }
}

/** The cover inside a [FrameSongRow], with the bars over it when the song is the current one. */
@Composable
internal fun BoxScope.SongRowCover(
  song: MusicSong?,
  isPlaying: Boolean?,
) {
  MusicCover(song, CoverSize.ROW, Modifier.fillMaxSize())
  PlayingOverlay(isPlaying)
}

@Composable
internal fun BoxScope.PlayingOverlay(isPlaying: Boolean?) {
  if (isPlaying == null) return
  Box(
    Modifier.matchParentSize().clip(FrameRadius.PosterShape).background(Color.Black.copy(alpha = 0.55f)),
    contentAlignment = Alignment.Center,
  ) {
    PlayingBars(isPaused = !isPlaying, modifier = Modifier.size(18.dp), color = Color.White)
  }
}

/** The number of a song on its album. The current one shows the bars in its place. */
@Composable
internal fun SongNumber(
  number: Int,
  isPlaying: Boolean?,
) {
  if (isPlaying != null) {
    PlayingBars(isPaused = !isPlaying, modifier = Modifier.size(18.dp))
  } else {
    Text(
      if (number > 0) number.toString() else "–",
      style = MaterialTheme.typography.bodyLarge,
      color = FrameTheme.colors.textSecondary,
      textAlign = TextAlign.Center,
    )
  }
}

/** An album, artist or playlist in a grid or a row that scrolls sideways. */
@Composable
internal fun FrameMusicCard(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  isSelected: Boolean? = null,
  isCentered: Boolean = false,
  sharedElementKey: String? = null,
  onLongClick: (() -> Unit)? = null,
  cover: @Composable (Modifier) -> Unit,
) {
  val colors = FrameTheme.colors
  val motion = frameMotion()
  val interaction = remember { MutableInteractionSource() }
  val align = if (isCentered) TextAlign.Center else TextAlign.Start
  Column(
    modifier
      .appPressFeedback(interaction, pressedScale = 0.965f, reduceMotion = motion.reduced)
      .combinedClickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) "Actions" else null,
      ).then(if (isSelected != null) Modifier.semantics { selected = isSelected } else Modifier),
  ) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).posterSharedElement(sharedElementKey)) {
      cover(Modifier.fillMaxSize())
      if (isSelected != null) {
        val shade by animateColorAsState(
          if (isSelected) colors.accent.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.18f),
          motion.fade(),
          label = "cardShade",
        )
        Box(Modifier.matchParentSize().clip(if (isCentered) CircleShape else FrameRadius.PosterShape).background(shade))
        SelectionMark(isSelected, Modifier.align(Alignment.TopEnd).padding(7.dp))
      }
    }
    Spacer(Modifier.height(8.dp))
    Text(
      title,
      style = MaterialTheme.typography.bodyMedium,
      fontFamily = fontFamilyForText(title),
      fontWeight = FontWeight.Medium,
      color = colors.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = align,
      modifier = Modifier.fillMaxWidth(),
    )
    if (subtitle.isNotBlank()) {
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = fontFamilyForText(subtitle),
        color = colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
