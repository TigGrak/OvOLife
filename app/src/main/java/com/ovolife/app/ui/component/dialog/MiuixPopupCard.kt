package com.ovolife.app.ui.component.dialog

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import com.ovolife.app.ui.util.LocalPageBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.layout.DialogDefaults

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
    content: @Composable () -> Unit,
) {
    GlassDialog(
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
