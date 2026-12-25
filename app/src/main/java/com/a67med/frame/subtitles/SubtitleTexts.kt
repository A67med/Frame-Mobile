/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

/**
 * The words in a subtitle file, apart from everything around them. Times, styles and headers never
 * leave the file, so putting other words in their place cannot damage it.
 */
internal class SubtitleTexts private constructor(
  private val content: String,
  private val places: List<Place>,
) {
  private class Place(
    val start: Int,
    val end: Int,
    val text: String,
    /** How the file writes the end of a line within a text. */
    val lineBreak: String,
    val escape: (String) -> String = { it },
  )

  val texts: List<String> = places.map { it.text }

  /** The whole file with other [words], by their place in [texts]. What is missing stays as it was. */
  fun with(words: Map<Int, String>): String =
    buildString {
      var written = 0
      places.forEachIndexed { index, place ->
        val text = words[index] ?: return@forEachIndexed
        append(content, written, place.start)
        append(text.lines().map(String::trim).filter(String::isNotEmpty).joinToString(place.lineBreak, transform = place.escape))
        written = place.end
      }
      append(content, written, content.length)
    }

  companion object {
    private const val CLOCK = """(?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3}"""
    private val cueTimes = Regex("""^[ \t]*$CLOCK[ \t]*(?:-->|,)[ \t]*$CLOCK.*$""", RegexOption.MULTILINE)
    private val assLine = Regex("""^Dialogue:(?:[^,\n]*,){9}(?:\{[^}\n]*\})*(.*)$""", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
    private val drawing = Regex("""\\p[1-9]""")
    private val element =
      Regex("""<(p|text)\b[^>]*(?<!/)>(.*?)(?=</\1>|<sync\b|</body>|\z)""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val xmlBreak = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val bareAmpersand = Regex("""&(?!#?\w+;)""")
    // Android's patterns, unlike Java's, want every brace of the text escaped.
    private val timedLine = Regex("""^((?:\[[^\]\n]*\d[^\]\n]*]|\{\d*\}|\d{1,2}:\d{2}:\d{2}[:=, ])+)[ \t]*(\S.*)$""", RegexOption.MULTILINE)
    private val wordTimes = Regex("""</?c(?:\.[^>]*)?>|<$CLOCK>""")
    private val cueNumber = Regex("""\s*\d+\s*""")

    /** Null for files without words that can be told apart from the rest. */
    fun of(file: String): SubtitleTexts? {
      val content = file.replace("\r\n", "\n").replace('\r', '\n')
      val places =
        when {
          assLine.containsMatchIn(content) -> assPlaces(content)
          cueTimes.containsMatchIn(content) -> cuePlaces(content)
          content.trimStart('\uFEFF', ' ', '\n', '\t').startsWith("<") -> elementPlaces(content)
          else -> linePlaces(content)
        }
      return places.filter { it.text.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { SubtitleTexts(content, it) }
    }

    private fun assPlaces(content: String): List<Place> =
      assLine
        .findAll(content)
        .filterNot { drawing.containsMatchIn(it.value) }
        .map { line ->
          val words = line.groups[1]!!
          Place(words.range.first, words.range.last + 1, words.value.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " "), "\\N")
        }.toList()

    private fun cuePlaces(content: String): List<Place> {
      val cues = cueTimes.findAll(content).map { it.range }.toList()
      val stopsAtBlankLine = " --> " !in content || content.trimStart('\uFEFF').startsWith("WEBVTT")
      return cues.mapIndexedNotNull { index, times ->
        val start = (times.last + 2).coerceAtMost(content.length)
        var end = cues.getOrNull(index + 1)?.first ?: content.length
        if (stopsAtBlankLine) {
          if (content.startsWith("\n", start)) return@mapIndexedNotNull null
          content.indexOf("\n\n", start).takeIf { it in start until end }?.let { end = it }
        } else if (index < cues.lastIndex) {
          // The number of the next cue is not a part of this one.
          val lines = content.substring(start, end).trimEnd('\n').lines()
          if (lines.isNotEmpty() && cueNumber.matches(lines.last())) end = start + lines.dropLast(1).sumOf { it.length + 1 }
        }
        val text = content.substring(start, end.coerceAtLeast(start)).trimEnd()
        Place(start, start + text.length, text.replace(wordTimes, ""), "\n")
      }
    }

    private fun elementPlaces(content: String): List<Place> =
      element
        .findAll(content)
        .map { found ->
          val words = found.groups[2]!!
          val lineBreak = xmlBreak.find(words.value)?.value ?: "<br/>"
          Place(words.range.first, words.range.last + 1, words.value.replace(Regex("""\s*\n\s*"""), " ").replace(xmlBreak, "\n"), lineBreak) {
            it.replace(bareAmpersand, "&amp;")
          }
        }.toList()

    private fun linePlaces(content: String): List<Place> =
      timedLine
        .findAll(content)
        .map { line ->
          val words = line.groups[2]!!
          Place(words.range.first, words.range.last + 1, words.value.replace('|', '\n'), "|")
        }.toList()
  }
}
