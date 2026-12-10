package com.sztu.life.timetable.data

import com.sztu.life.timetable.model.Timetable

import com.sztu.life.timetable.model.Course

data class TimetableChanges(
    val added: List<String> = emptyList(),
    val removed: List<String> = emptyList(),
    val roomChanged: List<String> = emptyList(),
    val timeChanged: List<String> = emptyList(),
    val examAdded: List<String> = emptyList(),
    val examRemoved: List<String> = emptyList(),
) {
    val hasAny: Boolean
        get() = added.isNotEmpty() || removed.isNotEmpty() || roomChanged.isNotEmpty() ||
            timeChanged.isNotEmpty() || examAdded.isNotEmpty() || examRemoved.isNotEmpty()
}

object TimetableDiff {

    fun compute(old: Timetable, new: Timetable): TimetableChanges {
        if (old.revision == 0) return TimetableChanges()
        val oldCourses = old.courses
        val newCourses = new.courses
        val oldExams = oldCourses.filter { it.isExam() }
        val newExams = newCourses.filter { it.isExam() }
        val oldNormal = oldCourses.filterNot { it.isExam() }
        val newNormal = newCourses.filterNot { it.isExam() }

        val oldByName = oldNormal.groupBy { it.name }
        val newByName = newNormal.groupBy { it.name }

        val added = (newByName.keys - oldByName.keys).toList()
        val removed = (oldByName.keys - newByName.keys).toList()
        val roomChanged = mutableListOf<String>()
        val timeChanged = mutableListOf<String>()

        for (name in oldByName.keys intersect newByName.keys) {
            val before = oldByName[name].orEmpty()
            val after = newByName[name].orEmpty()
            if (before.map { it.timeKey() }.toSet() != after.map { it.timeKey() }.toSet()) {
                timeChanged += name
            }
            if (before.map { it.room }.toSet() != after.map { it.room }.toSet()) {
                roomChanged += name
            }
        }

        val oldExamNames = oldExams.map { it.examName() }.toSet()
        val newExamNames = newExams.map { it.examName() }.toSet()

        return TimetableChanges(
            added = added.sorted(),
            removed = removed.sorted(),
            roomChanged = roomChanged.sorted(),
            timeChanged = timeChanged.sorted(),
            examAdded = (newExamNames - oldExamNames).sorted(),
            examRemoved = (oldExamNames - newExamNames).sorted(),
        )
    }

    private fun Course.isExam(): Boolean = name.startsWith("[考试]") || note == "考试"
    private fun Course.examName(): String = name.removePrefix("[考试]")
    private fun Course.timeKey(): String = "$weekday-$startPeriod-$endPeriod"
}
