package com.sztu.life.timetable.importer

import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import org.json.JSONArray

/** Maps the exam schedule table to exam courses in the same snapshot as normal classes. */
object SztuExamImporter {

    fun parseRows(rows: List<List<String>>, firstMonday: String): List<Course> =
        parse(rows, firstMonday, requireComplete = false).orEmpty()

    /** Null means the response could not establish a complete exam list. */
    internal fun parseConfirmedRows(rows: List<List<String>>, firstMonday: String): List<Course>? =
        parse(rows, firstMonday, requireComplete = true)

    private fun parse(rows: List<List<String>>, firstMonday: String, requireComplete: Boolean): List<Course>? {
        if (rows.isEmpty()) return null
        val header = rows[0].map { it.trim() }
        val nameIndex = header.indexOfFirst { it.contains("课程名称") || it == "课程" }
        val timeIndex = header.indexOfFirst { it.contains("考试时间") || it == "时间" }
        val roomIndex = header.indexOfFirst { it.contains("考场") || it.contains("地点") }
        if (nameIndex < 0 || timeIndex < 0) return null
        val baseline = runCatching { LocalDate.parse(firstMonday) }.getOrNull()

        return buildList {
            for (row in rows.drop(1)) {
                val name = row.getOrNull(nameIndex)?.trim().orEmpty()
                val nonBlank = row.map(String::trim).filter(String::isNotEmpty)
                if (nonBlank.isEmpty() || nonBlank.singleOrNull() in emptyMessages) continue
                val parsed = parseTime(row.getOrNull(timeIndex).orEmpty(), requireComplete)
                if (name.isBlank() || parsed == null) {
                    if (requireComplete) return null
                    continue
                }
                val weekday = parsed.date.dayOfWeek.ordinal + 1
                val week = baseline?.let {
                    val days = parsed.date.toEpochDays() - it.toEpochDays()
                    (days / 7).toInt() + 1
                } ?: 1
                val start = periodFor(parsed.startMinutes) ?: continue
                val end = periodFor(parsed.endMinutes) ?: start
                add(
                    Course(
                        id = "exam-${parsed.date}-${name.hashCode()}-${parsed.startMinutes}",
                        name = "[考试]$name",
                        teacher = "",
                        room = if (roomIndex >= 0) row.getOrNull(roomIndex)?.trim().orEmpty() else "",
                        weekday = weekday,
                        startPeriod = start,
                        endPeriod = end,
                        weeks = listOf(WeekRange(week.coerceAtLeast(1), week.coerceAtLeast(1))),
                        colorIndex = 0,
                        exam = true,
                        examStartMinute = parsed.startMinutes,
                        examEndMinute = parsed.endMinutes,
                        examDate = parsed.date.toString(),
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

    private val emptyMessages = setOf("未查询到相关数据", "未查询到数据", "暂无数据", "暂无考试安排", "没有查询到数据")

    private fun parseTime(text: String, requireEnd: Boolean): ParsedTime? {
        val dateMatch = Regex("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})").find(text) ?: return null
        val date = runCatching {
            LocalDate(
                dateMatch.groupValues[1].toInt(),
                dateMatch.groupValues[2].toInt(),
                dateMatch.groupValues[3].toInt(),
            )
        }.getOrNull() ?: return null
        val times = Regex("(\\d{1,2}):(\\d{2})").findAll(text).toList().map {
            val hour = it.groupValues[1].toInt()
            val minute = it.groupValues[2].toInt()
            if (minute >= 60 || hour > 24 || (hour == 24 && minute != 0)) return null
            hour * 60 + minute
        }
        val start = times.getOrNull(0) ?: return null
        val end = times.getOrNull(1) ?: if (requireEnd) return null else (start + 90).coerceAtMost(1440)
        if (start !in 0 until end || end > 1440) return null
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
