package com.ovolife.app.ui.util

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Checks GitHub Releases.
 * channel 1 = stable only, channel 2 = stable + pre-release.
 */
fun checkNewVersion(channel: Int = 0): LatestVersionInfo? =
    checkNewVersionResult(channel).getOrNull()

fun checkNewVersionResult(channel: Int): Result<LatestVersionInfo?> {
    if (channel == 0) return Result.success(null)
    return runCatching {
        val url = if (channel >= 2) {
            "https://api.github.com/repos/TigGrak/OvOLife/releases?per_page=30"
        } else {
            "https://api.github.com/repos/TigGrak/OvOLife/releases/latest"
        }
        val conn = openHttpConnection(url)
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (channel >= 2) {
                val releases = JSONArray(body)
                var best: LatestVersionInfo? = null
                for (i in 0 until releases.length()) {
                    val release = releases.optJSONObject(i) ?: continue
                    if (release.optBoolean("draft", false)) continue
                    val info = parseRelease(release) ?: continue
                    if (best == null || VersionComparator.compare(info.versionName, best.versionName) > 0) {
                        best = info
                    }
                }
                best
            } else {
                parseRelease(JSONObject(body))
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}

fun isNewerVersion(candidate: String, current: String): Boolean =
    VersionComparator.compare(candidate, current) > 0

private fun parseRelease(json: JSONObject): LatestVersionInfo? {
    val version = VersionComparator.normalize(json.optString("tag_name"))
    if (version.isBlank()) return null
    val assets = json.optJSONArray("assets") ?: return null
    for (i in 0 until assets.length()) {
        val asset = assets.getJSONObject(i)
        val name = asset.optString("name")
        if (!name.endsWith(".apk")) continue
        val digest = asset.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }
        return LatestVersionInfo(
            versionCode = 0,
            downloadUrl = asset.optString("browser_download_url"),
            changelog = json.optString("body"),
            versionName = version,
            sha256 = digest,
        )
    }
    return null
}
