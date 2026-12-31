package com.sztu.life.timetable.importer

import com.sztu.life.net.SztuUrls
import com.sztu.life.timetable.model.StudyProgress
import java.math.BigDecimal
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

internal object StudyProgressParser {
    private const val MAX_COLUMNS = 48
    private val whitespace = Regex("""[\s\p{Z}]+""")
    private val decimal = Regex("""[0-9]{1,5}(?:\.[0-9]{1,4})?""")
    private val overallLabels = setOf("合计", "总计", "总学分", "毕业总学分", "毕业要求", "总学分要求", "毕业学分")

    fun parse(html: String): StudyProgress? {
        val tables = Jsoup.parse(html).select("table.layui-table").map(::tableRows)
        var total: StudyProgress.Credits? = null
        var coverage: StudyProgress.Coverage? = null
        var recognized = false
        val categories = linkedMapOf<String, StudyProgress.Category>()
        for (rows in tables) {
            val headings = rows.firstOrNull()?.map(::header).orEmpty()
            val taxonomy = headings.indexOf("课程体系(属性)")
            val subtype = headings.indexOf("通识课子类")
            val required = column(headings, "要求学分", "学分要求")
            val earned = headings.indexOf("已修学分")
            val ongoing = column(headings, "正修读学分", "正在修读")
            val remaining = headings.indexOf("还需学分")
            if (headings.firstOrNull() == "通选课类别" && headings.getOrNull(1) == "类别要求" &&
                headings.getOrNull(3) == "已修类别") {
                val target = headings.getOrNull(2)?.toIntOrNull()?.takeIf { it >= 0 }
                val done = headings.getOrNull(4)?.toIntOrNull()?.takeIf { it >= 0 }
                if (target != null && done != null) {
                    coverage = StudyProgress.Coverage(rows.first().first()?.text().orEmpty(), done, target)
                }
            }
            if ((taxonomy < 0 && subtype < 0) || required < 0 || earned < 0) continue
            recognized = recognized || taxonomy >= 0
            val subtypes = mutableListOf<StudyProgress.Requirement>()
            for (row in rows.drop(1)) {
                val label = row.getOrNull(maxOf(taxonomy, subtype))?.text()?.trim().orEmpty()
                if (label.isBlank()) continue
                val credits = StudyProgress.Credits(
                    earned = credit(row.getOrNull(earned)?.text().orEmpty()),
                    required = credit(row.getOrNull(required)?.text().orEmpty()),
                    inProgress = credit(row.getOrNull(ongoing)?.text().orEmpty()),
                    remaining = credit(row.getOrNull(remaining)?.text().orEmpty()),
                )
                if (credits.required == null && credits.earned == null) continue
                val key = normalize(label)
                when {
                    subtype >= 0 -> subtypes += StudyProgress.Requirement(label, credits)
                    key in overallLabels -> total = credits
                    else -> appendRequirements(categories, label, listOf(StudyProgress.Requirement("", credits)))
                }
            }
            if (subtypes.isNotEmpty()) {
                val label = rows.first()[subtype]?.text().orEmpty()
                appendRequirements(categories, label, subtypes)
            }
        }
        if (!recognized) return null
        for (rows in tables) {
            readPendingCourses(rows, categories)
        }
        return StudyProgress(total, categories.values.toList(), coverage)
    }

    private fun appendRequirements(
        categories: MutableMap<String, StudyProgress.Category>,
        label: String,
        requirements: List<StudyProgress.Requirement>,
    ) {
        val key = normalize(label)
        val previous = categories[key]
        categories[key] = if (previous == null) StudyProgress.Category(label, requirements, emptyList())
        else previous.copy(requirements = previous.requirements + requirements)
    }

