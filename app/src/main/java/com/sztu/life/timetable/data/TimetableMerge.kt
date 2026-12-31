package com.sztu.life.timetable.data

import com.sztu.life.SnapshotCodec
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import kotlinx.serialization.json.Json

/** Shared timetable merge/revision helpers so every import path behaves the same. */
object TimetableMerge {
    internal fun retainSelectionCodes(existing: Timetable, incoming: Timetable): Timetable {
        if (existing.accountScope.isBlank() || existing.accountScope != incoming.accountScope ||
            existing.term != incoming.term) return incoming
        val previous = existing.courses.associateBy(Course::id)
        return incoming.copy(courses = incoming.courses.map { course ->
            val old = previous[course.id]
            if (course.exam || old?.name != course.name || old.teacher != course.teacher) return@map course
            val code = course.selectionCourseCode.ifBlank { old.selectionCourseCode }
            fun detail(value: String, previousValue: String): String = value.ifBlank {
                previousValue.takeIf { code == old.selectionCourseCode }.orEmpty()
            }
            course.copy(
                selectionCourseCode = code,
                selectionCourseAttribute = detail(course.selectionCourseAttribute, old.selectionCourseAttribute),
                selectionCourseCredits = detail(course.selectionCourseCredits, old.selectionCourseCredits),
            )
        })
    }

    internal fun retainPlanDetails(existing: Timetable, incoming: Timetable): Timetable {
        if (existing.accountScope.isBlank() || existing.accountScope != incoming.accountScope ||
            existing.term != incoming.term) return incoming
        val byId = existing.courses.associateBy { it.id }
        return incoming.copy(courses = incoming.courses.map { course ->
            val old = byId[course.id]?.takeIf { it.name == course.name }
            val retained = course.compatiblePlanDetails(old?.planDetails)
            if (!course.exam && course.planDetails == null && retained != null) {
                course.copy(planDetails = retained)
            } else course
        })
    }

    fun isExam(course: Course): Boolean = course.exam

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
     * A course-only import or failed exam lookup leaves existing exams intact. A complete
     * exam response can replace them with an empty list.
     */
    fun mergeExams(existing: Timetable, incoming: Timetable, examsConfirmed: Boolean = false): Timetable {
        if (examsConfirmed || incoming.courses.any(::isExam)) return incoming
        if (existing.term != incoming.term || existing.accountScope != incoming.accountScope) return incoming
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

    fun encode(value: Timetable, json: Json): String =
        SnapshotCodec.pack(json.encodeToString(Timetable.serializer(), value))

    fun decode(raw: String?, backup: String?, json: Json): Timetable? {
        raw?.let { decodeOrNull(it, json) }?.let { return it }
        backup?.let { decodeOrNull(it, json) }?.let { return it }
        return null
    }

    internal fun decodeOrNull(raw: String, json: Json): Timetable? =
        runCatching { json.decodeFromString(Timetable.serializer(), SnapshotCodec.unpack(raw)) }.getOrNull()
}
