// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.ui.player.controls.components.FrameMusicProgressBar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Bars that lie over or inside something that scrolls take only the touches meant for them. */
class TouchThroughTest {
  @get:Rule val compose = createEmptyComposeRule()

  private lateinit var scenario: ActivityScenario<MainActivity>

  @After fun close() = scenario.close()

  private fun show(content: @Composable () -> Unit) {
    scenario = ActivityScenario.launch(MainActivity::class.java)
    scenario.onActivity { it.setContent(content = content) }
    compose.waitForIdle()
  }

  @Test fun theScrollBarLeavesTheEdgeToTheRowsAndItsHandleRunsThroughTheList() {
    val list = LazyListState()
    val tapped = mutableListOf<Int>()
    show {
      Box(Modifier.fillMaxSize().testTag("page")) {
        LazyColumn(Modifier.fillMaxSize(), list) {
          items(300) { Box(Modifier.fillMaxWidth().height(56.dp).clickable { tapped += it }) }
        }
        FrameScrollBar(bottom = 0.dp, firstItems = 0, listState = list) { "$it" }
      }
    }
    compose.mainClock.advanceTimeBy(2_000)
    compose.onNodeWithTag("page").performTouchInput { click(Offset(right - 16.dp.toPx(), 20.dp.toPx())) }
    compose.waitForIdle()
    assertEquals("A tap at the edge belongs to the row", listOf(0), tapped)

    compose.mainClock.autoAdvance = false
    compose.onNodeWithTag("page").performTouchInput { swipe(center, center - Offset(0f, 200.dp.toPx()), 200) }
    compose.mainClock.advanceTimeBy(300)
    val before = list.firstVisibleItemIndex
    compose.onNodeWithTag("page").performTouchInput {
      val x = right - 16.dp.toPx()
      swipe(Offset(x, 34.dp.toPx()), Offset(x, bottom * 0.6f), 600)
    }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    assertTrue("From $before to ${list.firstVisibleItemIndex}", list.firstVisibleItemIndex > 120)
  }

  @Test fun scrollingFromTheMusicBarDoesNotSeekButATapAndAPullDo() {
    val seeks = mutableListOf<Float>()
    val scrubs = mutableListOf<Float>()
    show {
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.height(500.dp))
        Box(Modifier.fillMaxWidth().testTag("bar")) {
          FrameMusicProgressBar(10f, 100f, false, false, {}, { scrubs += it }, { seeks += it })
        }
        Box(Modifier.height(900.dp))
      }
    }
    val middle = { width: Int, dp: Float -> Offset(width / 2f, 18 * dp) }
    compose.onNodeWithTag("bar").performTouchInput { swipe(middle(width, density), middle(width, density) - Offset(0f, 250.dp.toPx()), 300) }
    compose.waitForIdle()
    assertTrue("Scrolling must not seek: $seeks $scrubs", seeks.isEmpty() && scrubs.isEmpty())

    compose.onNodeWithTag("bar").performTouchInput { click(middle(width, density)) }
    compose.waitForIdle()
    assertEquals(50f, seeks.single(), 1f)

    compose.onNodeWithTag("bar").performTouchInput { swipe(middle(width, density), Offset(width * 0.8f, 18 * density), 400) }
    compose.waitForIdle()
    assertEquals(80f, seeks.last(), 1.5f)
    assertTrue(scrubs.isNotEmpty())
  }
}
