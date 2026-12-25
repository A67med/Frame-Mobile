/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AiPreferences
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.PlayerSheetAction
import app.gyrolet.mpvrx.presentation.components.videoPanelMotion
import app.gyrolet.mpvrx.repository.ai.AiService
import app.gyrolet.mpvrx.repository.wyzie.WyzieLanguages
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import com.a67med.frame.subtitles.SubtitleAdding
import com.a67med.frame.subtitles.SubtitleFinder
import com.a67med.frame.subtitles.SubtitleFit
import com.a67med.frame.subtitles.SubtitleMatch
import com.a67med.frame.subtitles.SubtitleProblem
import com.a67med.frame.subtitles.SubtitleSearchState
import com.a67med.frame.subtitles.languageName
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.frameItemMotion
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Finds subtitles for the video that is playing. */
@Composable
internal fun OnlineSubtitleSearchSheet(
  viewModel: PlayerViewModel,
  onBack: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismissRequest: () -> Unit,
) {
  val finder = viewModel.subtitleFinder
  val languages = koinInject<SubtitlesPreferences>().subtitleSearchLanguages
  var isChoosingLanguages by rememberSaveable { mutableStateOf(false) }
  var languagesBefore by remember { mutableStateOf(languages.get()) }

  fun leaveLanguages() {
    isChoosingLanguages = false
    if (languages.get() != languagesBefore) finder.retry()
  }

  LaunchedEffect(Unit) { viewModel.openSubtitleFinder() }

  PlayerSheet(
    title = if (isChoosingLanguages) "Languages to search" else "Find subtitles",
    leadingIcon = Icons.RoundedFilled.Search,
    onDismissRequest = onDismissRequest,
    onBack = { if (isChoosingLanguages) leaveLanguages() else onBack() },
    actions = {
      if (!isChoosingLanguages) {
        PlayerSheetAction(
          icon = Icons.RoundedFilled.Translate,
          label = "Languages to search",
          onClick = {
            languagesBefore = languages.get()
            isChoosingLanguages = true
          },
        )
      }
    },
  ) {
    Crossfade(
      targetState = isChoosingLanguages,
      animationSpec = videoPanelMotion(AppMotion.playerReducedMotion()),
      label = "search_pages",
    ) { isLanguages ->
      if (isLanguages) SearchLanguagesPage() else ResultsPage(finder, onOpenSettings)
    }
  }
}

@Composable
private fun ResultsPage(
  finder: SubtitleFinder,
  onOpenSettings: () -> Unit,
) {
  val state by finder.state.collectAsState()
  val query = state.query

  Column(Modifier.fillMaxSize()) {
    SearchLine(title = query?.title.orEmpty(), onSearch = finder::search)
    Box(Modifier.fillMaxWidth().height(2.dp)) {
      if (state.isSearching) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = FrameTheme.colors.progressActive, trackColor = FrameTheme.colors.progressTrack)
      }
    }
    LazyColumn(
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentPadding = PlayerPanelTokens.contentPadding,
      verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
    ) {
      if (query != null && query.isEpisode) {
        item(key = "episode") {
          EpisodeLine(season = query.season ?: 1, episode = query.episode ?: 1, onChange = finder::changeEpisode)
        }
      }
      if (state.suggestions.size > 1 || (query?.tmdbId == null && state.suggestions.isNotEmpty())) {
        item(key = "titles") {
          Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
            state.suggestions.forEach { title ->
              SidePanelFilterCapsule(
                label = listOfNotNull(title.title, title.year).joinToString(" · "),
                selected = title.tmdbId == query?.tmdbId,
                onClick = { finder.choose(title) },
              )
            }
          }
        }
      }
      if (state.matches.languages.size > 1 || state.language != null || state.matches.canHideSoundDescriptions) {
        item(key = "filters") { FilterLine(state, finder) }
      }

      state.problem?.let { problem ->
        item(key = "problem") { ProblemCard(problem, onRetry = finder::retry, onOpenSettings = onOpenSettings) }
      }
      items(state.shown, key = { it.key }) { match ->
        MatchRow(match = match, adding = state.adding[match.key], onAdd = { finder.add(match) }, modifier = frameItemMotion())
      }
      nothingFound(state)?.let { (title, detail) ->
        item(key = "nothing") {
          PanelStateCard(title = title, detail = detail) {
            if (state.matches.all.isNotEmpty()) {
              FrameGhostButton(
                onClick = {
                  finder.showLanguage(null)
                  finder.hideSoundDescriptions(false)
                },
              ) { Text("Show all", style = MaterialTheme.typography.labelLarge) }
            }
          }
        }
      }
    }
  }
}

