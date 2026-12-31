package com.sztu.life.timetable.model

import kotlinx.serialization.Serializable

/** Inclusive week range, 1-based. */
@Serializable
data class WeekRange(
    val start: Int,
    val end: Int,
) {
    fun contains(week: Int): Boolean = week in start..end
}

@Serializable
data class CoursePlanDetails(
    val code: String = "",
    val department: String = "",
    val credits: String = "",
    val attribute: String = "",
)

@Serializable
data class Course(
    val id: String,
    val name: String,
    val teacher: String,
    val room: String,
    /** ISO weekday: Monday = 1 … Sunday = 7. */
    val weekday: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: List<WeekRange>,
    val colorIndex: Int,
    val sourceLabel: String = "",
    val exam: Boolean = false,
    val examStartMinute: Int? = null,
    val examEndMinute: Int? = null,
    val examDate: String? = null,
    val planDetails: CoursePlanDetails? = null,
    val selectionCourseCode: String = "",
    val selectionCourseAttribute: String = "",
    val selectionCourseCredits: String = "",
) {
    fun compatiblePlanDetails(details: CoursePlanDetails? = planDetails): CoursePlanDetails? =
        details?.takeIf { selectionCourseCode.isBlank() || selectionCourseCode.trim().equals(it.code.trim(), ignoreCase = true) }

    fun activeIn(week: Int): Boolean = weeks.any { it.contains(week) }

    fun weeksLabel(): String {
        if (weeks.isEmpty()) return "周次待定"
        return weeks.sortedBy { it.start }.joinToString(",") { range ->
            if (range.start == range.end) "${range.start}" else "${range.start}-${range.end}"
        } + "周"
    }
}

@Serializable
data class Timetable(
    val term: String = "",
    val firstMonday: String = "",
    val courses: List<Course> = emptyList(),
    val revision: Int = 0,
    val updatedAt: Long = 0L,
    val accountScope: String = "",
) {
    val isEmpty: Boolean get() = courses.isEmpty()
}
