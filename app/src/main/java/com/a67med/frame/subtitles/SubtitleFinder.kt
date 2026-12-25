/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchRequest
import app.gyrolet.mpvrx.repository.subtitle.subdlGroupEpisodeRange
import app.gyrolet.mpvrx.repository.subtitle.withSelectedSubdlGroupEpisode
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.library.ScanQuery
import com.a67med.frame.library.normalizedTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** What subtitles are looked for. */
data class SubtitleQuery(
  val title: String,
  val year: String? = null,
  val season: Int? = null,
  val episode: Int? = null,
  val tmdbId: Int? = null,
  val imdbId: String? = null,
) {
  val isEpisode: Boolean get() = season != null && episode != null
}

/** The video that is playing. */
class SubtitleVideo(
  /** As the player shows it. Subtitles are stored under this name. */
  val title: String,
  val fileName: String?,
  /** Worked out in the background, so it may arrive late. */
  val hash: () -> String?,
)

/** A movie or show that a title may mean. */
data class TitleSuggestion(
  val tmdbId: Int,
  val isShow: Boolean,
  val title: String,
  val year: String?,
)

sealed interface SubtitleAdding {
  data object Loading : SubtitleAdding

  data object Added : SubtitleAdding

  data class Failed(
    val reason: String,
  ) : SubtitleAdding
}

data class SubtitleProblem(
  val text: String,
  /** Whether a key in Settings would help. */
  val needsKey: Boolean = false,
  val canRetry: Boolean = true,
)

data class SubtitleSearchState(
  val query: SubtitleQuery? = null,
  val isSearching: Boolean = false,
  val matches: SubtitleMatches = SubtitleMatches(),
  val problem: SubtitleProblem? = null,
  val suggestions: List<TitleSuggestion> = emptyList(),
  /** Only this language is shown, or all of them. */
  val language: String? = null,
  val hidesSoundDescriptions: Boolean = false,
  /** By [SubtitleMatch.key]. */
  val adding: Map<String, SubtitleAdding> = emptyMap(),
) {
  val shown: List<SubtitleMatch> by lazy(LazyThreadSafetyMode.NONE) { matches.shown(language, hidesSoundDescriptions) }
}

/** Thrown when a provider only answers people with their own key. */
class MissingSubtitleKeyException(
  message: String,
) : IOException(message)

/** Everything the finder needs from outside. */
interface SubtitleServices {
  val isOffline: Boolean

  /** Languages in the order someone prefers them. */
  val preferredLanguages: List<String>

  /** What someone typed, with a year or an episode if there is one in it. */
  fun read(text: String): SubtitleQuery

  suspend fun titles(
    name: String,
    isShow: Boolean,
  ): List<TmdbMediaSummary>

  suspend fun imdbId(
    tmdbId: Int,
    isShow: Boolean,
  ): String?

  suspend fun search(
    request: OnlineSubtitleSearchRequest,
    onResults: suspend (List<OnlineSubtitle>) -> Unit,
  ): Result<List<OnlineSubtitle>>

  /** Downloads a subtitle and shows it in the player. */
  suspend fun add(
    subtitle: OnlineSubtitle,
    video: SubtitleVideo,
  )
}

/**
 * Finds subtitles for the video that is playing. What was found stays until another video starts, so the
 * list can be closed to try a subtitle and opened again to pick another one.
 */
