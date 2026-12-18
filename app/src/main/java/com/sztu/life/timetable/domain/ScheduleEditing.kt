package com.sztu.life.timetable.domain

import com.sztu.life.timetable.data.TimetableMerge
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable

internal fun PersonalSchedule.editEvent(
    source: Timetable, window: ScheduleWindow, id: String, form: EventDraft?,
): PersonalSchedule {
    val others = events.filterNot { it.id == id }
    if (form == null) return copy(events = others, occurrenceEdits = occurrenceEdits.filterNot { it.ref.eventId == id })
    val plan = form.plan
    require(plan.validFor(window))
    val name = form.name.trim()
    val key = ScheduleColors.key(name)
    val colors = ScheduleColors.forSchedule(source, this)
    val color = colors[key] ?: ScheduleColors.assign(listOf(name), colors).getValue(key)
    val old = events.find { it.id == id }
    // Preserve legacy first-week exceptions when only editing text.
    val event = if (old != null && old.editorPlan(window) == plan) {
        old.copy(name = name, room = form.room.trim(), note = form.note.trim())
    } else PersonalEvent(
        id, name, plan.firstDate(window).toString(), plan.slots.minBy { it.weekday }.time,
        form.note.trim(), form.room.trim(), plan = plan,
    )
    return copy(events = others + event, eventColors = eventColors + (key to color))
}

/** A place in the school timetable, not a new personal event. */
internal data class CourseRow(
    val course: Course,
    val key: CourseOccurrenceKey,
    val plan: SchedulePlan,
    val room: String,
    val note: String,
)

/** Same display name is the only grouping criterion within the current timetable. Each
 * imported row retains its independent, source-scoped binding for refresh and exceptions. */
internal data class CourseGroup(val rows: List<CourseRow>) {
    val courses = rows.mapTo(mutableSetOf()) { it.course }
    val plan: SchedulePlan = run {
        val weeks = rows.flatMap { it.plan.weeks }.toSet()
        SchedulePlan(weeks, rows.flatMapIndexed { index, row ->
            row.plan.slots.map { slot ->
                slot.copy(sourceRow = index, sourceWeeks = (slot.sourceWeeks ?: row.plan.weeks).takeUnless { it == weeks })
            }
        })
    }

    // Restore per-row masks when reopening/cancelling the week chooser. Deliberately
    // applying a different set edits all displayed time slots together.
    fun changeWeeks(current: SchedulePlan, weeks: Set<Int>): SchedulePlan = current.copy(
        weeks = weeks, slots = current.slots.map { slot ->
            val mask = slot.sourceRow?.let { rows[it].plan.weeks }
            slot.copy(sourceWeeks = mask?.takeIf { weeks == plan.weeks && it != weeks })
        },
    )

    fun changeSlots(current: SchedulePlan, slots: List<WeeklySlot>): SchedulePlan {
        val target = current.slots.firstOrNull { it.sourceWeeks == null } ?: current.slots.firstOrNull()
        val assigned = slots.map {
            if (it.sourceRow != null) it else it.copy(sourceRow = target?.sourceRow ?: 0, sourceWeeks = target?.sourceWeeks)
        }
        val weeks = if (assigned.isEmpty()) current.weeks else assigned.flatMap { it.sourceWeeks ?: current.weeks }.toSet()
        return SchedulePlan(weeks, assigned)
    }

    companion object {
        fun open(source: Timetable, window: ScheduleWindow, local: PersonalSchedule, selected: ScheduleItem): CourseGroup {
            val focus = requireNotNull(selected.course)
            val focusKey = requireNotNull(selected.courseKey)
            val courses = source.courses.filter {
                !TimetableMerge.isExam(it) && sameScheduleName(it.name, focus.name)
            }
            val rows = courses.mapNotNull { course ->
                val official = ScheduleResolver.originalPlan(course, window)
                val anchor = official.weeks.minOrNull() ?: return@mapNotNull null
                val key = if (course == focus) focusKey else ScheduleResolver.key(source, window, anchor, course)
                if (ScheduleResolver.boundCourse(source, window, key, key.week) != course) return@mapNotNull null
                val saved = local.coursePlans.lastOrNull {
                    ScheduleResolver.boundCourse(source, window, it.key, it.key.week) == course
                }
                val sample = if (course == focus) selected else if (saved == null) {
                    ScheduleResolver.sourceWeek(source, local, window, anchor).firstOrNull { it.course == course }
                } else null
                val plan = when {
                    saved != null && !saved.followsSource -> saved.plan
                    sample != null && sample.time != official.slots.single().time ->
                        official.copy(slots = listOf(WeeklySlot(course.weekday, sample.time)))
                    else -> official
                }
                CourseRow(course, saved?.key ?: key, plan, saved?.room ?: sample?.room ?: course.room,
                    saved?.note ?: sample?.note.orEmpty())
            }
            require(rows.any { it.course == focus })
            return CourseGroup(rows)
        }
    }
}

