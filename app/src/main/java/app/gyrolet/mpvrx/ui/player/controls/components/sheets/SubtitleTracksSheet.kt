/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Redesigned Subtitles Side Panel with integrated AI Subtitle Translation.
 */

package app.gyrolet.mpvrx.ui.player.controls.components.sheets

import app.gyrolet.mpvrx.presentation.components.PlayerPanelTokens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.presentation.components.videoPanelMotion
import app.gyrolet.mpvrx.presentation.components.PlayerSheetAction
import app.gyrolet.mpvrx.presentation.components.PlayerSheetSectionHeader
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.TrackNode
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics
import com.a67med.frame.theme.FrameBadge
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameCard
import com.a67med.frame.theme.FrameCheckbox
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameRadioButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.util.Locale

sealed class SubtitleItem {
  data class Track(
    val node: TrackNode,
    val groupIndex: Int,
    val groupSize: Int,
  ) : SubtitleItem()

  data class Header(val title: String) : SubtitleItem()
  object Divider : SubtitleItem()
  object Off : SubtitleItem()
}

private val allTranslationLanguages =
  listOf(
    "Arabic", "English", "Spanish", "French", "German", "Italian", "Portuguese",
    "Russian", "Chinese (Simplified)", "Chinese (Traditional)", "Japanese", "Korean",
    "Turkish", "Hindi", "Indonesian", "Dutch", "Polish", "Ukrainian", "Swedish",
    "Norwegian", "Danish", "Finnish", "Greek", "Czech", "Romanian", "Hungarian",
    "Hebrew", "Persian", "Urdu", "Vietnamese", "Thai", "Malay", "Bengali",
    "Catalan", "Croatian", "Serbian", "Slovak", "Slovenian", "Bulgarian",
    "Estonian", "Latvian", "Lithuanian", "Afrikaans", "Swahili", "Tamil", "Telugu",
  )

