/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameColors
import com.a67med.frame.theme.FrameDialog
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameNavBarStyle
import com.a67med.frame.theme.FrameNavIndicatorStyle
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSegmentedControl
import com.a67med.frame.theme.FrameSliderRow
import com.a67med.frame.theme.FrameSwitchRow
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.theme.resolveFrameColors
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/** How Frame looks and how you get around in it. */
@Serializable
object FrameGeneralSettingsScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val motion = frameMotion()
    val colors = FrameTheme.colors

    val appearance = koinInject<AppearancePreferences>()
    val preferences = koinInject<FramePreferences>()
    val theme by appearance.appTheme.collectAsState()
    val scale by appearance.appUiScale.collectAsState()
    val bar by preferences.navBarStyle.collectAsState()
    val indicator by preferences.navIndicatorStyle.collectAsState()
    val hidesOnScroll by preferences.scrollAwareNavigation.collectAsState()
    val showsMusic by preferences.showMusicTab.collectAsState()
    val showsRadar by preferences.showRadarTab.collectAsState()
    var isResetting by rememberSaveable { mutableStateOf(false) }

    FrameScreen(title = "Appearance & navigation", onBack = { backStack.popSafely() }, isScrolled = rememberIsScrolled(listState), snackbar = snackbar) { bars ->
      LazyColumn(state = listState, contentPadding = frameListPadding(bars), verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "appearance") {
          FramePanel(title = "Appearance") {
            Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              for ((option, name) in themes) {
                ThemeChoice(
                  name = name,
                  look = remember(context, option) { resolveFrameColors(context, appTheme = option) },
                  isSelected = option == theme,
                  onClick = { appearance.appTheme.set(option) },
                  modifier = Modifier.weight(1f),
                )
              }
            }
            AnimatedContent(theme, transitionSpec = { motion.swap() }, label = "about the theme") { shown ->
              Text(
                when (shown) {
                  AppTheme.FrameBrand -> "Deep slate with amber accents"
                  AppTheme.Frame -> "Pure black with white accents. Saves power on OLED screens."
                  AppTheme.Dynamic ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Black, with accents from your wallpaper." else "Accents from your wallpaper need Android 12. Until then this looks like Frame Black."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
              )
            }
          }
        }

        item(key = "navigation") {
          FramePanel(title = "Navigation") {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              FrameSegmentedControl(
                options = listOf(FrameNavBarStyle.STANDARD_BAR to "Bar", FrameNavBarStyle.NAVIGATION_ISLAND to "Island"),
                selected = bar,
                onSelected = preferences.navBarStyle::set,
              )
              NavigationPreview(bar, indicator, showsMusic, showsRadar)
            }
            Column(Modifier.selectableGroup()) {
              for (option in FrameNavIndicatorStyle.entries) {
                FrameDivider()
                FrameActionRow(
                  title = option.label,
                  subtitle = option.subtitle,
                  isSelected = option == indicator,
                  leading = { IndicatorPicture(option) },
                  onClick = { preferences.navIndicatorStyle.set(option) },
                )
              }
            }
          }
        }

        item(key = "tabs") {
          FramePanel(title = "Tabs") {
            FrameSwitchRow("Music", showsMusic, preferences.showMusicTab::set, icon = FrameDestination.MUSIC.outlineIcon)
            FrameDivider()
            FrameSwitchRow("Radar", showsRadar, preferences.showRadarTab::set, icon = FrameDestination.RADAR.outlineIcon)
            FrameDivider()
            FrameSwitchRow("Hide while scrolling", hidesOnScroll, preferences.scrollAwareNavigation::set, subtitle = "Scrolling down makes room by hiding the tabs and the mini player")
          }
        }

        item(key = "size") {
          FramePanel(title = "Size") {
            FrameSliderRow(
              title = "Interface scale",
              subtitle = "Text and spacing in all of Frame",
              valueText = "${(scale * 100f).roundToInt()}%",
              value = scale.coerceIn(SCALES),
              onValueChange = { appearance.appUiScale.set(((it * 20f).roundToInt() / 20f).coerceIn(SCALES)) },
              valueRange = SCALES,
            )
          }
        }

        item(key = "reset") {
          FramePanel {
            FrameActionRow("Reset this page", { isResetting = true }, subtitle = "Theme, navigation, tabs and scale", icon = Icons.RoundedFilled.Refresh)
          }
        }
      }
    }

    if (isResetting) {
      FrameDialog(
        onDismissRequest = { isResetting = false },
        title = "Reset appearance and navigation?",
        subtitle = "Brings back the Frame theme, the navigation bar with all tabs and the normal scale. Everything else stays as it is.",
        confirmLabel = "Reset",
        onConfirm = {
          isResetting = false
          listOf(
            appearance.appTheme,
            appearance.appUiScale,
            preferences.navBarStyle,
            preferences.navIndicatorStyle,
            preferences.scrollAwareNavigation,
            preferences.showMusicTab,
            preferences.showRadarTab,
          ).forEach { it.delete() }
          scope.launch { snackbar.say("Appearance and navigation are back to normal") }
        },
      )
    }
  }

  private val themes = listOf(AppTheme.FrameBrand to "Frame", AppTheme.Frame to "Frame Black", AppTheme.Dynamic to "Material You")
  private val SCALES = 0.85f..1.15f
}

