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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.LifecycleStartEffect
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.account.TimetableCredential
import com.sztu.life.net.SztuUrls
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SessionKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener

internal val LocalLoginConsent = androidx.compose.runtime.staticCompositionLocalOf { com.ovolife.app.templateApp.services.consent }
internal val LocalAcademicSignIn = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> {
    error("Academic sign-in host is missing")
}

@Composable
internal fun LoginEntry(
    kind: SessionKind,
    onBusyChange: (Boolean) -> Unit = {},
    onSuccess: () -> Unit,
): () -> Unit {
    val consent = LocalLoginConsent.current
    val access by consent.state.collectAsState()
    var request by rememberSaveable { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestSuccess by rememberUpdatedState(onSuccess)
    var credentialSave by remember { mutableStateOf<Job?>(null) }
    // An interrupted exit may still report its result after the next click.
    request?.takeIf { access.allows(kind) }?.let { id ->
        androidx.compose.runtime.key(id) {
            LoginCard(
                kind = kind,
                onBusyChange = {
                    if (request == id) {
                        busy = it
                        onBusyChange(it || credentialSave != null)
                    }
                },
                onRememberCandidate = { credential, revision ->
                    if (kind == SessionKind.TIMETABLE && request == id) {
                        credentialSave = templateApp.services.rememberVerifiedTimetableLogin(credential, revision)
                        onBusyChange(true)
                    }
                },
            ) { success ->
                if (request == id) {
                    request = null
                    val saving = credentialSave
                    if (success && saving != null) {
                        scope.launch {
                            saving.join()
                            credentialSave = null
                            latestSuccess()
                            onBusyChange(false)
                        }
                    } else if (success) {
                        latestSuccess()
                    }
                }
            }
        }
    }
    return {
        if (!busy && credentialSave == null && consent.request(kind)) {
            request = android.os.SystemClock.elapsedRealtimeNanos()
        }
    }
}

@Composable
internal fun LoginCard(
    kind: SessionKind,
    onBusyChange: (Boolean) -> Unit = {},
    onRememberCandidate: (TimetableCredential, Long) -> Unit = { _, _ -> },
    onResult: (Boolean) -> Unit,
) {
    val activity = requireNotNull(LocalActivity.current)
    val result by rememberUpdatedState(onResult)
    val busy by rememberUpdatedState(onBusyChange)
    val candidate by rememberUpdatedState(onRememberCandidate)
    var manual by rememberSaveable { mutableStateOf(false) }
    val manualRequest = rememberSaveable { java.util.UUID.randomUUID().toString() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val submission = ManualTimetableLoginHandoff.take(manualRequest)
        val loggedIn = it.resultCode == Activity.RESULT_OK
        if (loggedIn && submission != null) candidate(submission.credential, submission.revision)
        result(loggedIn)
    }
    DisposableEffect(manualRequest) {
        onDispose { ManualTimetableLoginHandoff.clear(manualRequest) }
    }
    if (manual) return
    val scope = rememberCoroutineScope()
    val session = remember(activity, kind, scope) {
        LoginSession(activity, kind, scope, { result(it) }, { busy(it) }, { value, revision -> candidate(value, revision) }) { intent ->
            if (kind == SessionKind.TIMETABLE) {
                ManualTimetableLoginHandoff.begin(manualRequest)
                intent.putExtra(WebLoginActivity.EXTRA_MANUAL_LOGIN, manualRequest)
            }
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

/** Only used while an academic detail page is waiting for its expired session. */
internal suspend fun restoreAcademicLogin(
    activity: Activity,
    saved: TimetableCredential,
    current: () -> Boolean,
): Boolean = withContext(Dispatchers.Main) {
    val result = kotlinx.coroutines.CompletableDeferred<Boolean>()
    val session = LoginSession(activity, SessionKind.TIMETABLE, this, { result.complete(it) }, {}, { _, _ -> },
        recovery = saved, stillCurrent = current, launchManual = {})
    try {
        if (!current() || activity.isFinishing || activity.isDestroyed) return@withContext false
        session.start()
        kotlinx.coroutines.withTimeoutOrNull(18_000) { result.await() } ?: false
    } finally {
        session.dispose()
    }
}

private class LoginSession(
    private val activity: Activity,
    private val kind: SessionKind,
    private val scope: CoroutineScope,
    private val onResult: (Boolean) -> Unit,
    private val onBusyChange: (Boolean) -> Unit,
    private val onRememberCandidate: (TimetableCredential, Long) -> Unit,
    private val recovery: TimetableCredential? = null,
    private val stillCurrent: () -> Boolean = { true },
    private val launchManual: (Intent) -> Unit,
) {
    private fun getString(id: Int) = activity.getString(id)
    private val isFinishing get() = activity.isFinishing || activity.isDestroyed
    private var webView: WebView? = null
    private var ui by mutableStateOf(LoginFormUiState())
    private var username by mutableStateOf("")
    private var password by mutableStateOf("")
    private var autoFilled = false
    private var pendingRemember: Pair<TimetableCredential, Long>? = null
    private var academicForm: ManualTimetableForm? = null
    private val credentialStore get() = templateApp.services.timetableCredential
    private var captcha by mutableStateOf("")
    private var submitted = false
    private var webShown by mutableStateOf(false)
    private var visible by mutableStateOf(true)
    private var exited = false
    private var afterExit: (() -> Unit)? = null
    private val exitFallback = Runnable { cardExited() }
    private var closing by mutableStateOf(false)
    private var busyReported = false
    private var manualPending = false
    private var pageToken = 0
    private var destroyed = false
    private var detectionRunnable: Runnable? = null
    private var loadTimeoutRunnable: Runnable? = null
    private var postSubmitRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())

    fun start() {
        if (kind == SessionKind.CAMPUS_CARD) {
            username = runCatching { SecureAccountStore(activity).username(AccountKind.CAMPUS_CARD) }.getOrNull().orEmpty()
        }
        createAndLoadWebView()
    }

    fun resume() = webView?.onResume()
    fun pause() = webView?.onPause()

    fun back() {
        academicForm?.discard()
        val view = webView
        if (webShown && view?.canGoBack() == true) view.goBack() else cancelLogin()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createAndLoadWebView() {
        val view = try {
            WebView(activity)
        } catch (error: Throwable) {
            if (recovery != null) return onResult(false)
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
        if (kind == SessionKind.TIMETABLE) {
            academicForm = ManualTimetableForm(view, credentialStore, scope, observeAtDocumentStart = false) {
                webShown && view === webView && !destroyed && !closing &&
                    templateApp.services.consent.allows(kind)
            }
        }
        view.webViewClient = object : WebViewClient() {
            private var mainFrameFailed = false

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                mainFrameFailed = false
                academicForm?.pageStarted()
                pageToken++
                if (!submitted) {
                    discardPreFill()
                    ui = ui.copy(
                        loading = true,
                        rememberedForm = false,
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
                // WebView also finishes the local error page at the requested campus URL.
                if (mainFrameFailed) return
                if (webShown && SztuLoginPages.canUseRememberedTimetableLogin(url)) pendingRemember = null
                academicForm?.pageReady(url)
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
                if (request.isForMainFrame) {
                    mainFrameFailed = true
                    if (recovery != null) return onResult(false)
                    academicForm?.discard()
                }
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
                        val rememberedForm = kind == SessionKind.TIMETABLE &&
                            result.optBoolean("rememberedForm", false) &&
                            SztuLoginPages.canUseRememberedTimetableLogin(view.url)
                        ui = ui.copy(
                            loading = false,
                            pageReady = true,
                            rememberedForm = rememberedForm,
                            captchaRequired = result.optBoolean("hasCaptcha", false),
                            captchaDataUrl = data,
                            error = null,
                        )
                        loadTimeoutRunnable?.let { handler.removeCallbacks(it) }
                        if (recovery != null) {
                            if (!rememberedForm || ui.captchaRequired || !stillCurrent()) {
                                onResult(false)
                            } else {
                                username = recovery.username
                                password = recovery.password
                                autoFilled = true
                                submit()
                            }
                        } else if (rememberedForm) prefillTimetableOnce(token, view)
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

    private fun prefillTimetableOnce(token: Int, view: WebView) {
        if (username.isNotEmpty() || password.isNotEmpty()) return
        val revision = credentialStore.revision()
        scope.launch {
            val saved = withContext(Dispatchers.IO) { credentialStore.load() } ?: return@launch
            if (destroyed || isFinishing || submitted || webShown || !visible || token != pageToken ||
                view !== webView || !ui.rememberedForm || credentialStore.revision() != revision ||
                !SztuLoginPages.canUseRememberedTimetableLogin(view.url) ||
                username.isNotEmpty() || password.isNotEmpty()
            ) return@launch
            username = saved.username
            password = saved.password
            autoFilled = true
            // Interactive sign-in always waits for a tap.
        }
    }

    private fun discardPreFill() {
        if (autoFilled) {
            username = ""
            password = ""
            autoFilled = false
        }
    }

    private fun submit() {
        if (closing || !visible || !ui.pageReady || ui.submitting) return
        if (username.isBlank() || password.isBlank()) return
        if (ui.captchaRequired && captcha.isBlank()) return
        val view = webView ?: return
        val protected = kind == SessionKind.TIMETABLE && autoFilled
        if (!SztuLoginPages.canInject(view.url, kind) ||
            (protected && (!ui.rememberedForm || !SztuLoginPages.canUseRememberedTimetableLogin(view.url)))
        ) {
            discardPreFill()
            ui = ui.copy(error = getString(R.string.login_form_inject_failed))
            return
        }
        pendingRemember = if (kind == SessionKind.TIMETABLE) {
            TimetableCredential(username.trim(), password) to credentialStore.revision()
        } else null
        submitted = true
        visible = false
        stopPageWork()
        ui = ui.copy(submitting = true, error = null)
        reportBusy(true)
        view.evaluateJavascript(
            SztuLoginPages.injectScript(kind, username.trim(), password, captcha, requireVerifiedTimetableForm = protected),
        ) { raw ->
            if (destroyed || closing || isFinishing || view !== webView) return@evaluateJavascript
            val result = parseJsObject(raw)
            if (result?.optBoolean("ok", false) == true) {
                postSubmitRunnable = Runnable {
                    if (!destroyed && submitted) {
                        ui = ui.copy(submitting = false)
                        reportBusy(false)
                        showWebView()
                    }
                }
                handler.postDelayed(postSubmitRunnable!!, 12_000)
            } else {
                if (recovery != null) return@evaluateJavascript onResult(false)
                submitted = false
                pendingRemember = null
                if (protected) discardPreFill()
                reportBusy(false)
                ui = ui.copy(submitting = false, error = getString(R.string.login_form_inject_failed))
                exited = false
                visible = true
            }
        }
    }

    private fun finishWithSession() {
        stopPageWork()
        if (destroyed || closing || isFinishing || manualPending) return
        recovery?.let { saved ->
            val restored = synchronized(kind) {
                submitted && stillCurrent() && runCatching {
                    LoginSessionCapture.captureAndSave(activity, kind, saved.username)
                }.getOrDefault(false)
            }
            return onResult(restored)
        }
        val manualSubmission = academicForm?.take()
        val verifiedLogin = manualSubmission?.credential?.username ?: pendingRemember?.first?.username
            ?: username.takeIf { kind == SessionKind.TIMETABLE && submitted && !webShown }
        if (!LoginSessionCapture.captureAndSave(activity, kind, verifiedLogin)) {
            submitted = false
            reportBusy(false)
            ui = ui.copy(submitting = false, error = getString(R.string.web_login_no_session))
            showWebView()
            return
        }
        if (manualSubmission != null) {
            onRememberCandidate(manualSubmission.credential, manualSubmission.revision)
        } else pendingRemember?.let { (credentials, revision) -> onRememberCandidate(credentials, revision) }
        complete(true)
    }

    private fun afterCardExit(action: () -> Unit) {
        if (destroyed || closing) return
        closing = true
        stopPageWork()
        if (exited || webShown) {
            action()
        } else {
            afterExit = action
            visible = false
            // A detached popup host may skip its completion callback.
            handler.postDelayed(exitFallback, 600L)
        }
    }

    private fun cardExited() {
        if (visible || destroyed || exited) return
        handler.removeCallbacks(exitFallback)
        exited = true
        val action = afterExit
        afterExit = null
        action?.invoke()
    }

    private fun cancelLogin() = complete(false)

    private fun requestDismiss() {
        if (!submitted && !ui.submitting) cancelLogin()
    }

    private fun retryPage() {
        if (closing) return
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
        afterCardExit {
            clearCredentials()
            destroyWebView()
            launchManual(
                WebLoginActivity.intent(
                    activity,
                    if (kind == SessionKind.CAMPUS_CARD) WebLoginActivity.SERVICE_CAMPUS else WebLoginActivity.SERVICE_TIMETABLE,
                ),
            )
        }
    }

    private fun showWebView() {
        if (recovery != null) return onResult(false)
        discardPreFill()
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
        if (SztuLoginPages.canUseRememberedTimetableLogin(view.url)) pendingRemember = null
        view.url?.let { academicForm?.pageReady(it) }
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
        if (recovery != null) return onResult(false)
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
        pendingRemember = null
        autoFilled = false
        username = ""
        password = ""
        captcha = ""
        ui = ui.copy(captchaDataUrl = null, captchaRequired = false)
    }

    private fun destroyWebView() {
        academicForm?.close()
        academicForm = null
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
        afterCardExit {
            if (!success) WebCookieCleaner.clear(kind)
            dispose()
            onResult(success)
        }
    }

    fun dispose() {
        if (destroyed) return
        destroyed = true
        handler.removeCallbacks(exitFallback)
        afterExit = null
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

    @Composable
    fun Card() {
        if (webShown || destroyed) return
        val state = ui
        val bitmap = remember(state.captchaDataUrl) { decodeCaptcha(state.captchaDataUrl) }
        LoginFormDialog(
            kind = kind,
            show = visible,
            state = state,
            captchaImage = bitmap,
            username = username,
            onUsernameChange = { username = it },
            password = password,
            onPasswordChange = { password = it },
            captcha = captcha,
            onCaptchaChange = { captcha = it },
            onDismissRequest = ::requestDismiss,
            onDismissFinished = ::cardExited,
            onCancel = ::cancelLogin,
            onRetry = ::retryPage,
            onSubmit = ::submit,
            onManual = ::openManualLogin,
        )
    }
}
