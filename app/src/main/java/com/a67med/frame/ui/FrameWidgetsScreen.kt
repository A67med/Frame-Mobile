/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FramePanel
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameScreen
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameStatusLabel
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import com.a67med.frame.widget.FrameWidget
import com.a67med.frame.widget.WidgetFace
import com.a67med.frame.widget.WidgetSize
import com.a67med.frame.widget.sampleFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable

/** Every widget as it will look on the home screen, with what it is for and the sizes it was made for. */
@Serializable
object FrameWidgetsScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val listState = rememberLazyListState()
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val canAdd = remember(manager) { manager?.isRequestPinAppWidgetSupported == true }
    var placed by remember { mutableStateOf(emptySet<FrameWidget>()) }

    // Widgets are placed and removed outside the app.
    LifecycleResumeEffect(manager) {
      placed = FrameWidget.entries.filterTo(hashSetOf()) { manager?.getAppWidgetIds(it.component(context))?.isNotEmpty() == true }
      onPauseOrDispose {}
    }

    FrameScreen(title = "Widgets", onBack = { backStack.popSafely() }, isScrolled = rememberIsScrolled(listState)) { bars ->
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = frameListPadding(bars),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "how") {
          Text(
            if (canAdd) {
              "Hold a widget on your home screen to change its size."
            } else {
              "To add a widget, hold an empty spot on your home screen and choose Widgets. Hold a widget to change its size."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = FrameTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
          )
        }
        items(FrameWidget.entries, key = { it.name }) { widget ->
          WidgetPanel(
            widget = widget,
            isPlaced = widget in placed,
            onAdd = if (canAdd) ({ manager?.requestPinAppWidget(widget.component(context), null, null) }) else null,
          )
        }
      }
    }
  }
}

@Composable
private fun WidgetPanel(
  widget: FrameWidget,
  isPlaced: Boolean,
  onAdd: (() -> Unit)?,
) {
  val colors = FrameTheme.colors
  val title = stringResource(widget.title)
  var chosen by rememberSaveable(widget) { mutableIntStateOf(0) }
  val (columns, rows) = widget.cells[chosen.coerceIn(widget.cells.indices)]

  FramePanel {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (isPlaced) FrameStatusLabel("On your home screen", tone = FrameTone.GOOD)
        }
        Text(stringResource(widget.purpose), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
      }

      BoxWithConstraints(
        Modifier
          .fillMaxWidth()
          .clip(FrameRadius.CardShape)
          .background(colors.surfaceElevated)
          .animateContentSize(frameMotion().settle())
          .padding(12.dp),
        contentAlignment = Alignment.Center,
      ) {
        // A widget is laid out in the dp of the system, whatever scale was chosen for the app.
        val density = LocalContext.current.resources.displayMetrics.density
        val room = (constraints.maxWidth / density).toInt()
        val cell = minOf(room / 4, 92)
        val size = WidgetSize(columns * cell - if (columns == 4) 0 else 8, WIDGET_HEIGHTS[rows - 1])
        WidgetPreview(widget, size, density, "$title, $columns by $rows")
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (widget.cells.size > 1) {
            widget.cells.forEachIndexed { index, (columns, rows) ->
              FrameChip("$columns × $rows", selected = index == chosen, onClick = { chosen = index }, role = Role.RadioButton)
            }
          }
        }
        if (onAdd != null) {
          FrameSecondaryButton(onClick = onAdd, contentPadding = PaddingValues(start = 14.dp, end = 18.dp)) {
            Icon(Icons.RoundedFilled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Add", modifier = Modifier.clearAndSetSemantics { contentDescription = "Add $title to the home screen" })
          }
        }
      }
    }
  }
}

/** The widget itself, as a launcher would draw it. It shows made-up titles while there are none. */
@Composable
private fun WidgetPreview(
  widget: FrameWidget,
  size: WidgetSize,
  density: Float,
  description: String,
) {
  val context = LocalContext.current
  val face by produceState<WidgetFace?>(null, widget, size) {
    widget.provider.faces(context.applicationContext, listOf(size)).flowOn(Dispatchers.Default).collect { value = if (it.hasContent) it else sampleFace(context, widget) }
  }
  val shown = face
  Box(
    with(LocalDensity.current) { Modifier.size((size.width * density).toDp(), (size.height * density).toDp()) }
      .clearAndSetSemantics { contentDescription = "Preview of $description" },
  ) {
    if (shown != null) {
      AndroidView(
        factory = ::QuietFrame,
        update = { frame ->
          val views = shown.views(size)
          frame.removeAllViews()
          // The activity would build AppCompat views, and those refuse what a launcher's own views allow.
          frame.addView(views.apply(frame.context.applicationContext, frame), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        },
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

/** Shows views without letting them react. The list around it can still be scrolled. */
private class QuietFrame(
  context: Context,
) : FrameLayout(context) {
  init {
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
  }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean = false
}

/** The heights of one, two and three rows on most home screens, in dp. */
private val WIDGET_HEIGHTS = listOf(72, 176, 272)
