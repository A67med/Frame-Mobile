/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.repository.subtitle

import android.net.Uri
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class OnlineSubtitleOrchestrator(
  private val wyzieProvider: OnlineSubtitleProvider,
  private val subtitleHubProvider: OnlineSubtitleProvider,
  private val openSubtitlesProvider: OnlineSubtitleProvider? = null,
) {
  suspend fun search(
    request: OnlineSubtitleSearchRequest,
    mode: OnlineSubtitleSearchMode,
    subtitleHubRequest: OnlineSubtitleSearchRequest = request,
    includeWyzie: Boolean = true,
    includeSubtitleHub: Boolean = true,
    includeOpenSubtitles: Boolean = true,
    onResults: suspend (List<OnlineSubtitle>) -> Unit = {},
  ): Result<List<OnlineSubtitle>> =
    when (mode) {
      OnlineSubtitleSearchMode.OPENSUBTITLES -> {
        val provider =
          openSubtitlesProvider
            ?: return Result.failure(IllegalStateException("OpenSubtitles provider is not available"))
        provider
          .searchIncrementally(request) { results ->
            onResults(normalize(results.scopeToEpisode(request)))
          }.map { normalize(it.scopeToEpisode(request)) }
      }
      OnlineSubtitleSearchMode.WYZIE ->
        wyzieProvider
          .searchIncrementally(request) { results ->
            onResults(results.scopeToEpisode(request))
          }.map { it.scopeToEpisode(request) }
      OnlineSubtitleSearchMode.SUBHUB -> subtitleHubProvider.searchIncrementally(subtitleHubRequest, onResults)
      OnlineSubtitleSearchMode.HYBRID ->
        searchHybrid(
          wyzieRequest = request,
          subtitleHubRequest = subtitleHubRequest,
          includeWyzie = includeWyzie,
          includeSubtitleHub = includeSubtitleHub,
          includeOpenSubtitles = includeOpenSubtitles && openSubtitlesProvider != null,
          onResults = onResults,
        )
    }

  suspend fun download(
    subtitle: OnlineSubtitle,
    mediaTitle: String,
  ): Result<Uri> {
    val provider =
      when (subtitle.provider) {
        SubtitleProvider.OPENSUBTITLES ->
          openSubtitlesProvider
            ?: return Result.failure(IllegalStateException("OpenSubtitles provider is not available"))
        SubtitleProvider.WYZIE -> wyzieProvider
        SubtitleProvider.MPVRX_SUBTITLE_HUB -> subtitleHubProvider
      }

    return provider.download(subtitle, mediaTitle)
  }

  private suspend fun searchHybrid(
    wyzieRequest: OnlineSubtitleSearchRequest,
    subtitleHubRequest: OnlineSubtitleSearchRequest,
    includeWyzie: Boolean,
    includeSubtitleHub: Boolean,
    includeOpenSubtitles: Boolean,
    onResults: suspend (List<OnlineSubtitle>) -> Unit,
  ): Result<List<OnlineSubtitle>> =
    coroutineScope {
      val resultLock = Mutex()
      val providerResults = mutableMapOf<SubtitleProvider, List<OnlineSubtitle>>()

      suspend fun publish(
        provider: SubtitleProvider,
        results: List<OnlineSubtitle>,
      ) {
        resultLock.withLock {
          providerResults[provider] = results
          onResults(normalize(providerResults.values.flatten()))
        }
      }

      val jobs =
        buildList {
          if (includeOpenSubtitles && openSubtitlesProvider != null) {
            add(
              async {
                openSubtitlesProvider
                  .searchIncrementally(wyzieRequest) { results ->
                    publish(SubtitleProvider.OPENSUBTITLES, results.scopeToEpisode(wyzieRequest))
                  }.map { it.scopeToEpisode(wyzieRequest) }
              },
            )
          }
          if (includeWyzie) {
            add(
              async {
                wyzieProvider
                  .searchIncrementally(wyzieRequest) { results ->
                    publish(SubtitleProvider.WYZIE, results.scopeToEpisode(wyzieRequest))
                  }.map { it.scopeToEpisode(wyzieRequest) }
              },
            )
          }
          if (includeSubtitleHub) {
            add(
              async {
                subtitleHubProvider.searchIncrementally(subtitleHubRequest) { results ->
                  publish(SubtitleProvider.MPVRX_SUBTITLE_HUB, results)
                }
              },
            )
          }
        }
      if (jobs.isEmpty()) {
        return@coroutineScope Result.failure(
          IllegalStateException("No subtitle providers are available"),
        )
      }

      val results = jobs.map { it.await() }
      val collected = results.flatMap { it.getOrElse { emptyList() } }
      if (collected.isNotEmpty()) {
        Result.success(normalize(collected))
      } else {
        Result.failure(
          results.firstOrNull { it.isFailure }?.exceptionOrNull()
            ?: IllegalStateException("No subtitle providers are available"),
        )
      }
    }

  internal fun normalize(subtitles: List<OnlineSubtitle>): List<OnlineSubtitle> {
    val providerOrder =
      mapOf(
        SubtitleProvider.OPENSUBTITLES to 0,
        SubtitleProvider.WYZIE to 1,
        SubtitleProvider.MPVRX_SUBTITLE_HUB to 2,
      )

    return subtitles
      .distinctBy { subtitle ->
        val normalizedUrl = subtitle.url.trim().lowercase()
        val normalizedName = (subtitle.release ?: subtitle.fileName ?: subtitle.displayName).trim().lowercase()
        val normalizedLang = subtitle.language?.trim()?.lowercase().orEmpty()
        if (normalizedUrl.startsWith("http")) {
          normalizedUrl
        } else {
          "$normalizedLang|$normalizedName|${subtitle.format?.lowercase().orEmpty()}"
        }
      }.sortedWith(
        compareByDescending<OnlineSubtitle> { it.isHashMatch }
          .thenBy { providerOrder[it.provider] ?: Int.MAX_VALUE }
          .thenByDescending { it.downloadCount ?: 0 }
          .thenBy { it.displayName.lowercase() },
      )
  }

  private fun List<OnlineSubtitle>.scopeToEpisode(request: OnlineSubtitleSearchRequest): List<OnlineSubtitle> =
    EpisodeScopeMatcher.filter(this, request.season, request.episode)
}
