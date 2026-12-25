/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitle
import app.gyrolet.mpvrx.repository.subtitle.subdlGroupEpisodeRange
import app.gyrolet.mpvrx.utils.media.normalizePlaybackLanguageTag
import com.a67med.frame.library.VersionTraits
import java.util.Locale

/** How sure it is that a subtitle was timed for the file that is playing, the surest first. */
enum class SubtitleFit(
  val label: String?,
) {
  FILE("Made for this file"),
  RELEASE("Same release"),
  SOURCE("Same source"),
  UNKNOWN(null),
}

data class SubtitleMatch(
  val subtitle: OnlineSubtitle,
  val fit: SubtitleFit,
  /** Two letters, or null when the provider does not say. */
  val language: String?,
  val isMachineMade: Boolean,
) {
  val key: String get() = subtitle.key

  /** What it is called by those who made it, which often names the release it was timed for. */
  val name: String get() = listOf(subtitle.release, subtitle.fileName).firstOrNull { !it.isNullOrBlank() } ?: subtitle.displayName

  fun facts(locale: Locale = Locale.getDefault()): List<String> {
    val episodes = subtitle.subdlGroupEpisodeRange()
    return listOfNotNull(
      language?.let { languageName(it, locale) } ?: subtitle.displayLanguage.takeIf(String::isNotBlank),
      episodes?.let { "Episodes ${it.first}–${it.last}" },
      "AI translation".takeIf { isMachineMade },
      "Sound descriptions".takeIf { subtitle.isHearingImpaired },
      subtitle.source?.takeIf(String::isNotBlank) ?: subtitle.provider.displayName,
      subtitle.downloadCount?.takeIf { it > 0 }?.let { countOf(it, locale) },
    )
  }

  private fun countOf(
    downloads: Int,
    locale: Locale,
  ): String =
    when {
      downloads == 1 -> "1 download"
      downloads < 1_000 -> "$downloads downloads"
      downloads < 1_000_000 -> "${String.format(locale, "%,d", downloads / 1_000)}k downloads"
      else -> "${String.format(locale, "%.1f", downloads / 1_000_000f)}M downloads"
    }
}

/** The same for a subtitle however often it is found. */
val OnlineSubtitle.key: String get() = "$provider|${id.orEmpty()}|$url"

data class SubtitleLanguage(
  val code: String,
  val count: Int,
)

/** What was found online, the likeliest to be right first. */
data class SubtitleMatches(
  val all: List<SubtitleMatch> = emptyList(),
) {
  /** Every language there is, in the order they are listed. */
  val languages: List<SubtitleLanguage> =
    all
      .groupBy { it.language }
      .mapNotNull { (code, found) -> code?.let { SubtitleLanguage(it, found.size) } }

  /** Whether some describe sounds for those who cannot hear them, and others do not. */
  val canHideSoundDescriptions: Boolean = all.any { it.subtitle.isHearingImpaired } && all.any { !it.subtitle.isHearingImpaired }

  fun shown(
    language: String?,
    hidesSoundDescriptions: Boolean,
  ): List<SubtitleMatch> =
    all.filter { match ->
      (language == null || match.language == language) && !(hidesSoundDescriptions && canHideSoundDescriptions && match.subtitle.isHearingImpaired)
    }

  companion object {
    /**
     * [fileName] is the name of the video itself, which often says how it was released. [preferred] are
     * the languages someone asked for in the order of their choice, if they gave one.
     */
    fun rank(
      found: List<OnlineSubtitle>,
      fileName: String?,
      preferred: List<String> = emptyList(),
    ): SubtitleMatches {
      val video = ReleaseTraits.of(fileName.orEmpty())
      val wanted = preferred.mapNotNull(::languageCode).distinct()
      return SubtitleMatches(
        found
          .distinctBy { it.key }
          .map { subtitle ->
            SubtitleMatch(
              subtitle = subtitle,
              fit = fitOf(subtitle, video),
              language = languageCode(subtitle.language) ?: languageCode(subtitle.displayLanguage),
              isMachineMade = subtitle.metadata[AI_KEY].toBoolean(),
            )
          }.sortedWith(
            compareBy<SubtitleMatch> { match -> wanted.indexOf(match.language).let { if (it < 0) wanted.size else it } }
              .thenBy { it.isMachineMade }
              .thenBy { it.fit }
              .thenBy { it.subtitle.isHearingImpaired }
              .thenByDescending { it.subtitle.downloadCount ?: 0 },
          ),
      )
    }

    private fun fitOf(
      subtitle: OnlineSubtitle,
      video: ReleaseTraits,
    ): SubtitleFit {
      if (subtitle.isHashMatch) return SubtitleFit.FILE
      val names = listOfNotNull(subtitle.release, subtitle.fileName, subtitle.displayName).distinct()
      val made = ReleaseTraits.of(names.joinToString(" "))
      // Another cut has other scenes, so the rest of the name does not help.
      if (made.cuts != video.cuts) return SubtitleFit.UNKNOWN
      val isSameSource = made.sources.any(video.sources::contains)
      return when {
        video.group != null && video.group in made.words && (isSameSource || made.sources.isEmpty() || video.sources.isEmpty()) -> SubtitleFit.RELEASE
        isSameSource -> SubtitleFit.SOURCE
        else -> SubtitleFit.UNKNOWN
      }
    }
  }
}

