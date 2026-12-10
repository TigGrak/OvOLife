package com.sztu.life.timetable.importer

import android.annotation.SuppressLint
import android.os.Bundle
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.ovolife.app.templateApp
import com.sztu.life.notification.ReminderScheduler
import kotlinx.coroutines.launch
import org.json.JSONTokener

/**
 * Opens the 教务系统 in a WebView so the user can log in through the school SSO. When the
 * timetable page is visible, "导入当前页" parses the rendered table and stores it.
 */
class WebImportActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var address by mutableStateOf(DEFAULT_URL)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WebImportScreen(
                    address = address,
                    onAddressChange = { address = it },
                    onBack = { if (webView?.canGoBack() == true) webView?.goBack() else finish() },
                    onRefresh = { webView?.reload() },
                    onImport = { importCurrentPage() },
                    onGo = { webView?.loadUrl(address) },
                    webViewFactory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) address = url
                                }
                            }
                            loadUrl(DEFAULT_URL)
                            webView = this
                        }
                    },
                )
            }
        }
    }

    private fun importCurrentPage() {
        val view = webView ?: return
        view.evaluateJavascript("document.documentElement.outerHTML") { raw ->
            val html = runCatching {
                (JSONTokener(raw).nextValue() as? String).orEmpty()
            }.getOrDefault("")
            if (html.isBlank()) {
                Toast.makeText(this, "无法读取页面内容", Toast.LENGTH_SHORT).show()
                return@evaluateJavascript
            }
            TimetableHtmlParser.parse(html)
                .onSuccess { timetable ->
                    runCatching {
            com.sztu.life.timetable.sync.SemesterApi.syncBaseline(com.ovolife.app.templateApp.services)
        }
        templateApp.services.timetableStore.save(timetable)
                    ReminderScheduler.reschedule(this)
                    lifecycleScope.launch {
                        com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(this@WebImportActivity)
                    }
                    Toast.makeText(this, "已导入 ${timetable.courses.size} 门课程", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .onFailure { error ->
                    Toast.makeText(
                        this,
                        error.message ?: "导入失败，请确认已打开课表页",
                        Toast.LENGTH_LONG,
                    ).show()
                }
        }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_URL = "https://jwxt.sztu.edu.cn"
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
    onGo: () -> Unit,
    webViewFactory: (android.content.Context) -> WebView,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("教务系统") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
                    }
                    IconButton(onClick = onImport) {
                        Icon(Icons.Rounded.Download, contentDescription = "导入当前页")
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
                    label = { Text("教务系统网址") },
                )
                TextButton(onClick = onGo) { Text("前往") }
            }
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier.padding(padding).fillMaxSize(),
            factory = webViewFactory,
        )
    }
}





