package com.sztu.life.timetable.domain

import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn

data class PeriodTime(
    val index: Int,
    val start: String,
    val end: String,
)

object WeekMath {

    val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    val weekdayShort = listOf("一", "二", "三", "四", "五", "六", "日")

    /**
     * SZTU period order: period 15 is the evening 18:00 class and sits before periods 11-14.
     * The grid renders in this order, so course positions use [rowOf] instead of `period - 1`.
     */
    val periodNumbers = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 11, 12, 13, 14)

    val periods = listOf(
        PeriodTime(1, "08:30", "09:10"),
        PeriodTime(2, "09:15", "09:55"),
        PeriodTime(3, "10:15", "10:55"),
        PeriodTime(4, "11:00", "11:40"),
        PeriodTime(5, "11:45", "12:25"),
        PeriodTime(6, "14:00", "14:40"),
        PeriodTime(7, "14:45", "15:25"),
        PeriodTime(8, "15:45", "16:25"),
        PeriodTime(9, "16:30", "17:10"),
        PeriodTime(10, "17:15", "17:55"),
        PeriodTime(15, "18:00", "18:40"),
        PeriodTime(11, "19:00", "19:40"),
        PeriodTime(12, "19:40", "20:20"),
        PeriodTime(13, "20:30", "21:10"),
        PeriodTime(14, "21:10", "21:50"),
    )

    fun period(index: Int): PeriodTime? = periods.firstOrNull { it.index == index }

    /** Grid row of a period number (0-based). */
    fun rowOf(index: Int): Int = periodNumbers.indexOf(index).coerceAtLeast(0)

    fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

    fun localDateTime(): kotlinx.datetime.LocalDateTime =
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

    fun now(): LocalTime = localDateTime().time

    /** Vertical position (in period rows, fractional) of [time] inside the teaching day. */
    fun rowPositionFor(time: LocalTime): Float? {
        val minutes = time.hour * 60 + time.minute
        fun parse(value: String): Int {
            val parts = value.split(":")
            return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        }

        periods.forEachIndexed { row, period ->
            val start = parse(period.start)
            val end = parse(period.end)
            if (minutes in start..end) {
                val fraction = (minutes - start).toFloat() / (end - start).coerceAtLeast(1)
                return row + fraction
            }
            val nextStart = periods.getOrNull(row + 1)?.let { parse(it.start) } ?: return@forEachIndexed
            if (minutes in (end + 1) until nextStart) return (row + 1).toFloat()
        }
        if (minutes < parse(periods.first().start)) return 0f
        return null
    }

    fun parseDate(value: String): LocalDate? =
        runCatching { LocalDate.parse(value) }.getOrNull()

    /** Monday of the week containing [date]. */
    fun weekStart(date: LocalDate): LocalDate =
        date.minus(date.dayOfWeek.ordinal, DateTimeUnit.DAY)

    /**
     * Teaching week number for [date], 1-based. [firstMonday] is the Monday of week 1.
     * Returns 0 before the semester starts and -1 when no first Monday is set.
     */
    fun weekNumber(firstMonday: LocalDate?, date: LocalDate): Int {
        if (firstMonday == null) return -1
        val days = date.toEpochDays() - weekStart(firstMonday).toEpochDays()
        if (days < 0) return 0
        return days / 7 + 1
    }

    /** A manual start date belongs to the same Monday-based week as the course columns. */
    fun datesOfWeek(firstMonday: LocalDate?, week: Int): List<LocalDate> {
        val base = weekStart(firstMonday ?: today())
        val monday = base.plus((week - 1) * 7, DateTimeUnit.DAY)
        return (0..6).map { monday.plus(it, DateTimeUnit.DAY) }
    }

    /** The nearest week the pager can actually show for this date. */
    fun pageWeek(firstMonday: LocalDate?, date: LocalDate, maxWeek: Int): Int =
        weekNumber(firstMonday, date).coerceIn(1, maxWeek.coerceAtLeast(1))

    fun monthDay(date: LocalDate): String = "${date.monthNumber}月${date.dayOfMonth}日"

    fun shortDate(date: LocalDate): String = "${date.monthNumber}.${date.dayOfMonth}"

    fun rangeLabel(dates: List<LocalDate>): String {
        val first = dates.firstOrNull() ?: return ""
        val last = dates.lastOrNull() ?: return ""
        return "${shortDate(first)} - ${shortDate(last)}"
    }
}


