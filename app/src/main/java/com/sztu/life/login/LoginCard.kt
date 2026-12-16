package com.sztu.life.login

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.ovolife.app.R
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.net.SztuUrls
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SessionKind
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.AppTextField
import com.sztu.life.ui.rememberPageColors
import org.json.JSONObject
import org.json.JSONTokener

private const val LOGIN_CARD_EXIT_MILLIS = 320L

@Composable
fun LoginCard(
    kind: SessionKind,
    onBusyChange: (Boolean) -> Unit = {},
    onResult: (Boolean) -> Unit,
) {
    val activity = requireNotNull(LocalActivity.current)
    val result by rememberUpdatedState(onResult)
    val busy by rememberUpdatedState(onBusyChange)
    var manual by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        result(it.resultCode == Activity.RESULT_OK)
    }
    if (manual) return
    val session = remember(activity, kind) {
        LoginSession(activity, kind, { result(it) }, { busy(it) }) { intent ->
            manual = true
            launcher.launch(intent)
        }
    }
    DisposableEffect(session) {
        session.start()
        onDispose { session.dispose() }
    }
    LifecycleStartEffect(session) {
        session.resume()
        onStopOrDispose { session.pause() }
    }
    BackHandler { session.back() }
    session.Card()
}

private class LoginSession(
    private val activity: Activity,
    private val kind: SessionKind,
    private val onResult: (Boolean) -> Unit,
    private val onBusyChange: (Boolean) -> Unit,
    private val launchManual: (Intent) -> Unit,
) {
    private fun getString(id: Int) = activity.getString(id)
    private val isFinishing get() = activity.isFinishing || activity.isDestroyed
    private var webView: WebView? = null
    private var ui by mutableStateOf(LoginFormUiState())
    private var username by mutableStateOf("")
    private var password by mutableStateOf("")
    private var captcha by mutableStateOf("")
    private var submitted = false
    private var webShown by mutableStateOf(false)
    private var visible by mutableStateOf(true)
    private var minimized = false
    private var closing = false
    private var closeRunnable: Runnable? = null
    private var busyReported = false
    private var manualPending = false
    private var pageToken = 0
    private var destroyed = false
    private var detectionRunnable: Runnable? = null
    private var loadTimeoutRunnable: Runnable? = null
    private var postSubmitRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())

    fun start() {
        val accountKind = if (kind == SessionKind.CAMPUS_CARD) AccountKind.CAMPUS_CARD else AccountKind.TIMETABLE
        username = runCatching { SecureAccountStore(activity).username(accountKind) }.getOrNull().orEmpty()
        createAndLoadWebView()
    }

    fun resume() = webView?.onResume()
    fun pause() = webView?.onPause()

    fun back() {
        val view = webView
        if (webShown && view?.canGoBack() == true) view.goBack() else cancelLogin()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createAndLoadWebView() {
        val view = try {
            WebView(activity)
        } catch (error: Throwable) {
            ui = ui.copy(loading = false, error = getString(R.string.web_login_create_failed))
            return
        }
        webView = view
        view.tag = "ovolife-login-webview"
        setWebViewInteractive(view, false)
        view.setBackgroundColor(android.graphics.Color.WHITE)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, false)
        }
        WebView.setWebContentsDebuggingEnabled(false)
        view.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                pageToken++
                if (!submitted) {
                    ui = ui.copy(
                        loading = true,
                        pageReady = false,
                        captchaRequired = false,
                        captchaDataUrl = null,
                        error = null,
                    )
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (destroyed || isFinishing || webView !== view || view.url != url) return
                if (maybeLoggedIn(view, url)) return
                if (submitted) return
                if (!SztuUrls.isAllowedLoginUrl(url)) return
                val token = pageToken
                scheduleDetection(token)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (url.startsWith("about:")) return false
                SztuUrls.upgradeToHttps(url)?.let { upgraded ->
                    view.loadUrl(upgraded)
                    return true
                }
                if (SztuUrls.isAllowedLoginUrl(url)) return false
                Toast.makeText(activity, getString(R.string.web_navigation_external_blocked), Toast.LENGTH_SHORT).show()
                return true
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                super.onReceivedError(view, request, error)
                if (request.isForMainFrame && !submitted && !ui.pageReady) {
                    stopPageWork()
                    ui = ui.copy(
                        loading = false,
                        error = getString(R.string.login_form_page_unavailable),
                    )
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                handleRenderProcessGone()
                return true
            }
        }
        WebCookieCleaner.clear(kind)
        // Keep the form out of accessibility, focus and autofill while the native card is open.
        view.alpha = 0f
        activity.addContentView(view, FrameLayout.LayoutParams(1, 1))
        view.loadUrl(
            when (kind) {
                SessionKind.TIMETABLE -> SztuUrls.JWXT_HOME
                SessionKind.CAMPUS_CARD -> SztuUrls.CAMPUS_QR
            },
        )
        loadTimeoutRunnable = Runnable {
            if (!destroyed && !submitted && !ui.pageReady) {
                stopPageWork()
                ui = ui.copy(
                    loading = false,
                    error = getString(R.string.login_form_page_unavailable),
                )
            }
        }
        handler.postDelayed(loadTimeoutRunnable!!, 30_000)
    }

    private fun maybeLoggedIn(view: WebView, url: String): Boolean {
        return when (kind) {
            SessionKind.TIMETABLE -> {
                if (!SztuUrls.isJwxtReadyUrl(url)) return false
                finishWithSession()
                true
            }
            SessionKind.CAMPUS_CARD -> {
                if (!SztuUrls.isCampusReadyUrl(url)) return false
                val token = pageToken
                view.evaluateJavascript(
                    "(function(){return document.getElementById('loginForm') ? 'login' : 'ready';})()",
                ) { raw ->
                    if (destroyed || isFinishing || view !== webView || view.url != url || token != pageToken) return@evaluateJavascript
                    if (raw?.contains("ready") == true) {
                        finishWithSession()
                    } else if (!submitted) {
                        scheduleDetection(token)
                    }
                }
                true
            }
        }
    }

    private fun scheduleDetection(token: Int) {
        detectionRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable { detectLoginPage(token) }
        detectionRunnable = runnable
        handler.postDelayed(runnable, 350)
    }

    private fun detectLoginPage(token: Int) {
        if (destroyed || isFinishing || submitted || token != pageToken || ui.pageReady) return
        val view = webView ?: return
        if (!SztuLoginPages.canInject(view.url, kind)) return
        view.evaluateJavascript(SztuLoginPages.detectScript(kind)) { raw ->
            if (destroyed || isFinishing || submitted || token != pageToken || ui.pageReady) return@evaluateJavascript
            val result = parseJsObject(raw) ?: run {
                scheduleDetection(token)
                return@evaluateJavascript
            }
            when {
                result.optBoolean("ready", false) -> {
                    val data = result.optString("captchaData", "").takeIf { it.isNotBlank() }
                    if (result.optBoolean("hasCaptcha", false) && data == null) {
                        ui = ui.copy(
                            loading = false,
                            error = getString(R.string.login_form_captcha_unavailable),
                        )
                        showWebView()
                    } else {
                        ui = ui.copy(
                            loading = false,
                            pageReady = true,
                            captchaRequired = result.optBoolean("hasCaptcha", false),
                            captchaDataUrl = data,
                            error = null,
                        )
                        loadTimeoutRunnable?.let { handler.removeCallbacks(it) }
                    }
                }
                result.optBoolean("requiresManual", false) -> {
                    ui = ui.copy(
                        loading = false,
                        error = getString(
                            if (kind == SessionKind.CAMPUS_CARD) R.string.login_form_captcha_unavailable
                            else R.string.login_form_form_unavailable,
                        ),
                    )
                    showWebView()
                }
                else -> {
                    if (result.optBoolean("pendingCaptcha", false) ||
                        result.optString("reason", "") == "ready_pending"
                    ) {
                        scheduleDetection(token)
                    } else {
                        scheduleDetection(token)
                    }
                }
            }
        }
    }

    private fun submit() {
        if (!ui.pageReady || ui.submitting) return
        if (username.isBlank() || password.isBlank()) return
        if (ui.captchaRequired && captcha.isBlank()) return
        val view = webView ?: return
        if (!SztuLoginPages.canInject(view.url, kind)) {
            ui = ui.copy(error = getString(R.string.login_form_inject_failed))
            return
        }
        submitted = true
        stopPageWork()
        ui = ui.copy(submitting = true, error = null)
        reportBusy(true)
        view.evaluateJavascript(
            SztuLoginPages.injectScript(kind, username.trim(), password, captcha),
        ) { raw ->
            if (destroyed || isFinishing || view !== webView) return@evaluateJavascript
            val result = parseJsObject(raw)
            if (result?.optBoolean("ok", false) == true) {
                postSubmitRunnable = Runnable {
                    if (!destroyed && submitted) {
                        ui = ui.copy(submitting = false)
                        reportBusy(false)
                        if (minimized) {
                            Toast.makeText(
                                activity,
                                R.string.login_form_page_unavailable,
                                Toast.LENGTH_LONG,
                            ).show()
                            complete(false)
                        } else {
                            showWebView()
                        }
                    }
                }
                handler.postDelayed(postSubmitRunnable!!, 12_000)
            } else {
                submitted = false
                reportBusy(false)
                if (minimized) {
                    Toast.makeText(activity, R.string.login_form_inject_failed, Toast.LENGTH_LONG).show()
                    complete(false)
                } else {
                    ui = ui.copy(
                        submitting = false,
                        error = getString(R.string.login_form_inject_failed),
                    )
                }
            }
        }
    }

    private fun finishWithSession() {
        stopPageWork()
        if (destroyed || closing || isFinishing || manualPending) return
        if (!LoginSessionCapture.captureAndSave(activity, kind)) {
            submitted = false
            reportBusy(false)
            if (minimized) {
                Toast.makeText(activity, R.string.web_login_no_session, Toast.LENGTH_LONG).show()
                complete(false)
            } else {
                ui = ui.copy(
                    submitting = false,
                    error = getString(R.string.web_login_no_session),
                )
                showWebView()
            }
            return
        }
        clearCredentials()
        complete(true)
    }

    private fun cancelLogin() {
        if (destroyed || closing) return
        closing = true
        visible = false
        minimized = false
        stopPageWork()
        destroyWebView()
        val runnable = Runnable {
            closeRunnable = null
            complete(false)
        }
        closeRunnable = runnable
        handler.postDelayed(runnable, LOGIN_CARD_EXIT_MILLIS)
    }

    private fun requestDismiss() {
        if (destroyed || closing) return
        if (submitted || ui.submitting) {
            minimized = true
            visible = false
        } else {
            cancelLogin()
        }
    }

    private fun retryPage() {
        captcha = ""
        submitted = false
        webShown = false
        ui = LoginFormUiState(loading = true)
        destroyWebView()
        createAndLoadWebView()
    }

    private fun openManualLogin() {
        if (manualPending) return
        manualPending = true
        clearCredentials()
        stopPageWork()
        destroyWebView()
        launchManual(
            WebLoginActivity.intent(
                activity,
                if (kind == SessionKind.CAMPUS_CARD) WebLoginActivity.SERVICE_CAMPUS else WebLoginActivity.SERVICE_TIMETABLE,
            ),
        )
    }

    private fun showWebView() {
        val view = webView ?: run {
            ui = ui.copy(error = getString(R.string.login_form_page_unavailable))
            return
        }
        val params = view.layoutParams ?: FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        params.width = ViewGroup.LayoutParams.MATCH_PARENT
        params.height = ViewGroup.LayoutParams.MATCH_PARENT
        view.layoutParams = params
        view.visibility = View.VISIBLE
        view.alpha = 1f
        setWebViewInteractive(view, true)
        view.bringToFront()
        view.requestLayout()
        view.requestFocus()
        webShown = true
        Toast.makeText(activity, getString(R.string.login_form_web_verification), Toast.LENGTH_LONG).show()
    }

    private fun setWebViewInteractive(view: WebView, interactive: Boolean) {
        view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        view.isFocusable = interactive
        view.isFocusableInTouchMode = interactive
        view.descendantFocusability = if (interactive) {
            ViewGroup.FOCUS_AFTER_DESCENDANTS
        } else {
            ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        view.importantForAccessibility = if (interactive) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    private fun handleRenderProcessGone() {
        clearCredentials()
        stopPageWork()
        destroyWebView()
        Toast.makeText(activity, R.string.web_login_render_process_gone, Toast.LENGTH_LONG).show()
        complete(false)
    }

    private fun stopPageWork() {
        detectionRunnable?.let { handler.removeCallbacks(it) }
        detectionRunnable = null
        loadTimeoutRunnable?.let { handler.removeCallbacks(it) }
        loadTimeoutRunnable = null
        postSubmitRunnable?.let { handler.removeCallbacks(it) }
        postSubmitRunnable = null
    }

    private fun reportBusy(busy: Boolean) {
        if (busyReported == busy) return
        busyReported = busy
        onBusyChange(busy)
    }

    private fun clearCredentials() {
        username = ""
        password = ""
        captcha = ""
        ui = ui.copy(captchaDataUrl = null, captchaRequired = false)
    }

    private fun destroyWebView() {
        pageToken++
        webView?.let { view ->
            runCatching {
                view.stopLoading()
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
        }
        webView = null
        webShown = false
    }

    private fun complete(success: Boolean) {
        if (destroyed) return
        closeRunnable?.let { handler.removeCallbacks(it) }
        closeRunnable = null
        reportBusy(false)
        if (!success) WebCookieCleaner.clear(kind)
        dispose()
        onResult(success)
    }

    fun dispose() {
        if (destroyed) return
        destroyed = true
        closeRunnable?.let { handler.removeCallbacks(it) }
        closeRunnable = null
        reportBusy(false)
        clearCredentials()
        stopPageWork()
        destroyWebView()
    }

    private fun parseJsObject(raw: String?): JSONObject? {
        val value = runCatching { JSONTokener(raw ?: return null).nextValue() }.getOrNull() ?: return null
        return when (value) {
            is JSONObject -> value
            is String -> runCatching { JSONObject(value) }.getOrNull()
            else -> null
        }
    }

    private fun decodeCaptcha(dataUrl: String?): ImageBitmap? {
        if (dataUrl.isNullOrBlank()) return null
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return null
        return runCatching {
            val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    private data class LoginFormUiState(
        val loading: Boolean = true,
        val pageReady: Boolean = false,
        val captchaRequired: Boolean = false,
        val captchaDataUrl: String? = null,
        val submitting: Boolean = false,
        val error: String? = null,
    )

    @Composable
    fun Card() {
        if (webShown || destroyed) return
        val state = ui
        val colors = rememberPageColors()
        val bitmap = remember(state.captchaDataUrl) { decodeCaptcha(state.captchaDataUrl) }
        val canSubmit = state.pageReady && !state.submitting && username.isNotBlank() &&
            password.isNotBlank() && (!state.captchaRequired || captcha.isNotBlank())
        AppDialog(
            show = visible,
            title = stringResource(
                if (kind == SessionKind.CAMPUS_CARD) R.string.login_form_title_campus
                else R.string.login_form_title_timetable,
            ),
            onDismissRequest = ::requestDismiss,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppTextField(username, { username = it }, stringResource(R.string.login_form_username),
                    enabled = !state.submitting)
                AppTextField(password, { password = it }, stringResource(R.string.login_form_password),
                    password = true, enabled = !state.submitting)
                if (state.captchaRequired && bitmap != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppTextField(captcha, { captcha = it }, stringResource(R.string.login_form_captcha),
                            enabled = !state.submitting, modifier = Modifier.weight(1f))
                        Image(bitmap, stringResource(R.string.login_form_captcha_image),
                            modifier = Modifier.padding(start = 8.dp).size(110.dp, 52.dp),
                            contentScale = ContentScale.Fit)
                    }
                }
                if (state.loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = colors.onSurfaceVariant,
                            strokeWidth = 2.dp,
                        )
                        Text(stringResource(R.string.login_form_loading), Modifier.padding(start = 8.dp),
                            color = colors.onBackground)
                    }
                }
                state.error?.let { Text(it, color = colors.error) }
                TextButton(onClick = ::openManualLogin, enabled = !state.submitting) {
                    Text(stringResource(R.string.login_form_manual_login), color = colors.primary)
                }
                val retry = !state.loading && !state.pageReady
                AppDialogActions(
                    confirmText = stringResource(when {
                        retry -> R.string.login_form_retry
                        state.submitting -> R.string.login_form_submitting
                        else -> R.string.login_form_submit
                    }),
                    confirmEnabled = retry || canSubmit,
                    onConfirm = { if (retry) retryPage() else submit() },
                    onDismiss = ::cancelLogin,
                )
            }
        }
    }
}
