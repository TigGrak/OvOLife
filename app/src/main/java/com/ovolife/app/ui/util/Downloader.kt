package com.ovolife.app.ui.util

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Checks GitHub Releases.
 * Channel 1 is stable, 2 is both, and 3 is preview only.
 */
fun checkNewVersion(channel: Int = 0): LatestVersionInfo? =
    checkNewVersionResult(channel, com.ovolife.app.BuildConfig.VERSION_NAME, com.ovolife.app.BuildConfig.VERSION_CODE).getOrNull()

fun checkNewVersionResult(channel: Int, current: String, currentCode: Int): Result<LatestVersionInfo?> {
    if (channel == 0) return Result.success(null)
    return runCatching {
        selectAvailableUpdate(releasePager.fetch(), current, currentCode, channel)
    }
}

private val releasePager = ReleasePager { page ->
    openHttpConnection("https://api.github.com/repos/TigGrak/OvOLife/releases?per_page=100&page=$page")
}

internal class ReleasePager(private val connect: (Int) -> HttpURLConnection) {
    private data class Page(val releases: JSONArray, val etag: String?, val hasNext: Boolean)
    private val pages = mutableMapOf<Int, Page>()

    @Synchronized fun fetch(): JSONArray {
        val releases = JSONArray()
        var number = 1
        while (true) {
            val page = readPage(number)
            for (i in 0 until page.releases.length()) releases.put(page.releases.optJSONObject(i))
            if (!page.hasNext) {
                pages.keys.removeAll { it > number }
                return releases
            }
            number++
        }
    }

    private fun readPage(number: Int): Page {
        val cached = pages[number]
        val conn = connect(number)
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        cached?.etag?.let { conn.setRequestProperty("If-None-Match", it) }
        try {
            return when (val status = conn.responseCode) {
                304 -> cached ?: throw IOException("Unexpected HTTP 304 without a cached release page")
                200 -> Page(
                    releases = JSONArray(conn.inputStream.bufferedReader().use { it.readText() }),
                    etag = conn.getHeaderField("ETag"),
                    hasNext = conn.getHeaderField("Link")?.contains("rel=\"next\"") == true,
                ).also { pages[number] = it }
                else -> throw IOException("HTTP $status")
            }
        } finally {
            conn.disconnect()
        }
    }
}

private fun compareReleases(a: LatestVersionInfo, b: LatestVersionInfo): Int =
    a.versionCode.compareTo(b.versionCode).takeIf { it != 0 }
        ?: VersionComparator.compare(a.versionName, b.versionName)

internal fun isNewerVersion(candidate: LatestVersionInfo, current: String, currentCode: Int): Boolean {
    if (candidate.versionCode > 0 && currentCode > 0) return candidate.versionCode > currentCode
    if (weeklyVersion.matches(candidate.versionName) || weeklyVersion.matches(current)) return false
    return VersionComparator.compare(candidate.versionName, current) > 0
}

private val weeklyVersion = Regex("""(\d{2})w(0[1-9]|[1-4]\d|5[0-3])[a-z](?:-pre)?""")
private val legacyVersion = Regex("""\d+(?:\.\d+)+(?:-[\w.-]+)?""")
private val releaseApk = Regex("""OvOLife_v([^_]+)_(\d+)-release\.apk""")

internal fun releaseAssetVersion(tag: String, name: String, prerelease: Boolean): Pair<String, Int> {
    val version = VersionComparator.normalize(tag)
    val match = releaseApk.matchEntire(name) ?: return version to 0
    val (apkVersion, build) = match.destructured
    return if (apkVersion == version ||
        (!weeklyVersion.matches(apkVersion) && prerelease && version.startsWith("$apkVersion-"))) {
        apkVersion to (build.toIntOrNull()?.takeIf { it > 0 } ?: 0)
    } else version to 0
}

internal class UnavailableReleaseApkException(val release: LatestVersionInfo) :
    IOException("Release APK is unavailable or missing a valid SHA-256")

internal data class ReleaseAssets(
    val bestDownload: LatestVersionInfo?,
    val newestUnavailable: LatestVersionInfo?,
)

internal fun selectAvailableUpdate(
    releases: JSONArray, current: String, currentCode: Int, channel: Int = 2,
): LatestVersionInfo? {
    if (channel == 0) return null
    var best: LatestVersionInfo? = null
    var unavailable: LatestVersionInfo? = null
    for (i in 0 until releases.length()) {
        val release = releases.optJSONObject(i) ?: continue
        if (release.optBoolean("draft", false)) continue
        val tag = VersionComparator.normalize(release.optString("tag_name"))
        val preview = release.optBoolean("prerelease", false) || '-' in tag
        if ((channel == 1 && preview) || (channel == 3 && !preview)) continue
        val assets = parseRelease(release) ?: continue
        val download = assets.bestDownload
        if (download != null && isNewerVersion(download, current, currentCode) &&
            (best == null || compareReleases(download, best) > 0)) {
            best = download
        }
        val broken = assets.newestUnavailable
        if (broken != null && isNewerVersion(broken, current, currentCode) &&
            (unavailable == null || compareReleases(broken, unavailable) > 0)) {
            unavailable = broken
        }
    }
    return best ?: unavailable?.let { throw UnavailableReleaseApkException(it) }
}

internal fun parseRelease(json: JSONObject): ReleaseAssets? {
    val version = VersionComparator.normalize(json.optString("tag_name"))
    if (!weeklyVersion.matches(version) && !legacyVersion.matches(version)) return null
    // A weekly tag without an APK identifies its week, but does not encode its global release order.
    val weekFloor = weeklyVersion.matchEntire(version)?.let {
        (2000 + it.groupValues[1].toInt()) * 10_000 + it.groupValues[2].toInt() * 100
    } ?: 0
    val advertised = LatestVersionInfo(versionName = version, versionCode = weekFloor)
    val assets = json.optJSONArray("assets") ?: return ReleaseAssets(null, advertised)
    var best: LatestVersionInfo? = null
    var unavailable: LatestVersionInfo? = null
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        if (!name.endsWith(".apk") || name.endsWith("-unsigned.apk") || name.endsWith("-debug.apk")) continue
        val url = asset.optString("browser_download_url")
        val digest = asset.optString("digest").removePrefix("sha256:")
        val (assetVersion, versionCode) = releaseAssetVersion(version, name, json.optBoolean("prerelease"))
        if (versionCode == 0 && releaseApk.matches(name)) continue
        val info = LatestVersionInfo(
            versionCode = versionCode,
            downloadUrl = url,
            changelog = json.optString("body"),
            versionName = assetVersion,
            sha256 = digest,
        )
        if (url.isBlank() || !UpdateDownloadValidation.validDigest(digest) ||
            (weekFloor > 0 && versionCode !in (weekFloor + 1)..(weekFloor + 52))) {
            if (weekFloor > 0 && versionCode == 0) continue
            if (unavailable == null || info.versionCode > unavailable.versionCode) unavailable = info
            continue
        }
        if (best == null || info.versionCode > best.versionCode) best = info
    }
    return ReleaseAssets(best, unavailable ?: advertised.takeIf { best == null })
}
