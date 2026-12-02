/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.os.Build
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.a67med.frame.theme.*
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.preferences.AppearancePreferencesScreen
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.CustomThemeDefinition
import app.gyrolet.mpvrx.ui.theme.ThemeColorRole
import app.gyrolet.mpvrx.ui.theme.DarkMode
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.theme.FrameThemes
import com.a67med.frame.theme.toCssHex6
import com.a67med.frame.theme.parseHexColor
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private data class StudioState(
  val theme: AppTheme, val mode: DarkMode, val amoled: Boolean, val darkControls: Boolean,
  val custom: String, val selected: String, val presetId: String,
  val radius: Int, val spacing: Float, val heading: Float, val surface: String, val dim: Float,
  val navigation: NavigationStyle,
)

@Serializable
object FrameThemeStudioScreen : Screen {
  @Composable
  override fun Content() {
    val back = LocalBackStack.current
    val appearance = koinInject<AppearancePreferences>()
    val prefs = koinInject<FramePreferences>()
    val state = StudioState(
      appearance.appTheme.collectAsState().value, appearance.darkMode.collectAsState().value,
      appearance.amoledMode.collectAsState().value, appearance.forceDarkPlayerButtonsBackground.collectAsState().value,
      appearance.customTheme.collectAsState().value, appearance.selectedCustomThemeName.collectAsState().value,
      prefs.activeFrameThemeId.collectAsState().value, prefs.cornerRadiusDp.collectAsState().value,
      prefs.spacingScale.collectAsState().value, prefs.headingScale.collectAsState().value,
      prefs.surfaceStyle.collectAsState().value, prefs.backgroundDim.collectAsState().value,
      prefs.navigation.collectAsState().value,
    )
    val undo = remember { mutableStateListOf<StudioState>() }
    val redo = remember { mutableStateListOf<StudioState>() }
    fun apply(next: StudioState, record: Boolean = true) {
      if (state == next) return
      if (record) {
        undo.add(state)
        if (undo.size > 40) undo.removeAt(0)
        redo.clear()
      }
      if (state.theme != next.theme) appearance.appTheme.set(next.theme)
      if (state.mode != next.mode) appearance.darkMode.set(next.mode)
      if (state.amoled != next.amoled) appearance.amoledMode.set(next.amoled)
      if (state.darkControls != next.darkControls) appearance.forceDarkPlayerButtonsBackground.set(next.darkControls)
      if (state.custom != next.custom) appearance.customTheme.set(next.custom)
      if (state.selected != next.selected) appearance.selectedCustomThemeName.set(next.selected)
      if (state.presetId != next.presetId) prefs.activeFrameThemeId.set(next.presetId)
      if (state.radius != next.radius) prefs.cornerRadiusDp.set(next.radius)
      if (state.spacing != next.spacing) prefs.spacingScale.set(next.spacing)
      if (state.heading != next.heading) prefs.headingScale.set(next.heading)
      if (state.dim != next.dim) prefs.backgroundDim.set(next.dim)
      if (state.surface != next.surface) prefs.surfaceStyle.set(next.surface)
      if (state.navigation != next.navigation) prefs.navigation.set(next.navigation.normalized())
    }
    val scheme = MaterialTheme.colorScheme
    val palettes = remember(state.custom) { CustomThemeDefinition.parseCollection(state.custom) }
    val current = palettes.firstOrNull { it.name == state.selected }
    val accent = current?.primaryDark?.toCssHex6() ?: scheme.primary.toCssHex6()
    val canvas = current?.backgroundDark?.toCssHex6() ?: scheme.background.toCssHex6()
    val surface = current?.darkOverrides?.get(ThemeColorRole.Surface)?.toCssHex6() ?: scheme.surfaceContainer.toCssHex6()
    fun palette(a: String = accent, c: String = canvas, s: String = surface) {
      val custom = FrameThemes.defaultTheme().copy(name = "Studio Custom", accentHex = a, canvasHex = c, surfaceHex = s).toCustomThemeDefinition()
      apply(state.copy(selected = custom.name, custom = CustomThemeDefinition.serializeCollection(palettes.filterNot { it.name == custom.name } + custom)))
    }
    val movies = mapOf("frame" to AppTheme.Frame, "project-hail-mary" to AppTheme.ProjectHailMary, "la-la-land" to AppTheme.LaLaLand,
      "dune" to AppTheme.Dune, "doomsday" to AppTheme.Doomsday, "zodiac" to AppTheme.Zodiac)
    Scaffold(topBar = {
      TopAppBar(title = { Text("Theme Studio") }, navigationIcon = {
        IconButton(onClick = { back.popSafely() }) { Icon(Icons.RoundedFilled.ArrowBack, "Back") }
      }, actions = {
        IconButton(enabled = undo.isNotEmpty(), onClick = { redo.add(state); apply(undo.removeAt(undo.lastIndex), false) }) {
          Icon(Icons.RoundedFilled.Restore, "Undo")
        }
        IconButton(enabled = redo.isNotEmpty(), onClick = { undo.add(state); apply(redo.removeAt(redo.lastIndex), false) }) {
          Icon(Icons.RoundedFilled.Refresh, "Redo")
        }
        TextButton(onClick = {
          apply(state.copy(theme = AppTheme.Frame, mode = DarkMode.Dark, amoled = false, selected = "", presetId = "frame",
            radius = 12, spacing = 1f, heading = 1f, surface = "solid", dim = 0.35f, navigation = NavigationStyle(),
            darkControls = appearance.forceDarkPlayerButtonsBackground.defaultValue()))
        }) { Text("Reset") }
      })
    }) { padding ->
      LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
          var tab by rememberSaveable { mutableStateOf(FrameDestination.HOME) }
          val backdrop = if (effectiveMaterial(state.navigation) == IslandMaterial.Solid) null else rememberHazeState()
          Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(state.radius.dp))) {
            Column(Modifier.fillMaxWidth().then(if (backdrop != null) Modifier.hazeSource(backdrop) else Modifier)
              .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerHigh, scheme.secondaryContainer)))
              .padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              FrameMark(Modifier.size(36.dp))
              Text(tab.label, style = MaterialTheme.typography.headlineMedium, color = scheme.onSurface)
              androidx.compose.foundation.layout.Spacer(Modifier.height((state.navigation.height + 16).dp))
            }
            FrameNavigationIsland(tab, { tab = it }, Modifier.align(Alignment.BottomCenter), state.navigation, backdrop, inset = false)
          }
        }
        item {
          Text("Navigation island", style = MaterialTheme.typography.titleLarge)
          NavigationControls(state.navigation) { next, record -> apply(state.copy(navigation = next), record) }
        }
        item {
          Text("Appearance", style = MaterialTheme.typography.titleLarge)
          StudioChoice("Display mode", state.mode, DarkMode.entries, { stringResource(it.titleRes) }) { apply(state.copy(mode = it)) }
          StudioToggle("AMOLED black", state.amoled) { apply(state.copy(amoled = it)) }
          if (Build.VERSION.SDK_INT >= 31) StudioToggle("Material You", state.theme == AppTheme.Dynamic && state.selected.isEmpty()) {
            apply(state.copy(theme = if (it) AppTheme.Dynamic else AppTheme.Frame, selected = ""))
          }
          StudioToggle("Dark player controls", state.darkControls) { apply(state.copy(darkControls = it)) }
        }
        item {
          Text("Cinematic themes", style = MaterialTheme.typography.titleLarge)
          Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FrameThemes.BUILT_IN_PRESETS.forEach { preset ->
              val theme = movies.getValue(preset.id)
              FilterChip(selected = state.theme == theme && state.selected.isBlank(), label = { Text(preset.name) },
                leadingIcon = { Box(Modifier.size(12.dp).background(parseHexColor(preset.accentHex) ?: scheme.primary, CircleShape)) },
                onClick = { apply(state.copy(theme = theme, selected = "", presetId = preset.id, radius = preset.design.radius,
                  spacing = preset.design.density, heading = preset.design.headingScale, surface = preset.design.surface, dim = preset.backgroundDim)) })
            }
          }
          StudioChoice("Theme collection", state.theme, AppTheme.entries.filter { it != AppTheme.Dynamic || Build.VERSION.SDK_INT >= 31 },
            { stringResource(it.titleRes) }) { apply(state.copy(theme = it, selected = "")) }
        }
        item {
          Text("Palette", style = MaterialTheme.typography.titleLarge)
          Swatches("Accent", accent, listOf("#f3ae69", "#f4d66e", "#dfb378", "#9cc9cf", "#e06c75", "#7ea8ff", "#7bd88f", "#c99bff")) { palette(a = it) }
          Swatches("Dark background", canvas, listOf("#0c1217", "#100f26", "#171410", "#080e0b", "#080f13", "#121216", "#000000")) { palette(c = it) }
          Swatches("Dark surfaces", surface, listOf("#151f27", "#212239", "#30271d", "#172923", "#181819", "#000000")) { palette(s = it) }
        }
        item {
          Text("Layout and type", style = MaterialTheme.typography.titleLarge)
          StudioSlider("Poster corners", state.radius, 0..24, "dp") { n,r -> apply(state.copy(radius = n), r) }
          StudioSlider("Spacing", (state.spacing * 100).roundToInt(), 85..120, "%") { n,r -> apply(state.copy(spacing = n / 100f), r) }
          StudioSlider("Headings", (state.heading * 100).roundToInt(), 85..120, "%") { n,r -> apply(state.copy(heading = n / 100f), r) }
          StudioSlider("Backdrop dimming", (state.dim * 100).roundToInt(), 0..85, "%") { n,r -> apply(state.copy(dim = n / 100f), r) }
          StudioChoice("Poster surface", state.surface, listOf("solid", "glass", "gradient"), { it.replaceFirstChar(Char::uppercase) }) { apply(state.copy(surface = it)) }
          TextButton(onClick = { back.navigateTo(AppearancePreferencesScreen) }) { Text("Typography and app fonts") }
        }
      }
    }
  }
}

