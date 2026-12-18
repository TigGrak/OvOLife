package com.sztu.life.timetable.data

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import kotlinx.serialization.json.Json

/** Shared timetable merge/revision helpers so every import path behaves the same. */
object TimetableMerge {

    fun isExam(course: Course): Boolean =
        course.exam || course.note == "考试" || course.name.startsWith("[考试]")

    fun normalizeImportMetadata(timetable: Timetable): Timetable = timetable.copy(courses = timetable.courses.map { course ->
        val exam = isExam(course)
        course.copy(
            note = "",
            exam = exam,
            sourceLabel = course.sourceLabel.ifBlank { course.note.takeUnless { exam }.orEmpty() },
        )
    })

    /** Keep source IDs across unambiguous updates to the same imported course. */
    internal fun retainCourseIds(existing: Timetable, incoming: Timetable): Timetable {
        if (existing.term != incoming.term || existing.accountScope != incoming.accountScope) return incoming
        val unchangedIds = existing.courses.mapTo(hashSetOf()) { it.id }
            .intersect(incoming.courses.mapTo(hashSetOf()) { it.id })
        val old = existing.courses.filter { it.id !in unchangedIds && !isExam(it) }
        val fresh = incoming.courses.filter { it.id !in unchangedIds && !isExam(it) }
        fun family(course: Course) = Triple(course.name.trim(), course.teacher.trim(), course.sourceLabel)
        fun slot(course: Course) = Triple(course.weekday, course.startPeriod, course.endPeriod)
        val oldByFamily = old.groupBy(::family)
        val newByFamily = fresh.groupBy(::family)
        val replacements = mutableMapOf<String, String>()
        for ((key, newRules) in newByFamily) {
            val oldRules = oldByFamily[key].orEmpty()
            val oldSlots = oldRules.groupBy(::slot)
            val newSlots = newRules.groupBy(::slot)
            for ((time, rules) in newSlots) {
                val before = oldSlots[time]?.singleOrNull() ?: continue
                val after = rules.singleOrNull() ?: continue
                replacements[after.id] = before.id
            }
            val before = oldRules.filterNot { it.id in replacements.values }.singleOrNull()
            val after = newRules.filterNot { it.id in replacements }.singleOrNull()
            if (before != null && after != null) replacements[after.id] = before.id
        }
        return incoming.copy(courses = incoming.courses.map { course ->
            replacements[course.id]?.let { course.copy(id = it) } ?: course
        })
    }

    /**
     * A timetable fetched from xskb_list.do never contains exam entries. Keep exams that
     * already exist locally unless the incoming snapshot actually carries exam data.
     */
    fun mergeExams(existing: Timetable, incoming: Timetable): Timetable {
        if (incoming.courses.any(::isExam)) return incoming
        if (existing.term != incoming.term || (existing.accountScope != incoming.accountScope &&
                !(existing.accountScope.isEmpty() && incoming.allowLegacyOverrides))) return incoming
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
        runCatching { TimetableMerge.normalizeImportMetadata(json.decodeFromString(Timetable.serializer(), raw)) }.getOrNull()
}
