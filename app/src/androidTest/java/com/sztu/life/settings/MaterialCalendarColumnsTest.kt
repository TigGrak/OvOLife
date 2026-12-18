package com.sztu.life.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.R as MaterialR
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MaterialCalendarColumnsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun allSevenColumnsHaveEqualFullWidthAt328dp() = assertFullWeek(availableWidthDp = 360f)
    @Test fun allSevenColumnsHaveEqualFullWidthAt360dp() = assertFullWeek(availableWidthDp = 420f)
    @Test fun commonPhoneAt110PercentStillShowsAllSevenColumns() = assertFullWeek(availableWidthDp = 360f / 1.1f)

    @Test
    fun tooNarrowCalendarFallsBackToEditableDate() {
        setCalendar { 320f }
        compose.onNode(editableText).assertExists()
        assertTrue(dateCells().isEmpty())
    }

    @Test
    fun wideningCompactDialogRestoresCalendarAndPreservesDate() {
        val width = mutableFloatStateOf(320f)
        var saved: String? = null
        setCalendar(onSave = { saved = it }) { width.floatValue }
        compose.onNode(editableText).assertExists()
        compose.runOnIdle { width.floatValue = 360f }

        compose.onNode(editableText).assertDoesNotExist()
        assertCurrentWeekWidths()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithText(context.getString(R.string.dialog_save)).performClick()
        compose.runOnIdle { assertEquals("2024-02-29", saved) }
    }

    @Test
    fun dateModeSwitchFinishesWithinTwoTenthsOfASecondAndKeepsTheSelectedDate() {
        var saved: String? = null
        setCalendar(onSave = { saved = it }) { 360f }
        compose.onNode(editableText).assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            compose.onNodeWithContentDescription(context.getString(MaterialR.string.m3c_date_picker_switch_to_input_mode)).performClick()
            compose.mainClock.advanceTimeBy(192)
            compose.onNode(editableText).assertExists()
            compose.onNodeWithContentDescription(context.getString(MaterialR.string.m3c_date_picker_switch_to_calendar_mode)).performClick()
            compose.mainClock.advanceTimeBy(192)
            compose.onNode(editableText).assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithText(context.getString(R.string.dialog_save)).performClick()
        compose.runOnIdle { assertEquals("2024-02-29", saved) }
    }

    private val editableText = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)

    private fun assertFullWeek(availableWidthDp: Float) {
        setCalendar { availableWidthDp }
        assertCurrentWeekWidths()
    }

    private fun assertCurrentWeekWidths() {
        val row = dateCells().map { it.boundsInRoot }
            .groupBy { it.center.y.roundToInt() }
            .values.first { it.size == 7 }
            .sortedBy { it.center.x }
        val widths = row.map { it.width }
        val spacings = row.zipWithNext { left, right -> right.center.x - left.center.x }
        assertTrue("Every date cell should be full width: $widths", widths.max() - widths.min() <= 1f)
        assertTrue(
            "Weekday columns should have equal center intervals: $spacings",
            spacings.all { abs(it - spacings.average()) <= 1.5 },
        )
    }

    private fun dateCells() = compose.onAllNodes(
        hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected),
    ).fetchSemanticsNodes()

    private fun setCalendar(onSave: (String) -> Unit = {}, availableWidthDp: () -> Float) {
        compose.setContent {
            val screenWidth = LocalWindowInfo.current.containerSize.width
            CompositionLocalProvider(
                LocalDensity provides Density(screenWidth / availableWidthDp()),
                LocalUiMode provides UiMode.Material,
            ) {
                MaterialTheme {
                    SemesterStartDialog(
                        show = true,
                        current = "2024-02-29",
                        onDismiss = {},
                        onSave = onSave,
                    )
                }
            }
        }
    }
}