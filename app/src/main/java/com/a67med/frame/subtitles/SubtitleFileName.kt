/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

/** What the name of a subtitle file says, as “Dune.2021.WEB.en.sdh.srt” does. */
internal data class SubtitleFileName(
  /** Everything before the language. */
  val title: String,
  /** Two letters. */
  val language: String?,
  val isForced: Boolean,
  val describesSounds: Boolean,
  /** Made by Frame out of another subtitle. */
  val isTranslation: Boolean,
) {
  companion object {
    private val extension = Regex("""\.(?:srt|ass|ssa|vtt|sub|sbv|ttml|dfxp|smi|sami|lrc|txt|sup|idx|mpl|xml)$""", RegexOption.IGNORE_CASE)
    private val word = Regex("""[^ ._\-()\[\]]+""")
    private val region = Regex("[A-Za-z]{2}|419")
    private val soundMarks = setOf("sdh", "cc", "hi")
    private val scripts = setOf("simplified", "traditional", "cyrillic", "latin")

    fun of(name: String): SubtitleFileName {
      val stem = name.trim().replace(extension, "")
      val words = word.findAll(stem).toList()
      var end = words.size
      var language: String? = null
      var isForced = false
      var describesSounds = false
      var isTranslation = false

      /** The language that ends before [position] and how many words it takes, two for “pt-BR”. */
      fun languageBefore(position: Int): Pair<String, Int>? {
        val last = words.getOrNull(position - 1) ?: return null
        val code = words.getOrNull(position - 2)
        if (code != null && code.value.length <= 3 && region.matches(last.value) && stem.substring(code.range.last + 1, last.range.first) == "-") {
          languageOf(code.value)?.let { return it to 2 }
        }
        return languageOf(last.value)?.let { it to 1 }
      }

      while (end > 0) {
        val mark = words[end - 1].value
        when (mark.lowercase()) {
          "ai" -> isTranslation = true
          "forced" -> isForced = true
          // “hi” is also Hindi, unless another language comes before it.
          in soundMarks -> if (mark.lowercase() == "hi" && languageBefore(end - 1) == null) break else describesSounds = true
          in scripts -> if (languageBefore(end - 1) == null) break
          else -> break
        }
        end--
      }
      languageBefore(end)?.let { (code, count) ->
        language = code
        end -= count
      }
      val title = if (end < words.size) stem.substring(0, words[end].range.first) else stem
      return SubtitleFileName(title.trim(' ', '.', '_', '-', '(', '['), language, isForced, describesSounds, isTranslation)
    }

    /** Short words are only a language when they are written like a code: “it”, not “It”. */
    private fun languageOf(name: String): String? =
      name
        .takeIf { it.all(Char::isLetter) && (it.length >= 4 || it == it.lowercase() || it == it.uppercase()) }
        ?.let(::languageCode)
  }
}
