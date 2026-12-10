package com.sztu.life.timetable.importer

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.sztu.life.SztuServices
import com.sztu.life.account.AccountKind
import com.sztu.life.notification.ReminderScheduler
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Runs the JWXT SSO + timetable fetch in a 1×1 hidden WebView attached to the activity. The user
 * only sees the in-app login dialog; the web page is never shown. When the auto attempt fails the
 * caller can offer [WebImportActivity] as a manual fallback.
 */
class AutoImportRunner(
    private val activity: ComponentActivity,
    private val services: SztuServices,
    private val username: String,
    private val password: String,
    private val onSuccess: (count: Int) -> Unit,
    private val onFailure: (String) -> Unit,
) {
    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var finished = false
    private var navigating = false
    private var extracting = false
    private var loginAttempted = false
    private var expectingExams = false
    private var pendingTimetable: com.sztu.life.timetable.model.Timetable? = null
    private var examSaved = false

    private val timeout = Runnable { fail("自动登录超时，可能需要短信或扫码验证") }

    fun start() {
        android.util.Log.d("AutoImport", "start")
        val view = createWebView()
        webView = view
        activity.addContentView(view, ViewGroup.LayoutParams(1, 1))
        view.loadUrl(JWXT_HOME)
        handler.postDelayed(timeout, 40_000)
    }

    fun cancel() = finish()

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView = WebView(activity).apply {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        WebView.setWebContentsDebuggingEnabled(false)
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                android.util.Log.d("AutoImport", "page: $url")
                when {
                    url.contains("authcenter") || url.contains("Logon.do") -> {
                        android.util.Log.d("AutoImport", "login page: $url")
                        tryLogin(view)
                    }
                    url.contains("xsMain.htmlx") -> {
                        if (!navigating) {
                            navigating = true
                            view.postDelayed({ view.loadUrl(TIMETABLE_URL) }, 900)
                        }
                    }
                    url.contains("xskb_list.do") -> {
                        android.util.Log.d("AutoImport", "timetable page")
                        if (!extracting) view.postDelayed({ capture(view) }, 1_200)
                    }
                    url.contains("xsksap_list") || url.contains("xsksap_query") -> {
                        if (expectingExams && !extracting) {
                            extracting = true
                            view.postDelayed({ captureExams(view) }, 1_200)
                        }
                    }
                }
            }

            override fun onReceivedError(view: WebView, errorCode: Int, description: String, failingUrl: String?) {
                super.onReceivedError(view, errorCode, description, failingUrl)
                fail("无法连接教务系统（$description）")
            }
        }
    }

    private fun tryLogin(view: WebView) {
        if (loginAttempted) return
        loginAttempted = true
        val user = JSONObject.quote(username)
        val pass = JSONObject.quote(password)
        view.evaluateJavascript(
            """
            (function() {
              function visible(el) { return el && (el.offsetWidth || el.offsetHeight || el.getClientRects().length); }
              var users = Array.prototype.slice.call(document.querySelectorAll('#j_username'));
              var passes = Array.prototype.slice.call(document.querySelectorAll('#j_password'));
              var u = users.find(visible) || users[0];
              var p = passes.find(visible) || passes[0];
              if (!u || !p) return false;
              function setValue(el, value) {
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                setter.call(el, value);
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
              }
              setValue(u, $user);
              setValue(p, $pass);
              var button = document.querySelector('#loginButton');
              if (button) button.click();
              return true;
            })();
            """.trimIndent(),
            null,
        )
    }

    private fun capture(view: WebView) {
        extracting = true
        view.evaluateJavascript(SztuTimetableTablesParser.EXTRACT_JS) { result ->
            runCatching {
                val decoded = JSONTokener(result).nextValue() as? String
                if (decoded.isNullOrBlank()) {
                    fail("没有读取到课表表格")
                    return@evaluateJavascript
                }
                val obj = JSONObject(decoded)
                val term = obj.optString("term")
                val rowsJson = obj.optJSONArray("rows") ?: JSONArray()
                val rows = buildList {
                    for (i in 0 until rowsJson.length()) {
                        val row = rowsJson.optJSONArray(i) ?: continue
                        add(buildList { for (j in 0 until row.length()) add(row.optString(j, "")) })
                    }
                }
                val timetable = SztuTimetableTablesParser.parse(rows = rows, term = term)
                    ?: throw IllegalStateException("教务页面没有解析到课程")
                runCatching {
                    com.sztu.life.timetable.sync.SemesterApi.syncBaseline(com.ovolife.app.templateApp.services)
                }
                val baseline = com.sztu.life.timetable.data.FeaturePreferencesStore(activity)
                    .values.value.semesterStart.ifBlank { timetable.firstMonday }
                var examFinished = false
                fun finishImport(exams: List<com.sztu.life.timetable.model.Course>) {
                    if (examFinished || examSaved) return
                    examFinished = true
                    examSaved = true
                    val merged = timetable.copy(courses = timetable.courses + exams)
                    services.timetableStore.save(merged)
                    services.accounts.save(AccountKind.TIMETABLE, username, password)
                    ReminderScheduler.reschedule(activity)
                    activity.lifecycleScope.launch {
                        com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(activity)
                    }
                    succeed(merged.courses.size)
                }
                pendingTimetable = timetable
                expectingExams = true
                handler.postDelayed({ finishImport(emptyList()) }, 12_000)
                val semester = term.ifBlank {
                    com.sztu.life.timetable.data.FeaturePreferencesStore(activity)
                        .values.value.semesterStart
                }
                extracting = false
                view.loadUrl(EXAM_URL + "?xnxqid=" + android.net.Uri.encode(semester))
            }.onFailure { error ->
                fail("课表解析失败：${error.message ?: "页面结构可能已变化"}")
            }
        }
    }

    private fun captureExams(view: WebView) {
        android.util.Log.d("AutoImport", "captureExams")
        view.evaluateJavascript(EXAM_EXTRACT_JS) { result ->
            val raw = runCatching { JSONTokener(result).nextValue() as? String }.getOrNull().orEmpty()
            val baseline = com.sztu.life.timetable.data.FeaturePreferencesStore(activity)
                .values.value.semesterStart
                .ifBlank { pendingTimetable?.firstMonday.orEmpty() }
            val exams = runCatching { SztuExamImporter.parseRows(raw, baseline) }
                .getOrDefault(emptyList())
            android.util.Log.d(
                "ExamImport",
                "rows=" + runCatching { JSONArray(raw).length() }.getOrDefault(0) +
                    " courses=" + exams.size,
            )
            if (examSaved) return@evaluateJavascript
            examSaved = true
            val timetable = pendingTimetable
            if (timetable != null) {
                val merged = timetable.copy(courses = timetable.courses + exams)
                services.timetableStore.save(merged)
                services.accounts.save(AccountKind.TIMETABLE, username, password)
                ReminderScheduler.reschedule(activity)
                activity.lifecycleScope.launch {
                    com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(activity)
                }
                succeed(merged.courses.size)
            }
        }
    }

    private fun succeed(count: Int) {
        if (finished) return
        finished = true
        finish()
        onSuccess(count)
    }

    private fun fail(message: String) {
        android.util.Log.d("AutoImport", "fail: $message")
        if (finished) return
        finished = true
        finish()
        onFailure(message)
    }

    private fun finish() {
        handler.removeCallbacks(timeout)
        webView?.let { view ->
            runCatching {
                (view.parent as? ViewGroup)?.removeView(view)
                view.stopLoading()
                view.destroy()
            }
        }
        webView = null
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
    }

    private companion object {
        const val JWXT_HOME = "https://jwxt.sztu.edu.cn/"
        const val TIMETABLE_URL = "https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do"
        const val EXAM_URL = "https://jwxt.sztu.edu.cn/jsxsd/xsks/xsksap_list"

        val EXAM_EXTRACT_JS = """
            (function() {
              var table = document.getElementById('dataList') || document.querySelector('table');
              if (!table) return '[]';
              var rows = [];
              var trs = table.querySelectorAll('tr');
              for (var i = 0; i < trs.length; i++) {
                var cells = trs[i].querySelectorAll('th,td');
                var row = [];
                for (var j = 0; j < cells.length; j++) {
                  row.push((cells[j].innerText || cells[j].textContent || '').trim());
                }
                if (row.length > 0) rows.push(row);
              }
              return JSON.stringify(rows);
            })();
        """.trimIndent()
    }
}








