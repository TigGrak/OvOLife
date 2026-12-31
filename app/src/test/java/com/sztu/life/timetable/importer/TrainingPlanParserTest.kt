package com.sztu.life.timetable.importer

import com.sztu.life.timetable.data.TimetableMerge
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.CoursePlanDetails
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import com.sztu.life.timetable.remote.JwxtClient
import com.sztu.life.net.SessionExpiredException
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class TrainingPlanParserTest {
    private val current = "2026-2027-1"
    private val expected = CoursePlanDetails("TEST01", "示例学院", "2.5", "必修")
    private val source = Timetable(term = current, accountScope = "fixture", courses = listOf(
        Course("subject", "工程数学 （A）", "", "Room", 1, 1, 2, listOf(WeekRange(1, 16)), 0),
    ))
    private fun row(term: String, id: String, name: String, attribute: String = "必修") =
        "<tr><td>$term</td><td>$id</td><td>$name</td><td>示例学院</td><td>2.5</td><td>专业课</td><td>$attribute</td></tr>"
    private fun plan(vararg rows: String) =
        """<table id="dataList"><tr><th>开课学期</th><th>课程编号</th><th>课程名称</th><th>开课单位</th>""" +
            "<th>学分</th><th>课程性质</th><th>课程属性</th></tr>" + rows.joinToString("") + "</table>"

    @Test fun matchesNameAndActualTimetableTermAndRejectsAmbiguousMatches() {
        val same = row(current, "TEST01", "工程数学(A)")
        val old = row("2025-2026-2", "OLD01", "工程数学(A)", "选修")
        fun enrich(vararg rows: String) =
            TrainingPlanParser.enrich(source, requireNotNull(TrainingPlanParser.parse(plan(*rows))).entries).courses.single().planDetails
        assertEquals(expected, enrich(old, same, same))
        assertNull(enrich(old))
        assertNull(enrich(same, row(current, "OTHER01", "工程数学(A)")))
    }

    @Test fun confirmedSelectionCodePreventsBorrowingDetailsFromSameName() {
        val selected = source.copy(courses = listOf(source.courses.single().copy(selectionCourseCode = "TEST01")))
        val wrong = row(current, "TEST99", "工程数学(A)", "选修")
        val correct = row(current, "TEST01", "工程数学课程")
        val mismatched = requireNotNull(TrainingPlanParser.parse(plan(wrong)))
        assertNull(TrainingPlanParser.enrich(selected, mismatched.entries).courses.single().planDetails)
        val both = requireNotNull(TrainingPlanParser.parse(plan(wrong, correct)))
        assertEquals(expected, TrainingPlanParser.enrich(selected, both.entries).courses.single().planDetails)

        val old = source.copy(courses = listOf(source.courses.single().copy(planDetails = expected.copy(code = "TEST99"))))
        assertNull(TimetableMerge.retainPlanDetails(old, selected).courses.single().planDetails)
        assertNull(selected.courses.single().copy(planDetails = expected.copy(code = "TEST99")).compatiblePlanDetails())
    }

    @Test fun authenticatedClientReadsTheExecutionPlanWithoutRequiringItForTheTimetable() = runBlocking {
        fun client(responseHtml: String) = JwxtClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("/jsxsd/pyfa/pyfa_query", request.url.encodedPath)
            assertEquals("GET", request.method)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(responseHtml.toResponseBody()).build()
        }.build())
        val result = client(plan(row(current, "TEST01", "工程数学(A)"))).enrichWithTrainingPlan(source)
        assertEquals(expected, result?.timetable?.courses?.single()?.planDetails)
        assertNull(client("""<form id="loginForm"></form>""").enrichWithTrainingPlan(source))
        val partial = requireNotNull(client(plan(
            row(current, "TEST01", "工程数学(A)"), row("待定", "LATER", "待排课程"),
        )).enrichWithTrainingPlan(source))
        assertEquals(expected, partial.timetable.courses.single().planDetails)
        assertFalse(partial.complete)
    }

    @Test fun existingDetailsAreKeptOnlyInTheSameTermAndAccount() {
        val existing = source.copy(courses = listOf(source.courses.single().copy(planDetails = expected)))
        assertEquals(expected, TimetableMerge.retainPlanDetails(existing, source).courses.single().planDetails)
        assertNull(TimetableMerge.retainPlanDetails(existing, source.copy(term = "2025-2026-2")).courses.single().planDetails)
        assertNull(TimetableMerge.retainPlanDetails(existing, source.copy(accountScope = "other")).courses.single().planDetails)
    }

    @Test fun listKeepsPortalLabelsAndCombinesExactSemesterAndRequirementFilters() {
        val data = requireNotNull(TrainingPlanParser.parse(plan(
            row("2026-2027-1", "REQ", "工程 数学", "必修"),
            row("2026-2027-2", "OPT", "制图", "限选"),
            row("2025-2026-2", "OLD", "设计", "公选"),
        ))).entries
        assertEquals("工程 数学", data.first().name)
        assertEquals("2026-2027-1", data.first().term)
        assertEquals("专业课", data.first().fields.single { it.label == "课程性质" }.value)
        assertEquals("必修", data.first().fields.single { it.label == "课程属性" }.value)
        assertEquals(listOf("OPT"), TrainingPlanParser.filter(data, "2026-2027-2", TrainingPlanParser.Requirement.ELECTIVE)
            .map { it.details.code })
        assertTrue(TrainingPlanParser.filter(data, "2026-2027-1", TrainingPlanParser.Requirement.ELECTIVE).isEmpty())
        assertEquals(3, TrainingPlanParser.filter(data, null, TrainingPlanParser.Requirement.ALL).size)
    }

    @Test fun distinguishesEmptyPartialAndUnreadablePlans() {
        val unreadable = row("待定", "LATER", "待排课程")
        assertNull(TrainingPlanParser.parse(plan(unreadable)))
        val empty = requireNotNull(TrainingPlanParser.parse(plan("<tr><td colspan='7'>暂无数据</td></tr>")))
        assertTrue(empty.complete)
        assertTrue(empty.entries.isEmpty())
        val partial = requireNotNull(TrainingPlanParser.parse(plan(unreadable, row(current, "READ", "数学"))))
        assertFalse(partial.complete)
        assertEquals(listOf("READ"), partial.entries.map { it.details.code })
    }

    @Test fun searchMatchesNameOrCodeAndKeepsActiveFilters() {
        val data = requireNotNull(TrainingPlanParser.parse(plan(
            row(current, "MA-101", "工程 数学"),
            row(current, "MA-102", "数学建模", "选修"),
            row("2026-2027-2", "MA-101", "数学实验"),
        ))).entries
        fun find(query: String) = TrainingPlanParser.filter(data, current, TrainingPlanParser.Requirement.REQUIRED, query)
            .map { it.details.code }
        assertEquals(listOf("MA-101"), find("程数"))
        assertEquals(listOf("MA-101"), find("ｍａ１０１"))
        assertEquals(listOf("MA-101"), find("工程 101"))
        assertEquals(listOf("MA-101"), find("  "))
        assertTrue(find("MA102").isEmpty())
        assertTrue(find("实验").isEmpty())
    }

    @Test fun distinguishesTimetableSessionExpiryFromServerErrors() {
        fun fetch(status: Int, body: String) {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(status).message("Fixture").body(body.toResponseBody()).build()
            }.build()
            runBlocking { JwxtClient(client).fetch() }
        }
        assertThrows(SessionExpiredException::class.java) { fetch(401, "") }
        assertThrows(SessionExpiredException::class.java) { fetch(200, """<form id="loginForm"></form>""") }
        val unavailable = assertThrows(IOException::class.java) { fetch(503, "") }
        assertEquals("HTTP 503", unavailable.message)
    }
}