private fun nothingFound(state: SubtitleSearchState): Pair<String, String>? =
  when {
    state.shown.isNotEmpty() || state.isSearching || state.query == null || state.problem != null -> null
    state.matches.all.isNotEmpty() -> "Nothing fits these filters" to "Other subtitles were found."
    state.query?.isEpisode == true -> "No subtitles found" to "Check the title, the season and the episode, or search in more languages."
    else -> "No subtitles found" to "Check the title, or search in more languages."
  }

@Composable
private fun SearchLine(
  title: String,
  onSearch: (String) -> Unit,
) {
  var text by rememberSaveable { mutableStateOf(title) }
  val keyboard = LocalSoftwareKeyboardController.current
  val aiPreferences = koinInject<AiPreferences>()
  val aiService = koinInject<AiService>()
  val usesAi by aiPreferences.enabled.collectAsState()
  val cleansTitles by aiPreferences.subtitleFormatWithAi.collectAsState()
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  var isCleaning by remember { mutableStateOf(false) }
  // The name of a file turns into the title once it is known.
  LaunchedEffect(title) { if (title.isNotEmpty()) text = title }

  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerPanelTokens.inset, vertical = PlayerPanelTokens.gap),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
  ) {
    FrameSearchField(
      query = text,
      onQueryChange = { text = it },
      placeholder = "Movie or show",
      modifier = Modifier.weight(1f),
      onSearch = {
        keyboard?.hide()
        onSearch(text)
      },
    )
    if (usesAi && cleansTitles) {
      if (isCleaning) {
        Box(Modifier.size(PlayerPanelTokens.row), contentAlignment = Alignment.Center) { SmallSpinner() }
      } else {
        PlayerSheetAction(
          icon = Icons.RoundedFilled.AutoAwesome,
          label = "Clean up the title with AI",
          enabled = text.isNotBlank(),
          onClick = {
            keyboard?.hide()
            isCleaning = true
            scope.launch {
              aiService
                .formatTitleForSubtitleSearch(text)
                .onSuccess { cleaned ->
                  text = cleaned
                  onSearch(cleaned)
                }.onFailure { error ->
                  AppToast
                    .makeText(context, context.getString(R.string.toast_ai_format_failed, error.message ?: context.getString(R.string.generic_unknown_error)), AppToast.LENGTH_SHORT)
                    .show()
                }
              isCleaning = false
            }
          },
        )
      }
    }
  }
}

@Composable
private fun EpisodeLine(
  season: Int,
  episode: Int,
  onChange: (season: Int, episode: Int) -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
    Stepper("Season", season, minimum = 0, onChange = { onChange(it, episode) }, modifier = Modifier.weight(1f))
    Stepper("Episode", episode, minimum = 1, onChange = { onChange(season, it) }, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun Stepper(
  label: String,
  value: Int,
  minimum: Int,
  onChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  Surface(modifier = modifier, shape = FrameRadius.CardShape, color = colors.surfacePanel, border = BorderStroke(1.dp, colors.borderSubtle)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      PlayerSheetAction(Icons.RoundedFilled.Remove, "$label ${value - 1}", { onChange(value - 1) }, enabled = value > minimum)
      Column(
        modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1)
        Text("$value", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1)
      }
      PlayerSheetAction(Icons.RoundedFilled.Add, "$label ${value + 1}", { onChange(value + 1) })
    }
  }
}

