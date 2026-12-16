package com.sztu.life.login

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.TemplateTheme
import com.sztu.life.session.SessionKind

/** Isolated instrumentation host for the same card used by both production pages. */
class LoginFormActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = if (intent.getStringExtra(EXTRA_SERVICE) == SERVICE_CAMPUS) {
            SessionKind.CAMPUS_CARD
        } else SessionKind.TIMETABLE
        setContent {
            CompositionLocalProvider(LocalUiMode provides UiMode.Material) {
                TemplateTheme {
                    LoginCard(kind) { success ->
                        setResult(if (success) Activity.RESULT_OK else Activity.RESULT_CANCELED)
                        finish()
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_SERVICE = "service"
        const val SERVICE_TIMETABLE = "timetable"
        const val SERVICE_CAMPUS = "campus"

        fun intent(context: Context, service: String): Intent =
            Intent(context, LoginFormActivity::class.java).putExtra(EXTRA_SERVICE, service)
    }
}
