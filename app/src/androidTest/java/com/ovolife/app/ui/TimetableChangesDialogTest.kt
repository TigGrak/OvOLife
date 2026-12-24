package com.ovolife.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.component.dialog.InterruptiblePopupHost
import com.sztu.life.timetable.data.TimetableChanges
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

class TimetableChangesDialogTest {
    @get:Rule val ui = createComposeRule()

    @Test fun materialRetainsContentDuringExit() = verifyExit(UiMode.Material)
    @Test fun miuixRetainsContentDuringExit() = verifyExit(UiMode.Miuix)

    private fun verifyExit(mode: UiMode) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val changes = mutableStateOf<TimetableChanges?>(TimetableChanges(added = listOf("Synthetic course")))
        ui.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                if (mode == UiMode.Miuix) {
                    MiuixTheme {
                        Scaffold(popupHost = { InterruptiblePopupHost() }) {
                            TimetableChangesDialog(changes.value) { changes.value = null }
                        }
                    }
                } else {
                    MaterialTheme { TimetableChangesDialog(changes.value) { changes.value = null } }
                }
            }
        }
        val title = ui.onNodeWithText(context.getString(R.string.notification_changes_title))
        val confirm = ui.onNodeWithText(context.getString(R.string.dialog_got_it))
        confirm.assertExists()
        ui.mainClock.autoAdvance = false
        try {
            confirm.performClick()
            ui.mainClock.advanceTimeBy(48)
            title.assertExists()
            ui.mainClock.advanceTimeBy(1_000)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        ui.waitForIdle()
        title.assertDoesNotExist()
    }
}
