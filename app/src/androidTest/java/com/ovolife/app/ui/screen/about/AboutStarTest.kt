package com.ovolife.app.ui.screen.about

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.ovolife.app.ui.navigation3.rememberNavigator
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.theme.ThemeController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AboutStarTest {
    @get:Rule val ui = createComposeRule()

    @Test fun miuixLinks() = verify(UiMode.Miuix)
    @Test fun materialLinks() = verify(UiMode.Material)
    @Test fun miuixPrompt() = verifyPrompt(UiMode.Miuix)
    @Test fun materialPrompt() = verifyPrompt(UiMode.Material)

    private fun verifyPrompt(mode: UiMode) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = ThemeController.getAppSettings(context)
        val eligible = androidx.compose.runtime.mutableStateOf(false)
        val prefs = context.getSharedPreferences("star_prompt", Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toEpochDay()
        prefs.edit().clear().putLong("last", today - 4).apply()
        try {
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides mode) {
                    TemplateTheme(appSettings = settings, uiMode = mode) {
                        top.yukonga.miuix.kmp.basic.Scaffold {
                            StarPromptHost(eligible.value) { false }
                        }
                    }
                }
            }
            val open = ui.onNodeWithText(context.getString(R.string.star_prompt_open))
            ui.mainClock.advanceTimeBy(4000)
            open.assertDoesNotExist()
            assertEquals(0L, prefs.getLong("next", 0L))
            assertEquals(today, prefs.getLong("last", -1))
            assertEquals(true, prefs.getBoolean("pending", false))
            ui.runOnIdle { eligible.value = true }
            ui.mainClock.advanceTimeBy(4000)
            open.assertIsDisplayed()
            assertEquals(today + 7, prefs.getLong("next", 0L))
            ui.onNodeWithText(context.getString(R.string.star_prompt_never)).performClick()
            ui.waitForIdle()
            assertEquals(true, prefs.getBoolean("disabled", false))
        } finally {
            prefs.edit().clear().apply()
        }
    }

    private fun verify(mode: UiMode) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = ThemeController.getAppSettings(context)
        val opened = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) { opened.add(uri) }
        }
        val prefs = context.getSharedPreferences("github_repository", Context.MODE_PRIVATE)
        prefs.edit().putInt("stars", 123).putString("branch", "stable")
            .putLong("updated", System.currentTimeMillis()).apply()
        try {
            // Auto-advance cancels infinite transitions as soon as they start.
            ui.mainClock.autoAdvance = false
            ui.setContent {
                CompositionLocalProvider(LocalUiMode provides mode, LocalUriHandler provides handler,
                    LocalNavigator provides rememberNavigator(Route.About)) {
                    TemplateTheme(appSettings = settings, uiMode = mode) { AboutScreen() }
                }
            }
            ui.waitUntil(5000) {
                ui.mainClock.advanceTimeBy(80)
                ui.onAllNodes(androidx.compose.ui.test.hasText("123")).fetchSemanticsNodes().isNotEmpty()
            }
            ui.mainClock.advanceTimeBy(250)
            ui.onNodeWithText("123").performScrollTo().assertIsDisplayed()
            if (android.provider.Settings.Global.getFloat(context.contentResolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f) {
                run {
                    val row = ui.onNodeWithText("Star on GitHub")
                    ui.mainClock.advanceTimeBy(500)
                    val first = row.captureToImage().asAndroidBitmap()
                    ui.mainClock.advanceTimeBy(2000)
                    val second = row.captureToImage().asAndroidBitmap()
                    org.junit.Assert.assertFalse(first.sameAs(second))
                }
            }
            ui.mainClock.autoAdvance = true
            ui.onNodeWithText("Star on GitHub").performTouchInput { click() }
            ui.onNodeWithText(context.getString(R.string.about_source_link, "GitHub"))
                .performScrollTo().performTouchInput { click() }
            ui.runOnIdle { assertEquals(listOf(REPOSITORY, "$REPOSITORY/tree/stable"), opened) }
        } finally {
            prefs.edit().clear().apply()
        }
    }
}
