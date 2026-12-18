package com.sztu.life.campuscard

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QrImageRefreshTest {
    @get:Rule val compose = createComposeRule()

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
        compose.setContent {
            val frame = rememberCampusQrArtwork(null, current.value, Color.Black)
            LaunchedEffect(frame) {
                val image = (frame as? CampusQrArtwork.Decoded)?.bitmap
                observed.set(image?.let { "${it.width}x${it.height}" }.orEmpty())
            }
        }
        compose.waitUntil(5_000) { observed.get() == "10x10" }
        compose.runOnIdle { current.value = pngBase64(20, 20) }
        compose.waitUntil(5_000) { observed.get() == "20x20" }
        assertEquals("20x20", observed.get())
    }

    @Test
    fun replacementIsDrawnWithTheCoverBeforeTheNewImageBecomesReadable() {
        val fixture = installFixture()
        assertEquals(Color.Red, centerColor())
        compose.runOnIdle {
            fixture.refreshing.value = true
            fixture.artwork.value = CampusQrArtwork.Pending
        }
        assertNotEquals(Color.Red, centerColor())
        compose.onNodeWithContentDescription("Test image").assertDoesNotExist()

        // Network success alone must not expose the old image while the new decode is pending.
        compose.runOnIdle { fixture.refreshing.value = false }
        assertNotEquals(Color.Red, centerColor())
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle {
                fixture.artwork.value = CampusQrArtwork.Decoded(mark(Color.Blue))
            }
            compose.mainClock.advanceTimeByFrame()
            // Replacement has entered composition but cannot reveal before its draw barrier/fade.
            assertNotEquals(Color.Blue, centerColor())
            compose.onNodeWithContentDescription("Test image").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithContentDescription("Test image").assertExists()
        assertEquals(Color.Blue, centerColor())
    }

    @Test
    fun failedRefreshRecoversOldImageButDecodeFailureOrRepeatedRefreshNeverRevealsItEarly() {
        val fixture = installFixture()
        compose.runOnIdle { fixture.refreshing.value = true }
        assertNotEquals(Color.Red, centerColor())
        // Networking failure returns the previous successful input.
        compose.runOnIdle { fixture.refreshing.value = false }
        assertEquals(Color.Red, centerColor())

        compose.runOnIdle {
            fixture.artwork.value = CampusQrArtwork.Pending
            fixture.refreshing.value = true
        }
        compose.runOnIdle { fixture.artwork.value = CampusQrArtwork.Decoded(mark(Color.Blue)) }
        assertNotEquals(Color.Blue, centerColor())
        compose.onNodeWithContentDescription("Test image").assertDoesNotExist()
        compose.runOnIdle {
            fixture.artwork.value = CampusQrArtwork.Decoded(null)
            fixture.refreshing.value = false
        }
        compose.onNodeWithText("Unavailable").assertExists()
        compose.onNodeWithContentDescription("Test image").assertDoesNotExist()
        assertNotEquals(Color.Red, centerColor())
        assertNotEquals(Color.Blue, centerColor())
    }

    @Test
    fun expiredPayloadIsNotRenderedEvenIfTheDecoderStillHasTheOldArtwork() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val label = context.getString(com.ovolife.app.R.string.campus_code_content_description)
        val current = mutableStateOf(CampusCardData("fixture", pngBase64(10, 10),
            updatedAtElapsedMs = android.os.SystemClock.elapsedRealtime()))
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                com.ovolife.app.ui.LocalUiMode provides com.ovolife.app.ui.UiMode.Material,
            ) { CampusQrCode(current.value, com.sztu.life.ui.rememberPageColors(), "Unavailable fixture") }
        }
        compose.onNodeWithContentDescription(label).assertExists()
        compose.runOnIdle {
            // Keep the exact same payload to make a reused decoded bitmap detectable.
            current.value = current.value.copy(updatedAtElapsedMs =
                android.os.SystemClock.elapsedRealtime() - CAMPUS_QR_VALID_MS)
        }
        compose.onNodeWithText("Unavailable fixture").assertExists()
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
    }

    private data class Fixture(
        val artwork: androidx.compose.runtime.MutableState<CampusQrArtwork>,
        val refreshing: androidx.compose.runtime.MutableState<Boolean>,
    )

    private fun installFixture(): Fixture {
        val f = Fixture(
            artwork = mutableStateOf(CampusQrArtwork.Decoded(mark(Color.Red))),
            refreshing = mutableStateOf(false),
        )
        compose.setContent {
            CampusQrPresentation(
                artwork = f.artwork.value,
                refreshing = f.refreshing.value,
                coverColor = Color.White,
                foreground = Color.Black,
                unavailable = "Unavailable",
                contentDescription = "Test image",
                modifier = Modifier.size(160.dp).background(Color.White).testTag("synthetic-artwork"),
            )
        }
        compose.onNodeWithContentDescription("Test image").assertExists()
        return f
    }

    private fun mark(color: Color): ImageBitmap {
        val pixels = IntArray(64 * 64)
        for (y in 29..34) for (x in 29..34) pixels[y * 64 + x] = color.toArgb()
        return Bitmap.createBitmap(pixels, 64, 64, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun centerColor(): Color {
        val pixels = compose.onNodeWithTag("synthetic-artwork").captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 2]
    }
}
