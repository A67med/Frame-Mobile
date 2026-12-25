/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.player

import app.gyrolet.mpvrx.ui.player.TrackNode
import app.gyrolet.mpvrx.utils.media.normalizePlaybackLanguageTag
import com.a67med.frame.subtitles.SubtitleFileName
import com.a67med.frame.subtitles.languageCode
import java.net.URLDecoder
import java.util.Locale

/** How a track is listed: its language first, because that is what someone looks for. */
internal data class TrackText(
  val title: String,
  val facts: List<String>,
  /** Two letters, or null when the file does not say. */
  val language: String?,
)

internal fun trackText(
  track: TrackNode,
  locale: Locale = Locale.getDefault(),
): TrackText = if (track.isAudio) audioText(track, locale) else subtitleText(track, locale)

private fun audioText(
  track: TrackNode,
  locale: Locale,
): TrackText {
  val tag = languageTag(track)
  val language = tag?.let { nameOf(it, locale) }
  val own = track.effectiveTitle?.trim()
  val channels = channelText(track.demuxChannelCount ?: track.audioChannels)
  val format = audioFormat(track)
  return TrackText(
    title = language ?: own ?: "Audio ${track.id}",
    facts =
      listOfNotNull(
        own?.takeIf { language != null && saysMore(it, tag, locale, listOfNotNull(channels, format)) },
        "Audio description".takeIf { track.visualImpaired == true },
        channels,
        format,
        "Default".takeIf { track.default == true },
      ),
    language = tag?.substringBefore('-'),
  )
}

private fun subtitleText(
  track: TrackNode,
  locale: Locale,
): TrackText {
  if (track.isLiveCaptions) return TrackText("Live captions", listOf("Written while you watch"), null)
  val file = if (track.external == true) fileNameOf(track)?.let(SubtitleFileName::of) else null
  val tag = languageTag(track) ?: file?.language
  val language = tag?.let { nameOf(it, locale) }
  val own = if (file != null) file.title.takeIf(String::isNotBlank) else track.effectiveTitle?.trim()
  val describesSounds = track.hearingImpaired == true || file?.describesSounds == true
  val marks =
    listOfNotNull(
      "AI translation".takeIf { file?.isTranslation == true },
      "Forced".takeIf { track.forced == true || file?.isForced == true },
      "Sound descriptions".takeIf { describesSounds },
    )
  return TrackText(
    title = language ?: own ?: "Subtitle ${track.id}",
    facts =
      marks +
        listOfNotNull(
          own?.takeIf { language != null && saysMore(it, tag, locale, if (describesSounds) listOf("SDH", "CC", "HI") else emptyList()) && it.lowercase() != "forced" },
          subtitleFormat(track.codec),
          "Default".takeIf { track.default == true && track.external != true },
        ),
    language = tag?.substringBefore('-'),
  )
}

/** Whether a title adds something to the language and [known] facts, unlike “English 5.1”. */
private fun saysMore(
  title: String,
  tag: String?,
  locale: Locale,
  known: List<String>,
): Boolean {
  val language = Locale.forLanguageTag(tag.orEmpty())
  val said =
    known.map { it.lowercase() } +
      listOf(Locale.ENGLISH, locale, language).flatMap { listOf(language.getDisplayLanguage(it), language.getDisplayName(it)) }.map { it.lowercase() } +
      listOf(tag.orEmpty(), language.isO3())
  val rest = said.filter(String::isNotEmpty).sortedByDescending(String::length).fold(title.lowercase()) { left, word -> left.replace(word, " ") }
  return rest.any(Char::isLetterOrDigit)
}

private fun Locale.isO3(): String = runCatching { isO3Language }.getOrDefault("")

private fun languageTag(track: TrackNode): String? = track.effectiveLang?.takeUnless { it.lowercase() in setOf("und", "unknown", "mis", "zxx") }?.let(::normalizePlaybackLanguageTag)

private fun nameOf(
  tag: String,
  locale: Locale,
): String {
  val language = Locale.forLanguageTag(tag)
  val name = if (language.country.isNotEmpty()) language.getDisplayName(locale) else language.getDisplayLanguage(locale)
  return name.replaceFirstChar { it.titlecase(locale) }
}

/** Files that were opened through Android have no name of their own, but the player gives them one. */
private fun fileNameOf(track: TrackNode): String? =
  track.title?.takeIf(String::isNotBlank)
    ?: track.externalFilename
      ?.takeUnless { it.startsWith("fd://") || it.startsWith("content://") }
      ?.substringAfterLast('/')
      ?.let { name -> runCatching { URLDecoder.decode(name.replace("+", "%2B"), "UTF-8") }.getOrDefault(name) }
      ?.takeIf(String::isNotBlank)

private fun channelText(count: Long?): String? =
  when (count) {
    null, 0L -> null
    1L -> "Mono"
    2L -> "Stereo"
    6L -> "5.1"
    7L -> "6.1"
    8L -> "7.1"
    else -> "$count channels"
  }

private fun audioFormat(track: TrackNode): String? {
  val codec = track.codec?.lowercase()?.takeIf(String::isNotBlank) ?: return track.codecDesc?.takeIf(String::isNotBlank)
  val profile = track.codecProfile.orEmpty()
  val hasAtmos = profile.contains("Atmos", ignoreCase = true)
  val name =
    when {
      codec == "ac3" -> "Dolby Digital"
      codec == "eac3" -> "Dolby Digital Plus"
      codec == "truehd" -> "Dolby TrueHD"
      codec == "dts" -> profile.takeIf { it.startsWith("DTS") }?.substringBefore(" +") ?: "DTS"
      codec.startsWith("pcm") -> "PCM"
      codec == "vorbis" -> "Vorbis"
      codec == "opus" -> "Opus"
      else -> codec.uppercase()
    }
  return if (hasAtmos) "$name with Atmos" else name
}

private fun subtitleFormat(codec: String?): String? =
  when (val name = codec?.lowercase()?.takeIf(String::isNotBlank)) {
    null -> null
    "subrip" -> "SRT"
    "webvtt" -> "VTT"
    "hdmv_pgs_subtitle" -> "PGS"
    "dvd_subtitle" -> "VobSub"
    "dvb_subtitle" -> "DVB"
    "eia_608" -> "CC"
    "mov_text", "text" -> "Text"
    else -> name.uppercase()
  }

/** Tracks in the languages someone prefers come first, everything else stays in the order of the file. */
internal fun List<TrackNode>.byLanguage(preferred: String): List<TrackNode> {
  val wanted = preferred.split(',').mapNotNull { languageCode(it.trim()) }
  return sortedBy { track -> wanted.indexOf(trackText(track).language).let { if (it < 0) wanted.size else it } }
}

internal const val LIVE_CAPTIONS_FILE = "live_captions_"

/** The file that live captions are written to. It is gone when they stop. */
internal val TrackNode.isLiveCaptions: Boolean
  get() = external == true && externalFilename?.substringAfterLast('/')?.startsWith(LIVE_CAPTIONS_FILE) == true

/** Pictures of text cannot be restyled or translated. */
internal val TrackNode.isPictureSubtitle: Boolean
  get() = codec?.lowercase() in setOf("hdmv_pgs_subtitle", "dvd_subtitle", "dvb_subtitle", "xsub")