/** “ara”, “ar-EG” and “Arabic” are all “ar”. */
internal fun languageCode(name: String?): String? = name?.let { normalizePlaybackLanguageTag(it.substringBefore('(').trim())?.substringBefore('-') }

internal fun languageName(
  code: String,
  locale: Locale = Locale.getDefault(),
): String = Locale.forLanguageTag(code).getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }

/** Set to “true” in [OnlineSubtitle.metadata] by providers that know a subtitle was translated by a machine. */
const val AI_KEY = "ai"

/** What the name of a file or a subtitle says about where the video comes from. */
internal class ReleaseTraits private constructor(
  val group: String?,
  val sources: Set<String>,
  val cuts: Set<String>,
  val words: Set<String>,
) {
  companion object {
    private val knownSources = setOf("Blu-ray", "WEB", "DVD", "HDTV")
    private val knownCuts = setOf("Extended", "Director’s cut", "Unrated", "IMAX", "Theatrical")
    private val extension = Regex("""\.[A-Za-z0-9]{2,4}$""")
    private val groupAtEnd = Regex("""-([A-Za-z0-9]{2,20})$|\[([A-Za-z0-9]{2,20})(?:\.[A-Za-z]{2,3})?]$""")
    private val groupAtStart = Regex("""^\[([^\[\]]{2,30})]""")
    private val notWords = Regex("[^a-z0-9]+")

    /** Endings that only look like the name of a group, as in “WEB-DL” and “DTS-HD”. */
    private val technical =
      setOf(
        "dl", "rip", "ray", "hd", "ma", "x264", "x265", "h264", "h265", "264", "265", "hevc", "avc", "av1", "aac", "ac3", "eac3", "dts",
        "10bit", "8bit", "2160p", "1080p", "720p", "576p", "480p", "remux", "hdr", "web", "bluray", "dual", "multi",
      )

    fun of(name: String): ReleaseTraits {
      val stem = name.trim().replace(extension, "")
      val labels = VersionTraits.of("$stem.x").labels
      val lowercase = name.lowercase(Locale.ROOT)
      val group =
        listOfNotNull(groupAtEnd.find(stem), groupAtStart.find(stem))
          .map { found -> found.groupValues.drop(1).first(String::isNotEmpty).lowercase(Locale.ROOT) }
          .firstOrNull { it !in technical && it.any(Char::isLetter) }
      return ReleaseTraits(
        group = group?.replace(notWords, ""),
        sources = labels.filterTo(hashSetOf()) { it in knownSources }.apply { if ("Remux" in labels && isEmpty()) add("Blu-ray") },
        cuts = labels.filterTo(hashSetOf()) { it in knownCuts },
        words = lowercase.split(notWords).toHashSet() + lowercase.split(' ', '.', '-', '[', ']', '_').map { it.replace(notWords, "") },
      )
    }
  }
}
