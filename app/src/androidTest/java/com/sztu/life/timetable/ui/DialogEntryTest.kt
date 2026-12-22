package com.sztu.life.timetable.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.dialog.rememberLoadingDialog
import com.ovolife.app.ui.component.miuix.SendLogDialog
import com.sztu.life.timetable.domain.*
import com.sztu.life.timetable.model.Timetable
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

class DialogEntryTest {
    @get:Rule val ui = createComposeRule()
    private fun label(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun dialog(content: @Composable () -> Unit) {
        ui.setContent {
            CompositionLocalProvider(LocalUiMode provides UiMode.Miuix) {
                MiuixTheme { Scaffold { content() } }
            }
        }
    }

    @Test fun logActionsAreSeparateAndDismissible() {
        dialog {
            var show by remember { mutableStateOf(true) }
            SendLogDialog(show, { show = false }, rememberLoadingDialog())
        }
        ui.onNode(hasText(label(R.string.save_log)) and hasClickAction()).assertIsDisplayed()
        ui.onNode(hasText(label(R.string.send_log)) and hasClickAction()).assertIsDisplayed()
        ui.onNodeWithText(label(android.R.string.cancel)).performClick()
        ui.onNodeWithText(label(R.string.save_log)).assertDoesNotExist()
    }

    @Test fun occurrenceTimeRowsExpandAndOpenPicker() {
        val window = ScheduleWindow(LocalDate.parse("2026-12-14"), 2)
        val event = PersonalEvent("fixture", "Test", "2026-12-15", ScheduleTime(480, 540), "", "")
        val ledger = OccurrenceLedger.open(Timetable(), PersonalSchedule(events = listOf(event)), window)
        val rows = ledger.rows(null, event.id)
        dialog { OccurrenceChangeDialog(true, ledger, rows, window, true, {}, {}) }
        ui.onNodeWithText(label(R.string.schedule_change_time)).performScrollTo().performClick()
        ui.onNodeWithText(label(R.string.schedule_start_time)).performScrollTo().performClick()
        ui.onNodeWithText(label(R.string.dialog_save)).assertIsDisplayed()
    }
}
