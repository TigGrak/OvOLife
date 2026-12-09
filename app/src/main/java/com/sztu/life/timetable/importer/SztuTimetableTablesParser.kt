package com.sztu.life.timetable.importer

import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.abs

/**
 * Parses the `#timetable` table of JWXT's `xskb_list.do` page.
 *
 * The WebView returns raw cell texts. Course cells contain newline separated blocks; each block
 * has course name / teacher / `[...节] 1-16(周)` / location. Blocks in one cell are separated by
 * dashed lines. This mirrors the layout used by the school's 教务系统.
 */
object SztuTimetableTablesParser {

    private val weekPattern = Regex("""([0-9][0-9,\-]*)\(周\)""")
    private val periodPattern = Regex("""\[([0-9,\-]+)\s*节\]""")
    private val rowPeriodPattern = Regex("""第\s*([0-9\s,\-]+?)\s*节""")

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
                    val course = parseBlock(block, weekday, rowPeriods, sourceLabel) ?: continue
                    courses.putIfAbsent(course.id, course)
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
        rowPeriods: IntRange,
        sourceLabel: String,
    ): Course? {
        val weeksIndex = lines.indexOfFirst {
            weekPattern.containsMatchIn(it) && periodPattern.containsMatchIn(it)
        }
        if (weeksIndex < 1) return null
        val weeksLine = lines[weeksIndex]
        val weeks = parseWeeks(weeksLine)
        if (weeks.isEmpty()) return null
        val periods = parsePeriods(weeksLine) ?: rowPeriods
        val start = periods.first.coerceIn(1, 15)
        val end = periods.last.coerceIn(start, 15)
        val location = lines.getOrNull(weeksIndex + 1).orEmpty()
        val teacher = lines.getOrNull(weeksIndex - 1).orEmpty()
        val name = lines.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val seed = listOf(name, teacher, weekday, start, end, weeksLine, location).joinToString("|")
        val digest = abs(seed.hashCode())
        return Course(
            id = "sztu-$weekday-$start-$end-${digest.toString(16)}",
            name = name,
            teacher = teacher,
            room = location,
            weekday = weekday,
            startPeriod = start,
            endPeriod = end,
            weeks = weeks,
            colorIndex = digest % 8,
            note = sourceLabel,
        )
    }

    private fun parseWeeks(weeksLine: String): List<WeekRange> {
        val match = weekPattern.find(weeksLine) ?: return emptyList()
        return match.groupValues[1].split(',').mapNotNull { part ->
            val range = part.trim().split('-').mapNotNull { it.toIntOrNull() }
            when {
                range.size == 1 -> WeekRange(range[0], range[0])
                range.size >= 2 && range[1] >= range[0] -> WeekRange(range[0], range[1])
                else -> null
            }
        }
    }

    private fun parsePeriods(weeksLine: String): IntRange? {
        val match = periodPattern.find(weeksLine) ?: return null
        val numbers = match.groupValues[1].split(',').flatMap { part ->
            part.split('-').mapNotNull { it.toIntOrNull() }
        }
        if (numbers.isEmpty()) return null
        return numbers.min()..numbers.max()
    }

    private fun parseRowPeriods(label: String): IntRange? {
        val match = rowPeriodPattern.find(label) ?: return null
        val numbers = Regex("""(\d+)""").findAll(match.groupValues[1])
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .toList()
        if (numbers.isEmpty()) return null
        return numbers.min()..numbers.max()
    }

    /** Best-effort semester start from a `2026-2027-1` style term string. */
    fun semesterStart(term: String): String {
        val match = Regex("""(20\d{2})-(20\d{2})-([12])""").find(term) ?: return DEFAULT_START
        val firstYear = match.groupValues[1].toInt()
        val secondPart = match.groupValues[3] == "1"
        val year = if (secondPart) firstYear else firstYear + 1
        val month = if (secondPart) 9 else 3
        return firstMondayOf(year, month)
    }

    private fun firstMondayOf(year: Int, month: Int): String {
        var date = LocalDate(year, month, 1)
        while (date.dayOfWeek.ordinal != 0) {
            date = date.plus(kotlinx.datetime.DatePeriod(days = 1))
        }
        return date.toString()
    }

    private const val DEFAULT_START = "2026-08-31"

    /** JS injected into xskb_list.do; returns `{term, rows}` JSON. */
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


