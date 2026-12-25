/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.preferences.GesturePreferences
import com.a67med.frame.core.FramePreferences
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext

class MainPagerTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  @get:Rule val compose = createEmptyComposeRule()
  private val allLabels = listOf("Home", "Music", "Library", "Radar", "Settings")

  private fun tab(label: String) = (hasText(label) or hasContentDescription(label)) and
    SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)

  private fun waitFor(label: String, expectedLabels: List<String> = allLabels) {
    try {
      compose.waitUntil(30000) { compose.onAllNodes(tab(label) and isSelected()).fetchSemanticsNodes().size == 1 }
    } catch (timeout: ComposeTimeoutException) {
      val selected = expectedLabels.filter { compose.onAllNodes(tab(it) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
      throw AssertionError("Expected $label, selected tabs were $selected", timeout)
    }
  }

  private fun swipe(page: String, left: Boolean) {
    // Target a safe horizontal-swipe band on each page, clear of nested horizontal pagers,
    // carousels, and the bottom navigation bar.
    val root = compose.onRoot()
    val rootBounds = root.fetchSemanticsNode().boundsInRoot
    val y =
      when (page) {
        "Home" -> {
          val anchor = compose.onNodeWithText("Open file").performScrollTo().fetchSemanticsNode()
          anchor.boundsInRoot.center.y - rootBounds.top
        }
        "Music" -> {
          // Swipe across the Music header bar so the nested Songs/Albums/Artists pager does not intercept it.
          val header =
            compose.onAllNodesWithText("Music").fetchSemanticsNodes()
              .filter { !it.boundsInRoot.isEmpty }
              .minByOrNull { it.boundsInRoot.top }
          if (header != null) header.boundsInRoot.center.y - rootBounds.top else rootBounds.height * 0.14f
        }
        "Settings" -> {
          // Swipe across the non-clickable Settings top bar so disabling page swipes never
          // turns a horizontal drag across a full-width Settings row into a row click.
          val header =
            compose.onAllNodesWithText("Settings").fetchSemanticsNodes()
              .filter { !it.boundsInRoot.isEmpty }
              .minByOrNull { it.boundsInRoot.top }
          if (header != null) header.boundsInRoot.center.y - rootBounds.top else rootBounds.height * 0.10f
        }
        "Radar" -> {
          // The pictures at the top turn their own pages, so swipe across the heading below them.
          val heading =
            compose.onAllNodesWithText("Trending this week").fetchSemanticsNodes()
              .firstOrNull { !it.boundsInRoot.isEmpty }
          if (heading != null) heading.boundsInRoot.center.y - rootBounds.top else rootBounds.height * 0.45f
        }
        else -> rootBounds.height * 0.45f
      }
    root.performTouchInput {
      val near = Offset(width * .15f, y)
      val far = Offset(width * .85f, y)
      if (left) swipe(far, near, 250) else swipe(near, far, 250)
    }
    compose.waitForIdle()
  }

  @Test fun swipingAndTappingShareTheSelectedPage() {
    val context = instrumentation.targetContext
    val setup = context.getSharedPreferences("frame_setup", 0)
    val wasComplete = setup.all["complete"] as? Boolean
    val setting = GlobalContext.get().get<GesturePreferences>().mainPageSwipesEnabled
    val framePrefs = GlobalContext.get().get<FramePreferences>()
    val previousSwipes = if (setting.isSet()) setting.get() else null
    val previousShowMusic = framePrefs.showMusicTab.get()
    val previousShowRadar = framePrefs.showRadarTab.get()
    try {
      setup.edit().putBoolean("complete", true).commit()
      setting.set(true)
      framePrefs.showMusicTab.set(true)
      framePrefs.showRadarTab.set(true)
      ActivityScenario.launch(MainActivity::class.java).use {
        waitFor("Home")
        for ((from, to) in allLabels.zipWithNext()) {
          swipe(from, left = true)
          waitFor(to)
        }
        // Swiping past the last tab stays on Settings.
        swipe("Settings", left = true)
        waitFor("Settings")
        for ((from, to) in allLabels.reversed().zipWithNext()) {
          swipe(from, left = false)
          waitFor(to)
        }

        // Tapping tabs shares selection state cleanly with the pager.
        compose.onNode(tab("Library")).performClick()
        waitFor("Library")
        compose.onNode(tab("Settings")).performClick()
        waitFor("Settings")

        // Disabling page swipes prevents swipe navigation while keeping tab selection intact.
        setting.set(false)
        compose.waitForIdle()
        swipe("Settings", left = false)
        waitFor("Settings")

        // Hiding optional tabs keeps the remaining tabs selectable and swipeable.
        framePrefs.showMusicTab.set(false)
        framePrefs.showRadarTab.set(false)
        setting.set(true)
        compose.waitForIdle()
        val reducedLabels = listOf("Home", "Library", "Settings")
        waitFor("Settings", reducedLabels)
        compose.onNode(tab("Home")).performClick()
        waitFor("Home", reducedLabels)
        swipe("Home", left = true)
        waitFor("Library", reducedLabels)
      }
    } finally {
      if (previousSwipes == null) setting.delete() else setting.set(previousSwipes)
      framePrefs.showMusicTab.set(previousShowMusic)
      framePrefs.showRadarTab.set(previousShowRadar)
      val editor = setup.edit()
      if (wasComplete == null) editor.remove("complete") else editor.putBoolean("complete", wasComplete)
      editor.commit()
    }
  }
}
