package com.sztu.life.campuscard

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.core.graphics.scale
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.asAndroidBitmap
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
internal fun CampusQrCode(
    data: CampusCardData, colors: PageColors, unavailable: String,
    onArtworkSettled: () -> Unit = {},
    now: Long = android.os.SystemClock.elapsedRealtime(),
    showAutoRefresh: Boolean = false,
) {
    val frame = Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
    val fresh = data.freshAt(now)
    if (!fresh && !data.refreshing) {
        // No fresh replacement: don't bring back the old image on an error.
        Box(frame, contentAlignment = Alignment.Center) {
            com.sztu.life.ui.PageText(unavailable, fontSize = 12.sp, color = colors.onBackground)
        }
        return
    }
    val artwork = rememberCampusQrArtwork(data.qrPayload, data.qrImageBase64, colors.onBackground)
    Box(frame, contentAlignment = Alignment.Center) {
        CampusQrPresentation(
            artwork = artwork,
            refreshing = data.refreshing || !fresh,
            onArtworkSettled = onArtworkSettled,
            coverColor = colors.surface,
            foreground = colors.onBackground,
            unavailable = unavailable,
            contentDescription = stringResource(R.string.campus_code_content_description),
            modifier = Modifier.fillMaxSize(),
        )
        AnimatedVisibility(showAutoRefresh, enter = fadeIn(tween(120)), exit = fadeOut(tween(100))) {
            AutoRefreshHint(colors)
        }
    }
}

@Composable
private fun AutoRefreshHint(colors: PageColors) {
    val miuix = LocalUiMode.current == UiMode.Miuix
    val label = stringResource(R.string.campus_auto_refreshing)
    Row(
        modifier = Modifier
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .background(colors.surfaceHigh, RoundedCornerShape(if (miuix) 16.dp else 28.dp))
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.sztu.life.ui.PageSpinner()
        com.sztu.life.ui.PageText(label, fontSize = 14.sp, color = colors.onBackground)
    }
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
            }.getOrNull()?.also { it.prepareToDraw() }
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
    onArtworkSettled: () -> Unit = {},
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
    // Only a heavily downsampled preview is allowed above the solid veil. Never rely on
    // a renderer's blur support alone to hide an expired full-resolution code.
    val coverSource = lastRecordedBitmap ?: bitmap
    val preview = remember(coverSource) { coverSource?.let(::campusQrVeilPreview) }
    val coverAlpha = remember { Animatable(1f) }
    LaunchedEffect(concealed) {
        coverAlpha.snapTo(1f)
        if (!concealed) coverAlpha.animateTo(0f, tween(220, easing = LinearOutSlowInEasing))
    }
    // Soften only the low-resolution preview. The old code stays fully covered on frame one.
    val previewAlpha by animateFloatAsState(
        targetValue = if (concealed) 0.42f else 0.86f,
        animationSpec = tween(170),
        label = "QrPreviewContrast",
    )
    val fullyRevealed by remember { derivedStateOf { coverAlpha.value == 0f } }
    LaunchedEffect(concealed, fullyRevealed, artwork, onArtworkSettled) {
        if (!concealed && fullyRevealed && artwork is CampusQrArtwork.Decoded) onArtworkSettled()
    }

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
            com.sztu.life.ui.PageText(unavailable, fontSize = 12.sp, color = foreground)
        }

        if (concealed || !fullyRevealed) {
            Box(
                Modifier.matchParentSize()
                    // Force concealment immediately, including a refresh interrupting a reveal.
                    .graphicsLayer { alpha = if (concealed) 1f else coverAlpha.value }
                    .background(coverColor.copy(alpha = 1f)),
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(10.dp)
                            .graphicsLayer { alpha = previewAlpha }
                            .then(if (isRenderEffectSupported()) Modifier.blur(4.dp) else Modifier),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}

// Keep the preview below the smallest QR's 21×21 module grid.
// Scale in short steps to average the pattern instead of preserving aliased module edges.
private fun campusQrVeilPreview(source: ImageBitmap): ImageBitmap {
    val input = source.asAndroidBitmap()
    val longest = maxOf(input.width, input.height)
    var result = input
    for (limit in intArrayOf(120, 60, 30, 15)) {
        if (longest <= limit) continue
        result = result.scale((input.width.toLong() * limit / longest).toInt().coerceAtLeast(1),
            (input.height.toLong() * limit / longest).toInt().coerceAtLeast(1), true)
    }
    return result.asImageBitmap()
}
