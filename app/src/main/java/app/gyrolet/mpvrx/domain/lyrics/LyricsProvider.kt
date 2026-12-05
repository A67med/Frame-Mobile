/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.domain.lyrics

/**
 * Audited, key-less online lyrics sources the repository can ask, in default priority order.
 *
 * Retired upstream providers (YouTube Music with embedded key, YouTube Captions, SimpMusic,
 * Musixmatch with scraped/fallback HMAC secret, BetterLyrics returning HTTP 401, Megalobiz HTTP 410,
 * and Genius HTML scraping) are intentionally excluded.
 */
enum class LyricsProvider(
  val label: String,
  val detail: String,
  val wordSynced: Boolean,
) {
  LRC_RED(
    label = "lrc.red",
    detail = "Synced TTML matched by ISRC or track metadata",
    wordSynced = true,
  ),
  BINI_LYRICS(
    label = "BiniLyrics",
    detail = "Synced TTML matched by metadata or ISRC",
    wordSynced = true,
  ),
  LYRICS_PLUS(
    label = "LyricsPlus",
    detail = "Word, line, or plain lyrics from public community mirrors",
    wordSynced = true,
  ),
  UNISON(
    label = "Unison",
    detail = "Community-submitted TTML, LRC, and plain lyrics",
    wordSynced = true,
  ),
  KUGOU(
    label = "KuGou",
    detail = "Line-synced LRC with broad international coverage",
    wordSynced = false,
  ),
  LRCLIB(
    label = "LRCLIB",
    detail = "Public community lyrics database with synced and plain-text results",
    wordSynced = false,
  ),
  ;

  companion object {
    val available: List<LyricsProvider> =
      if (app.gyrolet.mpvrx.BuildConfig.IS_PLAY_STORE_BUILD) listOf(LRCLIB) else LyricsProvider.entries

    val LAZY_PROVIDERS: Set<LyricsProvider> = emptySet()
  }
}
