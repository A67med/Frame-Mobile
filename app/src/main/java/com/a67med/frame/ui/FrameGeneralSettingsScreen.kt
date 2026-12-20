/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.MediaPlayerWidget
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.theme.FrameColors
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FrameNavIndicatorStyle
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSegmentedControl
import com.a67med.frame.theme.FrameSlider
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.resolveFrameColors
import com.a67med.frame.widget.FrameVideoWidgetUpdater
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/**
 * General settings: Appearance (Frame Black / Material You), Navigation (Bar / Island,
 * scroll-aware behavior, visible tabs), Display scale, and Section Reset.
 */
@Serializable
object FrameGeneralSettingsScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val frameColors = FrameTheme.colors

    val appearancePrefs = koinInject<AppearancePreferences>()
    val framePrefs = koinInject<FramePreferences>()

    val appTheme by appearancePrefs.appTheme.collectAsState()
    val navBarStyle by framePrefs.navBarStyle.collectAsState()
    val navIndicatorStyle by framePrefs.navIndicatorStyle.collectAsState()
    val scrollAwareNav by framePrefs.scrollAwareNavigation.collectAsState()
    val showMusicTab by framePrefs.showMusicTab.collectAsState()
    val showRadarTab by framePrefs.showRadarTab.collectAsState()
    val uiScale by appearancePrefs.appUiScale.collectAsState()

    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var previewDestination by rememberSaveable { mutableStateOf(FrameDestination.HOME) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    fun notifyAppearanceWidgets() {
      FrameVideoWidgetUpdater.requestUpdateAll(context)
      MediaPlayerWidget.requestUpdate(context)
    }

    Scaffold(
      containerColor = frameColors.background,
      contentWindowInsets = WindowInsets(0),
      snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
      topBar = {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FrameIconButton(
            onClick = { backStack.popSafely() },
            icon = Icons.RoundedFilled.ArrowBack,
            contentDescription = "Back",
          )
          Text(
            text = "General",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding =
          PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = 36.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
          ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        // 1. Appearance Mode (Frame, Frame Black, Material You) + Live Preview
        item(key = "appearance_mode") {
          GeneralSectionCard(title = "Appearance") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              val frameBrandPreview =
                remember(context) {
                  resolveFrameColors(context, appTheme = AppTheme.FrameBrand)
                }
              val frameBlackPreview =
                remember(context) {
                  resolveFrameColors(context, appTheme = AppTheme.Frame)
                }
              val materialYouPreview =
                remember(context) {
                  resolveFrameColors(context, appTheme = AppTheme.Dynamic)
                }
              AppearanceModeOptionCard(
                title = "Frame",
                subtitle = "Cinematic slate & amber · Default",
                selected = appTheme == AppTheme.FrameBrand,
                previewColors = frameBrandPreview,
                onClick = {
                  appearancePrefs.appTheme.set(AppTheme.FrameBrand)
                  notifyAppearanceWidgets()
                },
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                AppearanceModeOptionCard(
                  title = "Frame Black",
                  subtitle = "Pure AMOLED black",
                  selected = appTheme == AppTheme.Frame,
                  previewColors = frameBlackPreview,
                  onClick = {
                    appearancePrefs.appTheme.set(AppTheme.Frame)
                    notifyAppearanceWidgets()
                  },
                  modifier = Modifier.weight(1f),
                )
                AppearanceModeOptionCard(
                  title = "Material You",
                  subtitle = if (supportsDynamicColor) "Dynamic accents" else "Fallback accents",
                  selected = appTheme == AppTheme.Dynamic,
                  previewColors = materialYouPreview,
                  onClick = {
                    appearancePrefs.appTheme.set(AppTheme.Dynamic)
                    notifyAppearanceWidgets()
                  },
                  modifier = Modifier.weight(1f),
                )
              }

              // Compact live appearance preview using the currently active Frame tokens
              LiveAppearancePreviewStrip(colors = frameColors)
            }
          }
        }

        // 2. Navigation Style (Standard Bar vs Navigation Island) + Real Interactive Preview
        item(key = "navigation_style") {
          GeneralSectionCard(title = "Navigation") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              FrameSegmentedControl(
                options =
                  listOf(
                    FrameNavBarStyle.STANDARD_BAR to "Navigation Bar",
                    FrameNavBarStyle.NAVIGATION_ISLAND to "Navigation Island",
                  ),
                selected = navBarStyle,
                onSelected = { style -> framePrefs.navBarStyle.set(style) },
              )

              // Real interactive navigation preview using the live FrameBottomNavigation composable
              val previewDestinations =
                remember(showMusicTab, showRadarTab) {
                  FrameDestination.entries.filter { dest ->
                    when (dest) {
                      FrameDestination.MUSIC -> showMusicTab
                      FrameDestination.RADAR -> showRadarTab
                      else -> true
                    }
                  }
                }
              val activePreviewDestination =
                if (previewDestination in previewDestinations) previewDestination else FrameDestination.HOME

              Surface(
                shape = FrameRadius.CardShape,
                color = frameColors.background,
                border = BorderStroke(1.dp, frameColors.borderSubtle),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                  Row(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "Interactive preview",
                      style = MaterialTheme.typography.labelMedium,
                      color = frameColors.textSecondary,
                    )
                    Text(
                      text = activePreviewDestination.label,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = frameColors.accent,
                    )
                  }
                  Box(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .padding(
                          bottom = if (navBarStyle == FrameNavBarStyle.NAVIGATION_ISLAND) 10.dp else 0.dp,
                        ),
                  ) {
                    FrameBottomNavigation(
                      destination = activePreviewDestination,
                      onDestinationSelected = { previewDestination = it },
                      style = navBarStyle,
                      indicatorStyle = navIndicatorStyle,
                      destinations = previewDestinations,
                      inset = false,
                      reportMetrics = false,
                    )
                  }
                }
              }

              // Active Indicator Style customization (independent of Navigation Bar vs Island)
              Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Active indicator style",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = frameColors.textPrimary,
                  )
                  Text(
                    text = navIndicatorStyle.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = frameColors.accent,
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  FrameNavIndicatorStyle.entries.forEach { indicatorOption ->
                    NavIndicatorStyleOptionRow(
                      indicatorStyle = indicatorOption,
                      selected = navIndicatorStyle == indicatorOption,
                      colors = frameColors,
                      onClick = { framePrefs.navIndicatorStyle.set(indicatorOption) },
                    )
                  }
                }
              }
            }

            FrameDivider()

            GeneralSwitchRow(
              title = "Scroll-aware navigation",
              subtitle = "Hide navigation and mini-player while scrolling down",
              checked = scrollAwareNav,
              onCheckedChange = { framePrefs.scrollAwareNavigation.set(it) },
            )

            FrameDivider()

            GeneralSwitchRow(
              title = "Show Music tab",
              subtitle = "Keep the Music library accessible in navigation",
              checked = showMusicTab,
              onCheckedChange = { framePrefs.showMusicTab.set(it) },
            )

            FrameDivider()

            GeneralSwitchRow(
              title = "Show Radar tab",
              subtitle = "Keep Radar discovery accessible in navigation",
              checked = showRadarTab,
              onCheckedChange = { framePrefs.showRadarTab.set(it) },
            )
          }
        }

        // 3. Display & Scale
        item(key = "display_scale") {
          GeneralSectionCard(title = "Display") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Interface scale",
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                  color = frameColors.textPrimary,
                )
                Text(
                  text = "${(uiScale * 100f).roundToInt()}%",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = frameColors.accent,
                )
              }
              Text(
                text = "Adjust text and interface density across Frame",
                style = MaterialTheme.typography.bodySmall,
                color = frameColors.textSecondary,
              )
              FrameSlider(
                value = uiScale.coerceIn(0.85f, 1.15f),
                onValueChange = { raw ->
                  val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.15f)
                  appearancePrefs.appUiScale.set(snapped)
                },
                valueRange = 0.85f..1.15f,
              )
            }
          }
        }

        // 4. Section Reset
        item(key = "general_reset") {
          GeneralSectionCard(title = "Defaults") {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable { showResetDialog = true }
                  .padding(horizontal = 14.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Refresh,
                contentDescription = null,
                tint = frameColors.textSecondary,
                modifier = Modifier.size(20.dp),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Reset General settings",
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                  color = frameColors.textPrimary,
                )
                Text(
                  text = "Restore Frame theme, Navigation Bar, visible tabs and scale",
                  style = MaterialTheme.typography.bodySmall,
                  color = frameColors.textSecondary,
                )
              }
            }
          }
        }
      }
    }

    if (showResetDialog) {
      FrameDialog(
        onDismissRequest = { showResetDialog = false },
        title = "Reset General settings?",
        subtitle =
          "Restores Frame appearance, standard Navigation Bar, scroll-aware navigation off, all navigation tabs, and default interface scale. Your media library, watch history, and API keys are never touched.",
        confirmLabel = "Reset",
        dismissLabel = "Cancel",
        onConfirm = {
          showResetDialog = false
          appearancePrefs.appTheme.set(AppTheme.FrameBrand)
          appearancePrefs.appUiScale.set(0.95f)
          framePrefs.navBarStyle.set(FrameNavBarStyle.STANDARD_BAR)
          framePrefs.navIndicatorStyle.set(FrameNavIndicatorStyle.MOVING_CAPSULE)
          framePrefs.scrollAwareNavigation.set(false)
          framePrefs.showMusicTab.set(true)
          framePrefs.showRadarTab.set(true)
          notifyAppearanceWidgets()
          scope.launch { snackbar.showSnackbar("General settings restored to defaults") }
        },
      )
    }
  }
}

