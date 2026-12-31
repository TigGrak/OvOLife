package com.ovolife.app.ui.util

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class ReleaseAssetSelectionTest {
    @Test fun unchangedReleasePagesReuseBodiesButChangedPagesAreRead() {
        val requests = mutableListOf<Pair<Int, String?>>()
        var reads = 0
        var changed = false
        val pager = ReleasePager { page ->
            object : HttpURLConnection(URL("https://example.invalid/releases?page=$page")) {
                private val version = if (page == 2 && changed) "\"new2\"" else "\"page$page\""
                override fun getResponseCode(): Int {
                    val validator = getRequestProperty("If-None-Match")
                    requests += page to validator
                    return if (validator == version) 304 else 200
                }
                override fun getHeaderField(name: String): String? = when (name) {
                    "ETag" -> version
                    "Link" -> if (page == 1) "<https://example.invalid/releases?page=2>; rel=\"next\"" else null
                    else -> null
                }
                override fun getInputStream() = JSONArray().put(
                    release(asset(if (page == 2 && changed) 248 else 245 + page, "ab".repeat(32))),
                ).toString().byteInputStream().also { reads++ }
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
            }
        }
        assertEquals(247, selectAvailableUpdate(pager.fetch(), "0.13.1", 245)?.versionCode)
        assertEquals(247, selectAvailableUpdate(pager.fetch(), "0.13.1", 245)?.versionCode)
        assertEquals(2, reads)
        assertEquals(listOf(1 to null, 2 to null, 1 to "\"page1\"", 2 to "\"page2\""), requests)
        changed = true
        assertEquals(248, selectAvailableUpdate(pager.fetch(), "0.13.1", 245)?.versionCode)
        assertEquals(3, reads)
    }
    private fun asset(build: Int, digest: String?) = JSONObject().apply {
        put("name", "OvOLife_v0.13.1_$build-release.apk")
        put("browser_download_url", "https://example.invalid/$build.apk")
        if (digest != null) put("digest", digest)
    }

    private fun release(vararg assets: JSONObject) = JSONObject().apply {
        put("tag_name", "v0.13.1-pre")
        put("prerelease", true)
        put("assets", JSONArray(assets.toList()))
    }

    private fun weekly(name: String, code: Int, preview: Boolean = name.endsWith("-pre")) =
        JSONObject().apply {
            put("tag_name", "v$name")
            put("prerelease", preview)
            put("assets", JSONArray().put(JSONObject().apply {
                put("name", "OvOLife_v${name}_$code-release.apk")
                put("browser_download_url", "https://example.invalid/$code.apk")
                put("digest", "ab".repeat(32))
            }))
        }

    @Test fun separateChannelsUseTheSameBuildOrder() {
        val releases = JSONArray()
            .put(weekly("27w05c-pre", 20270504, preview = false))
            .put(weekly("27w05b", 20270505))
            .put(release(asset(20270000, "cd".repeat(32))))
            .put(weekly("27w05a", 20270503))
            .put(weekly("27w05b-pre", 20270502))
        assertEquals("27w05b", selectAvailableUpdate(releases, "0.13.1", 20270000, 1)?.versionName)
        assertEquals("27w05b", selectAvailableUpdate(releases, "27w05a", 20270503, 1)?.versionName)
        assertEquals("27w05c-pre", selectAvailableUpdate(releases, "27w05a", 20270503, 3)?.versionName)
        assertEquals("27w05b", selectAvailableUpdate(releases, "27w05c-pre", 20270504, 2)?.versionName)
        assertNull(selectAvailableUpdate(releases, "27w05b", 20270505, 2))
        assertNull(selectAvailableUpdate(releases, "27w05b", 20270505, 3))
    }

    @Test fun choosesHighestBuildWithAValidDigest() {
        val sha = "ab".repeat(32)
        val result = parseRelease(release(asset(249, null), asset(248, "z".repeat(64)), asset(247, "sha256:$sha")))
        assertEquals(247, result?.bestDownload?.versionCode)
        assertEquals(sha, result?.bestDownload?.sha256)
        assertEquals(249, result?.newestUnavailable?.versionCode)
    }

    @Test fun reportsUnavailableWhenAllAttachmentsAreInvalid() {
        assertThrows(UnavailableReleaseApkException::class.java) {
            selectAvailableUpdate(JSONArray().put(release(asset(249, null))), "0.13.1", 247)
        }
    }

    @Test fun newerBrokenPreviewDoesNotLookUpToDate() {
        val installed = release(asset(246, "ab".repeat(32)))
        val broken = release(asset(248, null))
        val releases = JSONArray().put(broken).put(installed)
        assertThrows(UnavailableReleaseApkException::class.java) {
            selectAvailableUpdate(releases, "0.13.1", 246)
        }
        assertNull(selectAvailableUpdate(releases, "0.13.1", 248))
        releases.put(release(asset(247, "cd".repeat(32))))
        assertEquals(247, selectAvailableUpdate(releases, "0.13.1", 246)?.versionCode)
    }

    @Test fun newerBrokenAttachmentInTheSameReleaseDoesNotLookUpToDate() {
        val mixed = release(asset(248, null), asset(247, "ab".repeat(32)))
        val releases = JSONArray().put(mixed)
        assertEquals(248, assertThrows(UnavailableReleaseApkException::class.java) {
            selectAvailableUpdate(releases, "0.13.1", 247)
        }.release.versionCode)
        assertEquals(247, selectAvailableUpdate(releases, "0.13.1", 246)?.versionCode)
        assertNull(selectAvailableUpdate(releases, "0.13.1", 248))
    }
}
