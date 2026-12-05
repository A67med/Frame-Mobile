/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.data.lyrics.providers

import app.gyrolet.mpvrx.data.lyrics.LrcLibApiService
import app.gyrolet.mpvrx.domain.lyrics.Lyrics
import app.gyrolet.mpvrx.domain.lyrics.LyricsProvider
import app.gyrolet.mpvrx.utils.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What one provider said about one track. */
sealed interface ProviderOutcome {
  data class Found(
    val lyrics: Lyrics,
  ) : ProviderOutcome

  /** The provider answered and has nothing for this track. */
  data object Missing : ProviderOutcome

  /** The provider errored out or ran past its time budget. */
  data object Failed : ProviderOutcome
}

/**
 * Audited online lyrics sources keyed by [LyricsProvider].
 */
internal class LyricsProviderRegistry(
  lrcLibApiService: LrcLibApiService,
) {
  private val clients: Map<LyricsProvider, LyricsProviderClient> =
    mapOf(
      LyricsProvider.LRC_RED to LrcRedProvider,
      LyricsProvider.BINI_LYRICS to BiniLyricsProvider,
      LyricsProvider.LYRICS_PLUS to LyricsPlusProvider,
      LyricsProvider.UNISON to UnisonProvider,
      LyricsProvider.KUGOU to KuGouProvider,
      LyricsProvider.LRCLIB to LrcLibProvider(lrcLibApiService),
    )

  /** Lyrics from one provider, or why there are none. */
  suspend fun fetch(
    provider: LyricsProvider,
    query: LyricsFetchQuery,
  ): ProviderOutcome {
    if (provider !in LyricsProvider.available) return ProviderOutcome.Missing
    val client = clients[provider] ?: return ProviderOutcome.Missing
    val status = LyricsRequestStatus()
    val outcome =
      withTimeoutOrNull(BUDGET_MS) {
        withContext(status) {
          try {
            client.fetch(query)?.takeIf { it.isValid() }?.let(ProviderOutcome::Found)
              ?: if (status.failed.get()) ProviderOutcome.Failed else ProviderOutcome.Missing
          } catch (error: CancellationException) {
            throw error
          } catch (error: Throwable) {
            Log.w("LyricsProviders", "${provider.name}: ${error.javaClass.simpleName}")
            ProviderOutcome.Failed
          }
        }
      } ?: ProviderOutcome.Failed
    Log.d("LyricsProviders", "${provider.name}: ${outcome.javaClass.simpleName}")
    return outcome
  }

  private companion object {
    const val BUDGET_MS = 10_000L
  }
}