private val translationCodeToName =
  mapOf(
    "en" to "English", "es" to "Spanish", "fr" to "French", "de" to "German",
    "it" to "Italian", "pt" to "Portuguese", "ru" to "Russian", "zh" to "Chinese (Simplified)",
    "ja" to "Japanese", "ko" to "Korean", "ar" to "Arabic", "hi" to "Hindi",
    "bn" to "Bengali", "vi" to "Vietnamese", "te" to "Telugu", "ta" to "Tamil",
    "ur" to "Urdu", "tr" to "Turkish", "pl" to "Polish", "uk" to "Ukrainian",
    "nl" to "Dutch", "el" to "Greek", "hu" to "Hungarian", "sv" to "Swedish",
    "cs" to "Czech", "ro" to "Romanian", "da" to "Danish", "fi" to "Finnish",
    "no" to "Norwegian", "he" to "Hebrew", "id" to "Indonesian", "th" to "Thai",
    "ms" to "Malay", "fa" to "Persian", "sk" to "Slovak", "bg" to "Bulgarian",
    "hr" to "Croatian", "sr" to "Serbian", "sl" to "Slovenian", "et" to "Estonian",
    "lv" to "Latvian", "lt" to "Lithuanian", "af" to "Afrikaans", "sw" to "Swahili",
  )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SubtitlesSheet(
  tracks: ImmutableList<TrackNode>,
  onToggleSubtitle: (Int) -> Unit,
  isSubtitleSelected: (Int) -> Boolean,
  subtitleSelectionIndicator: (Int) -> String?,
  onAddSubtitle: () -> Unit,
  onOpenSubtitleSettings: () -> Unit,
  onOpenSubtitleDelay: () -> Unit,
  onRemoveSubtitle: (Int) -> Unit,
  onOpenOnlineSearch: () -> Unit,
  onDismissRequest: () -> Unit,
  onTranslateSubtitle: (TrackNode, String) -> Unit,
  onGenerateSubtitle: () -> Unit,
  onStartRealtimeSubtitle: (String) -> Unit,
  onStopRealtimeSubtitle: () -> Unit,
  onCancelTranslation: () -> Unit,
  isTranslating: Boolean,
  translationProgress: Float,
  translationStatus: String,
  realtimeSubsStatus: String,
  translationEnabled: Boolean,
  isGeneratingSubtitles: Boolean,
  isRealtimeSubsActive: Boolean,
  realtimeSubsProgress: Float,
  subtitleGenerationProgress: Float,
  subtitleGenerationStatus: String,
  translatingTrackId: Int? = null,
  translatingTrackName: String = "",
  autoTranslateLanguages: String = "",
  aiEnabled: Boolean = true,
  realtimeSubsEnabled: Boolean = true,
  subtitlesOff: Boolean = false,
  onDisableSubtitles: () -> Unit = {},
  delayControlEnabled: Boolean = true,
  aiConfigured: Boolean = translationEnabled,
  aiProviderSummary: String = "",
  onOpenAiSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val externalTracks = remember(tracks) { tracks.filter { it.external == true } }
  val embeddedTracks = remember(tracks) { tracks.filter { it.external != true } }
  val configuredLanguages =
    remember(autoTranslateLanguages) {
      autoTranslateLanguages.split(",").mapNotNull { code ->
        val trimmed = code.trim()
        if (trimmed.isBlank()) null else translationCodeToName[trimmed] ?: trimmed
      }.distinct()
    }

  var showAiTranslationPanel by remember { mutableStateOf(false) }
  var selectedSourceTrackId by remember(externalTracks) {
    mutableStateOf(
      externalTracks.firstOrNull { isSubtitleSelected(it.id) }?.id ?: externalTracks.firstOrNull()?.id,
    )
  }
  var selectedTargetLanguage by remember(configuredLanguages) {
    mutableStateOf(configuredLanguages.firstOrNull() ?: "Arabic")
  }
  var langSearch by remember { mutableStateOf("") }

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = if (showAiTranslationPanel) "AI Subtitle Translation" else stringResource(R.string.btn_label_subtitles),
    leadingIcon = if (showAiTranslationPanel) Icons.RoundedFilled.Translate else Icons.RoundedFilled.Subtitles,
    actions = {
      if (showAiTranslationPanel) {
        PlayerSheetAction(
          icon = Icons.RoundedFilled.ArrowBack,
          label = "Back to subtitles",
          onClick = { showAiTranslationPanel = false },
        )
      }
    },
  ) {
    BackHandler(enabled = showAiTranslationPanel) {
      showAiTranslationPanel = false
    }

    Crossfade(
      targetState = showAiTranslationPanel,
      animationSpec = videoPanelMotion(app.gyrolet.mpvrx.ui.theme.AppMotion.playerReducedMotion()),
      label = "subtitle_panel_navigation",
    ) { inAiPanel ->
      if (inAiPanel) {
        AiSubtitleTranslationPanel(
          aiConfigured = aiConfigured,
          aiProviderSummary = aiProviderSummary,
          externalTracks = externalTracks,
          selectedSourceTrackId = selectedSourceTrackId,
          onSelectSourceTrack = { selectedSourceTrackId = it },
          configuredLanguages = configuredLanguages,
          selectedTargetLanguage = selectedTargetLanguage,
          onSelectTargetLanguage = { selectedTargetLanguage = it },
          langSearch = langSearch,
          onLangSearchChange = { langSearch = it },
          isTranslating = isTranslating,
          translationProgress = translationProgress,
          translationStatus = translationStatus,
          translatingTrackName = translatingTrackName,
          onStartTranslation = { track, lang -> onTranslateSubtitle(track, lang) },
          onCancelTranslation = onCancelTranslation,
          onAddExternalSubtitle = onAddSubtitle,
          onOpenOnlineSearch = {
            showAiTranslationPanel = false
            onOpenOnlineSearch()
          },
          onOpenAiSettings = onOpenAiSettings,
          realtimeSubsEnabled = aiEnabled && realtimeSubsEnabled,
          isRealtimeSubsActive = isRealtimeSubsActive,
          realtimeSubsStatus = realtimeSubsStatus,
          realtimeSubsProgress = realtimeSubsProgress,
          onToggleRealtime = {
            if (isRealtimeSubsActive) onStopRealtimeSubtitle()
            else onStartRealtimeSubtitle(selectedTargetLanguage)
          },
          modifier = modifier,
        )
      } else {
        LazyColumn(
          modifier = modifier.fillMaxWidth(),
          contentPadding = PlayerPanelTokens.contentPadding,
          verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
        ) {
          // Quick Action Pills Row (Add File, Online Search, Appearance, Sync)
          item(key = "quick_actions") {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
            ) {
              SidePanelQuickPill(
                icon = Icons.RoundedFilled.Add,
                label = "Add file",
                onClick = onAddSubtitle,
              )
              SidePanelQuickPill(
                icon = Icons.RoundedFilled.Search,
                label = "Online",
                onClick = onOpenOnlineSearch,
              )
              SidePanelQuickPill(
                icon = Icons.RoundedFilled.Palette,
                label = "Style",
                onClick = onOpenSubtitleSettings,
              )
              SidePanelQuickPill(
                icon = Icons.RoundedFilled.AvTimer,
                label = "Sync",
                enabled = delayControlEnabled,
                onClick = onOpenSubtitleDelay,
              )
            }
          }

          // Dedicated AI Subtitle Translation entry inside Subtitles Side Panel
          item(key = "ai_translation_entry") {
            FrameCard(
              containerColor = colors.surfacePanel,
              borderColor = if (isTranslating) colors.accent.copy(alpha = 0.6f) else colors.borderSubtle,
              onClick = { showAiTranslationPanel = true },
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(PlayerPanelTokens.inset),
                verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.selectedCapsule),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Translate,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                      tint = colors.iconActive,
                    )
                  }
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = "AI Subtitle Translation",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = colors.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        when {
                          isTranslating -> "${translationStatus.ifBlank { "Translating" }} · ${(translationProgress * 100).toInt()}%"
                          aiConfigured -> aiProviderSummary.ifBlank { "Translate subtitles to any language" }
                          else -> "Configure an AI provider in Settings to translate"
                        },
                      style = MaterialTheme.typography.bodySmall,
                      color = if (isTranslating) colors.accent else colors.textSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (!aiConfigured) {
                    FrameBadge(text = "Setup")
                  } else {
                    Icon(
                      imageVector = Icons.RoundedFilled.ChevronRight,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                      tint = colors.textSecondary,
                    )
                  }
                }
                if (isTranslating) {
                  LinearProgressIndicator(
                    progress = { translationProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                    color = colors.progressActive,
                    trackColor = colors.progressTrack,
                  )
                }
              }
            }
          }

          if (aiEnabled && isGeneratingSubtitles) {
            item(key = "subtitle_generation_progress") {
              FrameCard(containerColor = colors.surfacePanel) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    "${subtitleGenerationStatus.ifBlank { "Generating subtitles" }} · ${(subtitleGenerationProgress * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accent,
                  )
                  LinearProgressIndicator(
                    progress = { subtitleGenerationProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                    color = colors.progressActive,
                    trackColor = colors.progressTrack,
                  )
                }
              }
            }
          }

          // Off Row
          item(key = "subtitles_off") {
            val haptics = rememberAppHaptics()
            Surface(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(FrameRadius.CardShape)
                  .selectable(selected = subtitlesOff, role = Role.RadioButton) {
                    onDisableSubtitles()
                    if (!subtitlesOff) haptics.selection(false)
                  },
              shape = FrameRadius.CardShape,
              color = if (subtitlesOff) colors.selectedCapsule else colors.surfacePanel,
              border = BorderStroke(1.dp, if (subtitlesOff) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
              ) {
                FrameRadioButton(selected = subtitlesOff, onClick = null)
                Text(
                  text = stringResource(R.string.player_sheets_off),
                  style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (subtitlesOff) FontWeight.SemiBold else FontWeight.Normal,
                  ),
                  color = if (subtitlesOff) colors.iconActive else colors.textPrimary,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          if (embeddedTracks.isNotEmpty()) {
            item(key = "header_embedded") {
              PlayerSheetSectionHeader("Embedded Subtitles")
            }
            items(embeddedTracks, key = { "emb_${it.id}" }) { track ->
              SubtitleTrackRow(
                track = track,
                isSelected = isSubtitleSelected(track.id),
                selectionIndicator = subtitleSelectionIndicator(track.id),
                isExternal = false,
                onToggle = { onToggleSubtitle(track.id) },
                onRemove = {},
                onTranslate = { showAiTranslationPanel = true },
                translationEnabled = false,
                isCurrentlyTranslating = track.id == translatingTrackId,
              )
            }
          }

          if (externalTracks.isNotEmpty()) {
            item(key = "header_external") {
              PlayerSheetSectionHeader("External Subtitles")
            }
            items(externalTracks, key = { "ext_${it.id}" }) { track ->
              SubtitleTrackRow(
                track = track,
                isSelected = isSubtitleSelected(track.id),
                selectionIndicator = subtitleSelectionIndicator(track.id),
                isExternal = true,
                onToggle = { onToggleSubtitle(track.id) },
                onRemove = { onRemoveSubtitle(track.id) },
                onTranslate = {
                  selectedSourceTrackId = track.id
                  showAiTranslationPanel = true
                },
                translationEnabled = aiConfigured,
                isCurrentlyTranslating = track.id == translatingTrackId,
              )
            }
          }
          if (embeddedTracks.isEmpty() && externalTracks.isEmpty()) {
            item(key = "subtitles_empty") {
              Text(
                text = "No subtitle tracks loaded. Search online or add a local subtitle file above.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AiSubtitleTranslationPanel(
  aiConfigured: Boolean,
  aiProviderSummary: String,
  externalTracks: List<TrackNode>,
  selectedSourceTrackId: Int?,
  onSelectSourceTrack: (Int) -> Unit,
  configuredLanguages: List<String>,
  selectedTargetLanguage: String,
  onSelectTargetLanguage: (String) -> Unit,
  langSearch: String,
  onLangSearchChange: (String) -> Unit,
  isTranslating: Boolean,
  translationProgress: Float,
  translationStatus: String,
  translatingTrackName: String,
  onStartTranslation: (TrackNode, String) -> Unit,
  onCancelTranslation: () -> Unit,
  onAddExternalSubtitle: () -> Unit,
  onOpenOnlineSearch: () -> Unit,
  onOpenAiSettings: () -> Unit,
  realtimeSubsEnabled: Boolean,
  isRealtimeSubsActive: Boolean,
  realtimeSubsStatus: String,
  realtimeSubsProgress: Float,
  onToggleRealtime: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val selectedTrack = externalTracks.firstOrNull { it.id == selectedSourceTrackId } ?: externalTracks.firstOrNull()
  val filteredLanguages =
    remember(langSearch) {
      if (langSearch.isBlank()) {
        allTranslationLanguages
      } else {
        allTranslationLanguages.filter { it.contains(langSearch, ignoreCase = true) }
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
  ) {
    if (!aiConfigured) {
      item(key = "ai_unconfigured") {
        FrameCard(containerColor = colors.surfacePanel) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
          ) {
            Text(
              text = "AI provider not configured",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = colors.textPrimary,
            )
            Text(
              text = "Enable AI Integrations and select a provider, API key, and model in Settings to translate subtitles directly during playback.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
            )
            FrameButton(
              onClick = onOpenAiSettings,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.RoundedFilled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
              Text("Open AI Settings", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
      return@LazyColumn
    }

    // Active provider summary
    item(key = "provider_status") {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(FrameRadius.CardShape)
            .background(colors.surfacePanel)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Active Provider", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
          Text(
            text = aiProviderSummary.ifBlank { "Configured" },
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        FrameGhostButton(onClick = onOpenAiSettings) {
          Text("Settings", style = MaterialTheme.typography.labelMedium)
        }
      }
    }

    // Active Translation Progress
    if (isTranslating) {
      item(key = "active_translation") {
        FrameCard(
          containerColor = colors.selectedCapsule,
          borderColor = colors.accent.copy(alpha = 0.5f),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(PlayerPanelTokens.inset),
            verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${translationStatus.ifBlank { "Translating" }} · ${(translationProgress * 100).toInt()}%",
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.iconActive,
                )
                if (translatingTrackName.isNotBlank()) {
                  Text(
                    text = translatingTrackName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              FrameGhostButton(onClick = onCancelTranslation, contentColor = colors.error) {
                Text("Cancel", style = MaterialTheme.typography.labelMedium)
              }
            }
            LinearProgressIndicator(
              progress = { translationProgress.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
              color = colors.progressActive,
              trackColor = colors.progressTrack,
            )
          }
        }
      }
    }

    // Source Subtitle Selection
    item(key = "source_track_header") {
      PlayerSheetSectionHeader("Source Subtitle")
    }

    if (externalTracks.isEmpty()) {
      item(key = "no_external_tracks") {
        FrameCard(containerColor = colors.surfacePanel) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(PlayerPanelTokens.inset),
            verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
          ) {
            Text(
              text = "No external subtitle loaded",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              color = colors.textPrimary,
            )
            Text(
              text = "Download an online subtitle or pick a local .srt/.ass/.vtt file to translate it with AI.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap)) {
              FrameSecondaryButton(onClick = onOpenOnlineSearch, modifier = Modifier.weight(1f)) {
                Text("Online search", style = MaterialTheme.typography.labelMedium, maxLines = 1)
              }
              FrameSecondaryButton(onClick = onAddExternalSubtitle, modifier = Modifier.weight(1f)) {
                Text("Add file", style = MaterialTheme.typography.labelMedium, maxLines = 1)
              }
            }
          }
        }
      }
    } else {
      items(externalTracks, key = { "src_${it.id}" }) { track ->
        val selected = selectedTrack?.id == track.id
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(FrameRadius.CardShape)
              .selectable(selected = selected, role = Role.RadioButton) { onSelectSourceTrack(track.id) },
          shape = FrameRadius.CardShape,
          color = if (selected) colors.selectedCapsule else colors.surfacePanel,
          border = BorderStroke(1.dp, if (selected) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
          ) {
            FrameRadioButton(selected = selected, onClick = null)
            Text(
              text = getTrackTitle(track),
              style = MaterialTheme.typography.bodyMedium,
              color = if (selected) colors.iconActive else colors.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    // Target Language Selection
    item(key = "target_lang_header") {
      PlayerSheetSectionHeader("Target Language")
    }

    if (configuredLanguages.isNotEmpty()) {
      item(key = "quick_languages") {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
        ) {
          configuredLanguages.forEach { lang ->
            val active = selectedTargetLanguage.equals(lang, ignoreCase = true)
            SidePanelFilterCapsule(
              label = lang,
              selected = active,
              onClick = { onSelectTargetLanguage(lang) },
            )
          }
        }
      }
    }

    item(key = "lang_search") {
      FrameSearchField(
        query = langSearch,
        onQueryChange = onLangSearchChange,
        placeholder = "Search target language…",
      )
    }

    items(filteredLanguages, key = { "lang_$it" }) { lang ->
      val active = selectedTargetLanguage.equals(lang, ignoreCase = true)
      Surface(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(FrameRadius.CardShape)
            .clickable { onSelectTargetLanguage(lang) },
        shape = FrameRadius.CardShape,
        color = if (active) colors.selectedCapsule else colors.surfacePanel,
        border = BorderStroke(1.dp, if (active) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(PlayerPanelTokens.rowPadding),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = lang,
            style = MaterialTheme.typography.bodyMedium.copy(
              fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (active) colors.iconActive else colors.textPrimary,
          )
          if (active) {
            Icon(Icons.RoundedFilled.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.iconActive)
          }
        }
      }
    }

    // Primary Translate Action
    item(key = "start_translation_btn") {
      FrameButton(
        onClick = { selectedTrack?.let { onStartTranslation(it, selectedTargetLanguage) } },
        enabled = selectedTrack != null && !isTranslating,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.RoundedFilled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(
          text = "Translate to $selectedTargetLanguage",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }

    // Live Speech-to-Text Translation (when enabled)
    if (realtimeSubsEnabled) {
      item(key = "realtime_stt") {
        FrameCard(containerColor = colors.surfacePanel) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(PlayerPanelTokens.gap),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Live AI Captions", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Text(
                  text = if (isRealtimeSubsActive) realtimeSubsStatus.ifBlank { "Active" } else "Transcribe & translate speech in real time",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.textSecondary,
                )
              }
              FrameSecondaryButton(onClick = onToggleRealtime) {
                Text(if (isRealtimeSubsActive) "Stop" else "Start", style = MaterialTheme.typography.labelMedium)
              }
            }
            if (isRealtimeSubsActive) {
              LinearProgressIndicator(
                progress = { realtimeSubsProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = colors.progressActive,
                trackColor = colors.progressTrack,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun SidePanelQuickPill(
  icon: AppIcon,
  label: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  Surface(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = PlayerPanelTokens.pill)
        .appPressFeedback(interactionSource, enabled = enabled, pressedScale = 0.985f)
        .clip(FrameRadius.CapsuleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          onClick = onClick,
        ),
    shape = FrameRadius.CapsuleShape,
    color = colors.surfacePanel,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(PlayerPanelTokens.actionIcon),
        tint = if (enabled) colors.iconPrimary else colors.textTertiary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (enabled) colors.textPrimary else colors.textTertiary,
        maxLines = 1,
      )
    }
  }
}

@Composable
internal fun SidePanelFilterCapsule(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  enabled: Boolean = true,
) {
  val colors = FrameTheme.colors
  Surface(
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = PlayerPanelTokens.pill)
        .clip(FrameRadius.CapsuleShape)
        .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick),
    shape = FrameRadius.CapsuleShape,
    color = if (selected) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (selected) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle),
  ) {
    Box(
      modifier = Modifier.padding(PlayerPanelTokens.rowPadding),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        ),
        color =
          when {
            !enabled -> colors.textTertiary
            selected -> colors.iconActive
            else -> colors.textSecondary
          },
        maxLines = 1,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SubtitleTrackRow(
  track: TrackNode,
  isSelected: Boolean,
  selectionIndicator: String?,
  isExternal: Boolean,
  onToggle: () -> Unit,
  onRemove: () -> Unit,
  onTranslate: () -> Unit,
  translationEnabled: Boolean,
  isCurrentlyTranslating: Boolean = false,
  groupIndex: Int? = null,
  groupSize: Int? = null,
  modifier: Modifier = Modifier,
) {
  val colors = FrameTheme.colors
  val haptics = rememberAppHaptics()
  val interactionSource = remember { MutableInteractionSource() }
  val badges = subtitleTrackBadges(track, selectionIndicator, isExternal)

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(FrameRadius.CardShape)
        .appPressFeedback(interactionSource, pressedScale = 0.985f)
        .toggleable(
          value = isSelected,
          role = Role.Checkbox,
          interactionSource = interactionSource,
          indication = null,
          onValueChange = { selected ->
            onToggle()
            haptics.selection(selected)
          },
        ),
    shape = FrameRadius.CardShape,
    color = if (isSelected) colors.selectedCapsule else colors.surfacePanel,
    border = BorderStroke(1.dp, if (isSelected) colors.accent.copy(alpha = 0.35f) else colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = PlayerPanelTokens.row).padding(PlayerPanelTokens.rowPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PlayerPanelTokens.inset),
    ) {
      FrameCheckbox(checked = isSelected, onCheckedChange = null)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = getTrackTitle(track),
          style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
          ),
          color = if (isSelected) colors.iconActive else colors.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        TrackBadgeFlow(badges = badges, selected = isSelected)
      }
      if (isCurrentlyTranslating) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = colors.accent,
        )
      }
      if (isExternal) {
        if (translationEnabled) {
          PlayerSheetAction(
            icon = Icons.RoundedFilled.Translate,
            label = stringResource(R.string.ui_translate),
            onClick = onTranslate,
            enabled = !isCurrentlyTranslating,
          )
        }
        PlayerSheetAction(Icons.RoundedFilled.Delete, stringResource(R.string.ui_remove), onRemove)
      }
    }
  }
}

@Composable
private fun subtitleTrackBadges(
  track: TrackNode,
  selectionIndicator: String?,
  isExternal: Boolean,
): List<TrackBadge> {
  val primaryLabel = stringResource(R.string.track_badge_primary)
  val secondaryLabel = stringResource(R.string.track_badge_secondary)
  val defaultLabel = stringResource(R.string.theme_default)
  val forcedLabel = stringResource(R.string.track_badge_forced)
  val externalLabel = stringResource(R.string.track_badge_external)
  return remember(track, selectionIndicator, isExternal, primaryLabel, secondaryLabel, defaultLabel, forcedLabel, externalLabel) {
    buildList {
      selectionIndicator?.let { indicator ->
        val label =
          when (indicator) {
            "P" -> primaryLabel
            "S" -> secondaryLabel
            else -> indicator
          }
        add(TrackBadge(label, emphasized = true))
      }
      track.effectiveLang?.takeIf(String::isNotBlank)?.let { add(TrackBadge(it.uppercase(Locale.ROOT))) }
      (track.codec?.takeIf(String::isNotBlank) ?: track.codecDesc?.takeIf(String::isNotBlank))
        ?.let { add(TrackBadge(it.uppercase(Locale.ROOT))) }
      if (track.default == true) add(TrackBadge(defaultLabel))
      if (track.forced == true) add(TrackBadge(forcedLabel))
      if (track.hearingImpaired == true) add(TrackBadge("SDH"))
      if (isExternal) add(TrackBadge(externalLabel))
    }.distinctBy(TrackBadge::text)
  }
}
