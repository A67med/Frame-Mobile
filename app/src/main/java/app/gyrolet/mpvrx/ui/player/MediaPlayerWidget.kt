/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package app.gyrolet.mpvrx.ui.player

import android.content.Context
import com.a67med.frame.widget.FrameWidgetProvider
import com.a67med.frame.widget.WidgetFace
import com.a67med.frame.widget.WidgetSize
import com.a67med.frame.widget.musicFaces
import kotlinx.coroutines.flow.Flow

/** Launchers remember the names of these two classes, so they stay in this package. */
class MediaPlayerWidget : FrameWidgetProvider() {
  override fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace> = musicFaces(context, isBar = false)
}

class MediaPlayerPillWidget : FrameWidgetProvider() {
  override fun faces(
    context: Context,
    sizes: List<WidgetSize>,
  ): Flow<WidgetFace> = musicFaces(context, isBar = true)
}
