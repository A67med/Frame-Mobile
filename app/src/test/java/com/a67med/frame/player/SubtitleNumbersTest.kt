// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleNumbersTest {
  @Test
  fun `embedded subtitles keep their numbers`() {
    val numbers = SubtitleNumbers(embedded = 3, saved = listOf("a"), attached = mapOf(4 to "a"))
    assertEquals(2, numbers.toSave(2))
    assertEquals(2, numbers.toChoose(2))
    assertEquals("Subtitles can be off", 0, numbers.toChoose(0))
    assertEquals(-1, numbers.toChoose(-1))
  }

  @Test
  fun `a file is found again in another order`() {
    val before = SubtitleNumbers(embedded = 2, saved = listOf("a", "b"), attached = mapOf(3 to "a", 4 to "b"))
    val number = before.toSave(4)
    val after = SubtitleNumbers(embedded = 2, saved = listOf("a", "b"), attached = mapOf(3 to "b", 4 to "a"))
    assertEquals(3, after.toChoose(number))
  }

  @Test
  fun `numbers have no gaps when a file was taken off`() {
    val before = SubtitleNumbers(embedded = 0, saved = listOf("b"), attached = mapOf(2 to "b"))
    assertEquals(1, before.toSave(2))
    assertEquals(1, SubtitleNumbers(embedded = 0, saved = listOf("b"), attached = mapOf(1 to "b")).toChoose(1))
  }

  @Test
  fun `files next to the video come after those that are saved`() {
    val before = SubtitleNumbers(embedded = 1, saved = listOf("mine"), attached = mapOf(2 to "beside", 3 to "mine"))
    assertEquals(3, before.toSave(2))
    val early = SubtitleNumbers(embedded = 1, saved = listOf("mine"), attached = mapOf(2 to "mine"))
    assertNull("It is not found yet", early.toChoose(3))
    val later = SubtitleNumbers(embedded = 1, saved = listOf("mine"), attached = mapOf(2 to "mine", 3 to "beside"))
    assertEquals(3, later.toChoose(3))
  }

  @Test
  fun `a file that is gone is not replaced by another one`() {
    val numbers = SubtitleNumbers(embedded = 1, saved = listOf("gone", "here"), attached = mapOf(2 to "here"))
    assertNull(numbers.toChoose(2))
    assertEquals(2, numbers.toChoose(3))
  }
}
