package com.sztu.life.login

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.sztu.life.net.SztuUrls
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SessionKind

/**
 * Visible login WebView. The user completes SSO/captcha/2FA themselves; after the success page
 * is detected, the session is captured for the native HTTP data layer. Academic credentials
 * submitted in the visible form may be remembered after the caller verifies the timetable.
 */
class WebLoginActivity : ComponentActivity() {

    private var webView: WebView? = null
    private lateinit var kind: SessionKind
    private var viewOnly = false
    private var academicForm: ManualTimetableForm? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = when (intent.getStringExtra(EXTRA_SERVICE)) {
            SERVICE_CAMPUS -> SessionKind.CAMPUS_CARD
            else -> SessionKind.TIMETABLE
        }
        if (!com.ovolife.app.templateApp.services.consent.allows(kind)) {
            finish()
            return
        }
        viewOnly = intent.getBooleanExtra(EXTRA_VIEW_ONLY, false)
        val view = try {
            WebView(this)
        } catch (error: Throwable) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, getString(R.string.web_login_create_failed)))
            finish()
            return
        }
        webView = view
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
        if (!viewOnly && kind == SessionKind.TIMETABLE && intent.hasExtra(EXTRA_MANUAL_LOGIN)) {
            academicForm = ManualTimetableForm(view, templateApp.services.timetableCredential, lifecycleScope) {
                view === webView && !isFinishing && !isDestroyed && templateApp.services.consent.allows(kind)
            }
        }
        view.webViewClient = object : WebViewClient() {
            private var mainFrameFailed = false

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                mainFrameFailed = false
                academicForm?.pageStarted()
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (mainFrameFailed || isFinishing || isDestroyed || view !== webView || url != view.url) return
                academicForm?.pageReady(url)
                when (kind) {
                    SessionKind.TIMETABLE -> {
                        if (SztuUrls.isJwxtReadyUrl(url)) finishWithSession(kind)
                    }
                    SessionKind.CAMPUS_CARD -> {
                        if (!SztuUrls.isCampusReadyUrl(url) || viewOnly) return
                        view.evaluateJavascript(
                            "(function(){return document.getElementById('loginForm') ? 'login' : 'ready';})()",
                        ) { raw ->
                            if (!isFinishing && !isDestroyed && view === webView && view.url == url && raw?.contains("ready") == true) {
                                finishWithSession(kind)
                            }
                        }
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (url.startsWith("about:")) return false
                SztuUrls.upgradeToHttps(url)?.let { upgraded ->
                    view.loadUrl(upgraded)
                    return true
                }
                if (SztuUrls.isAllowedLoginUrl(url)) return false
                Toast.makeText(this@WebLoginActivity, getString(R.string.web_navigation_external_blocked), Toast.LENGTH_SHORT).show()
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
                    academicForm?.discard()
                    android.util.Log.w("WebLogin", "Page error code: ${error.errorCode}")
                    Toast.makeText(
                        this@WebLoginActivity,
                        getString(R.string.web_login_connection_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) {
                    mainFrameFailed = true
                    academicForm?.discard()
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                destroyWebView()
                setResult(Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, getString(R.string.web_login_render_process_gone)))
                finish()
                return true
            }
        }
        if (!viewOnly) WebCookieCleaner.clear(kind)
        val root = FrameLayout(this).apply {
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                academicForm?.discard()
                val current = webView
                if (current?.canGoBack() == true) current.goBack() else {
                    setResult(Activity.RESULT_CANCELED)
                    finish()
                }
            }
        })
        view.loadUrl(
            when (kind) {
                SessionKind.TIMETABLE -> SztuUrls.JWXT_HOME
                SessionKind.CAMPUS_CARD -> SztuUrls.CAMPUS_QR
            },
        )
    }

    private fun finishWithSession(kind: SessionKind) {
        val submission = academicForm?.take()
        if (!LoginSessionCapture.captureAndSave(this, kind, submission?.credential?.username)) {
            Toast.makeText(this, getString(R.string.web_login_no_session), Toast.LENGTH_LONG).show()
            return
        }
        ManualTimetableLoginHandoff.offer(intent.getStringExtra(EXTRA_MANUAL_LOGIN), submission)
        setResult(Activity.RESULT_OK)
        finish()
    }

    private fun destroyWebView() {
        academicForm?.close()
        academicForm = null
        webView?.let { view ->
            runCatching {
                view.stopLoading()
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
        }
        webView = null
    }

    override fun onDestroy() {
        destroyWebView()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SERVICE = "service"
        const val EXTRA_ERROR = "error"
        const val EXTRA_VIEW_ONLY = "view_only"
        internal const val EXTRA_MANUAL_LOGIN = "manual_login_request"
        const val SERVICE_TIMETABLE = "timetable"
        const val SERVICE_CAMPUS = "campus"

        fun intent(context: Context, service: String): Intent =
            Intent(context, WebLoginActivity::class.java).putExtra(EXTRA_SERVICE, service)

        fun campusViewIntent(context: Context): Intent =
            intent(context, SERVICE_CAMPUS).putExtra(EXTRA_VIEW_ONLY, true)
    }
}
