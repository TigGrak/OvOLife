package com.sztu.life.timetable.domain

import com.sztu.life.timetable.data.TimetableMerge
import com.sztu.life.timetable.model.Course
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import com.sztu.life.timetable.model.Timetable
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Both recurrence kinds are anchored to their first date/teaching week and stop after
 * count occurrences. The editor chooses a last week within the timetable window.
 */
@Serializable
data class RepeatRule(val intervalWeeks: Int = 0, val count: Int = 1) {
    val isRepeating: Boolean get() = intervalWeeks in 1..2 && count > 1
    fun includes(offset: Int): Boolean =
        if (!isRepeating) offset == 0
        else offset >= 0 && offset % intervalWeeks == 0 && offset / intervalWeeks < count
    fun lastWeek(startWeek: Int): Int = if (isRepeating) startWeek + (count - 1) * intervalWeeks else startWeek

    companion object {
        fun bounded(startWeek: Int, endWeek: Int, intervalWeeks: Int, maxWeek: Int): RepeatRule? {
            if (startWeek !in 1..maxWeek) return null
            if (intervalWeeks == 0) return RepeatRule()
            if (intervalWeeks !in 1..2 || endWeek !in (startWeek + intervalWeeks)..maxWeek) return null
            return RepeatRule(intervalWeeks, (endWeek - startWeek) / intervalWeeks + 1)
        }
    }
}

const val MINUTES_PER_DAY = 1440
private const val MIN_TARGET_MINUTES = 54

@Serializable
data class ScheduleTime(val start: Int, val end: Int) {
    val isValid: Boolean get() = start in 0 until MINUTES_PER_DAY && end in (start + 1)..MINUTES_PER_DAY
    fun overlaps(other: ScheduleTime): Boolean = start < other.end && other.start < end
    fun label(): String = "${formatMinute(start)}–${formatMinute(end)}"
}

fun formatMinute(minute: Int): String =
    "${(minute / 60).toString().padStart(2, '0')}:${(minute % 60).toString().padStart(2, '0')}"

fun parseScheduleMinute(text: String): Int? {
    val parts = text.trim().replace('：', ':').split(':')
    if (parts.size != 2 || parts[0].length !in 1..2 || parts[1].length != 2 ||
        parts.any { part -> part.any { it !in '0'..'9' } }
    ) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour == 24 && minute == 0) return MINUTES_PER_DAY
    return if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
}

@Serializable
data class WeeklySlot(
    val weekday: Int, val time: ScheduleTime,
    // Only the merged editor carries these. Strip them when splitting back into source plans.
    val sourceRow: Int? = null, val sourceWeeks: Set<Int>? = null,
    val ruleId: String = "", val room: String? = null,
    val firstPeriod: Int? = null, val lastPeriod: Int? = null,
) {
    fun token(index: Int) = ruleId.ifEmpty { if (index == 0) "default" else "legacy-$index" }
}

@Serializable
data class SchedulePlan(val weeks: Set<Int>, val slots: List<WeeklySlot>) {
    fun validFor(window: ScheduleWindow): Boolean =
        weeks.isNotEmpty() && weeks.all { it in 1..window.maxWeek } && slots.isNotEmpty() &&
            slots.all { slot -> slot.weekday in 1..7 && slot.time.isValid &&
                (slot.sourceWeeks == null || slot.sourceWeeks.isNotEmpty() && weeks.containsAll(slot.sourceWeeks)) } &&
            weeks.all { slotsIn(it).isNotEmpty() }

    val overlaps: Boolean get() = slots.indices.any { i ->
        (0 until i).any { j ->
            val a = slots[i]
            val b = slots[j]
            a.weekday == b.weekday && a.time.overlaps(b.time) &&
                weeks.any { it in (a.sourceWeeks ?: weeks) && it in (b.sourceWeeks ?: weeks) }
        }
    }

    fun slotsIn(week: Int) = slots.filter { it.sourceWeeks?.contains(week) != false }

    fun firstDate(window: ScheduleWindow): LocalDate {
        val first = weeks.min()
        return WeekMath.datesOfWeek(window.firstMonday, first)[slotsIn(first).minOf { it.weekday } - 1]
    }
}

