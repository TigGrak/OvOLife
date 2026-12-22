package com.sztu.life.timetable.data

import com.sztu.life.SnapshotCodec
import android.content.Context
import android.util.AtomicFile
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.timetable.domain.PersonalSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException

/** Independent of the imported snapshot; refresh and course change detection never write here. */
class PersonalScheduleStore(context: Context) {
    private val app = context.applicationContext
    private val _state = MutableStateFlow(snapshot(app))
    val state = _state.asStateFlow()

    suspend fun update(transform: (PersonalSchedule) -> PersonalSchedule): Boolean =
        withContext(Dispatchers.IO) {
            synchronized(ReminderScheduler) {
                runCatching {
                    val file = file(app)
                    val current = read(file)
                    val next = transform(current)
                    if (next != current) ReminderScheduler.save(app) {
                        val bytes = SnapshotCodec.encode(json.encodeToString(PersonalSchedule.serializer(), next))
                        val output = file.startWrite()
                        try {
                            output.write(bytes)
                            file.finishWrite(output)
                        } catch (error: Exception) {
                            file.failWrite(output)
                            throw error
                        }
                        // Verify the persisted content before reporting success.
                        check(read(file) == next)
                    }
                    _state.value = next
                    true
                }.getOrDefault(false)
            }
        }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private fun file(context: Context): AtomicFile =
            AtomicFile(File(context.filesDir, "personal_schedule.json"))

        private fun read(file: AtomicFile): PersonalSchedule {
            val raw = try {
                file.readFully()
            } catch (missing: FileNotFoundException) {
                if (file.baseFile.exists()) throw missing
                return PersonalSchedule()
            }
            val state = json.decodeFromString(PersonalSchedule.serializer(), SnapshotCodec.decode(raw))
            check(state.version == 1)
            return state
        }

        internal fun snapshot(context: Context): PersonalSchedule = synchronized(ReminderScheduler) {
            // Keep unreadable/unsupported data intact: update() performs a strict read.
            runCatching { read(file(context.applicationContext)) }.getOrDefault(PersonalSchedule())
        }
    }
}
