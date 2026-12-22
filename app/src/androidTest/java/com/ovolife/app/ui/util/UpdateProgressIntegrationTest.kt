package com.ovolife.app.ui.util

import android.app.Notification
import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.ui.MainActivity
import java.net.InetAddress
import java.net.ServerSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.concurrent.thread

/** Loopback only. Intercept the installer intent without installing the fixture. */
class UpdateProgressIntegrationTest {
    @Test
    fun sendProgressThenSuccessAndRetryFailureWithoutStaleNotifications() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("synthetic_fixture") == "true")
        val fixture = ctx.filesDir.resolve("synthetic-download-fixture.apk")
        assumeTrue(fixture.isFile && ctx.packageManager.canRequestPackageInstalls())
        val manager = ctx.getSystemService(NotificationManager::class.java)
        assumeTrue(manager.areNotificationsEnabled())
        val data = fixture.readBytes()
        val digest = ApkVerifier.sha256Hex(data)
        assertEquals(InstrumentationRegistry.getArguments().getString("fixture_sha"), digest)
        assertEquals(null, ApkVerifier.verify(ctx, fixture))
        val bytes = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n"
        ServerSocket(0, 3, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 12_000
            val serving = thread(name = "synthetic-update-loopback", isDaemon = true) {
                try {
                    repeat(3) {
                        server.accept().use { peer ->
                            peer.soTimeout = 5500
                            val request = peer.getInputStream().bufferedReader()
                            var line = request.readLine()
                            while (!line.isNullOrEmpty()) line = request.readLine()
                            peer.getOutputStream().apply {
                                write(bytes.toByteArray())
                                flush()
                                Thread.sleep(350)
                                for (from in data.indices step 65536) {
                                    write(data, from, minOf(65536, data.size - from))
                                    flush()
                                    Thread.sleep(125)
                                }
                            }
                        }
                    }
                } catch (_: java.io.IOException) { /* Closed or timed out; the assertions report the missing progress. */ }
            }
            fun statuses() = manager.activeNotifications.filter { it.notification.channelId == "ovolife_update" }
            fun until(description: String, condition: () -> Boolean) {
                val end = SystemClock.elapsedRealtime() + 12_000
                while (SystemClock.elapsedRealtime() < end) {
                    if (condition()) return
                    SystemClock.sleep(55)
                }
                error("Did not observe $description, actual notification ids: ${statuses().map { it.id }}")
            }
            val url = "http://127.0.0.1:${server.localPort}/synthetic.apk"
            ActivityScenario.launch(MainActivity::class.java).use { app ->
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val installer = instrumentation.addMonitor(
                    android.content.IntentFilter(android.content.Intent.ACTION_VIEW).apply {
                        addDataType("application/vnd.android.package-archive")
                        addDataScheme("content")
                    }, null, true,
                )
                try {
                    app.onActivity { UpdateDownloader.start(it, url, digest) }
                    until("initial progress") { statuses().any { it.id == 4100 } }
                    val percentages = linkedSetOf<Int>()
                    until("verified download result") {
                        val records = statuses()
                        val progress = records.firstOrNull { it.id == 4100 }?.notification
                        if (progress != null) {
                            assertEquals(Notification.CATEGORY_PROGRESS, progress.category)
                        }
                        progress?.extras?.let { info ->
                            if (!info.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) {
                                percentages += info.getInt(Notification.EXTRA_PROGRESS)
                            }
                        }
                        installer.hits == 1 && records.none { it.id == 4100 || it.id == 4102 }
                    }
                    assertTrue(percentages.count { it in 1..99 } >= 3)
                    assertTrue(percentages.toList().zipWithNext().all { (a, b) -> b >= a })
                    assertEquals(digest, ApkVerifier.sha256Hex(UpdateDownloader.file(ctx).readBytes()))
                    app.onActivity { UpdateDownloader.start(it, url, digest) }
                    until("background test started") { statuses().any { it.id == 4100 } }
                    app.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
                    until("background completion") {
                        val records = statuses()
                        records.any { it.id == 4102 } && records.none { it.id == 4100 }
                    }
                    assertEquals(1, installer.hits)
                    app.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                    app.onActivity { UpdateDownloader.start(it, url, "0".repeat(64)) }
                    until("retry clearing stale completion") {
                        val records = statuses()
                        records.any { it.id == 4100 } && records.none { it.id == 4102 || it.id == 4103 }
                    }
                    until("verification failure with progress removed") {
                        val records = statuses()
                        records.any { it.id == 4103 } && records.none { it.id == 4100 || it.id == 4102 }
                    }
                    println("Retry cleared completion; digest mismatch left only a failure notification")
                    assertEquals(
                        com.ovolife.app.BuildConfig.VERSION_CODE.toLong(),
                        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode,
                    )
                    assertFalse(java.io.File(UpdateDownloader.file(ctx).path + ".part").exists())
                } finally {
                    instrumentation.removeMonitor(installer)
                    statuses().forEach { manager.cancel(it.tag, it.id) }
                }
            }
            serving.join(2000)
        }
    }
}
