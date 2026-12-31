package com.sztu.life.timetable.importer

import com.sztu.life.net.SztuUrls
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.CoursePlanDetails
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.remote.JwxtClient
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class SelectionResultsParserTest {
    private val term = "2026-2027-1"
    private val oldTerm = "2025-2026-2"
    private fun html(selected: String, rows: String) = """
        <select name="xnxq01id"><option value="$selected" selected>$selected</option></select>
        <table><tr><th>课程名称</th><th>课程编号</th><th>上课教师</th></tr>
        $rows</table>
    """.trimIndent()
    private val rows = """
        <tr><td>工程数学(A)</td><td>RESULT-A</td><td>示例甲</td></tr>
        <tr><td>工程数学(A)</td><td>RESULT-B</td><td>示例乙</td></tr>
    """.trimIndent()
    private val course = Course("course", "工程数学（A）", "示例甲", "", 1, 1, 2, emptyList(), 0,
        planDetails = CoursePlanDetails(code = "PLAN-ONLY"))

    @Test fun identifiesTheSelectedCourseAndLeavesAmbiguousNamesBlank() {
        val page = requireNotNull(SelectionResultsParser.parse(html(term, rows), term))
        val timetable = Timetable(term = term, courses = listOf(course, course.copy(id = "other", teacher = "")))
        val result = SelectionResultsParser.enrich(timetable, page.entries)
        assertTrue(page.complete)
        assertEquals(listOf("RESULT-A", ""), result.courses.map(Course::selectionCourseCode))
        assertEquals("PLAN-ONLY", result.courses.first().planDetails?.code)
        assertNull(SelectionResultsParser.parse(html(oldTerm, rows), term))
    }

    @Test fun postsTheTimetableTermToTheSelectionResultsList() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val page = when (request.url.toString().substringBefore('?')) {
                SztuUrls.JWXT_SELECTION_LIST -> {
                    calls++
                    assertEquals("POST", request.method)
                    assertEquals(SztuUrls.JWXT_SELECTION_RESULTS, request.header("Referer"))
                    val body = request.body as FormBody
                    assertEquals("xnxqid", body.name(0))
                    assertEquals(term, body.value(0))
                    html(term, rows).substringAfter("</select>")
                }
                else -> ""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("Fixture").body(page.toResponseBody()).build()
        }.build()
        val result = JwxtClient(client).enrichCourses(Timetable(term = term, courses = listOf(course)))
        assertEquals(1, calls)
        assertTrue(result.selectionsRead)
        assertEquals("RESULT-A", result.timetable.courses.single().selectionCourseCode)
    }

    @Test fun ignoresClassSuffixesButKeepsCourseDirectionsAndExactMatches() {
        val names = listOf(
            "大学物理A2" to "大学物理A2(25级微电子[1-2]班,25级英才班)",
            "数字逻辑设计与 HDL" to "数字逻辑设计与 HDL(25级英才班（线上线下混合教学）)",
            "模拟电子技术A" to "模拟电子技术A(实验2-2)",
            "书法临摹与创作（行书）" to "书法临摹与创作 (行书)",
            "工程数学（A）" to "工程数学(A)(25级英才班)",
        )
        val timetable = Timetable(courses = names.mapIndexed { index, (name, _) -> course.copy(id = "$index", name = name) } +
            course.copy(id = "unknown", name = "书法临摹与创作") +
            course.copy(id = "other-direction", name = "书法临摹与创作（楷书）"))
        val selections = names.mapIndexed { index, (_, name) -> SelectionResultsParser.Entry(name, "CODE-$index", "", "选修") } +
            SelectionResultsParser.Entry("书法临摹与创作（行书）(25级英才班)", "FALLBACK", "")
        val result = SelectionResultsParser.enrich(timetable, selections)
        assertEquals(listOf("CODE-0", "CODE-1", "CODE-2", "CODE-3", "CODE-4", "", ""),
            result.courses.map(Course::selectionCourseCode))
        assertEquals("选修", result.courses[3].selectionCourseAttribute)
        assertEquals("", result.courses.last().selectionCourseAttribute)
    }

    @Test fun readsTheCourseAttributeColumnForAnElective() {
        val page = requireNotNull(SelectionResultsParser.parse("""
            <table><tr><th>课程名称</th><th>课程编号</th><th>上课教师</th><th>学分</th><th>课程属性</th><th>课程性质</th></tr>
            <tr><td>书法临摹与创作（行书）</td><td>ART-1</td><td></td><td>2.0</td><td>公选</td><td>通识课</td></tr></table>
        """.trimIndent(), term, termRequested = true))
        assertEquals("公选", page.entries.single().attribute)
        assertEquals("2.0", page.entries.single().credits)
        val selected = SelectionResultsParser.enrich(
            Timetable(courses = listOf(course.copy(name = "书法临摹与创作(行书)"))), page.entries,
        ).courses.single()
        assertEquals("公选", selected.selectionCourseAttribute)
        assertEquals("2.0", selected.selectionCourseCredits)
    }
}
