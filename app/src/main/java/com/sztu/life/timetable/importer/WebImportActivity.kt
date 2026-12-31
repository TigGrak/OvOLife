package com.sztu.life.timetable.importer

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.sztu.life.login.ManualTimetableForm
import com.sztu.life.net.JwxtHtml
import com.sztu.life.net.SztuUrls
import com.sztu.life.session.SessionKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONTokener

/**
 * Opens the 教务系统 in a WebView so the user can log in through the school SSO. When the
 * timetable page is visible, "导入当前页" parses the rendered table and stores it.
 */
class WebImportActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var academicForm: ManualTimetableForm? = null
    private var address by mutableStateOf(DEFAULT_URL)
    private var importing by mutableStateOf(false)
    private var pageRevision = 0L

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!com.ovolife.app.templateApp.services.consent.allows(SessionKind.TIMETABLE)) {
            finish()
            return
        }
        setContent {
            MaterialTheme {
                WebImportScreen(
                    address = address,
                    onAddressChange = { address = it },
                    onBack = {
                        academicForm?.discard()
                        if (webView?.canGoBack() == true) webView?.goBack() else finish()
                    },
                    onRefresh = { academicForm?.discard(); webView?.reload() },
                    onImport = { importCurrentPage() },
                    importEnabled = !importing,
                    onGo = {
                        if (SztuUrls.isAllowedLoginUrl(address.trim())) {
                            academicForm?.discard()
                            webView?.loadUrl(address.trim())
                        } else {
                            Toast.makeText(this@WebImportActivity, getString(R.string.web_import_https_only), Toast.LENGTH_SHORT).show()
                        }
                    },
                    webViewFactory = { context ->
                        runCatching {
                            WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            academicForm = ManualTimetableForm(this, templateApp.services.timetableCredential, lifecycleScope) {
                                this === webView && !isFinishing && !isDestroyed &&
                                    templateApp.services.consent.allows(SessionKind.TIMETABLE)
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    pageRevision++
                                    academicForm?.pageStarted()
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank() && view === webView && view?.url == url) {
                                        address = url
                                        academicForm?.pageReady(url)
                                    }
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                    if (request.isForMainFrame) academicForm?.discard()
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                                    if (request.isForMainFrame) academicForm?.discard()
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    if (target.startsWith("about:")) return false
                                    SztuUrls.upgradeToHttps(target)?.let { upgraded ->
                                        view?.loadUrl(upgraded)
                                        return true
                                    }
                                    if (SztuUrls.isAllowedLoginUrl(target)) return false
                                    if (request?.isForMainFrame == true) academicForm?.discard()
                                    Toast.makeText(
                                        this@WebImportActivity,
                                        getString(R.string.web_navigation_external_blocked),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return true
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    webView?.destroy()
                                    webView = null
                                    academicForm?.close()
                                    academicForm = null
                                    Toast.makeText(
                                        this@WebImportActivity,
                                        getString(R.string.web_import_render_process_gone),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    finish()
                                    return true
                                }
                            }
                            loadUrl(DEFAULT_URL)
                            webView = this
                            }
                        }.getOrElse { error ->
                            android.util.Log.w("TimetableImport", "Page unavailable: ${error.javaClass.simpleName}")
                            android.widget.TextView(context).apply {
                                text = this@WebImportActivity.getString(R.string.web_import_webview_create_failed)
                                setPadding(32, 32, 32, 32)
                            }
                        }
                    },
                )
            }
        }
    }

    private fun importCurrentPage() {
        if (importing) return
        val view = webView ?: return
        val origin = view.url ?: return
        if (!SztuUrls.isAllowedLoginUrl(origin)) return
        importing = true
        val revision = pageRevision
        fun isCurrent() = !isFinishing && !isDestroyed && webView === view && view.url == origin && pageRevision == revision
        view.evaluateJavascript(JwxtHtml.timetablePageHtml) { raw ->
            if (!isCurrent()) {
                importing = false
                return@evaluateJavascript
            }
            lifecycleScope.launch {
                try {
                    val services = templateApp.services
                    val page = withContext(Dispatchers.Default) {
                        val html = runCatching { (JSONTokener(raw).nextValue() as? String).orEmpty() }.getOrDefault("")
                        if (html.isBlank()) null else {
                            val academic = JwxtHtml.parseTimetable(html)
                            val parsed = academic ?: TimetableHtmlParser.parse(html, term = JwxtHtml.extractTerm(html)).getOrNull()
                            (academic != null) to parsed
                        }
                    }
                    if (!isCurrent()) return@launch
                    if (page == null) {
                        Toast.makeText(this@WebImportActivity, R.string.web_import_read_page_failed, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val (academic, parsed) = page
                    if (parsed == null || parsed.isEmpty) {
                        Toast.makeText(this@WebImportActivity, R.string.web_import_failed, Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    val cookie = CookieManager.getInstance().getCookie(SztuUrls.JWXT_TIMETABLE)?.takeIf { it.isNotBlank() }
                    val enriched = if (cookie != null) services.timetableImporter.enrichManualImport(parsed, cookie) else null
                    if (!isCurrent()) return@launch
                    val submission = academicForm?.take()?.takeIf {
                        cookie != null && academic && SztuUrls.isJwxtReadyUrl(origin)
                    }
                    val saved = withContext(Dispatchers.IO) {
                        synchronized(SessionKind.TIMETABLE) {
                            if (!services.consent.allows(SessionKind.TIMETABLE)) return@synchronized false
                            if (cookie != null) {
                                services.sessions.saveAuthenticated(SessionKind.TIMETABLE, cookie, submission?.credential?.username)
                                services.setTimetableLoginRequired(false)
                            }
                            services.timetableStore.save(
                                (enriched?.timetable ?: parsed).copy(accountScope = services.sessions.timetableScope()),
                                planRead = enriched?.planRead == true,
                                selectionsRead = enriched?.selectionsRead == true,
                            )
                            submission?.let {
                                services.saveTimetableCredential(it.credential, it.revision) {
                                    Toast.makeText(applicationContext, R.string.login_remember_failed, Toast.LENGTH_SHORT).show()
                                }
                            }
                            services.syncTimetableBaseline()
                            true
                        }
                    }
                    if (saved && !isFinishing && !isDestroyed) {
                        Toast.makeText(this@WebImportActivity,
                            getString(R.string.web_import_success, parsed.courses.size), Toast.LENGTH_SHORT).show()
                        finish()
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    if (!isFinishing) Toast.makeText(this@WebImportActivity, R.string.web_import_failed, Toast.LENGTH_LONG).show()
                } finally {
                    importing = false
                }
            }
        }
    }

    override fun onDestroy() {
        academicForm?.close()
        academicForm = null
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_URL = SztuUrls.JWXT_HOME
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebImportScreen(
    address: String,
    onAddressChange: (String) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onImport: () -> Unit,
    importEnabled: Boolean,
    onGo: () -> Unit,
    webViewFactory: (android.content.Context) -> android.view.View,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.web_import_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                    IconButton(onClick = onImport, enabled = importEnabled) {
                        Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.web_import_current_page))
                    }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = address,
                    onValueChange = onAddressChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.web_import_url_label)) },
                )
                TextButton(onClick = onGo) { Text(stringResource(R.string.web_import_go)) }
            }
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier.padding(padding).fillMaxSize(),
            factory = webViewFactory,
        )
    }
}





