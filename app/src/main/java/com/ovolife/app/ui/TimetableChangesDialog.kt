package com.ovolife.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.sztu.life.timetable.data.TimetableChanges
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TimetableChangesDialog(pending: TimetableChanges?, onDismiss: (TimetableChanges) -> Unit) {
    var outgoing by remember { mutableStateOf<TimetableChanges?>(null) }
    if (pending != null) SideEffect { outgoing = pending }
    (pending ?: outgoing)?.let { changes ->
        val dismiss = { onDismiss(changes) }
        val separator = stringResource(R.string.changes_list_separator)
        val addedTemplate = stringResource(R.string.timetable_changes_added)
        val removedTemplate = stringResource(R.string.timetable_changes_removed)
        val roomTemplate = stringResource(R.string.timetable_changes_room)
        val timeTemplate = stringResource(R.string.timetable_changes_time)
        val weeksTemplate = stringResource(R.string.timetable_changes_weeks)
        val teacherTemplate = stringResource(R.string.timetable_changes_teacher)
        val examsAddedTemplate = stringResource(R.string.timetable_changes_exams_added)
        val examsRemovedTemplate = stringResource(R.string.timetable_changes_exams_removed)
        val summaryText = buildString {
            if (changes.added.isNotEmpty()) {
                appendLine(addedTemplate.format(changes.added.joinToString(separator)))
            }
            if (changes.removed.isNotEmpty()) {
                appendLine(removedTemplate.format(changes.removed.joinToString(separator)))
            }
            if (changes.roomChanged.isNotEmpty()) {
                appendLine(roomTemplate.format(changes.roomChanged.joinToString(separator)))
            }
            if (changes.timeChanged.isNotEmpty()) {
                appendLine(timeTemplate.format(changes.timeChanged.joinToString(separator)))
            }
            if (changes.weekChanged.isNotEmpty()) {
                appendLine(weeksTemplate.format(changes.weekChanged.joinToString(separator)))
            }
            if (changes.teacherChanged.isNotEmpty()) {
                appendLine(teacherTemplate.format(changes.teacherChanged.joinToString(separator)))
            }
            if (changes.examAdded.isNotEmpty()) {
                appendLine(examsAddedTemplate.format(changes.examAdded.joinToString(separator)))
            }
            if (changes.examRemoved.isNotEmpty()) {
                appendLine(examsRemovedTemplate.format(changes.examRemoved.joinToString(separator)))
            }
        }.trim()
        AppDialog(
            show = pending != null,
            title = stringResource(R.string.notification_changes_title),
            summary = null,
            onDismissRequest = dismiss,
            onDismissFinished = { if (pending == null) outgoing = null },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(
                        max = (LocalConfiguration.current.screenHeightDp * 0.45f)
                            .dp.coerceAtMost(320.dp),
                    )
                    .verticalScroll(rememberScrollState()),
            ) {
                if (LocalUiMode.current == UiMode.Miuix) {
                    Text(
                        text = summaryText,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackground,
                    )
                } else {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AppDialogActions(
                confirmText = stringResource(R.string.dialog_got_it),
                onConfirm = dismiss,
                dismissText = stringResource(R.string.dialog_close),
                onDismiss = dismiss,
            )
        }
    }
}
