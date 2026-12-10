package com.sztu.life.timetable.importer

import android.webkit.WebView
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.WeekRange
import kotlinx.datetime.LocalDate
import org.json.JSONArray
import org.json.JSONTokener

/** Fetches the Qiangzhi exam schedule inside the authenticated WebView and maps it to courses. */
object SztuExamImporter {

    fun fetch(
        view: WebView,
        term: String,
        firstMonday: String,
        callback: (List<Course>) -> Unit,
    ) {
        val quotedTerm = org.json.JSONObject.quote(term)
        val js = """
            (function() {
              var params = new URLSearchParams();
              params.append('xqlbmc', '');
              params.append('sxxnxq', '');
              params.append('dqxnxq', '');
              params.append('ckbz', '');
              params.append('xnxqid', $quotedTerm);
              params.append('xqlb', '');
              params.append('key', '');
              function rowsFromHtml(html) {
                var doc = new DOMParser().parseFromString(html, 'text/html');
                var table = doc.getElementById('dataList') || doc.querySelector('table');
                if (!table) return [];
                var rows = [];
                var trs = table.querySelectorAll('tr');
                for (var i = 0; i < trs.length; i++) {
                  var cells = trs[i].querySelectorAll('th,td');
                  var row = [];
                  for (var j = 0; j < cells.length; j++) {
                    row.push((cells[j].innerText || cells[j].textContent || '').trim());
                  }
                  if (row.length > 0) rows.push(row);
                }
                return rows;
              }
              fetch('/jsxsd/xsks/xsksap_list', {
                method: 'POST',
                headers: {'Content-Type': 'application/x-www-form-urlencoded'},
                body: params.toString(),
                credentials: 'include'
              }).then(function(r) { return r.text(); }).then(function(html) {
                var rows = rowsFromHtml(html);
                if (rows.length >= 2) return JSON.stringify(rows);
                return fetch('/jsxsd/xsks/xsksap_query?xnxqid=' + encodeURIComponent($quotedTerm), {
                  credentials: 'include'
                }).then(function(r) { return r.text(); }).then(function(html2) {
                  return JSON.stringify(rowsFromHtml(html2));
                });
              }).catch(function() { return '[]'; });
            })();
        """.trimIndent()
        view.evaluateJavascript(js) { result ->
            val raw = runCatching { JSONTokener(result).nextValue() as? String }.getOrNull()
            val parsed = parse(raw.orEmpty(), firstMonday)
            android.util.Log.d(
                "ExamImport",
                "rows=" + runCatching { JSONArray(raw.orEmpty()).length() }.getOrDefault(0) +
                    " courses=" + parsed.size,
            )
            callback(parsed)
        }
    }

    fun parseRows(raw: String, firstMonday: String): List<Course> = parse(raw, firstMonday)

    private fun parse(raw: String, firstMonday: String): List<Course> {
        if (raw.isBlank()) return emptyList()
        val rows = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        if (rows.length() < 2) return emptyList()
        val header = rows.optJSONArray(0) ?: return emptyList()
        val headerText = (0 until header.length()).map { header.optString(it).trim() }
        val nameIndex = headerText.indexOfFirst { it.contains("课程名称") || it == "课程" }
        if (nameIndex < 0) return emptyList()
        val timeIndex = headerText.indexOfFirst { it.contains("考试时间") || it == "时间" }
        val roomIndex = headerText.indexOfFirst { it.contains("考场") || it.contains("地点") }
        val baseline = runCatching { LocalDate.parse(firstMonday) }.getOrNull()

        return buildList {
            for (i in 1 until rows.length()) {
                val row = rows.optJSONArray(i) ?: continue
                val name = row.optString(nameIndex).trim()
                if (name.isBlank() || name.contains("未查询")) continue
                val timeText = if (timeIndex >= 0) row.optString(timeIndex).trim() else ""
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
                        id = "exam-${parsed.date}-${name.hashCode()}",
                        name = "[考试]$name",
                        teacher = "",
                        room = if (roomIndex >= 0) row.optString(roomIndex).trim() else "",
                        weekday = weekday,
                        startPeriod = start,
                        endPeriod = end,
                        weeks = listOf(WeekRange(week.coerceAtLeast(1), week.coerceAtLeast(1))),
                        colorIndex = 0,
                        note = "考试",
                    ),
                )
            }
        }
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
        return periods.minByOrNull { p ->
            kotlin.math.abs(minutesOf(p.start) - minutes)
        }?.index
    }

    private fun minutesOf(value: String): Int {
        val parts = value.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }
}