@Serializable
data class EventDraft(
    val eventId: String, val name: String, val room: String, val note: String, val plan: SchedulePlan,
)

@Serializable
data class PersonalEvent(
    val id: String,
    val name: String,
    val date: String,
    val time: ScheduleTime,
    val note: String = "",
    val room: String = "",
    val repeat: RepeatRule = RepeatRule(),
    // ISO weekdays. An empty set preserves the start day of legacy events.
    val weekdays: Set<Int> = emptySet(),
    val plan: SchedulePlan? = null,
) {
    fun editorPlan(window: ScheduleWindow): SchedulePlan {
        plan?.let { return it }
        val first = WeekMath.parseDate(date) ?: window.firstMonday
        val start = window.weekOf(first)
        val weeks = (1..window.maxWeek).filterTo(mutableSetOf()) { repeat.includes(it - start) }
        val days = weekdays.ifEmpty { setOf(first.dayOfWeek.ordinal + 1) }
        return SchedulePlan(weeks, days.sorted().map { WeeklySlot(it, time) })
    }
}

/**
 * An occurrence belongs to a source term and teaching week. Source IDs include week ranges;
 * this key intentionally omits them so changes to other weeks do not erase local edits.
 * Ambiguous matches or changes to the actual source slot are never reapplied by guessing.
 */
@Serializable
data class CourseOccurrenceKey(
    val term: String,
    val week: Int,
    val name: String,
    val teacher: String,
    val room: String,
    val weekday: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val accountScope: String = "",
    val sourceLabel: String = "",
)

@Serializable
data class CourseOverride(
    val key: CourseOccurrenceKey,
    val time: ScheduleTime? = null,
    val note: String? = null,
    val room: String? = null,
    val repeat: RepeatRule = RepeatRule(),
    val id: String = "",
)

// Bind to an original occurrence even when the edited weeks no longer include it.
@Serializable
data class CoursePlan(
    val key: CourseOccurrenceKey, val plan: SchedulePlan, val room: String? = null, val note: String = "",
    // A note or room alone must not freeze future official changes to teaching weeks.
    val followsSource: Boolean = false,
)

@Serializable
data class PersonalSchedule(
    val version: Int = 1,
    val standaloneFirstMonday: String = "",
    val events: List<PersonalEvent> = emptyList(),
    val overrides: List<CourseOverride> = emptyList(),
    val eventColors: Map<String, Int> = emptyMap(),
    val coursePlans: List<CoursePlan> = emptyList(),
    val draft: EventDraft? = null,
    val occurrenceEdits: List<OccurrenceEdit> = emptyList(),
)

data class ScheduleWindow(val firstMonday: LocalDate, val maxWeek: Int) {
    fun weekOf(date: LocalDate): Int = WeekMath.weekNumber(firstMonday, date)
    fun includes(date: LocalDate): Boolean = weekOf(date) in 1..maxWeek
    val lastDate: LocalDate get() = firstMonday.plus(maxWeek * 7 - 1, DateTimeUnit.DAY)

    companion object {
        fun of(timetable: Timetable, semesterStart: String, local: PersonalSchedule, today: LocalDate): ScheduleWindow {
            val anchor = WeekMath.parseDate(semesterStart)
                ?: WeekMath.parseDate(timetable.firstMonday)
                ?: WeekMath.parseDate(local.standaloneFirstMonday)
                ?: today
            val maxWeek = timetable.courses.asSequence().flatMap { it.weeks.asSequence() }
                .maxOfOrNull { it.end }?.coerceAtLeast(1) ?: 16
            return ScheduleWindow(WeekMath.weekStart(anchor), maxWeek)
        }

        fun hasOfficialAnchor(timetable: Timetable, semesterStart: String): Boolean =
            WeekMath.parseDate(semesterStart) != null || WeekMath.parseDate(timetable.firstMonday) != null
    }
}