/** A theme as a small screen in its own colours. */
@Composable
private fun ThemeChoice(
  name: String,
  look: FrameColors,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val ring by animateColorAsState(if (isSelected) colors.accent else colors.borderSubtle, frameMotion().fade(), label = "ring")
  Column(
    modifier.clip(FrameRadius.CardShape).selectable(isSelected, role = Role.RadioButton, onClick = onClick).padding(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box {
      Column(
        Modifier
          .width(82.dp)
          .aspectRatio(0.68f)
          .border(if (isSelected) 2.dp else 1.dp, ring, ScreenShape)
          .padding(4.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(look.background)
          .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(PieceShape).background(look.surfaceElevated)) {
          Box(Modifier.align(Alignment.BottomStart).padding(5.dp).size(width = 20.dp, height = 7.dp).clip(CircleShape).background(look.accent))
        }
        Box(Modifier.size(width = 30.dp, height = 4.dp).clip(CircleShape).background(look.textPrimary))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          repeat(3) { Box(Modifier.weight(1f).height(22.dp).clip(PieceShape).background(look.surfacePanel)) }
        }
        Row(
          Modifier.fillMaxWidth().height(11.dp).clip(CircleShape).background(look.surfaceSecondary).padding(horizontal = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(4) { Box(Modifier.size(5.dp).clip(CircleShape).background(if (it == 0) look.accent else look.textTertiary)) }
        }
      }
      if (isSelected) SelectionMark(selected = true, modifier = Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-7).dp))
    }
    Text(
      name,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
      color = if (isSelected) colors.textPrimary else colors.textSecondary,
      textAlign = TextAlign.Center,
    )
  }
}

/** The navigation as it is set, to try out. Screen readers skip it: the real one is on every tab. */
@Composable
private fun NavigationPreview(
  bar: FrameNavBarStyle,
  indicator: FrameNavIndicatorStyle,
  showsMusic: Boolean,
  showsRadar: Boolean,
) {
  val colors = FrameTheme.colors
  var chosen by rememberSaveable { mutableStateOf(FrameDestination.HOME) }
  val destinations =
    remember(showsMusic, showsRadar) {
      FrameDestination.entries.filter { (it != FrameDestination.MUSIC || showsMusic) && (it != FrameDestination.RADAR || showsRadar) }
    }
  val isIsland = bar == FrameNavBarStyle.NAVIGATION_ISLAND
  Box(
    Modifier
      .fillMaxWidth()
      .clip(FrameRadius.CardShape)
      .background(colors.background)
      .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
      .padding(top = if (isIsland) 14.dp else 18.dp, bottom = if (isIsland) 14.dp else 0.dp)
      .clearAndSetSemantics {},
  ) {
    FrameBottomNavigation(
      destination = if (chosen in destinations) chosen else FrameDestination.HOME,
      onDestinationSelected = { chosen = it },
      style = bar,
      indicatorStyle = indicator,
      destinations = destinations,
      inset = false,
      reportMetrics = false,
    )
  }
}

/** Three tabs with the middle one marked in this style. */
@Composable
private fun IndicatorPicture(style: FrameNavIndicatorStyle) {
  val colors = FrameTheme.colors
  Row(
    Modifier.width(92.dp).height(36.dp).clip(FrameRadius.CardShape).background(colors.background).padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    for (tab in listOf(FrameDestination.HOME, FrameDestination.LIBRARY, FrameDestination.SETTINGS)) {
      val isActive = tab == FrameDestination.LIBRARY
      Box(Modifier.weight(1f).height(32.dp), contentAlignment = Alignment.Center) {
        if (isActive) {
          when (style) {
            FrameNavIndicatorStyle.MOVING_CAPSULE -> Box(Modifier.size(width = 28.dp, height = 22.dp).clip(CircleShape).background(colors.navActiveCapsule))
            FrameNavIndicatorStyle.DOT -> Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(colors.accent))
            FrameNavIndicatorStyle.UNDERLINE -> Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(width = 14.dp, height = 2.dp).clip(CircleShape).background(colors.accent))
            FrameNavIndicatorStyle.ICON_HIGHLIGHT, FrameNavIndicatorStyle.MINIMAL -> Unit
          }
        }
        Icon(
          if (isActive) tab.filledIcon else tab.outlineIcon,
          contentDescription = null,
          tint =
            when {
              !isActive -> colors.iconInactive
              style == FrameNavIndicatorStyle.ICON_HIGHLIGHT -> colors.accent
              else -> colors.iconActive
            },
          modifier = Modifier.size(if (isActive && style == FrameNavIndicatorStyle.ICON_HIGHLIGHT) 17.dp else 14.dp),
        )
      }
    }
  }
}

private val ScreenShape = RoundedCornerShape(15.dp)
private val PieceShape = RoundedCornerShape(4.dp)
