package com.ovolife.app.permission

import android.content.res.Configuration
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateConfigurationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun launcherUsesAdaptiveIconWithoutLegacyPngs() {
        assertTrue(context.packageManager.getApplicationIcon(context.packageName) is AdaptiveIconDrawable)
    }

    @Test
    fun uiTextUsesTheSelectedLanguageAndEnglishFallback() {
        val ids = listOf(
            R.string.search,
            R.string.clear_search,
            R.string.markdown_commit_suggestion,
        )
        val english = listOf("Search", "Clear search", "Commit")
        val traditional = listOf("搜尋", "清除搜尋內容", "提交")
        val cases = mapOf(
            "en-US" to english,
            "zh-CN" to listOf("搜索", "清除搜索内容", "提交"),
            "zh-TW" to traditional,
            "zh-HK" to traditional,
            "fr-FR" to english,
        )
        cases.forEach { (tag, expected) ->
            val configuration = Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            }
            val resources = context.createConfigurationContext(configuration).resources
            assertEquals(tag, expected, ids.map { resources.getString(it) })
        }
    }
}

