/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.runtime.Composable
import com.a67med.frame.ui.FrameGeneralSettingsScreen
import kotlinx.serialization.Serializable

/**
 * Legacy Appearance route retained for deep-link / backstack compatibility;
 * delegates directly to [FrameGeneralSettingsScreen].
 */
@Serializable
object AppearancePreferencesScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    FrameGeneralSettingsScreen.Content()
  }
}
