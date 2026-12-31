package com.sztu.life.net

import java.net.URI

object SztuUrls {
    const val JWXT_BASE = "https://jwxt.sztu.edu.cn"
    const val JWXT_HOME = "$JWXT_BASE/"
    const val JWXT_TIMETABLE = "$JWXT_BASE/jsxsd/xskb/xskb_list.do"
    const val JWXT_EXAMS = "$JWXT_BASE/jsxsd/xsks/xsksap_list"
    const val JWXT_TRAINING_PLAN = "$JWXT_BASE/jsxsd/pyfa/pyfa_query"
    const val JWXT_SELECTION_RESULTS = "$JWXT_BASE/jsxsd/xkgl/xsxkjgcx"
    internal const val JWXT_SELECTION_LIST = "$JWXT_BASE/jsxsd/xkgl/loadXsxkjgList"
    internal const val JWXT_STUDY_PROGRESS_INDEX = "/jsxsd/xxwcqk/xxwcqk_idxOntx.do"
    internal const val JWXT_STUDY_PROGRESS_DETAIL = "/jsxsd/xxwcqk/xxwcqkOnkctx.do"
    const val CAMPUS_BASE = "https://sjdxykt.sztu.edu.cn"
    const val CAMPUS_QR = "$CAMPUS_BASE/user/showQRcode"
    const val SEMESTERS_URL = "https://ovolife.pages.dev/semesters.json"

    fun isSchoolHost(host: String?): Boolean {
        val h = host?.lowercase().orEmpty()
        return h == "sztu.edu.cn" || h.endsWith(".sztu.edu.cn")
    }

    /** Only HTTPS pages on school domains may be loaded by the in-app login WebView. */
    fun isAllowedLoginUrl(url: String): Boolean {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true) && isSchoolHost(parsed.host) &&
            parsed.rawUserInfo == null && parsed.port in setOf(-1, 443)
    }

    /**
     * The school portal redirects some HTTPS entry points to plain HTTP (for example
     * `/` -> `http://jwxt.sztu.edu.cn/Logon.do`). Upgrade same-host school HTTP navigations
     * instead of following them insecurely; the HTTPS equivalent is served by the portal.
     */
    fun upgradeToHttps(url: String): String? {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return null
        if (!parsed.scheme.equals("http", ignoreCase = true) || !isSchoolHost(parsed.host) ||
            parsed.rawUserInfo != null || parsed.port !in setOf(-1, 80)
        ) return null
        return runCatching {
            URI(
                "https",
                parsed.userInfo,
                parsed.host,
                if (parsed.port == 80) -1 else parsed.port,
                parsed.path,
                parsed.query,
                parsed.fragment,
            ).toString()
        }.getOrNull()
    }

    private fun servicePath(url: String, base: String): String? {
        if (!isAllowedLoginUrl(url)) return null
        val parsed = URI(url)
        if (!parsed.host.equals(URI(base).host, ignoreCase = true)) return null
        return parsed.rawPath.trimEnd('/')
    }

    fun isJwxtReadyUrl(url: String): Boolean {
        val path = servicePath(url, JWXT_BASE) ?: return false
        return path == "/jsxsd/xskb/xskb_list.do" ||
            // The portal still uses the .htmlx home page after SSO login; the old import flow
            // matched this path before the native HTTP refactor narrowed the ready-page list.
            path == "/jsxsd/framework/xsMain.jsp" || path == "/jsxsd/framework/xsMain_new.jsp"
            || path == "/jsxsd/framework/xsMain.htmlx" ||
            path == "/jsxsd/framework/xsMain_new.htmlx"
    }

    fun isCampusReadyUrl(url: String): Boolean =
        servicePath(url, CAMPUS_BASE) == "/user/showQRcode"
}
