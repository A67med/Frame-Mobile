/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.countOf
import com.a67med.frame.library.formatRating
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameErrorState
import com.a67med.frame.theme.FrameLoadingState
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameSearchField
import com.a67med.frame.theme.FrameSegmentedControl
import com.a67med.frame.theme.FrameSheet
import com.a67med.frame.theme.FrameSwitch
import com.a67med.frame.theme.FrameTextField
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private sealed interface MatchSearch {
  data object Idle : MatchSearch

  data object Loading : MatchSearch

  data object NoKey : MatchSearch

  data class Failed(val message: String) : MatchSearch

  data class Found(val results: List<TmdbMediaSummary>) : MatchSearch
}

/** Lets the user say which movie or episode a file is, starting from what its name suggests. */
@Composable
internal fun FrameMatchSheet(
  media: LibraryMediaEntity,
  /** Further episodes that belong to the same show as [media]. */
  others: List<LibraryMediaEntity>,
  close: () -> Unit,
  onMessage: (String) -> Unit,
) {
  val tmdb = koinInject<FrameTmdbClient>()
  val manager = koinInject<SmartLibraryManager>()
  val scope = rememberCoroutineScope()
  val colors = FrameTheme.colors
  val motion = frameMotion()
  var isEpisode by rememberSaveable { mutableStateOf(media.mediaKind == LocalMediaKind.EPISODE.name) }
  var query by rememberSaveable { mutableStateOf(media.parsedTitle.ifBlank { media.title }) }
  var useYear by rememberSaveable { mutableStateOf(false) }
  var season by rememberSaveable { mutableStateOf((media.seasonNumber ?: 1).toString()) }
  var episode by rememberSaveable { mutableStateOf((media.episodeNumber ?: 1).toString()) }
  var wholeShow by rememberSaveable { mutableStateOf(others.isNotEmpty()) }
  var attempt by remember { mutableIntStateOf(0) }
  var search by remember { mutableStateOf<MatchSearch>(MatchSearch.Idle) }
  var working by remember { mutableStateOf<String?>(null) }
  val fileYear = media.parsedYear

  LaunchedEffect(query, isEpisode, useYear, attempt) {
    val words = query.trim()
    if (!tmdb.hasApiKey()) {
      search = MatchSearch.NoKey
      return@LaunchedEffect
    }
    if (words.length < 2) {
      search = MatchSearch.Idle
      return@LaunchedEffect
    }
    if (search is MatchSearch.Found || search is MatchSearch.Failed) delay(350)
    if (search !is MatchSearch.Found) search = MatchSearch.Loading
    val year = fileYear.takeIf { useYear }
    val answer = if (isEpisode) tmdb.searchTv(words, year) else tmdb.searchMovies(words, year)
    search =
      answer.fold(
        onSuccess = { MatchSearch.Found(it.results.take(20)) },
        onFailure = { MatchSearch.Failed("TMDB didn’t answer. Check your connection and try again.") },
      )
  }

  fun choose(hit: TmdbMediaSummary) {
    if (working != null) return
    scope.launch {
      val seasonNumber = season.toIntOrNull() ?: 1
      val episodeNumber = episode.toIntOrNull() ?: 1
      val files = listOf(media.copy(seasonNumber = seasonNumber, episodeNumber = episodeNumber)) + others
      working = "Saving the match…"
      if (isEpisode && wholeShow && others.isNotEmpty()) {
        val matched = manager.matchEpisodes(files, hit.id) { done -> working = "Matched $done of ${files.size} episodes" }
        close()
        onMessage("Matched ${countOf(matched, "episode")} to “${hit.displayTitle}”")
      } else {
        val result =
          manager.manualMatchMedia(
            media.id,
            if (isEpisode) LocalMediaKind.EPISODE else LocalMediaKind.MOVIE,
            hit.id,
            seasonNumber.takeIf { isEpisode },
            episodeNumber.takeIf { isEpisode },
          )
        if (result.isSuccess) {
          close()
          onMessage("Matched to “${hit.displayTitle}”")
        } else {
          search = MatchSearch.Failed("Frame couldn’t load the details. Check your connection and try again.")
        }
      }
      working = null
    }
  }

  FrameSheet(onDismiss = close, title = if (media.tmdbId == null) "Find details" else "Correct the match", subtitle = media.fileName) {
    working?.let {
      FrameLoadingState(it)
      return@FrameSheet
    }
    FrameSegmentedControl(listOf(false to "Movie", true to "TV episode"), isEpisode, { isEpisode = it })
    FrameSearchField(query, { query = it }, "Title", Modifier.fillMaxWidth().padding(top = 12.dp), onSearch = { attempt++ })
    if (isEpisode) {
      val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
      Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FrameTextField(season, { season = it.filter(Char::isDigit).take(3) }, "1", Modifier.weight(1f), label = "Season", keyboardOptions = digits)
        FrameTextField(episode, { episode = it.filter(Char::isDigit).take(4) }, "1", Modifier.weight(1f), label = "Episode", keyboardOptions = digits)
      }
      if (others.isNotEmpty()) {
        FramePanel(Modifier.padding(top = 12.dp)) {
          FrameActionRow(
            title = "Match the whole show",
            subtitle = "Also applies to ${countOf(others.size, "other episode")}, each by its own number",
            onClick = { wholeShow = !wholeShow },
            trailing = { FrameSwitch(wholeShow, null) },
          )
        }
      }
    }
    if (fileYear != null) {
      FrameChip("Only from $fileYear", useYear, { useYear = !useYear }, Modifier.padding(top = 4.dp), role = androidx.compose.ui.semantics.Role.Checkbox)
    }
    AnimatedContent(
      targetState = search,
      transitionSpec = { motion.swap() },
      contentKey = { it::class },
      modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
      label = "matchResults",
    ) { state ->
      when (state) {
        MatchSearch.Idle -> {}
        MatchSearch.Loading -> FrameLoadingState("Searching TMDB…")
        MatchSearch.NoKey ->
          FrameEmptyState(
            icon = Icons.RoundedFilled.Key,
            title = "TMDB isn’t set up",
            message = "Add your TMDB key in Settings › General to look up movies and shows.",
          )
        is MatchSearch.Failed -> FrameErrorState("Nothing loaded", state.message, onRetry = { attempt++ })
        is MatchSearch.Found ->
          if (state.results.isEmpty()) {
            FrameEmptyState(icon = Icons.RoundedFilled.SearchOff, title = "No results", message = "Try a shorter title, or its original name.")
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              state.results.forEach { hit ->
                FrameMediaRow(
                  title = hit.displayTitle,
                  subtitle = listOfNotNull(hit.displayDate?.take(4)?.takeIf(String::isNotBlank), formatRating(hit.voteAverage)?.let { "★ $it" }).joinToString(" · "),
                  supporting = hit.overview,
                  imageUrl = FrameTmdbClient.posterUrl(hit.posterPath, "w185"),
                  plain = true,
                  onClick = { choose(hit) },
                  onClickLabel = "Use this match",
                )
              }
            }
          }
      }
    }
    if (media.tmdbId != null) {
      FramePanel(Modifier.padding(top = 12.dp)) {
        FrameActionRow(
          title = "Remove the match",
          subtitle = "Shows the file by its name again",
          icon = Icons.RoundedFilled.LinkOff,
          onClick = {
            scope.launch {
              val removed = manager.manualMatchMedia(media.id, LocalMediaKind.UNMATCHED, 0).isSuccess
              close()
              onMessage(if (removed) "Removed the match" else "Couldn’t remove the match")
            }
          },
        )
      }
    }
    Text(
      "Titles, artwork and descriptions come from TMDB.",
      style = MaterialTheme.typography.labelSmall,
      color = colors.textTertiary,
      modifier = Modifier.padding(top = 14.dp),
    )
  }
}
