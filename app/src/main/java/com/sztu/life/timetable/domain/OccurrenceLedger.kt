package com.sztu.life.timetable.domain

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Immutable reference to the originating occurrence, not to its current grid position. */
@Serializable
data class OccurrenceRef(
    val date: String, val time: ScheduleTime, val rule: String,
    val eventId: String? = null, val course: CourseOccurrenceKey? = null,
    val sourceLabel: String = "",
) {
    companion object {
        fun school(course: Course, key: CourseOccurrenceKey, rule: String, date: LocalDate, time: ScheduleTime) =
            OccurrenceRef(date.toString(), time, rule, course = key, sourceLabel = course.sourceLabel)

        fun personal(id: String, rule: String, date: LocalDate, time: ScheduleTime) =
            OccurrenceRef(date.toString(), time, rule, eventId = id)
    }
}

@Serializable
data class OccurrenceEdit(
    val ref: OccurrenceRef, val date: String? = null, val time: ScheduleTime? = null,
    val room: String? = null, val cancelled: Boolean = false, val note: String? = null,
) {
    fun noteOnly(): OccurrenceEdit? = note?.let { OccurrenceEdit(ref, note = it) }
}

internal data class OccurrenceRow(val original: ScheduleItem, val edit: OccurrenceEdit?, val current: ScheduleItem) {
    val ref get() = requireNotNull(original.occurrence)
}

