/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.browser.LocalNavigationBarHeight
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalShowSettingsBackArrow
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameSizes
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion

/** Reserves mini-player clearance inside scrolling content, not around the whole page. */
interface ScrollableSettingsScreen : Screen

@Composable
internal fun settingsContentPadding(padding: PaddingValues = PaddingValues(0.dp)): PaddingValues {
  val direction = LocalLayoutDirection.current
  val clearance = if (LocalPlayerSettingsPanel.current) 0.dp else LocalNavigationBarHeight.current
  return PaddingValues(
    start = padding.calculateStartPadding(direction),
    top = padding.calculateTopPadding(),
    end = padding.calculateEndPadding(direction),
    bottom = padding.calculateBottomPadding() + clearance,
  )
}

/** The floating player panel already owns system/keyboard insets; embedded pages need only their content padding. */
@Composable
internal fun settingsContentWindowInsets(): WindowInsets =
  if (LocalPlayerSettingsPanel.current) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets

/** Standard settings-screen top bar; the back arrow follows [LocalShowSettingsBackArrow]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsTopAppBar(
  title: String,
  onBack: () -> Unit,
  titleModifier: Modifier = Modifier,
  onClose: (() -> Unit)? = null,
  windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
  /** What the page is about or the state it is in. */
  subtitle: String? = null,
  actions: @Composable RowScope.() -> Unit = {},
) {
  if (LocalPlayerSettingsPanel.current) return
  val frameColors = FrameTheme.colors
  TopAppBar(
    // The arrow and the title stand where FrameScreen puts them.
    title = {
      Column(Modifier.padding(start = if (onClose == null && LocalShowSettingsBackArrow.current) 10.dp else 0.dp)) {
        Text(
          modifier = titleModifier.semantics { heading() },
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          color = frameColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val motion = frameMotion()
        val shown = remember { arrayOf("") }
        if (subtitle != null) shown[0] = subtitle
        AnimatedVisibility(subtitle != null, enter = motion.expand(), exit = motion.collapse()) {
          Text(
            text = shown[0],
            style = MaterialTheme.typography.bodySmall,
            color = frameColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    navigationIcon = {
      if (onClose == null && LocalShowSettingsBackArrow.current) {
        FrameIconButton(
          onBack,
          Icons.RoundedFilled.ArrowBack,
          stringResource(R.string.back),
          modifier = Modifier.padding(start = 4.dp),
        )
      }
    },
    actions = {
      actions()
      if (onClose != null) {
        IconButton(onClick = onClose) {
          Icon(
            Icons.RoundedFilled.Close,
            contentDescription = stringResource(R.string.ui_close),
            tint = frameColors.textPrimary,
          )
        }
      }
    },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = frameColors.background,
        scrolledContainerColor = frameColors.surfaceSecondary,
        titleContentColor = frameColors.textPrimary,
        navigationIconContentColor = frameColors.textPrimary,
        actionIconContentColor = frameColors.textPrimary,
      ),
    expandedHeight = FrameSizes.TopBarHeight,
    windowInsets = windowInsets,
  )
}

/** A button at the end of a [SettingsTopAppBar]. */
@Composable
internal fun SettingsBarAction(
  icon: AppIcon,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  /** The one thing to do on this page, such as saving. */
  isMain: Boolean = false,
) {
  val colors = FrameTheme.colors
  IconButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    colors =
      IconButtonDefaults.iconButtonColors(
        contentColor = if (isMain) colors.accent else colors.textPrimary,
        disabledContentColor = colors.textTertiary.copy(alpha = 0.5f),
      ),
  ) {
    Icon(icon, contentDescription = contentDescription)
  }
}