class SubtitleFinder(
  scope: CoroutineScope,
  private val services: SubtitleServices,
) {
  private val scope = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext.job))
  private val _state = MutableStateFlow(SubtitleSearchState())
  val state: StateFlow<SubtitleSearchState> = _state.asStateFlow()

  private var video: SubtitleVideo? = null
  private var search: Job? = null

  /** Looks for subtitles of a video, unless that has been done already. [known] is what the library says about it. */
  fun open(
    title: String,
    fileName: String?,
    known: SubtitleQuery?,
    hash: () -> String?,
  ) {
    val isKnown = video?.let { it.title == title && it.fileName == fileName } == true && _state.value.query != null
    if (isKnown) return
    close()
    video = SubtitleVideo(title, fileName, hash)
    look(startingQuery(title, fileName, known, services::read))
  }

  /** Another video starts. */
  fun close() {
    scope.coroutineContext.cancelChildren()
    video = null
    _state.value = SubtitleSearchState()
  }

  fun search(text: String) {
    val name = text.trim().ifEmpty { return }
    val before = _state.value.query
    if (name.equals(before?.title, ignoreCase = true)) {
      before?.let(::look)
      return
    }
    val typed = services.read(name)
    look(if (typed.isEpisode) typed else typed.copy(season = before?.season, episode = before?.episode))
  }

  fun retry() {
    _state.value.query?.let(::look)
  }

  fun changeEpisode(
    season: Int,
    episode: Int,
  ) {
    // Several steps in a row are one search.
    _state.value.query?.let { look(it.copy(season = season.coerceAtLeast(0), episode = episode.coerceAtLeast(1)), pause = 700) }
  }

  fun choose(suggestion: TitleSuggestion) {
    val before = _state.value.query ?: return
    look(
      SubtitleQuery(
        title = suggestion.title,
        year = suggestion.year,
        season = (before.season ?: 1).takeIf { suggestion.isShow },
        episode = (before.episode ?: 1).takeIf { suggestion.isShow },
        tmdbId = suggestion.tmdbId,
      ),
    )
  }

  fun showLanguage(code: String?) = _state.update { it.copy(language = code) }

  fun hideSoundDescriptions(hides: Boolean) = _state.update { it.copy(hidesSoundDescriptions = hides) }

  fun add(match: SubtitleMatch) {
    val playing = video ?: return
    if (_state.value.adding[match.key] == SubtitleAdding.Loading) return
    mark(match, SubtitleAdding.Loading)
    val episode = _state.value.query?.episode
    scope.launch {
      val outcome =
        try {
          services.add(match.subtitle.forEpisode(episode), playing)
          SubtitleAdding.Added
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (error: Exception) {
          SubtitleAdding.Failed(problemOf(error).text)
        }
      mark(match, outcome)
    }
  }

  private fun mark(
    match: SubtitleMatch,
    adding: SubtitleAdding,
  ) = _state.update { it.copy(adding = it.adding + (match.key to adding)) }

  private fun look(
    query: SubtitleQuery,
    pause: Long = 0,
  ) {
    val playing = video ?: return
    search?.cancel()
    _state.update {
      it.copy(
        query = query,
        isSearching = true,
        matches = SubtitleMatches(),
        problem = null,
        // What another title may have meant does not help with this one.
        suggestions = if (query.tmdbId == null) emptyList() else it.suggestions,
      )
    }
    if (services.isOffline) {
      _state.update { it.copy(isSearching = false, problem = SubtitleProblem("Offline mode is on. Turn it off in Settings to find subtitles online.", canRetry = false)) }
      return
    }
    search =
      scope.launch {
        delay(pause)
        val known = withTimeoutOrNull(IDENTIFY_MS) { identify(query) } ?: query
        _state.update { it.copy(query = known) }
        val request =
          OnlineSubtitleSearchRequest(
            query = known.title,
            tmdbId = known.tmdbId,
            imdbId = known.imdbId?.takeIf(imdbId::matches),
            season = known.season,
            episode = known.episode,
            year = known.year,
            // It names the file and not the title, so it helps even if the title is wrong.
            movieHash = playing.hash(),
          )
        services
          .search(request) { found -> show(found, playing) }
          .onSuccess { found -> show(found, playing) }
          .onFailure { error -> _state.update { it.copy(problem = problemOf(error)) } }
        _state.update { it.copy(isSearching = false) }
      }
  }

  private fun show(
    found: List<OnlineSubtitle>,
    playing: SubtitleVideo,
  ) {
    val matches = SubtitleMatches.rank(found, playing.fileName ?: playing.title, services.preferredLanguages)
    _state.update { before ->
      before.copy(matches = matches, language = before.language?.takeIf { code -> matches.languages.any { it.code == code } || before.isSearching && matches.all.isEmpty() })
    }
  }

  /** Providers know movies and shows best by their ids. */
  private suspend fun identify(query: SubtitleQuery): SubtitleQuery {
    var known = query
    if (known.tmdbId == null) {
      val found = services.titles(known.title, known.isEpisode).filter { it.mediaType == null || it.mediaType == "movie" || it.mediaType == "tv" }
      _state.update { it.copy(suggestions = suggestionsOf(found, known.isEpisode)) }
      val year = known.year?.toIntOrNull().takeUnless { known.isEpisode }
      ScanQuery(normalizedTitle(known.title), year, known.isEpisode).choose(found)?.let { known = known.copy(tmdbId = it) }
    }
    val id = known.tmdbId
    return if (id != null && known.imdbId == null) known.copy(imdbId = services.imdbId(id, known.isEpisode)) else known
  }

  internal companion object {
    private const val IDENTIFY_MS = 6_000L
    private const val MAX_SUGGESTIONS = 8
    private val imdbId = Regex("tt[0-9]{7,12}")

    private fun suggestionsOf(
      found: List<TmdbMediaSummary>,
      areShows: Boolean,
    ): List<TitleSuggestion> =
      found
        .distinctBy { it.id to it.mediaType }
        .take(MAX_SUGGESTIONS)
        .map { TitleSuggestion(it.id, areShows || it.mediaType == "tv", it.displayTitle, it.displayDate?.take(4)) }

    /** Packs of a whole season are one download. The right episode is taken out of it. */
    private fun OnlineSubtitle.forEpisode(episode: Int?): OnlineSubtitle {
      val pack = subdlGroupEpisodeRange() ?: return this
      return withSelectedSubdlGroupEpisode(episode?.takeIf { it in pack } ?: pack.first)
    }

    internal fun problemOf(error: Throwable): SubtitleProblem =
      when (error) {
        is MissingSubtitleKeyException -> SubtitleProblem(error.message.orEmpty(), needsKey = true, canRetry = false)
        is java.net.UnknownHostException, is java.net.ConnectException -> SubtitleProblem("There is no internet connection.")
        is java.net.SocketTimeoutException -> SubtitleProblem("The subtitle provider took too long to answer.")
        else -> SubtitleProblem(error.message?.takeIf(String::isNotBlank) ?: "Something went wrong. Try again.")
      }
  }
}

/**
 * What to look for when a video starts. The library knows it for certain. Otherwise it is [read] from the
 * name of the file.
 */
internal fun startingQuery(
  title: String,
  fileName: String?,
  known: SubtitleQuery?,
  read: (String) -> SubtitleQuery,
): SubtitleQuery {
  val shown = read(title)
  val named = fileName?.let(read)
  // The player goes on to the next episode, so only the title of the show stays true.
  val isSameTitle = known != null && known.title.isNotBlank() && title.startsWith(known.title, ignoreCase = true)
  if (isSameTitle) {
    return known!!.copy(
      year = known.year ?: named?.year,
      season = known.season ?: shown.season ?: named?.season,
      episode = known.episode ?: shown.episode ?: named?.episode,
    )
  }
  return shown.copy(
    title = shown.title.ifBlank { title },
    year = shown.year ?: named?.year,
    season = shown.season ?: named?.season,
    episode = shown.episode ?: named?.episode,
  )
}
