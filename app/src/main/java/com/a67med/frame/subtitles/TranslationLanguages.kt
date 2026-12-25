/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.subtitles

import java.util.Locale

/** Languages that subtitles can be translated to, with the names that the translator is asked for. */
internal object TranslationLanguages {
  private val names =
    linkedMapOf(
      "ar" to "Arabic", "en" to "English", "es" to "Spanish", "fr" to "French", "de" to "German", "it" to "Italian",
      "pt" to "Portuguese", "ru" to "Russian", "zh" to "Chinese (Simplified)", "zh-TW" to "Chinese (Traditional)",
      "ja" to "Japanese", "ko" to "Korean", "tr" to "Turkish", "hi" to "Hindi", "id" to "Indonesian", "nl" to "Dutch",
      "pl" to "Polish", "uk" to "Ukrainian", "sv" to "Swedish", "no" to "Norwegian", "da" to "Danish", "fi" to "Finnish",
      "el" to "Greek", "cs" to "Czech", "ro" to "Romanian", "hu" to "Hungarian", "he" to "Hebrew", "fa" to "Persian",
      "ur" to "Urdu", "vi" to "Vietnamese", "th" to "Thai", "ms" to "Malay", "bn" to "Bengali", "ca" to "Catalan",
      "hr" to "Croatian", "sr" to "Serbian", "sk" to "Slovak", "sl" to "Slovenian", "bg" to "Bulgarian", "et" to "Estonian",
      "lv" to "Latvian", "lt" to "Lithuanian", "af" to "Afrikaans", "sw" to "Swahili", "ta" to "Tamil", "te" to "Telugu",
    )

  /** Codes with their names, by name. */
  val byCode: Map<String, String> = names.entries.sortedBy { it.value }.associate { it.key to it.value }

  val all: List<String> = byCode.values.toList()

  fun find(text: String): List<String> = all.filter { it.contains(text.trim(), ignoreCase = true) }

  /** Two letters, to compare with the language of a subtitle. */
  fun codeOf(name: String): String? = names.entries.firstOrNull { it.value == name }?.key?.substringBefore('-')

  /**
   * The likeliest languages first: those chosen for translations, then those preferred for subtitles, then the
   * language of the phone. Both lists are codes with commas between them.
   */
  fun suggestions(
    chosen: String,
    preferred: String,
    phone: Locale = Locale.getDefault(),
  ): List<String> {
    fun named(code: String): String? = names[code] ?: languageCode(code)?.let(names::get)
    val codes = (chosen.split(',') + preferred.split(',')).map(String::trim).filter(String::isNotEmpty)
    return (codes.mapNotNull(::named) + listOfNotNull(named(phone.language), "English")).distinct().take(MAX_SUGGESTIONS)
  }

  private const val MAX_SUGGESTIONS = 6
}