internal class OccurrenceLedger(
    private val source: Timetable, private val window: ScheduleWindow,
    private val originals: List<ScheduleItem>, private val edits: List<OccurrenceEdit>,
) {
    private fun matches(ref: OccurrenceRef, item: ScheduleItem): Boolean {
        val key = item.occurrence ?: return false
        if (ref.date != key.date || ref.time != key.time || ref.rule != key.rule) return false
        if (ref.course != null) {
            return item.course != null && ref.sourceLabel == key.sourceLabel &&
                ScheduleResolver.boundCourse(source, window, ref.course, ref.course.week) == item.course
        }
        return ref.eventId != null && ref.eventId == key.eventId
    }

    // An exception may only affect exactly one original occurrence, and vice versa.
    private val byOriginalPosition = originals.withIndex().groupBy(
        { it.value.occurrence?.let { ref -> Triple(ref.date, ref.time, ref.rule) } },
        { it.index },
    )
    private val bound = edits.mapNotNull { patch ->
        val id = Triple(patch.ref.date, patch.ref.time, patch.ref.rule)
        val index = byOriginalPosition[id].orEmpty().filter { matches(patch.ref, originals[it]) }.singleOrNull()
        val target = patch.date?.let(WeekMath::parseDate)
        if (patch.date != null && (target == null || !window.includes(target))) null
        else index?.let { it to patch }
    }.groupBy({ it.first }, { it.second }).mapNotNull { (index, patches) ->
        patches.singleOrNull()?.let { index to it }
    }.toMap()

    private fun apply(item: ScheduleItem, patch: OccurrenceEdit?): ScheduleItem =
        if (patch == null) item else item.copy(
            date = patch.date?.let(WeekMath::parseDate) ?: item.date,
            time = patch.time ?: item.time, room = patch.room ?: item.room, note = patch.note ?: item.note,
            isEdited = item.isEdited || patch.date != null || patch.time != null || patch.room != null,
        )

    val visible: List<ScheduleItem> get() = originals.mapIndexedNotNull { i, item ->
        val patch = bound[i]
        if (patch?.cancelled == true) null else apply(item, patch)
    }
    fun hasSameEdits(value: List<OccurrenceEdit>): Boolean = edits == value

    val pending: List<OccurrenceEdit> get() = edits.filterNot(bound.values::contains)

    fun rows(courses: Set<Course>?, eventId: String): List<OccurrenceRow> = rows(courses, setOf(eventId))

    fun rows(courses: Set<Course>?, eventIds: Set<String>): List<OccurrenceRow> = originals.mapIndexedNotNull { index, item ->
        if (item.occurrence == null || (item.course !in courses.orEmpty() && item.eventId !in eventIds)) null
        else OccurrenceRow(item, bound[index], apply(item, bound[index]))
    }.sortedWith(compareBy({ it.original.date }, { it.original.time.start }, { it.original.room }))

    fun inCurrentScope(key: CourseOccurrenceKey): Boolean =
        key.term == source.term.ifBlank { window.firstMonday.toString() } &&
            (key.accountScope == source.accountScope || (key.accountScope.isEmpty() && source.allowLegacyOverrides))

    fun sameRule(a: OccurrenceRef, b: OccurrenceRef, sameTime: Boolean = true): Boolean =
        a.rule == b.rule && (!sameTime || a.time == b.time) &&
            (if (a.course == null) a.eventId != null && a.eventId == b.eventId else
                b.course != null && a.sourceLabel == b.sourceLabel &&
                ScheduleResolver.boundCourse(source, window, a.course, a.course.week)?.let {
                    it == ScheduleResolver.boundCourse(source, window, b.course, b.course.week)
                } == true)

    /** Only a supplied field is changed; null means to leave its current rule/exception intact. */
    fun changes(
        rows: List<OccurrenceRow>, weekday: Int? = null, week: Int? = null, time: ScheduleTime? = null,
        room: String? = null, cancel: Boolean = false, restore: Boolean = false, note: String? = null,
    ): List<Pair<OccurrenceRow, OccurrenceEdit?>> {
        require((week == null && note == null) || rows.size == 1)
        require(time == null || time.isValid)
        return rows.distinctBy { it.ref }.mapNotNull { row ->
            val previous = row.edit
            val target = if (weekday == null && week == null) previous?.date else {
                val dates = WeekMath.datesOfWeek(window.firstMonday, week ?: window.weekOf(row.current.date))
                dates[(weekday ?: (row.current.date.dayOfWeek.ordinal + 1)) - 1].toString()
            }
            val fresh = if (restore) previous?.noteOnly() else OccurrenceEdit(
                previous?.ref ?: row.ref,
                target?.takeUnless { it == row.ref.date },
                (time ?: previous?.time)?.takeUnless { it == row.original.time },
                (room ?: previous?.room)?.takeUnless { it == row.original.room },
                cancel || previous?.cancelled == true,
                (note ?: previous?.note)?.takeUnless { it == row.original.note },
            ).takeUnless { it.date == null && it.time == null && it.room == null && !it.cancelled && it.note == null }
            if (fresh == previous) null else row to fresh
        }
    }

    fun preview(changes: List<Pair<OccurrenceRow, OccurrenceEdit?>>): List<Pair<Int, String>> {
        val affected = changes.mapTo(mutableSetOf()) { it.first.ref }
        val new = changes.mapNotNull { (row, patch) -> if (patch?.cancelled == true) null else apply(row.original, patch) }
        val originalState = changes.associate { it.first.ref to it.first }
        val others = visible.filterNot { it.occurrence in affected }
        return new.filter { candidate ->
            val row = originalState[candidate.occurrence]
            row == null || row.edit?.cancelled == true || row.current.date != candidate.date || row.current.time != candidate.time
        }.flatMap { item ->
            (others + new).filter { other ->
                other.occurrence != item.occurrence && other.date == item.date && other.time.overlaps(item.time)
            }.map { window.weekOf(item.date) to it.name }
        }.distinct().sortedBy { it.first }
    }

    fun result(changes: List<Pair<OccurrenceRow, OccurrenceEdit?>>): List<OccurrenceEdit> {
        val changed = changes.mapNotNullTo(mutableSetOf()) { it.first.edit }
        return edits.filterNot(changed::contains) + changes.mapNotNull { it.second }
    }

    fun projected(row: OccurrenceRow, patch: OccurrenceEdit?) = apply(row.original, patch)

    companion object {
        fun open(source: Timetable, local: PersonalSchedule, window: ScheduleWindow) =
            OccurrenceLedger(source, window, (1..window.maxWeek).flatMap {
                ScheduleResolver.sourceWeek(source, local, window, it)
            }, local.occurrenceEdits)
    }
}

