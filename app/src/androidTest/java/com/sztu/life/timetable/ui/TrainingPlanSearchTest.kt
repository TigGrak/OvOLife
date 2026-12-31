package com.sztu.life.timetable.ui

import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.theme.ThemeController
import com.sztu.life.timetable.importer.TrainingPlanParser.Entry
import com.sztu.life.timetable.importer.TrainingPlanParser.Field
import com.sztu.life.timetable.model.CoursePlanDetails
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Scaffold

class TrainingPlanSearchTest {
    @get:Rule val ui = createComposeRule()

    @Test fun miuixSearchFiltersAsYouTypeAndRestoresOnClear() = verifySearch(UiMode.Miuix)
    @Test fun materialSearchFiltersAsYouTypeAndRestoresOnClear() = verifySearch(UiMode.Material)

    private fun verifySearch(mode: UiMode) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val settings = ThemeController.getAppSettings(context)
        val courses = (1..60).map { number ->
            Entry("2026-2027-1", "Engineering $number", CoursePlanDetails(code = "MA-$number"),
                listOf(Field("Fixture detail", "Course $number description")))
        } + Entry("2026-2027-1", "Digital Design", CoursePlanDetails(code = "EE-201"), emptyList())
        ui.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                TemplateTheme(appSettings = settings, uiMode = mode) {
                    if (mode == UiMode.Miuix) Scaffold { TrainingPlanContent(courses, {}, incomplete = true) }
                    else TrainingPlanContent(courses, {}, incomplete = true)
                }
            }
        }

        ui.onNodeWithText(context.getString(R.string.training_plan_incomplete)).assertIsDisplayed()
        val button = ui.onNode(hasContentDescription(context.getString(R.string.search)) and !hasSetTextAction())
        if (mode == UiMode.Material) {
            button.assertDoesNotExist()
            ui.onNode(hasSetTextAction()).performClick()
        } else button.performClick()
        val input = ui.onAllNodes(hasSetTextAction()).onLast()
        fun assertEmptySearch() {
            // Only the underlying Material scaffold can still expose its browse list.
            val rows = ui.onAllNodes(androidx.compose.ui.test.hasText("Engineering 1")).fetchSemanticsNodes()
            assertEquals(if (mode == UiMode.Material) 1 else 0, rows.size)
            ui.onNodeWithText(context.getString(R.string.training_plan_no_match)).assertDoesNotExist()
        }
        assertEmptySearch()
        input.performTextReplacement("   ")
        assertEmptySearch()
        input.performTextReplacement("ZZ999999")
        assertEmptySearch()
        input.performTextReplacement("EE201")
        ui.onAllNodes(hasSetTextAction()).onLast().performImeAction()
        ui.onAllNodes(androidx.compose.ui.test.hasText("Digital Design")).onLast().assertIsDisplayed()
        ui.onAllNodes(hasContentDescription(context.getString(R.string.clear_search))).onLast().performClick()
        assertEmptySearch()
        input.performTextReplacement("engi")
        input.performImeAction()
        val result = ui.onAllNodes(androidx.compose.ui.test.hasText("Engineering 15")).onLast()
        result.assertDoesNotExist()
        ui.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(16)
        result.assertIsDisplayed()
        val scrollPosition = result.fetchSemanticsNode().boundsInRoot.top
        result.performClick()
        ui.onNodeWithText("Course 15 description").assertIsDisplayed()
        ui.onNodeWithText(context.getString(R.string.dialog_close)).performClick()
        ui.onAllNodes(androidx.compose.ui.test.hasText("engi")).onLast().assertExists()
        assertEquals(scrollPosition, result.fetchSemanticsNode().boundsInRoot.top, 1f)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        if (mode == UiMode.Miuix) ui.onNode(hasSetTextAction()).assertDoesNotExist()
        if (mode == UiMode.Material) ui.onNode(hasSetTextAction()).assertIsDisplayed() else button.assertIsDisplayed()
    }
}