internal fun PersonalSchedule.editGroup(
    source: Timetable, window: ScheduleWindow, group: CourseGroup, initial: EventDraft, form: EventDraft, reset: Boolean,
): PersonalSchedule {
    if (!reset) require(form.plan.validFor(window))
    val notesChanged = form.note != initial.note
    val roomChanged = form.room != initial.room
    var result = this
    for ((index, row) in group.rows.withIndex()) {
        val course = row.course
        check(ScheduleResolver.boundCourse(source, window, row.key, row.key.week) == course)
        val official = ScheduleResolver.originalPlan(course, window)
        val slots = form.plan.slots.filter { (it.sourceRow ?: 0) == index }
        val plan = when {
            reset -> official
            slots.isEmpty() -> SchedulePlan(emptySet(), emptyList()) // suppress only this original row
            else -> {
                val weeks = slots.flatMap { it.sourceWeeks ?: form.plan.weeks }.toSet()
                SchedulePlan(weeks, slots.map {
                    it.copy(sourceRow = null, sourceWeeks = (it.sourceWeeks ?: form.plan.weeks).takeUnless { mask -> mask == weeks })
                })
            }
        }
        val room = when {
            reset -> course.room
            roomChanged -> form.room.trim()
            else -> row.room
        }
        val note = if (notesChanged) form.note.trim() else row.note
        if (!reset && plan == row.plan && room == row.room && note == row.note) continue
        fun belongs(key: CourseOccurrenceKey) = ScheduleResolver.boundCourse(source, window, key, key.week) == course
        val otherPlans = result.coursePlans.filterNot { belongs(it.key) }
        val legacyNotes = reset && !notesChanged && result.overrides.any { belongs(it.key) && it.note != null }
        val remaining = result.overrides.mapNotNull {
            when {
                !belongs(it.key) -> it
                legacyNotes && it.note != null -> it.copy(time = null, room = null)
                else -> null
            }
        }
        val change = CoursePlan(row.key, plan, room.takeUnless { it == course.room }, note, followsSource = plan == official)
        val useOfficial = change.followsSource && change.room == null && (note.isEmpty() || legacyNotes)
        result = result.copy(coursePlans = if (useOfficial) otherPlans else otherPlans + change, overrides = remaining)
    }
    if (!reset) return result
    val resetEdits = result.occurrenceEdits.mapNotNull { patch ->
        val key = patch.ref.course ?: return@mapNotNull patch
        val course = ScheduleResolver.boundCourse(source, window, key, key.week)
        if (course == null || course !in group.courses || course.sourceLabel != patch.ref.sourceLabel) return@mapNotNull patch
        val note = patch.noteOnly() ?: return@mapNotNull null
        if (patch.ref.rule != "default") return@mapNotNull note
        val originalWeek = WeekMath.parseDate(patch.ref.date)?.let(window::weekOf) ?: return@mapNotNull note
        val official = ScheduleResolver.sourceWeek(source, result, window, originalWeek)
            .singleOrNull { it.course == course && it.occurrence?.rule == "default" }?.occurrence
        if (official == null) note else note.copy(ref = official)
    }
    // Do not collapse two previously independent annotations onto an ambiguous target.
    val unique = resetEdits.groupBy { it.ref }
    return result.copy(occurrenceEdits = unique.values.flatten())

}

internal fun SchedulePlan.rules(slots: List<WeeklySlot>, rowCount: Int): SchedulePlan {
    val assigned = slots.map { slot ->
        slot.copy(sourceRow = if (rowCount == 0) null else slot.sourceRow ?: 0,
            sourceWeeks = slot.sourceWeeks ?: weeks)
    }
    val all = assigned.flatMap { it.sourceWeeks.orEmpty() }.toSet()
    return SchedulePlan(all, assigned.map { it.copy(sourceWeeks = it.sourceWeeks?.takeUnless { mask -> mask == all }) })
}

internal fun findPlanConflicts(
    plan: SchedulePlan, eventId: String, courses: Set<Course>?, itemsInWeek: (Int) -> List<ScheduleItem>,
): List<Pair<Int, String>> = findPlanConflicts(plan, setOf(eventId), courses, itemsInWeek)

