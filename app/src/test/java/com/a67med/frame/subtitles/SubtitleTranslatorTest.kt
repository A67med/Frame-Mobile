// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class SubtitleTranslatorTest {
  private class Memory(
    var words: Map<Int, String> = emptyMap(),
  ) : TranslationMemory {
    override fun load() = words

    override fun save(words: Map<Int, String>) {
      this.words = words.toMap()
    }

    override fun clear() {
      words = emptyMap()
    }
  }

  private val file = (1..50).joinToString("\n\n") { "$it\n00:00:%02d,000 --> 00:00:%02d,500\nLine $it".format(it, it) }
  private val rests = mutableListOf<Long>()
  private val parts = mutableListOf<String>()

  private fun translator(
    memory: TranslationMemory = Memory(),
    ask: (String) -> String,
  ) = SubtitleTranslator(memory, rest = { rests += it }) { part, _ ->
    parts += part
    ask(part)
  }

  private fun german(part: String) = part.replace("Line", "Zeile")

  @Test
  fun `a file is translated in parts`() =
    runBlocking {
      val steps = mutableListOf<TranslationProgress>()
      val result = translator { german(it) }.translate(file, "German") { steps += it }
      assertEquals(file.replace("Line", "Zeile"), result)
      assertEquals(3, parts.size)
      assertEquals(listOf(0, 20, 40, 50), steps.map { it.done })
      assertEquals(1f, steps.last().fraction)
      // Times are not worth paying for.
      assertFalse(parts.any { "00:00" in it })
      assertTrue(rests.isEmpty())
    }

  @Test
  fun `a stopped translation goes on where it was`() {
    val memory = Memory()
    assertThrows(CancellationException::class.java) {
      runBlocking {
        translator(memory) {
          if (parts.size == 3) throw CancellationException()
          german(it)
        }.translate(file, "German")
      }
    }
    assertEquals(40, memory.words.size)
    parts.clear()
    val result = runBlocking { translator(memory) { german(it) }.translate(file, "German") }
    assertEquals(file.replace("Line", "Zeile"), result)
    assertEquals(1, parts.size)
    assertTrue("What is finished needs no memory", memory.words.isEmpty())
  }

  @Test
  fun `a provider that is busy is asked again`() =
    runBlocking {
      var failures = 0
      val steps = mutableListOf<TranslationProgress>()
      val result =
        translator {
          if (failures++ < 2) throw Exception("Groq returned HTTP 429: slow down")
          german(it)
        }.translate(file, "German") { steps += it }
      assertEquals(file.replace("Line", "Zeile"), result)
      assertEquals(listOf(2_000L, 6_000L), rests)
      assertEquals(2, steps.count { it.isWaiting })
    }

  @Test
  fun `a wrong key is not tried again`() {
    assertThrows(Exception::class.java) { runBlocking { translator { throw Exception("OpenAI returned HTTP 401: no") }.translate(file, "German") } }
    assertEquals(1, parts.size)
    parts.clear()
    assertThrows(IOException::class.java) { runBlocking { translator { throw UnknownHostException() }.translate(file, "German") } }
    assertEquals("Three pauses, then it gives up", 4, parts.size)
  }

  @Test
  fun `only texts that are missing are asked for again`() =
    runBlocking {
      val result =
        translator { part ->
          val lines = german(part).lines()
          if (parts.size == 1) lines.filterIndexed { index, _ -> index != 4 && index != 7 }.joinToString("\n") else lines.joinToString("\n")
        }.translate(file, "German")
      assertEquals(file.replace("Line", "Zeile"), result)
      assertEquals("[1] Line 5\n[2] Line 8", parts[1])
    }

  @Test
  fun `a model that leaves out most of the texts is not accepted`() {
    val error = assertThrows(IncompleteTranslationException::class.java) { runBlocking { translator { "Sorry, I cannot help with that." }.translate(file, "German") } }
    assertTrue(translationProblem(error).contains("model"))
  }

  @Test
  fun `a line that is never translated stays as it was`() =
    runBlocking {
      val result = translator { part -> german(part).lines().filterNot { it.endsWith("Zeile 7") }.joinToString("\n") }.translate(file, "German")
      assertTrue(result.contains("\nLine 7\n"))
      assertTrue(result.contains("\nZeile 8\n"))
    }

  @Test
  fun `music notes and numbers are not sent`() =
    runBlocking {
      val short = "1\n00:00:01,000 --> 00:00:02,000\n♪♪\n\n2\n00:00:03,000 --> 00:00:04,000\n1984\n\n3\n00:00:05,000 --> 00:00:06,000\nLine"
      assertEquals(short.replace("Line", "Zeile"), translator { german(it) }.translate(short, "German"))
      assertEquals(listOf("[1] Line"), parts)
    }

  @Test
  fun `answers are read however they are written`() {
    val answer = "```\n[1] Hallo\n [2]  - Wie geht's?\n- Gut!\n[3]\n[9] unbekannt\n```"
    assertEquals(mapOf(0 to "Hallo", 1 to "- Wie geht's?\n- Gut!", 2 to "[9] unbekannt"), SubtitleTranslator.answersIn(answer, 3))
    assertEquals(emptyMap<Int, String>(), SubtitleTranslator.answersIn("Nothing to see", 3))
    assertEquals(mapOf(1 to "Zwei"), SubtitleTranslator.answersIn("Here you go:\n[2] Zwei\n[1] Eins", 1 + 1).filterKeys { it == 1 }.mapValues { it.value.lines().first() })
  }

  @Test
  fun `problems are explained without jargon`() {
    assertEquals("There is no internet connection", translationProblem(UnknownHostException("api.example.com")))
    assertEquals("The AI provider did not accept your API key", translationProblem(Exception("X at https://… returned HTTP 401: bad")))
    assertEquals("The AI provider is busy, or your limit is used up. Try again later.", translationProblem(Exception("HTTP 429")))
    assertEquals("No AI model selected", translationProblem(Exception("No AI model selected")))
    assertEquals("The translation did not work", translationProblem(Exception()))
  }
}
