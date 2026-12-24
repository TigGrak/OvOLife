package com.sztu.life.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.sync.TimetableSyncScheduler
import com.sztu.life.timetable.domain.PersonalEvent
import com.sztu.life.timetable.domain.ScheduleTime
import com.sztu.life.timetable.data.PersonalScheduleStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TimetableStoreInstrumentedTest {

    private lateinit var context: Context
    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        prefs = context.getSharedPreferences("sztu_timetable", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        context.getSharedPreferences("sztu_feature_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("notifications_enabled", false).putInt("auto_refresh_days", 0).commit()
    }

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
    }

    private fun waitFor(predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < deadline && !predicate()) {
            Thread.sleep(25)
        }
    }

    @Test
    fun savingANewTimetableKeepsExistingExams() {
        val store = TimetableStore(context)
        val normal = Course(
            id = "normal",
            name = "高数",
            teacher = "陈立",
            room = "C-101",
            weekday = 1,
            startPeriod = 1,
            endPeriod = 2,
            weeks = listOf(WeekRange(1, 16)),
            colorIndex = 0,
        )
        val exam = normal.copy(id = "exam", name = "[考试]高数", exam = true)
        store.save(Timetable(term = "2026-2027-1", courses = listOf(normal, exam)))
        store.save(Timetable(term = "2026-2027-1", courses = listOf(normal.copy(room = "C-202"))))
        val courses = store.timetable.value.courses
        assertEquals("exam must survive a timetable-only import", 1, courses.count(com.sztu.life.timetable.data.TimetableMerge::isExam))
        assertEquals("C-202", courses.first { it.id == "normal" }.room)
        val saved = requireNotNull(store.saveIfCurrent(
            Timetable(term = "2026-2027-1", courses = listOf(normal)),
            store.generation(),
            examsConfirmed = true,
        ))
        assertTrue(saved.before.courses.any { it.exam })
        assertEquals(listOf("高数"), saved.changes.examRemoved)
        assertEquals(saved.saved, store.timetable.value)
        assertTrue(store.timetable.value.courses.none { it.exam })
        store.close()
    }

    @Test
    fun savingAfterRecoveryPreservesTheLastDecodableBackup() {
        val store = TimetableStore(context)
        store.save(Timetable(term = "2026-2027-1"))
        store.save(Timetable(term = "2026-2027-2"))
        prefs.edit().putString("snapshot", "invalid").commit()
        store.reload()
        assertEquals("2026-2027-1", store.timetable.value.term)
        store.save(Timetable(term = "2027-2028-1"))
        prefs.edit().putString("snapshot", "invalid again").commit()
        store.reload()
        assertEquals("2026-2027-1", store.timetable.value.term)
        store.close()
    }

    @Test
    fun separateStoresSeeUpdatesAndRevisionIncrements() {
        val first = TimetableStore(context)
        val second = TimetableStore(context)
        val course = Course(
            id = "c1",
            name = "高数",
            teacher = "陈立",
            room = "C-101",
            weekday = 1,
            startPeriod = 1,
            endPeriod = 2,
            weeks = listOf(WeekRange(1, 16)),
            colorIndex = 0,
        )
        val timetable = Timetable(
            term = "2026-2027-1",
            firstMonday = "2026-08-31",
            courses = listOf(course),
        )
        first.save(timetable)
        assertEquals(1, first.timetable.value.revision)
        waitFor { second.timetable.value.revision == 1 }
        assertEquals("another store must observe the save through prefs listener", 1, second.timetable.value.revision)
        assertEquals("2026-2027-1", second.timetable.value.term)

        second.save(timetable)
        assertEquals(2, second.timetable.value.revision)
        waitFor { first.timetable.value.revision == 2 }
        assertEquals("revision must not reset when incoming snapshot has revision 0", 2, first.timetable.value.revision)
        first.close()
        second.close()
    }

    @Test
    fun delayedRefreshCannotUndoClearOrAnotherImport() {
        val first = TimetableStore(context)
        val worker = TimetableStore(context)
        val token = worker.generation()
        first.save(Timetable(term = "first"))
        assertEquals(null, worker.saveIfCurrent(Timetable(term = "stale"), token))
        val next = worker.generation()
        first.clear()
        assertEquals(null, worker.saveIfCurrent(Timetable(term = "late"), next))
        assertEquals(null, prefs.getString("snapshot", null))
        worker.close()
        first.close()
    }

    @Test
    fun writerDoesNotDependOnMainThreadPreferenceListener() {
        val first = TimetableStore(context)
        val stale = TimetableStore(context)
        stale.close()
        first.save(Timetable())
        stale.save(Timetable())
        assertEquals(2, stale.timetable.value.revision)
        first.close()
    }

    @Test
    fun futureRemindersAreRegisteredAndCleared() {
        val values = context.getSharedPreferences("sztu_feature_prefs", Context.MODE_PRIVATE)
        values.edit().putBoolean("notifications_enabled", true).commit()
        runBlocking { PersonalScheduleStore(context).update { PersonalSchedule() } }
        val store = TimetableStore(context)
        val weekday = com.sztu.life.timetable.domain.WeekMath.today().dayOfWeek.ordinal
        val course = Course("next", "demo", "", "", (weekday + 1) % 7 + 1, 1, 2, emptyList(), 0)
        val codes = context.getSharedPreferences("sztu_reminders", Context.MODE_PRIVATE)
        codes.edit().clear().commit()
        try {
            store.save(Timetable(courses = listOf(course)))
            assertTrue(codes.contains("wake") || codes.contains("maintenance_wake"))
            store.clear()
            assertFalse(codes.contains("wake") || codes.contains("maintenance_wake"))
        } finally {
            store.clear()
            store.close()
            values.edit().putBoolean("notifications_enabled", false).commit()
        }
    }

    @Test fun periodicSyncAndReminderRemainIndependent() {
        val jobs = context.getSystemService(android.app.job.JobScheduler::class.java)
        val scheduler = TimetableSyncScheduler
        val values = context.getSharedPreferences("sztu_feature_prefs", Context.MODE_PRIVATE)
        try {
            values.edit().putBoolean("notifications_enabled", true).commit()
            scheduler.reschedule(context, 3)
            scheduler.scheduleReminderCheck(context, true)
            val sync = requireNotNull(jobs.getPendingJob(scheduler.SYNC))
            assertTrue(sync.isPersisted && sync.isPeriodic && sync.requiredNetwork != null)
            assertEquals(3 * 86_400_000L, sync.intervalMillis)
            assertEquals(1_800_000L, sync.initialBackoffMillis)
            scheduler.reschedule(context, 0)
            assertEquals(null, jobs.getPendingJob(scheduler.SYNC))
            val daily = requireNotNull(jobs.getPendingJob(scheduler.REMINDERS))
            assertTrue(daily.isPersisted && daily.isPeriodic && daily.requiredNetwork == null)
            assertEquals(86_400_000L, daily.intervalMillis)
        } finally {
            values.edit().putBoolean("notifications_enabled", false).commit()
            scheduler.scheduleReminderCheck(context, false)
            scheduler.reschedule(context, 0)
        }
        assertEquals(null, jobs.getPendingJob(scheduler.REMINDERS))
    }

    @Test fun compactPersonalFileSurvivesReopen() = runBlocking<Unit> {
        val store = PersonalScheduleStore(context)
        val original = store.state.value
        val data = PersonalSchedule(events = List(64) {
            PersonalEvent("id-$it", "Study $it", "2026-09-03", ScheduleTime(600, 660), "note", "Room B")
        })
        try {
            assertTrue(store.update { data })
            assertEquals(data, PersonalScheduleStore(context).state.value)
            val raw = kotlinx.serialization.json.Json.encodeToString(PersonalSchedule.serializer(), data)
            val size = java.io.File(context.filesDir, "personal_schedule.json").length()
            assertTrue(size < raw.toByteArray().size / 2)
            android.util.Log.i("SnapshotTest", "Personal bytes: " + raw.toByteArray().size + " -> " + size)
        } finally {
            assertTrue(store.update { original })
        }
    }
}
