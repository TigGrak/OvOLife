package com.sztu.life.timetable.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.theme.ThemeController
import com.sztu.life.timetable.model.StudyProgress
import org.junit.Rule
import org.junit.Test

class StudyProgressCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun miuixPendingCoursesExpandFromEitherSideOfTheRow() = assertPendingCoursesToggle(UiMode.Miuix)

    @Test
    fun materialPendingCoursesExpandFromEitherSideOfTheRow() = assertPendingCoursesToggle(UiMode.Material)

    private fun assertPendingCoursesToggle(mode: UiMode) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val label = context.getString(R.string.study_progress_pending_courses, 1)
        val expanded = context.getString(R.string.schedule_rule_expanded)
        val collapsed = context.getString(R.string.schedule_rule_collapsed)
        val appSettings = ThemeController.getAppSettings(context)
        val courseName = "Synthetic required course"
        val category = StudyProgress.Category(
            name = "Synthetic category",
            requirements = emptyList(),
            pending = listOf(StudyProgress.PendingItem(courseName, "SYN-1", null)),
        )
        compose.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                TemplateTheme(appSettings = appSettings, uiMode = mode) {
                    ProgressCategory(category)
                }
            }
        }

        val entry = compose.onNodeWithText(label)
        entry.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
        compose.onNodeWithText(courseName).assertDoesNotExist()

        entry.performTouchInput { click(Offset(width * 0.95f, centerY)) }
        entry.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded))
        compose.onNodeWithText(courseName).assertIsDisplayed()

        entry.performTouchInput { click(Offset(width * 0.05f, centerY)) }
        entry.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
        compose.onNodeWithText(courseName).assertDoesNotExist()
    }
}
