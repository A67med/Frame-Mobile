/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.preferences.AppearancePreferencesScreen
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.CustomThemeDefinition
import app.gyrolet.mpvrx.ui.theme.DarkMode
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.data.CustomThemeDao
import com.a67med.frame.data.CustomThemeEntity
import com.a67med.frame.theme.FrameStyleFormat
import com.a67med.frame.theme.FrameStyleTheme
import com.a67med.frame.theme.FrameThemeDesign
import com.a67med.frame.theme.parseHexColor
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private data class ThemeStudioSnapshot(
  val accentHex: String,
  val canvasHex: String,
  val surfaceHex: String,
  val radiusDp: Int,
  val spacingScale: Float,
  val headingScale: Float,
  val surfaceStyle: String,
  val bgDim: Float,
)

/**
 * Mobile-native Frame Theme Studio:
 * - Default Frame cinematic theme + 6 Frame presets + all compatible mpvRx presets
 * - Light, Dark, System, AMOLED pure black, and Material You (Dynamic) modes
 * - Custom accent & surface colors, corner radius, spacing, heading scale, typography, background dim
 * - Live interactive preview, Undo / Redo history, Save / Rename / Duplicate / Delete custom themes
 * - Portable `.framestyle` import & export (compatible with Frame Desktop palette tokens)
 */
