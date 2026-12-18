package com.sztu.life.timetable.importer

import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import org.json.JSONArray

/** Maps the exam schedule table to exam courses in the same snapshot as normal classes. */
object SztuExamImporter {

    fun parseRows(rows: List<List<String>>, firstMonday: String): List<Course> {
        if (rows.size < 2) return emptyList()
        val header = rows[0].map { it.trim() }
        val nameIndex = header.indexOfFirst { it.contains("课程名称") || it == "课程" }
        if (nameIndex < 0) return emptyList()
        val timeIndex = header.indexOfFirst { it.contains("考试时间") || it == "时间" }
        val roomIndex = header.indexOfFirst { it.contains("考场") || it.contains("地点") }
        val baseline = runCatching { LocalDate.parse(firstMonday) }.getOrNull()

        return buildList {
            for (row in rows.drop(1)) {
                val name = row.getOrNull(nameIndex)?.trim().orEmpty()
                if (name.isBlank() || name.contains("未查询")) continue
                val timeText = if (timeIndex >= 0) row.getOrNull(timeIndex)?.trim().orEmpty() else ""
                val parsed = parseTime(timeText) ?: continue
                val weekday = parsed.date.dayOfWeek.ordinal + 1
                val week = baseline?.let {
                    val days = parsed.date.toEpochDays() - it.toEpochDays()
                    (days / 7).toInt() + 1
                } ?: 1
                val start = periodFor(parsed.startMinutes) ?: continue
                val end = periodFor(parsed.endMinutes) ?: start
                add(
                    Course(
                        id = "exam-${parsed.date}-${name.hashCode()}-$start",
                        name = "[考试]$name",
                        teacher = "",
                        room = if (roomIndex >= 0) row.getOrNull(roomIndex)?.trim().orEmpty() else "",
                        weekday = weekday,
                        startPeriod = start,
                        endPeriod = end,
                        weeks = listOf(WeekRange(week.coerceAtLeast(1), week.coerceAtLeast(1))),
                        colorIndex = 0,
                        exam = true,
                    ),
                )
            }
        }
    }

    fun parseRows(raw: String, firstMonday: String): List<Course> {
        if (raw.isBlank()) return emptyList()
        val rows = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val table = (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONArray(i) ?: return@mapNotNull null
            (0 until row.length()).map { j -> row.optString(j, "") }
        }
        return parseRows(table, firstMonday)
    }

    private data class ParsedTime(
        val date: LocalDate,
        val startMinutes: Int,
        val endMinutes: Int,
    )

    private fun parseTime(text: String): ParsedTime? {
        val dateMatch = Regex("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})").find(text) ?: return null
        val date = runCatching {
            LocalDate(
                dateMatch.groupValues[1].toInt(),
                dateMatch.groupValues[2].toInt(),
                dateMatch.groupValues[3].toInt(),
            )
        }.getOrNull() ?: return null
        val times = Regex("(\\d{1,2}):(\\d{2})").findAll(text).map {
            it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
        }.toList()
        val start = times.getOrNull(0) ?: return null
        val end = times.getOrNull(1) ?: (start + 90)
        return ParsedTime(date, start, end)
    }

    private fun periodFor(minutes: Int): Int? {
        val periods = WeekMath.periods
        periods.firstOrNull { p ->
            val start = minutesOf(p.start)
            val end = minutesOf(p.end)
            minutes in start..end
        }?.let { return it.index }
        return periods.minByOrNull { p -> kotlin.math.abs(minutesOf(p.start) - minutes) }?.index
    }

    private fun minutesOf(value: String): Int {
        val parts = value.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }
}
