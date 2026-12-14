package com.sztu.life.timetable.data

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable

data class TimetableChanges(
    val added: List<String> = emptyList(),
    val removed: List<String> = emptyList(),
    val roomChanged: List<String> = emptyList(),
    val timeChanged: List<String> = emptyList(),
    val weekChanged: List<String> = emptyList(),
    val teacherChanged: List<String> = emptyList(),
    val examAdded: List<String> = emptyList(),
    val examRemoved: List<String> = emptyList(),
) {
    val hasAny: Boolean
        get() = added.isNotEmpty() || removed.isNotEmpty() || roomChanged.isNotEmpty() ||
            timeChanged.isNotEmpty() || weekChanged.isNotEmpty() || teacherChanged.isNotEmpty() ||
            examAdded.isNotEmpty() || examRemoved.isNotEmpty()
}

object TimetableDiff {

    fun compute(old: Timetable, new: Timetable): TimetableChanges {
        if (old.revision == 0) return TimetableChanges()
        val oldCourses = old.courses
        val newCourses = new.courses
        val oldExams = oldCourses.filter { TimetableMerge.isExam(it) }
        val newExams = newCourses.filter { TimetableMerge.isExam(it) }
        val oldNormal = oldCourses.filterNot { TimetableMerge.isExam(it) }
        val newNormal = newCourses.filterNot { TimetableMerge.isExam(it) }

        val oldByName = oldNormal.groupBy { it.name }
        val newByName = newNormal.groupBy { it.name }

        val added = (newByName.keys - oldByName.keys).toList()
        val removed = (oldByName.keys - newByName.keys).toList()
        val roomChanged = mutableListOf<String>()
        val timeChanged = mutableListOf<String>()
        val weekChanged = mutableListOf<String>()
        val teacherChanged = mutableListOf<String>()

        for (name in oldByName.keys intersect newByName.keys) {
            val before: List<Course> = oldByName[name].orEmpty()
            val after: List<Course> = newByName[name].orEmpty()
            val beforeTimes = before.map { it.describeTime() }.toSet()
            val afterTimes = after.map { it.describeTime() }.toSet()
            if (beforeTimes != afterTimes) {
                timeChanged += "$name：" + beforeTimes.joinToString("、") + " → " +
                    afterTimes.joinToString("、")
            }
            val beforeRooms = before.map { it.room }.filter { it.isNotBlank() }.toSet()
            val afterRooms = after.map { it.room }.filter { it.isNotBlank() }.toSet()
            if (beforeRooms != afterRooms) {
                roomChanged += "$name：" + beforeRooms.joinToString("、") + " → " +
                    afterRooms.joinToString("、")
            }
            val beforeWeeks = before.map { it.describeWeeks() }.toSet()
            val afterWeeks = after.map { it.describeWeeks() }.toSet()
            if (beforeWeeks != afterWeeks) {
                weekChanged += "$name：" + beforeWeeks.joinToString("、") + " → " +
                    afterWeeks.joinToString("、")
            }
            val beforeTeachers = before.map { it.teacher }.filter { it.isNotBlank() }.toSet()
            val afterTeachers = after.map { it.teacher }.filter { it.isNotBlank() }.toSet()
            if (beforeTeachers != afterTeachers) {
                teacherChanged += "$name：" + beforeTeachers.joinToString("、") + " → " +
                    afterTeachers.joinToString("、")
            }
        }

        val oldExamNames = oldExams.map { it.examName() }.toSet()
        val newExamNames = newExams.map { it.examName() }.toSet()

        return TimetableChanges(
            added = added.sorted(),
            removed = removed.sorted(),
            roomChanged = roomChanged.sorted(),
            timeChanged = timeChanged.sorted(),
            weekChanged = weekChanged.sorted(),
            teacherChanged = teacherChanged.sorted(),
            examAdded = (newExamNames - oldExamNames).sorted(),
            examRemoved = (oldExamNames - newExamNames).sorted(),
        )
    }

    private fun Course.examName(): String = name.removePrefix("[考试]")

    private fun Course.describeTime(): String {
        val day = when (weekday) {
            1 -> "周一"
            2 -> "周二"
            3 -> "周三"
            4 -> "周四"
            5 -> "周五"
            6 -> "周六"
            else -> "周日"
        }
        return "$day $startPeriod-$endPeriod 节"
    }

    private fun Course.describeWeeks(): String =
        weeks.sortedBy { it.start }.joinToString(",") { "${it.start}-${it.end}" }
}
