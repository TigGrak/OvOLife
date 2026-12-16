package com.sztu.life.timetable.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SztuTimetableTablesParserTest {

    private val rows = listOf(
        listOf("节次", "星期一", "星期二", "星期三", "星期四", "星期五"),
        listOf(
            "第1-2节",
            "高等数学\n陈立\n[1-2节] 1-16(周)\nC-5 101",
            "",
            "",
            "",
            "",
        ),
        listOf(
            "第3-4节",
            "",
            "大学英语\n林晓\n[3-4节] 1-15(周)\nB-2 305",
            "",
            "",
            "",
        ),
        listOf(
            "第5-6节\n第7-8节",
            "",
            "",
            "程序设计基础\n周屿\n[5-6节] 2-14(周)\nC-5 402\n---\n数据结构\n周屿\n[7-8节] 2-14(周)\nC-5 403",
            "",
            "",
        ),
    )

    @Test
    fun parsesJwxtRows() {
        val timetable = SztuTimetableTablesParser.parse(rows, term = "2026-2027-1")
        assertNotNull(timetable)
        val courses = timetable!!.courses
        assertEquals(4, courses.size)

        val math = courses.first { it.name == "高等数学" }
        assertEquals(1, math.weekday)
        assertEquals(1, math.startPeriod)
        assertEquals(2, math.endPeriod)
        assertEquals("陈立", math.teacher)
        assertEquals("C-5 101", math.room)
        assertEquals(1, math.weeks.first().start)
        assertEquals(16, math.weeks.first().end)

        val design = courses.first { it.name == "程序设计基础" }
        assertEquals(3, design.weekday)
        assertEquals(5, design.startPeriod)
        assertEquals(6, design.endPeriod)

        val dataStructure = courses.first { it.name == "数据结构" }
        assertEquals(7, dataStructure.startPeriod)
        assertTrue(dataStructure.weeks.all { it.start >= 2 })
    }

    @Test
    fun returnsNullWithoutTableRows() {
        assertEquals(null, SztuTimetableTablesParser.parse(emptyList(), term = ""))
    }

    @Test
    fun parsesOddEvenWeeksAndDisjointPeriodSegments() {
        val rows = listOf(
            listOf("节次", "星期一", "星期二"),
            listOf(
                "第1-2节",
                "离散数学\n陈立\n[1-2,7-8节] 1-16(单周)\nC-101",
                "",
            ),
        )
        val timetable = SztuTimetableTablesParser.parse(rows, term = "2026-2027-1")
        assertNotNull(timetable)
        val courses = timetable!!.courses
        assertEquals(2, courses.size)
        assertEquals(listOf(1, 7), courses.map { it.startPeriod }.sorted())
        assertTrue(courses.all { course -> course.weeks.all { it.start % 2 == 1 } })
    }

    @Test
    fun semesterStartUsesWeekContainingSeptemberFirst() {
        assertEquals("2026-08-31", SztuTimetableTablesParser.semesterStart("2026-2027-1"))
        assertEquals("2027-03-01", SztuTimetableTablesParser.semesterStart("2026-2027-2"))
    }

    @Test
    fun prefersSpecificClassroomAfterBracketedBuilding() {
        val rows = listOf(
            listOf("节次", "星期一"),
            listOf(
                "第1-2节",
                "高等数学\n陈立\n[1-2节] 1-16(周)\n【C-5公共教学楼】\nC-5-226\n备注：\n(课堂讲授:72)",
            ),
        )
        val course = SztuTimetableTablesParser.parse(rows, term = "2026-2027-1")!!
            .courses
            .single()
        assertEquals("C-5-226", course.room)
        assertTrue("【" !in course.room && "】" !in course.room)
    }
}
