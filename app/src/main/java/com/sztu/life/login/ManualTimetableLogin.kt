package com.sztu.life.login

import android.os.SystemClock
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.sztu.life.account.TimetableCredential
import com.sztu.life.account.TimetableCredentialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class ManualTimetableSubmission(val credential: TimetableCredential, val revision: Long)

/** Only the opaque request ID travels through Activity intents. Used on the main thread. */
internal object ManualTimetableLoginHandoff {
    private var request: String? = null
    private var submission: ManualTimetableSubmission? = null

    fun begin(id: String) {
        request = id
        submission = null
    }

    fun offer(id: String?, value: ManualTimetableSubmission?) {
        if (id != null && id == request) submission = value
    }

    fun take(id: String): ManualTimetableSubmission? {
        if (id != request) return null
        return submission.also { clear(id) }
    }

    fun clear(id: String) {
        if (id == request) {
            request = null
            submission = null
        }
    }
}

/** Observes submissions from the visible, first-party academic form only. */
internal class ManualTimetableForm(
    private val view: WebView,
    private val store: TimetableCredentialStore,
    private val scope: CoroutineScope,
    observeAtDocumentStart: Boolean = true,
    private val canInteract: () -> Boolean,
) {
    private var pending: ManualTimetableSubmission? = null
    private var submittedAt = 0L
    private var document = 0L
    private var active = true
    private val credentialRevision = store.revision()
    private val script = SztuLoginPages.rememberManualSubmissionScript(BRIDGE)
    private val supported = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    private val injectAtStart = observeAtDocumentStart && supported &&
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    init {
        if (supported) {
            val origins = setOf(SztuLoginPages.REMEMBERED_ORIGIN)
            WebViewCompat.addWebMessageListener(view, BRIDGE, origins) { _, message, origin, mainFrame, _ ->
                if (!active || !canInteract() || !mainFrame || origin.toString() != SztuLoginPages.REMEMBERED_ORIGIN) {
                    return@addWebMessageListener
                }
                val data = message.data?.takeIf { it.length <= 24_000 } ?: return@addWebMessageListener
                val form = runCatching { JSONObject(data) }.getOrNull() ?: return@addWebMessageListener
                if (!SztuLoginPages.canUseRememberedTimetableLogin(form.optString("url"))) return@addWebMessageListener
                discard()
                val username = form.optString("username").trim()
                val password = form.optString("password")
                if (username.isNotBlank() && password.isNotBlank()) {
                    pending = ManualTimetableSubmission(TimetableCredential(username, password), credentialRevision)
                    submittedAt = SystemClock.elapsedRealtime()
                }
            }
            if (injectAtStart) WebViewCompat.addDocumentStartJavaScript(view, script, origins)
        }
    }

    fun pageStarted() { document++ }

    fun pageReady(url: String) {
        if (!active || !canInteract() || !SztuLoginPages.canUseRememberedTimetableLogin(url)) return
        // Returning to the login form means the previous submission did not sign in.
        discard()
        if (supported && !injectAtStart) view.evaluateJavascript(script, null)
        if (!store.remembered.value) return
        val token = document
        val revision = store.revision()
        scope.launch {
            val saved = withContext(Dispatchers.IO) { store.load() } ?: return@launch
            if (active && canInteract() && token == document && view.url == url && store.revision() == revision) {
                view.evaluateJavascript(SztuLoginPages.fillManualTimetableForm(saved.username, saved.password), null)
            }
        }
    }

    fun take(): ManualTimetableSubmission? {
        val value = pending?.takeIf { SystemClock.elapsedRealtime() - submittedAt < 5 * 60_000L }
        discard()
        return value
    }

    fun discard() { pending = null }

    fun close() {
        active = false
        discard()
    }

    private companion object {
        const val BRIDGE = "OvOAcademicSubmission"
    }
}
