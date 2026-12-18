package com.sztu.life.notification

import kotlinx.serialization.Serializable

@Serializable
internal data class Delivery(
    val epoch: Long = 0,
    val signature: String = "",
    val dismissed: Boolean = false,
    val live: Boolean = false,
    val retainUntil: Long = 0,
    val alerted: Boolean = false,
    val triggerAtMillis: Long? = null,
)

// Older releases stored only the start. A delivery before the new window cannot
// have satisfied the new lead time. Keep explicit dismissals and clock rollbacks.
internal fun Delivery.withdrawnForLaterAlert(item: PlannedReminder, now: Long): Boolean =
    alerted && !dismissed && epoch == item.startsAtMillis && now < item.triggerAtMillis &&
        (triggerAtMillis == null || triggerAtMillis < item.triggerAtMillis)

internal enum class ReminderAction { NONE, ORDINARY, START, UPDATE, END, CANCEL }

/** How long a promoted reminder stays visible as "已开始" after its start time. */
internal const val LIVE_STARTED_HOLD_MILLIS = 10_000L

internal fun reminderAction(
    reminder: PlannedReminder,
    live: Boolean,
    now: Long,
    previous: Delivery?,
    visible: Boolean,
    signature: String,
): ReminderAction {
    val sameStart = previous?.epoch == reminder.startsAtMillis
    if (sameStart && previous?.dismissed == true) return if (visible) ReminderAction.CANCEL else ReminderAction.NONE
    if (now >= reminder.startsAtMillis) {
        if (live) {
            // The countdown is over, but the promoted card briefly shows the started state.
            if (!visible || !sameStart || previous?.live != true) return ReminderAction.NONE
            return if (previous.signature != signature) ReminderAction.UPDATE else ReminderAction.NONE
        }
        return if (visible && (!sameStart || previous?.live == true || now >= reminder.endsAtMillis)) {
            ReminderAction.END
        } else if (visible && previous?.signature != signature) ReminderAction.UPDATE else ReminderAction.NONE
    }
    if (now < reminder.triggerAtMillis) return if (visible) ReminderAction.CANCEL else ReminderAction.NONE
    if (live) {
        if (!visible && sameStart) return ReminderAction.NONE
        if (!visible || !sameStart || previous?.live != true) return ReminderAction.START
        return if (previous.signature != signature) ReminderAction.UPDATE else ReminderAction.NONE
    }
    if (!sameStart) return ReminderAction.ORDINARY
    return if (visible && previous?.signature != signature) ReminderAction.UPDATE else ReminderAction.NONE
}


/** Cleanup timing is independent so a delayed expiry cannot block a later alert. */
internal fun nextMaintenanceWake(reminders: List<PlannedReminder>, now: Long): Long? =
    reminders.asSequence().flatMap {
        sequenceOf(it.startsAtMillis, it.startsAtMillis + LIVE_STARTED_HOLD_MILLIS, it.endsAtMillis)
    }
        .filter { it > now }.minOrNull()

/** Whole minutes shown before class, rounded up so a fresh reminder starts at its full lead time. */
internal fun liveCountdownMinutes(startsAtMillis: Long, now: Long): Int =
    ((startsAtMillis - now + 59_999L) / 60_000L).coerceAtLeast(1L).toInt()

/**
 * ColorOS caps the status-bar capsule to shortCriticalText; it does not count down from `when`.
 * Wake on each minute boundary where the app-maintained label changes. The class start itself is
 * already covered by [nextMaintenanceWake], so the final minute needs no tick. The same wake
 * refreshes the notification to its started state and removes it after the hold period.
 */
internal fun nextCountdownWake(reminders: List<PlannedReminder>, now: Long): Long? =
    reminders.asSequence()
        .filter { now >= it.triggerAtMillis && now < it.startsAtMillis }
        .mapNotNull { reminder ->
            val minutes = liveCountdownMinutes(reminder.startsAtMillis, now)
            if (minutes <= 1) null
            else (reminder.startsAtMillis - (minutes - 1) * 60_000L).takeIf { it > now }
        }
        .minOrNull()

internal fun nextAlertWake(
    reminders: List<PlannedReminder>, now: Long, previous: (PlannedReminder) -> Delivery?,
): Long? = reminders.asSequence().filter { it.triggerAtMillis > now }.sortedBy { it.triggerAtMillis }
    .firstOrNull { needsAlert(it, previous(it)) }?.triggerAtMillis

private fun needsAlert(reminder: PlannedReminder, previous: Delivery?): Boolean =
    previous?.epoch != reminder.startsAtMillis || (!previous.alerted && !previous.dismissed)
