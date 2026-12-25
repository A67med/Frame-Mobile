/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AiPreferences
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.PlayerSheetAction
import app.gyrolet.mpvrx.presentation.components.PlayerSheetSectionHeader
import app.gyrolet.mpvrx.presentation.components.videoPanelMotion
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.player.TrackNode
import app.gyrolet.mpvrx.ui.theme.AppMotion
import com.a67med.frame.player.SubtitleOrigin
import com.a67med.frame.player.byLanguage
import com.a67med.frame.player.isLiveCaptions
import com.a67med.frame.player.isPictureSubtitle
import com.a67med.frame.player.trackText
import com.a67med.frame.subtitles.SubtitleTranslation
import com.a67med.frame.subtitles.TranslationLanguages
import com.a67med.frame.subtitles.TranslationSoFar
import com.a67med.frame.subtitles.TranslationStep
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameDivider
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameItemMotion
import kotlinx.collections.immutable.ImmutableList
import org.koin.compose.koinInject

private enum class SubtitlePage { TRACKS, TRANSLATION, CAPTIONS }

/** Everything about the subtitles of the video that is playing. */
@Composable
internal fun SubtitlesSheet(
  viewModel: PlayerViewModel,
  tracks: ImmutableList<TrackNode>,
  canSync: Boolean,
  onAddFile: () -> Unit,
  onFindOnline: () -> Unit,
  onOpenStyle: () -> Unit,
  onOpenSync: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onDismissRequest: () -> Unit,
) {
  var page by rememberSaveable { mutableStateOf(SubtitlePage.TRACKS) }

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title =
      when (page) {
        SubtitlePage.TRACKS -> stringResource(R.string.btn_label_subtitles)
        SubtitlePage.TRANSLATION -> "Translate subtitles"
        SubtitlePage.CAPTIONS -> stringResource(R.string.realtime_subtitles_label)
      },
    leadingIcon = Icons.RoundedFilled.Subtitles,
    onBack = if (page == SubtitlePage.TRACKS) null else ({ page = SubtitlePage.TRACKS }),
  ) {
    Crossfade(
      targetState = page,
      animationSpec = videoPanelMotion(AppMotion.playerReducedMotion()),
      label = "subtitle_pages",
    ) { shown ->
      when (shown) {
        SubtitlePage.TRACKS ->
          TracksPage(
            viewModel = viewModel,
            tracks = tracks,
            canSync = canSync,
            onAddFile = onAddFile,
            onFindOnline = onFindOnline,
            onTranslate = { page = SubtitlePage.TRANSLATION },
            onOpenCaptions = { page = SubtitlePage.CAPTIONS },
            onOpenStyle = onOpenStyle,
            onOpenSync = onOpenSync,
          )
        SubtitlePage.TRANSLATION -> TranslationPage(viewModel, tracks, onAddFile, onFindOnline, onOpenAiSettings)
        SubtitlePage.CAPTIONS -> CaptionsPage(viewModel, onOpenAiSettings)
      }
    }
  }
}

/** The numbers of the subtitles that are shown, the main one first. */
@Composable
private fun shownSubtitles(): List<Int> {
  val main by PlaybackSession.propString["sid"].collectAsState()
  val second by PlaybackSession.propString["secondary-sid"].collectAsState()
  return listOfNotNull(main?.toIntOrNull(), second?.toIntOrNull()).filter { it > 0 }
}

