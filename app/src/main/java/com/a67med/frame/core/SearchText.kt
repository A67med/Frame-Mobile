/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import java.text.Normalizer
import java.util.Locale

/** Two spellings of a name that mean the same: letter case, accents and spacing do not count. */
fun searchKey(text: String): String {
  val trimmed = text.trim()
  val plain =
    if (trimmed.all { it.code < 128 }) {
      trimmed
    } else {
      Normalizer.normalize(trimmed, Normalizer.Form.NFD).replace(COMBINING_MARKS, "")
    }
  return plain.lowercase(Locale.ROOT).replace(SPACES, " ")
}

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")

/** The words of a search, in the form [searchKey] gives to names. */
fun searchWords(query: String): List<String> = searchKey(query).split(' ').filter { it.isNotEmpty() }

/**
 * How well a name fits a search, 0 being best: the name itself, a name that starts with the search, one
 * with a word that does, one that has it anywhere, and one that was found for another reason.
 */
internal fun distanceOf(
  name: String,
  text: String,
): Int {
  val key = searchKey(name)
  return when {
    key == text -> 0
    key.startsWith(text) -> 1
    " $text" in key -> 2
    text in key -> 3
    else -> 4
  }
}

/** The closest names first. Names that fit equally well stay in their order. */
internal fun <T> List<T>.closestFirst(
  text: String,
  name: (T) -> String,
): List<T> = if (size < 2) this else map { distanceOf(name(it), text) to it }.sortedBy { it.first }.map { it.second }
