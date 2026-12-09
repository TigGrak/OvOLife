package com.sztu.life.campuscard

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL

/**
 * Hidden WebView session for the campus-card platform (sjdxykt). The login page requires a
 * server-side captcha, so the captcha image is surfaced to the login dialog and submitted back
 * into the page; the page itself is never shown.
 */
class CampusCardSession(
    private val activity: ComponentActivity,
    private val controller: CampusCardController,
) {
    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var preparing = false
    private var capturing = false
    private var submitting = false
    private var captchaPrepared = false
    private var lastLoginError: String? = null
    private var lastCredentials: Pair<String, String>? = null

    private val autoRefresh = object : Runnable {
        override fun run() {
            if (controller.state.value is CampusCardState.Ready) refreshData()
        }
    }

    fun startLogin() {
        controller.loading()
        captchaPrepared = false
        lastLoginError = null
        ensureWebView().loadUrl(SHOW_QR_URL)
    }

    fun refreshCaptcha() {
        controller.loading()
        captchaPrepared = false
        lastLoginError = null
        ensureWebView().loadUrl(SHOW_QR_URL)
    }

    /** Re-fetches only the captcha image, keeping the login card open. */
    fun refreshCaptchaOnly() {
        val view = webView ?: return
        captchaPrepared = false
        lastLoginError = null
        view.loadUrl(SHOW_QR_URL)
    }

    fun submit(username: String, password: String, captcha: String) {
        val view = webView ?: return
        submitting = true
        lastLoginError = "账号、密码或验证码不正确"
        lastCredentials = username to password
        controller.loading()
        val u = JSONObject.quote(username)
        val p = JSONObject.quote(password)
        val c = JSONObject.quote(captcha)
        view.evaluateJavascript(
            """
            (function() {
              var link = document.querySelector('.dropdown-menu a[data-value="rftSigner"]');
              if (link) link.click();
              var type = document.querySelector('#loginType');
              if (type) type.value = 'rftSigner';
              var verifyName = document.querySelector('#verifyName');
              if (verifyName) verifyName.value = '学号认证';
              var userLogin = document.querySelector('#userLogin');
              if (userLogin) userLogin.style.display = 'block';
              var captchaDiv = document.querySelector('#captchaCodeDiv');
              if (captchaDiv) captchaDiv.style.display = 'block';
              function setValue(el, value) {
                if (!el) return;
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                setter.call(el, value);
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
              }
              setValue(document.querySelector('#sno'), $u);
              setValue(document.querySelector('#pwd'), $p);
              setValue(document.querySelector('#code'), $c);
              var btn = document.querySelector('#loginbtn');
              if (btn) btn.click();
            })();
            """.trimIndent(),
            null,
        )
        handler.postDelayed({ checkLoginResult() }, 4_000)
    }

    fun refreshData() {
        ensureWebView().loadUrl(SHOW_QR_URL)
        controller.beginRefresh()
        preparing = false
        capturing = false
    }

    fun cancel() {
        stopAutoRefresh()
        handler.removeCallbacksAndMessages(null)
        webView?.let { view ->
            runCatching {
                (view.parent as? ViewGroup)?.removeView(view)
                view.stopLoading()
                view.destroy()
            }
        }
        webView = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebView(): WebView {
        webView?.let { return it }
        val view = WebView(activity).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            WebView.setWebContentsDebuggingEnabled(false)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    handler.postDelayed({ inspectPage() }, 700)
                }
            }
        }
        activity.addContentView(view, ViewGroup.LayoutParams(1, 1))
        webView = view
        return view
    }

    private fun inspectPage() {
        val view = webView ?: return
        view.evaluateJavascript(
            "(function(){return JSON.stringify({login:!!document.querySelector('#loginForm'), url:location.href});})()",
        ) { raw ->
            val text = JSONTokener(raw).nextValue() as? String ?: return@evaluateJavascript
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: return@evaluateJavascript
            if (obj.optBoolean("login")) {
                if (!captchaPrepared) prepareCaptcha(lastLoginError)
            } else if (view.url?.contains("showQRcode") == true) {
                captureData()
            }
        }
    }

    private fun stopAutoRefresh() {
        handler.removeCallbacks(autoRefresh)
    }

    private fun prepareCaptcha(error: String?) {
        if (preparing || captchaPrepared) return
        stopAutoRefresh()
        preparing = true
        val view = webView ?: return
        view.evaluateJavascript(
            """
            (function() {
              var link = document.querySelector('.dropdown-menu a[data-value="rftSigner"]');
              if (link) link.click();
              var type = document.querySelector('#loginType');
              if (type) type.value = 'rftSigner';
              var verifyName = document.querySelector('#verifyName');
              if (verifyName) verifyName.value = '学号认证';
              var userLogin = document.querySelector('#userLogin');
              if (userLogin) userLogin.style.display = 'block';
              var captchaDiv = document.querySelector('#captchaCodeDiv');
              if (captchaDiv) captchaDiv.style.display = 'block';
              var label = document.querySelector('#snoLabel');
              if (label) label.innerText = '学号';
              var img = document.querySelector('#captchaCodeImg');
              return JSON.stringify({src: img ? img.src : '', error: (document.querySelector('.errorTip')||{}).innerText || ''});
            })();
            """.trimIndent(),
        ) { raw ->
            preparing = false
            val text = JSONTokener(raw).nextValue() as? String ?: return@evaluateJavascript
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: return@evaluateJavascript
            val src = obj.optString("src")
            val pageError = obj.optString("error").takeIf { it.isNotBlank() }
            if (src.isBlank()) {
                controller.requireCaptcha("", error ?: pageError ?: "验证码加载失败，请重试")
                return@evaluateJavascript
            }
            Thread {
                val bytes = downloadCaptcha(src)
                activity.runOnUiThread {
                    if (bytes != null) {
                        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        captchaPrepared = true
                        controller.requireCaptcha(base64, error ?: pageError ?: lastLoginError)
                    } else {
                        captchaPrepared = false
                        controller.requireCaptcha("", error ?: "验证码图片加载失败")
                    }
                }
            }.start()
        }
    }

    private fun downloadCaptcha(src: String): ByteArray? {
        val url = if (src.startsWith("http")) src else BASE_URL + src
        return runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Referer", SHOW_QR_URL)
            CookieManager.getInstance().getCookie(url)?.let {
                connection.setRequestProperty("Cookie", it)
            }
            connection.inputStream.use { it.readBytes() }.takeIf { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null
            }
        }.getOrNull()
    }

    private fun checkLoginResult() {
        if (!submitting) return
        submitting = false
        val view = webView ?: return
        view.evaluateJavascript(
            "(function(){return JSON.stringify({login:!!document.querySelector('#loginForm'), error:(document.querySelector('.errorTip')||{}).innerText || ''});})()",
        ) { raw ->
            val text = JSONTokener(raw).nextValue() as? String ?: return@evaluateJavascript
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: return@evaluateJavascript
            if (obj.optBoolean("login")) {
                val error = obj.optString("error").ifBlank { "登录未成功，请检查账号、密码和验证码" }
                lastLoginError = error
                captchaPrepared = false
                prepareCaptcha(error)
            } else {
                lastLoginError = null
                lastCredentials?.let { (user, pass) -> controller.saveAccount(user, pass) }
                captureData()
            }
        }
    }

    private fun captureData() {
        if (capturing) return
        capturing = true
        val view = webView ?: return
        handler.postDelayed({
            view.evaluateJavascript(CAPTURE_JS) { raw ->
                capturing = false
                val text = JSONTokener(raw).nextValue() as? String ?: return@evaluateJavascript
                val obj = runCatching { JSONObject(text) }.getOrNull() ?: return@evaluateJavascript
                val balance = obj.optString("balance")
                val qr = obj.optString("qr")
                if (qr.isBlank()) {
                    if (controller.state.value is CampusCardState.Ready) {
                        controller.refreshFinished()
                        scheduleAutoRefresh()
                    } else {
                        stopAutoRefresh()
                        controller.error("没有读取到校园卡二维码")
                    }
                    return@evaluateJavascript
                }
                controller.ready(
                    balance = balance.ifBlank { "—" },
                    qrImageBase64 = qr.substringAfter("base64,", qr),
                )
                scheduleAutoRefresh()
            }
        }, 900)
    }

    private fun scheduleAutoRefresh() {
        handler.removeCallbacks(autoRefresh)
        handler.postDelayed(autoRefresh, 60_000L)
    }

    private companion object {
        const val BASE_URL = "https://sjdxykt.sztu.edu.cn"
        const val SHOW_QR_URL = "$BASE_URL/user/showQRcode"

        val CAPTURE_JS = """
            (function() {
              var text = (document.body && document.body.innerText) || '';
              var balance = '';
              var m = text.match(/(?:余额|账户余额|卡余额)[^0-9]{0,12}([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)/);
              if (!m) m = text.match(/[¥￥]\s*([0-9]+(?:\.[0-9]{1,2})?)/);
              if (m) balance = '¥ ' + m[1];
              var candidates = [];
              Array.prototype.forEach.call(document.images || [], function(img) {
                var meta = ((img.id || '') + ' ' + (img.className || '') + ' ' + (img.src || '')).toLowerCase();
                if (img.naturalWidth >= 80 && img.naturalHeight >= 80) {
                  candidates.push({img: img, score: /qr|code|card|pay/.test(meta) ? 10 : 1});
                }
              });
              candidates.sort(function(a,b){ return b.score - a.score || (b.img.naturalWidth*b.img.naturalHeight - a.img.naturalWidth*a.img.naturalHeight); });
              var qr = '';
              if (candidates.length) {
                var img = candidates[0].img;
                try {
                  var canvas = document.createElement('canvas');
                  canvas.width = img.naturalWidth; canvas.height = img.naturalHeight;
                  canvas.getContext('2d').drawImage(img, 0, 0);
                  qr = canvas.toDataURL('image/png');
                } catch (e) { qr = ''; }
              }
              if (!qr) {
                var canvases = Array.prototype.slice.call(document.querySelectorAll('canvas'));
                canvases.sort(function(a,b){ return (b.width*b.height) - (a.width*a.height); });
                if (canvases.length && canvases[0].width >= 80) {
                  try { qr = canvases[0].toDataURL('image/png'); } catch (e) { qr = ''; }
                }
              }
              return JSON.stringify({balance: balance, qr: qr});
            })();
        """.trimIndent()
    }
}


