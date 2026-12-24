package com.sztu.life.widget

import android.content.Intent
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRevertTest {
    @Test
    fun expiredRevertIsProcessedThroughTheActualBroadcast() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("widget_state", 0)
        val wasTomorrow = prefs.getBoolean("show_tomorrow", false)
        val oldDeadline = prefs.getLong("show_tomorrow_until", 0L)
        val finished = CountDownLatch(1)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { state, key ->
            if (key == "show_tomorrow" && !state.getBoolean(key, true)) finished.countDown()
        }
        try {
            prefs.edit().putBoolean("show_tomorrow", true)
                .putLong("show_tomorrow_until", System.currentTimeMillis() - 1).commit()
            prefs.registerOnSharedPreferenceChangeListener(listener)
            context.sendBroadcast(Intent(context, WidgetActionReceiver::class.java)
                .setAction(TodayTimetableWidgetProvider.ACTION_REVERT))
            assertTrue(finished.await(5, TimeUnit.SECONDS))
            assertFalse(prefs.getBoolean("show_tomorrow", true))
        } finally {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            prefs.edit().putBoolean("show_tomorrow", wasTomorrow)
                .putLong("show_tomorrow_until", oldDeadline).commit()
        }
    }

    @Test
    fun staleBroadcastCannotUndoANewerOrManualTomorrowSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("widget_state", 0)
        val wasTomorrow = prefs.getBoolean("show_tomorrow", false)
        val oldDeadline = prefs.getLong("show_tomorrow_until", 0L)
        val receiver = WidgetActionReceiver()
        val revert = TodayTimetableWidgetProvider.ACTION_REVERT
        try {
            for (deadline in listOf(0L, System.currentTimeMillis() + 60_000)) {
                prefs.edit().putBoolean("show_tomorrow", true).putLong("show_tomorrow_until", deadline).commit()
                receiver.handleAction(context, revert)
                assertTrue(prefs.getBoolean("show_tomorrow", false))
            }
            prefs.edit().putLong("show_tomorrow_until", System.currentTimeMillis() - 1).commit()
            receiver.handleAction(context, revert)
            assertFalse(prefs.getBoolean("show_tomorrow", true))
        } finally {
            prefs.edit().putBoolean("show_tomorrow", wasTomorrow)
                .putLong("show_tomorrow_until", oldDeadline).commit()
        }
    }
}
