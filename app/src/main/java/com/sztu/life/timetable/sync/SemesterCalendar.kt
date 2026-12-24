package com.sztu.life.timetable.sync

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class SemesterInfo(
    val id: String,
    val name: String,
    val firstMonday: LocalDate,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val weeks: Int,
)

@Serializable
private data class SemesterFile(
    val schemaVersion: Int = -1,
    val semesters: List<SemesterDto> = emptyList(),
)

@Serializable
private data class SemesterDto(
    val id: String = "",
    val name: String = "",
    val firstMonday: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val weeks: Int = 0,
)

/** Validates the semesters.json contract before the client trusts it. */
object SemesterCalendar {
    internal data class ResolvedResponse(val current: SemesterInfo?, val cacheResponse: Boolean)

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SemesterInfo>? {
        val file = runCatching { json.decodeFromString(SemesterFile.serializer(), body) }.getOrNull()
            ?: return null
        if (file.schemaVersion != 1) return null
        val result = mutableListOf<SemesterInfo>()
        for (item in file.semesters) {
            val firstMonday = date(item.firstMonday) ?: return null
            if (firstMonday.dayOfWeek != DayOfWeek.MONDAY) return null
            val start = date(item.startDate) ?: return null
            val end = date(item.endDate) ?: return null
            if (item.weeks <= 0 || start > end) return null
            if (end != firstMonday.plus(item.weeks * 7 - 1, DateTimeUnit.DAY)) return null
            if (item.id.isBlank() || item.name.isBlank()) return null
            result += SemesterInfo(item.id, item.name, firstMonday, start, end, item.weeks)
        }
        return result
    }

    fun current(body: String, today: LocalDate): SemesterInfo? =
        parse(body)?.firstOrNull { today >= it.startDate && today <= it.endDate }

    internal fun resolveResponse(body: String?, cached: String?, today: LocalDate): ResolvedResponse {
        val calendars = body?.let(::parse)?.takeIf { it.isNotEmpty() }
        if (calendars == null) return ResolvedResponse(cached?.let { current(it, today) }, cacheResponse = false)
        return ResolvedResponse(
            calendars.firstOrNull { today >= it.startDate && today <= it.endDate },
            cacheResponse = true,
        )
    }

    private fun date(value: String): LocalDate? =
        runCatching { LocalDate.parse(value.trim()) }.getOrNull()
}
