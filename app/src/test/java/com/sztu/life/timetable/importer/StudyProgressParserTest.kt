package com.sztu.life.timetable.importer

import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.SztuUrls
import com.sztu.life.timetable.remote.JwxtClient
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class StudyProgressParserTest {
    @Test
    fun leavingTheReportCancelsTheUnderlyingCallAndAllowsAnotherRead() = runBlocking {
        val started = CompletableDeferred<okhttp3.Call>()
        val release = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (chain.request().url.encodedPath == SztuUrls.JWXT_STUDY_PROGRESS_INDEX) {
                started.complete(chain.call())
                check(release.await(10, TimeUnit.SECONDS))
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body("".toResponseBody()).build()
        }.build()
        val jwxt = JwxtClient(client)
        try {
            withTimeout(5000) {
                val report = launch { jwxt.fetchStudyProgress() }
                val call = started.await()
                report.cancelAndJoin()
                assertEquals(true, call.isCanceled())
                assertNull(jwxt.fetchTrainingPlan())
            }
        } finally {
            release.countDown()
        }
    }

    @Test
    fun usesPublishedTotalsAndSubcategoryRequirements() {
        val report = requireNotNull(StudyProgressParser.parse(reportHtml))
        assertEquals(BigDecimal("31.5"), report.total?.earned)
        assertEquals(BigDecimal("100"), report.total?.required)
        assertEquals(BigDecimal("8"), report.total?.inProgress)
        assertEquals(BigDecimal("60.5"), report.total?.remaining)
        assertEquals(0.315f, requireNotNull(report.total?.fraction), 0.0001f)
        assertEquals(listOf("专业核心课（必修）", "扩展通识课(公选)", "通识课子类"), report.categories.map { it.name })
        assertEquals("艺术", report.categories.last().requirements.single().name)
        assertEquals(2, report.coverage?.earned)
        assertEquals(3, report.coverage?.required)
    }

    @Test
    fun keepsEveryCreditRequirementUnderASharedCategory() {
        val report = requireNotNull(StudyProgressParser.parse("""
            <table class="layui-table">
              <tr><th>课程体系(属性)</th><th>要求学分</th><th>已修学分</th></tr>
              <tr><td rowspan="2">专业课</td><td>10</td><td>3</td></tr>
              <tr><td>8</td><td>2</td></tr>
              <tr><td>合计</td><td>18</td><td>5</td></tr>
            </table>
        """.trimIndent()))
        val requirements = report.categories.single().requirements
        assertEquals(listOf(BigDecimal("10"), BigDecimal("8")), requirements.map { it.credits.required })
        assertEquals(listOf(BigDecimal("3"), BigDecimal("2")), requirements.map { it.credits.earned })
        assertEquals(BigDecimal("18"), report.total?.required)
    }

    @Test
    fun keepsPendingRequiredCoursesWithTheirCategoryAndLeavesElectiveDeficitsAsCredits() {
        val report = requireNotNull(StudyProgressParser.parse(reportHtml))
        val pending = report.categories.first().pending
        assertEquals(listOf("SYN0002"), pending.map { it.code })
        assertEquals(BigDecimal("3.5"), pending.single().credits)
        val elective = report.categories[1]
        assertEquals(emptyList<Any>(), elective.pending)
        assertEquals(BigDecimal("2"), elective.requirements.single().credits.remaining)
    }

    @Test
    fun distinguishesAnEmptyReportFromAnUnexpectedDocument() {
        assertNull(StudyProgressParser.parse("<html><title>Sign in</title></html>"))
        val report = requireNotNull(StudyProgressParser.parse(creditTable("")))
        assertEquals(emptyList<Any>(), report.categories)
        assertNull(report.total)
    }

    @Test
    fun submitsOnlyTheCurrentPlansHiddenFieldsThroughTheExistingClient() = runBlocking {
        val calls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            calls += request.method + " " + request.url.encodedPath
            val html = if (request.method == "GET") indexHtml else {
                val form = request.body as FormBody
                assertEquals(listOf("ndzydm" to "synthetic-plan", "jx0301zxjhid" to ""),
                    (0 until form.size).map { form.name(it) to form.value(it) })
                assertEquals(SztuUrls.JWXT_BASE + SztuUrls.JWXT_STUDY_PROGRESS_INDEX, request.header("Referer"))
                reportHtml
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(html.toResponseBody()).build()
        }.build()
        assertEquals(BigDecimal("31.5"), JwxtClient(client).fetchStudyProgress()?.total?.earned)
        assertEquals(listOf("GET " + SztuUrls.JWXT_STUDY_PROGRESS_INDEX, "POST " + SztuUrls.JWXT_STUDY_PROGRESS_DETAIL), calls)
        assertNull(StudyProgressParser.detailFields(indexHtml.replace("action=\"/", "action=\"https://example.com/")))
    }

    @Test
    fun recognizesExpiredSessionBeforeFormParsing() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body("""<form id="loginForm"></form>""".toResponseBody()).build()
        }.build()
        assertThrows(SessionExpiredException::class.java) { runBlocking { JwxtClient(client).fetchStudyProgress() } }
    }

    private fun creditTable(rows: String) = """
        <table class="layui-table">
          <tr><th>课程体系(属性)</th><th>要求学分</th><th>已修学分</th><th>正修读学分</th><th>还需学分</th></tr>
          $rows
        </table>
    """.trimIndent()

    private val indexHtml = """
        <form name="Form1" method="post" action="/jsxsd/xxwcqk/xxwcqkOnkctx.do">
          <input type="hidden" name="ndzydm" value="synthetic-plan">
          <input type="hidden" name="jx0301zxjhid" value="">
        </form>
        <form name="Form2" method="post" action="/jsxsd/xxwcqk/xxwcqkOnkctx.do"></form>
    """.trimIndent()

    private val reportHtml = creditTable("""
        <tr><td>专业核心课（必修）</td><td>30</td><td>12.5</td><td>3</td><td>14.5</td></tr>
        <tr><td>扩展通识课(公选)</td><td>6</td><td>4</td><td>0</td><td>2</td></tr>
        <tr><td>总计</td><td>100</td><td>31.5</td><td>8</td><td>60.5</td></tr>
    """) + """
        <table class="layui-table">
          <tr><th>通选课类别</th><th>类别要求</th><th>3</th><th>已修类别</th><th>2</th></tr>
        </table>
        <table class="layui-table">
          <tr><th>通识课子类</th><th>学分要求</th><th>已修学分</th><th>正在修读</th><th>还需学分</th></tr>
          <tr><td>艺术</td><td>2</td><td>1</td><td>0</td><td>1</td></tr>
        </table>
        <table class="layui-table">
          <tr><td>课程总号</td><th>课程编号</th><th>课程名称</th><th>学分</th><th>课程属性</th><th>课程性质</th><th>总成绩</th></tr>
          <tr><td colspan="7">专业核心课 <a>返回顶部</a></td></tr>
          <tr><td></td><td>SYN0001</td><td>测试已修课程</td><td>2</td><td>必修</td><td></td><td>通过</td></tr>
          <tr><td></td><td>SYN0002</td><td>测试待修课程</td><td>3.5</td><td>必修</td><td></td><td>待修读</td></tr>
          <tr><td></td><td>SYN0004</td><td>测试在修课程</td><td>3</td><td>必修</td><td></td><td>修读中</td></tr>
          <tr><td colspan="7">扩展通识课 <a>返回顶部</a></td></tr>
          <tr><td></td><td>SYN0003</td><td>测试选修候选</td><td>2</td><td>公选</td><td></td><td>未修</td></tr>
        </table>
    """.trimIndent()
}
