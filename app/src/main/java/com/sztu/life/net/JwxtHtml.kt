package com.sztu.life.net

import com.sztu.life.timetable.importer.SztuTimetableTablesParser
import com.sztu.life.timetable.model.Timetable
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.util.Locale

/** Pure HTML extraction helpers for the JWXT pages, unit-testable without a WebView. */
object JwxtHtml {

    fun isLoginPage(finalUrl: String?, html: String): Boolean {
        val url = finalUrl.orEmpty().lowercase(Locale.ROOT)
        if (url.contains("authcenter") || url.contains("logon.do") || url.contains("/login")) return true
        val lower = html.lowercase(Locale.ROOT)
        return lower.contains("id=\"loginform\"") ||
            lower.contains("id='loginform'") ||
            lower.contains("name=\"j_username\"") ||
            lower.contains("id=\"j_username\"") ||
            lower.contains("j_password")
    }

    fun extractTerm(
        html: String,
        today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault()),
    ): String {
        val y = today.year
        val m = today.monthNumber
        val base = if (m == 1) y - 1 else y
        val expected = if (m >= 8 || m == 1) {
            "$base-${base + 1}-1"
        } else {
            "${y - 1}-$y-2"
        }
        val match = Regex("20\\d{2}-20\\d{2}-[12]").find(html)?.value
        return if (html.contains(expected)) expected else match ?: expected
    }

    fun extractTimetableRows(html: String): List<List<String>> {
        val document = Jsoup.parse(html)
        val table = document.selectFirst("table#timetable")
            ?: document.select("table").maxByOrNull { it.select("tr").size }
            ?: return emptyList()
        return tableRows(table, ::timetableCellText)
    }

    fun extractExamRows(html: String): List<List<String>> {
        val document = Jsoup.parse(html)
        val table = document.getElementById("dataList")
            ?: document.select("table").maxByOrNull { it.select("tr").size }
            ?: return emptyList()
        return tableRows(table)
    }

    fun parseTimetable(html: String, firstMondayFallback: String = "", termHint: String = ""): Timetable? {
        val rows = extractTimetableRows(html)
        if (rows.isEmpty()) return null
        val term = extractTerm(html).ifBlank { termHint }
        val parsed = SztuTimetableTablesParser.parse(rows, term) ?: return null
        return parsed.copy(
            firstMonday = parsed.firstMonday.ifBlank { firstMondayFallback },
        )
    }

    private fun tableRows(
        table: Element,
        extractCell: (Element) -> String = ::cellText,
    ): List<List<String>> =
        table.select("tr").mapNotNull { row ->
            val cells = row.children().map(extractCell)
            cells.takeIf { it.isNotEmpty() }
        }

    private fun timetableCellText(cell: Element): String {
        val views = cell.children().filter { it.normalName() == "div" && it.id().isNotEmpty() }
        val ids = views.mapTo(hashSetOf()) { it.id() }
        // JWXT renders a compact (-1) and detailed (-2) view in the same cell.
        // The compact view has no teacher or period. Flattening both views can
        // attach its last title to the first detailed course.
        val details = views.filter {
            val id = it.id()
            id.endsWith("-2") && id.removeSuffix("-2") + "-1" in ids
        }
        return details.map(::cellText).filter { it.isNotBlank() }
            .joinToString("\n-----\n").ifBlank { cellText(cell) }
    }

    /** Emulates innerText line breaks used by the old JS extractor. */
    private fun cellText(cell: Element): String {
        val copy = cell.clone()
        copy.select("br").forEach { it.replaceWith(TextNode("\n")) }
        copy.select("div, p, li").forEach { it.appendText("\n") }
        return copy.wholeText()
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
}