@Composable
private fun AppearanceModeOptionCard(
  title: String,
  subtitle: String,
  selected: Boolean,
  previewColors: FrameColors,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val frameColors = FrameTheme.colors
  val borderColor by animateColorAsState(
    targetValue = if (selected) frameColors.accent else frameColors.borderSubtle,
    label = "appearance_card_border",
  )
  val containerColor by animateColorAsState(
    targetValue = if (selected) frameColors.selectedCapsule else frameColors.surfaceSecondary,
    label = "appearance_card_bg",
  )

  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = FrameRadius.CardShape,
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(previewColors.background)
            .border(1.dp, previewColors.borderSubtle, RoundedCornerShape(10.dp))
            .padding(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxSize(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(width = 34.dp, height = 22.dp)
                .clip(CircleShape)
                .background(previewColors.selectedCapsule),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(previewColors.accent),
            )
          }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .fillMaxWidth(0.8f)
                  .height(5.dp)
                  .clip(CircleShape)
                  .background(previewColors.textPrimary),
            )
            Box(
              modifier =
                Modifier
                  .fillMaxWidth(0.55f)
                  .height(4.dp)
                  .clip(CircleShape)
                  .background(previewColors.textSecondary.copy(alpha = 0.7f)),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = frameColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (selected) {
          Box(
            modifier =
              Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(frameColors.accent),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Check,
              contentDescription = "Selected",
              tint = frameColors.onAccent,
              modifier = Modifier.size(12.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LiveAppearancePreviewStrip(colors: FrameColors) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = colors.background,
    border = BorderStroke(1.dp, colors.borderSubtle),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.selectedCapsule),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Play,
          contentDescription = null,
          tint = colors.accent,
          modifier = Modifier.size(16.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          text = "${colors.appearanceMode.label} Active",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = colors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(3.dp)
              .clip(CircleShape)
              .background(colors.surfacePanel),
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth(0.62f)
                .height(3.dp)
                .clip(CircleShape)
                .background(colors.accent),
          )
        }
      }
      Spacer(Modifier.width(4.dp))
      Surface(
        shape = CircleShape,
        color = colors.selectedCapsule,
      ) {
        Text(
          text = "Live",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = colors.accent,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
internal fun GeneralSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  val frameColors = FrameTheme.colors
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = title,
      modifier = Modifier.padding(start = 4.dp),
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = frameColors.textSecondary,
    )
    Surface(
      shape = FrameRadius.CardShape,
      color = frameColors.surfacePanel,
      border = BorderStroke(1.dp, frameColors.borderSubtle),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        content()
      }
    }
  }
}

