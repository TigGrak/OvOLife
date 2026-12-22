package com.sztu.life.timetable.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.ovolife.app.ui.component.material.SegmentedCheckboxItem
import com.ovolife.app.ui.component.material.SegmentedSwitchItem
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.timetable.domain.*
import com.sztu.life.timetable.model.Course
import top.yukonga.miuix.kmp.preference.SwitchPreference
import kotlinx.serialization.json.Json

private fun OccurrenceRef.id(): String = Json.encodeToString(OccurrenceRef.serializer(), this)

@Composable
internal fun localizedScheduleConflicts(conflicts: List<Pair<Int, String>>): String =
    conflicts.groupBy({ it.second }, { it.first }).entries.take(6).map { (name, weeks) ->
        name + " · " + stringResource(R.string.course_detail_weeks_label, weekRanges(weeks.toSet()))
    }.joinToString("；") + if (conflicts.map { it.second }.distinct().size > 6) " …" else ""

@Composable
private fun OccurrenceToggle(title: String, checked: Boolean, enabled: Boolean = true, update: (Boolean) -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) {
        SwitchPreference(title = title, checked = checked, enabled = enabled, onCheckedChange = update)
    } else ScheduleMaterialRow { colors ->
        SegmentedSwitchItem(title = title, checked = checked, enabled = enabled, colors = colors, onCheckedChange = update)
    }
}

@Composable
private fun OccurrenceCheckbox(
    title: String, summary: String, checked: Boolean, enabled: Boolean, update: (Boolean) -> Unit,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        CheckboxPreference(title = title, summary = summary.takeIf { it.isNotBlank() },
            checked = checked, enabled = enabled, onCheckedChange = update)
    } else ScheduleMaterialRow { colors ->
        SegmentedCheckboxItem(title = title, summary = summary.takeIf { it.isNotBlank() },
            checked = checked, enabled = enabled, colors = colors, onCheckedChange = update)
    }
}

private fun OccurrenceEdit?.affectsSchedule() = this != null &&
    (cancelled || date != null || time != null || room != null)

private data class OccurrenceDialogSeed(
    val token: Int, val ledger: OccurrenceLedger, val rows: List<OccurrenceRow>, val single: Boolean,
)