internal fun findPlanConflicts(
    plan: SchedulePlan, eventIds: Set<String>, courses: Set<Course>?, itemsInWeek: (Int) -> List<ScheduleItem>,
): List<Pair<Int, String>> = plan.weeks.sorted().flatMap { week ->
    val items = itemsInWeek(week)
    plan.slotsIn(week).flatMap { slot ->
        items.filter { item ->
            val same = item.course in courses.orEmpty() || item.eventId in eventIds
            !same && item.date.dayOfWeek.ordinal + 1 == slot.weekday && item.time.overlaps(slot.time)
        }.map { week to it.name }
    }
}.distinct()

internal fun sameScheduleName(a: String, b: String): Boolean = a.trim().isNotEmpty() && a.trim() == b.trim()

internal data class ExistingSchedule(val eventId: String?, val course: Course?)

internal fun existingSchedule(
    source: Timetable, local: PersonalSchedule, name: String, except: Set<String> = emptySet(),
): ExistingSchedule? {
    val event = local.events.firstOrNull { it.id !in except && sameScheduleName(it.name, name) }
    val course = source.courses.firstOrNull { !TimetableMerge.isExam(it) && sameScheduleName(it.name, name) }
    return if (event == null && course == null) null else ExistingSchedule(event?.id, course)
}

internal fun combinedRules(
    courseGroup: CourseGroup?, events: List<PersonalEvent>, window: ScheduleWindow,
): SchedulePlan? {
    if (courseGroup == null && events.isEmpty()) return null
    val coursePlan = courseGroup?.plan
    val courseRows = courseGroup?.rows?.size ?: 0
    val slots = coursePlan?.slots.orEmpty().map { it.copy(sourceWeeks = it.sourceWeeks ?: coursePlan?.weeks) } +
        events.flatMapIndexed { row, event ->
            val plan = event.editorPlan(window)
            plan.slots.map { it.copy(sourceRow = courseRows + row, sourceWeeks = it.sourceWeeks ?: plan.weeks) }
        }
    return SchedulePlan(emptySet(), emptyList()).rules(slots, courseRows + events.size)
}

internal fun PersonalSchedule.editCombinedEvents(
    source: Timetable, window: ScheduleWindow, originals: List<PersonalEvent>,
    courseRows: Int, initial: EventDraft, form: EventDraft, remove: Boolean,
): PersonalSchedule {
    var current = this
    for ((i, event) in originals.withIndex()) {
        val slots = form.plan.slots.filter { it.sourceRow == courseRows + i }
        val changedNote = if (form.note != initial.note) form.note else event.note
        val changedRoom = if (form.room != initial.room) form.room else event.room
        if (remove || slots.isEmpty()) {
            current = current.editEvent(source, window, event.id, null)
        } else {
            val weeks = slots.flatMap { it.sourceWeeks ?: form.plan.weeks }.toSet()
            val plan = SchedulePlan(weeks, slots.map { slot -> slot.copy(
                sourceRow = null, sourceWeeks = (slot.sourceWeeks ?: form.plan.weeks).takeUnless { it == weeks },
            ) })
            if (plan != event.editorPlan(window) || changedNote != event.note || changedRoom != event.room ||
                !sameScheduleName(event.name, form.name)) {
                current = current.editEvent(source, window, event.id, EventDraft(
                    event.id, form.name, changedRoom, changedNote, plan,
                ))
            }
        }
    }
    return current
}

/** Exams can be fetched alone, and a local schedule may outlive a deleted import. Neither
 * constitutes a timetable import for the active school/account scope. Manual imports with
 * real course rows need no account or particular importer marker. */
internal fun Timetable.canManagePersonalSchedule(): Boolean = courses.any { !TimetableMerge.isExam(it) }

/** Assigning the existing implicit key is not a user change (for example, opening
 * a picker and confirming the same value). A genuinely new rule still keeps its UUID. */
internal fun EventDraft.sameEditorContent(other: EventDraft): Boolean {
    fun EventDraft.normalized(): EventDraft {
        val counts = mutableMapOf<Int?, Int>()
        return copy(plan = plan.copy(slots = plan.slots.map { slot ->
            val index = counts.getOrDefault(slot.sourceRow, 0)
            counts[slot.sourceRow] = index + 1
            slot.copy(ruleId = slot.token(index))
        }))
    }
    return normalized() == other.normalized()
}
