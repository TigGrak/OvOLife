package com.sztu.life.campuscard

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.R
import com.sztu.life.ui.PageColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.material.isRenderEffectSupported

internal sealed interface CampusQrArtwork {
    data object Pending : CampusQrArtwork
    class Decoded(val bitmap: ImageBitmap?) : CampusQrArtwork
}

@Composable
internal fun CampusQrCode(data: CampusCardData, colors: PageColors, unavailable: String) {
    val artwork = rememberCampusQrArtwork(data.qrPayload, data.qrImageBase64, colors.onBackground)
    CampusQrPresentation(
        artwork = artwork,
        refreshing = data.refreshing,
        coverColor = colors.surface,
        foreground = colors.onBackground,
        unavailable = unavailable,
        contentDescription = stringResource(R.string.campus_code_content_description),
        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)),
    )
}

@Composable
internal fun rememberCampusQrArtwork(
    payload: String?,
    base64: String,
    foreground: Color,
): CampusQrArtwork {
    val code = payload?.takeUnless(String::isBlank)
    val encodedImage = if (code == null) base64 else ""
    val tint = if (code != null) foreground.toArgb() else 0
    // Starting a new request creates a new Pending state immediately. A cancelled decoder
    // cannot publish its result into a newer request's state.
    val result = remember(code, encodedImage, tint) { mutableStateOf<CampusQrArtwork>(CampusQrArtwork.Pending) }
    LaunchedEffect(result) {
        val bitmap = withContext(Dispatchers.Default) {
            runCatching {
                if (code != null) {
                    CampusCardQrCode.encodeBitmap(code, foreground = tint, background = 0).asImageBitmap()
                } else if (encodedImage.isNotBlank()) {
                    val bytes = Base64.decode(encodedImage, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } else {
                    null
                }
            }.getOrNull()
        }
        result.value = CampusQrArtwork.Decoded(bitmap)
    }
    return result.value
}

@Composable
internal fun CampusQrPresentation(
    artwork: CampusQrArtwork,
    refreshing: Boolean,
    coverColor: Color,
    foreground: Color,
    unavailable: String,
    contentDescription: String,
    modifier: Modifier,
) {
    var lastRecordedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val bitmap = when (artwork) {
        CampusQrArtwork.Pending -> lastRecordedBitmap
        is CampusQrArtwork.Decoded -> artwork.bitmap
    }
    val drawn = remember(bitmap) { if (bitmap != null) CompletableDeferred<Unit>() else null }
    LaunchedEffect(drawn, artwork) {
        if (bitmap == null) {
            if (artwork is CampusQrArtwork.Decoded) lastRecordedBitmap = null
        } else if (drawn != null) {
            drawn.await()
            // Wait until the render pass recording the replacement under the opaque cover
            // has finished. Decode/placement alone doesn't mean that pixels have been drawn.
            withFrameNanos { }
            lastRecordedBitmap = bitmap
        }
    }
    val concealed = refreshing || artwork == CampusQrArtwork.Pending || bitmap !== lastRecordedBitmap
    val coverAlpha = remember { Animatable(1f) }
    LaunchedEffect(concealed) {
        coverAlpha.snapTo(1f)
        if (!concealed) coverAlpha.animateTo(0f, tween(140))
    }
    val fullyRevealed by remember { derivedStateOf { coverAlpha.value == 0f } }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (bitmap != null && drawn != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription.takeIf { !concealed && fullyRevealed },
                modifier = Modifier.fillMaxSize().padding(10.dp).drawWithContent {
                    drawContent()
                    if (!drawn.isCompleted && size.width > 0f && size.height > 0f) drawn.complete(Unit)
                },
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(unavailable, fontSize = 12.sp, color = foreground)
        }

        if (concealed || !fullyRevealed) {
            Box(
                Modifier.matchParentSize()
                    // Force concealment immediately, including a refresh interrupting a reveal.
                    .graphicsLayer { alpha = if (concealed) 1f else coverAlpha.value }
                    .background(coverColor.copy(alpha = 1f)),
            ) {
                // Retain the existing unfocused look on supported renderers. This layer is
                // over solid color and never exposes the unblurred bitmap or its semantics.
                if (bitmap != null && isRenderEffectSupported()) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(10.dp).blur(14.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}