@Composable
private fun TracksPage(
  viewModel: PlayerViewModel,
  tracks: ImmutableList<TrackNode>,
  canSync: Boolean,
  onAddFile: () -> Unit,
  onFindOnline: () -> Unit,
  onTranslate: () -> Unit,
  onOpenCaptions: () -> Unit,
  onOpenStyle: () -> Unit,
  onOpenSync: () -> Unit,
) {
  val aiPreferences = koinInject<AiPreferences>()
  val usesAi by aiPreferences.enabled.collectAsState()
  val hasCaptions by aiPreferences.realtimeSubsEnabled.collectAsState()
  val preferred by koinInject<SubtitlesPreferences>().preferredLanguages.collectAsState()
  val translation by viewModel.subtitleTranslation.collectAsState()
  val isListening by viewModel.isRealtimeSubsActive.collectAsState()
  val shown = shownSubtitles()
  val (added, embedded) = remember(tracks, preferred) { tracks.byLanguage(preferred).partition { it.external == true } }
  // What is on screen should be in sight when the panel opens. The groups then stay where they are.
  // The player says a moment later which subtitle that is.
  val current by PlaybackSession.propString["sid"].collectAsState()
  val startsWithAdded = rememberSaveable(tracks.isEmpty() || current == null) { added.any { it.id in shown } }
  var trackToDelete by rememberSaveable { mutableStateOf<Int?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PlayerPanelTokens.contentPadding,
    verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
  ) {
    item(key = "tools") {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
      ) {
        SidePanelQuickPill(Icons.RoundedFilled.Search, "Find online", onFindOnline)
        SidePanelQuickPill(Icons.RoundedFilled.Add, "Add file", onAddFile)
        SidePanelQuickPill(Icons.RoundedFilled.Translate, stringResource(R.string.ui_translate), onTranslate)
        SidePanelQuickPill(Icons.RoundedFilled.Palette, "Style", onOpenStyle)
        SidePanelQuickPill(Icons.RoundedFilled.AvTimer, "Sync", onOpenSync, enabled = canSync)
        if (usesAi && hasCaptions) SidePanelQuickPill(Icons.RoundedFilled.AutoAwesome, stringResource(R.string.realtime_subtitles_label), onOpenCaptions)
      }
    }

    translation?.takeIf { it.step != TranslationStep.DONE }?.let { state ->
      item(key = "translation") {
        TranslationCard(viewModel, state, tracks, modifier = frameItemMotion())
      }
    }
    if (isListening) {
      item(key = "captions") { CaptionsCard(viewModel, modifier = frameItemMotion()) }
    }

    item(key = "off") {
      PanelChoiceRow(
        title = stringResource(R.string.player_sheets_off),
        selected = shown.isEmpty(),
        onClick = viewModel::switchSubtitlesOff,
      )
    }

    fun rows(
      title: String,
      tracks: List<TrackNode>,
    ) {
      if (tracks.isEmpty()) return
      item(key = title) { PlayerSheetSectionHeader(title) }
      items(tracks, key = { it.id }) { track ->
        if (trackToDelete == track.id) {
          DeleteQuestion(
            track = track,
            onKeep = { trackToDelete = null },
            onDelete = {
              trackToDelete = null
              viewModel.removeSubtitle(track)
            },
          )
        } else {
          SubtitleRow(
            track = track,
            shown = shown,
            origin = remember(track) { viewModel.subtitleOrigin(track) },
            onClick = { viewModel.toggleSubtitle(track.id) },
            onRemove = { isOwn -> if (isOwn) trackToDelete = track.id else viewModel.removeSubtitle(track) },
            modifier = frameItemMotion(),
          )
        }
      }
    }
    if (startsWithAdded) {
      rows("Added", added)
      rows("In this video", embedded)
    } else {
      rows("In this video", embedded)
      rows("Added", added)
    }

    item(key = "hint") {
      PanelHint(
        when (tracks.size) {
          0 -> "This video has no subtitles yet. Find some online or add a file."
          1 -> return@item
          else -> "Choose up to two to see them together."
        },
      )
    }
  }
}

