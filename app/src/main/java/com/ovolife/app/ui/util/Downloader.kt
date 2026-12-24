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
                    if (best == null || compareReleases(info, best) > 0) {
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

private fun compareReleases(a: LatestVersionInfo, b: LatestVersionInfo): Int =
    VersionComparator.compare(a.versionName, b.versionName).takeIf { it != 0 }
        ?: a.versionCode.compareTo(b.versionCode)

internal fun isNewerVersion(candidate: LatestVersionInfo, current: String, currentCode: Int): Boolean {
    if (candidate.versionCode > 0 && currentCode > 0 && candidate.versionCode <= currentCode) return false
    val byName = VersionComparator.compare(candidate.versionName, current)
    return byName > 0 || (byName == 0 && candidate.versionCode > currentCode)
}

private val releaseApk = Regex("""OvOLife_v(\d+(?:\.\d+)+)_(\d+)-release\.apk""")

internal fun releaseAssetVersion(tag: String, name: String, prerelease: Boolean): Pair<String, Int> {
    val version = VersionComparator.normalize(tag)
    val match = releaseApk.matchEntire(name) ?: return version to 0
    val (apkVersion, build) = match.destructured
    return if (apkVersion == version || (prerelease && version.startsWith("$apkVersion-"))) {
        apkVersion to (build.toIntOrNull()?.takeIf { it > 0 } ?: 0)
    } else version to 0
}

internal fun parseRelease(json: JSONObject): LatestVersionInfo? {
    val version = VersionComparator.normalize(json.optString("tag_name"))
    if (version.isBlank()) return null
    val assets = json.optJSONArray("assets") ?: return null
    var best: LatestVersionInfo? = null
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        if (!name.endsWith(".apk") || name.endsWith("-unsigned.apk") || name.endsWith("-debug.apk")) continue
        val url = asset.optString("browser_download_url")
        if (url.isBlank()) continue
        val digest = asset.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }
        val (assetVersion, versionCode) = releaseAssetVersion(version, name, json.optBoolean("prerelease"))
        val info = LatestVersionInfo(
            versionCode = versionCode,
            downloadUrl = url,
            changelog = json.optString("body"),
            versionName = assetVersion,
            sha256 = digest,
        )
        if (best == null || info.versionCode > best.versionCode) best = info
    }
    return best
}
