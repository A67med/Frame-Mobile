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
        categoryTextStyle = typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalSpacing = horizontalSpacing,
        verticalSpacing = 2.dp,
        // The 16 dp of the padding, the icon and the same gap as in FrameActionRow.
        iconContainerMinWidth = 54.dp,
        iconColor = frameColors.textSecondary,
        titleColor = frameColors.textPrimary,
        titleTextStyle = typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        summaryColor = frameColors.textSecondary,
        summaryTextStyle = typography.bodySmall,
        dividerHeight = 20.dp,
      ),
    content = content,
  )
}