@Composable
private fun SubtitleRow(
  track: TrackNode,
  shown: List<Int>,
  origin: SubtitleOrigin,
  onClick: () -> Unit,
  onRemove: (isOwn: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val text = remember(track) { trackText(track) }
  PanelChoiceRow(
    title = text.title,
    selected = track.id in shown,
    onClick = onClick,
    modifier = modifier,
    facts = text.facts.joinToString(" · "),
    // With one subtitle there is nothing to tell apart.
    label =
      when {
        shown.size < 2 -> null
        track.id == shown[0] -> stringResource(R.string.track_badge_primary)
        track.id == shown[1] -> stringResource(R.string.track_badge_secondary)
        else -> null
      },
    isCheckbox = true,
  ) {
    when {
      origin == SubtitleOrigin.EMBEDDED || track.isLiveCaptions -> Unit
      origin == SubtitleOrigin.OWN -> PlayerSheetAction(Icons.RoundedFilled.Delete, "Delete ${text.title}", { onRemove(true) })
      else -> PlayerSheetAction(Icons.RoundedFilled.Close, "Remove ${text.title} from this video", { onRemove(false) })
    }
  }
}

/** Only for files that Frame saved. Others stay where they are. */
@Composable
private fun DeleteQuestion(
  track: TrackNode,
  onKeep: () -> Unit,
  onDelete: () -> Unit,
) {
  val title = remember(track) { trackText(track).title }
  PanelStateCard(title = "Delete “$title”?", detail = "The file that Frame saved is deleted with it.") {
    FrameGhostButton(onClick = onKeep) { Text("Keep", style = MaterialTheme.typography.labelLarge) }
    FrameGhostButton(onClick = onDelete, contentColor = FrameTheme.colors.error) { Text("Delete", style = MaterialTheme.typography.labelLarge) }
  }
}

@Composable
private fun TranslationCard(
  viewModel: PlayerViewModel,
  translation: SubtitleTranslation,
  tracks: List<TrackNode>,
  modifier: Modifier = Modifier,
) {
  val source = tracks.firstOrNull { it.id == translation.trackId }
  PanelStateCard(
    title = translation.headline,
    detail = translation.detail,
    modifier = modifier,
    fraction = translation.progress.fraction.takeIf { translation.step != TranslationStep.DONE && translation.progress.total > 0 },
    isProblem = translation.step == TranslationStep.FAILED,
  ) {
    when (translation.step) {
      TranslationStep.RUNNING -> FrameGhostButton(onClick = viewModel::stopTranslation) { Text("Stop", style = MaterialTheme.typography.labelLarge) }
      TranslationStep.STOPPED, TranslationStep.FAILED -> {
        if (source != null) {
          FrameGhostButton(onClick = { viewModel.translateSubtitle(source, translation.language) }) {
            Text(if (translation.progress.done > 0) "Continue" else "Try again", style = MaterialTheme.typography.labelLarge)
          }
        }
        PlayerSheetAction(Icons.RoundedFilled.Close, "Put away", viewModel::forgetTranslation)
      }
      TranslationStep.DONE -> PlayerSheetAction(Icons.RoundedFilled.Close, "Put away", viewModel::forgetTranslation)
    }
  }
}

@Composable
private fun CaptionsCard(
  viewModel: PlayerViewModel,
  modifier: Modifier = Modifier,
) {
  val status by viewModel.realtimeSubsStatus.collectAsState()
  val progress by viewModel.realtimeSubsProgress.collectAsState()
  PanelStateCard(
    title = stringResource(R.string.realtime_subtitles_label),
    detail = status.ifBlank { "Listening" },
    modifier = modifier,
    fraction = progress,
  ) {
    FrameGhostButton(onClick = { viewModel.stopRealtimeSubtitles() }) { Text("Stop", style = MaterialTheme.typography.labelLarge) }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslationPage(
  viewModel: PlayerViewModel,
  tracks: ImmutableList<TrackNode>,
  onAddFile: () -> Unit,
  onFindOnline: () -> Unit,
  onOpenAiSettings: () -> Unit,
) {
  if (!viewModel.isAiTranslationConfigured()) {
    ProviderNeeded(
      title = "Translation needs an AI provider",
      detail = "Turn on AI, choose a provider and a model, and enter your own key.",
      onOpenAiSettings = onOpenAiSettings,
    )
    return
  }

  val sources = remember(tracks) { tracks.filter { it.external == true && !it.isPictureSubtitle && !it.isLiveCaptions } }
  if (sources.isEmpty()) {
    NothingToTranslate(hasEmbedded = tracks.any { it.external != true }, onAddFile = onAddFile, onFindOnline = onFindOnline)
    return
  }

  val shown = shownSubtitles()
  val translation by viewModel.subtitleTranslation.collectAsState()
  var chosenSource by rememberSaveable { mutableStateOf<Int?>(null) }
  val source =
    sources.firstOrNull { it.id == chosenSource }
      ?: sources.firstOrNull { it.id == translation?.trackId }
      ?: sources.firstOrNull { it.id in shown }
      ?: sources.first()
  val spoken = remember(source) { trackText(source).language }

  val chosenLanguages by koinInject<AiPreferences>().autoTranslateLanguages.collectAsState()
  val preferred by koinInject<SubtitlesPreferences>().preferredLanguages.collectAsState()
  val suggestions = remember(chosenLanguages, preferred) { TranslationLanguages.suggestions(chosenLanguages, preferred) }
  var chosenLanguage by rememberSaveable { mutableStateOf<String?>(null) }
  val language = chosenLanguage ?: translation?.language ?: suggestions.firstOrNull { TranslationLanguages.codeOf(it) != spoken } ?: suggestions.first()
  var isChoosing by rememberSaveable { mutableStateOf(false) }
  var search by rememberSaveable { mutableStateOf("") }

  // The card of the translation comes in above the list, which would otherwise stay where it is and hide it.
  val list = rememberLazyListState()
  LaunchedEffect(translation?.trackId, translation?.step) { if (translation != null) list.animateScrollToItem(0) }

  Column(Modifier.fillMaxSize()) {
    LazyColumn(
      state = list,
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentPadding = PlayerPanelTokens.contentPadding,
      verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
    ) {
      translation?.let { state ->
        item(key = "translation") { TranslationCard(viewModel, state, tracks, modifier = frameItemMotion()) }
      }

      item(key = "from") { PlayerSheetSectionHeader("From") }
      items(sources, key = { "from_${it.id}" }) { track ->
        val text = remember(track) { trackText(track) }
        PanelChoiceRow(
          title = text.title,
          facts = text.facts.joinToString(" · "),
          selected = track.id == source.id,
          onClick = { chosenSource = track.id },
        )
      }

      item(key = "to") { PlayerSheetSectionHeader("To") }
      item(key = "suggestions") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
          (if (language in suggestions) suggestions else suggestions + language).forEach { name ->
            SidePanelFilterCapsule(name, selected = name == language, onClick = { chosenLanguage = name })
          }
          SidePanelFilterCapsule(if (isChoosing) "Fewer" else "More languages", selected = false, onClick = { isChoosing = !isChoosing })
        }
      }
      if (isChoosing) {
        languages(
          search = search,
          onSearch = { search = it },
          chosen = language,
          onChoose = {
            chosenLanguage = it
            isChoosing = false
            search = ""
          },
        )
      }

      item(key = "provider") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = PlayerPanelTokens.gap)) {
          Text(
            text = "The text is sent to ${viewModel.aiTranslationProviderSummary()}.",
            style = MaterialTheme.typography.bodySmall,
            color = FrameTheme.colors.textSecondary,
            modifier = Modifier.weight(1f),
          )
          FrameGhostButton(onClick = onOpenAiSettings) { Text("Change", style = MaterialTheme.typography.labelLarge) }
        }
      }
    }

    FrameDivider()
    TranslateButtons(viewModel, source, language, isSameLanguage = spoken != "zh" && TranslationLanguages.codeOf(language) == spoken, translation = translation)
  }
}

