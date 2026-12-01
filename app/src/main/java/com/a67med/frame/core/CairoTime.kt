/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.core

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Timezone and release-date engine for Frame.
 *
 * Rules:
 * - Actual timestamps (containing an explicit time/offset, e.g. `2026-11-20T08:00:00Z`) are
 *   converted to Africa/Cairo for display.
 * - Date-only values (`YYYY-MM-DD`, or TMDB midnight-UTC placeholders like `2026-11-20T00:00:00.000Z`
 *   that represent calendar dates rather than scheduled release hours) preserve their exact
 *   calendar day without inventing a time or shifting dates across timezones.
 */
object CairoTime {
  val CAIRO_ZONE: ZoneId = ZoneId.of("Africa/Cairo")

  private val DATE_ONLY_REGEX = Regex("^(\\d{4}-\\d{2}-\\d{2})$")
  private val MIDNIGHT_UTC_REGEX = Regex("^(\\d{4}-\\d{2}-\\d{2})T00:00:00(?:\\.0+)?(?:Z|\\+00:00)$")
  private val DISPLAY_DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
  private val DISPLAY_DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.US)
  private val MONTH_YEAR_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

  data class ParsedReleaseDate(
    val calendarDate: LocalDate,
    val cairoDateTime: ZonedDateTime?,
    val isDateOnly: Boolean,
  ) {
    val isoDay: String get() = calendarDate.toString()

    fun formatDisplay(): String =
      if (isDateOnly || cairoDateTime == null) {
        calendarDate.format(DISPLAY_DATE_FORMAT)
      } else {
        "${cairoDateTime.format(DISPLAY_DATE_TIME_FORMAT)} Cairo"
      }

    fun formatMonthGroup(): String = calendarDate.format(MONTH_YEAR_FORMAT)

    fun formatRelative(today: LocalDate = todayCairo()): String {
      val diff = ChronoUnit.DAYS.between(today, calendarDate)
      return when {
        diff == 0L -> "Today"
        diff == 1L -> "Tomorrow"
        diff == -1L -> "Yesterday"
        diff in 2L..14L -> "In $diff days"
        diff in -14L..-2L -> "${-diff} days ago"
        else -> formatDisplay()
      }
    }
  }

  fun todayCairo(now: Instant = Instant.now()): LocalDate = now.atZone(CAIRO_ZONE).toLocalDate()

  fun parseReleaseDate(raw: String?): ParsedReleaseDate? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null

    // 1. Pure ISO date-only YYYY-MM-DD: never shift or invent a timestamp.
    DATE_ONLY_REGEX.matchEntire(trimmed)?.let { match ->
      val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull() ?: return null
      return ParsedReleaseDate(calendarDate = date, cairoDateTime = null, isDateOnly = true)
    }

    // 2. TMDB release_dates encodes date-only values as YYYY-MM-DDT00:00:00.000Z.
    //    Preserve calendar day strictly without shifting to Africa/Cairo +2h midnight.
    MIDNIGHT_UTC_REGEX.matchEntire(trimmed)?.let { match ->
      val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull() ?: return null
      return ParsedReleaseDate(calendarDate = date, cairoDateTime = null, isDateOnly = true)
    }

    // 3. Genuine timestamp with non-midnight time: convert accurately to Africa/Cairo.
    val instant =
      runCatching { Instant.parse(trimmed) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(trimmed).toInstant() }.getOrNull()
    if (instant != null) {
      val cairoZdt = instant.atZone(CAIRO_ZONE)
      return ParsedReleaseDate(
        calendarDate = cairoZdt.toLocalDate(),
        cairoDateTime = cairoZdt,
        isDateOnly = false,
      )
    }

    // 4. Fallback prefix YYYY-MM-DD if trailing text exists
    if (trimmed.length >= 10) {
      val prefix = trimmed.substring(0, 10)
      if (DATE_ONLY_REGEX.matches(prefix)) {
        val date = runCatching { LocalDate.parse(prefix) }.getOrNull() ?: return null
        return ParsedReleaseDate(calendarDate = date, cairoDateTime = null, isDateOnly = true)
      }
    }
    return null
  }
}
