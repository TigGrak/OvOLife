package com.sztu.life.widget

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRenderingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val provider = TodayTimetableWidgetProvider()
    private val entry = WidgetEntry("A", "Room 101", "08:30–10:05", Color.BLUE)

    @Test
    fun hostCanReapplyCachedViewsInEitherThemeAndReplaceCoursesAndFooterTogether() {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val original = prefs.all["color_mode"] as? Int
        try {
            instrumentation.runOnMainSync {
                val current = WidgetDay(listOf(entry), listOf(false), 0)
                for (mode in 0..5) {
                    prefs.edit().putInt("color_mode", mode).apply()
                    val cached = provider.buildViews(context, current, false, "demo")
                    for (night in listOf(false, true)) {
                        val expectedDark = when (mode) {
                            1, 4 -> false
                            2, 5 -> true
                            else -> night
                        }
                        val config = Configuration(context.resources.configuration)
                        val mask = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mask
                        val hostContext = context.createConfigurationContext(config)
                        val host = AppWidgetHostView(hostContext)
                        val view = cached.apply(hostContext, host)
                        host.addView(view)
                        val background = view.findViewById<ImageView>(R.id.widget_bg)
                        background.layout(0, 0, 160, 160)
                        val image = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
                        background.draw(Canvas(image))
                        assertEquals(if (expectedDark) Color.rgb(28, 28, 30) else Color.WHITE, image.getPixel(80, 80))
                        val list = view.findViewById<ListView>(R.id.widget_courses)
                        val footer = view.findViewById<TextView>(R.id.widget_footer)
                        assertEquals(1, list.adapter.count)
                        val row = list.adapter.getView(0, null, list)
                        assertEquals("08:30–10:05", row.findViewById<TextView>(R.id.course_time).text.toString())
                        assertEquals("Room 101", row.findViewById<TextView>(R.id.course_room).text.toString())
                        assertEquals(expectedDark, Color.red(footer.currentTextColor) > 128)
                        assertEquals(expectedDark, Color.red(row.findViewById<TextView>(R.id.course_name).currentTextColor) > 128)
                        assertEquals(context.getString(R.string.widget_footer_remaining, 1), footer.text.toString())
                        val done = current.copy(completed = listOf(true))
                        provider.buildViews(context, done, false, "demo").reapply(hostContext, view)
                        assertEquals(context.getString(R.string.widget_footer_remaining, 0), footer.text.toString())
                        val changed = list.adapter.getView(0, row, list)
                        assertEquals(View.VISIBLE, changed.findViewById<View>(R.id.course_badge).visibility)
                        provider.buildViews(context, WidgetDay(emptyList(), emptyList(), 0), true, "demo")
                            .reapply(hostContext, view)
                        assertEquals(0, list.adapter.count)
                        assertTrue(view.findViewById<TextView>(R.id.widget_empty).visibility == View.VISIBLE)
                    }
                }
            }
        } finally {
            prefs.edit().apply {
                if (original == null) remove("color_mode") else putInt("color_mode", original)
            }.commit()
        }
    }
}
