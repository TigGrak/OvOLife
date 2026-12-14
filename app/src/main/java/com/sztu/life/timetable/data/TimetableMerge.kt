package com.sztu.life.timetable.data

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import kotlinx.serialization.json.Json

/** Shared timetable merge/revision helpers so every import path behaves the same. */
object TimetableMerge {

    fun isExam(course: Course): Boolean =
        course.note == "考试" || course.name.startsWith("[考试]")

    /**
     * A timetable fetched from xskb_list.do never contains exam entries. Keep exams that
     * already exist locally unless the incoming snapshot actually carries exam data.
     */
    fun mergeExams(existing: Timetable, incoming: Timetable): Timetable {
        if (incoming.courses.any(::isExam)) return incoming
        val existingExams = existing.courses.filter(::isExam)
        if (existingExams.isEmpty()) return incoming
        val incomingIds = incoming.courses.mapTo(HashSet()) { it.id }
        val preserved = existingExams.filter { it.id !in incomingIds }
        if (preserved.isEmpty()) return incoming
        return incoming.copy(courses = incoming.courses + preserved)
    }
}

object TimetableCodec {

    fun nextRevision(currentRevision: Int, incomingRevision: Int): Int =
        maxOf(currentRevision, incomingRevision) + 1

    fun decode(raw: String?, backup: String?, json: Json): Timetable? {
        raw?.let { decodeOrNull(it, json) }?.let { return it }
        backup?.let { decodeOrNull(it, json) }?.let { return it }
        return null
    }

    private fun decodeOrNull(raw: String, json: Json): Timetable? =
        runCatching { json.decodeFromString(Timetable.serializer(), raw) }.getOrNull()
}
