package com.sztu.life.data

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.timetable.data.FeaturePreferencesStore
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class FeaturePreferencesConcurrencyTest {
    @Test fun calendarAndUserPreferencesCannotOverwriteEachOther() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "feature-test-${UUID.randomUUID()}-"
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext() = this
            override fun getSharedPreferences(name: String, mode: Int) = app.getSharedPreferences(prefix + name, mode)
        }
        val calendar = FeaturePreferencesStore(context)
        val user = FeaturePreferencesStore(context)
        val executor = Executors.newFixedThreadPool(2)
        val insideCalendar = CountDownLatch(1)
        val releaseCalendar = CountDownLatch(1)
        val userAttempt = CountDownLatch(1)
        val insideUser = CountDownLatch(1)
        try {
            val calendarWrite = executor.submit {
                calendar.update {
                    insideCalendar.countDown()
                    check(releaseCalendar.await(5, TimeUnit.SECONDS))
                    it.copy(semesterStart = "2026-09-07")
                }
            }
            assertTrue(insideCalendar.await(5, TimeUnit.SECONDS))
            val userWrite = executor.submit {
                userAttempt.countDown()
                user.update {
                    insideUser.countDown()
                    it.copy(showWeekends = false, notificationsEnabled = true)
                }
            }
            assertTrue(userAttempt.await(5, TimeUnit.SECONDS))
            assertFalse(insideUser.await(250, TimeUnit.MILLISECONDS))
            releaseCalendar.countDown()
            calendarWrite.get(5, TimeUnit.SECONDS)
            userWrite.get(5, TimeUnit.SECONDS)
            assertEquals("2026-09-07", user.values.value.semesterStart)
            assertFalse(user.values.value.showWeekends)
            assertTrue(user.values.value.notificationsEnabled)
        } finally {
            releaseCalendar.countDown()
            executor.shutdownNow()
            calendar.close()
            user.close()
            app.deleteSharedPreferences(prefix + "sztu_feature_prefs")
        }
    }
}
