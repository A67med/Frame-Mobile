/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import android.net.Uri
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleOrchestrator
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchMode
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleSearchRequest
import app.gyrolet.mpvrx.repository.wyzie.WyzieSearchRepository
import app.gyrolet.mpvrx.utils.media.MediaInfoParser
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import java.util.Locale

/** The providers chosen in Settings, and TMDB to find out what a title means. */
class OnlineSubtitleServices(
  private val providers: OnlineSubtitleOrchestrator,
  private val tmdb: FrameTmdbClient,
  private val wyzie: WyzieSearchRepository,
  private val preferences: SubtitlesPreferences,
  private val framePreferences: FramePreferences,
  private val show: suspend (OnlineSubtitle, Uri) -> Unit,
) : SubtitleServices {
  override val isOffline: Boolean get() = framePreferences.offlineModeOnly.get()

  override val preferredLanguages: List<String>
    get() = preferences.preferredLanguages.get().split(',').filter(String::isNotBlank) + Locale.getDefault().language

  override fun read(text: String): SubtitleQuery {
    val info = MediaInfoParser.parse(text)
    // Anime is often numbered without a season.
    val season = info.season ?: 1.takeIf { info.episode != null }
    return SubtitleQuery(info.title.ifBlank { text }, info.year, season, info.episode)
  }

  override suspend fun titles(
    name: String,
    isShow: Boolean,
  ): List<TmdbMediaSummary> {
    if (tmdb.hasApiKey()) {
      return (if (isShow) tmdb.searchTv(name) else tmdb.searchMulti(name)).getOrNull()?.results.orEmpty()
    }
    if (preferences.onlineSubtitleSearchMode.get() !in setOf(OnlineSubtitleSearchMode.WYZIE, OnlineSubtitleSearchMode.HYBRID)) return emptyList()
    return wyzie
      .searchMedia(name)
      .getOrDefault(emptyList())
      .filter { !isShow || it.mediaType == "tv" }
      .map { result ->
        val date = result.releaseYear?.let { "$it-01-01" }
        if (result.mediaType == "tv") {
          TmdbMediaSummary(result.id, mediaType = "tv", name = result.title, firstAirDate = date)
        } else {
          TmdbMediaSummary(result.id, mediaType = "movie", title = result.title, releaseDate = date)
        }
      }
  }

  override suspend fun imdbId(
    tmdbId: Int,
    isShow: Boolean,
  ): String? {
    if (!tmdb.hasApiKey()) return null
    val ids = if (isShow) tmdb.getTvDetails(tmdbId).getOrNull()?.externalIds else tmdb.getMovieDetails(tmdbId).getOrNull()?.externalIds
    return ids?.imdbId
  }

  override suspend fun search(
    request: OnlineSubtitleSearchRequest,
    onResults: suspend (List<OnlineSubtitle>) -> Unit,
  ): Result<List<OnlineSubtitle>> =
    providers.search(
      request = request,
      mode = preferences.onlineSubtitleSearchMode.get(),
      subtitleHubRequest = request.copy(movieHash = null),
      onResults = onResults,
    )

  override suspend fun add(
    subtitle: OnlineSubtitle,
    video: SubtitleVideo,
  ) = show(subtitle, providers.download(subtitle, video.title).getOrThrow())
}
