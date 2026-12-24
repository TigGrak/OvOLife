package com.sztu.life.timetable.data

import com.sztu.life.timetable.domain.ScheduleResolver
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

        val oldGroups = oldCourses.groupBy { it.exam to it.name }
        val newGroups = newCourses.groupBy { it.exam to it.name }
        for (key in oldGroups.keys intersect newGroups.keys) {
            val name = key.second
            val before = oldGroups.getValue(key)
            val after = newGroups.getValue(key)
            val matched = matchCourses(before, after)
            change(name, before, after, matched, { it.describeTime() })?.let(timeChanged::add)
            change(name, before, after, matched, Course::room)?.let(roomChanged::add)
            change(name, before, after, matched, { it.describeWeeks() })?.let(weekChanged::add)
            change(name, before, after, matched, Course::teacher)?.let(teacherChanged::add)
        }

        val oldExamCounts = oldExams.groupingBy { it.examName() }.eachCount()
        val newExamCounts = newExams.groupingBy { it.examName() }.eachCount()

        return TimetableChanges(
            added = added.sorted(),
            removed = removed.sorted(),
            roomChanged = roomChanged.sorted(),
            timeChanged = timeChanged.sorted(),
            weekChanged = weekChanged.sorted(),
            teacherChanged = teacherChanged.sorted(),
            examAdded = examCountIncrease(oldExamCounts, newExamCounts),
            examRemoved = examCountIncrease(newExamCounts, oldExamCounts),
        )
    }

    private fun matchCourses(before: List<Course>, after: List<Course>): List<Pair<Course, Course>> {
        val old = before.toMutableList()
        val new = after.toMutableList()
        return buildList {
            fun <T> matchUnique(key: (Course) -> T) {
                val left = old.groupBy(key)
                val right = new.groupBy(key)
                for ((value, courses) in left) {
                    val a = courses.singleOrNull() ?: continue
                    val b = right[value]?.singleOrNull() ?: continue
                    add(a to b)
                    old.remove(a)
                    new.remove(b)
                }
            }
            matchUnique(Course::id)
            matchUnique { it.describeTime() to it.describeWeeks() }
            matchUnique { it.describeTime() }
            if (old.size == 1 && new.size == 1) add(old.single() to new.single())
        }
    }

    private fun change(
        name: String, before: List<Course>, after: List<Course>, matched: List<Pair<Course, Course>>,
        value: (Course) -> String,
    ): String? {
        val changed = matched.filter { (a, b) -> value(a) != value(b) }
        val oldValues = before.map(value).filter(String::isNotBlank).toSet()
        val newValues = after.map(value).filter(String::isNotBlank).toSet()
        if (changed.isNotEmpty()) return "$name：" + changed.joinToString("；") { (a, b) ->
            val context = if (before.size > 1 || after.size > 1) "${a.describeTime()} " else ""
            context + "${value(a).ifBlank { "—" }} → ${value(b).ifBlank { "—" }}"
        }
        if (oldValues == newValues) return null
        return "$name：" + oldValues.joinToString("、") + " → " + newValues.joinToString("、")
    }

    private fun Course.examName(): String = name.removePrefix("[考试]")

    private fun examCountIncrease(before: Map<String, Int>, after: Map<String, Int>): List<String> =
        after.keys.sorted().flatMap { name ->
            List((after.getValue(name) - before.getOrDefault(name, 0)).coerceAtLeast(0)) { name }
        }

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
        return if (exam) "${ScheduleResolver.examDate(this) ?: day} ${ScheduleResolver.originalTime(this).label()}"
            else "$day $startPeriod-$endPeriod 节"
    }

    private fun Course.describeWeeks(): String =
        weeks.sortedBy { it.start }.joinToString(",") { "${it.start}-${it.end}" }
}
