package com.sztu.life.sync

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.sztu.life.timetable.importer.SztuTimetableTablesParser
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Headless JWXT login used by the periodic sync worker. The WebView is created on the main
 * thread with the application context and is never attached to a window; it only runs the SSO
 * form submit and reads the timetable table.
 */
class HeadlessTimetableFetcher(private val context: Context) {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetch(username: String, password: String): Result<FetchedTimetable> =
        suspendCancellableCoroutine { continuation ->
            val handler = Handler(Looper.getMainLooper())
            var finished = false
            var loginAttempted = false
            var navigating = false
            var extracting = false
            lateinit var webView: WebView

            fun cleanup() {
                handler.removeCallbacksAndMessages(null)
                runCatching {
                    webView.stopLoading()
                    webView.destroy()
                    CookieManager.getInstance().removeAllCookies(null)
                    WebStorage.getInstance().deleteAllData()
                }
            }

            fun fail(message: String) {
                if (finished) return
                finished = true
                cleanup()
                continuation.resume(Result.failure(IllegalStateException(message)))
            }

            fun succeed(fetched: FetchedTimetable) {
                if (finished) return
                finished = true
                cleanup()
                continuation.resume(Result.success(fetched))
            }

            fun tryLogin(view: WebView) {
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

            fun capture(view: WebView) {
                if (extracting) return
                extracting = true
                view.evaluateJavascript(SztuTimetableTablesParser.EXTRACT_JS) { raw ->
                    runCatching {
                        val decoded = JSONTokener(raw).nextValue() as? String
                            ?: throw IllegalStateException("没有读取到课表表格")
                        val obj = JSONObject(decoded)
                        val term = obj.optString("term")
                        val rowsJson = obj.optJSONArray("rows") ?: JSONArray()
                        val rows = buildList {
                            for (i in 0 until rowsJson.length()) {
                                val row = rowsJson.optJSONArray(i) ?: continue
                                add(buildList { for (j in 0 until row.length()) add(row.optString(j, "")) })
                            }
                        }
                        if (rows.isEmpty()) throw IllegalStateException("课表表格为空")
                        succeed(FetchedTimetable(term = term, rows = rows))
                    }.onFailure { fail(it.message ?: "课表解析失败") }
                }
            }

            handler.post {
                try {
                    webView = WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadsImagesAutomatically = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    WebView.setWebContentsDebuggingEnabled(false)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            when {
                                url.contains("authcenter") || url.contains("Logon.do") -> tryLogin(view)
                                url.contains("xsMain.htmlx") -> {
                                    if (!navigating) {
                                        navigating = true
                                        view.postDelayed({ view.loadUrl(TIMETABLE_URL) }, 900)
                                    }
                                }
                                url.contains("xskb_list.do") -> {
                                    view.postDelayed({ capture(view) }, 1_200)
                                }
                            }
                        }

                        override fun onReceivedError(
                            view: WebView,
                            errorCode: Int,
                            description: String,
                            failingUrl: String?,
                        ) {
                            super.onReceivedError(view, errorCode, description, failingUrl)
                            fail("无法连接教务系统（$description）")
                        }
                    }
                        loadUrl(JWXT_HOME)
                    }
                } catch (error: Throwable) {
                    fail("无法创建后台 WebView：${error.message ?: "未知错误"}")
                    return@post
                }
                handler.postDelayed({ fail("自动登录超时") }, 45_000)
            }
        }

    private companion object {
        const val JWXT_HOME = "https://jwxt.sztu.edu.cn/"
        const val TIMETABLE_URL = "https://jwxt.sztu.edu.cn/jsxsd/xskb/xskb_list.do"
    }
}

data class FetchedTimetable(
    val term: String,
    val rows: List<List<String>>,
)

