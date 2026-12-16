package com.sztu.life.timetable.importer

/**
 * Extracts the specific classroom from the lines following the week line in a JWXT course cell.
 *
 * The portal currently emits the building on one line (`【C-5公共教学楼】`) and the classroom on
 * the next (`C-5-226`). Older/simple layouts have only one location line. Prefer the classroom
 * line and never keep the decorative 【】 brackets in the course room.
 */
internal object TimetableRoomParser {

    fun afterWeeks(lines: List<String>, weeksIndex: Int): String {
        val candidates = mutableListOf<String>()
        for (index in (weeksIndex + 1) until lines.size) {
            val line = lines[index].trim()
            if (line.isEmpty()) continue
            if (isNonLocation(line)) break
            candidates += line
            if (candidates.size == 2) break
        }

        val first = candidates.getOrNull(0).orEmpty()
        val inlineRoom = first.substringAfter("】", "").trim()
        val chosen = when {
            inlineRoom.isNotEmpty() -> inlineRoom
            candidates.size >= 2 -> candidates[1]
            else -> first
        }
        return clean(chosen)
    }

    fun clean(value: String): String =
        value.replace("【", "").replace("】", "").trim()

    private fun isNonLocation(line: String): Boolean =
        line.startsWith("备注") || line.startsWith("(") || line.startsWith("（")
}