@Serializable
object FrameThemeStudioScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val appearancePrefs = koinInject<AppearancePreferences>()
    val framePrefs = koinInject<FramePreferences>()
    val customThemeDao = koinInject<CustomThemeDao>()

    val darkMode by appearancePrefs.darkMode.collectAsState()
    val amoledMode by appearancePrefs.amoledMode.collectAsState()
    val currentAppTheme by appearancePrefs.appTheme.collectAsState()
    val forceDarkPlayerButtons by appearancePrefs.forceDarkPlayerButtonsBackground.collectAsState()
    val cornerRadiusDp by framePrefs.cornerRadiusDp.collectAsState()
    val spacingScale by framePrefs.spacingScale.collectAsState()
    val headingScale by framePrefs.headingScale.collectAsState()
    val surfaceStyle by framePrefs.surfaceStyle.collectAsState()
    val bgDim by framePrefs.backgroundDim.collectAsState()
    val savedCustomThemes by customThemeDao.observeAll().collectAsState(initial = emptyList())

    var draft by remember {
      mutableStateOf(
        ThemeStudioSnapshot(
          accentHex = "#f3ae69",
          canvasHex = "#0c1217",
          surfaceHex = "#151f27",
          radiusDp = cornerRadiusDp,
          spacingScale = spacingScale,
          headingScale = headingScale,
          surfaceStyle = surfaceStyle,
          bgDim = bgDim,
        ),
      )
    }
    val undoStack = remember { mutableStateListOf<ThemeStudioSnapshot>() }
    val redoStack = remember { mutableStateListOf<ThemeStudioSnapshot>() }

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showImportTextDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<CustomThemeEntity?>(null) }

    fun applyDraft(
      next: ThemeStudioSnapshot,
      recordUndo: Boolean = true,
      applyCustomPalette: Boolean = false,
    ) {
      if (recordUndo && next != draft) {
        undoStack.add(draft)
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
      }
      draft = next
      framePrefs.cornerRadiusDp.set(next.radiusDp.coerceIn(0, 24))
      framePrefs.spacingScale.set(next.spacingScale.coerceIn(0.85f, 1.20f))
      framePrefs.headingScale.set(next.headingScale.coerceIn(0.85f, 1.20f))
      framePrefs.surfaceStyle.set(next.surfaceStyle)
      framePrefs.backgroundDim.set(next.bgDim.coerceIn(0f, 1f))
      if (applyCustomPalette) {
        val style = buildFrameStyle("Studio Custom", next)
        val def = style.toCustomThemeDefinition()
        appearancePrefs.customTheme.set(CustomThemeDefinition.serializeCollection(listOf(def)))
        appearancePrefs.selectedCustomThemeName.set(def.name)
      }
    }

    val importFileLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          scope.launch {
            runCatching {
              val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
              val parsed = FrameStyleFormat.parse(raw).getOrThrow()
              customThemeDao.upsert(CustomThemeEntity(parsed.id, parsed.name, FrameStyleFormat.serialize(parsed)))
              val def = parsed.toCustomThemeDefinition()
              appearancePrefs.customTheme.set(CustomThemeDefinition.serializeCollection(listOf(def)))
              appearancePrefs.selectedCustomThemeName.set(def.name)
              applyDraft(
                ThemeStudioSnapshot(
                  accentHex = parsed.accentHex,
                  canvasHex = parsed.canvasHex,
                  surfaceHex = parsed.surfaceHex,
                  radiusDp = parsed.design.radius,
                  spacingScale = parsed.design.density,
                  headingScale = parsed.design.headingScale,
                  surfaceStyle = parsed.design.surface,
                  bgDim = parsed.backgroundDim,
                ),
                recordUndo = true,
              )
              statusBanner = "Imported '${parsed.name}' (.framestyle)"
            }.onFailure { err ->
              statusBanner = "Import failed: ${err.message}"
            }
          }
        }
      }

    val exportFileLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
          scope.launch {
            runCatching {
              val style = buildFrameStyle("Frame Custom", draft)
              val text = FrameStyleFormat.serialize(style)
              context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
              statusBanner = "Exported .framestyle theme cleanly"
            }.onFailure { err ->
              statusBanner = "Export failed: ${err.message}"
            }
          }
        }
      }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Theme Studio") },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
            }
          },
          actions = {
            IconButton(
              onClick = {
                if (undoStack.isNotEmpty()) {
                  val prev = undoStack.removeAt(undoStack.lastIndex)
                  redoStack.add(draft)
                  applyDraft(prev, recordUndo = false, applyCustomPalette = true)
                }
              },
              enabled = undoStack.isNotEmpty(),
            ) {
              Icon(Icons.RoundedFilled.Restore, contentDescription = "Undo")
            }
            IconButton(
              onClick = {
                if (redoStack.isNotEmpty()) {
                  val next = redoStack.removeAt(redoStack.lastIndex)
                  undoStack.add(draft)
                  applyDraft(next, recordUndo = false, applyCustomPalette = true)
                }
              },
              enabled = redoStack.isNotEmpty(),
            ) {
              Icon(Icons.RoundedFilled.Refresh, contentDescription = "Redo")
            }
            TextButton(onClick = {
              appearancePrefs.appTheme.set(AppTheme.Frame)
              appearancePrefs.darkMode.set(DarkMode.Dark)
              appearancePrefs.amoledMode.set(false)
              appearancePrefs.customTheme.set("")
              appearancePrefs.selectedCustomThemeName.set("")
              applyDraft(
                ThemeStudioSnapshot("#f3ae69", "#0c1217", "#151f27", 12, 1.0f, 1.0f, "solid", 0.35f),
                recordUndo = true,
                applyCustomPalette = false,
              )
              statusBanner = "Reset to default Frame theme"
            }) {
              Text("Reset")
            }
          },
        )
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        if (!statusBanner.isNullOrBlank()) {
          item {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Text(
                statusBanner!!,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        // 1. Live Preview Card
        item {
          val previewCanvas = parseHexColor(draft.canvasHex) ?: MaterialTheme.colorScheme.background
          val previewSurface = parseHexColor(draft.surfaceHex) ?: MaterialTheme.colorScheme.surfaceContainerLow
          val previewAccent = parseHexColor(draft.accentHex) ?: MaterialTheme.colorScheme.primary
          Surface(
            shape = RoundedCornerShape(draft.radiusDp.dp),
            color = previewCanvas,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding((16 * draft.spacingScale).dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                "LIVE PREVIEW",
                style = MaterialTheme.typography.labelSmall,
                color = previewAccent,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                "Frame Cinema",
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFFE0E7EB),
                fontWeight = FontWeight.Bold,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                  shape = RoundedCornerShape((draft.radiusDp * 0.8f).dp),
                  color = previewSurface,
                  modifier = Modifier.weight(1f).height(56.dp),
                ) {
                  Box(Modifier.padding(10.dp), contentAlignment = Alignment.CenterStart) {
                    Text("Surface · ${draft.surfaceStyle}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFA9BAC5))
                  }
                }
                Surface(
                  shape = RoundedCornerShape(draft.radiusDp.dp),
                  color = previewAccent,
                  modifier = Modifier.height(40.dp),
                ) {
                  Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Play", style = MaterialTheme.typography.labelLarge, color = Color(0xFF0C1217), fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }

        // 2. Mode & Display
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Display Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DarkMode.entries.forEach { mode ->
                FilterChip(
                  selected = darkMode == mode,
                  onClick = { appearancePrefs.darkMode.set(mode) },
                  label = { Text(stringResource(mode.titleRes)) },
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(Modifier.weight(1f)) {
                Text("AMOLED Pure Black", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("True #000000 dark canvas for OLED displays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(checked = amoledMode, onCheckedChange = { appearancePrefs.amoledMode.set(it) })
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(Modifier.weight(1f)) {
                  Text("Material You (Dynamic Color)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                  Text("Adapt palette from your Android wallpaper", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                  checked = currentAppTheme == AppTheme.Dynamic && appearancePrefs.selectedCustomThemeName.get().isBlank(),
                  onCheckedChange = { enabled ->
                    appearancePrefs.selectedCustomThemeName.set("")
                    appearancePrefs.appTheme.set(if (enabled) AppTheme.Dynamic else AppTheme.Frame)
                  },
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(Modifier.weight(1f)) {
                Text("Dark Player Control Backgrounds", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("Keep player buttons high-contrast in all themes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(checked = forceDarkPlayerButtons, onCheckedChange = { appearancePrefs.forceDarkPlayerButtonsBackground.set(it) })
            }
          }
        }

        // 3. Frame Cinematic Presets
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Frame Cinematic Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              FrameStyleFormat.BUILT_IN_PRESETS.forEach { preset ->
                val appThemeMatch =
                  when (preset.id) {
                    "frame" -> AppTheme.Frame
                    "project-hail-mary" -> AppTheme.ProjectHailMary
                    "la-la-land" -> AppTheme.LaLaLand
                    "dune" -> AppTheme.Dune
                    "doomsday" -> AppTheme.Doomsday
                    "zodiac" -> AppTheme.Zodiac
                    else -> AppTheme.Frame
                  }
                val isSelected = currentAppTheme == appThemeMatch && appearancePrefs.selectedCustomThemeName.get().isBlank()
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = parseHexColor(preset.surfaceHex) ?: MaterialTheme.colorScheme.surfaceContainerLow,
                  border =
                    BorderStroke(
                      if (isSelected) 2.dp else 1.dp,
                      if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    ),
                  modifier =
                    Modifier
                      .width(136.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable {
                        appearancePrefs.selectedCustomThemeName.set("")
                        appearancePrefs.appTheme.set(appThemeMatch)
                        framePrefs.activeFrameThemeId.set(preset.id)
                        applyDraft(
                          ThemeStudioSnapshot(
                            accentHex = preset.accentHex,
                            canvasHex = preset.canvasHex,
                            surfaceHex = preset.surfaceHex,
                            radiusDp = preset.design.radius,
                            spacingScale = preset.design.density,
                            headingScale = preset.design.headingScale,
                            surfaceStyle = preset.design.surface,
                            bgDim = preset.backgroundDim,
                          ),
                          recordUndo = true,
                          applyCustomPalette = false,
                        )
                      },
                ) {
                  Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Box(Modifier.size(16.dp).clip(CircleShape).background(parseHexColor(preset.canvasHex) ?: Color.Black))
                      Box(Modifier.size(16.dp).clip(CircleShape).background(parseHexColor(preset.surfaceHex) ?: Color.DarkGray))
                      Box(Modifier.size(16.dp).clip(CircleShape).background(parseHexColor(preset.accentHex) ?: Color.Yellow))
                    }
                    Text(preset.name, style = MaterialTheme.typography.labelLarge, color = Color(0xFFE0E7EB), maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }

        // 4. Compatible mpvRx Theme Collection
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Classic Theme Collection", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val mpvrxThemes =
              remember {
                AppTheme.entries.filterNot {
                  it in setOf(AppTheme.Frame, AppTheme.ProjectHailMary, AppTheme.LaLaLand, AppTheme.Dune, AppTheme.Doomsday, AppTheme.Zodiac, AppTheme.Dynamic)
                }
              }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              mpvrxThemes.forEach { preset ->
                val selected = currentAppTheme == preset && appearancePrefs.selectedCustomThemeName.get().isBlank()
                FilterChip(
                  selected = selected,
                  onClick = {
                    appearancePrefs.selectedCustomThemeName.set("")
                    appearancePrefs.appTheme.set(preset)
                  },
                  label = { Text(stringResource(preset.titleRes)) },
                )
              }
            }
          }
        }

        // 5. Custom Accent & Surface Swatches
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Custom Accent & Surface", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val accentSwatches = listOf("#f3ae69", "#f4d66e", "#dfb378", "#9cc9cf", "#e06c75", "#7ea8ff", "#7bd88f", "#c99bff")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              accentSwatches.forEach { hex ->
                val color = parseHexColor(hex) ?: Color.Gray
                val isSelected = draft.accentHex.equals(hex, ignoreCase = true)
                Box(
                  modifier =
                    Modifier
                      .size(34.dp)
                      .clip(CircleShape)
                      .background(color)
                      .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) Color.White else Color.Transparent, CircleShape)
                      .clickable { applyDraft(draft.copy(accentHex = hex), applyCustomPalette = true) },
                )
              }
            }
            val canvasSwatches = listOf("#0c1217", "#100f26", "#171410", "#080e0b", "#080f13", "#121216", "#000000")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              canvasSwatches.forEach { hex ->
                val color = parseHexColor(hex) ?: Color.Black
                val isSelected = draft.canvasHex.equals(hex, ignoreCase = true)
                Box(
                  modifier =
                    Modifier
                      .size(34.dp)
                      .clip(CircleShape)
                      .background(color)
                      .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                      .clickable { applyDraft(draft.copy(canvasHex = hex), applyCustomPalette = true) },
                )
              }
            }
          }
        }

        // 6. Geometry, Spacing & Typography Controls
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Geometry & Typography", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Corner Radius: ${draft.radiusDp} dp", style = MaterialTheme.typography.bodySmall)
            Slider(
              value = draft.radiusDp.toFloat(),
              onValueChange = { applyDraft(draft.copy(radiusDp = it.toInt()), recordUndo = false) },
              valueRange = 0f..24f,
            )
            Text("Spacing Density: ${String.format(java.util.Locale.US, "%.2fx", draft.spacingScale)}", style = MaterialTheme.typography.bodySmall)
            Slider(
              value = draft.spacingScale,
              onValueChange = { applyDraft(draft.copy(spacingScale = it), recordUndo = false) },
              valueRange = 0.85f..1.20f,
            )
            Text("Background Dim: ${(draft.bgDim * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            Slider(
              value = draft.bgDim,
              onValueChange = { applyDraft(draft.copy(bgDim = it), recordUndo = false) },
              valueRange = 0f..0.85f,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf("solid" to "Solid", "glass" to "Glass", "gradient" to "Gradient").forEach { (key, label) ->
                FilterChip(
                  selected = draft.surfaceStyle == key,
                  onClick = { applyDraft(draft.copy(surfaceStyle = key)) },
                  label = { Text(label) },
                )
              }
            }
            OutlinedButton(
              onClick = { backStack.navigateTo(AppearancePreferencesScreen) },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Typography & App Font Picker")
            }
          }
        }

        // 7. Save / Import / Export (.framestyle)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Custom Themes & .framestyle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(onClick = { showSaveDialog = true }, modifier = Modifier.weight(1f)) {
                Text("Save Theme")
              }
              FilledTonalButton(onClick = { importFileLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                Text("Import File")
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(onClick = { exportFileLauncher.launch("frame-custom.framestyle") }, modifier = Modifier.weight(1f)) {
                Text("Export .framestyle")
              }
              OutlinedButton(onClick = { showImportTextDialog = true }, modifier = Modifier.weight(1f)) {
                Text("Paste .framestyle")
              }
            }

            savedCustomThemes.forEach { entity ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    entity.name,
                    style = MaterialTheme.typography.titleSmall,
                    modifier =
                      Modifier
                        .weight(1f)
                        .clickable {
                          FrameStyleFormat.parse(entity.framestyleText, entity.id).onSuccess { parsed ->
                            val def = parsed.toCustomThemeDefinition()
                            appearancePrefs.customTheme.set(CustomThemeDefinition.serializeCollection(listOf(def)))
                            appearancePrefs.selectedCustomThemeName.set(def.name)
                            applyDraft(
                              ThemeStudioSnapshot(
                                parsed.accentHex,
                                parsed.canvasHex,
                                parsed.surfaceHex,
                                parsed.design.radius,
                                parsed.design.density,
                                parsed.design.headingScale,
                                parsed.design.surface,
                                parsed.backgroundDim,
                              ),
                              recordUndo = true,
                            )
                            statusBanner = "Applied '${entity.name}'"
                          }
                        },
                  )
                  Row {
                    TextButton(onClick = { renameTarget = entity }) { Text("Rename") }
                    TextButton(onClick = {
                      scope.launch {
                        val copyId = "user:copy-${System.currentTimeMillis().toString(36)}"
                        val copyName = "${entity.name} Copy"
                        val updatedText = entity.framestyleText.replaceFirst(Regex("(?m)^name:.*$"), "name: $copyName")
                        customThemeDao.upsert(CustomThemeEntity(copyId, copyName, updatedText))
                      }
                    }) { Text("Duplicate") }
                    TextButton(onClick = {
                      scope.launch { customThemeDao.delete(entity.id) }
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showSaveDialog) {
      var name by remember { mutableStateOf("") }
      AlertDialog(
        onDismissRequest = { showSaveDialog = false },
        title = { Text("Save Custom Theme") },
        text = {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Theme name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              val trimmed = name.trim()
              if (trimmed.isNotEmpty()) {
                scope.launch {
                  val style = buildFrameStyle(trimmed, draft)
                  customThemeDao.upsert(CustomThemeEntity(style.id, style.name, FrameStyleFormat.serialize(style)))
                  val def = style.toCustomThemeDefinition()
                  appearancePrefs.customTheme.set(CustomThemeDefinition.serializeCollection(listOf(def)))
                  appearancePrefs.selectedCustomThemeName.set(def.name)
                  statusBanner = "Saved theme '${style.name}'"
                  showSaveDialog = false
                }
              }
            },
            enabled = name.isNotBlank(),
          ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") } },
      )
    }

    if (showImportTextDialog) {
      var rawText by remember { mutableStateOf("") }
      AlertDialog(
        onDismissRequest = { showImportTextDialog = false },
        title = { Text("Import .framestyle Text") },
        text = {
          OutlinedTextField(
            value = rawText,
            onValueChange = { rawText = it },
            label = { Text("Paste .framestyle contents") },
            minLines = 6,
            maxLines = 10,
            modifier = Modifier.fillMaxWidth(),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              scope.launch {
                FrameStyleFormat
                  .parse(rawText)
                  .onSuccess { parsed ->
                    customThemeDao.upsert(CustomThemeEntity(parsed.id, parsed.name, FrameStyleFormat.serialize(parsed)))
                    val def = parsed.toCustomThemeDefinition()
                    appearancePrefs.customTheme.set(CustomThemeDefinition.serializeCollection(listOf(def)))
                    appearancePrefs.selectedCustomThemeName.set(def.name)
                    statusBanner = "Imported '${parsed.name}'"
                    showImportTextDialog = false
                  }.onFailure { err ->
                    statusBanner = "Invalid .framestyle: ${err.message}"
                  }
              }
            },
            enabled = rawText.isNotBlank(),
          ) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = { showImportTextDialog = false }) { Text("Cancel") } },
      )
    }

    val renaming = renameTarget
    if (renaming != null) {
      var updatedName by remember(renaming.id) { mutableStateOf(renaming.name) }
      AlertDialog(
        onDismissRequest = { renameTarget = null },
        title = { Text("Rename Theme") },
        text = {
          OutlinedTextField(
            value = updatedName,
            onValueChange = { updatedName = it },
            label = { Text("New name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              val trimmed = updatedName.trim()
              if (trimmed.isNotEmpty()) {
                scope.launch {
                  val newText = renaming.framestyleText.replaceFirst(Regex("(?m)^name:.*$"), "name: $trimmed")
                  customThemeDao.upsert(renaming.copy(name = trimmed, framestyleText = newText, updatedAt = System.currentTimeMillis()))
                  renameTarget = null
                }
              }
            },
            enabled = updatedName.isNotBlank(),
          ) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
      )
    }
  }

  private fun buildFrameStyle(
    name: String,
    snap: ThemeStudioSnapshot,
  ): FrameStyleTheme =
    FrameStyleFormat
      .defaultTheme()
      .copy(
        id = "user:${name.lowercase().replace(Regex("[^a-z0-9]+"), "-")}-${System.currentTimeMillis().toString(36)}",
        name = name,
        canvasHex = snap.canvasHex,
        surfaceHex = snap.surfaceHex,
        accentHex = snap.accentHex,
        accentSoftHex = "${snap.accentHex}2e",
        design = FrameThemeDesign(snap.radiusDp, snap.spacingScale, snap.headingScale, snap.surfaceStyle).normalized(),
        backgroundDim = snap.bgDim,
        isBuiltIn = false,
      )
}

