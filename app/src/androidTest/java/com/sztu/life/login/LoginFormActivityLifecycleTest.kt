package com.sztu.life.login

import android.os.SystemClock
import android.webkit.WebView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Test

class LoginFormActivityLifecycleTest {

    @Test
    fun renderProcessGoneFinishesActivityWithoutCrashing() {
        val scenario = ActivityScenario.launch<LoginFormActivity>(
            LoginFormActivity.intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                LoginFormActivity.SERVICE_TIMETABLE,
            ),
        )
        try {
            val webView = awaitWebView(scenario)
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                webView.loadUrl("chrome://crash")
            }
            await { scenario.state == Lifecycle.State.DESTROYED }
        } finally {
            runCatching { scenario.close() }
        }
    }

    @Test
    fun backCancelsAndFinishesLoginForm() {
        val scenario = ActivityScenario.launch<LoginFormActivity>(
            LoginFormActivity.intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                LoginFormActivity.SERVICE_CAMPUS,
            ),
        )
        try {
            awaitWebView(scenario)
            scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
            }
            await { scenario.state == Lifecycle.State.DESTROYED }
        } finally {
            runCatching { scenario.close() }
        }
    }

    @Test
    fun configurationChangeRecreatesTheControlledWebView() {
        val scenario = ActivityScenario.launch<LoginFormActivity>(
            LoginFormActivity.intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                LoginFormActivity.SERVICE_TIMETABLE,
            ),
        )
        try {
            val first = awaitWebView(scenario)
            scenario.recreate()
            val second = awaitWebView(scenario)
            assertNotSame(first, second)
        } finally {
            runCatching { scenario.close() }
        }
    }

    private fun awaitWebView(scenario: ActivityScenario<LoginFormActivity>): WebView {
        var result: WebView? = null
        await {
            scenario.onActivity { activity ->
                result = activity.window.decorView.findViewWithTag("ovolife-login-webview")
            }
            result != null
        }
        assertNotNull(result)
        return requireNotNull(result)
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "Timed out waiting for login form lifecycle" }
            SystemClock.sleep(50)
        }
    }
}
