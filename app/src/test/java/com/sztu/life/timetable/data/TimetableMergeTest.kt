package com.sztu.life.timetable.data

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableMergeTest {

    private fun course(
        id: String,
        name: String = id,
        note: String = "",
    ) = Course(
        id = id,
        name = name,
        teacher = "",
        room = "",
        weekday = 1,
        startPeriod = 1,
        endPeriod = 2,
        weeks = listOf(WeekRange(1, 16)),
        colorIndex = 0,
        note = note,
    )

    @Test
    fun mergeExamsKeepsLocalExamsWhenIncomingHasNone() {
        val existing = Timetable(
            term = "2026-2027-1",
            courses = listOf(course("math"), course("exam-1", name = "[考试]高数", note = "考试")),
        )
        val incoming = Timetable(term = "2026-2027-1", courses = listOf(course("math", name = "高数")))
        val merged = TimetableMerge.mergeExams(existing, incoming)
        assertTrue(merged.courses.any { TimetableMerge.isExam(it) })
        assertEquals(2, merged.courses.size)
    }

    @Test
    fun mergeExamsUsesIncomingWhenItCarriesExamData() {
        val existing = Timetable(courses = listOf(course("old-exam", name = "[考试]旧考试", note = "考试")))
        val incoming = Timetable(courses = listOf(course("new-exam", name = "[考试]新考试", note = "考试")))
        val merged = TimetableMerge.mergeExams(existing, incoming)
        assertEquals(listOf("new-exam"), merged.courses.map { it.id })
    }

    @Test
    fun revisionAlwaysIncreasesFromStoredSnapshot() {
        assertEquals(6, TimetableCodec.nextRevision(currentRevision = 5, incomingRevision = 0))
        assertEquals(1, TimetableCodec.nextRevision(currentRevision = 0, incomingRevision = 0))
        assertEquals(8, TimetableCodec.nextRevision(currentRevision = 5, incomingRevision = 7))
    }

    @Test
    fun decodeFallsBackToBackupAndReturnsNullWhenBothAreBroken() {
        val json = Json { ignoreUnknownKeys = true }
        val valid = json.encodeToString(Timetable.serializer(), Timetable(term = "2026-2027-1"))
        assertEquals("2026-2027-1", TimetableCodec.decode("{broken", valid, json)?.term)
        assertNull(TimetableCodec.decode("{broken", "{also broken", json))
        assertEquals("2026-2027-1", TimetableCodec.decode(valid, null, json)?.term)
    }
}
