package com.sztu.life.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.widget.RemoteViews
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import com.ovolife.app.R
import com.ovolife.app.ui.theme.ColorMode

/** Send both variants so the launcher can reapply even when the app process is gone. */
internal class WidgetAppearance(private val context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val mode = ColorMode.fromValue(prefs.getInt("color_mode", 0))
    val isDark = if (mode.isSystem) {
        val config = context.resources.configuration
        config.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    } else mode.isDark
    private val seed = prefs.getInt("key_color", 0).takeIf { it != 0 } ?: 0xFF3B82F6.toInt()
    private val colors = MaterialDynamicColors()
    private val light = SchemeTonalSpot(Hct.fromInt(seed), false, 0.0)
    private val dark = SchemeTonalSpot(Hct.fromInt(seed), true, 0.0)

    private val title = colors.onSurface().let { it.getArgb(light) to it.getArgb(dark) }
    private val secondary = colors.onSurfaceVariant().let { it.getArgb(light) to it.getArgb(dark) }

    private fun variant(night: Boolean, day: Int, evening: Int): Int {
        val useDark = if (mode.isSystem) night else mode.isDark
        return if (useDark) evening else day
    }

    fun text(views: RemoteViews, id: Int, primary: Boolean = false) {
        val (day, evening) = if (primary) title else secondary
        views.setColorInt(id, "setTextColor", variant(false, day, evening), variant(true, day, evening))
    }

    private fun image(views: RemoteViews, id: Int, day: Int, evening: Int) {
        fun icon(night: Boolean) = Icon.createWithResource(context, variant(night, day, evening))
        views.setIcon(id, "setImageIcon", icon(false), icon(true))
    }

    fun applyTo(views: RemoteViews, tomorrow: Boolean) {
        // Keep the rounded surface in a real child. Some launchers cache the root background.
        views.setInt(R.id.widget_root, "setBackgroundColor", Color.TRANSPARENT)
        image(views, R.id.widget_bg, R.drawable.widget_bg_light, R.drawable.widget_bg_dark)
        val button = when {
            mode.isSystem -> R.drawable.widget_button_auto
            mode.isDark -> R.drawable.widget_button_bg_dark
            else -> R.drawable.widget_button_bg_light
        }
        views.setInt(R.id.widget_qr, "setBackgroundResource", button)
        views.setInt(R.id.widget_toggle, "setBackgroundResource", button)
        image(views, R.id.widget_qr, R.drawable.ic_qr_code_black, R.drawable.ic_qr_code)
        if (tomorrow) {
            image(views, R.id.widget_toggle, R.drawable.ic_chevron_left_black, R.drawable.ic_chevron_left)
        } else {
            image(views, R.id.widget_toggle, R.drawable.ic_chevron_right_black, R.drawable.ic_chevron_right)
        }
        text(views, R.id.widget_title, primary = true)
        text(views, R.id.widget_subtitle)
        text(views, R.id.widget_footer)
        text(views, R.id.widget_empty)
    }
}
