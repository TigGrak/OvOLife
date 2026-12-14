package com.sztu.life.timetable.importer

import com.sztu.life.timetable.model.WeekRange

/**
 * Parses teaching-week and period expressions without being fooled by ordinary Chinese text
 * (for example a course name such as "单片机原理"). Odd/even markers are honoured only inside a
 * week expression.
 */
object WeekSpecParser {

    private val weekPattern = Regex(
        """(\d{1,2}(?:\s*[-,，]\s*\d{1,2})*)\s*[（(]?\s*(单|双)?\s*周\s*[)）]?(?:\s*[（(]\s*(单|双)\s*[)）])?""",
    )
    private val bracketPeriodPattern = Regex("""\[([^\]]+?)\s*节\]""")
    private val periodTokenPattern = Regex("""(\d{1,2})\s*(?:[-~至]\s*(\d{1,2}))?""")

    fun containsWeek(line: String): Boolean = weekPattern.containsMatchIn(line)

    fun parseWeeks(line: String): List<WeekRange> {
        val ranges = mutableListOf<WeekRange>()
        weekPattern.findAll(line).forEach { match ->
            val modifier = match.groupValues[2].ifBlank { match.groupValues[3] }
            val expression = match.groupValues[1]
            expression.split(Regex("[,，]")).forEach { part ->
                val bounds = part.trim().split('-', '~', '至').mapNotNull { it.trim().toIntOrNull() }
                if (bounds.isEmpty()) return@forEach
                val start = bounds.first()
                val end = bounds.getOrNull(1) ?: start
                val safeEnd = maxOf(start, end)
                when (modifier) {
                    "单" -> (start..safeEnd).filter { it % 2 == 1 }
                        .forEach { ranges += WeekRange(it, it) }
                    "双" -> (start..safeEnd).filter { it % 2 == 0 }
                        .forEach { ranges += WeekRange(it, it) }
                    else -> ranges += WeekRange(start, safeEnd)
                }
            }
        }
        return ranges.distinct()
    }

    /** Parses `[...节]` segments in one line, preserving non-contiguous periods as separate ranges. */
    fun parseBracketPeriods(line: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        bracketPeriodPattern.findAll(line).forEach { match ->
            ranges += periodRanges(match.groupValues[1])
        }
        return mergeRanges(ranges)
    }

    /** Parses period labels such as `第1-2节`, `1,2,5-6`, `5-6\n7-8`. */
    fun periodRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        periodTokenPattern.findAll(text).forEach { match ->
            val start = match.groupValues[1].toIntOrNull() ?: return@forEach
            val end = match.groupValues[2].toIntOrNull() ?: start
            if (start in 1..15) ranges += start..end.coerceIn(start, 15)
        }
        return mergeRanges(ranges)
    }

    fun mergeRanges(ranges: List<IntRange>): List<IntRange> {
        if (ranges.isEmpty()) return emptyList()
        val sorted = ranges.sortedBy { it.first }
        val merged = mutableListOf<IntRange>()
        for (range in sorted) {
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.last + 1) {
                merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
            } else {
                merged += range
            }
        }
        return merged
    }
}
