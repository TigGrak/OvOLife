package com.sztu.life.login

import android.content.Context
import android.webkit.CookieManager
import com.sztu.life.session.CookieCodec
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind

/**
 * Captures the per-service cookie header after a successful WebView login and stores it
 * encrypted. Only the target service's cookie scopes are read; no cookie is logged.
 */
object LoginSessionCapture {

    fun capture(kind: SessionKind, manager: CookieManager): String =
        if (kind == SessionKind.CAMPUS_CARD) {
            val scopes = listOf(
                "/" to SessionKind.CAMPUS_CARD.baseUrl + "/",
                "/sso/" to SessionKind.CAMPUS_CARD.baseUrl + "/sso/",
                "/boss/" to SessionKind.CAMPUS_CARD.baseUrl + "/boss/",
                "/user/" to SessionKind.CAMPUS_CARD.baseUrl + "/user/",
                "/user/user/account/" to SessionKind.CAMPUS_CARD.baseUrl + "/user/user/account/",
                "/user/createFullCode" to SessionKind.CAMPUS_CARD.baseUrl + "/user/createFullCode",
                "/user/showQRcode" to SessionKind.CAMPUS_CARD.cookieUrl,
            ).mapNotNull { (scope, url) ->
                manager.getCookie(url).orEmpty()
                    .takeIf { it.isNotBlank() }
                    ?.let { scope to it }
            }
            CookieCodec.encodeScopes(scopes)
        } else {
            manager.getCookie(kind.cookieUrl).orEmpty().ifBlank {
                manager.getCookie(kind.baseUrl + "/").orEmpty()
            }
        }

    fun captureAndSave(context: Context, kind: SessionKind, verifiedLoginName: String? = null): Boolean {
        val cookie = capture(kind, CookieManager.getInstance())
        if (cookie.isBlank()) return false
        SecureSessionStore(context).saveAuthenticated(kind, cookie, verifiedLoginName)
        return true
    }
}