internal data class ScheduleDelta(val previous: ScheduleItem?, val next: ScheduleItem?)

internal fun scheduleDelta(
    previous: Collection<ScheduleItem>, next: Collection<ScheduleItem>, window: ScheduleWindow,
): List<ScheduleDelta> {
    fun week(item: ScheduleItem) =
        window.weekOf(item.occurrence?.date?.let(WeekMath::parseDate) ?: item.date)
    fun identity(item: ScheduleItem) = Triple(item.eventId ?: item.course?.id.orEmpty(), item.occurrence?.rule, week(item))
    val a = previous.groupBy(::identity)
    val b = next.groupBy(::identity)
    return (a.keys + b.keys).flatMap { key ->
        val old = a[key].orEmpty()
        val new = b[key].orEmpty()
        val unchanged = old.intersect(new.toSet())
        val gone = old.filterNot(unchanged::contains)
        val added = new.filterNot(unchanged::contains)
        (0 until maxOf(gone.size, added.size)).mapNotNull { index ->
            val before = gone.getOrNull(index)
            val after = added.getOrNull(index)
            // A change to internal identifiers is not a visible change; previews
            // include only dates, times, locations, titles or notes that changed.
            if (before != null && after != null && before.date == after.date && before.time == after.time &&
                before.room == after.room && before.name == after.name && before.note == after.note) null
            else ScheduleDelta(before, after)
        }
    }.sortedWith(compareBy({ (it.previous ?: it.next)!!.date }, { (it.previous ?: it.next)!!.time.start }))
}

/** Save one note against its original occurrence. If this same transaction edits its rule,
 * carry the note within the same original week only when exactly one row still belongs to that
 * rule; otherwise retain it as pending instead of attaching it to a different session. */
internal fun PersonalSchedule.saveOccurrenceNote(
    source: Timetable, window: ScheduleWindow, previous: OccurrenceRow, note: String,
): PersonalSchedule {
    val ledger = OccurrenceLedger.open(source, this, window)
    val before = previous.ref
    val oldWeek = WeekMath.parseDate(before.date)?.let(window::weekOf)
    val rows = ledger.rows(previous.original.course?.let(::setOf), setOfNotNull(previous.original.eventId))
    val target = rows.singleOrNull { row ->
        ledger.sameRule(before, row.ref, sameTime = false) && row.ref.date.let(WeekMath::parseDate)?.let(window::weekOf) == oldWeek
    }
    if (target != null && target.edit == previous.edit) {
        val changes = ledger.changes(listOf(target), note = note.trim())
        return copy(occurrenceEdits = ledger.result(changes))
    }
    if (target != null && target.ref != before) {
        val old = occurrenceEdits.filterNot { it == previous.edit } + listOfNotNull(
            previous.edit?.copy(note = null)?.takeIf {
                it.date != null || it.time != null || it.room != null || it.cancelled
            },
        )
        val changes = ledger.changes(listOf(target), note = note.trim())
        return if (changes.isEmpty()) copy(occurrenceEdits = old)
        else copy(occurrenceEdits = old.filterNot { it == target.edit } + changes.mapNotNull { it.second })
    }
    if (target != null) {
        val changes = ledger.changes(listOf(target), note = note.trim())
        return copy(occurrenceEdits = ledger.result(changes))
    }
    val pending = previous.edit?.copy(note = note.trim()) ?: OccurrenceEdit(before, note = note.trim())
    return copy(occurrenceEdits = occurrenceEdits.filterNot { it == previous.edit || it.ref == pending.ref } + pending)
}
