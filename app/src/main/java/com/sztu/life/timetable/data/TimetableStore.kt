package com.sztu.life.timetable.data

import android.content.Context
import com.sztu.life.timetable.model.Timetable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.datetime.LocalDate

/** JSON-backed timetable storage. One snapshot, no partial writes. */
class TimetableStore(context: Context) {
    private val appContext = context.applicationContext

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val _timetable = MutableStateFlow(read())
    val timetable: StateFlow<Timetable> = _timetable.asStateFlow()

    fun save(value: Timetable) {
        val before = _timetable.value
        val stamped = normalizeTerm(value).copy(
            revision = value.revision + 1,
            updatedAt = System.currentTimeMillis(),
        )
        prefs.edit().putString(KEY_TIMETABLE, json.encodeToString(Timetable.serializer(), stamped)).apply()
        _timetable.value = stamped
        val changes = runCatching { TimetableDiff.compute(before, stamped) }.getOrDefault(TimetableChanges())
        if (changes.hasAny) {
            runCatching {
                com.ovolife.app.templateApp.services.pendingTimetableChanges.value = changes
            }
        }
        com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(appContext)
    }

    fun clear() {
        prefs.edit().remove(KEY_TIMETABLE).apply()
        _timetable.value = Timetable()
        com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(appContext)
    }

    fun reload() {
        _timetable.value = read()
    }

    private fun read(): Timetable {
        val raw = prefs.getString(KEY_TIMETABLE, null) ?: return Timetable()
        val decoded = runCatching { json.decodeFromString(Timetable.serializer(), raw) }.getOrDefault(Timetable())
        return normalizeTerm(decoded)
    }

    private fun normalizeTerm(value: Timetable): Timetable {
        if (value.firstMonday.isBlank()) return value
        val date = runCatching { LocalDate.parse(value.firstMonday) }.getOrNull() ?: return value
        val year = date.year
        val expected = when {
            date.monthNumber == 1 -> "${year - 1}-$year-1"
            date.monthNumber >= 8 -> "$year-${year + 1}-1"
            else -> "${year - 1}-$year-2"
        }
        return if (value.term == expected) value else value.copy(term = expected)
    }

    private companion object {
        const val PREFS = "sztu_timetable"
        const val KEY_TIMETABLE = "snapshot"
    }
}