@Composable
internal fun OccurrenceEditor(
    ledger: OccurrenceLedger, courses: Set<Course>?, eventIds: Set<String>, focus: OccurrenceRef?,
    window: ScheduleWindow, enabled: Boolean, onModalVisibility: (Boolean) -> Unit,
    persist: (OccurrenceLedger, List<Pair<OccurrenceRow, OccurrenceEdit?>>) -> Unit,
) {
    val rows = remember(ledger, courses, eventIds) { ledger.rows(courses, eventIds) }
    val fallback = rows.firstOrNull { it.ref == focus }
    var openId by rememberSaveable { mutableStateOf(fallback?.ref?.id().orEmpty()) }
    var multi by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var dialogVisible by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<OccurrenceDialogSeed?>(null) }
    var nextDialogToken by remember { mutableIntStateOf(0) }
    var weekFilter by rememberSaveable {
        mutableIntStateOf(fallback?.original?.date?.let(window::weekOf) ?: 0)
    }
    val open = rows.firstOrNull { it.ref.id() == openId }

    fun openDialog(targets: List<OccurrenceRow>, single: Boolean) {
        if (!enabled || targets.isEmpty()) return
        dialog = OccurrenceDialogSeed(++nextDialogToken, ledger, targets, single)
        dialogVisible = true
        onModalVisibility(true)
    }
    fun closeDialog() {
        dialogVisible = false
        onModalVisibility(false)
    }

    fun describe(item: ScheduleItem): String = listOf(item.date.toString(), item.time.label(), item.room)
        .filter { it.isNotBlank() }.joinToString(" · ")

    EditorGroup(stringResource(R.string.schedule_occurrences)) {
        ScheduleDayChoice(stringResource(R.string.course_detail_weeks),
            listOf(stringResource(R.string.schedule_all_weeks)) + (1..window.maxWeek).map {
                stringResource(R.string.timetable_week_number, it)
            }, weekFilter, enabled) { weekFilter = it }
        ScheduleRowDivider()
        OccurrenceToggle(stringResource(R.string.schedule_multi_select), multi, enabled) {
            selected = arrayListOf()
            multi = it
        }
        ScheduleAnimated(multi) {
            ScheduleInset {
                EditorAction(stringResource(R.string.schedule_affected_count, selected.size), true,
                    enabled && selected.isNotEmpty()) { openDialog(rows.filter { it.ref.id() in selected }, false) }
            }
        }
    }
    ScheduleAnimated(open != null && !multi) {
        if (open != null) EditorGroup(stringResource(R.string.schedule_selected_occurrence)) {
            EditorRow(describe(open.current), if (open.edit?.cancelled == true) stringResource(R.string.schedule_cancelled_occurrence) else "")
            ScheduleInset {
                EditorAction(stringResource(R.string.schedule_edit_this), true, enabled) { openDialog(listOf(open), true) }
                EditorAction(stringResource(R.string.schedule_this_and_later), true, enabled) {
                    openDialog(rows.filter { it.original.date >= open.original.date && ledger.sameRule(open.ref, it.ref) }, false)
                }
            }
        }
    }

    val visible = rows.filter { weekFilter == 0 || window.weekOf(it.original.date) == weekFilter || window.weekOf(it.current.date) == weekFilter }
    visible.groupBy { window.weekOf(it.original.date) }.forEach { (week, items) ->
        EditorGroup(stringResource(R.string.timetable_week_number, week)) {
            items.forEachIndexed { index, row ->
                if (index > 0) ScheduleRowDivider()
                val mark = if (row.edit?.cancelled == true) stringResource(R.string.schedule_cancelled_occurrence)
                else if (row.ref == open?.ref) stringResource(R.string.schedule_selected_occurrence)
                else if (row.edit.affectsSchedule()) stringResource(R.string.schedule_occurrence_adjusted) else ""
                AnimatedContent(multi, transitionSpec = {
                    (ScheduleEnter togetherWith ScheduleExit).using(SizeTransform(clip = false))
                }, label = "OccurrenceSelection") { selecting ->
                    if (selecting) {
                        val id = row.ref.id()
                        val checked = id in selected
                        OccurrenceCheckbox(describe(row.current), mark, checked, enabled && multi) { yes ->
                            selected = ArrayList(if (yes) selected + id else selected.filterNot { it == id })
                        }
                    } else {
                        EditorRow(describe(row.current), mark, if (!enabled || multi) null else { {
                            openId = row.ref.id()
                            openDialog(listOf(row), true)
                        } })
                    }
                }
            }
        }
    }

    // Keep the same session, including the exact preview, mounted during dismiss.
    // Mounting only while visible would skip the exit transition on every close path.
    dialog?.let { session -> key(session.token) {
        OccurrenceChangeDialog(dialogVisible, session.ledger, session.rows, window, single = session.single,
            onDismiss = ::closeDialog) { changes ->
            closeDialog()
            multi = false
            selected = arrayListOf()
            persist(session.ledger, changes)
        }
    } }

}

