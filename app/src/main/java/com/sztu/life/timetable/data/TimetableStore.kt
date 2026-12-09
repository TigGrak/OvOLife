package com.sztu.life.timetable.data

import android.content.Context
import com.sztu.life.timetable.model.Timetable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/** JSON-backed timetable storage. One snapshot, no partial writes. */
class TimetableStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val _timetable = MutableStateFlow(read())
    val timetable: StateFlow<Timetable> = _timetable.asStateFlow()

    fun save(value: Timetable) {
        val stamped = value.copy(
            revision = value.revision + 1,
            updatedAt = System.currentTimeMillis(),
        )
        prefs.edit().putString(KEY_TIMETABLE, json.encodeToString(Timetable.serializer(), stamped)).apply()
        _timetable.value = stamped
    }

    fun clear() {
        prefs.edit().remove(KEY_TIMETABLE).apply()
        _timetable.value = Timetable()
    }

    fun reload() {
        _timetable.value = read()
    }

    private fun read(): Timetable {
        val raw = prefs.getString(KEY_TIMETABLE, null) ?: return Timetable()
        return runCatching { json.decodeFromString(Timetable.serializer(), raw) }.getOrDefault(Timetable())
    }

    private companion object {
        const val PREFS = "sztu_timetable"
        const val KEY_TIMETABLE = "snapshot"
    }
}
