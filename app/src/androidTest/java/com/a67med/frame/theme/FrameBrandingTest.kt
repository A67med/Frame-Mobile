/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.a67med.frame.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.ui.theme.AppTheme
import app.gyrolet.mpvrx.ui.theme.resolveAppColorScheme
import com.a67med.frame.ui.FrameMark
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameBrandingTest {
  @Test fun markRecolorsWhenTheActiveSchemeChanges() {
    val instrument = InstrumentationRegistry.getInstrumentation()
    val context = instrument.targetContext
    val schemes = buildList {
      add(resolveAppColorScheme(context, AppTheme.Frame, null, false, false))
      add(resolveAppColorScheme(context, AppTheme.Frame, null, true, false))
      add(resolveAppColorScheme(context, AppTheme.VerdantAtelier, null, true, true))
      if (Build.VERSION.SDK_INT >= 31) add(resolveAppColorScheme(context, AppTheme.Dynamic, null, true, false))
    }
    val current = mutableStateOf(schemes.first())
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      lateinit var mark: ComposeView
      scenario.onActivity { activity ->
        mark = ComposeView(activity).apply {
          setContent { MaterialTheme(colorScheme = current.value) { FrameMark(Modifier.fillMaxSize()) } }
        }
        activity.setContentView(mark, ViewGroup.LayoutParams(100, 100))
        val exact = MeasureSpec.makeMeasureSpec(100, MeasureSpec.EXACTLY)
        mark.measure(exact, exact)
        mark.layout(0, 0, 100, 100)
      }
      for (scheme in schemes) {
        scenario.onActivity { current.value = scheme }
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val deadline = android.os.SystemClock.uptimeMillis() + 3000
        do {
          instrument.waitForIdleSync()
          scenario.onActivity { mark.draw(Canvas(bitmap)) }
          if (bitmap.getPixel(48, 50) == scheme.primary.toArgb()) break
          android.os.SystemClock.sleep(16)
        } while (android.os.SystemClock.uptimeMillis() < deadline)
        assertEquals(scheme.primary.toArgb(), bitmap.getPixel(48, 50))
        assertEquals(scheme.onSurface.toArgb(), bitmap.getPixel(34, 18))
        assertEquals(scheme.onSurface.toArgb(), bitmap.getPixel(64, 81))
        bitmap.recycle()
      }
    }
  }
}
