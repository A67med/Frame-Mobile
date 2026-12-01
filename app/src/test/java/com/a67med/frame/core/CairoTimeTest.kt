package com.a67med.frame.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CairoTimeTest {
  @Test
  fun dateOnlyPreservesExactCalendarDayWithoutTime() {
    val parsed = CairoTime.parseReleaseDate("2026-12-01")
    assertNotNull(parsed)
    assertTrue(parsed!!.isDateOnly)
    assertNull(parsed.cairoDateTime)
    assertEquals(LocalDate.of(2026, 12, 1), parsed.calendarDate)
    assertEquals("Dec 1, 2026", parsed.formatDisplay())
  }

  @Test
  fun tmdbMidnightUtcPlaceholderPreservesDateOnlyWithoutShiftingDay() {
    val parsed = CairoTime.parseReleaseDate("2026-11-20T00:00:00.000Z")
    assertNotNull(parsed)
    assertTrue(parsed!!.isDateOnly)
    assertEquals(LocalDate.of(2026, 11, 20), parsed.calendarDate)
    assertEquals("Nov 20, 2026", parsed.formatDisplay())
  }

  @Test
  fun realTimestampConvertsAccuratelyToAfricaCairo() {
    // 22:30 UTC in winter (EET = UTC+2) is 00:30 next calendar day in Africa/Cairo
    val parsed = CairoTime.parseReleaseDate("2026-12-01T22:30:00Z")
    assertNotNull(parsed)
    assertFalse(parsed!!.isDateOnly)
    assertNotNull(parsed.cairoDateTime)
    assertEquals(LocalDate.of(2026, 12, 2), parsed.calendarDate)
    assertEquals(0, parsed.cairoDateTime!!.hour)
    assertEquals(30, parsed.cairoDateTime!!.minute)
    assertTrue(parsed.formatDisplay().contains("Cairo"))
  }

  @Test
  fun relativeDateLabelsMatchExpectedOffsets() {
    val today = LocalDate.of(2026, 12, 1)
    assertEquals("Today", CairoTime.parseReleaseDate("2026-12-01")!!.formatRelative(today))
    assertEquals("Tomorrow", CairoTime.parseReleaseDate("2026-12-02")!!.formatRelative(today))
    assertEquals("Yesterday", CairoTime.parseReleaseDate("2026-11-30")!!.formatRelative(today))
    assertEquals("In 5 days", CairoTime.parseReleaseDate("2026-12-06")!!.formatRelative(today))
  }
}