@Composable
private fun NavigationControls(style: NavigationStyle, change: (NavigationStyle, Boolean) -> Unit) {
  var advanced by rememberSaveable { mutableStateOf(false) }
  StudioChoice("Shape", style.shape, IslandShape.entries, { it.label }) { change(style.copy(shape = it), true) }
  StudioChoice("Material", style.material, IslandMaterial.entries, { it.label }) { change(style.copy(material = it), true) }
  val material = effectiveMaterial(style)
  if (material != style.material) Text("This device uses ${material.label.lowercase()}.", style = MaterialTheme.typography.bodySmall)
  StudioChoice("Active indicator", style.indicator, IslandIndicator.entries, { it.label }) { change(style.copy(indicator = it), true) }
  StudioChoice("Labels", style.labels, IslandLabels.entries, { it.label }) { change(style.copy(labels = it), true) }
  TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide adjustments" else "Adjust size and material") }
  if (advanced) {
    StudioSlider("Height", style.height, 48..80, "dp") { n,r -> change(style.copy(height = n), r) }
    if (style.shape != IslandShape.Edge) StudioSlider("Side margins", style.margin, 0..32, "dp") { n,r -> change(style.copy(margin = n), r) }
    if (style.shape == IslandShape.Rounded) StudioSlider("Corner radius", style.radius, 2..28, "dp") { n,r -> change(style.copy(radius = n), r) }
    if (material != IslandMaterial.Solid) {
      StudioSlider("Glass intensity", style.intensity, 0..100, "%") { n,r -> change(style.copy(intensity = n), r) }
      StudioSlider("Surface opacity", style.opacity, 40..100, "%") { n,r -> change(style.copy(opacity = n), r) }
      StudioSlider("Blur", style.blur, 0..32, "dp") { n,r -> change(style.copy(blur = n), r) }
      StudioSlider("Edge highlight", style.highlight, 0..100, "%") { n,r -> change(style.copy(highlight = n), r) }
    }
  }
}

