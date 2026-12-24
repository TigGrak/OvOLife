package com.sztu.life.timetable.data

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableDiffTest {

    private fun course(
        name: String,
        room: String = "C-101",
        weekday: Int = 1,
        start: Int = 1,
        end: Int = 2,
        exam: Boolean = false,
    ) = Course(
        id = "$name-$weekday-$start",
        name = name,
        teacher = "",
        room = room,
        weekday = weekday,
        startPeriod = start,
        endPeriod = end,
        weeks = listOf(WeekRange(1, 20)),
        colorIndex = 0,
        exam = exam,
    )

    private fun timetable(vararg courses: Course, revision: Int = 1) =
        Timetable(courses = courses.toList(), revision = revision)

    @Test
    fun noChangesWhenIdentical() {
        val old = timetable(course("高数"))
        val new = timetable(course("高数"), revision = 2)
        assertFalse(TimetableDiff.compute(old, new).hasAny)
    }

    @Test
    fun detectsRoomAndTimeChanges() {
        val old = timetable(course("高数"), course("英语"))
        val new = timetable(
            course("高数", room = "C-202"),
            course("英语", weekday = 2),
            revision = 2,
        )
        val diff = TimetableDiff.compute(old, new)
        assertTrue(diff.roomChanged.single().startsWith("高数："))
        assertTrue(diff.timeChanged.single().startsWith("英语："))
    }

    @Test
    fun detectsSameNameCoursesSwappingRooms() {
        val monday = course("高数", room = "A101")
        val tuesday = course("高数", room = "B202", weekday = 2)
        val old = timetable(monday, tuesday)
        val new = timetable(monday.copy(id = "new-a", room = "B202"), tuesday.copy(id = "new-b", room = "A101"))
        val change = TimetableDiff.compute(old, new)
        val details = change.roomChanged.single()
        assertTrue(details.contains("周一 1-2 节 A101 → B202"))
        assertTrue(details.contains("周二 1-2 节 B202 → A101"))
        assertTrue(change.timeChanged.isEmpty())
        assertFalse(TimetableDiff.compute(old, timetable(tuesday, monday)).hasAny)
    }

    @Test
    fun detectsExactTimeAndRoomChangesForAnExistingExam() {
        val exam = course("[考试]高数", exam = true).copy(examStartMinute = 540, examEndMinute = 660)
        val updated = exam.copy(examStartMinute = 555, examEndMinute = 675, room = "D-102")
        val diff = TimetableDiff.compute(timetable(exam), timetable(updated))
        assertTrue(diff.timeChanged.single().contains("09:15"))
        assertTrue(diff.roomChanged.single().contains("D-102"))
        assertTrue(diff.examAdded.isEmpty())
        assertTrue(diff.examRemoved.isEmpty())
    }

    @Test
    fun detectsExamAdded() {
        val old = timetable(course("高数"))
        val new = timetable(
            course("高数"),
            course("[考试]高数", exam = true, weekday = 5),
            revision = 2,
        )
        val diff = TimetableDiff.compute(old, new)
        assertEquals(listOf("高数"), diff.examAdded)
        assertTrue(diff.added.isEmpty())
    }

    @Test
    fun detectsExamRemoved() {
        val old = timetable(
            course("高数"),
            course("[考试]高数", exam = true, weekday = 5),
        )
        val new = timetable(course("高数"), revision = 2)
        val diff = TimetableDiff.compute(old, new)
        assertEquals(listOf("高数"), diff.examRemoved)
    }

    @Test
    fun detectsOneOfTwoIdenticalExamRecordsBeingRemoved() {
        val exam = course("[考试]高数", exam = true)
        val duplicate = exam.copy(id = "second-exam")
        val diff = TimetableDiff.compute(timetable(exam, duplicate), timetable(exam))
        assertEquals(listOf("高数"), diff.examRemoved)
        assertTrue(diff.hasAny)
        assertEquals(listOf("高数"), TimetableDiff.compute(timetable(exam), timetable(exam, duplicate)).examAdded)
    }

    @Test
    fun detectsAddedAndRemovedCourses() {
        val old = timetable(course("高数"))
        val new = timetable(course("大物"), revision = 2)
        val diff = TimetableDiff.compute(old, new)
        assertEquals(listOf("大物"), diff.added)
        assertEquals(listOf("高数"), diff.removed)
    }

    @Test
    fun detectsWeekRangeChanges() {
        val old = timetable(course("高数"))
        val new = timetable(
            course("高数").copy(weeks = listOf(WeekRange(1, 8))),
            revision = 2,
        )
        val diff = TimetableDiff.compute(old, new)
        assertTrue(diff.weekChanged.single().startsWith("高数："))
        assertTrue(diff.hasAny)
    }

    @Test
    fun detectsTeacherChanges() {
        val old = timetable(course("高数"))
        val new = timetable(
            course("高数").copy(teacher = "张老师"),
            revision = 2,
        )
        val diff = TimetableDiff.compute(old, new)
        assertTrue(diff.teacherChanged.single().startsWith("高数："))
        assertTrue(diff.hasAny)
    }
}

