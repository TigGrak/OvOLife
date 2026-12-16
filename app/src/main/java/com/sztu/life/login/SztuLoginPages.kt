package com.sztu.life.login

import com.sztu.life.net.SztuUrls
import com.sztu.life.session.SessionKind

/**
 * Service-specific DOM detection and credential-fill scripts for the controlled login WebView.
 *
 * The injector never decides by URL substring: callers must validate the current HTTPS school
 * host with [canInject] and the scripts also refuse non-school/non-HTTPS locations. Values are
 * embedded as JSON string literals and are never logged.
 */
object SztuLoginPages {

    private fun allowedOrigins(kind: SessionKind) = when (kind) {
        SessionKind.TIMETABLE -> listOf("https://auth.sztu.edu.cn", SztuUrls.JWXT_BASE)
        SessionKind.CAMPUS_CARD -> listOf(SztuUrls.CAMPUS_BASE)
    }

    fun canInject(url: String?, kind: SessionKind): Boolean {
        if (!canInject(url)) return false
        val host = java.net.URI(url!!).host
        return allowedOrigins(kind).any { java.net.URI(it).host.equals(host, ignoreCase = true) }
    }

    private fun prelude(kind: SessionKind) = """
        function visible(el) {
          return !!(el && (el.offsetWidth || el.offsetHeight || el.getClientRects().length));
        }
        function findVisible(selector) {
          var list = document.querySelectorAll(selector);
          for (var i = 0; i < list.length; i++) {
            if (visible(list[i])) return list[i];
          }
          return null;
        }
        function schoolHost() {
          return location.protocol === 'https:' && [${allowedOrigins(kind).joinToString { jsString(it) }}].includes(location.origin);
        }
        function readCaptcha(img) {
          if (!img) {
            return JSON.stringify({ ready: false, requiresManual: true, reason: 'captcha_image' });
          }
          if (!img.complete) {
            return JSON.stringify({ ready: false, pendingCaptcha: true });
          }
          try {
            var canvas = document.createElement('canvas');
            canvas.width = img.naturalWidth || img.width;
            canvas.height = img.naturalHeight || img.height;
            canvas.getContext('2d').drawImage(img, 0, 0);
            return JSON.stringify({
              ready: true,
              hasCaptcha: true,
              requiresManual: false,
              captchaData: canvas.toDataURL('image/png')
            });
          } catch (e) {
            return JSON.stringify({ ready: false, requiresManual: true, reason: 'captcha_read' });
          }
        }
        function setValue(el, value) {
          var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
          setter.call(el, value);
          el.dispatchEvent(new Event('input', { bubbles: true }));
          el.dispatchEvent(new Event('change', { bubbles: true }));
        }
    """.trimIndent()

    fun canInject(url: String?): Boolean = !url.isNullOrBlank() && SztuUrls.isAllowedLoginUrl(url)

    fun detectScript(kind: SessionKind): String = when (kind) {
        SessionKind.TIMETABLE -> """
            (function() {
            ${prelude(kind)}
              if (!schoolHost()) return JSON.stringify({ ready: false, reason: 'host' });
              var u = findVisible('#j_username');
              var p = findVisible('#j_password');
              var button = findVisible('#loginButton');
              var captcha = findVisible('#j_checkcode');
              if (!u || !p || !button) return JSON.stringify({ ready: false });
              if (!captcha) return JSON.stringify({ ready: true, hasCaptcha: false });
              var img = findVisible('img[src*="checkcode" i], img[id*="checkcode" i]');
              return readCaptcha(img);
            })()
        """.trimIndent()
        SessionKind.CAMPUS_CARD -> """
            (function() {
            ${prelude(kind)}
              if (!schoolHost()) return JSON.stringify({ ready: false, reason: 'host' });
              var u = findVisible('#sno');
              var p = findVisible('#pwd');
              var code = findVisible('#code');
              var button = findVisible('#loginbtn');
              if (!u || !p || !code || !button) {
                return JSON.stringify({ ready: false, requiresManual: false });
              }
              var img = findVisible('#captchaCodeImg');
              return readCaptcha(img);
            })()
        """.trimIndent()
    }

    fun injectScript(
        kind: SessionKind,
        username: String,
        password: String,
        captcha: String,
    ): String {
        val user = jsString(username)
        val pass = jsString(password)
        val code = jsString(captcha)
        return when (kind) {
            SessionKind.TIMETABLE -> """
                (function() {
                ${prelude(kind)}
                  if (!schoolHost()) return JSON.stringify({ ok: false, reason: 'host' });
                  var u = findVisible('#j_username');
                  var p = findVisible('#j_password');
                  var button = findVisible('#loginButton');
                  if (!u || !p || !button) return JSON.stringify({ ok: false, reason: 'form' });
                  var captcha = findVisible('#j_checkcode');
                  if (captcha && $code === '') {
                    return JSON.stringify({ ok: false, reason: 'captcha' });
                  }
                  setValue(u, $user);
                  setValue(p, $pass);
                  if (captcha) setValue(captcha, $code);
                  button.click();
                  return JSON.stringify({ ok: true });
                })()
            """.trimIndent()
            SessionKind.CAMPUS_CARD -> """
                (function() {
                ${prelude(kind)}
                  if (!schoolHost()) return JSON.stringify({ ok: false, reason: 'host' });
                  var auth = document.querySelector('a[data-value="rftSigner"]');
                  if (auth) auth.click();
                  var type = document.getElementById('loginType');
                  var verifyName = document.getElementById('verifyName');
                  if (verifyName) verifyName.value = '学号';
                  if (type && type.value !== 'rftSigner') {
                    type.value = 'rftSigner';
                    if (typeof loginTypeChange === 'function') loginTypeChange();
                  }
                  if (type && type.value !== 'rftSigner') {
                    return JSON.stringify({ ok: false, reason: 'auth_type' });
                  }
                  var u = findVisible('#sno');
                  var p = findVisible('#pwd');
                  var captcha = findVisible('#code');
                  var button = findVisible('#loginbtn');
                  if (!u || !p || !captcha || !button) {
                    return JSON.stringify({ ok: false, reason: 'form' });
                  }
                  if ($code === '') return JSON.stringify({ ok: false, reason: 'captcha' });
                  setValue(u, $user);
                  setValue(p, $pass);
                  setValue(captcha, $code);
                  button.click();
                  return JSON.stringify({ ok: true });
                })()
            """.trimIndent()
        }
    }

    private fun jsString(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }
}
