package com.sztu.life.timetable.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.ovolife.app.ui.navigation3.rememberNavigator
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.theme.ThemeController
import org.junit.Rule
import org.junit.Test

class AcademicLoginLoadingTest {
    @get:Rule val ui = createComposeRule()

    @Test fun miuixPlan() = verify(UiMode.Miuix, Route.TrainingPlan)
    @Test fun materialPlan() = verify(UiMode.Material, Route.TrainingPlan)
    @Test fun miuixProgress() = verify(UiMode.Miuix, Route.StudyProgress)
    @Test fun materialProgress() = verify(UiMode.Material, Route.StudyProgress)

    private fun verify(mode: UiMode, page: Route) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = ThemeController.getAppSettings(context)
        val busy = mutableStateOf(false)
        val prompt = context.getString(R.string.academic_sign_in_required)
        ui.setContent {
            CompositionLocalProvider(LocalUiMode provides mode, LocalNavigator provides rememberNavigator(page)) {
                TemplateTheme(appSettings = settings, uiMode = mode) {
                    if (page == Route.TrainingPlan) TrainingPlanPage(busy.value) {}
                    else StudyProgressPage(busy.value) {}
                }
            }
        }
        ui.onNodeWithText(prompt).assertIsDisplayed()
        ui.runOnIdle { busy.value = true }
        ui.onNodeWithText(prompt).assertDoesNotExist()
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).onFirst().assertIsDisplayed()
        ui.runOnIdle { busy.value = false }
        ui.onNodeWithText(prompt).assertIsDisplayed()
    }
}
