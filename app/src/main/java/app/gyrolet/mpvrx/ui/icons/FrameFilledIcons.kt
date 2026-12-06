/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Matching filled vector variants on the 24x24 Lucide icon grid.
 * Used for active navigation destinations and filled toggle states alongside Lucide outlines.
 */

package app.gyrolet.mpvrx.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal object FrameFilledVectors {
  val HouseFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameHouseFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
      ) {
        // Outer house silhouette matching Lucide House (M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z)
        moveTo(10.709f, 2.472f)
        arcTo(2f, 2f, 0f, false, true, 13.291f, 2.472f)
        lineTo(20.291f, 8.472f)
        arcTo(2f, 2f, 0f, false, true, 21f, 10f)
        verticalLineTo(19f)
        arcTo(2f, 2f, 0f, false, true, 19f, 21f)
        horizontalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 3f, 19f)
        verticalLineTo(10f)
        arcTo(2f, 2f, 0f, false, true, 3.709f, 8.472f)
        close()
        // Inner doorway cutout
        moveTo(10f, 13f)
        arcTo(1f, 1f, 0f, false, false, 9f, 14f)
        verticalLineTo(21f)
        horizontalLineTo(15f)
        verticalLineTo(14f)
        arcTo(1f, 1f, 0f, false, false, 14f, 13f)
        close()
      }
    }.build()
  }

  val MusicFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameMusicFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      // Filled note heads + bold clean stems matching Lucide Music
      path(
        fill = SolidColor(Color.Black),
      ) {
        // Left note head centered (6, 18) radius 3.3
        moveTo(9.2f, 18f)
        arcTo(3.2f, 3.2f, 0f, true, true, 2.8f, 18f)
        arcTo(3.2f, 3.2f, 0f, true, true, 9.2f, 18f)
        close()
        // Right note head centered (18, 16) radius 3.3
        moveTo(21.2f, 16f)
        arcTo(3.2f, 3.2f, 0f, true, true, 14.8f, 16f)
        arcTo(3.2f, 3.2f, 0f, true, true, 21.2f, 16f)
        close()
      }
      path(
        fill = SolidColor(Color.Black),
      ) {
        // Top filled beam + stems connecting both notes
        moveTo(7.8f, 5.2f)
        arcTo(1.2f, 1.2f, 0f, false, true, 8.8f, 4.02f)
        lineTo(19.8f, 2.18f)
        arcTo(1.2f, 1.2f, 0f, false, true, 21.2f, 3.36f)
        verticalLineTo(16f)
        horizontalLineTo(19f)
        verticalLineTo(7.4f)
        lineTo(10f, 8.9f)
        verticalLineTo(18f)
        horizontalLineTo(7.8f)
        close()
      }
    }.build()
  }

  val LibraryFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameLibraryFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
      ) {
        // Filled filmstrip matching Lucide Film silhouette (24x24 grid, 2px radius)
        moveTo(5f, 3f)
        horizontalLineTo(19f)
        arcTo(2f, 2f, 0f, false, true, 21f, 5f)
        verticalLineTo(19f)
        arcTo(2f, 2f, 0f, false, true, 19f, 21f)
        horizontalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 3f, 19f)
        verticalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 5f, 3f)
        close()
        // Left sprocket cutouts
        moveTo(5f, 6.2f); horizontalLineTo(7.4f); verticalLineTo(8.6f); horizontalLineTo(5f); close()
        moveTo(5f, 10.8f); horizontalLineTo(7.4f); verticalLineTo(13.2f); horizontalLineTo(5f); close()
        moveTo(5f, 15.4f); horizontalLineTo(7.4f); verticalLineTo(17.8f); horizontalLineTo(5f); close()
        // Right sprocket cutouts
        moveTo(16.6f, 6.2f); horizontalLineTo(19f); verticalLineTo(8.6f); horizontalLineTo(16.6f); close()
        moveTo(16.6f, 10.8f); horizontalLineTo(19f); verticalLineTo(13.2f); horizontalLineTo(16.6f); close()
        moveTo(16.6f, 15.4f); horizontalLineTo(19f); verticalLineTo(17.8f); horizontalLineTo(16.6f); close()
        // Center horizontal frame divider cutout
        moveTo(9.2f, 11.2f); horizontalLineTo(14.8f); verticalLineTo(12.8f); horizontalLineTo(9.2f); close()
      }
    }.build()
  }

  val CompassFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameCompassFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
      ) {
        // Outer circle centered (12, 12) radius 10
        moveTo(22f, 12f)
        arcTo(10f, 10f, 0f, true, true, 2f, 12f)
        arcTo(10f, 10f, 0f, true, true, 22f, 12f)
        close()
        // Inner compass needle diamond cutout matching Lucide Compass
        moveTo(16.24f, 7.76f)
        lineTo(14.12f, 14.12f)
        lineTo(7.76f, 16.24f)
        lineTo(9.88f, 9.88f)
        close()
      }
    }.build()
  }

  val SettingsFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameSettingsFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
      ) {
        // Solid gear silhouette matching Lucide Settings (24x24)
        moveTo(12.22f, 2f)
        horizontalLineTo(11.78f)
        arcTo(2f, 2f, 0f, false, false, 9.78f, 3.7f)
        lineTo(9.62f, 4.74f)
        arcTo(2f, 2f, 0f, false, true, 8.53f, 6.26f)
        lineTo(8.38f, 6.35f)
        arcTo(2f, 2f, 0f, false, true, 6.46f, 6.19f)
        lineTo(5.6f, 5.56f)
        arcTo(2f, 2f, 0f, false, false, 2.86f, 6.01f)
        lineTo(2.64f, 6.39f)
        arcTo(2f, 2f, 0f, false, false, 3.12f, 9.11f)
        lineTo(3.96f, 9.74f)
        arcTo(2f, 2f, 0f, false, true, 4.74f, 11.46f)
        verticalLineTo(12.54f)
        arcTo(2f, 2f, 0f, false, true, 3.96f, 14.26f)
        lineTo(3.12f, 14.89f)
        arcTo(2f, 2f, 0f, false, false, 2.64f, 17.61f)
        lineTo(2.86f, 17.99f)
        arcTo(2f, 2f, 0f, false, false, 5.6f, 18.44f)
        lineTo(6.46f, 17.81f)
        arcTo(2f, 2f, 0f, false, true, 8.38f, 17.65f)
        lineTo(8.53f, 17.74f)
        arcTo(2f, 2f, 0f, false, true, 9.62f, 19.26f)
        lineTo(9.78f, 20.3f)
        arcTo(2f, 2f, 0f, false, false, 11.78f, 22f)
        horizontalLineTo(12.22f)
        arcTo(2f, 2f, 0f, false, false, 14.22f, 20.3f)
        lineTo(14.38f, 19.26f)
        arcTo(2f, 2f, 0f, false, true, 15.47f, 17.74f)
        lineTo(15.62f, 17.65f)
        arcTo(2f, 2f, 0f, false, true, 17.54f, 17.81f)
        lineTo(18.4f, 18.44f)
        arcTo(2f, 2f, 0f, false, false, 21.14f, 17.99f)
        lineTo(21.36f, 17.61f)
        arcTo(2f, 2f, 0f, false, false, 20.88f, 14.89f)
        lineTo(20.04f, 14.26f)
        arcTo(2f, 2f, 0f, false, true, 19.26f, 12.54f)
        verticalLineTo(11.46f)
        arcTo(2f, 2f, 0f, false, true, 20.04f, 9.74f)
        lineTo(20.88f, 9.11f)
        arcTo(2f, 2f, 0f, false, false, 21.36f, 6.39f)
        lineTo(21.14f, 6.01f)
        arcTo(2f, 2f, 0f, false, false, 18.4f, 5.56f)
        lineTo(17.54f, 6.19f)
        arcTo(2f, 2f, 0f, false, true, 15.62f, 6.35f)
        lineTo(15.47f, 6.26f)
        arcTo(2f, 2f, 0f, false, true, 14.38f, 4.74f)
        lineTo(14.22f, 3.7f)
        arcTo(2f, 2f, 0f, false, false, 12.22f, 2f)
        close()
        // Center circle cutout (radius 3.2)
        moveTo(15.2f, 12f)
        arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 12f)
        arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 12f)
        close()
      }
    }.build()
  }

  val PlayFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FramePlayFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(6.8f, 4.4f)
        arcTo(1.6f, 1.6f, 0f, false, true, 9.2f, 3.05f)
        lineTo(19.6f, 9.45f)
        arcTo(1.6f, 1.6f, 0f, false, true, 19.6f, 12.15f)
        lineTo(9.2f, 18.55f)
        arcTo(1.6f, 1.6f, 0f, false, true, 6.8f, 17.2f)
        close()
      }
    }.build()
  }

  val PauseFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FramePauseFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(6f, 4f)
        horizontalLineTo(9.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 11f, 5.5f)
        verticalLineTo(18.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 9.5f, 20f)
        horizontalLineTo(6f)
        arcTo(1.5f, 1.5f, 0f, false, true, 4.5f, 18.5f)
        verticalLineTo(5.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 6f, 4f)
        close()
        moveTo(14.5f, 4f)
        horizontalLineTo(18f)
        arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 5.5f)
        verticalLineTo(18.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 18f, 20f)
        horizontalLineTo(14.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 13f, 18.5f)
        verticalLineTo(5.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 14.5f, 4f)
        close()
      }
    }.build()
  }

  val HeartFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameHeartFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(19f, 14f)
        curveTo(20.49f, 12.54f, 22f, 10.79f, 22f, 8.5f)
        curveTo(22f, 5.42f, 19.58f, 3f, 16.5f, 3f)
        curveTo(14.74f, 3f, 13.5f, 3.5f, 12f, 5f)
        curveTo(10.5f, 3.5f, 9.26f, 3f, 7.5f, 3f)
        curveTo(4.42f, 3f, 2f, 5.42f, 2f, 8.5f)
        curveTo(2f, 10.8f, 3.5f, 12.55f, 5f, 14f)
        lineTo(12f, 21f)
        close()
      }
    }.build()
  }

  val StarFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameStarFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = SolidColor(Color.Black),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.5f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(12f, 2.5f)
        lineTo(14.9f, 8.38f)
        lineTo(21.4f, 9.32f)
        lineTo(16.7f, 13.9f)
        lineTo(17.8f, 20.36f)
        lineTo(12f, 17.3f)
        lineTo(6.2f, 20.36f)
        lineTo(7.3f, 13.9f)
        lineTo(2.6f, 9.32f)
        lineTo(9.1f, 8.38f)
        close()
      }
    }.build()
  }

  val BookmarkFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
      name = "FrameBookmarkFilled",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(6f, 3f)
        horizontalLineTo(18f)
        arcTo(2f, 2f, 0f, false, true, 20f, 5f)
        verticalLineTo(21f)
        lineTo(12f, 17f)
        lineTo(4f, 21f)
        verticalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 6f, 3f)
        close()
      }
    }.build()
  }
}