@Composable
internal fun GeneralSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val frameColors = FrameTheme.colors
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
        .padding(horizontal = 14.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = frameColors.textPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
      )
    }
    FrameSwitch(checked = checked, onCheckedChange = null)
  }
}

@Composable
private fun NavIndicatorStyleOptionRow(
  indicatorStyle: FrameNavIndicatorStyle,
  selected: Boolean,
  colors: FrameColors,
  onClick: () -> Unit,
) {
  val borderColor by animateColorAsState(
    targetValue = if (selected) colors.accent else colors.borderSubtle,
    label = "nav_indicator_border",
  )
  val containerColor by animateColorAsState(
    targetValue = if (selected) colors.selectedCapsule else colors.surfaceSecondary,
    label = "nav_indicator_bg",
  )

  Surface(
    onClick = onClick,
    shape = FrameRadius.CardShape,
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      NavIndicatorMiniPreview(
        indicatorStyle = indicatorStyle,
        colors = colors,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = indicatorStyle.label,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = indicatorStyle.subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = colors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (selected) {
        Box(
          modifier =
            Modifier
              .size(20.dp)
              .clip(CircleShape)
              .background(colors.accent),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Check,
            contentDescription = "Selected",
            tint = colors.onAccent,
            modifier = Modifier.size(12.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun NavIndicatorMiniPreview(
  indicatorStyle: FrameNavIndicatorStyle,
  colors: FrameColors,
) {
  val previewTabs =
    remember {
      listOf(
        FrameDestination.HOME,
        FrameDestination.LIBRARY,
        FrameDestination.SETTINGS,
      )
    }
  val activeTint =
    if (indicatorStyle == FrameNavIndicatorStyle.ICON_HIGHLIGHT) colors.accent else colors.iconActive
  val inactiveTint =
    if (indicatorStyle == FrameNavIndicatorStyle.MOVING_CAPSULE) colors.iconInactive.copy(alpha = 0.72f) else colors.textSecondary

  Row(
    modifier =
      Modifier
        .width(96.dp)
        .height(38.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(colors.background)
        .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
        .padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    previewTabs.forEachIndexed { idx, tab ->
      val isActive = idx == 1
      Box(
        modifier = Modifier.weight(1f).height(34.dp),
        contentAlignment = Alignment.Center,
      ) {
        if (isActive && indicatorStyle == FrameNavIndicatorStyle.MOVING_CAPSULE) {
          Box(
            modifier =
              Modifier
                .size(width = 28.dp, height = 22.dp)
                .clip(CircleShape)
                .background(colors.navActiveCapsule),
          )
        }
        Icon(
          imageVector = if (isActive) tab.filledIcon else tab.outlineIcon,
          contentDescription = null,
          tint = if (isActive) activeTint else inactiveTint,
          modifier =
            Modifier
              .size(if (isActive && indicatorStyle == FrameNavIndicatorStyle.ICON_HIGHLIGHT) 16.dp else 14.dp)
              .padding(
                bottom =
                  if (indicatorStyle == FrameNavIndicatorStyle.DOT || indicatorStyle == FrameNavIndicatorStyle.UNDERLINE) {
                    2.dp
                  } else {
                    0.dp
                  },
              ),
        )
        if (isActive && indicatorStyle == FrameNavIndicatorStyle.DOT) {
          Box(
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(colors.accent),
          )
        } else if (isActive && indicatorStyle == FrameNavIndicatorStyle.UNDERLINE) {
          Box(
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .size(width = 14.dp, height = 2.dp)
                .clip(CircleShape)
                .background(colors.accent),
          )
        }
      }
    }
  }
}
