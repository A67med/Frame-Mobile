// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.presentation.components

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.gyrolet.mpvrx.ui.theme.AppConnectedShapeTokens
import app.gyrolet.mpvrx.ui.theme.ConnectedLayout
import app.gyrolet.mpvrx.ui.theme.appDialogEnter
import app.gyrolet.mpvrx.ui.theme.rememberConnectedShape

internal enum class DialogActionEmphasis { None, Primary, Secondary }

internal val LocalDialogActionEmphasis = staticCompositionLocalOf { DialogActionEmphasis.None }

/** Shared expressive shell; callers retain their dismissal, input, focus and action behavior. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppAlertDialog(
  onDismissRequest: () -> Unit,
  confirmButton: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  dismissButton: (@Composable () -> Unit)? = null,
  icon: (@Composable () -> Unit)? = null,
  title: (@Composable () -> Unit)? = null,
  text: (@Composable () -> Unit)? = null,
  shape: Shape = MaterialTheme.shapes.extraLargeIncreased,
  containerColor: Color = AlertDialogDefaults.containerColor,
  iconContentColor: Color = AlertDialogDefaults.iconContentColor,
  titleContentColor: Color = AlertDialogDefaults.titleContentColor,
  textContentColor: Color = AlertDialogDefaults.textContentColor,
  tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
  properties: DialogProperties = DialogProperties(),
  singleRowActions: Boolean = false,
) {
  val colors = com.a67med.frame.theme.FrameTheme.colors
  val video = LocalVideoPanelDismiss.current != null
  val resolvedContainer = colors.surfacePanel
  val maximumHeight = (LocalConfiguration.current.screenHeightDp.dp - 48.dp).coerceAtLeast(120.dp)
  val hasHeader = title != null || icon != null
  BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = modifier, properties = properties) {
    Surface(
      modifier = if (video) Modifier.playerDialogEnter() else Modifier.appDialogEnter(),
      shape = if (video) com.a67med.frame.theme.FrameRadius.PanelShape else com.a67med.frame.theme.FrameRadius.DialogShape,
      color = resolvedContainer,
      border = BorderStroke(1.dp, colors.borderSubtle),
      tonalElevation = 0.dp,
    ) {
      Column(
        modifier = Modifier.widthIn(min = 280.dp, max = if (video) 356.dp else 520.dp).heightIn(max = maximumHeight).padding(if (video) 16.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(if (video) PlayerPanelTokens.inset else 14.dp),
      ) {
        if (hasHeader) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (icon != null) {
              Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(
                  androidx.compose.material3.LocalContentColor provides colors.iconPrimary,
                ) { icon() }
              }
            }
            if (title != null) {
              Box(Modifier.weight(1f).semantics { heading() }) {
                CompositionLocalProvider(
                  androidx.compose.material3.LocalContentColor provides colors.textPrimary,
                ) {
                  ProvideTextStyle(
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                  ) { title() }
                }
              }
            }
          }
        }
        if (text != null) {
          Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            CompositionLocalProvider(
              androidx.compose.material3.LocalContentColor provides colors.textSecondary,
            ) {
              ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
            }
          }
        }
        if (singleRowActions) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (dismissButton != null) {
              CompositionLocalProvider(
                LocalDialogActionEmphasis provides DialogActionEmphasis.Secondary,
              ) { dismissButton() }
            }
            Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.CenterEnd) {
              CompositionLocalProvider(
                LocalDialogActionEmphasis provides DialogActionEmphasis.Primary,
              ) { confirmButton() }
            }
          }
        } else {
          FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (dismissButton != null) {
              CompositionLocalProvider(
                LocalDialogActionEmphasis provides DialogActionEmphasis.Secondary,
              ) { dismissButton() }
            }
            CompositionLocalProvider(
              LocalDialogActionEmphasis provides DialogActionEmphasis.Primary,
            ) { confirmButton() }
          }
        }
      }
    }
  }
}

@Composable
private fun Modifier.playerDialogEnter(): Modifier {
  val reduced = app.gyrolet.mpvrx.ui.theme.AppMotion.shouldReduceMotion()
  val opacity = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  androidx.compose.runtime.LaunchedEffect(Unit) { opacity.animateTo(1f, videoPanelMotion(reduced)) }
  return graphicsLayer { this.alpha = opacity.value }
}
