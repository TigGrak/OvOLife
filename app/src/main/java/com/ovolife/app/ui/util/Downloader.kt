package com.ovolife.app.ui.util

import com.ovolife.app.templateApp
import okhttp3.Request

fun checkNewVersion(channel: Int = 0): LatestVersionInfo {
    if (channel == 0) return LatestVersionInfo()
    val includePrerelease = channel >= 2
    if (!isNetworkAvailable(templateApp)) return LatestVersionInfo()
    val url = if (includePrerelease) {
        "https://api.github.com/repos/TigGrak/OvOLife/releases?per_page=30"
    } else {
        "https://api.github.com/repos/TigGrak/OvOLife/releases/latest"
    }
    val defaultValue = LatestVersionInfo()
    runCatching {
        templateApp.okhttpClient.newCall(Request.Builder().url(url).build()).execute()
            .use { response ->
                if (!response.isSuccessful) return defaultValue
                val body = response.body.string()
                if (!includePrerelease) {
                    return parseRelease(org.json.JSONObject(body)) ?: defaultValue
                }
                val releases = org.json.JSONArray(body)
                var best: LatestVersionInfo? = null
                for (i in 0 until releases.length()) {
                    val release = releases.optJSONObject(i) ?: continue
                    if (release.optBoolean("draft", false)) continue
                    val info = parseRelease(release) ?: continue
                    if (best == null || info.versionCode > best.versionCode) best = info
                }
                return best ?: defaultValue
            }
    }
    return defaultValue
}

private fun parseRelease(json: org.json.JSONObject): LatestVersionInfo? {
    val changelog = json.optString("body")
    val assets = json.optJSONArray("assets") ?: return null
    for (i in 0 until assets.length()) {
        val asset = assets.getJSONObject(i)
        val name = asset.optString("name")
        if (!name.endsWith(".apk")) continue
        val match = Regex("v(.+?)_(\\d+)-").find(name) ?: continue
        val versionCode = match.groupValues[2].toIntOrNull() ?: continue
        return LatestVersionInfo(
            versionCode = versionCode,
            downloadUrl = asset.optString("browser_download_url"),
            changelog = changelog,
        )
    }
    return null
}




