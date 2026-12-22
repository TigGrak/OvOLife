package com.sztu.life.sync

import androidx.test.platform.app.InstrumentationRegistry
import android.net.ConnectivityManager
import android.os.SystemClock
import java.io.File
import com.ovolife.app.templateApp
import com.sztu.life.session.SessionKind
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seeds an offline, disposable emulator for system JobScheduler tests run from ADB. */
class TimetableSyncFixtureTest {
    @Test
    fun seedOfflineRefresh() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("synthetic_fixture") == "true")
        assumeTrue(android.os.Build.FINGERPRINT.contains("generic") || android.os.Build.MODEL.contains("sdk"))
        val app = templateApp
        assumeTrue(app.getSystemService(ConnectivityManager::class.java).activeNetwork == null)
        assumeTrue(app.services.timetableStore.timetable.value.isEmpty)
        assumeTrue(!app.services.sessions.has(SessionKind.TIMETABLE))
        app.services.answerConsent(true)
        app.services.sessions.save(SessionKind.TIMETABLE, "JSESSIONID=offline-fixture")
        app.services.featurePreferences.update { it.copy(autoRefreshDays = 1) }
        TimetableSyncScheduler.reschedule(app, 1)
        // Instrumentation can exit before asynchronous preference writes reach disk.
        val dir = File(app.dataDir, "shared_prefs")
        val files = listOf("online_consent.xml", "sztu_sessions.xml").map { File(dir, it) }
        val deadline = SystemClock.elapsedRealtime() + 2_000
        while (files.any { !it.isFile } && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(50)
        }
        assertTrue("Fixture preferences were not saved", files.all { it.isFile })
    }
}
