package com.ovolife.app.permission

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.ui.util.BatteryOptimization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class PermissionManifestTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun requiredPermissionsArePackagedAndUnusedOnesAreNot() {
        val permissions = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        ).requestedPermissions.orEmpty().toSet()
        listOf(
            Manifest.permission.INTERNET,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.SCHEDULE_EXACT_ALARM,
            Manifest.permission.RECEIVE_BOOT_COMPLETED,
            Manifest.permission.REQUEST_INSTALL_PACKAGES,
            Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Manifest.permission.FOREGROUND_SERVICE,
            Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC,
        ).forEach { permission ->
            assertTrue("Missing required permission: $permission", permission in permissions)
        }
        // ACCESS_NETWORK_STATE/WAKE_LOCK are merged from the WorkManager library used for
        // periodic reminder refresh and background sync; they are not declared by this app.
        listOf(
            Manifest.permission.MANAGE_EXTERNAL_STORAGE,
            Manifest.permission.RECORD_AUDIO,
        ).forEach { permission ->
            assertFalse("Unused permission is packaged: $permission", permission in permissions)
        }
    }

    @Test
    fun batteryOptimizationIntentTargetsPackageOrWhitelistSettings() {
        val intent = BatteryOptimization.requestIntent(context)
        assertTrue(
            intent.action == Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS ||
                intent.action == Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
        )
        if (intent.action == Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) {
            assertEquals("package:${context.packageName}", intent.dataString)
        }
        assertTrue(
            "No system handler for battery optimization",
            intent.resolveActivity(context.packageManager) != null,
        )
    }
}
