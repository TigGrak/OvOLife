package com.sztu.life.timetable.importer

import com.sztu.life.timetable.model.CoursePlanDetails
import com.sztu.life.timetable.model.Timetable
import java.text.Normalizer
import org.jsoup.Jsoup

internal object TrainingPlanParser {
    enum class Requirement { ALL, REQUIRED, ELECTIVE }

    data class Field(val label: String, val value: String)

    data class Entry(
        val term: String,
        val name: String,
        val details: CoursePlanDetails,
        val fields: List<Field>,
    ) {
        val requirement: Requirement?
            get() = listOf(details.attribute, fields.firstOrNull { key(it.label) == "课程性质" }?.value.orEmpty())
                .firstNotNullOfOrNull { label ->
                    val text = key(label)
                    when {
                        "选修" in text || text in setOf("公选", "限选", "任选", "选修课") -> Requirement.ELECTIVE
                        ("必修" in text && "非必修" !in text) || text == "必选" -> Requirement.REQUIRED
                        else -> null
                    }
                }
    }

    private val termPattern = Regex("""20\d{2}-20\d{2}-[1-3]""")
    private val whitespace = Regex("""[\s\p{Zs}]+""")

    data class Plan(val entries: List<Entry>, val complete: Boolean)

    /** An unrecognized or wholly unreadable plan cannot replace existing data. */
    fun parse(html: String): Plan? {
        val table = Jsoup.parse(html).selectFirst("table#dataList") ?: return null
        val rows = table.select("tr")
        val labels = rows.firstOrNull()?.children()?.map { it.text().trim() } ?: return null
        val header = labels.map(::key)
        val term = header.indexOf("开课学期")
        val name = header.indexOf("课程名称")
        val code = header.indexOf("课程编号")
        val department = header.indexOf("开课单位")
        val credits = header.indexOf("学分")
        val attribute = header.indexOf("课程属性")
        if (listOf(term, name, code, department, credits, attribute).any { it < 0 }) return null
        val dataRows = rows.drop(1).filterNot { row ->
            val cells = row.children()
            cells.isEmpty() || (cells.size == 1 && cells.first()?.hasAttr("colspan") == true &&
                key(row.text()) in setOf("无数据", "暂无数据", "没有相关数据", "没有查询到数据", "没有符合条件的记录"))
        }
        val entries = dataRows.mapNotNull { row ->
            val cells = row.children()
            fun value(column: Int) = cells.getOrNull(column)?.text()?.trim().orEmpty()
                .takeUnless { it == "-" || it == "—" }.orEmpty()
            val semester = key(value(term))
            val title = value(name)
            val courseCode = value(code)
            if (cells.size != labels.size || !termPattern.matches(semester) || title.isBlank() || courseCode.isBlank()) return@mapNotNull null
            val fields = labels.mapIndexedNotNull { index, label ->
                label.takeIf { it.isNotBlank() }?.let { Field(it, value(index)) }
            }
            Entry(semester, title, CoursePlanDetails(courseCode, value(department), value(credits), value(attribute)), fields)
        }
        if (entries.isEmpty() && dataRows.isNotEmpty()) return null
        return Plan(entries, complete = entries.size == dataRows.size)
    }

    fun filter(entries: List<Entry>, term: String?, requirement: Requirement, query: String = ""): List<Entry> {
        val words = Normalizer.normalize(query, Normalizer.Form.NFKC).split(whitespace).filter(String::isNotEmpty)
        return entries.filter { entry ->
            (term == null || entry.term == term) &&
                (requirement == Requirement.ALL || entry.requirement == requirement) &&
                (words.isEmpty() || matchesQuery(entry, words))
        }
    }

    private fun matchesQuery(entry: Entry, words: List<String>): Boolean {
        val name = key(entry.name)
        val code = key(entry.details.code)
        val compactCode = code.filter(Char::isLetterOrDigit)
        return words.all { word ->
            val compactWord = word.filter(Char::isLetterOrDigit)
            name.contains(word, ignoreCase = true) || code.contains(word, ignoreCase = true) ||
                (compactWord.isNotEmpty() && word.all { it.isLetterOrDigit() || it == '-' || it == '_' } &&
                    compactCode.contains(compactWord, ignoreCase = true))
        }
    }

    fun enrich(timetable: Timetable, entries: List<Entry>): Timetable {
        val termEntries = entries.filter { it.term == timetable.term && it.details.code.isNotBlank() }
        val byName = termEntries.groupBy { key(it.name) }
        val byCode = termEntries.groupBy { it.details.code.trim().lowercase() }
        return timetable.copy(courses = timetable.courses.map { course ->
            if (course.exam) course else {
                val matches = if (course.selectionCourseCode.isNotBlank()) {
                    byCode[course.selectionCourseCode.trim().lowercase()]
                } else byName[key(course.name)]
                val candidates = matches.orEmpty().map { it.details }.distinct()
                course.copy(planDetails = candidates.singleOrNull())
            }
        })
    }

    private fun key(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC).replace(whitespace, "")
}