data class ScheduleItem(
    val name: String,
    val date: LocalDate,
    val time: ScheduleTime,
    val note: String = "",
    val eventId: String? = null,
    val course: Course? = null,
    val courseKey: CourseOccurrenceKey? = null,
    val isEdited: Boolean = false,
    val room: String = course?.room.orEmpty(),
    val singleOverride: CourseOverride? = null,
    val seriesOverride: CourseOverride? = null,
    val coursePlan: CoursePlan? = null,
    val occurrence: OccurrenceRef? = null,
)

object ScheduleResolver {
    fun key(timetable: Timetable, window: ScheduleWindow, week: Int, course: Course): CourseOccurrenceKey =
        CourseOccurrenceKey(
            timetable.term.ifBlank { window.firstMonday.toString() }, week,
            course.name, course.teacher, course.room, course.weekday, course.startPeriod, course.endPeriod,
            timetable.accountScope, course.sourceLabel,
        )

    fun boundCourse(timetable: Timetable, window: ScheduleWindow, key: CourseOccurrenceKey, week: Int): Course? {
        val term = timetable.term.ifBlank { window.firstMonday.toString() }
        if (week !in 1..window.maxWeek || key.term != term || (key.accountScope != timetable.accountScope &&
                !(key.accountScope.isEmpty() && timetable.allowLegacyOverrides))) return null
        val candidates = timetable.courses.filter { course ->
            !TimetableMerge.isExam(course) && course.activeIn(week) &&
                course.name.trim() == key.name.trim() && course.teacher.trim() == key.teacher.trim() &&
                course.weekday == key.weekday && course.startPeriod == key.startPeriod && course.endPeriod == key.endPeriod &&
                (key.sourceLabel.isBlank() || course.sourceLabel == key.sourceLabel)
        }
        val exact = candidates.filter { it.room == key.room }
        return if (exact.isNotEmpty()) exact.singleOrNull() else candidates.singleOrNull()
    }

    fun originalPlan(course: Course, window: ScheduleWindow) = SchedulePlan(
        (1..window.maxWeek).filterTo(mutableSetOf(), course::activeIn),
        listOf(WeeklySlot(course.weekday, originalTime(course),
            firstPeriod = course.startPeriod, lastPeriod = course.endPeriod)),
    )

    fun originalTime(course: Course): ScheduleTime {
        val start = WeekMath.period(course.startPeriod)?.start?.let(::parseScheduleMinute) ?: 0
        val end = WeekMath.period(course.endPeriod)?.end?.let(::parseScheduleMinute)
        return ScheduleTime(start, end?.takeIf { it > start } ?: (start + 45).coerceAtMost(MINUTES_PER_DAY))
    }

    fun week(timetable: Timetable, local: PersonalSchedule, window: ScheduleWindow, week: Int): List<ScheduleItem> {
        if (local.occurrenceEdits.isEmpty()) return sourceWeek(timetable, local, window, week)
        return schedule(timetable, local, window)[week].orEmpty()
    }

    internal fun schedule(timetable: Timetable, local: PersonalSchedule, window: ScheduleWindow): Map<Int, List<ScheduleItem>> {
        val weeks = (1..window.maxWeek).associateWith { sourceWeek(timetable, local, window, it) }
        if (local.occurrenceEdits.isEmpty()) return weeks
        val effective = OccurrenceLedger(timetable, window, weeks.values.flatten(), local.occurrenceEdits)
            .visible.groupBy { window.weekOf(it.date) }
        return weeks.mapValues { (week, _) ->
            effective[week].orEmpty().sortedWith(compareBy({ it.date }, { it.time.start }, { it.time.end }, { it.name }))
        }
    }

