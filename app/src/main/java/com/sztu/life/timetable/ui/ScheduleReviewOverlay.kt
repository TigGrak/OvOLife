package com.sztu.life.timetable.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.navigation3.Route
import com.sztu.life.timetable.domain.EventDraft
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.ScheduleDelta
import kotlinx.coroutines.Job

internal data class ScheduleReviewResult(val changes: List<ScheduleDelta>, val next: PersonalSchedule)

/** One preview request. Its identity and content outlive the editor only during card exit. */
internal class ScheduleReviewSession(
    val owner: Route.ScheduleEditor,
    val remove: Boolean,
    val isCourse: Boolean,
    val conflictSummary: String,
    val onCommit: (ScheduleReviewSession, ScheduleReviewResult) -> Unit,
) {
    var preview by mutableStateOf<ScheduleReviewResult?>(null)
    var failed by mutableStateOf(false)
    var saving by mutableStateOf(false)
    var visible by mutableStateOf(true)
    var committed by mutableStateOf(false)
    var previewJob: Job? = null

    fun commit() {
        val ready = preview ?: return
        if (!visible || saving) return
        saving = true
        failed = false
        onCommit(this, ready)
    }
}

/** Root host so the card can finish its own motion while NavDisplay reveals the timetable. */
internal class ScheduleReviewHost {
    // A QR shortcut must not commit edits or overwrite the user's saved draft.
    private data class Edits(val account: String, val initial: EventDraft, val form: EventDraft)
    private val editing = mutableMapOf<Route.ScheduleEditor, Edits>()
    private val interrupted = mutableMapOf<Route.ScheduleEditor, Edits>()

    fun track(owner: Route.ScheduleEditor, account: String, initial: EventDraft, form: EventDraft) {
        if (form == initial) editing.remove(owner) else editing[owner] = Edits(account, initial, form)
    }

    fun forget(owner: Route.ScheduleEditor) {
        editing.remove(owner)
    }

    fun interruptForCard() {
        interrupted.putAll(editing)
        editing.clear()
        active?.let { detach(it.owner) }
    }

    fun resume(owner: Route.ScheduleEditor, account: String, initial: EventDraft): EventDraft =
        interrupted.remove(owner)?.takeIf { it.account == account && it.initial == initial }?.form ?: initial


    var active by mutableStateOf<ScheduleReviewSession?>(null)
        private set

    fun present(session: ScheduleReviewSession) {
        active?.previewJob?.cancel()
        active = session
    }

    fun dismiss(session: ScheduleReviewSession, committed: Boolean = false) {
        if (active !== session || !session.visible || (session.saving && !committed)) return
        session.previewJob?.cancel()
        session.committed = committed
        session.visible = false
    }

    fun finish(session: ScheduleReviewSession) {
        if (active === session && !session.visible) active = null
    }

    fun detach(owner: Route.ScheduleEditor) {
        val session = active ?: return
        if (session.owner == owner && session.visible) {
            session.previewJob?.cancel()
            active = null
        }
    }

    fun visibleFor(owner: Route.ScheduleEditor): Boolean =
        active?.let { it.owner == owner && it.visible } == true

    fun cancel(owner: Route.ScheduleEditor) {
        active?.takeIf { it.owner == owner }?.let { dismiss(it) }
    }
}

internal val LocalScheduleReviewHost = staticCompositionLocalOf<ScheduleReviewHost> {
    error("No schedule review host")
}

@Composable
internal fun ScheduleReviewOverlay(host: ScheduleReviewHost) {
    val session = host.active ?: return
    // A quick second tap starts a new preview/modal lifecycle, not a rerun in the
    // outgoing window; its delayed completion cannot clear this new session.
    key(session) {
        val action = stringResource(when {
            session.remove && session.isCourse -> R.string.schedule_restore
            session.remove -> R.string.schedule_delete
            else -> R.string.dialog_save
        })
        ScheduleDialog(
            show = session.visible,
            title = if (session.remove) action else stringResource(R.string.schedule_review_changes),
            summary = if (!session.remove) null else stringResource(
                if (session.isCourse) R.string.schedule_restore_summary else R.string.schedule_delete_summary,
            ),
            onDismissRequest = { host.dismiss(session) },
            onDismissFinished = { host.finish(session) },
            uninterruptedExit = session.committed,
        ) {
            val changes = session.preview?.changes
            Column(
                Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (changes == null) {
                    if (!session.failed) EditorHint(stringResource(R.string.schedule_loading))
                } else {
                    EditorHint(stringResource(R.string.schedule_affected_count, changes.size))
                    if (changes.isNotEmpty()) ScheduleDialogRows {
                        changes.forEachIndexed { index, change ->
                            if (index > 0) ScheduleRowDivider()
                            val old = change.previous
                            val next = change.next
                            val title = old?.let(::scheduleItemDescription)
                                ?: next?.let(::scheduleItemDescription).orEmpty()
                            val detail = when {
                                next == null -> stringResource(R.string.action_cancel)
                                old == null -> stringResource(R.string.schedule_new_occurrence)
                                old.note != next.note && old.time == next.time &&
                                    old.date == next.date && old.room == next.room -> stringResource(R.string.schedule_note_updated)
                                else -> scheduleItemDescription(next)
                            }
                            EditorRow(title, detail)
                        }
                    }
                }
                if (session.conflictSummary.isNotEmpty() && !session.remove) ConflictNotice(
                    stringResource(R.string.schedule_conflict_summary, session.conflictSummary),
                )
                if (session.failed) EditorHint(stringResource(R.string.schedule_save_failed), true)
            }
            ScheduleDialogActions(
                action, session::commit, stringResource(R.string.dialog_cancel), { host.dismiss(session) },
                confirmEnabled = changes != null && !session.saving && session.visible,
            )
        }
    }
}

private fun scheduleItemDescription(item: com.sztu.life.timetable.domain.ScheduleItem): String =
    listOf(item.date.toString(), item.time.label(), item.room).filter { it.isNotBlank() }.joinToString(" · ")
