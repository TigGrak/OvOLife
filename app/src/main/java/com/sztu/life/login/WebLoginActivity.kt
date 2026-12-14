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
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.ovolife.app.R
import com.sztu.life.net.SztuUrls
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.CookieCodec
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind

/**
 * Visible login WebView. The user completes SSO/captcha/2FA themselves; after the success page
 * is detected, only the per-service cookie header is captured and encrypted for the native HTTP
 * data layer. No password is injected into the page and no hidden WebView is used.
 */
class WebLoginActivity : ComponentActivity() {

    private var webView: WebView? = null
    private lateinit var kind: SessionKind
    private var viewOnly = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = when (intent.getStringExtra(EXTRA_SERVICE)) {
            SERVICE_CAMPUS -> SessionKind.CAMPUS_CARD
            else -> SessionKind.TIMETABLE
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
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                when (kind) {
                    SessionKind.TIMETABLE -> {
                        if (SztuUrls.isJwxtReadyUrl(url)) finishWithSession(kind)
                    }
                    SessionKind.CAMPUS_CARD -> {
                        if (!SztuUrls.isCampusReadyUrl(url) || viewOnly) return
                        view.evaluateJavascript(
                            "(function(){return document.getElementById('loginForm') ? 'login' : 'ready';})()",
                        ) { raw ->
                            if (raw?.contains("ready") == true) finishWithSession(kind)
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
                    Toast.makeText(
                        this@WebLoginActivity,
                        getString(R.string.web_login_connection_failed, error.description),
                        Toast.LENGTH_LONG,
                    ).show()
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
        val manager = CookieManager.getInstance()
        val cookie = if (kind == SessionKind.CAMPUS_CARD) {
            // The campus card portal scopes its cookies to /sso/ and /boss/; the final QR URL
            // only proves the browser session, so save each browser request scope separately.
            val scopes = listOf(
                "/" to SessionKind.CAMPUS_CARD.baseUrl + "/",
                "/sso/" to SessionKind.CAMPUS_CARD.baseUrl + "/sso/",
                "/boss/" to SessionKind.CAMPUS_CARD.baseUrl + "/boss/",
                "/user/showQRcode" to SessionKind.CAMPUS_CARD.cookieUrl,
            ).mapNotNull { (scope, url) ->
                val header = manager.getCookie(url).orEmpty()
                header.takeIf { it.isNotBlank() }?.let { scope to it }
            }
            CookieCodec.encodeScopes(scopes)
        } else {
            manager.getCookie(kind.cookieUrl).orEmpty().ifBlank {
                manager.getCookie(kind.baseUrl + "/").orEmpty()
            }
        }
        if (cookie.isBlank()) {
            Toast.makeText(this, getString(R.string.web_login_no_session), Toast.LENGTH_LONG).show()
            return
        }
        SecureSessionStore(this).save(kind, cookie)
        setResult(Activity.RESULT_OK)
        finish()
    }

    private fun destroyWebView() {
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
        const val SERVICE_TIMETABLE = "timetable"
        const val SERVICE_CAMPUS = "campus"

        fun intent(context: Context, service: String): Intent =
            Intent(context, WebLoginActivity::class.java).putExtra(EXTRA_SERVICE, service)

        fun campusViewIntent(context: Context): Intent =
            intent(context, SERVICE_CAMPUS).putExtra(EXTRA_VIEW_ONLY, true)
    }
}
