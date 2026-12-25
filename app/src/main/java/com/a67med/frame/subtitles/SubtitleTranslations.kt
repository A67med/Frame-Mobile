/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import android.content.Context
import android.net.Uri
import app.gyrolet.mpvrx.repository.subtitle.OnlineSubtitleFileStore
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

enum class TranslationStep { RUNNING, STOPPED, FAILED, DONE }

/** The translation that runs, or the last one that did. */
data class SubtitleTranslation(
  /** Tells one run from the next. */
  val run: Int,
  val trackId: Int,
  val language: String,
  val step: TranslationStep = TranslationStep.RUNNING,
  val progress: TranslationProgress = TranslationProgress(0, 0),
  val problem: String? = null,
) {
  val isRunning: Boolean get() = step == TranslationStep.RUNNING

  val headline: String
    get() =
      when (step) {
        TranslationStep.RUNNING -> "Translating to $language"
        TranslationStep.STOPPED -> "Translation to $language stopped"
        TranslationStep.FAILED -> "Translation to $language failed"
        TranslationStep.DONE -> "Translated to $language"
      }

  val detail: String
    get() =
      when (step) {
        TranslationStep.RUNNING ->
          when {
            progress.total == 0 -> "Reading the subtitle"
            progress.isWaiting -> "$percent · The AI provider is busy. Trying again."
            else -> "$percent · ${progress.done} of ${progress.total} lines"
          }
        TranslationStep.STOPPED -> if (progress.done == 0) "No line was translated yet." else "$percent is translated and stays on this device."
        TranslationStep.FAILED -> listOfNotNull(problem?.trimEnd('.')?.let { "$it." }, "$percent is translated and stays on this device.".takeIf { progress.done > 0 }).joinToString(" ")
        TranslationStep.DONE -> "It is shown now, and it is saved for the next time."
      }

  val percent: String get() = "${(progress.fraction * 100).toInt()}%"
}

/** What there is of a translation before it starts. */
data class TranslationSoFar(
  val isSaved: Boolean = false,
  /** From 0 to 1, of one that was stopped. */
  val done: Float = 0f,
)

/** A subtitle that is there as a file. */
internal class SubtitleSource(
  val fileName: String,
  val text: String,
)

/** Keeps finished translations with the video they belong to, so that none is paid for twice. */
internal class SavedTranslations(
  private val context: Context,
  private val files: OnlineSubtitleFileStore,
) {
  fun find(
    source: SubtitleSource,
    language: String,
    videoTitle: String,
  ): Uri? {
    val name = nameOf(source.fileName, language)
    // Earlier versions kept all of them in one folder, where videos with files of the same name got mixed up.
    val old = File(File(context.getExternalFilesDir(null) ?: context.filesDir, "Subtitles"), name).takeIf(File::isFile)?.let(Uri::fromFile)
    return listOfNotNull(files.find(videoTitle, name), old).firstOrNull { place ->
      val translated = runCatching { context.contentResolver.openInputStream(place)?.use { it.readBytes().decodeToString() } }.getOrNull()
      translated != null && isMadeFrom(source.text, translated)
    }
  }

  fun save(
    source: SubtitleSource,
    language: String,
    videoTitle: String,
    translated: String,
  ): Uri = files.write(videoTitle, nameOf(source.fileName, language), translated.toByteArray())

  internal companion object {
    private val time = Regex("""\d{1,2}:\d{2}:\d{2}[.,]\d{2,3}""")

    fun nameOf(
      fileName: String,
      language: String,
    ): String = "${fileName.substringBeforeLast('.').ifBlank { "subtitle" }}.${language.replace(' ', '_')}.AI.${fileName.substringAfterLast('.', "srt")}"

    /** Translating changes the words and never the times. */
    fun isMadeFrom(
      source: String,
      translated: String,
    ): Boolean = timesIn(source) == timesIn(translated)

    private fun timesIn(text: String): List<String> = time.findAll(text).take(60).map { it.value }.toList()
  }
}

/**
 * The text of a subtitle file. Old files do not say how their letters are stored, but the [language] of a
 * subtitle nearly always tells.
 */
internal fun decodeSubtitle(
  bytes: ByteArray,
  language: String?,
): String {
  fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
  return when {
    startsWith(0xEF, 0xBB, 0xBF) -> bytes.decodeToString(3)
    startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    else ->
      try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
      } catch (_: CharacterCodingException) {
        String(bytes, charsetOf(language))
      }
  }
}

private fun charsetOf(language: String?): Charset {
  val name =
    when (language) {
      "ar", "fa", "ur" -> "windows-1256"
      "ru", "uk", "bg", "sr", "mk", "be" -> "windows-1251"
      "el" -> "windows-1253"
      "tr", "az" -> "windows-1254"
      "he", "yi" -> "windows-1255"
      "et", "lv", "lt" -> "windows-1257"
      "vi" -> "windows-1258"
      "pl", "cs", "sk", "hu", "ro", "hr", "sl", "bs", "sq" -> "windows-1250"
      "th" -> "windows-874"
      "ja" -> "Shift_JIS"
      "ko" -> "EUC-KR"
      "zh" -> "GB18030"
      else -> "windows-1252"
    }
  return if (Charset.isSupported(name)) Charset.forName(name) else Charsets.ISO_8859_1
}