@Composable
internal fun OccurrenceChangeDialog(
    show: Boolean, ledger: OccurrenceLedger, targets: List<OccurrenceRow>, window: ScheduleWindow, single: Boolean,
    onDismiss: () -> Unit, save: (List<Pair<OccurrenceRow, OccurrenceEdit?>>) -> Unit,
) {
    val base = targets.first().current
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var op by rememberSaveable { mutableIntStateOf(0) } // fields / cancel / restore
    var changeDay by rememberSaveable { mutableStateOf(false) }
    var changeTime by rememberSaveable { mutableStateOf(false) }
    var changeRoom by rememberSaveable { mutableStateOf(false) }
    var changeNote by rememberSaveable { mutableStateOf(false) }
    var weekday by rememberSaveable { mutableIntStateOf(base.date.dayOfWeek.ordinal + 1) }
    var week by rememberSaveable { mutableIntStateOf(window.weekOf(base.date)) }
    var timeStart by rememberSaveable { mutableIntStateOf(base.time.start) }
    var timeEnd by rememberSaveable { mutableIntStateOf(base.time.end) }
    val time = ScheduleTime(timeStart, timeEnd)
    val room = rememberTextFieldState(if (single) base.room else "")
    val note = rememberTextFieldState(base.note)
    val onlyNote = op == 0 && changeNote && !changeDay && !changeTime && !changeRoom
    val days = stringArrayResource(R.array.weekday_long)
    val changes = remember(targets, op, changeDay, changeTime, changeRoom, changeNote, weekday, week, time,
        room.text.toString(), note.text.toString()) {
        if (op == 0 && (changeTime && !time.isValid || !changeDay && !changeTime && !changeRoom && !changeNote)) emptyList()
        else ledger.changes(
            targets, weekday.takeIf { op == 0 && changeDay }, week.takeIf { op == 0 && changeDay && single },
            time.takeIf { op == 0 && changeTime }, room.text.toString().trim().takeIf { op == 0 && changeRoom },
            cancel = op == 1, restore = op == 2, note = note.text.toString().trim().takeIf { op == 0 && single && changeNote },
        )
    }
    val conflicts = remember(ledger, changes) { ledger.preview(changes) }
    val close = { if (stage == 1) stage = 0 else onDismiss() }
    ScheduleDialog(show = show, title = stringResource(if (stage == 1) R.string.schedule_review_changes else R.string.schedule_edit_occurrence),
        onDismissRequest = onDismiss) {
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
        // Keep the card's measured height constant. Centered Material dialogs and
        // bottom-aligned Miuix cards can then reveal rows from their own top,
        // without moving the title or any earlier controls. The body still scrolls.
        val viewport = with(LocalDensity.current) {
            (LocalWindowInfo.current.containerSize.height - WindowInsets.ime.getBottom(this)).toDp()
        }
        val bodyHeight = (viewport - 200.dp).coerceIn(90.dp, 342.dp)
        val gap = 8.dp
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).height(bodyHeight).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            AnimatedContent(stage, transitionSpec = {
                (ScheduleEnter togetherWith ScheduleExit).using(SizeTransform(clip = false))
            }, label = "OccurrenceReview") { page ->
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    EditorHint(stringResource(R.string.schedule_affected_count, if (page == 0) targets.size else changes.size))
                    if (page == 0) {
                        ScheduleDialogRows {
                            ScheduleDayChoice(stringResource(R.string.schedule_occurrence_operation), listOf(
                                stringResource(R.string.schedule_update_fields), stringResource(R.string.schedule_cancel_occurrence),
                                stringResource(R.string.schedule_restore_occurrence),
                            ), op, true) { op = it }
                        }
                        ScheduleAnimated(op == 0) {
                            ScheduleDialogRows {
                                OccurrenceToggle(stringResource(R.string.schedule_change_day), changeDay) { changeDay = it }
                                ScheduleAnimated(changeDay) {
                                    ScheduleInset {
                                        ScheduleRowDivider()
                                        if (single) {
                                            ScheduleDayChoice(stringResource(R.string.course_detail_weeks), (1..window.maxWeek).map {
                                                stringResource(R.string.timetable_week_number, it)
                                            }, week - 1, true) { week = it + 1 }
                                            ScheduleRowDivider()
                                        }
                                        ScheduleDayChoice(stringResource(R.string.schedule_weekday), days.toList(), weekday - 1, true) { weekday = it + 1 }
                                    }
                                }
                                ScheduleRowDivider()
                                OccurrenceToggle(stringResource(R.string.schedule_change_time), changeTime) { changeTime = it }
                                ScheduleAnimated(changeTime) {
                                    ScheduleInset {
                                        ScheduleRowDivider()
                                        ScheduleTimeRows(time, true) { timeStart = it.start; timeEnd = it.end }
                                        ScheduleAnimated(!time.isValid) { ConflictNotice(stringResource(R.string.schedule_invalid_time)) }
                                    }
                                }
                                ScheduleRowDivider()
                                OccurrenceToggle(stringResource(R.string.schedule_change_room), changeRoom) { changeRoom = it }
                                ScheduleAnimated(changeRoom) {
                                    ScheduleInset { EditorField(room, stringResource(R.string.course_detail_location), 120, true) }
                                }
                                if (single) {
                                    val noteLabel = stringResource(R.string.schedule_note_updated)
                                    ScheduleRowDivider()
                                    OccurrenceToggle(noteLabel, changeNote) { changeNote = it }
                                    ScheduleAnimated(changeNote) {
                                        ScheduleInset { EditorField(note, noteLabel, 300, true, multiline = true) }
                                    }
                                }
                            }
                        }
                    } else if (changes.isNotEmpty()) ScheduleDialogRows {
                        changes.forEachIndexed { index, (row, patch) ->
                            if (index > 0) ScheduleRowDivider()
                            val next = ledger.projected(row, patch)
                            val from = listOf(row.current.date, row.current.time.label(), row.current.room).joinToString(" · ")
                            val to = if (patch?.cancelled == true) stringResource(R.string.action_cancel)
                            else listOf(next.date, next.time.label(), next.room).joinToString(" · ")
                            EditorRow(from, to)
                        }
                    }
                }
            }
            var lastConflict by remember { mutableStateOf("") }
            if (conflicts.isNotEmpty()) {
                val summary = localizedScheduleConflicts(conflicts)
                SideEffect { lastConflict = summary }
            }
            ScheduleAnimated(conflicts.isNotEmpty()) {
                ConflictNotice(stringResource(R.string.schedule_conflict_summary, lastConflict))
            }
        }
        val primary = if (stage == 1 || onlyNote) R.string.dialog_save else R.string.schedule_preview_changes
        ScheduleDialogActions(stringResource(primary), {
            focusManager.clearFocus()
            if (stage == 1 || onlyNote) save(changes) else stage = 1
        }, stringResource(if (stage == 1) R.string.action_back else R.string.dialog_cancel), close, confirmEnabled = changes.isNotEmpty())
    }
}

@Composable
internal fun PendingScheduleChanges(ledger: OccurrenceLedger, events: List<PersonalEvent>) {
    val pending = ledger.pending.filter { patch ->
        patch.ref.course?.let(ledger::inCurrentScope) ?: events.any { it.id == patch.ref.eventId }
    }
    if (pending.isEmpty()) return
    var show by rememberSaveable { mutableStateOf(false) }
    EditorGroup(stringResource(R.string.schedule_pending_occurrences)) {
        EditorRow(stringResource(R.string.schedule_affected_count, pending.size),
            stringResource(R.string.schedule_pending_summary)) { show = true }
    }
    ScheduleDialog(show, stringResource(R.string.schedule_pending_occurrences),
        onDismissRequest = { show = false }) {
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            ScheduleDialogRows {
                pending.forEachIndexed { index, patch ->
                    if (index > 0) ScheduleRowDivider()
                    val title = patch.ref.course?.name ?: events.find { it.id == patch.ref.eventId }?.name.orEmpty()
                    EditorRow(title, patch.ref.date + " · " + patch.ref.time.label())
                }
            }
        }
        ScheduleDialogActions(stringResource(R.string.dialog_got_it), { show = false })
    }
}