@Composable
private fun FilterLine(
  state: SubtitleSearchState,
  finder: SubtitleFinder,
) {
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
    if (state.matches.languages.size > 1 || state.language != null) {
      SidePanelFilterCapsule("All ${state.matches.all.size}", selected = state.language == null, onClick = { finder.showLanguage(null) })
      state.matches.languages.forEach { language ->
        SidePanelFilterCapsule(
          label = "${languageName(language.code)} ${language.count}",
          selected = state.language == language.code,
          onClick = { finder.showLanguage(language.code) },
        )
      }
    }
    if (state.matches.canHideSoundDescriptions) {
      SidePanelFilterCapsule(
        label = "No sound descriptions",
        selected = state.hidesSoundDescriptions,
        onClick = { finder.hideSoundDescriptions(!state.hidesSoundDescriptions) },
        role = Role.Checkbox,
      )
    }
  }
}

@Composable
private fun ProblemCard(
  problem: SubtitleProblem,
  onRetry: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  PanelStateCard(title = if (problem.needsKey) "A key is missing" else "The search did not work", detail = problem.text, isProblem = !problem.needsKey) {
    when {
      problem.needsKey -> FrameGhostButton(onClick = onOpenSettings) { Text("Open settings", style = MaterialTheme.typography.labelLarge) }
      problem.canRetry -> FrameGhostButton(onClick = onRetry) { Text("Try again", style = MaterialTheme.typography.labelLarge) }
    }
  }
}

@Composable
private fun MatchRow(
  match: SubtitleMatch,
  adding: SubtitleAdding?,
  onAdd: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  val isAdded = adding == SubtitleAdding.Added
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .appPressFeedback(interactionSource, pressedScale = 0.985f)
        .clip(FrameRadius.CardShape)
        .clickable(interactionSource, indication = null, enabled = adding != SubtitleAdding.Loading, onClickLabel = "Download and show", role = Role.Button, onClick = onAdd),
    shape = FrameRadius.CardShape,
    color = if (isAdded) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (isAdded) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(match.name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(remember(match) { match.facts().joinToString(" · ") }, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        match.fit.label?.let { FrameStatusLabel(it, if (match.fit == SubtitleFit.SOURCE) FrameTone.NEUTRAL else FrameTone.GOOD, Modifier.padding(top = 2.dp)) }
        if (adding is SubtitleAdding.Failed) {
          Text(adding.reason, style = MaterialTheme.typography.bodySmall, color = colors.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
      }
      Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        when (adding) {
          SubtitleAdding.Loading -> SmallSpinner()
          SubtitleAdding.Added -> Icon(Icons.RoundedFilled.Check, contentDescription = "Added", modifier = Modifier.size(PlayerPanelTokens.icon), tint = colors.iconActive)
          else -> Icon(Icons.RoundedFilled.Download, contentDescription = null, modifier = Modifier.size(PlayerPanelTokens.icon), tint = colors.iconPrimary)
        }
      }
    }
  }
}

@Composable
private fun SmallSpinner() {
  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = FrameTheme.colors.accent)
}

/** The same choice as in Settings, within reach of the search. */
@Composable
private fun SearchLanguagesPage() {
  val preference = koinInject<SubtitlesPreferences>().subtitleSearchLanguages
  val chosen by preference.collectAsState()
  val isAll = chosen.isEmpty() || ALL_LANGUAGES in chosen
  var search by rememberSaveable { mutableStateOf("") }
  // The order must not change while someone picks.
  val first = remember { preference.get() }
  val languages = remember(search) { WyzieLanguages.SORTED.entries.filter { it.value.contains(search.trim(), ignoreCase = true) }.sortedBy { it.key !in first } }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PlayerPanelTokens.contentPadding,
    verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
  ) {
    item(key = "search") { FrameSearchField(query = search, onQueryChange = { search = it }, placeholder = "Search languages") }
    if (search.isBlank()) {
      item(key = "all") {
        PanelChoiceRow(title = stringResource(R.string.all_languages), selected = isAll, isCheckbox = true, onClick = { if (!isAll) preference.set(setOf(ALL_LANGUAGES)) })
      }
    }
    items(languages, key = { it.key }) { (code, name) ->
      PanelChoiceRow(
        title = name,
        selected = !isAll && code in chosen,
        isCheckbox = true,
        onClick = {
          val others = chosen - ALL_LANGUAGES
          val now = if (code in others) others - code else others + code
          preference.set(now.ifEmpty { setOf(ALL_LANGUAGES) })
        },
        modifier = frameItemMotion(),
      )
    }
  }
}

private const val ALL_LANGUAGES = "all"
