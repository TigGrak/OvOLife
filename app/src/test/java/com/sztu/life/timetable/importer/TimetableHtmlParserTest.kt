package com.sztu.life.timetable.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableHtmlParserTest {

    private val html = """
        <html><body>
        <table>
          <tr><td>节次</td><td>周一</td><td>周二</td><td>周三</td><td>周四</td><td>周五</td></tr>
          <tr>
            <td>1-2</td>
            <td>高等数学<br>陈立<br>C-5 101<br>1-16周</td>
            <td></td><td></td><td></td><td></td>
          </tr>
          <tr>
            <td>3-4</td>
            <td></td>
            <td>大学英语<br>林晓<br>B-2 305<br>1-16周(单)</td>
            <td></td><td></td><td></td>
          </tr>
          <tr>
            <td>5-6</td>
            <td></td><td></td>
            <td>程序设计基础<br>周屿<br>C-5 402<br>3-15周</td>
            <td></td><td></td>
          </tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun parsesTableIntoCourses() {
        val result = TimetableHtmlParser.parse(html, term = "2026 秋季学期", firstMonday = "2026-09-07")
        assertTrue(result.isSuccess)
        val timetable = result.getOrThrow()
        assertEquals(3, timetable.courses.size)

        val math = timetable.courses.first { it.name == "高等数学" }
        assertEquals(1, math.weekday)
        assertEquals(1, math.startPeriod)
        assertEquals(2, math.endPeriod)
        assertEquals("C-5 101", math.room)
        assertEquals("陈立", math.teacher)
        assertEquals(1, math.weeks.first().start)
        assertEquals(16, math.weeks.first().end)

        val english = timetable.courses.first { it.name == "大学英语" }
        assertEquals(2, english.weekday)
        assertTrue(english.weeks.all { it.start % 2 == 1 })
    }

    @Test
    fun rejectsNonTimetablePage() {
        val result = TimetableHtmlParser.parse("<html><body><p>登录</p></body></html>")
        assertTrue(result.isFailure)
    }

    @Test
    fun parsesRealJwxtCellOrderWithRoomAfterWeekLine() {
        val real = """
            <html><body><table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>第1-2节</td>
                <td>高等数学<br>陈立<br>[1-2节] 1-16(周)<br>C-5 101</td>
                <td>大学英语<br>林晓<br>[1-2节] 1-16(周)<br>B-2 305</td>
                <td></td>
              </tr>
              <tr>
                <td>第5-6节</td>
                <td>程序设计基础<br>周屿<br>[5-6节] 2-14(周)<br>C-5 402<br>---<br>数据结构<br>周屿<br>[7-8节] 2-14(周)<br>C-5 403</td>
                <td></td><td></td>
              </tr>
            </table></body></html>
        """.trimIndent()
        val timetable = TimetableHtmlParser.parse(real, term = "2026-2027-1", firstMonday = "2026-08-31").getOrThrow()
        val math = timetable.courses.first { it.name == "高等数学" }
        assertEquals("C-5 101", math.room)
        assertEquals("陈立", math.teacher)
        val data = timetable.courses.first { it.name == "数据结构" }
        assertEquals("C-5 403", data.room)
        assertEquals(7, data.startPeriod)
        assertEquals(8, data.endPeriod)
    }

    @Test
    fun doesNotTreatCourseNameWithOddEvenCharacterAsWeeklyFilter() {
        val html = """
            <html><body><table>
              <tr><td>节次</td><td>周一</td><td>周二</td><td>周三</td></tr>
              <tr><td>1-2</td><td>单片机原理<br>王老师<br>A-1<br>1-16周</td><td></td><td></td></tr>
              <tr><td>3-4</td><td></td><td></td><td></td></tr>
            </table></body></html>
        """.trimIndent()
        val timetable = TimetableHtmlParser.parse(html).getOrThrow()
        val course = timetable.courses.single()
        assertEquals(1, course.weeks.size)
        assertEquals(1, course.weeks.first().start)
        assertEquals(16, course.weeks.first().end)
    }

    @Test
    fun splitsDisjointPeriodsIntoSeparateCourses() {
        val html = """
            <html><body><table>
              <tr><td>节次</td><td>周一</td><td>周二</td><td>周三</td></tr>
              <tr><td>1-2,7-8</td><td>实验课<br>李老师<br>[1-2,7-8节] 1-16周<br>LAB-1</td><td></td><td></td></tr>
              <tr><td>3-4</td><td></td><td></td><td></td></tr>
            </table></body></html>
        """.trimIndent()
        val timetable = TimetableHtmlParser.parse(html).getOrThrow()
        assertEquals(listOf(1, 7), timetable.courses.map { it.startPeriod }.sorted())
    }

    @Test
    fun prefersClassroomAfterBracketedBuilding() {
        val real = """
            <html><body><table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>第1-2节</td>
                <td>高等数学<br>陈立<br>[1-2节] 1-16(周)<br>【C-5公共教学楼】<br>C-5-226<br>备注：<br>(课堂讲授:72)</td>
                <td></td><td></td>
              </tr>
              <tr><td>第3-4节</td><td></td><td></td><td></td></tr>
            </table></body></html>
        """.trimIndent()
        val course = TimetableHtmlParser.parse(real, term = "2026-2027-1").getOrThrow()
            .courses
            .single()
        assertEquals("C-5-226", course.room)
        assertTrue("【" !in course.room && "】" !in course.room)
    }
}
