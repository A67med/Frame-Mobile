/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.a67med.frame.theme.FrameTheme
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.preferenceTheme

/**
 * Shared visual contract for every preference-backed settings screen.
 *
 * Preference storage remains owned by ComposePreference; this wrapper only supplies Frame's
 * expressive density, hierarchy and semantic colors so individual screens cannot silently drift
 * back to the library defaults.
 */
@Composable
internal fun ProvideExpressivePreferenceLocals(
  horizontalSpacing: Dp = 16.dp,
  content: @Composable () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val typography = MaterialTheme.typography
  ProvidePreferenceLocals(
    theme =
      preferenceTheme(
        categoryPadding = PaddingValues(start = 24.dp, top = 22.dp, end = 24.dp, bottom = 10.dp),
        categoryColor = frameColors.accent,
        categoryTextStyle = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        padding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalSpacing = horizontalSpacing,
        verticalSpacing = 4.dp,
        iconContainerMinWidth = 52.dp,
        iconColor = frameColors.accent,
        titleColor = frameColors.textPrimary,
        titleTextStyle = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        summaryColor = frameColors.textSecondary,
        summaryTextStyle = typography.bodyMedium,
        dividerHeight = 20.dp,
      ),
    content = content,
  )
}
