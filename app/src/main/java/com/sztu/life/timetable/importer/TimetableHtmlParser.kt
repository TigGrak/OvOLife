package com.sztu.life.timetable.importer

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parses a 教务系统 timetable page that renders the week as an HTML table.
 *
 * The parser is deliberately structural instead of site-specific:
 * - the header row is the row that contains at least three weekday labels (一/二/…/日, 周一…);
 * - the first column of each following row carries the period numbers (1, 1-2, 1-2节 …);
 * - each cell's text lines are course name / teacher / room (missing parts are tolerated);
 * - weeks come from patterns such as 1-16周, 1-16周(单), 3周.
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

    private val weekRangeRegex = Regex("""(\d{1,2})\s*[-~至]\s*(\d{1,2})\s*周""")
    private val singleWeekRegex = Regex("""(?<![\d-])(\d{1,2})\s*周""")
    private val periodRegex = Regex("""(\d{1,2})\s*(?:[-~至]\s*(\d{1,2}))?""")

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
            val periods = parsePeriods(cells.firstOrNull()?.text().orEmpty())
            if (periods == null) return@forEach
            columns.forEach { (columnIndex, weekday) ->
                val cell = cells.getOrNull(columnIndex)
                if (cell != null) {
                    parseCell(cell, weekday, periods.first, periods.second)?.let(courses::addAll)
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
                .distinctBy { "${it.name}-${it.weekday}-${it.startPeriod}-${it.endPeriod}" }
                .sortedWith(compareBy({ it.weekday }, { it.startPeriod })),
        )
        return Result.success(timetable)
    }

    private fun weekdayColumns(row: Element): Map<Int, Int> {
        val result = mutableMapOf<Int, Int>()
        row.children().forEachIndexed { index, cell ->
            val text = cell.text().trim()
            val match = weekdayTokens.firstOrNull { (_, tokens) -> tokens.any { text == it || text.endsWith(it) } }
            if (match != null && text.length <= 4) result[index] = match.first
        }
        return result
    }

    private fun parsePeriods(text: String): Pair<Int, Int>? {
        val normalized = text.replace("\n", " ").trim()
        val match = periodRegex.find(normalized) ?: return null
        val start = match.groupValues[1].toIntOrNull() ?: return null
        if (start !in 1..15) return null
        val end = match.groupValues[2].toIntOrNull() ?: start
        return start to end.coerceIn(start, 15)
    }

    private fun parseCell(cell: Element, weekday: Int, start: Int, end: Int): List<Course>? {
        val lines = cellTextLines(cell)
        if (lines.isEmpty()) return null
        val name = lines.firstOrNull { it.length >= 2 } ?: return null
        if (name.contains("无课") || name == "—" || name == "-") return null

        val teacher = lines.getOrNull(1).orEmpty()
        val room = lines.getOrNull(2).orEmpty()
        val weeks = parseWeeks(cell.text())
        return listOf(
            Course(
                id = "web-${name.hashCode()}-$weekday-$start-$end",
                name = name,
                teacher = teacher,
                room = room,
                weekday = weekday,
                startPeriod = start,
                endPeriod = end,
                weeks = weeks,
                colorIndex = kotlin.math.abs(name.hashCode()) % 8,
            ),
        )
    }

    private fun cellTextLines(cell: Element): List<String> {
        val raw = cell.html()
        return raw.split(Regex("(?i)<br\\s*/?>"))
            .map { Jsoup.parse(it).text().trim() }
            .filter { it.isNotEmpty() }
    }

    private fun parseWeeks(text: String): List<WeekRange> {
        val oddEven = when {
            text.contains("单") -> "odd"
            text.contains("双") -> "even"
            else -> null
        }
        val ranges = mutableListOf<WeekRange>()
        weekRangeRegex.findAll(text).forEach { match ->
            val start = match.groupValues[1].toIntOrNull() ?: return@forEach
            val end = match.groupValues[2].toIntOrNull() ?: return@forEach
            ranges += expandRange(start, end, oddEven)
        }
        if (ranges.isEmpty()) {
            singleWeekRegex.findAll(text).forEach { match ->
                val week = match.groupValues[1].toIntOrNull() ?: return@forEach
                if (week in 1..30) ranges += WeekRange(week, week)
            }
        }
        return if (ranges.isEmpty()) listOf(WeekRange(1, 16)) else ranges
    }

    private fun expandRange(start: Int, end: Int, oddEven: String?): List<WeekRange> {
        if (oddEven == null) return listOf(WeekRange(start.coerceAtLeast(1), end.coerceAtLeast(start)))
        return (start..end)
            .filter { week -> if (oddEven == "odd") week % 2 == 1 else week % 2 == 0 }
            .map { WeekRange(it, it) }
    }

    /** Rough current-semester default so an imported table without metadata still opens. */
    private fun semesterDefaults(): Pair<String, String> {
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val year = today.year
        return when (today.monthNumber) {
            in 8..12 -> "${year} 秋季学期" to firstMondayOf(year, 9)
            in 1..2 -> "${year - 1} 秋季学期" to firstMondayOf(year, 2)
            else -> "${year} 春季学期" to firstMondayOf(year, 3)
        }
    }

    private fun firstMondayOf(year: Int, month: Int): String {
        var date = LocalDate(year, month, 1)
        while (date.dayOfWeek.ordinal != 0) {
            date = date.plus(DatePeriod(days = 1))
        }
        return date.toString()
    }
}

