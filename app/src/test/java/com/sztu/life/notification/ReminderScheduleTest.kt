package com.sztu.life.notification

import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.domain.OccurrenceEdit
import com.sztu.life.timetable.domain.OccurrenceRef
import com.sztu.life.timetable.domain.PersonalEvent
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.ScheduleTime
import com.sztu.life.timetable.domain.ScheduleWindow
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.timetable.model.WeekRange
import com.sztu.life.widget.WidgetData
import java.time.ZonedDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderScheduleTest {
    private val monday = LocalDate.parse("2026-12-14")
    private val friday = LocalDate.parse("2026-12-18")
    private val sunday = LocalDate.parse("2026-12-20")
    private val nextMonday = LocalDate.parse("2026-12-21")
    private val prefs = FeaturePreferences(showWeekends = false, notificationsEnabled = true)
    private val a = Course("a", "Study", "teacher1", "A", 5, 1, 2, listOf(WeekRange(1, 2)), 0)
    private val b = a.copy(id = "b", teacher = "teacher2", room = "B")
    private val imported = Timetable("term", monday.toString(), listOf(a, b), accountScope = "synthetic-only")
    private val window = ScheduleWindow(monday, 2)
    private val ref = OccurrenceRef.school(a, ScheduleResolver.key(imported, window, 1, a),
        "default", friday, ScheduleResolver.originalTime(a))
    private val custom = PersonalEvent("custom-1", "Study", nextMonday.toString(),
        ScheduleTime(5, 40), "Event note", "C")
    private val edit = OccurrenceEdit(ref, sunday.toString(), ScheduleTime(600, 650),
        "Moved room", note = "Only this occurrence")
    private fun schedule(local: PersonalSchedule) = ReminderSchedule(imported, prefs, local, friday, TimeZone.UTC)

    @Test fun legacyExamNeedsAnOfficialDateAnchorAndOneWeek() {
        val exam = a.copy(exam = true, weekday = 1, weeks = listOf(WeekRange(1, 1)))
        val raw = Timetable(courses = listOf(exam))
        fun reminders(source: Timetable, local: PersonalSchedule = PersonalSchedule()) =
            ReminderSchedule(source, prefs, local, monday, TimeZone.UTC)

        assertTrue(reminders(raw).on(monday).isEmpty())
        assertTrue(reminders(raw).on(nextMonday).isEmpty())
        assertTrue(reminders(raw, PersonalSchedule(standaloneFirstMonday = monday.toString())).candidates(monday).isEmpty())
        val anchored = raw.copy(firstMonday = monday.toString())
        assertTrue(reminders(anchored).on(monday).single().timeEstimated)
        assertTrue(reminders(anchored).on(nextMonday).isEmpty())
        val ambiguous = anchored.copy(courses = listOf(exam.copy(weeks = listOf(WeekRange(1, 2)))))
        assertTrue(reminders(ambiguous).candidates(monday).isEmpty())
        val dated = raw.copy(courses = listOf(exam.copy(examDate = monday.toString(), examStartMinute = 540, examEndMinute = 600)))
        assertFalse(reminders(dated).on(monday).single().timeEstimated)
    }

    @Test
    fun movedOccurrenceUsesItsOwnTimeRoomAndNoteAndDropsOldAlarm() {
        val old = schedule(PersonalSchedule()).on(friday)
        assertEquals(2, old.map { it.token }.distinct().size)
        val local = PersonalSchedule(events = listOf(custom), occurrenceEdits = listOf(edit))
        val current = schedule(local)
        assertEquals(listOf("B"), current.on(friday).map { it.item.room })
        assertEquals(old.single { it.item.room == "B" }.token, current.on(friday).single().token)
        val moved = current.on(sunday).single()
        assertEquals("10:00", moved.label)
        assertEquals("Moved room", moved.item.room)
        assertEquals("Only this occurrence", moved.item.note)
        assertFalse(old.any { it.token == moved.token })
        assertEquals(old.single { it.item.room == "A" }.identity, moved.identity)
        assertEquals("", current.on(LocalDate.parse("2026-12-25")).single { it.item.room == "A" }.item.note)
        val personal = current.on(nextMonday).single()
        assertEquals("Event note", personal.item.note)
        assertEquals("custom-1", personal.item.eventId)
        assertTrue(personal.triggerAtMillis < java.time.Instant.parse("2026-12-21T00:00:00Z").toEpochMilli())
    }

    @Test
    fun sameDayNoteOrRoomChangeUpdatesPresentationNotAlarmKey() {
        val previous = schedule(PersonalSchedule()).on(friday).single { it.item.room == "A" }
        val changed = schedule(PersonalSchedule(occurrenceEdits = listOf(
            OccurrenceEdit(ref, room = "New", note = "Changed")
        ))).on(friday).single { it.item.room == "New" }
        assertEquals(previous.token, changed.token)
        assertEquals(previous.notificationTag, changed.notificationTag)
        assertNotEquals(previous.presentation, changed.presentation)
        assertTrue(schedule(PersonalSchedule(occurrenceEdits = listOf(
            OccurrenceEdit(ref, cancelled = true)
        ))).on(friday).none { it.token == previous.token })
    }

    @Test
    fun firstRealWakeBeyondTwoWeeks() {
        val later = imported.copy(courses = listOf(a.copy(weekday = 7, weeks = listOf(WeekRange(3, 3)))))
        val schedule = ReminderSchedule(later, prefs, PersonalSchedule(), monday, TimeZone.UTC)
        val now = java.time.Instant.parse("2026-12-14T00:00:00Z").toEpochMilli()
        val items = schedule.candidates(monday)
        assertEquals(1, items.size)
        assertEquals(LocalDate.parse("2027-01-03"), items.single().item.date)
        assertEquals(items.single().triggerAtMillis, nextAlertWake(items, now) { null })
        assertTrue(nextAlertWake(items, now) { null }!! > now + 14 * 86_400_000L)
    }

    @Test
    fun reimportedRoomAndTimeKeepIdentityWhenTheSourceMatchIsUnique() {
        val updated = a.copy(id = "changed-source-id", room = "New", startPeriod = 2)
        val refreshed = com.sztu.life.timetable.data.TimetableMerge.retainCourseIds(
            imported, imported.copy(courses = listOf(updated, b)),
        )
        val before = schedule(PersonalSchedule()).on(friday).single { it.item.course == a }
        val after = ReminderSchedule(refreshed, prefs, PersonalSchedule(), friday, TimeZone.UTC)
            .on(friday).single { it.item.room == "New" }
        assertEquals(before.identity, after.identity)
        assertNotEquals(before.token, after.token)
    }

    @Test
    fun reconcileAfterEditsAndDismissal() {
        val preferences = prefs.copy(reminderMinutes = 30)
        fun current(local: PersonalSchedule) =
            ReminderSchedule(imported, preferences, local, friday, TimeZone.UTC).on(friday).single { it.item.course == a }
        val original = current(PersonalSchedule(occurrenceEdits = listOf(OccurrenceEdit(ref, time = ScheduleTime(480, 540)))))
        val now = original.startsAtMillis - 20 * 60_000
        val old = Delivery(original.startsAtMillis, original.presentation, alerted = true)
        assertEquals(ReminderAction.ORDINARY, reminderAction(original, false, now, null, false, original.presentation))
        assertEquals(ReminderAction.NONE, reminderAction(original, false, now, old, false, original.presentation))
        val edit = OccurrenceEdit(ref, time = ScheduleTime(480, 540), room = "New")
        val room = current(PersonalSchedule(occurrenceEdits = listOf(edit)))
        assertEquals(ReminderAction.UPDATE, reminderAction(room, false, now, old, true, room.presentation))
        val moved = current(PersonalSchedule(occurrenceEdits = listOf(edit.copy(time = ScheduleTime(600, 660)))))
        assertEquals(ReminderAction.CANCEL, reminderAction(moved, false, now, old, true, moved.presentation))
        assertEquals(ReminderAction.START, reminderAction(room, true, now, old, true, room.presentation))
        assertEquals(ReminderAction.NONE, reminderAction(room, true, now, old.copy(dismissed = true), false, room.presentation))
        assertEquals(ReminderAction.UPDATE, reminderAction(room, true, room.startsAtMillis, old.copy(live = true), true, room.presentation))
        val liveShown = Delivery(room.startsAtMillis, room.presentation, live = true, alerted = true)
        assertEquals(
            ReminderAction.END,
            reminderAction(room, false, room.startsAtMillis + LIVE_STARTED_HOLD_MILLIS, liveShown, true, room.presentation),
        )
        assertEquals(ReminderAction.NONE, reminderAction(room, false, room.endsAtMillis, null, false, room.presentation))
    }

    @Test
    fun changedStartOpensNewReminderEvenAfterDismissal() {
        val old = schedule(PersonalSchedule()).on(friday).single { it.item.course == a }
        val moved = schedule(PersonalSchedule(occurrenceEdits = listOf(
            OccurrenceEdit(ref, time = ScheduleTime(600, 650)),
        ))).on(friday).single { it.item.course == a }
        val dismissed = Delivery(old.startsAtMillis, old.presentation, dismissed = true, live = true, alerted = true)
        assertEquals(old.identity, moved.identity)
        assertEquals(ReminderAction.NONE, reminderAction(moved, false, moved.triggerAtMillis - 1, dismissed, false, moved.presentation))
        assertEquals(ReminderAction.START, reminderAction(moved, true, moved.triggerAtMillis, dismissed, false, moved.presentation))
        assertEquals(ReminderAction.ORDINARY, reminderAction(moved, false, moved.triggerAtMillis, dismissed, true, moved.presentation))
        val shown = dismissed.copy(epoch = moved.startsAtMillis, dismissed = false, signature = moved.presentation)
        assertEquals(ReminderAction.NONE, reminderAction(moved, true, moved.triggerAtMillis + 1, shown, true, moved.presentation))
    }

    @Test
    fun shorteningLeadRearmsWithdrawnAlertsButRespectsDismissalAndClockRollback() {
        val five = ReminderSchedule(imported, prefs.copy(reminderMinutes = 5), PersonalSchedule(),
            friday, TimeZone.UTC).on(friday).first()
        val now = five.triggerAtMillis - 26_000
        val old = Delivery(epoch = five.startsAtMillis, alerted = true, triggerAtMillis = five.startsAtMillis - 900_000)
        assertTrue(old.withdrawnForLaterAlert(five, now))
        assertTrue(old.copy(triggerAtMillis = null).withdrawnForLaterAlert(five, now))
        assertFalse(old.copy(dismissed = true).withdrawnForLaterAlert(five, now))
        assertFalse(old.copy(triggerAtMillis = five.triggerAtMillis).withdrawnForLaterAlert(five, now))
        assertFalse(old.withdrawnForLaterAlert(five, five.triggerAtMillis))
    }

    @Test
    fun sharedFiveMinuteSettingStartsLiveForCoursesAndPersonalEvents() {
        val configured = prefs.copy(reminderMinutes = 5)
        val cases = ReminderSchedule(imported, configured, PersonalSchedule(events = listOf(custom)), friday, TimeZone.UTC)
        val course = cases.on(friday).first()
        val event = cases.on(nextMonday).single { it.item.eventId == custom.id }
        for (notice in listOf(course, event)) {
            val due = notice.startsAtMillis - 5 * 60_000
            val signature = notice.presentation
            assertEquals(due, notice.triggerAtMillis)
            assertEquals(ReminderAction.NONE, reminderAction(notice, false, due - 1, null, false, signature))
            assertEquals(ReminderAction.START, reminderAction(notice, true, due, null, false, signature))
            assertEquals(ReminderAction.ORDINARY, reminderAction(notice, false, due, null, false, signature))
            val shown = Delivery(notice.startsAtMillis, signature, live = true, alerted = true)
            assertEquals(ReminderAction.NONE, reminderAction(notice, true, due + 1, shown, true, signature))
            assertEquals(ReminderAction.END, reminderAction(notice, false, notice.startsAtMillis, shown, true, signature))
            val startedSignature = reminderDigest(notice.presentation, "live-started")
            assertEquals(ReminderAction.UPDATE, reminderAction(notice, true, notice.startsAtMillis, shown, true, startedSignature))
            val started = shown.copy(signature = startedSignature)
            assertEquals(ReminderAction.NONE, reminderAction(notice, true, notice.startsAtMillis, started, true, startedSignature))
            assertEquals(
                ReminderAction.NONE,
                reminderAction(notice, true, notice.startsAtMillis + LIVE_STARTED_HOLD_MILLIS - 1, started, true, startedSignature),
            )
            assertEquals(
                ReminderAction.END,
                reminderAction(notice, false, notice.startsAtMillis + LIVE_STARTED_HOLD_MILLIS, started, true, signature),
            )
        }
    }

    @Test
    fun newAlertIsScheduledIndependentlyOfEarlierMaintenance() {
        val items = schedule(PersonalSchedule(events = listOf(custom))).candidates(friday)
        val first = items.first { it.item.date == friday }
        val later = items.first { it.triggerAtMillis > first.endsAtMillis }
        val shown = Delivery(first.startsAtMillis, alerted = true)
        val now = first.triggerAtMillis + 1
        assertEquals(first.startsAtMillis, nextMaintenanceWake(listOf(first, later), now))
        assertEquals(later.triggerAtMillis, nextAlertWake(listOf(first, later), now) { shown })
        assertEquals(null, nextAlertWake(listOf(first), first.triggerAtMillis - 1) { shown })
        assertEquals(null, nextAlertWake(listOf(first), first.triggerAtMillis - 1) { shown.copy(alerted = false, dismissed = true) })
        assertEquals(first.triggerAtMillis, nextAlertWake(listOf(first), first.triggerAtMillis - 1) {
            shown.copy(epoch = first.startsAtMillis - 60_000)
        })
    }

    @Test
    fun liveCountdownRoundsUpAndWakesAtEachMinuteBoundary() {
        val configured = prefs.copy(reminderMinutes = 5)
        val notice = ReminderSchedule(
            imported, configured, PersonalSchedule(events = listOf(custom)), friday, TimeZone.UTC,
        ).on(nextMonday).single { it.item.eventId == custom.id }
        val start = notice.startsAtMillis
        val trigger = notice.triggerAtMillis
        assertEquals(start - 5 * 60_000L, trigger)
        assertEquals(5, liveCountdownMinutes(start, trigger))
        assertEquals(5, liveCountdownMinutes(start, trigger + 1))
        assertEquals(4, liveCountdownMinutes(start, start - 4 * 60_000L))
        assertEquals(2, liveCountdownMinutes(start, start - 60_001L))
        assertEquals(1, liveCountdownMinutes(start, start - 1))
        assertEquals(start - 4 * 60_000L, nextCountdownWake(listOf(notice), trigger))
        assertEquals(start - 3 * 60_000L, nextCountdownWake(listOf(notice), start - 4 * 60_000L + 1))
        assertEquals(start - 60_000L, nextCountdownWake(listOf(notice), start - 2 * 60_000L + 1))
        assertEquals(null, nextCountdownWake(listOf(notice), start - 60_000L))
        assertEquals(null, nextCountdownWake(listOf(notice), start))
        assertEquals(null, nextCountdownWake(listOf(notice), trigger - 1))
        // The final minute ends with the existing class-start maintenance wake, not a countdown tick.
        assertEquals(start, nextMaintenanceWake(listOf(notice), start - 60_000L))
        // After the start the same wake updates to "已开始", then removes it 10 seconds later.
        assertEquals(start + LIVE_STARTED_HOLD_MILLIS, nextMaintenanceWake(listOf(notice), start))
        assertEquals(notice.endsAtMillis, nextMaintenanceWake(listOf(notice), start + LIVE_STARTED_HOLD_MILLIS))
    }

    @Test
    fun widgetIncludesMovedWeekendCourseWithWeekendsHidden() {
        val local = PersonalSchedule(events = listOf(custom), occurrenceEdits = listOf(edit))
        val day = WidgetData.snapshot(imported, prefs, false, ZonedDateTime.parse("2026-12-20T09:30:00Z"), local)
        assertEquals("Moved room", day.entries.single().room)
        assertEquals("10:00–10:50", day.entries.single().timeRange)
        assertEquals(java.time.Instant.parse("2026-12-20T10:50:00Z").toEpochMilli(), day.nextRefresh)
        val tomorrow = WidgetData.snapshot(imported, prefs, true, ZonedDateTime.parse("2026-12-20T23:30:00Z"), local)
        assertEquals(listOf("C"), tomorrow.entries.map { it.room })
        assertEquals(java.time.Instant.parse("2026-12-21T00:00:00Z").toEpochMilli(), tomorrow.nextRefresh)
    }

    @Test
    fun displayOnlyNoteLimitTrimsWhitespaceAndPreservesUnicode() {
        assertEquals("", displayReminderNote("  \n "))
        assertEquals("First\nSecond", displayReminderNote(" First\nSecond "))
        val face = "\uD83D\uDE42"
        val rendered = displayReminderNote(face.repeat(390))
        assertEquals(face.repeat(359) + "…", rendered)
    }
}
