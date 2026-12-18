package com.sztu.life.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
        val exam = normal.copy(id = "exam", name = "[考试]高数", note = "考试")
        store.save(Timetable(term = "2026-2027-1", courses = listOf(normal, exam)))
        store.save(Timetable(term = "2026-2027-1", courses = listOf(normal.copy(room = "C-202"))))
        val courses = store.timetable.value.courses
        assertEquals("exam must survive a timetable-only import", 1, courses.count(com.sztu.life.timetable.data.TimetableMerge::isExam))
        assertEquals("C-202", courses.first { it.id == "normal" }.room)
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
        assertEquals(false, worker.saveIfCurrent(Timetable(term = "stale"), token))
        val next = worker.generation()
        first.clear()
        assertEquals(false, worker.saveIfCurrent(Timetable(term = "late"), next))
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
}
