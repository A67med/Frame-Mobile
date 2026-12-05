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
    compose.waitUntil(20000) { compose.onAllNodes(tab(label) and isSelected()).fetchSemanticsNodes().size == 1 }
  }

  private fun swipe(left: Boolean) {
    // Home's featured-film carousel owns horizontal drags within its artwork.
    val root = compose.onRoot()
    val y = if (compose.onAllNodes(tab("Home") and isSelected()).fetchSemanticsNodes().isNotEmpty()) {
      compose.onNodeWithText("Open file").fetchSemanticsNode().boundsInRoot.center.y -
        root.fetchSemanticsNode().boundsInRoot.top
    } else null
    root.performTouchInput {
      val near = Offset(width * .2f, y ?: height * .4f)
      val far = Offset(width * .8f, near.y)
      if (left) swipe(far, near, 320) else swipe(near, far, 320)
    }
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
        for (label in labels.drop(1)) { swipe(true); waitFor(label) }
        swipe(true); waitFor("Settings")
        for (label in labels.reversed().drop(1)) { swipe(false); waitFor(label) }
        compose.onNode(tab("Settings")).performClick()
        waitFor("Settings")
        setting.set(false)
        instrumentation.waitForIdleSync()
        swipe(false); compose.waitForIdle(); waitFor("Settings")
      }
    } finally {
      if (previous == null) setting.delete() else setting.set(previous)
      val editor = setup.edit()
      if (wasComplete == null) editor.remove("complete") else editor.putBoolean("complete", wasComplete)
      editor.commit()
    }
  }
}
