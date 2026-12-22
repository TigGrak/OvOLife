package com.ovolife.app.ui.component.dialog

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.glass.GlassCard
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.drawWithContent
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.MiuixPopupHost
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import com.ovolife.app.ui.util.LocalPageBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.layout.DialogDefaults

/** Inset surface for related preferences; each row retains its own touch target. */
@Composable
internal fun MiuixDialogGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), content = content)
}

internal class DialogTransitions {
    val cards = mutableStateMapOf<Any, Boolean>()
    val pending = mutableSetOf<() -> Unit>()
}

internal val LocalDialogTransitions = staticCompositionLocalOf<DialogTransitions?> { null }

@Composable
internal fun Modifier.interruptCardExits(): Modifier {
    val transitions = LocalDialogTransitions.current ?: return this
    return pointerInput(transitions) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            transitions.pending.toList().forEach { it() }
        }
    }
}

@Composable
internal fun OnCardExitInterrupted(active: Boolean, finish: () -> Unit) {
    val transitions = LocalDialogTransitions.current ?: return
    if (!active) return
    val latest by rememberUpdatedState(finish)
    DisposableEffect(transitions) {
        val callback = { latest() }
        transitions.pending.add(callback)
        onDispose { transitions.pending.remove(callback) }
    }
}

private object EmptyHitRegion : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rectangle(Rect.Zero)
}

@Composable
internal fun InterruptiblePopupHost() {
    val states = LocalDialogTransitions.current?.cards
    val exiting = !states.isNullOrEmpty() && states.values.none { it }
    // During exit the full-screen tap detector must no longer win hit testing.
    // Replay the exiting layer outside the empty clip, preserving the glass
    // backdrop's window coordinates. No bitmap readback or extra layer at rest.
    val layer = rememberGraphicsLayer()
    val exitModifier = if (!exiting) Modifier else Modifier
        .drawWithContent {
            drawContent()
            drawLayer(layer)
        }
        .graphicsLayer { shape = EmptyHitRegion; clip = true }
        .drawWithContent { layer.record { this@drawWithContent.drawContent() } }
    Box(Modifier.fillMaxSize().then(exitModifier)) { MiuixPopupHost() }
}

/** Render in the root Scaffold, outside the backdrop being sampled. With blur off,
 * or if the device has no runtime shader support, GlassDialog uses its opaque surface.
 */
@Composable
internal fun MiuixPopupCard(
    show: Boolean,
    onDismissRequest: (() -> Unit)? = null,
    title: String? = null,
    summary: String? = null,
    modifier: Modifier = Modifier,
    insideMargin: DpSize = DialogDefaults.insideMargin,
    onDismissFinished: (() -> Unit)? = null,
    uninterruptedExit: Boolean = false,
    content: @Composable () -> Unit,
) {
    val transitions = LocalDialogTransitions.current
    val token = remember { Any() }
    DisposableEffect(transitions) {
        onDispose { transitions?.cards?.remove(token) }
    }
    SideEffect {
        val states = transitions?.cards
        if (states != null && (show || token in states)) states[token] = show
    }
    var interrupted by remember(show) { mutableStateOf(false) }
    val finished by rememberUpdatedState(onDismissFinished)
    OnCardExitInterrupted(!show && !uninterruptedExit && transitions?.cards?.containsKey(token) == true) {
        interrupted = true
        transitions?.cards?.remove(token)
        finished?.invoke()
    }
    if (interrupted) return
    GlassDialog(
        onDismissFinished = { transitions?.cards?.remove(token); finished?.invoke() },
        show = show,
        onDismissRequest = { if (show) onDismissRequest?.invoke() },
        backdrop = LocalPageBackdrop.current,
        title = title,
        summary = summary,
        modifier = modifier.focusGroup(),
        insideMargin = insideMargin,
        content = content,
    )
}
