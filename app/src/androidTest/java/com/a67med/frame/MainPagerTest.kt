/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.preferences.GesturePreferences
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext

class MainPagerTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  @get:Rule val compose = createEmptyComposeRule()
  private val labels = listOf("Home", "Library", "Radar", "Settings")

  private fun tab(label: String) = (hasText(label) or hasContentDescription(label)) and
    SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)

  private fun waitFor(label: String) {
    try {
      compose.waitUntil(30000) { compose.onAllNodes(tab(label) and isSelected()).fetchSemanticsNodes().size == 1 }
    } catch (timeout: ComposeTimeoutException) {
      val selected = labels.filter { compose.onAllNodes(tab(it) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
      throw AssertionError("Expected $label, selected tabs were $selected", timeout)
    }
  }

  private fun swipe(page: String, left: Boolean) {
    // Target a displayed row inside the page, clear of nested carousels and the navigation island.
    val root = compose.onRoot()
    val anchor = if (page == "Home") {
      compose.onNodeWithText("Open file").performScrollTo().fetchSemanticsNode()
    } else {
      compose.onAllNodesWithText(page).fetchSemanticsNodes()
        .filter { !it.boundsInRoot.isEmpty }.minBy { it.boundsInRoot.top }
    }
    val y = anchor.boundsInRoot.center.y - root.fetchSemanticsNode().boundsInRoot.top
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
    val previous = if (setting.isSet()) setting.get() else null
    try {
      setup.edit().putBoolean("complete", true).commit()
      setting.set(true)
      ActivityScenario.launch(MainActivity::class.java).use {
        waitFor("Home")
        for ((from, to) in labels.zipWithNext()) { swipe(from, true); waitFor(to) }
        swipe("Settings", true); waitFor("Settings")
        for ((from, to) in labels.reversed().zipWithNext()) { swipe(from, false); waitFor(to) }
        compose.onNode(tab("Settings")).performClick()
        waitFor("Settings")
        setting.set(false)
        compose.waitForIdle()
        swipe("Settings", false); waitFor("Settings")
      }
    } finally {
      if (previous == null) setting.delete() else setting.set(previous)
      val editor = setup.edit()
      if (wasComplete == null) editor.remove("complete") else editor.putBoolean("complete", wasComplete)
      editor.commit()
    }
  }
}