private fun LazyListScope.languages(
  search: String,
  onSearch: (String) -> Unit,
  chosen: String,
  onChoose: (String) -> Unit,
) {
  item(key = "search") { FrameSearchField(query = search, onQueryChange = onSearch, placeholder = "Search languages") }
  items(TranslationLanguages.find(search), key = { "to_$it" }) { name ->
    PanelChoiceRow(title = name, selected = name == chosen, onClick = { onChoose(name) }, modifier = frameItemMotion())
  }
}

/** Stays below the list, so that nobody has to look for it. */
@Composable
private fun TranslateButtons(
  viewModel: PlayerViewModel,
  source: TrackNode,
  language: String,
  isSameLanguage: Boolean,
  translation: SubtitleTranslation?,
) {
  val wanted = source.id to language
  // Reading the file takes a moment. Until then, translating also finds what is saved.
  val found by produceState<Pair<Any, TranslationSoFar>?>(null, wanted, translation?.step) { value = wanted to viewModel.translationSoFar(source, language) }
  val soFar = found?.takeIf { it.first == wanted }?.second ?: TranslationSoFar()
  val isRunning = translation?.isRunning == true

  Column(Modifier.fillMaxWidth().padding(PlayerPanelTokens.inset), verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
    if (isSameLanguage) PanelHint("This subtitle is in $language already.")
    Row(horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
      if (isRunning) {
        FrameSecondaryButton(onClick = viewModel::stopTranslation, modifier = Modifier.weight(1f)) { ButtonText("Stop translating") }
        return@Row
      }
      if (soFar.isSaved || soFar.done > 0f) {
        FrameSecondaryButton(onClick = { viewModel.translateSubtitle(source, language, startsOver = true) }, modifier = Modifier.weight(1f)) {
          ButtonText(if (soFar.isSaved) "Translate again" else "Start over")
        }
      }
      FrameButton(onClick = { viewModel.translateSubtitle(source, language) }, enabled = !isSameLanguage, modifier = Modifier.weight(1f)) {
        ButtonText(
          when {
            soFar.isSaved -> "Show translation"
            soFar.done > 0f -> "Continue at ${(soFar.done * 100).toInt()}%"
            else -> "Translate to $language"
          },
        )
      }
    }
  }
}

