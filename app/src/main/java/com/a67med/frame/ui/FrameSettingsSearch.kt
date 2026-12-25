/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.preferences.AdvancedPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.AiIntegrationScreen
import app.gyrolet.mpvrx.ui.preferences.AudioPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.DecoderPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.GesturePreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerControlsPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.PlayerPreferencesScreen
import app.gyrolet.mpvrx.ui.preferences.SearchablePreference
import app.gyrolet.mpvrx.ui.preferences.SearchablePreferences
import app.gyrolet.mpvrx.ui.preferences.SettingsSearchNavigation
import app.gyrolet.mpvrx.ui.preferences.SubtitlesPreferencesScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.searchKey
import com.a67med.frame.core.searchWords
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameIconTile
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import kotlinx.serialization.Serializable

private const val MOST_PLAYER_SETTINGS = 24

/** One setting found by a search, whether it belongs to Frame or to its player. */
internal class SettingHit(
  val key: String,
  val title: String,
  val subtitle: String,
  /** Where it is. */
  val section: String,
  val icon: AppIcon,
  private val keywords: List<String>,
  /** Set for Frame's own settings, which can also be switched right in the results. */
  val entry: FrameSettingsCatalogEntry? = null,
  val preference: SearchablePreference? = null,
) {
  /** True when the setting is called like that. A description mentions many other things. */
  fun isNamed(query: String): Boolean {
    val name = searchKey("$title ${keywords.joinToString(" ")}")
    return searchWords(query).let { words -> words.isNotEmpty() && words.all { it in name } }
  }
}

/** Frame's own settings first, then those of the player. */
internal fun findSettings(
  query: String,
  getString: (Int) -> String,
): List<SettingHit> {
  if (query.trim().length < 2) return emptyList()
  val catalog = FrameSettingsSearchCatalog
  val own =
    catalog.search(query).map { entry ->
      // A setting without a picture of its own shows that of the page it is on.
      val icon = entry.icon ?: catalog.entries.firstOrNull { it.action == entry.action && it.icon != null }?.icon
      SettingHit("frame:${entry.id}", entry.title, entry.subtitle, entry.section, icon ?: Icons.RoundedFilled.Tune, entry.keywords, entry = entry)
    }
  val player =
    SearchablePreferences.search(query.trim(), PLAYER_SETTINGS, getString).take(MOST_PLAYER_SETTINGS).mapIndexed { index, result ->
      val preference = result.preference
      SettingHit(
        key = "player:$index:${preference.titleRes ?: preference.title}",
        title = preference.titleRes?.let(getString) ?: preference.title.orEmpty(),
        subtitle = preference.summaryRes?.let(getString) ?: preference.summary.orEmpty(),
        section = preference.category,
        icon = Icons.RoundedFilled.Tune,
        keywords = preference.keywords,
        preference = preference,
      )
    }
  return (own + player).distinctBy { searchKey(it.title) }
}

/** The pages of the player that Settings leads to. */
private val PLAYER_SETTINGS: Set<Screen> =
  setOf(
    PlayerPreferencesScreen,
    DecoderPreferencesScreen,
    AudioPreferencesScreen,
    GesturePreferencesScreen,
    PlayerControlsPreferencesScreen,
    SubtitlesPreferencesScreen,
    AiIntegrationScreen,
    AdvancedPreferencesScreen,
  )

/** A setting in a list of results: it is switched here, or opens where it is. */
@Composable
internal fun SettingHitRow(
  hit: SettingHit,
  controller: FrameSettingsController,
  modifier: Modifier = Modifier,
  /** Called before another page opens. */
  onOpen: () -> Unit = {},
) {
  val colors = FrameTheme.colors
  val backStack = LocalBackStack.current
  val checked = hit.entry?.let { controller.checked(it.action) }
  val open = {
    if (checked == null) onOpen()
    hit.entry?.let { controller.perform(it.action) }
    hit.preference?.let {
      SettingsSearchNavigation.open(it)
      backStack.navigateTo(it.screen)
    }
    Unit
  }
  Row(
    modifier
      .fillMaxWidth()
      .clip(FrameRadius.CardShape)
      .then(if (checked != null) Modifier.toggleable(checked, role = Role.Switch, onValueChange = { open() }) else Modifier.clickable(role = Role.Button, onClick = open))
      .heightIn(min = 60.dp)
      .padding(horizontal = 6.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    FrameIconTile(hit.icon)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(hit.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (hit.subtitle.isNotBlank()) {
        Text(hit.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      Text(hit.section, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (checked != null) {
      FrameSwitch(checked = checked, onCheckedChange = null)
    } else {
      Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
    }
  }
}

/** Search in Settings only. The search on Home finds settings as well, after everything else. */
@Serializable
object FrameSettingsSearchScreen : Screen {
  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val resources = LocalResources.current
    val keyboard = LocalSoftwareKeyboardController.current
    val controller = rememberFrameSettingsController()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val isScrolled = rememberIsScrolled(listState)
    var query by rememberSaveable { mutableStateOf("") }
    val hits = remember(query, resources) { findSettings(query, resources::getString) }

    LaunchedEffect(controller.status) { controller.status?.let { snackbar.say(it) } }
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) keyboard?.hide() }
    FrameSearchPage(
      query = query,
      onQueryChange = { query = it },
      placeholder = "Search settings",
      onBack = { backStack.popSafely() },
      fieldModifier = Modifier.settingsSearchSurfaceTransition(),
      isScrolled = isScrolled,
      snackbar = snackbar,
    ) { bars ->
      LazyColumn(state = listState, contentPadding = frameListPadding(bars, horizontal = 10.dp), modifier = Modifier.fillMaxSize().imePadding()) {
        when {
          query.trim().length < 2 ->
            item(key = "suggestions") {
              Column {
                FrameSectionHeader("Often changed", horizontalPadding = 6.dp)
                FlowRow(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FrameSettingsSearchCatalog.quickSuggestions.forEach { suggestion -> FrameChip(suggestion, selected = false, onClick = { query = suggestion }, role = Role.Button) }
                }
              }
            }
          hits.isEmpty() ->
            item(key = "nothing") {
              FrameEmptyState(
                title = "No such setting",
                message = "Nothing in Settings matches “${query.trim()}”.",
                primaryActionLabel = "Clear search",
                onPrimaryAction = { query = "" },
                icon = Icons.RoundedFilled.SearchOff,
              )
            }
          else -> items(hits, key = { it.key }) { hit -> SettingHitRow(hit, controller, frameItemMotion(), onOpen = { keyboard?.hide() }) }
        }
      }
    }
    FrameSettingsDialogs(controller)
  }
}
