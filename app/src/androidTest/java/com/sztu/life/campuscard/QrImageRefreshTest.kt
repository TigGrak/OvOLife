package com.sztu.life.campuscard

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class QrImageRefreshTest {

    @get:Rule
    val rule = createComposeRule()

    private fun pngBase64(width: Int, height: Int): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    @Test
    fun newBase64ReplacesDecodedQrImage() {
        val current = mutableStateOf(pngBase64(10, 10))
        val observed = AtomicReference<String>("")
        rule.setContent {
            val image by rememberQrImage(current.value)
            LaunchedEffect(image) {
                observed.set(image?.let { "${it.width}x${it.height}" }.orEmpty())
            }
        }
        rule.waitUntil(5_000) { observed.get() == "10x10" }
        rule.runOnUiThread { current.value = pngBase64(20, 20) }
        rule.waitUntil(5_000) { observed.get() == "20x20" }
        assertEquals("20x20", observed.get())
    }
}