@Composable
private fun ButtonText(text: String) {
  Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun NothingToTranslate(
  hasEmbedded: Boolean,
  onAddFile: () -> Unit,
  onFindOnline: () -> Unit,
) {
  Column(Modifier.fillMaxWidth().padding(PlayerPanelTokens.contentPadding), verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset)) {
    PanelStateCard(
      title = "No subtitle file yet",
      detail =
        if (hasEmbedded) {
          "The subtitles inside this video can be shown but not translated. Find them as a file, or add one."
        } else {
          "Find subtitles in any language, or add a file. Then they can be translated."
        },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
      FrameSecondaryButton(onClick = onAddFile, modifier = Modifier.weight(1f)) { ButtonText("Add file") }
      FrameButton(onClick = onFindOnline, modifier = Modifier.weight(1f)) { ButtonText("Find online") }
    }
  }
}

@Composable
private fun ProviderNeeded(
  title: String,
  detail: String,
  onOpenAiSettings: () -> Unit,
) {
  Column(Modifier.fillMaxWidth().padding(PlayerPanelTokens.contentPadding), verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset)) {
    PanelStateCard(title = title, detail = detail)
    FrameButton(onClick = onOpenAiSettings, modifier = Modifier.fillMaxWidth()) {
      Icon(Icons.RoundedFilled.Settings, contentDescription = null, modifier = Modifier.size(PlayerPanelTokens.actionIcon))
      ButtonText("Open AI settings")
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptionsPage(
  viewModel: PlayerViewModel,
  onOpenAiSettings: () -> Unit,
) {
  if (!viewModel.canListen()) {
    ProviderNeeded(
      title = "Live captions need a speech provider",
      detail = "Groq, OpenAI and OpenRouter can write down what is said. Choose one and enter your own key.",
      onOpenAiSettings = onOpenAiSettings,
    )
    return
  }

  val chosenLanguages by koinInject<AiPreferences>().autoTranslateLanguages.collectAsState()
  val preferred by koinInject<SubtitlesPreferences>().preferredLanguages.collectAsState()
  val suggestions = remember(chosenLanguages, preferred) { TranslationLanguages.suggestions(chosenLanguages, preferred) }
  val isListening by viewModel.isRealtimeSubsActive.collectAsState()
  var language by rememberSaveable { mutableStateOf("") }

  Column(Modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentPadding = PlayerPanelTokens.contentPadding,
      verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
    ) {
      if (isListening) item(key = "captions") { CaptionsCard(viewModel, modifier = frameItemMotion()) }
      item(key = "about") {
        PanelHint("An AI provider writes down what is said while you watch. For that, the sound of this video is sent to it.")
      }
      // Without a model for text, the words can only be shown as they were said.
      if (viewModel.isAiTranslationConfigured()) {
        item(key = "language") { PlayerSheetSectionHeader("Shown in") }
        item(key = "languages") {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
            SidePanelFilterCapsule("As spoken", selected = language.isEmpty(), enabled = !isListening, onClick = { language = "" })
            suggestions.forEach { name -> SidePanelFilterCapsule(name, selected = name == language, enabled = !isListening, onClick = { language = name }) }
          }
        }
      }
    }
    FrameDivider()
    Row(Modifier.fillMaxWidth().padding(PlayerPanelTokens.inset)) {
      if (isListening) {
        FrameSecondaryButton(onClick = { viewModel.stopRealtimeSubtitles() }, modifier = Modifier.weight(1f)) { ButtonText("Stop captions") }
      } else {
        FrameButton(onClick = { viewModel.startRealtimeSubtitles(language) }, modifier = Modifier.weight(1f)) { ButtonText("Start captions") }
      }
    }
  }
}

@Composable
private fun PanelHint(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = FrameTheme.colors.textSecondary,
    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
  )
}
