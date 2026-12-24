package com.sztu.life.net

import kotlinx.datetime.LocalDate
import com.sztu.life.timetable.importer.SztuExamImporter
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JwxtHtmlTest {

    @Test
    fun distinguishesConfirmedEmptyExamsFromUnreadablePage() {
        fun parse(html: String) = SztuExamImporter.parseConfirmedRows(
            JwxtHtml.extractExamRows(html, requireExamTable = true), "2026-08-31",
        )
        val header = "<tr><th>课程名称</th><th>考试时间</th><th>考场</th></tr>"
        assertEquals(emptyList<Any>(), parse("""<table id="dataList">$header</table>"""))
        assertEquals(emptyList<Any>(), parse("""<table id="dataList">$header<tr><td colspan="3">暂无数据</td></tr></table>"""))
        assertNull(parse("<table>$header</table>"))
        assertNull(parse("""<table id="dataList">$header<tr><td>高数</td><td>待定</td></tr></table>"""))
        assertNull(parse("""<table id="dataList">$header<tr><td>高数</td><td>2026-12-22 14:30</td></tr></table>"""))
    }

    private val timetableHtml = """
        <html><body>2026-2027-1
        <table id="timetable">
          <tr><th>节次</th><th>星期一</th><th>星期二</th></tr>
          <tr>
            <td>第1-2节</td>
            <td>高等数学<br>陈立<br>[1-2节] 1-16(周)<br>C-5 101</td>
            <td>大学英语<br>林晓<br>[3-4节] 1-15(周)<br>B-2 305</td>
          </tr>
        </table></body></html>
    """.trimIndent()

    @Test
    fun detectsLoginPages() {
        assertTrue(JwxtHtml.isLoginPage("https://authcenter.sztu.edu.cn/authcenter/login", ""))
        assertTrue(JwxtHtml.isLoginPage("https://jwxt.sztu.edu.cn/", "<form id=\"loginForm\"></form>"))
        assertFalse(JwxtHtml.isLoginPage("https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do", timetableHtml))
    }

    @Test
    fun extractsTermFromPageOrFallsBackToDate() {
        assertEquals("2026-2027-1", JwxtHtml.extractTerm(timetableHtml, LocalDate(2026, 12, 14)))
        assertEquals("2026-2027-1", JwxtHtml.extractTerm("<html></html>", LocalDate(2026, 12, 14)))
        assertEquals("2026-2027-2", JwxtHtml.extractTerm("<html></html>", LocalDate(2027, 4, 1)))
    }

    @Test
    fun selectedTermWinsOverTheCurrentTermInTheOptions() {
        val html = """
            <select id="xnxqid">
              <option value="2026-2027-1">2026-2027-1</option>
              <option value="2025-2026-2" selected>2025-2026-2</option>
            </select>
        """.trimIndent()
        assertEquals("2025-2026-2", JwxtHtml.extractTerm(html, LocalDate(2026, 12, 24)))
        assertEquals("2025-2026-2", JwxtHtml.parseTimetable(timetableHtml.replace("<body>", "<body>$html"))?.term)
    }

    @Test
    fun parsesTimetableRowsFromRenderedHtml() {
        val timetable = JwxtHtml.parseTimetable(timetableHtml)
        assertNotNull(timetable)
        val courses = timetable!!.courses
        assertEquals(2, courses.size)
        val math = courses.first { it.name == "高等数学" }
        assertEquals("陈立", math.teacher)
        assertEquals("C-5 101", math.room)
        assertEquals(1, math.weekday)
        assertEquals(1, math.startPeriod)
        assertEquals(2, math.endPeriod)
        assertEquals("2026-2027-1", timetable.term)
        assertEquals("2026-08-31", timetable.firstMonday)
    }

    @Test
    fun keepsCoursesSeparateWhenCompactAndDetailedViewsShareACell() {
        val html = """
            <table id="timetable">
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr><th>第1-2节<br>08:30-09:55</th><td></td><td></td><td>
                <div id="slot-3-1">
                  复变函数<br>17(周)<br>C-201<br>---------------------<br>
                  数字电路逻辑<br>1-16(周)<br>C-202
                </div>
                <div id="slot-3-2">
                  复变函数<br>教师甲<br>17(周)[01-02节]<br>【教学楼】<br>C-201<br>
                  ---------------------<br>
                  数字电路逻辑<br>教师乙<br>1-16(周)[01-02节]<br>【教学楼】<br>C-202
                </div>
                <div id="slot-3-4"></div>
              </td></tr>
            </table>
        """.trimIndent()
        val courses = requireNotNull(JwxtHtml.parseTimetable(html)).courses
        assertEquals(2, courses.size)
        val week17 = courses.single { course -> course.weeks.any { 17 in it.start..it.end } }
        assertEquals("复变函数", week17.name)
        assertEquals("教师甲", week17.teacher)
        assertEquals("C-201", week17.room)
        assertEquals(3, week17.weekday)
        assertEquals(1, week17.startPeriod)
        val week16 = courses.single { course -> course.weeks.any { 16 in it.start..it.end } }
        assertEquals("数字电路逻辑", week16.name)
        assertEquals("教师乙", week16.teacher)
        assertEquals("C-202", week16.room)
    }

    @Test
    fun extractsExamRowsFromDataList() {
        val html = """
            <table id="dataList">
              <tr><th>课程名称</th><th>考试时间</th><th>考场</th></tr>
              <tr><td>高等数学</td><td>2027-01-05 08:30-10:30</td><td>A-101</td></tr>
            </table>
        """.trimIndent()
        val rows = JwxtHtml.extractExamRows(html)
        assertEquals(2, rows.size)
        assertEquals("高等数学", rows[1][0])
        assertEquals("A-101", rows[1][2])
    }
}