    internal fun sourceWeek(timetable: Timetable, local: PersonalSchedule, window: ScheduleWindow, week: Int): List<ScheduleItem> {
        if (week !in 1..window.maxWeek) return emptyList()
        val dates = WeekMath.datesOfWeek(window.firstMonday, week)
        val applicable = local.overrides.mapNotNull { change ->
            if (!change.repeat.includes(week - change.key.week)) null
            else boundCourse(timetable, window, change.key, week)?.let { it to change }
        }.groupBy({ it.first }, { it.second })
        val plans = local.coursePlans.mapNotNull { change ->
            boundCourse(timetable, window, change.key, change.key.week)?.let { it to change }
        }.toMap()
        val moved = plans.flatMap { (course, change) ->
            val plan = if (change.followsSource) originalPlan(course, window) else change.plan
            if (week !in plan.weeks) return@flatMap emptyList()
            plan.slots.mapIndexedNotNull { index, slot ->
                if (slot.weekday !in 1..7 || !slot.time.isValid || slot.sourceWeeks?.contains(week) == false) return@mapIndexedNotNull null
                val date = dates[slot.weekday - 1]
                ScheduleItem(
                    course.name, date, slot.time, change.note, course = course,
                    courseKey = change.key, isEdited = true, room = slot.room ?: change.room ?: course.room,
                    coursePlan = if (change.followsSource) change.copy(plan = plan) else change,
                    occurrence = OccurrenceRef.school(course, change.key, slot.token(index), date, slot.time),
                )
            }
        }
        val imported = timetable.courses.filter {
            it.weekday in 1..7 && it.activeIn(week) && it !in plans
        }.map { course ->
            val courseKey = key(timetable, window, week, course)
            val changes = applicable[course].orEmpty()
            val single = changes.lastOrNull { !it.repeat.isRepeating }
            val series = changes.lastOrNull { it.repeat.isRepeating }
            val date = dates[course.weekday - 1]
            val validKey = courseKey.takeIf { boundCourse(timetable, window, it, week) == course }
            ScheduleItem(
                name = course.name,
                date = date,
                time = single?.time?.takeIf { it.isValid } ?: series?.time?.takeIf { it.isValid } ?: originalTime(course),
                note = single?.note ?: series?.note.orEmpty(),
                course = course,
                courseKey = validKey,
                occurrence = validKey?.let { OccurrenceRef.school(course, it, "default", date, originalTime(course)) },
                room = single?.room ?: series?.room ?: course.room,
                isEdited = single != null || series != null,
                singleOverride = single,
                seriesOverride = series,
            )
        }
        val personal = local.events.flatMap { event ->
            val plan = event.plan
            if (plan != null) {
                if (week !in plan.weeks) return@flatMap emptyList()
                return@flatMap plan.slots.mapIndexedNotNull { index, slot ->
                    if (slot.weekday !in 1..7 || !slot.time.isValid || slot.sourceWeeks?.contains(week) == false) return@mapIndexedNotNull null
                    val date = dates[slot.weekday - 1]
                    ScheduleItem(event.name, date, slot.time, event.note, eventId = event.id, room = slot.room ?: event.room,
                        occurrence = OccurrenceRef.personal(event.id, slot.token(index), date, slot.time))
                }
            }
            val first = WeekMath.parseDate(event.date) ?: return@flatMap emptyList()
            val offset = (dates.first().toEpochDays() - WeekMath.weekStart(first).toEpochDays()) / 7
            if (!event.time.isValid || !event.repeat.includes(offset)) {
                return@flatMap emptyList()
            }
            dates.filter { day ->
                if (event.repeat.intervalWeeks == 0 || event.weekdays.isEmpty()) day.dayOfWeek == first.dayOfWeek
                else day >= first && day.dayOfWeek.ordinal + 1 in event.weekdays
            }.map { day ->
                ScheduleItem(event.name, day, event.time, event.note, eventId = event.id, room = event.room,
                    occurrence = OccurrenceRef.personal(event.id, event.editorPlan(window).slots
                        .indexOfFirst { slot -> slot.weekday == day.dayOfWeek.ordinal + 1 }.coerceAtLeast(0)
                        .let { if (it == 0) "default" else "legacy-$it" }, day, event.time))
            }
        }
        return (imported + moved + personal).sortedWith(compareBy({ it.date }, { it.time.start }, { it.time.end }, { it.name }))
    }

    fun conflicts(items: List<ScheduleItem>, date: LocalDate, time: ScheduleTime, item: ScheduleItem?): List<ScheduleItem> =
        items.filter { candidate ->
            candidate.date == date && candidate.time.overlaps(time) &&
                !(item?.eventId != null && candidate.eventId == item.eventId) &&
                !(item?.courseKey != null && candidate.courseKey == item.courseKey)
        }

    data class Card(val item: ScheduleItem, val start: Int, val end: Int)

