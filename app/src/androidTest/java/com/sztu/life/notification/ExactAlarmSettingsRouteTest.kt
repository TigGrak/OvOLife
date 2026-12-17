package com.sztu.life.notification

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExactAlarmSettingsRouteTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun firstAttemptOpensTheAppsExactAlarmSettings() {
        val launched = mutableListOf<Intent>()
        assertTrue(ReminderAlarmPolicy.openExactAlarmSettings(context) { launched += it })
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, launched.single().action)
        assertEquals("package", launched.single().data?.scheme)
        assertEquals(context.packageName, launched.single().data?.schemeSpecificPart)
    }

    @Test
    fun unsupportedAppPageFallsBackToTheSystemAlarmList() {
        val launched = mutableListOf<Intent>()
        assertTrue(ReminderAlarmPolicy.openExactAlarmSettings(context) {
            launched += it
            if (it.data != null) throw ActivityNotFoundException()
        })
        assertEquals(2, launched.size)
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, launched.last().action)
        assertNull(launched.last().data)
    }

    @Test
    fun unsupportedSystemRoutesExposeFailureToTheSettingsUi() {
        var attempts = 0
        assertFalse(ReminderAlarmPolicy.openExactAlarmSettings(context) {
            attempts++
            throw SecurityException()
        })
        assertEquals(2, attempts)
    }
}