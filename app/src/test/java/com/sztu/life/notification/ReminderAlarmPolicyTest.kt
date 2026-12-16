package com.sztu.life.notification

import android.app.AlarmManager
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderAlarmPolicyTest {

    @Test
    fun preAndroidTwelveAlwaysUsesExactScheduling() {
        assertEquals(
            ReminderAlarmPolicy.Mode.EXACT,
            ReminderAlarmPolicy.mode(Build.VERSION_CODES.R, canScheduleExact = false),
        )
        assertFalse(ReminderAlarmPolicy.requiresExactAlarmPermission(Build.VERSION_CODES.R))
    }

    @Test
    fun androidTwelveUsesExactWhenGranted() {
        assertEquals(
            ReminderAlarmPolicy.Mode.EXACT,
            ReminderAlarmPolicy.mode(Build.VERSION_CODES.S, canScheduleExact = true),
        )
        assertTrue(ReminderAlarmPolicy.requiresExactAlarmPermission(Build.VERSION_CODES.S))
        assertFalse(
            ReminderAlarmPolicy.needsFallbackWarning(
                notificationsEnabled = true,
                platformSdk = Build.VERSION_CODES.S,
                canScheduleExact = true,
            ),
        )
    }

    @Test
    fun androidTwelveFallsBackWhenNotGranted() {
        assertEquals(
            ReminderAlarmPolicy.Mode.FALLBACK,
            ReminderAlarmPolicy.mode(Build.VERSION_CODES.S, canScheduleExact = false),
        )
        assertTrue(
            ReminderAlarmPolicy.needsFallbackWarning(
                notificationsEnabled = true,
                platformSdk = Build.VERSION_CODES.S,
                canScheduleExact = false,
            ),
        )
        assertFalse(
            ReminderAlarmPolicy.needsFallbackWarning(
                notificationsEnabled = false,
                platformSdk = Build.VERSION_CODES.S,
                canScheduleExact = false,
            ),
        )
    }

    @Test
    fun exactAlarmPermissionChangeBroadcastTriggersReschedule() {
        assertTrue(
            ReminderAlarmPolicy.shouldRescheduleAfterPermissionChange(
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            ),
        )
        assertFalse(ReminderAlarmPolicy.shouldRescheduleAfterPermissionChange(null))
        assertFalse(ReminderAlarmPolicy.shouldRescheduleAfterPermissionChange("other.action"))
    }

    @Test
    fun revocationDuringBinderCallFallsBackExactlyOnce() {
        var scheduled = 0
        ReminderAlarmPolicy.schedule(
            ReminderAlarmPolicy.Mode.EXACT,
            exact = { throw SecurityException() },
            fallback = { scheduled++ },
        )
        assertEquals(1, scheduled)
    }
}
