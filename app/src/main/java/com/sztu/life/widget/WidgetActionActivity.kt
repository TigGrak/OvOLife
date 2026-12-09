package com.sztu.life.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.glance.appwidget.updateAll
import com.ovolife.app.ui.MainActivity
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Invisible trampoline for the "today/tomorrow" widget button. */
class WidgetToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("widget_state", Context.MODE_PRIVATE)
        val next = !prefs.getBoolean("show_tomorrow", false)
        prefs.edit().putBoolean("show_tomorrow", next).apply()
        MainScope().launch {
            runCatching { TodayTimetableWidget().updateAll(this@WidgetToggleActivity) }
            finish()
        }
    }
}

/** Invisible trampoline that opens the campus-card page. */
class WidgetCampusActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra("page", 1)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        finish()
    }
}
