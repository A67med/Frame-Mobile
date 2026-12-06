/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.liquidglass.connectedGlassRim
import app.gyrolet.mpvrx.ui.liquidglass.drawShapeTint
import app.gyrolet.mpvrx.ui.liquidglass.liquidGlassEffects
import app.gyrolet.mpvrx.ui.liquidglass.outsideShadow
import app.gyrolet.mpvrx.ui.liquidglass.rememberLiquidGlassSettings
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalAppBackgroundBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import org.koin.compose.koinInject

typealias LiquidGlassBackdrop = LayerBackdrop

internal val LocalLiquidGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop = rememberLayerBackdrop()

fun Modifier.captureLiquidGlassBackdrop(
  backdrop: LiquidGlassBackdrop?,
  enabled: Boolean = true,
): Modifier = if (enabled && backdrop != null) layerBackdrop(backdrop) else this

/**
 * What a floating glass bar refracts: the app background captured at the top level (wallpaper and
 * animated background) with the screen layer [content] drawn over it. Screens turn transparent over
 * a wallpaper, so [content] alone leaves holes where the sharp content under the bar shows through
 * the glass. A bar can't sample one window-wide layer instead: it would be recording itself.
 * Returns null when [content] is null, which is how callers turn glass off.
 */
@Composable
fun rememberSceneGlassBackdrop(content: Backdrop?): Backdrop? {
  val background = LocalAppBackgroundBackdrop.current
  return when {
    content == null -> null
    background == null -> content
    else -> rememberCombinedBackdrop(background, content)
  }
}

@Composable
fun ProvideLiquidGlassBackdrop(
  backdrop: Backdrop,
  enabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(
    LocalLiquidGlassBackdrop provides backdrop.takeIf { enabled },
    content = content,
  )
}

enum class LiquidGlassStyle {
  MiniPlayer,
  Navigation,
}

/**
 * Kyant-backed liquid glass surface shared by mini players and floating action bars. It refracts
 * [backdrop] over the app background (see [rememberSceneGlassBackdrop]).
 */
@Composable
fun LiquidGlassSurface(
  shape: Shape,
  modifier: Modifier = Modifier,
  style: LiquidGlassStyle = LiquidGlassStyle.Navigation,
  glassColor: Color,
  fallbackColor: Color,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
  glowStrength: Float = 1f,
  cornerRadius: Dp? = null,
  connectionProgress: Float = 0f,
  content: @Composable BoxScope.() -> Unit,
) {
  val frameColors = com.a67med.frame.theme.FrameTheme.colors
  val opaqueSurface =
    if (fallbackColor.alpha < 0.99f) frameColors.surfacePanel else fallbackColor
  val surfaceModifier =
    modifier
      .clip(shape)
      .background(opaqueSurface)

  CompositionLocalProvider(LocalContentColor provides contentColor) {
    Box(modifier = surfaceModifier, content = content)
  }
}
