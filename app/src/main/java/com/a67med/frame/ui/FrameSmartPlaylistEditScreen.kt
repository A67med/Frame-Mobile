/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicSong
import com.a67med.frame.music.SmartOrder
import com.a67med.frame.music.SmartPlaylist
import com.a67med.frame.music.SmartPlaylists
import com.a67med.frame.music.SongRuleChoices
import com.a67med.frame.music.SongRules
import com.a67med.frame.music.facts
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.util.UUID

/**
 * Makes a smart playlist, or changes one. The songs it would hold are counted while the rules are chosen,
 * so there is no surprise after saving.
 */
@Serializable
data class FrameSmartPlaylistEditScreen(
  /** The playlist to change. Null for a new one. */
  val id: String? = null,
  /** Starts with the rules of this playlist. */
  val copyOf: String? = null,
  /** Starts with these rules, in their stored form. */
  val rules: String = "",
) : Screen {
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val feed = koinInject<FrameMusicFeed>()
    val preferences = koinInject<FramePreferences>()
    val library by koinInject<MusicLibraryStore>().library.collectAsState()
    val history by feed.history.collectAsState()
    val scroll = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scroll.value > 8 } }
    val known = library
    FrameScreen(
      title = if (id == null) "New smart playlist" else "Edit smart playlist",
      onBack = { backStack.popSafely() },
      isScrolled = isScrolled,
    ) { bars ->
      if (known == null) return@FrameScreen
      val start =
        remember {
          val source = (id ?: copyOf)?.let { SmartPlaylists.find(it, SmartPlaylists.decode(preferences.smartPlaylists.get()), known) }
          when {
            source == null -> SmartPlaylist("", "", SongRules.decode(rules))
            // The rules name themselves. A list of all songs, such as the newest ones, cannot.
            id == null -> source.copy(id = "", name = if (source.rules.isEmpty) source.name else "")
            else -> source
          }
        }
      var name by rememberSaveable { mutableStateOf(start.name) }
      var storedRules by rememberSaveable { mutableStateOf(start.rules.encode()) }
      var orderName by rememberSaveable { mutableStateOf(start.order.name) }
      var limit by rememberSaveable { mutableStateOf(start.limit) }
      val chosen = remember(storedRules) { SongRules.decode(storedRules) }
      val order = SmartOrder.valueOf(orderName)
      val choices by produceState<SongRuleChoices?>(null, known) { value = withContext(Dispatchers.Default) { SongRuleChoices.of(known) } }
      val suggested = remember(chosen) { SmartPlaylists.suggestedName(chosen) }
      val draft = SmartPlaylist(start.id, name.trim().ifEmpty { suggested }, chosen, order, limit)
      val songs by produceState<List<MusicSong>?>(null, known, history, chosen, order, limit) {
        value = history?.let { played -> withContext(Dispatchers.Default) { draft.songs(known, played, System.currentTimeMillis()) } }
      }

      Column(Modifier.fillMaxSize().padding(top = bars.calculateTopPadding())) {
        Column(
          Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 20.dp),
        ) {
          FrameTextField(
            name,
            { name = it.take(60) },
            placeholder = suggested.ifEmpty { "Name" },
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
          )
          choices?.let { SongRuleGroups(chosen, it) { next -> storedRules = next.encode() } }
          FilterGroup("Order") {
            SmartOrder.entries.forEach { FrameChip(it.label, it == order, { orderName = it.name }) }
          }
          FilterGroup("At most") {
            LIMITS.forEach { count -> FrameChip(if (count == 0) "No limit" else "$count songs", count == limit, { limit = count }) }
          }
        }
        FrameDivider()
        Row(
          Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          MusicCollage(songs.orEmpty(), CoverSize.ROW, Modifier.size(46.dp), icon = Icons.RoundedFilled.AutoAwesome)
          Text(
            songs?.let { if (it.isEmpty()) "No songs match" else it.facts() }.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = FrameTheme.colors.textSecondary,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
          )
          FrameButton(
            enabled = draft.name.isNotEmpty() && (!chosen.isEmpty || limit > 0),
            onClick = {
              feed.save(if (start.id.isEmpty()) draft.copy(id = UUID.randomUUID().toString()) else draft)
              backStack.popSafely()
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) { Text("Save", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        }
      }
    }
  }
}

private val LIMITS = listOf(0, 25, 50, 100, 200)
