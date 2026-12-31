package com.sztu.life.timetable.importer

import com.sztu.life.timetable.model.Timetable
import java.text.Normalizer
import org.jsoup.Jsoup

internal object SelectionResultsParser {
    private val whitespace = Regex("""[\s\p{Z}]+""")
    private val termPattern = Regex("""20\d{2}-20\d{2}-[1-3]""")
    private val termFields = setOf("xnxq01id", "xnxqid", "xnxq", "kksj")
    private val classLabel = Regex("""(?:\d{2,4}级[^(),，]+|[^(),，]*(?:\d+|[一二三四五六七八九十A-Z]))班""")
    private val experimentLabel = Regex("""实验\d+(?:[-－]\d+)*""")
    private val teachingMode = Regex("""\((?:线上线下混合教学|线上教学|线下教学)\)$""")

    data class Entry(
        val name: String, val code: String, val teacher: String,
        val attribute: String = "", val credits: String = "",
    )
    data class Page(val entries: List<Entry>, val complete: Boolean)

    fun parse(html: String, term: String, termRequested: Boolean = false): Page? {
        val document = Jsoup.parse(html)
        val select = document.select("select").firstOrNull { it.attr("name") in termFields || it.id() in termFields }
        val selected = select?.let { it.selectFirst("option[selected]") ?: it.selectFirst("option") }
            ?.let { termPattern.find(it.attr("value"))?.value ?: termPattern.find(key(it.text()))?.value }
        if (selected != null && selected != term) return null

        val table = document.select("table").firstOrNull { table ->
            table.selectFirst("tr")?.children()?.any { key(it.text()) in setOf("课程名称", "课程名") } == true
        } ?: return null
        val rows = table.select("tr")
        val header = rows.firstOrNull()?.children()?.map { key(it.text()) }.orEmpty()
        val name = header.indexOfFirst { it in setOf("课程名称", "课程名") }
        val code = header.indexOfFirst { it in setOf("课程编号", "课程代码", "课程号") }
        val teacher = header.indexOfFirst { it in setOf("任课教师", "授课教师", "教师", "教师姓名", "上课教师") }
        val attribute = header.indexOf("课程属性")
        val credits = header.indexOf("学分")
        val termColumn = header.indexOfFirst { it in setOf("学年学期", "开课学期", "学期") }
        if (name < 0 || code < 0 || (selected != term && termColumn < 0 && !termRequested)) {
            return null
        }
        var complete = true
        val entries = rows.drop(1).mapNotNull { row ->
            val cells = row.children()
            if (cells.size == 1 && cells.first()?.hasAttr("colspan") == true &&
                key(row.text()) in setOf("无数据", "暂无数据", "没有相关数据", "没有查询到数据", "没有符合条件的记录")
            ) return@mapNotNull null
            fun text(index: Int) = cells.getOrNull(index)?.text()?.trim().orEmpty()
            if (termColumn >= 0) {
                val rowTerm = termPattern.find(key(text(termColumn)))?.value
                if (rowTerm != null && rowTerm != term) return@mapNotNull null
                if (rowTerm == null && selected != term && !termRequested) {
                    complete = false
                    return@mapNotNull null
                }
            }
            val course = text(name)
            val number = text(code).takeIf { it.isNotBlank() && it !in setOf("-", "—") }
            if (course.isBlank() || number == null) {
                complete = false
                return@mapNotNull null
            }
            fun detail(index: Int) = text(index).takeUnless { it in setOf("-", "—") }.orEmpty()
            Entry(course, number, text(teacher), detail(attribute), detail(credits))
        }
        return Page(entries, complete)
    }

    fun enrich(timetable: Timetable, entries: List<Entry>): Timetable {
        val byName = entries.groupBy { key(it.name) }
        val byCourseName = entries.groupBy { withoutClassSuffix(key(it.name)) }
        return timetable.copy(courses = timetable.courses.map { course ->
            if (course.exam) course else {
                val name = key(course.name)
                val matches = byName[name] ?: byCourseName[withoutClassSuffix(name)].orEmpty()
                val teacher = key(course.teacher)
                val sameTeacher = matches.filter { teacher.isNotEmpty() && key(it.teacher) == teacher }
                val candidates = sameTeacher.ifEmpty { matches }
                val code = candidates.map(Entry::code).distinct().singleOrNull()
                fun detail(read: (Entry) -> String): String = if (code == null) "" else
                    candidates.map(read).filter(String::isNotBlank).distinct().singleOrNull().orEmpty()
                course.copy(
                    selectionCourseCode = code.orEmpty(),
                    selectionCourseAttribute = detail(Entry::attribute),
                    selectionCourseCredits = detail(Entry::credits),
                )
            }
        })
    }

    private fun withoutClassSuffix(name: String): String {
        if (!name.endsWith(')')) return name
        var depth = 0
        for (index in name.lastIndex downTo 1) {
            when (name[index]) {
                ')' -> depth++
                '(' -> {
                    depth--
                    if (depth == 0) {
                        val suffix = name.substring(index + 1, name.lastIndex).replace(teachingMode, "")
                        val isClass = suffix.split(',').all { classLabel.matches(it) }
                        return if (isClass || experimentLabel.matches(suffix) || suffix == "不开放选课") {
                            name.substring(0, index)
                        } else name
                    }
                }
            }
        }
        return name
    }

    private fun key(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).replace(whitespace, "")
}