    private fun readPendingCourses(
        rows: List<List<Element?>>,
        categories: MutableMap<String, StudyProgress.Category>,
    ) {
        val headings = rows.firstOrNull()?.map(::header).orEmpty()
        val codeColumn = headings.indexOf("课程编号")
        val titleColumn = headings.indexOf("课程名称")
        val creditsColumn = headings.indexOf("学分")
        val attributeColumn = headings.indexOf("课程属性")
        val gradeColumn = headings.indexOf("总成绩")
        if (listOf(codeColumn, titleColumn, creditsColumn, attributeColumn, gradeColumn).any { it < 0 }) return
        var group = ""
        val pending = linkedMapOf<String, MutableList<StudyProgress.PendingItem>>()
        for (row in rows.drop(1)) {
            val cells = row.filterNotNull().distinct()
            if (cells.size == 1 && cells.single().hasAttr("colspan")) {
                group = normalize(cells.single().text()).removeSuffix("返回顶部")
                continue
            }
            if (group.isBlank() || header(row.getOrNull(attributeColumn)) != "必修") continue
            val category = listOf("$group(必修)", group).firstOrNull(categories::containsKey) ?: continue
            val name = row.getOrNull(titleColumn)?.text()?.trim().orEmpty()
            val code = row.getOrNull(codeColumn)?.text()?.trim().orEmpty()
            if (name.isBlank() || code.isBlank()) continue
            val grade = header(row.getOrNull(gradeColumn))
            if (grade !in pendingGrades) continue
            val units = credit(row.getOrNull(creditsColumn)?.text().orEmpty())
            pending.getOrPut(category) { mutableListOf() } += StudyProgress.PendingItem(name, code, units)
        }
        for ((key, items) in pending) {
            val category = categories.getValue(key)
            categories[key] = category.copy(pending = (category.pending + items).distinct())
        }
    }

    private fun column(headers: List<String>, vararg names: String): Int = headers.indexOfFirst { it in names }

    private fun header(cell: Element?): String = normalize(cell?.text().orEmpty())

    private fun normalize(raw: String): String = raw.replace(whitespace, "").replace('（', '(').replace('）', ')')

    fun detailFields(html: String): Map<String, String>? {
        val form = Jsoup.parse(html, SztuUrls.JWXT_BASE + SztuUrls.JWXT_STUDY_PROGRESS_INDEX)
            .selectFirst("form[name=Form1][method=post]") ?: return null
        if (form.absUrl("action") != SztuUrls.JWXT_BASE + SztuUrls.JWXT_STUDY_PROGRESS_DETAIL) return null
        val fields = linkedMapOf<String, String>()
        for (name in listOf("ndzydm", "jx0301zxjhid")) {
            val field = form.selectFirst("input[type=hidden][name=$name]") ?: return null
            fields[name] = field.attr("value").trim().takeIf { it.length <= 256 } ?: return null
        }
        return fields
    }

    private fun tableRows(table: Element): List<List<Element?>> {
        val active = mutableMapOf<Int, Pair<Element, Int>>()
        return table.select("tr").filter { it.closest("table") == table }.mapIndexed { index, row ->
            active.entries.removeAll { it.value.second <= index }
            val cells = active.mapValuesTo(mutableMapOf()) { it.value.first }
            var column = 0
            for (cell in row.children()) {
                if (cell.tagName() != "th" && cell.tagName() != "td") continue
                while (column in cells) column++
                if (column >= MAX_COLUMNS) break
                val width = (cell.attr("colspan").toIntOrNull() ?: 1).coerceIn(1, MAX_COLUMNS - column)
                val height = (cell.attr("rowspan").toIntOrNull() ?: 1).coerceIn(1, 2_000)
                repeat(width) {
                    if (column !in cells) {
                        cells[column] = cell
                        if (height > 1) active[column] = cell to index + height
                    }
                    column++
                }
            }
            List((cells.keys.maxOrNull() ?: -1) + 1) { cells[it] }
        }
    }

    private fun credit(raw: String): BigDecimal? =
        raw.trim().removeSuffix("学分").trim().takeIf(decimal::matches)
            ?.toBigDecimalOrNull()

    private val pendingGrades = setOf("待修读", "未修", "未通过", "未完成", "不及格", "不合格", "缺考", "缓考")
}
