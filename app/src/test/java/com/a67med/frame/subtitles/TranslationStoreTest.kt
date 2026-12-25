// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TranslationStoreTest {
  @get:Rule val temporary = TemporaryFolder()

  private val folder by lazy { File(temporary.root, "translations") }
  private val store by lazy { TranslationStore(folder) }

  @Test
  fun `a stopped translation goes on where it was`() {
    val words = mapOf(0 to "Bonjour", 4 to "Merci — «à demain»")
    store.memoryOf("1\nHello", "French").save(words)
    assertEquals(words, store.memoryOf("1\nHello", " french ").load())
    assertTrue(store.memoryOf("1\nHello", "German").load().isEmpty())
    assertTrue(store.memoryOf("1\nHello there", "French").load().isEmpty())
    assertEquals(1, folder.listFiles()?.size)
  }

  @Test
  fun `finishing one translation leaves the others`() {
    val french = store.memoryOf("text", "French")
    val german = store.memoryOf("text", "German")
    french.save(mapOf(1 to "un"))
    german.save(mapOf(1 to "eins"))
    french.clear()
    assertTrue(french.load().isEmpty())
    assertEquals(mapOf(1 to "eins"), german.load())
    assertTrue(store.size() > 0)
    store.clear()
    assertTrue(german.load().isEmpty())
    assertEquals(0, store.size())
  }

  @Test
  fun `a damaged file is an empty one`() {
    val memory = store.memoryOf("text", "French")
    memory.save(mapOf(1 to "un"))
    folder.listFiles()!!.single().writeText("{\"words\":{\"1\":")
    assertTrue(memory.load().isEmpty())
    memory.save(mapOf(2 to "deux"))
    assertEquals(mapOf(2 to "deux"), memory.load())
  }

  @Test
  fun `what nobody came back to is forgotten after a month`() {
    val day = 24 * 60 * 60 * 1000L
    val old = store.memoryOf("old", "French")
    val recent = store.memoryOf("recent", "French")
    old.save(mapOf(1 to "un"))
    val now = System.currentTimeMillis()
    folder.listFiles()!!.single().setLastModified(now - 31 * day)
    recent.save(mapOf(1 to "un"))
    store.forgetOld(now)
    assertTrue(old.load().isEmpty())
    assertEquals(mapOf(1 to "un"), recent.load())
  }
}