@Composable
private fun <T> StudioChoice(title: String, value: T, values: List<T>, label: @Composable (T) -> String, select: (T) -> Unit) {
  var open by remember { mutableStateOf(false) }
  Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Box {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label(value), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Icon(Icons.RoundedFilled.KeyboardArrowDown, null, Modifier.size(18.dp))
      }
      DropdownMenu(open, { open = false }) {
        values.forEach { option -> DropdownMenuItem(text = { Text(label(option)) }, onClick = { select(option); open = false }) }
      }
    }
  }
}

@Composable
private fun StudioToggle(title: String, value: Boolean, change: (Boolean) -> Unit) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value, role = Role.Switch, onValueChange = change),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Switch(checked = value, onCheckedChange = null)
  }
}

@Composable
private fun StudioSlider(title: String, value: Int, range: IntRange, unit: String, change: (Int, Boolean) -> Unit) {
  var dragging by remember { mutableStateOf(false) }
  Text("$title · $value$unit", style = MaterialTheme.typography.bodyMedium)
  Slider(value.coerceIn(range).toFloat(), onValueChange = {
    val next = it.roundToInt()
    if (next != value) { change(next, !dragging); dragging = true }
  }, onValueChangeFinished = { dragging = false }, valueRange = range.first.toFloat()..range.last.toFloat(),
    modifier = Modifier.semantics { contentDescription = title })
}

@Composable
private fun Swatches(title: String, active: String, colors: List<String>, change: (String) -> Unit) {
  Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
  Row(Modifier.horizontalScroll(rememberScrollState())) {
    colors.forEach { hex ->
      Box(Modifier.size(48.dp).clickable(onClickLabel = "$title $hex") { change(hex) }
        .semantics { contentDescription = "$title $hex" }.padding(7.dp).clip(CircleShape)
        .background(parseHexColor(hex) ?: MaterialTheme.colorScheme.surface)
        .border(if (hex.equals(active, true)) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape))
    }
  }
}
