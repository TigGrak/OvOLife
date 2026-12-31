package com.sztu.life.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.PersonalScheduleStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.PersonalEvent
import com.sztu.life.timetable.domain.ScheduleTime
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Timetable
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Run only on a disposable emulator. System delivery is checked outside instrumentation. */
class ReminderDeliveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val args = InstrumentationRegistry.getArguments()

    private fun requireFixture() {
        assumeTrue(args.getString("synthetic_fixture") == "true")
        assumeTrue(android.os.Build.FINGERPRINT.contains("generic") || android.os.Build.MODEL.contains("sdk"))
    }

    @Test
    fun expandedLiveUpdateShowsRoomWithoutExposingItInThePublicVersion() {
        requireFixture()
        val now = System.currentTimeMillis()
        val item = com.sztu.life.timetable.domain.ScheduleItem(
            "Live fixture", WeekMath.today(), ScheduleTime(540, 600), note = "Bring notes", room = "Room A101",
        )
        val reminder = PlannedReminder(item, now, now + 600_000, "test", "live-room-fixture", now + 3_600_000)
        val manager = context.getSystemService(NotificationManager::class.java)
        ClassReminderNotifier.ensureChannel(context)
        try {
            assertTrue(ClassReminderNotifier.notify(context, reminder, live = true, silent = true, "test", now))
            val posted = requireNotNull((1..20).firstNotNullOfOrNull {
                manager.activeNotifications.firstOrNull { it.tag == reminder.notificationTag }?.notification
                    ?: run { SystemClock.sleep(50); null }
            })
            assertEquals("09:00–10:00\nRoom A101\nBring notes", posted.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
            assertNull(requireNotNull(posted.publicVersion).extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            assertNull(posted.extras.getCharSequence(Notification.EXTRA_TEXT))
        } finally {
            ClassReminderNotifier.cancel(context, reminder.notificationTag)
        }
    }

    @Test
    fun ordinaryAndLiveNotificationsLabelEstimatedExamTime() {
        requireFixture()
        val now = System.currentTimeMillis()
        val course = com.sztu.life.timetable.model.Course("estimate", "Exam fixture", "", "", 1, 1, 2, emptyList(), 0, exam = true)
        val item = com.sztu.life.timetable.domain.ScheduleItem(
            course.name, WeekMath.today(), ScheduleTime(540, 600), course = course,
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        ClassReminderNotifier.ensureChannel(context)
        for (live in listOf(false, true)) {
            val reminder = PlannedReminder(item, now, now + 600_000, "test", "estimate-fixture-$live", now + 3_600_000)
            try {
                assertTrue(ClassReminderNotifier.notify(context, reminder, live, silent = true, "test", now))
                val posted = requireNotNull((1..20).firstNotNullOfOrNull {
                    manager.activeNotifications.firstOrNull { it.tag == reminder.notificationTag }?.notification
                        ?: run { SystemClock.sleep(50); null }
                })
                val expected = context.getString(com.ovolife.app.R.string.exam_estimated_time, if (live) "09:00–10:00" else "09:00")
                val key = if (live) Notification.EXTRA_BIG_TEXT else Notification.EXTRA_TITLE
                assertTrue(posted.extras.getCharSequence(key).toString().contains(expected))
            } finally {
                ClassReminderNotifier.cancel(context, reminder.notificationTag)
            }
        }
    }

    @Test
    fun unchangedWakeKeepsItsTicketAndForcedRearmReplacesIt() {
        seedFutureReminder()
        val prefs = context.getSharedPreferences("sztu_reminders", 0)
        val first = requireNotNull(prefs.getString("wake", null))
        assertTrue(ReminderScheduler.reschedule(context))
        assertEquals(first, prefs.getString("wake", null))
        assertTrue(ReminderScheduler.reschedule(context, forceRearm = true))
        org.junit.Assert.assertNotEquals(first, prefs.getString("wake", null))
    }

    @Test
    fun seedFutureReminder() = runBlocking {
        requireFixture()
        assertEquals(0, ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS))
        val today = WeekMath.today()
        val now = WeekMath.now()
        val currentMinute = now.hour * 60 + now.minute
        val figure = currentMinute + (args.getString("delay_minutes")?.toIntOrNull() ?: 1)
        val startMinute = figure + 5
        val date = today.plus(startMinute / 1440, DateTimeUnit.DAY)
        val start = startMinute % 1440
        assumeTrue(start < 1439 && figure / 1440 == startMinute / 1440)
        TimetableStore(context).useForFixture { it.save(Timetable(
            term = "fixture", firstMonday = WeekMath.weekStart(today).toString(), accountScope = "synthetic-only",
        )) }
        FeaturePreferencesStore(context).let {
            try { it.update { prev -> prev.copy(notificationsEnabled = true, reminderMinutes = 5) } } finally { it.close() }
        }
        val event = PersonalEvent("system-fixture", "Synthetic system reminder", date.toString(),
            ScheduleTime(start, (start + 10).coerceAtMost(1439)), "private test note", "Test room")
        val secondEvent = event.copy(id = "second-fixture", name = "Synthetic second reminder")
        assertTrue(PersonalScheduleStore(context).update { it.copy(events = listOf(event, secondEvent)) })
        if (args.getString("shorten_lead") == "true") {
            val prefs = FeaturePreferencesStore(context)
            try {
                prefs.update { it.copy(reminderMinutes = 15) }
                SystemClock.sleep(500)
                val manager = context.getSystemService(NotificationManager::class.java)
                assertEquals(2, manager.activeNotifications.count { it.tag?.startsWith("schedule:") == true })
                prefs.update { it.copy(reminderMinutes = 5) }
                SystemClock.sleep(500)
                assertTrue(manager.activeNotifications.none { it.tag?.startsWith("schedule:") == true })
                assertTrue("Missing replacement alarm", context.getSharedPreferences("sztu_reminders", 0).contains("wake"))
            } finally { prefs.close() }
        }
        if (args.getString("backup_only") == "true") {
            val jobs = context.getSystemService(android.app.job.JobScheduler::class.java)
            assertEquals(1, jobs.allPendingJobs.count { it.service.className == ReminderBackupJob::class.java.name })
            // Remove both alarm intents on the isolated fixture to exercise real JobScheduler delivery.
            val wake = requireNotNull(context.getSharedPreferences("sztu_reminders", 0).getString("wake", null))
            val ticket = kotlinx.serialization.json.Json.decodeFromString<ReminderWake>(wake).ticket
            val intent = Intent(context, ClassReminderReceiver::class.java)
                .setAction(ReminderScheduler.ACTION_CLASS_REMINDER)
                .setData(Uri.parse("sztu-reminder://$ticket"))
            for (code in 0..1) {
                val pending = requireNotNull(android.app.PendingIntent.getBroadcast(context, code, intent,
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_NO_CREATE))
                context.getSystemService(android.app.AlarmManager::class.java).cancel(pending)
            }
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(manager.activeNotifications.none {
            it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.contains(event.name) == true
        })
    }

    @Test
    fun seedInterruptedSave() {
        requireFixture()
        if (args.getString("expect_inexact") == "true") {
            assertEquals(false, ReminderAlarmPolicy.canScheduleExact(context))
        }
        val today = WeekMath.today()
        val now = WeekMath.now()
        val absolute = now.hour * 60 + now.minute + 3
        val date = today.plus(absolute / 1440, DateTimeUnit.DAY)
        val start = absolute % 1440
        assumeTrue(start < 1430)
        TimetableStore(context).useForFixture { it.save(Timetable(
            term = "fixture", firstMonday = WeekMath.weekStart(today).toString(), accountScope = "synthetic-only",
        )) }
        FeaturePreferencesStore(context).let {
            try { it.update { prev -> prev.copy(notificationsEnabled = true, reminderMinutes = 5) } } finally { it.close() }
        }
        val event = PersonalEvent("interrupted-fixture", "Synthetic interrupted save", date.toString(),
            ScheduleTime(start, start + 10))
        val snapshot = com.sztu.life.timetable.domain.PersonalSchedule(events = listOf(event))
        val file = android.util.AtomicFile(java.io.File(context.filesDir, "personal_schedule.json"))
        val interruption = IllegalStateException("synthetic interruption after disk commit")
        val error = runCatching {
            ReminderScheduler.save(context) {
                val output = file.startWrite()
                output.write(kotlinx.serialization.json.Json.encodeToString(snapshot).toByteArray())
                file.finishWrite(output)
                throw interruption
            }
        }.exceptionOrNull()
        assertEquals(interruption, error)
        assertTrue(context.getSharedPreferences("sztu_reminders", 0).getBoolean("dirty", false))
    }

    @Test
    fun reconcileDeliveredFixture() = runBlocking {
        requireFixture()
        val manager = context.getSystemService(NotificationManager::class.java)
        val store = PersonalScheduleStore(context)
        fun shown(name: String) = manager.activeNotifications.singleOrNull {
            val extras = it.notification.extras
            (extras.getCharSequence(Notification.EXTRA_TITLE_BIG) ?: extras.getCharSequence(Notification.EXTRA_TITLE))
                ?.contains(name) == true
        }
        fun await(check: () -> Boolean) {
            repeat(30) {
                if (check()) return
                SystemClock.sleep(100)
            }
            assertTrue(check())
        }
        val ordinary = requireNotNull(shown("Synthetic system reminder"))
        val live = requireNotNull(shown("Synthetic second reminder"))
        if (args.getString("expect_unpromoted") == "true" && android.os.Build.VERSION.SDK_INT >= 36) {
            assertEquals(0, live.notification.flags and Notification.FLAG_PROMOTED_ONGOING)
        }
        if (android.os.Build.VERSION.SDK_INT >= 36 &&
            live.notification.flags and Notification.FLAG_PROMOTED_ONGOING != 0
        ) {
            val extras = live.notification.extras
            assertEquals("Synthetic second reminder", extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("Synthetic second reminder", extras.getCharSequence(Notification.EXTRA_TITLE_BIG).toString())
            val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().lines()
            assertEquals(store.state.value.events.single { it.id == "second-fixture" }.time.label(), body[0])
            assertTrue(body[1].contains("private test note"))
        }
        val secondId = live.tag.removePrefix("schedule:")
        val selected = "system-fixture"
        assertTrue(store.update { snapshot -> snapshot.copy(events = snapshot.events.map {
            if (it.id == selected) it.copy(room = "Changed synthetic room", note = "Changed synthetic note") else it
        }) })
        await {
            val updated = shown("Synthetic system reminder")
            updated?.tag == ordinary.tag && (updated.notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: updated.notification.extras.getCharSequence(Notification.EXTRA_TEXT))
                .toString().contains(if (updated.notification.extras.containsKey(Notification.EXTRA_TITLE_BIG))
                    "Changed synthetic note" else "Changed synthetic room")
        }
        assertEquals(ordinary.id, shown("Synthetic system reminder")?.id)
        val current = requireNotNull(shown("Synthetic second reminder"))
        assertEquals(live.key, current.key)
        (current.notification.actions?.singleOrNull()?.actionIntent ?: current.notification.deleteIntent).send()
        await { shown("Synthetic second reminder") == null }
        ReminderScheduler.reschedule(context)
        assertNull(shown("Synthetic second reminder"))
        assertTrue(store.update { snapshot -> snapshot.copy(events = snapshot.events.map {
            if (it.id == "second-fixture") it.copy(time = it.time.copy(start = it.time.start - 1)) else it
        }) })
        await { shown("Synthetic second reminder")?.tag == live.tag }
        val rescheduled = requireNotNull(shown("Synthetic second reminder"))
        assertTrue(rescheduled.postTime > current.postTime)
        (rescheduled.notification.actions?.singleOrNull()?.actionIntent ?: rescheduled.notification.deleteIntent).send()
        await { shown("Synthetic second reminder") == null }
        val stale = context.getSharedPreferences("sztu_reminders", 0).getString("wake", null)
            ?.let { kotlinx.serialization.json.Json.decodeFromString<ReminderWake>(it) }
        assertTrue(store.update { snapshot -> snapshot.copy(events = snapshot.events.filterNot { it.id == selected }) })
        await { shown("Synthetic system reminder") == null }
        stale?.let {
            ReminderScheduler.receive(context, Intent(ReminderScheduler.ACTION_CLASS_REMINDER)
                .setData(Uri.parse("sztu-reminder://${it.ticket}")))
        }
        assertNull(shown("Synthetic system reminder"))
        assertNull(shown("Synthetic second reminder"))
        assertTrue(context.getSharedPreferences("sztu_reminders", 0)
            .getString("delivery:$secondId", "").orEmpty().contains("dismissed"))
    }

    private fun TimetableStore.useForFixture(write: (TimetableStore) -> Unit) {
        try { write(this) } finally { close() }
    }
}
