package com.sztu.life.timetable.data

import android.content.Context
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.widget.requestTimetableWidgetRefresh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.datetime.LocalDate

internal data class TimetableSave(
    val before: Timetable,
    val saved: Timetable,
    val changes: TimetableChanges,
)

/** JSON-backed timetable storage. One snapshot, no partial writes. */
class TimetableStore(context: Context) {
    private val appContext = context.applicationContext

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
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

    fun save(value: Timetable, planRead: Boolean = false, selectionsRead: Boolean = false) {
        synchronized(writeLock) { saveLocked(value, planRead = planRead, selectionsRead = selectionsRead) }
        requestTimetableWidgetRefresh(appContext)
    }

    // A clear or a newer import invalidates every outstanding network result, across stores.
    fun generation(): Long = synchronized(writeLock) { generation }

    internal fun saveIfCurrent(
        value: Timetable, expected: Long, examsConfirmed: Boolean = false, planRead: Boolean = false,
        selectionsRead: Boolean = false,
    ): TimetableSave? {
        val saved = synchronized(writeLock) {
            if (generation != expected) return null
            saveLocked(value, examsConfirmed, planRead, selectionsRead)
        }
        requestTimetableWidgetRefresh(appContext)
        return saved
    }

    private fun saveLocked(
        value: Timetable, examsConfirmed: Boolean = false, planRead: Boolean = false, selectionsRead: Boolean = false,
    ): TimetableSave {
        val previousRaw = prefs.getString(KEY_TIMETABLE, null)
        val previous = previousRaw?.let(::decodeMain)
        val before = previous ?: readBackup()
        generation++
        val incoming = normalizeTerm(value)
        val merged = TimetableMerge.mergeExams(before, TimetableMerge.retainCourseIds(before, incoming), examsConfirmed)
        val withDetails = if (planRead) merged else TimetableMerge.retainPlanDetails(before, merged)
        val withSelections = if (selectionsRead) withDetails else TimetableMerge.retainSelectionCodes(before, withDetails)
        val stamped = withSelections.copy(
            revision = TimetableCodec.nextRevision(before.revision, value.revision),
            updatedAt = System.currentTimeMillis(),
        )
        val encoded = TimetableCodec.encode(stamped, json)
        ReminderScheduler.save(appContext) {
            // Preferences listeners and reminder reconciliation can see the new bytes as soon as
            // commit begins. Reuse the exact snapshot that produced those bytes.
            lastDecoded = DecodedSnapshot(encoded, stamped)
            check(prefs.edit().apply {
                if (previous != null) putString(KEY_BACKUP, previousRaw)
                putString(KEY_TIMETABLE, encoded)
            }.commit())
        }
        _timetable.value = stamped
        val changes = runCatching { TimetableDiff.compute(before, stamped) }.getOrDefault(TimetableChanges())
        if (changes.hasAny) {
            runCatching {
                com.ovolife.app.templateApp.services.pendingTimetableChanges.value = changes
            }
        }
        return TimetableSave(before, stamped, changes)
    }

    fun clear() {
        synchronized(writeLock) {
            generation++
            ScheduleResolver.invalidateCache()
            ReminderScheduler.save(appContext) {
                lastDecoded = null
                check(prefs.edit().remove(KEY_TIMETABLE).remove(KEY_BACKUP).commit())
            }
            _timetable.value = Timetable()
        }
        requestTimetableWidgetRefresh(appContext)
    }

    fun reload() {
        _timetable.value = read()
    }

    private fun read(): Timetable {
        val raw = prefs.getString(KEY_TIMETABLE, null)
        return raw?.let(::decodeMain) ?: readBackup()
    }

    private fun decodeMain(raw: String): Timetable? {
        lastDecoded?.takeIf { it.raw == raw }?.let { return it.value }
        return TimetableCodec.decodeOrNull(raw, json)?.let(::normalizeTerm)?.also {
            lastDecoded = DecodedSnapshot(raw, it)
        }
    }

    private fun readBackup(): Timetable = prefs.getString(KEY_BACKUP, null)
        ?.let { TimetableCodec.decodeOrNull(it, json) }?.let(::normalizeTerm) ?: Timetable()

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
        data class DecodedSnapshot(val raw: String, val value: Timetable)
        @Volatile var lastDecoded: DecodedSnapshot? = null
        val writeLock = Any()
        var generation = 0L
        const val PREFS = "sztu_timetable"
        const val KEY_TIMETABLE = "snapshot"
        const val KEY_BACKUP = "snapshot_backup"
    }
}
