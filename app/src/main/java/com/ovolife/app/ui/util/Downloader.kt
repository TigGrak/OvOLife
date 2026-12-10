package com.ovolife.app.ui.util
import kotlinx.coroutines.launch

import org.json.JSONArray
import org.json.JSONObject

/**
 * Checks GitHub Releases.
 * channel 1 = stable only, channel 2 = stable + pre-release.
 */
fun checkNewVersion(channel: Int = 0): LatestVersionInfo? {
    if (channel == 0) return null
    val url = if (channel >= 2) {
        "https://api.github.com/repos/TigGrak/OvOLife/releases?per_page=30"
    } else {
        "https://api.github.com/repos/TigGrak/OvOLife/releases/latest"
    }
    return runCatching {
        val conn = openHttpConnection(url)
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        if (conn.responseCode != 200) return null
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        if (channel >= 2) {
            val releases = JSONArray(body)
            var best: LatestVersionInfo? = null
            for (i in 0 until releases.length()) {
                val release = releases.optJSONObject(i) ?: continue
                if (release.optBoolean("draft", false)) continue
                val info = parseRelease(release) ?: continue
                if (best == null || compareVersion(info.versionName, best.versionName) > 0) best = info
            }
            best
        } else {
            parseRelease(JSONObject(body))
        }
    }.getOrNull()
}

fun isNewerVersion(candidate: String, current: String): Boolean =
    compareVersion(candidate, current) > 0

private fun parseRelease(json: JSONObject): LatestVersionInfo? {
    val tag = json.optString("tag_name").trimStart('v', 'V')
    val version = tag.substringBefore("-").substringBefore("_").ifBlank { return null }
    val assets = json.optJSONArray("assets") ?: return null
    for (i in 0 until assets.length()) {
        val asset = assets.getJSONObject(i)
        val name = asset.optString("name")
        if (!name.endsWith(".apk")) continue
        return LatestVersionInfo(
            versionCode = 0,
            downloadUrl = asset.optString("browser_download_url"),
            changelog = json.optString("body"),
            versionName = version,
        )
    }
    return null
}

private fun compareVersion(a: String, b: String): Int {
    val left = a.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val right = b.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val size = maxOf(left.size, right.size)
    for (i in 0 until size) {
        val l = left.getOrElse(i) { 0 }
        val r = right.getOrElse(i) { 0 }
        if (l != r) return l.compareTo(r)
    }
    return 0
}



fun triggerUpdateCheck(context: android.content.Context, channel: Int) {
    if (channel == 0) return
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        val info = runCatching { checkNewVersion(channel) }.getOrNull()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (info != null && isNewerVersion(info.versionName, com.ovolife.app.BuildConfig.VERSION_NAME)) {
                android.widget.Toast.makeText(context, "发现新版本 ${info.versionName}", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(context, "已是最新版本", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}



