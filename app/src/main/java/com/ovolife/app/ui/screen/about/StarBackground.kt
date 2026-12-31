package com.ovolife.app.ui.screen.about

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun Modifier.starBackground(accent: Color): Modifier {
    var visible by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val phase = if (visible && resumed) {
        rememberInfiniteTransition(label = "Star glow").animateFloat(
            initialValue = 0f, targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing)),
            label = "Orbit",
        )
    } else null

    return onVisibilityChanged(minFractionVisible = 0.05f) { visible = it }.drawWithCache {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
        hsv[0] = (hsv[0] + 55f) % 360f
        val companion = Color.hsv(hsv[0], hsv[1], hsv[2])
        val radius = size.width * .42f
        fun glow(color: Color) = Brush.radialGradient(
            listOf(color.copy(alpha = .22f), color.copy(alpha = 0f)), Offset.Zero, radius,
        )
        val first = glow(accent)
        val second = glow(companion)
        val sparkle = Path().apply {
            moveTo(0f, -1f)
            quadraticTo(.1f, -.1f, .8f, 0f)
            quadraticTo(.1f, .1f, 0f, 1f)
            quadraticTo(-.1f, .1f, -.8f, 0f)
            quadraticTo(-.1f, -.1f, 0f, -1f)
            close()
        }
        val stars = floatArrayOf(.08f, .17f, .23f, .84f, .49f, .16f, .57f, .68f,
            .66f, .32f, .72f, .83f, .79f, .47f, .87f, .18f, .94f, .81f)
        val unit = 1.dp.toPx()
        // Read the animation only during drawing. Brushes and paths stay cached.
        onDrawBehind {
            val t = phase?.value ?: 0f
            val w = size.width
            val h = size.height
            clipRect {
                withTransform({ translate(w * (.35f + .27f * sin(t)), h * (.8f + .4f * cos(t))) }) {
                    drawCircle(first, radius, center = Offset.Zero)
                }
                withTransform({ translate(w * (.7f + .24f * cos(t)), h * (.2f + .5f * sin(t))) }) {
                    drawCircle(second, radius, center = Offset.Zero)
                }
                for (i in stars.indices step 2) {
                    val wave = .5f + .5f * sin(t * 3 + i * 2.3f)
                    val r = unit * (1.5f + wave * if (i % 4 == 0) 3.5f else 1.5f)
                    withTransform({
                        translate(w * stars[i] + 5 * unit * sin(t + i), h * stars[i + 1] + 2 * unit * cos(t + i))
                        scale(r, r, Offset.Zero)
                    }) { drawPath(sparkle, accent, alpha = .12f + .55f * wave) }
                }
            }
        }
    }
}
