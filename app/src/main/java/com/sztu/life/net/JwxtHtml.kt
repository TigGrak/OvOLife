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
    private val semesterId = Regex("20\\d{2}-20\\d{2}-[12]")
    private const val semesterSelect = "select[name=xnxqid], select[id=xnxqid], select[name=xnxq], select[id=xnxq]"

    internal val timetablePageHtml = """
        (function() {
          var root = document.documentElement;
          var copy = root.cloneNode(true);
          var live = root.querySelectorAll('$semesterSelect');
          var cloned = copy.querySelectorAll('$semesterSelect');
          for (var i = 0; i < live.length; i++) {
            for (var j = 0; j < live[i].options.length; j++) {
              cloned[i].options[j].toggleAttribute('selected', live[i].options[j].selected);
            }
          }
          return copy.outerHTML;
        })()
    """.trimIndent()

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
    ): String = extractTerm(Jsoup.parse(html), html, today)

    private fun extractTerm(document: Element, html: String, today: LocalDate): String {
        val selectors = document.select(semesterSelect)
        val selected = selectors.asSequence().flatMap { it.select("option[selected]").asSequence() }
            .map(::optionValue).firstOrNull(semesterId::matches)
        if (selected != null) return selected
        val defaultSelection = selectors.asSequence().mapNotNull { it.selectFirst("option:not([disabled])") }
            .map(::optionValue).firstOrNull(semesterId::matches)
        if (defaultSelection != null) return defaultSelection
        val hidden = document.select("input[type=hidden][name=xnxqid], input[type=hidden][id=xnxqid]")
            .asSequence().map { it.attr("value").trim() }.firstOrNull(semesterId::matches)
        if (hidden != null) return hidden
        val y = today.year
        val m = today.monthNumber
        val base = if (m == 1) y - 1 else y
        val expected = if (m >= 8 || m == 1) {
            "$base-${base + 1}-1"
        } else {
            "${y - 1}-$y-2"
        }
        val match = semesterId.find(html)?.value
        return if (html.contains(expected)) expected else match ?: expected
    }

    private fun optionValue(option: Element): String =
        (if (option.hasAttr("value")) option.attr("value") else option.text()).trim()

    fun extractTimetableRows(html: String): List<List<String>> = extractTimetableRows(Jsoup.parse(html))

    private fun extractTimetableRows(document: Element): List<List<String>> {
        val table = document.selectFirst("table#timetable")
            ?: document.select("table").maxByOrNull { it.select("tr").size }
            ?: return emptyList()
        return tableRows(table, ::timetableCellText)
    }

    fun extractExamRows(html: String, requireExamTable: Boolean = false): List<List<String>> {
        val document = Jsoup.parse(html)
        val table = document.getElementById("dataList")
            ?: (if (requireExamTable) null else document.select("table").maxByOrNull { it.select("tr").size })
            ?: return emptyList()
        return tableRows(table)
    }

    fun parseTimetable(html: String, firstMondayFallback: String = "", termHint: String = ""): Timetable? {
        val document = Jsoup.parse(html)
        val rows = extractTimetableRows(document)
        if (rows.isEmpty()) return null
        val term = extractTerm(document, html, Clock.System.todayIn(TimeZone.currentSystemDefault())).ifBlank { termHint }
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
