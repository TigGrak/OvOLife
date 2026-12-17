package com.ovolife.app.data.repository

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDefaultsTest {
    private val prefs = InstrumentationRegistry.getInstrumentation().targetContext
        .getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val keys = listOf("enable_blur", "enable_predictive_back", "enable_floating_bottom_bar")

    @Test
    fun unsetPreferencesUseGlassNavigationAndEnableBlurAndPredictiveBack() = withRestoredSettings {
        val editor = prefs.edit()
        keys.forEach(editor::remove)
        assertTrue(editor.commit())

        val repository = SettingsRepositoryImpl()
        assertTrue(repository.enableBlur)
        assertTrue(repository.enablePredictiveBack)
        assertFalse(repository.enableFloatingBottomBar)
        keys.forEach { assertFalse("Reading defaults must not persist them", prefs.contains(it)) }
    }

    @Test
    fun savedValuesAreRespectedByNewRepositoryInstances() = withRestoredSettings {
        val repository = SettingsRepositoryImpl()
        repository.enableBlur = false
        repository.enablePredictiveBack = false
        repository.enableFloatingBottomBar = true

        val restored = SettingsRepositoryImpl()
        assertFalse(restored.enableBlur)
        assertFalse(restored.enablePredictiveBack)
        assertTrue(restored.enableFloatingBottomBar)
        keys.forEach { assertTrue(prefs.contains(it)) }
    }

    private fun withRestoredSettings(block: () -> Unit) {
        val previous = keys.associateWith { key ->
            if (prefs.contains(key)) prefs.getBoolean(key, false) else null
        }
        try {
            block()
        } finally {
            val editor = prefs.edit()
            previous.forEach { (key, value) ->
                if (value == null) editor.remove(key) else editor.putBoolean(key, value)
            }
            check(editor.commit()) { "Unable to restore test preferences" }
        }
    }
}

