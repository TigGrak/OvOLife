package com.sztu.life.notification

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** Pure scheduling policy plus the Android exact-alarm permission entry points. */
object ReminderAlarmPolicy {

    enum class Mode { EXACT, FALLBACK }

    /** Smallest window Android 12+ accepts for an inexact alarm (10 minutes). */
    const val INEXACT_WINDOW_MILLIS = 10 * 60 * 1000L

    fun mode(platformSdk: Int, canScheduleExact: Boolean): Mode =
        if (platformSdk < Build.VERSION_CODES.S || canScheduleExact) Mode.EXACT else Mode.FALLBACK

    fun schedule(mode: Mode, exact: () -> Unit, fallback: () -> Unit) {
        if (mode == Mode.EXACT) {
            try {
                exact()
                return
            } catch (_: SecurityException) {
                // Permission can change between the check and the binder call.
            }
        }
        fallback()
    }

    fun shouldRescheduleAfterPermissionChange(action: String?): Boolean =
        action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED

    fun shouldRescheduleAfterSystemChange(action: String?): Boolean =
        action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED

    fun requiresExactAlarmPermission(platformSdk: Int): Boolean =
        platformSdk >= Build.VERSION_CODES.S

    fun needsFallbackWarning(
        notificationsEnabled: Boolean,
        platformSdk: Int,
        canScheduleExact: Boolean,
    ): Boolean = notificationsEnabled && mode(platformSdk, canScheduleExact) == Mode.FALLBACK

    fun canScheduleExact(context: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            true
        } else {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: false
        }

    fun requestIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.parse("package:${context.packageName}"))
}
