// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import app.gyrolet.mpvrx.MainActivity
import com.a67med.frame.ui.CollapsingHeaderState
import com.a67med.frame.ui.canScroll
import com.a67med.frame.ui.collapsingHeader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The Library layout in small: a folding header, a row that stays, and a list that gets the space. */
class LibraryHeaderTest {
  @get:Rule val compose = createEmptyComposeRule()

  private lateinit var scenario: ActivityScenario<MainActivity>

  private var itemCount by mutableIntStateOf(60)

  @After fun close() = scenario.close()

  private fun show() {
    scenario = ActivityScenario.launch(MainActivity::class.java)
    scenario.onActivity { it.setContent { Content() } }
    compose.waitForIdle()
  }

  @Composable
  private fun Content() {
      val list = rememberLazyListState()
      val header = remember { CollapsingHeaderState { list.canScroll() } }
      Column(Modifier.fillMaxSize().nestedScroll(remember { header.nestedScrollConnection(animate = true) })) {
        Box(Modifier.fillMaxWidth().collapsingHeader(header).height(60.dp))
        Box(Modifier.fillMaxWidth().height(40.dp).testTag("chips"))
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f).testTag("list")) {
          items(itemCount) { Box(Modifier.fillMaxWidth().height(56.dp)) }
        }
      }
    }

  private fun chipsTop() = compose.onNodeWithTag("chips").getUnclippedBoundsInRoot().top.value

  private fun listHeight() = compose.onNodeWithTag("list").getUnclippedBoundsInRoot().let { it.bottom - it.top }.value

  @Test fun headerFoldsAwayTheListGrowsAndScrollingUpBringsItBack() {
    show()
    assertEquals(60f, chipsTop(), 1f)
    val initialHeight = listHeight()
    compose.onNodeWithTag("list").performTouchInput { swipeUp() }
    compose.waitForIdle()
    assertEquals("The filter row must reach the top", 0f, chipsTop(), 1f)
    assertEquals("The list must fill the freed space", initialHeight + 60f, listHeight(), 1f)
    compose.onNodeWithTag("list").performTouchInput { swipeDown(startY = centerY, endY = bottom, durationMillis = 80) }
    compose.waitForIdle()
    assertEquals(60f, chipsTop(), 1f)
  }

  @Test fun shortListKeepsTheHeader() {
    itemCount = 2
    show()
    compose.onNodeWithTag("list").performTouchInput { swipeUp() }
    compose.waitForIdle()
    assertEquals(60f, chipsTop(), 1f)
  }

  @Test fun headerNeverRestsHalfway() {
    show()
    compose.onNodeWithTag("list").performTouchInput {
      down(center)
      repeat(6) { moveBy(androidx.compose.ui.geometry.Offset(0f, -8.dp.toPx())) }
      advanceEventTime(400)
      up()
    }
    compose.waitForIdle()
    assertTrue("Rests at ${chipsTop()}", chipsTop() < 1f || chipsTop() > 59f)
  }
}
