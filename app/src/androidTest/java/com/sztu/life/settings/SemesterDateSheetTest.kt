package com.sztu.life.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import java.text.NumberFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

class SemesterDateSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun s(id: Int): String = context.getString(id)
    private fun state(value: Int): SemanticsMatcher = SemanticsMatcher.expectValue(
        SemanticsProperties.StateDescription,
        NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
            .apply { isGroupingUsed = false }
            .format(value),
    )

    @Test
    fun miuixWheelsClampLeapDayAndCancelDoesNotPersistDraft() {
        val show = mutableStateOf(true)
        val selected = mutableStateOf("2024-02-29")
        var saved: String? = null
        compose.setContent {
            CompositionLocalProvider(LocalUiMode provides UiMode.Miuix) {
                MiuixTheme {
                    Scaffold {
                        SemesterStartDialog(
                            show = show.value,
                            current = selected.value,
                            onDismiss = { show.value = false },
                            onSave = { date ->
                                saved = date
                                selected.value = date
                                show.value = false
                            },
                        )
                    }
                }
            }
        }
        val year = compose.onNodeWithContentDescription(s(R.string.settings_semester_date_year))
        val day = compose.onNodeWithContentDescription(s(R.string.settings_semester_date_day))
        year.assert(state(2024))
        day.assert(state(29))
        year.performSemanticsAction(SemanticsActions.SetProgress) { it(2023f) }
        day.assert(state(28))
        compose.onNodeWithText(s(R.string.dialog_cancel)).performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertNull(saved); show.value = true }
        year.assert(state(2024))
        day.assert(state(29))
        year.performSemanticsAction(SemanticsActions.SetProgress) { it(2100f) }
        day.assert(state(28))
        compose.onNodeWithText(s(R.string.dialog_save)).performClick()
        compose.runOnIdle { assertEquals("2100-02-28", saved) }
    }

    @Test
    fun materialDialogLeavesSideGuttersAndSavesTheSameCalendarDate() {
        val show = mutableStateOf(true)
        var appWidthPx = 0
        var saved: String? = null
        compose.setContent {
            val width = LocalWindowInfo.current.containerSize.width
            SideEffect { appWidthPx = width }
            CompositionLocalProvider(LocalUiMode provides UiMode.Material) {
                MaterialTheme {
                    SemesterStartDialog(
                        show = show.value,
                        current = "2024-02-29",
                        onDismiss = { show.value = false },
                        onSave = { date -> saved = date; show.value = false },
                    )
                }
            }
        }
        val dialog = compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, s(R.string.settings_semester_start)),
        ).fetchSemanticsNode()
        assertTrue("Dialog should be visibly narrower than the window", dialog.boundsInRoot.width < appWidthPx - 16)
        compose.onNodeWithText(s(R.string.dialog_save)).performClick()
        compose.runOnIdle { assertEquals("2024-02-29", saved) }
    }
}