    /** The painted card, hour marks and now marker all share the minute axis. */
    fun layoutDay(items: List<ScheduleItem>): List<Card> =
        items.filter { it.time.isValid }.sortedBy { it.time.start }.map { item ->
            Card(item, item.time.start, item.time.end)
        }

    fun cardsAt(cards: List<Card>, minute: Float): List<ScheduleItem> =
        cards.filter { minute >= it.start && minute < it.end }.map { it.item }

    /** Expand touch only. Real time intervals take priority over a neighboring hit target. */
    fun cardsForTap(cards: List<Card>, minute: Float): List<ScheduleItem> {
        if (minute < 0f || minute >= MINUTES_PER_DAY) return emptyList()
        val exact = cardsAt(cards, minute)
        if (exact.isNotEmpty()) return exact
        return cards.asSequence().filter { card ->
            if (card.end - card.start >= MIN_TARGET_MINUTES) false else {
                val first = ((card.start + card.end - MIN_TARGET_MINUTES) / 2f)
                    .coerceIn(0f, (MINUTES_PER_DAY - MIN_TARGET_MINUTES).toFloat())
                minute >= first && minute < first + MIN_TARGET_MINUTES
            }
        }.minByOrNull { maxOf(it.start - minute, minute - it.end) }
            ?.let { listOf(it.item) }.orEmpty()
    }

}

object ScheduleColors {
    fun key(name: String): String = name.trim().lowercase(Locale.ROOT)

    /**
     * Reserve saved event colors before mapping the current source course names. Probe a
     * larger color space than the old fixed palette; exact ARGB values never repeat.
     */
    fun assign(names: Iterable<String>, reserved: Map<String, Int> = emptyMap()): Map<String, Int> {
        val result = linkedMapOf<String, Int>()
        val used = hashSetOf<Int>()
        reserved.toSortedMap().forEach { (name, color) -> if (used.add(color)) result[name] = color }
        names.map(::key).toSortedSet().forEach { name ->
            if (name in result) return@forEach
            val hash = name.fold(0x811C9DC5.toInt()) { value, char -> (value xor char.code) * 0x01000193 }
            val base = (hash.toLong() and 0xffffffffL)
            fun candidate(offset: Int): Int {
                val hue = ((base % 360_000) / 1000.0 + offset * 137.508) % 360.0
                val saturation = 0.63 + ((base / 360_000 + offset) % 4) * 0.065
                val lightness = 0.43 + ((base / 1_440_000 + offset / 4) % 4) * 0.05
                val c = (1 - abs(2 * lightness - 1)) * saturation
                val x = c * (1 - abs(hue / 60 % 2 - 1))
                val m = lightness - c / 2
                val (r, g, b) = when (hue.toInt() / 60) {
                    0 -> Triple(c, x, 0.0)
                    1 -> Triple(x, c, 0.0)
                    2 -> Triple(0.0, c, x)
                    3 -> Triple(0.0, x, c)
                    4 -> Triple(x, 0.0, c)
                    else -> Triple(c, 0.0, x)
                }
                fun channel(v: Double) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
                return 0xFF000000.toInt() or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
            }
            // Prefer separation in displayed RGB, not just a different integer. The
            // first 24 candidates start from a deterministic hue and sample widely.
            fun distance(a: Int, b: Int): Int {
                fun delta(shift: Int) = ((a ushr shift) and 255) - ((b ushr shift) and 255)
                val r = delta(16)
                val g = delta(8)
                val blue = delta(0)
                return 2 * r * r + 4 * g * g + blue * blue
            }
            var color = candidate(0)
            if (used.isNotEmpty()) {
                val best = (0 until 24).asSequence().map(::candidate).filterNot(used::contains)
                    .maxByOrNull { choice -> used.minOf { distance(choice, it) } }
                var probe = 24
                color = best ?: candidate(probe)
                while (color in used) color = candidate(++probe)
            }
            used += color
            result[name] = color
        }
        return result
    }

    fun forSchedule(timetable: Timetable, local: PersonalSchedule): Map<String, Int> =
        assign(timetable.courses.map { it.name } + local.events.map { it.name }, local.eventColors)
}
