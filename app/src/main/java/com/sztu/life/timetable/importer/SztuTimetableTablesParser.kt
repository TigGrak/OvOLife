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
import kotlin.math.abs

/**
 * Parses the `#timetable` table of JWXT's `xskb_list.do` page.
 *
 * Course cells contain newline separated blocks; each block has course name / teacher /
 * `[...节] 1-16(周)` / location. Blocks in one cell are separated by dashed lines.
 */
object SztuTimetableTablesParser {

    private val periodPattern = Regex("""\[([0-9,\-，\s]+)\s*节\]""")
    private val rowPeriodPattern = Regex("""第\s*([0-9\s,\-，]+?)\s*节""")

    fun parse(
        rows: List<List<String>>,
        term: String,
        sourceLabel: String = "SZTU 教务系统",
    ): Timetable? {
        val weekdayColumns = linkedMapOf<Int, Int>()
        rows.forEach { row ->
            row.forEachIndexed { column, text ->
                val weekday = when {
                    text.contains("星期一") -> 1
                    text.contains("星期二") -> 2
                    text.contains("星期三") -> 3
                    text.contains("星期四") -> 4
                    text.contains("星期五") -> 5
                    text.contains("星期六") -> 6
                    text.contains("星期日") -> 7
                    else -> null
                }
                if (weekday != null) weekdayColumns[column] = weekday
            }
        }

        val courses = linkedMapOf<String, Course>()
        for (row in rows) {
            if (row.isEmpty()) continue
            val rowPeriods = parseRowPeriods(row.firstOrNull().orEmpty()) ?: continue
            for ((column, weekday) in weekdayColumns) {
                val cell = row.getOrNull(column).orEmpty()
                if (cell.isBlank()) continue
                for (block in splitBlocks(cell)) {
                    parseBlock(block, weekday, rowPeriods, sourceLabel).forEach { course ->
                        courses.putIfAbsent(course.id, course)
                    }
                }
            }
        }

        if (courses.isEmpty()) return null
        return Timetable(
            term = term,
            firstMonday = semesterStart(term),
            courses = courses.values.sortedWith(compareBy({ it.weekday }, { it.startPeriod })),
        )
    }

    private fun splitBlocks(cell: String): List<List<String>> {
        val blocks = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        fun flush() {
            if (current.isNotEmpty()) {
                blocks += current
                current = mutableListOf()
            }
        }
        cell.replace("\r", "").split('\n').forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.matches(Regex("""-{3,}"""))) {
                flush()
            } else {
                current += line
            }
        }
        flush()
        return blocks
    }

    private fun parseBlock(
        lines: List<String>,
        weekday: Int,
        rowPeriods: List<IntRange>,
        sourceLabel: String,
    ): List<Course> {
        val weeksIndex = lines.indexOfFirst {
            WeekSpecParser.containsWeek(it) && periodPattern.containsMatchIn(it)
        }
        if (weeksIndex < 1) return emptyList()
        val weeksLine = lines[weeksIndex]
        val weeks = WeekSpecParser.parseWeeks(weeksLine)
        if (weeks.isEmpty()) return emptyList()
        val periods = periodPattern.find(weeksLine)?.let { match ->
            WeekSpecParser.periodRanges(match.groupValues[1])
        }?.takeIf { it.isNotEmpty() } ?: rowPeriods
        val location = TimetableRoomParser.afterWeeks(lines, weeksIndex)
        val teacher = lines.getOrNull(weeksIndex - 1).orEmpty()
        val name = lines.firstOrNull()?.takeIf { it.isNotBlank() } ?: return emptyList()
        return periods.map { range ->
            val start = range.first.coerceIn(1, 15)
            val end = range.last.coerceIn(start, 15)
            val seed = listOf(name, teacher, weekday, start, end, weeksLine, location).joinToString("|")
            val digest = abs(seed.hashCode()).let { if (it < 0) Int.MAX_VALUE else it }
            Course(
                id = "sztu-$weekday-$start-$end-${digest.toString(16)}",
                name = name,
                teacher = teacher,
                room = location,
                weekday = weekday,
                startPeriod = start,
                endPeriod = end,
                weeks = weeks,
                colorIndex = digest % 8,
                sourceLabel = sourceLabel,
            )
        }
    }

    private fun parseRowPeriods(label: String): List<IntRange>? {
        val match = rowPeriodPattern.find(label) ?: return null
        return WeekSpecParser.periodRanges(match.groupValues[1]).takeIf { it.isNotEmpty() }
    }

    /**
     * Best-effort semester start from a `2026-2027-1` style term string. SZTU starts the autumn
     * semester in the week containing September 1 and the spring semester in the week containing
     * March 1, so the Monday of that week is the closest offline approximation.
     */
    fun semesterStart(term: String): String {
        val match = Regex("""(20\d{2})-(20\d{2})-([12])""").find(term)
        if (match != null) {
            val firstYear = match.groupValues[1].toInt()
            return if (match.groupValues[3] == "1") {
                mondayOfWeekContaining(LocalDate(firstYear, 9, 1)).toString()
            } else {
                mondayOfWeekContaining(LocalDate(firstYear + 1, 3, 1)).toString()
            }
        }
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val monday = if (today.monthNumber >= 8 || today.monthNumber == 1) {
            val year = if (today.monthNumber == 1) today.year - 1 else today.year
            mondayOfWeekContaining(LocalDate(year, 9, 1))
        } else {
            mondayOfWeekContaining(LocalDate(today.year, 3, 1))
        }
        return monday.toString()
    }

    private fun mondayOfWeekContaining(date: LocalDate): LocalDate =
        date.minus(date.dayOfWeek.ordinal, DateTimeUnit.DAY)

    /** JS injected into xskb_list.do; kept for the manual fallback extraction path. */
    val EXTRACT_JS = """
        (function() {
          var table = document.querySelector('table#timetable');
          if (!table) return '';
          var rows = [];
          for (var i = 0; i < table.rows.length; i++) {
            var row = [];
            for (var j = 0; j < table.rows[i].cells.length; j++) {
              row.push(table.rows[i].cells[j].innerText || '');
            }
            rows.push(row);
          }
          var body = document.body ? document.body.innerText : '';
          var now = new Date();
          var y = now.getFullYear();
          var m = now.getMonth() + 1;
          var base = (m === 1) ? y - 1 : y;
          var expected = (m >= 8 || m === 1)
              ? base + '-' + (base + 1) + '-1'
              : (y - 1) + '-' + y + '-2';
          var termMatch = body.match(/20\d{2}-20\d{2}-[12]/);
          var term = body.indexOf(expected) >= 0 ? expected : (termMatch ? termMatch[0] : expected);
          return JSON.stringify({ term: term, rows: rows });
        })();
    """.trimIndent()
}
