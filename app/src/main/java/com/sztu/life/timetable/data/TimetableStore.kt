package com.sztu.life.timetable.data

import android.content.Context
import com.sztu.life.notification.ReminderScheduler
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

    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == KEY_TIMETABLE) {
            val reloaded = read()
            if (reloaded != _timetable.value) _timetable.value = reloaded
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun close() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun save(value: Timetable) = synchronized(writeLock) {
        saveLocked(value)
    }

    // A clear or a newer import invalidates every outstanding network result, across stores.
    fun generation(): Long = synchronized(writeLock) { generation }

    fun saveIfCurrent(value: Timetable, expected: Long): Boolean = synchronized(writeLock) {
        if (generation != expected) return false
        saveLocked(value)
        true
    }

    private fun saveLocked(value: Timetable) {
        val before = read()
        generation++
        val incoming = normalizeTerm(TimetableMerge.normalizeImportMetadata(value))
        val merged = TimetableMerge.mergeExams(before, TimetableMerge.retainCourseIds(before, incoming))
        val stamped = merged.copy(
            revision = TimetableCodec.nextRevision(before.revision, value.revision),
            updatedAt = System.currentTimeMillis(),
        )
        val previousRaw = prefs.getString(KEY_TIMETABLE, null)
        ReminderScheduler.save(appContext) {
            check(prefs.edit().apply {
                if (previousRaw != null) putString(KEY_BACKUP, previousRaw)
                putString(KEY_TIMETABLE, json.encodeToString(Timetable.serializer(), stamped))
            }.commit())
        }
        _timetable.value = stamped
        val changes = runCatching { TimetableDiff.compute(before, stamped) }.getOrDefault(TimetableChanges())
        if (changes.hasAny) {
            runCatching {
                com.ovolife.app.templateApp.services.pendingTimetableChanges.value = changes
            }
        }
        runCatching { com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(appContext) }
    }

    fun clear() = synchronized(writeLock) {
        generation++
        ReminderScheduler.save(appContext) {
            check(prefs.edit().remove(KEY_TIMETABLE).remove(KEY_BACKUP).commit())
        }
        _timetable.value = Timetable()
        runCatching { com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(appContext) }
        Unit
    }

    fun reload() {
        _timetable.value = read()
    }

    private fun read(): Timetable {
        val raw = prefs.getString(KEY_TIMETABLE, null)
        val backup = prefs.getString(KEY_BACKUP, null)
        if (raw == null && backup == null) return Timetable()
        val decoded = TimetableCodec.decode(raw, backup, json) ?: return Timetable()
        return normalizeTerm(decoded)
    }

    private fun normalizeTerm(value: Timetable): Timetable {
        if (Regex("20\\d{2}-20\\d{2}-[12]").matches(value.term) || value.firstMonday.isBlank()) return value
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
        val writeLock = Any()
        var generation = 0L
        const val PREFS = "sztu_timetable"
        const val KEY_TIMETABLE = "snapshot"
        const val KEY_BACKUP = "snapshot_backup"
    }
}
