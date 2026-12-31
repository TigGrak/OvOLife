package com.sztu.life.login

import android.os.SystemClock
import android.util.AtomicFile
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewFeature
import com.sztu.life.account.AndroidTimetableCredentialKeys
import com.sztu.life.account.TimetableCredential
import com.sztu.life.account.TimetableCredentialSave
import com.sztu.life.account.TimetableCredentialStore
import com.sztu.life.session.SessionKind
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class LoginInjectionInstrumentedTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(ComponentActivity::class.java)

    private lateinit var activity: ComponentActivity
    private val authFormUrl = "https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain"

    @Before
    fun captureActivity() {
        activityRule.scenario.onActivity { activity = it }
    }

    @Test
    fun jwxtFieldsAreFilledAndSubmittedOnlyAfterPageLoad() {
        val html = """
            <html><body style="margin:0">
              <input id="j_username" style="width:200px;height:40px" />
              <input id="j_password" type="password" style="width:200px;height:40px" />
              <button id="loginButton" style="width:100px;height:40px"
                onclick="window.__clicks = (window.__clicks || 0) + 1">Login</button>
            </body></html>
        """.trimIndent()
        val view = loadPage(html, "https://auth.sztu.edu.cn/")
        val result = injectAndParse(
            view,
            SztuLoginPages.injectScript(SessionKind.TIMETABLE, "user", "pass", ""),
        )
        assertTrue(result.optBoolean("ok", false))
        val state = evaluateObject(view, "({user: document.getElementById('j_username').value, password: document.getElementById('j_password').value, clicks: window.__clicks || 0})")
        assertEquals("user", state.getString("user"))
        assertEquals("pass", state.getString("password"))
        assertEquals(1, state.getInt("clicks"))
    }

    @Test
    fun campusStudentAuthIsSelectedBeforeFieldsAreFilled() {
        val html = """
            <html><body style="margin:0">
              <a data-value="rftSigner" onclick="document.getElementById('loginType').value='rftSigner';">学号认证</a>
              <input id="loginType" value="icSigner" style="width:100px;height:30px" />
              <input id="verifyName" value="刷卡认证" style="width:100px;height:30px" />
              <input id="sno" style="width:200px;height:40px" />
              <input id="pwd" type="password" style="width:200px;height:40px" />
              <input id="code" style="width:200px;height:40px" />
              <button id="loginbtn" style="width:100px;height:40px"
                onclick="window.__clicks = (window.__clicks || 0) + 1">Login</button>
            </body></html>
        """.trimIndent()
        val view = loadPage(html, "https://sjdxykt.sztu.edu.cn/sso//login")
        val result = injectAndParse(
            view,
            SztuLoginPages.injectScript(SessionKind.CAMPUS_CARD, "user", "pass", "1234"),
        )
        assertTrue(result.optBoolean("ok", false))
        val state = evaluateObject(
            view,
            "({type: document.getElementById('loginType').value, verify: document.getElementById('verifyName').value, user: document.getElementById('sno').value, password: document.getElementById('pwd').value, code: document.getElementById('code').value, clicks: window.__clicks || 0})",
        )
        assertEquals("rftSigner", state.getString("type"))
        assertEquals("学号", state.getString("verify"))
        assertEquals("user", state.getString("user"))
        assertEquals("pass", state.getString("password"))
        assertEquals("1234", state.getString("code"))
        assertEquals(1, state.getInt("clicks"))
    }

    @Test
    fun injectionRefusesNonSchoolHost() {
        val html = """
            <html><body>
              <input id="j_username" style="width:200px;height:40px" />
              <input id="j_password" type="password" style="width:200px;height:40px" />
              <button id="loginButton" style="width:100px;height:40px">Login</button>
            </body></html>
        """.trimIndent()
        val view = loadPage(html, "https://not-sztu.example/")
        val result = injectAndParse(
            view,
            SztuLoginPages.injectScript(SessionKind.TIMETABLE, "user", "pass", ""),
        )
        assertEquals(false, result.optBoolean("ok", true))
        assertEquals("host", result.optString("reason"))
    }

    @Test
    fun rememberedAcademicFormMustStillMatchAtTheTimeOfAnExplicitSubmit() {
        val localPage = "https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain"
        val view = loadPage(verifiedFixture(), localPage)
        val detected = injectAndParse(view, SztuLoginPages.detectScript(SessionKind.TIMETABLE))
        assertTrue(detected.optBoolean("rememberedForm"))
        val notSubmitted = evaluateObject(view, "({clicks: window.__submitted || 0, filled: !!document.querySelector('#j_password').value})")
        assertEquals(0, notSubmitted.getInt("clicks"))
        assertEquals(false, notSubmitted.getBoolean("filled"))

        val script = SztuLoginPages.injectScript(SessionKind.TIMETABLE, "fixture", "synthetic", "", requireVerifiedTimetableForm = true)
        evaluate(view, "document.querySelector('form').action = 'https://untrusted.invalid/submit'")
        val rejected = injectAndParse(view, script)
        assertEquals("verified_form", rejected.getString("reason"))
        assertEquals(false, evaluateObject(view, "({filled: !!document.querySelector('#j_password').value})").getBoolean("filled"))

        evaluate(view, "document.querySelector('form').action = '/idp/authcenter/ActionAuthChain'")
        assertTrue(injectAndParse(view, script).optBoolean("ok"))
        assertEquals(1, evaluateObject(view, "({clicks: window.__submitted || 0})").getInt("clicks"))
    }

    @Test
    fun verifiedLoginPageAcceptsSchoolAuthEngineOnlyAsSubmissionTarget() {
        val html = verifiedFixture().replace("action='/idp/authcenter/ActionAuthChain'", "action='/idp/AuthnEngine'")
        val view = loadPage(html, authFormUrl)
        assertTrue(injectAndParse(view, SztuLoginPages.detectScript(SessionKind.TIMETABLE)).optBoolean("rememberedForm"))
        val script = SztuLoginPages.injectScript(SessionKind.TIMETABLE, "fixture", "synthetic", "", true)
        assertTrue(injectAndParse(view, script).optBoolean("ok"))
        evaluate(view, "document.querySelector('form').action = '/idp/AuthnEngine/other'")
        assertEquals("verified_form", injectAndParse(view, script).getString("reason"))
        evaluate(view, "document.querySelector('form').action = 'https://untrusted.invalid/idp/AuthnEngine'")
        assertEquals("verified_form", injectAndParse(view, script).getString("reason"))
    }

    @Test
    fun sameHostButDifferentPageOrNonPostFormCannotUseRememberedCredentials() {
        val view = loadPage(verifiedFixture(), "https://auth.sztu.edu.cn/idp/unrelated")
        val script = SztuLoginPages.injectScript(SessionKind.TIMETABLE, "fixture", "synthetic", "", requireVerifiedTimetableForm = true)
        assertEquals("verified_form", injectAndParse(view, script).getString("reason"))
        val wrongMethod = loadPage(verifiedFixture().replace("method='post'", "method='get'"),
            "https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain")
        assertEquals(false, injectAndParse(wrongMethod, SztuLoginPages.detectScript(SessionKind.TIMETABLE)).optBoolean("rememberedForm"))
        assertEquals("verified_form", injectAndParse(wrongMethod, script).getString("reason"))
    }

    private fun verifiedFixture(): String = """
        <form method='post' action='/idp/authcenter/ActionAuthChain'
              onsubmit='event.preventDefault(); window.__submitted = (window.__submitted || 0) + 1;'>
            <input id='j_username'>
            <input id='j_password' type='password'>
            <button id='loginButton' type='submit'>Sign in</button>
        </form>
    """.trimIndent()

    private fun loadPage(
        html: String, baseUrl: String, interceptDocument: Boolean = false, prepare: (WebView) -> Unit = {},
    ): WebView {
        val loaded = AtomicBoolean(false)
        var viewRef: WebView? = null
        onMain {
            val view = WebView(activity).apply {
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        if (interceptDocument && request.isForMainFrame && request.url.toString() == baseUrl) {
                            WebResourceResponse("text/html", "UTF-8", html.byteInputStream())
                        } else null

                    override fun onPageFinished(view: WebView, url: String) {
                        loaded.set(true)
                    }
                }
            }
            viewRef = view
            prepare(view)
            activity.setContentView(view)
            if (interceptDocument) view.loadUrl(baseUrl)
            else view.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", null)
        }
        await { loaded.get() }
        // Allow the WebView to complete its first layout so visibility checks pass.
        SystemClock.sleep(200)
        return requireNotNull(viewRef)
    }

    private fun injectAndParse(view: WebView, script: String): JSONObject {
        val value = evaluate(view, script)
        val parsed = JSONTokener(value).nextValue()
        return when (parsed) {
            is JSONObject -> parsed
            is String -> JSONObject(parsed)
            else -> error("Unexpected injection result: $value")
        }
    }

    private fun evaluateObject(view: WebView, expression: String): JSONObject =
        JSONObject(evaluate(view, expression))

    private fun evaluate(view: WebView, script: String): String {
        val result = AtomicReference<String?>()
        onMain {
            view.evaluateJavascript(script) { value -> result.set(value) }
        }
        await { result.get() != null }
        return requireNotNull(result.get())
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "Timed out waiting for login WebView" }
            SystemClock.sleep(50)
        }
    }

    private fun onMain(block: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    }

    @Test
    fun manualSubmissionIsStagedOnlyAndResetOnRetryOrCancel() {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))
        withManualStore { store ->
            lateinit var form: ManualTimetableForm
            val view = loadPage(verifiedFixture(), authFormUrl, interceptDocument = true) {
                form = ManualTimetableForm(it, store, activity.lifecycleScope) { true }
            }
            try {
                onMain { form.pageReady(authFormUrl) }
                evaluate(view, """
                    document.getElementById('j_username').value='fixture';
                    document.getElementById('j_password').value='synthetic';
                    document.getElementById('loginButton').click();
                """.trimIndent())
                onMain { assertNull(form.take()) } // This fixture prevents the first submit.
                val submit = """
                    var form = document.querySelector('form');
                    form.removeAttribute('onsubmit');
                    form.dispatchEvent(new SubmitEvent('submit', {bubbles:true, cancelable:true}));
                """.trimIndent()
                evaluate(view, submit)
                var captured: ManualTimetableSubmission? = null
                await { onMain { captured = form.take() }; captured != null }
                assertEquals("fixture", captured?.credential?.username)
                assertEquals("synthetic", captured?.credential?.password)
                assertNull(store.load())
                evaluate(view, submit)
                onMain { form.pageReady(authFormUrl); assertNull(form.take()) }
                evaluate(view, submit)
                onMain { form.close(); assertNull(form.take()) }
                assertNull(store.load())
            } finally {
                onMain { form.close() }
            }
        }
    }

    @Test
    fun manualPrefillOnlyFillsEmptyVerifiedFormAndDoesNotSubmit() {
        withManualStore { store ->
            assertEquals(TimetableCredentialSave.Stored,
                store.saveIfCurrent(TimetableCredential("fixture", "synthetic"), store.revision()))
            lateinit var form: ManualTimetableForm
            val view = loadPage(verifiedFixture(), authFormUrl, interceptDocument = true) {
                form = ManualTimetableForm(it, store, activity.lifecycleScope) { true }
            }
            try {
                onMain { form.pageReady(authFormUrl) }
                await { evaluate(view, "document.getElementById('j_username').value") == "\"fixture\"" }
                assertEquals("\"synthetic\"", evaluate(view, "document.getElementById('j_password').value"))
                assertEquals("0", evaluate(view, "window.__submitted || 0"))
                onMain { assertNull(form.take()) }
                val other = loadPage(verifiedFixture(), "https://auth.sztu.edu.cn/idp/unrelated")
                assertEquals("false", evaluate(other, SztuLoginPages.fillManualTimetableForm("fixture", "synthetic")))
            } finally {
                onMain { form.close() }
            }
        }
    }

    private fun withManualStore(test: (TimetableCredentialStore) -> Unit) {
        val id = java.util.UUID.randomUUID().toString()
        val file = File(activity.cacheDir, "academic-fixture-$id")
        val store = TimetableCredentialStore(activity, AtomicFile(file), AndroidTimetableCredentialKeys(id))
        try { test(store) } finally { store.clear() }
    }

    @Test
    fun timetableChallengeStaysOnNativeFormWhenImageIsReadable() {
        val view = loadPage(
            """
            <input id="j_username"><input id="j_password" type="password">
            <input id="j_checkcode"><button id="loginButton">OK</button>
            <img id="checkCodeImage" width="10" height="10">
            <script>document.querySelector("img").src=document.createElement("canvas").toDataURL()</script>
            """.trimIndent(),
            "https://auth.sztu.edu.cn/",
        )
        val state = injectAndParse(view, SztuLoginPages.detectScript(SessionKind.TIMETABLE))
        assertTrue(state.getBoolean("ready"))
        assertTrue(state.getBoolean("hasCaptcha"))
        assertTrue(state.getString("captchaData").startsWith("data:image/png"))
        val result = injectAndParse(view, SztuLoginPages.injectScript(SessionKind.TIMETABLE, "demo", "test", "demo"))
        assertTrue(result.getBoolean("ok"))
        assertTrue(evaluateObject(view, "({filled:document.querySelector('#j_checkcode').value==='demo'})").getBoolean("filled"))
    }
}
