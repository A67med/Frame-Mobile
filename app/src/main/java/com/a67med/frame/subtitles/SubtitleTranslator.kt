/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException

data class TranslationProgress(
  val done: Int,
  val total: Int,
  /** The provider did not answer. It is asked again in a moment. */
  val isWaiting: Boolean = false,
) {
  val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
}

/** Where finished parts of a translation are kept, so that a stopped one goes on from there. */
internal interface TranslationMemory {
  fun load(): Map<Int, String>

  fun save(words: Map<Int, String>)

  fun clear()
}

/**
 * Translates the words of a subtitle file in small parts. [ask] sends one part to a language model with
 * directions on how to answer.
 */
internal class SubtitleTranslator(
  private val memory: TranslationMemory,
  private val rest: suspend (milliseconds: Long) -> Unit = { delay(it) },
  private val ask: suspend (part: String, directions: String) -> String,
) {
  suspend fun translate(
    file: String,
    language: String,
    onProgress: (TranslationProgress) -> Unit = {},
  ): String {
    val subtitle = SubtitleTexts.of(file) ?: throw UnreadableSubtitleException()
    val spoken = spokenIn(subtitle)
    val words = memory.load().filterKeys(spoken.mapTo(hashSetOf()) { it.index }::contains).toMutableMap()
    val directions = directionsFor(language)

    fun report(isWaiting: Boolean = false) = onProgress(TranslationProgress(words.size, spoken.size, isWaiting))
    report()
    for (part in spoken.filter { it.index !in words }.chunked(PART_SIZE)) {
      currentCoroutineContext().ensureActive()
      words += translatePart(part, directions) { report(isWaiting = true) }
      memory.save(words)
      report()
    }
    memory.clear()
    return subtitle.with(words)
  }

  private suspend fun translatePart(
    part: List<IndexedValue<String>>,
    directions: String,
    onWait: () -> Unit,
  ): Map<Int, String> {
    val found = mutableMapOf<Int, String>()
    var missing = part
    repeat(ATTEMPTS) {
      if (missing.isEmpty()) return found
      val answer = askPatiently(numbered(missing.map { it.value }), directions, onWait)
      answersIn(answer, missing.size).forEach { (position, text) -> found[missing[position].index] = text }
      missing = missing.filter { it.index !in found }
    }
    // A line or two that a model leaves out again and again is better than no subtitles at all.
    if (missing.size > part.size / 4) throw IncompleteTranslationException()
    missing.forEach { found[it.index] = it.value }
    return found
  }

  private suspend fun askPatiently(
    part: String,
    directions: String,
    onWait: () -> Unit,
  ): String {
    for (pause in PAUSES_MS) {
      try {
        return ask(part, directions)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        if (!isPassing(error)) throw error
        onWait()
        rest(pause)
      }
    }
    return ask(part, directions)
  }

  companion object {
    /** Few enough to be answered in one piece, and enough to understand a conversation. */
    const val PART_SIZE = 20
    private const val ATTEMPTS = 3
    private val PAUSES_MS = listOf(2_000L, 6_000L, 15_000L)
    private val marker = Regex("""^\s*\[(\d+)]\s?(.*)$""")
    private val passingStatus = setOf(408, 409, 425, 429, 500, 502, 503, 504, 529)

    private fun directionsFor(language: String) =
      """
      TARGET LANGUAGE: $language
      INPUT: Subtitle texts in the order they are spoken. Every text starts with its number in square brackets, such as [3]. There are no timestamps.
      OUTPUT: The same numbers in the same order, each followed by the translation of its text. Keep line breaks and formatting tags such as <i> or {\i1}. Never merge, split or leave out texts. Add nothing else.
      """.trimIndent()

    /** Music notes and numbers are the same everywhere. */
    private fun spokenIn(subtitle: SubtitleTexts) = subtitle.texts.withIndex().filter { (_, text) -> text.any(Char::isLetter) }

    fun finishedPart(
      file: String,
      memory: TranslationMemory,
    ): Float {
      val finished = memory.load().size
      val all = if (finished == 0) 0 else SubtitleTexts.of(file)?.let { spokenIn(it).size } ?: 0
      return if (all == 0) 0f else (finished.toFloat() / all).coerceAtMost(1f)
    }

    internal fun numbered(texts: List<String>): String = texts.withIndex().joinToString("\n") { (index, text) -> "[${index + 1}] $text" }

    /** The translations in an [answer] by their position. A model may leave some out. */
    internal fun answersIn(
      answer: String,
      count: Int,
    ): Map<Int, String> {
      val found = linkedMapOf<Int, MutableList<String>>()
      var last = 0
      for (line in answer.lines()) {
        if (line.trimStart().startsWith("```")) continue
        val start = marker.matchEntire(line)
        val number = start?.groupValues?.get(1)?.toIntOrNull()
        if (number != null && number in last + 1..count) {
          last = number
          found[number - 1] = mutableListOf(start.groupValues[2])
        } else if (last > 0) {
          found.getValue(last - 1) += line
        }
      }
      return found.mapValues { (_, lines) -> lines.joinToString("\n").trim() }.filterValues(String::isNotEmpty)
    }

    /** Whether trying again in a moment may help. */
    internal fun isPassing(error: Throwable): Boolean = error is IOException || httpStatus(error) in passingStatus

    internal fun httpStatus(error: Throwable): Int? = Regex("""HTTP (\d{3})""").find(error.message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
  }
}

internal class UnreadableSubtitleException : Exception("There is no text in this subtitle that can be translated")

internal class IncompleteTranslationException : Exception("The AI model left out parts of the translation. Another model may do better.")

/** What went wrong, for someone who only wants to watch a movie. */
internal fun translationProblem(error: Throwable): String {
  val status = SubtitleTranslator.httpStatus(error)
  return when {
    error is java.net.UnknownHostException || error is java.net.ConnectException -> "There is no internet connection"
    error is java.net.SocketTimeoutException -> "The AI provider took too long to answer"
    status == 401 || status == 403 -> "The AI provider did not accept your API key"
    status == 402 -> "Your balance with the AI provider is used up"
    status == 404 -> "The AI provider does not know the chosen model"
    status == 429 -> "The AI provider is busy, or your limit is used up. Try again later."
    status != null && status >= 500 -> "The AI provider has a problem right now. Try again later."
    else -> error.message?.takeIf { it.isNotBlank() } ?: "The translation did not work"
  }
}
