package com.sztu.life.login

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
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
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.TemplateTheme
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.net.SztuUrls
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SessionKind
import com.sztu.life.ui.AppTextField
import org.json.JSONObject
import org.json.JSONTokener

/** Native login form that fills and submits the controlled WebView without exposing the page. */
class LoginFormActivity : ComponentActivity() {

    private var kind: SessionKind = SessionKind.TIMETABLE
    private var webView: WebView? = null
    private var ui by mutableStateOf(LoginFormUiState())
    private var username by mutableStateOf("")
    private var password by mutableStateOf("")
    private var captcha by mutableStateOf("")
    private var submitted = false
    private var webShown = false
    private var manualPending = false
    private var pageToken = 0
    private var destroyed = false
    private var detectionRunnable: Runnable? = null
    private var loadTimeoutRunnable: Runnable? = null
    private var postSubmitRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())
    private val manualLoginLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            setResult(Activity.RESULT_OK)
        } else {
            setResult(result.resultCode, result.data)
        }
        finish()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = when (intent.getStringExtra(EXTRA_SERVICE)) {
            SERVICE_CAMPUS -> SessionKind.CAMPUS_CARD
            else -> SessionKind.TIMETABLE
        }
        val accountKind = if (kind == SessionKind.CAMPUS_CARD) AccountKind.CAMPUS_CARD else AccountKind.TIMETABLE
        username = runCatching { SecureAccountStore(this).username(accountKind) }.getOrNull().orEmpty()
        setContent {
            CompositionLocalProvider(LocalUiMode provides UiMode.Material) {
                TemplateTheme(uiMode = UiMode.Material) {
                    LoginFormScreen(
                        title = stringResource(
                            if (kind == SessionKind.CAMPUS_CARD) R.string.login_form_title_campus
                            else R.string.login_form_title_timetable,
                        ),
                        state = ui,
                        username = username,
                        onUsernameChange = { username = it },
                        password = password,
                        onPasswordChange = { password = it },
                        captcha = captcha,
                        onCaptchaChange = { captcha = it },
                        onSubmit = ::submit,
                        onCancel = ::cancelLogin,
                        onRetry = ::retryPage,
                        onManualLogin = ::openManualLogin,
                    )
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val view = webView
                if (webShown && view?.canGoBack() == true) {
                    view.goBack()
                } else {
                    cancelLogin()
                }
            }
        })
        createAndLoadWebView()
    }

    override fun onStart() {
        super.onStart()
        webView?.onResume()
    }

    override fun onStop() {
        webView?.onPause()
        super.onStop()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createAndLoadWebView() {
        val view = try {
            WebView(this)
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
                Toast.makeText(this@LoginFormActivity, getString(R.string.web_navigation_external_blocked), Toast.LENGTH_SHORT).show()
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
        addContentView(view, FrameLayout.LayoutParams(1, 1))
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
                    if (kind == SessionKind.CAMPUS_CARD && result.optBoolean("hasCaptcha", false) && data == null) {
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
        view.evaluateJavascript(
            SztuLoginPages.injectScript(kind, username.trim(), password, captcha),
        ) { raw ->
            if (destroyed || isFinishing || view !== webView) return@evaluateJavascript
            val result = parseJsObject(raw)
            if (result?.optBoolean("ok", false) == true) {
                postSubmitRunnable = Runnable {
                    if (!destroyed && submitted) {
                        ui = ui.copy(submitting = false)
                        showWebView()
                    }
                }
                handler.postDelayed(postSubmitRunnable!!, 12_000)
            } else {
                submitted = false
                ui = ui.copy(
                    submitting = false,
                    error = getString(R.string.login_form_inject_failed),
                )
            }
        }
    }

    private fun finishWithSession() {
        stopPageWork()
        if (destroyed || isFinishing || manualPending) return
        if (!LoginSessionCapture.captureAndSave(this, kind)) {
            submitted = false
            ui = ui.copy(
                submitting = false,
                error = getString(R.string.web_login_no_session),
            )
            showWebView()
            return
        }
        clearCredentials()
        setResult(Activity.RESULT_OK)
        finish()
    }

    private fun cancelLogin() {
        clearCredentials()
        stopPageWork()
        setResult(Activity.RESULT_CANCELED)
        finish()
    }

    private fun retryPage() {
        clearCredentials()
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
        manualLoginLauncher.launch(
            WebLoginActivity.intent(
                this,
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
        Toast.makeText(this, getString(R.string.login_form_web_verification), Toast.LENGTH_LONG).show()
    }

    private fun setWebViewInteractive(view: WebView, interactive: Boolean) {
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
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, getString(R.string.web_login_render_process_gone)))
        finish()
    }

    private fun stopPageWork() {
        detectionRunnable?.let { handler.removeCallbacks(it) }
        detectionRunnable = null
        loadTimeoutRunnable?.let { handler.removeCallbacks(it) }
        loadTimeoutRunnable = null
        postSubmitRunnable?.let { handler.removeCallbacks(it) }
        postSubmitRunnable = null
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

    override fun onDestroy() {
        destroyed = true
        clearCredentials()
        stopPageWork()
        destroyWebView()
        super.onDestroy()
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
    private fun LoginFormScreen(
        title: String,
        state: LoginFormUiState,
        username: String,
        onUsernameChange: (String) -> Unit,
        password: String,
        onPasswordChange: (String) -> Unit,
        captcha: String,
        onCaptchaChange: (String) -> Unit,
        onSubmit: () -> Unit,
        onCancel: () -> Unit,
        onRetry: () -> Unit,
        onManualLogin: () -> Unit,
    ) {
        val captchaBitmap = remember(state.captchaDataUrl) { decodeCaptcha(state.captchaDataUrl) }
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (state.loading && !state.pageReady) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.login_form_loading),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.pageReady) {
                    AppTextField(
                        value = username,
                        onValueChange = onUsernameChange,
                        label = stringResource(R.string.login_form_username),
                        enabled = !state.submitting,
                    )
                    AppTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = stringResource(R.string.login_form_password),
                        password = true,
                        enabled = !state.submitting,
                    )
                    if (state.captchaRequired) {
                        if (captchaBitmap != null) {
                            Image(
                                bitmap = captchaBitmap,
                                contentDescription = stringResource(R.string.login_form_captcha_image),
                                modifier = Modifier
                                    .height(44.dp)
                                    .fillMaxWidth(),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        AppTextField(
                            value = captcha,
                            onValueChange = onCaptchaChange,
                            label = stringResource(R.string.login_form_captcha),
                            enabled = !state.submitting,
                        )
                    }
                }
                state.error?.let { message ->
                    Text(
                        text = message,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Start,
                    )
                }
                if (state.pageReady) {
                    val canSubmit = !state.submitting &&
                        username.isNotBlank() &&
                        password.isNotBlank() &&
                        (!state.captchaRequired || captcha.isNotBlank())
                    Button(
                        onClick = onSubmit,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.submitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                        }
                        Text(
                            stringResource(
                                if (state.submitting) R.string.login_form_submitting else R.string.login_form_submit,
                            ),
                        )
                    }
                } else if (!state.loading) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.login_form_retry))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onManualLogin) {
                        Text(stringResource(R.string.login_form_manual_login))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_SERVICE = "service"
        const val EXTRA_ERROR = "error"
        const val SERVICE_TIMETABLE = "timetable"
        const val SERVICE_CAMPUS = "campus"

        fun intent(context: Context, service: String): Intent =
            Intent(context, LoginFormActivity::class.java).putExtra(EXTRA_SERVICE, service)
    }
}
