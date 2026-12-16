package com.sztu.life.timetable.importer

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * Parses a 教务系统 timetable page containing an HTML week table.
 *
 * The header row is the row with at least three weekday labels. The first column carries period
 * labels; each course cell is split into name / teacher / week+period / room lines. Both the
 * real JWXT layout (room after week line) and the older generic layout (room before week line)
 * are supported.
 */
object TimetableHtmlParser {

    private val weekdayTokens = listOf(
        1 to listOf("周一", "星期一", "一"),
        2 to listOf("周二", "星期二", "二"),
        3 to listOf("周三", "星期三", "三"),
        4 to listOf("周四", "星期四", "四"),
        5 to listOf("周五", "星期五", "五"),
        6 to listOf("周六", "星期六", "六"),
        7 to listOf("周日", "星期日", "日", "天"),
    )

    fun parse(html: String, term: String = "", firstMonday: String = ""): Result<Timetable> {
        val document = Jsoup.parse(html)
        val tables = document.select("table").filter { it.select("tr").size >= 3 }
        if (tables.isEmpty()) {
            return Result.failure(IllegalStateException("页面中没有找到课表表格，请确认已进入课表页"))
        }

        val best = tables.maxByOrNull { table -> table.select("tr").sumOf { it.children().size } }
            ?: return Result.failure(IllegalStateException("页面中没有找到课表表格"))

        val rows = best.select("tr")
        val headerIndex = rows.indexOfFirst { row -> weekdayColumns(row).size >= 3 }
        if (headerIndex < 0) {
            return Result.failure(IllegalStateException("没有识别到星期表头，可能不是课表页面"))
        }

        val columns = weekdayColumns(rows[headerIndex])
        val courses = mutableListOf<Course>()
        rows.drop(headerIndex + 1).forEach { row ->
            val cells = row.children()
            if (cells.size < 2) return@forEach
            val firstCell = cells.firstOrNull() ?: return@forEach
            val periods = WeekSpecParser.periodRanges(rawCellLines(firstCell).joinToString("\n"))
            if (periods.isEmpty()) return@forEach
            columns.forEach { (columnIndex, weekday) ->
                val cell = cells.getOrNull(columnIndex) ?: return@forEach
                cellBlocks(cell).forEach { block ->
                    courses += parseBlock(block, weekday, periods)
                }
            }
        }

        if (courses.isEmpty()) {
            return Result.failure(IllegalStateException("没有解析到课程，可能是页面结构不同"))
        }

        val defaults = semesterDefaults()
        val timetable = Timetable(
            term = term.ifBlank { defaults.first },
            firstMonday = firstMonday.ifBlank { defaults.second },
            courses = courses
                .distinctBy { it.id }
                .sortedWith(compareBy({ it.weekday }, { it.startPeriod }, { it.name })),
        )
        return Result.success(timetable)
    }

    private fun weekdayColumns(row: Element): Map<Int, Int> {
        val result = mutableMapOf<Int, Int>()
        row.children().forEachIndexed { index, cell ->
            val text = cell.text().trim()
            val match = weekdayTokens.firstOrNull { (_, tokens) ->
                tokens.any { token -> text == token || text.endsWith(token) || text.startsWith(token) }
            }
            if (match != null && text.length <= 4) result[index] = match.first
        }
        return result
    }

    private fun parseBlock(lines: List<String>, weekday: Int, rowPeriods: List<IntRange>): List<Course> {
        val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return emptyList()
        val name = cleaned.firstOrNull { it.length >= 2 } ?: return emptyList()
        if (name.contains("无课") || name == "—" || name == "-") return emptyList()

        val weeksIndex = cleaned.indexOfFirst { WeekSpecParser.containsWeek(it) }
        val weeks: List<WeekRange> = if (weeksIndex >= 0) {
            WeekSpecParser.parseWeeks(cleaned[weeksIndex]).ifEmpty { listOf(WeekRange(1, 16)) }
        } else {
            listOf(WeekRange(1, 16))
        }
        val periods = if (weeksIndex >= 0) {
            WeekSpecParser.parseBracketPeriods(cleaned[weeksIndex]).takeIf { it.isNotEmpty() } ?: rowPeriods
        } else {
            rowPeriods
        }
        val teacher = cleaned.getOrNull(1).orEmpty()
        val afterWeeks = if (weeksIndex >= 0) {
            TimetableRoomParser.afterWeeks(cleaned, weeksIndex)
        } else {
            ""
        }
        val room = afterWeeks.ifBlank {
            when {
                weeksIndex > 2 -> TimetableRoomParser.clean(cleaned[2])
                weeksIndex < 0 -> TimetableRoomParser.clean(cleaned.getOrNull(2).orEmpty())
                else -> ""
            }
        }
        return periods.map { range ->
            val start = range.first.coerceIn(1, 15)
            val end = range.last.coerceIn(start, 15)
            val seed = listOf(name, teacher, room, weekday, start, end, weeks.toString()).joinToString("|")
            val digest = seed.hashCode() and 0x7fffffff
            Course(
                id = "web-${digest.toString(16)}-$weekday-$start-$end",
                name = name,
                teacher = teacher,
                room = room,
                weekday = weekday,
                startPeriod = start,
                endPeriod = end,
                weeks = weeks,
                colorIndex = digest % 8,
            )
        }
    }

    private fun cellBlocks(cell: Element): List<List<String>> {
        val blocks = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        fun flush() {
            if (current.isNotEmpty()) {
                blocks += current
                current = mutableListOf()
            }
        }
        rawCellLines(cell).forEach { line ->
            if (line.isEmpty() || line.matches(Regex("""-{3,}"""))) {
                flush()
            } else {
                current += line
            }
        }
        flush()
        return blocks
    }

    private fun rawCellLines(cell: Element): List<String> {
        val copy = cell.clone()
        copy.select("br").forEach { it.replaceWith(TextNode("\n")) }
        copy.select("div, p, li").forEach { it.appendText("\n") }
        return copy.wholeText()
            .replace("\r\n", "\n")
            .split('\n')
            .map { it.trim() }
    }

    /** Rough current-semester default used when an imported table has no term metadata. */
    private fun semesterDefaults(): Pair<String, String> {
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val year = today.year
        return when (today.monthNumber) {
            in 8..12 -> "${year}-${year + 1}-1" to mondayOfWeekContaining(LocalDate(year, 9, 1)).toString()
            in 1..2 -> "${year - 1}-$year-1" to mondayOfWeekContaining(LocalDate(year - 1, 9, 1)).toString()
            else -> "${year - 1}-$year-2" to mondayOfWeekContaining(LocalDate(year, 3, 1)).toString()
        }
    }

    private fun mondayOfWeekContaining(date: LocalDate): LocalDate =
        date.minus(date.dayOfWeek.ordinal, DateTimeUnit.DAY)
}
