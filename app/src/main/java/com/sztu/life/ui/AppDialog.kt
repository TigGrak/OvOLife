package com.sztu.life.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import kotlinx.coroutines.flow.first
import android.view.WindowManager.LayoutParams
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardOptions
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.dialog.MiuixPopupCard
import com.ovolife.app.ui.component.dialog.OnCardExitInterrupted
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole

/**
 * A KernelSU-style glass card in Miuix mode, Material 3
 * surface dialog in Material mode. Buttons live in the content slot for both hosts.
 * [panelModifier] applies outside the panel's shape, not to its content or the scrim.
 */
@Composable
fun AppDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    uninterruptedExit: Boolean = false,
    materialSettingsStyle: Boolean = false,
    panelModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> MiuixPopupCard(
            show = show,
            title = title,
            summary = summary,
            modifier = panelModifier,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
            uninterruptedExit = uninterruptedExit,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }

        UiMode.Material -> AnimatedMaterialDialog(show, onDismissRequest, onDismissFinished, uninterruptedExit) {
            Box(Modifier.padding(24.dp).then(if (materialSettingsStyle) Modifier.widthIn(max = 560.dp) else Modifier)) {
                Surface(
                    modifier = panelModifier,
                    shape = if (materialSettingsStyle) MaterialTheme.shapes.extraLarge else RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = if (materialSettingsStyle) 0.dp else 6.dp,
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        if (summary != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        content()
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnimatedMaterialDialog(
    show: Boolean, onDismissRequest: () -> Unit, onDismissFinished: (() -> Unit)? = null,
    uninterruptedExit: Boolean = false, content: @Composable () -> Unit,
) {
    var interrupted by remember(show) { mutableStateOf(false) }
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = show
    var presented by remember { mutableStateOf(false) }
    val finish by rememberUpdatedState(onDismissFinished)
    if (show) SideEffect { presented = true }
    LaunchedEffect(show, interrupted, transitionState) {
        if (!show && presented) {
            if (!interrupted) snapshotFlow {
                transitionState.isIdle && !transitionState.currentState && !transitionState.targetState
            }.first { it }
            presented = false
            finish?.invoke()
        }
    }
    if (!interrupted && (transitionState.currentState || transitionState.targetState || !transitionState.isIdle)) {
        OnCardExitInterrupted(!show && !uninterruptedExit) { interrupted = true }
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            // The system dim layer can keep blocking input after the dialog stops
            // accepting touches. Animate our own scrim with the card instead.
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                window?.clearFlags(LayoutParams.FLAG_DIM_BEHIND)
                window?.setWindowAnimations(0)
                val flags = LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_FOCUSABLE
                if (show) window?.clearFlags(flags) else window?.addFlags(flags)
            }
            val dismiss by rememberUpdatedState(onDismissRequest)
            AnimatedVisibility(visibleState = transitionState, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Spacer(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.48f))
                        .pointerInput(Unit) { detectTapGestures { dismiss() } })
                    Box(Modifier.safeDrawingPadding().animateEnterExit(
                        enter = scaleIn(tween(220), initialScale = 0.92f),
                        exit = scaleOut(tween(160), targetScale = 0.92f),
                    )) { content() }
                }
            }
        }
    }
}

/** Text input: Miuix `TextField` in Miuix mode, Material 3 `OutlinedTextField` in Material mode. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    password: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (password) {
        var visible by remember { mutableStateOf(false) }
        if (LocalUiMode.current == UiMode.Miuix) {
            var textValue by remember { mutableStateOf(TextFieldValue(value)) }
            LaunchedEffect(value) {
                if (textValue.text != value) {
                    textValue = TextFieldValue(value, selection = TextRange(value.length))
                }
            }
            top.yukonga.miuix.kmp.basic.TextField(
                value = textValue,
                onValueChange = {
                    textValue = it
                    onValueChange(it.text)
                },
                label = label,
                useLabelAsPlaceholder = true,
                enabled = enabled,
                modifier = Modifier
                    .then(modifier)
                    .padding(vertical = 4.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    top.yukonga.miuix.kmp.basic.IconButton(
                        onClick = { visible = !visible },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        top.yukonga.miuix.kmp.basic.Icon(
                            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (visible) com.ovolife.app.R.string.password_hide else com.ovolife.app.R.string.password_show,
                            ),
                            tint = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                },
            )
        } else {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (visible) com.ovolife.app.R.string.password_hide else com.ovolife.app.R.string.password_show,
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
        return
    }
    when (LocalUiMode.current) {
        UiMode.Miuix -> {
            val state = rememberTextFieldState(value)
            val latestValue by rememberUpdatedState(value)
            var visible by remember { mutableStateOf(false) }
            LaunchedEffect(value) {
                if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value)
            }
            LaunchedEffect(state) {
                snapshotFlow { state.text.toString() }.collect { text ->
                    if (text != latestValue) onValueChange(text)
                }
            }
            MiuixTextField(
                state = state,
                label = label,
                useLabelAsPlaceholder = true,
                enabled = enabled,
                modifier = Modifier
                    .then(modifier)
                    .padding(vertical = 4.dp),
                lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = if (password) {
                        KeyboardOptions(keyboardType = KeyboardType.Password)
                    } else {
                        KeyboardOptions.Default
                    },
                    outputTransformation = if (password && !visible) PasswordMask else null,
                    trailingIcon = if (password) {
                    {
                        top.yukonga.miuix.kmp.basic.IconButton(onClick = { visible = !visible }) {
                            top.yukonga.miuix.kmp.basic.Icon(
                                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (visible) "隐藏密码" else "显示密码",
                                tint = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }

        UiMode.Material -> {
            var visible by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                enabled = enabled,
                singleLine = true,
                modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
                visualTransformation = if (password && !visible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                trailingIcon = if (password) {
                    {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (visible) "隐藏密码" else "显示密码",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }
    }
}

/** Dialog action row, styled to match its Miuix or Material container. */
@Composable
fun AppDialogActions(
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String = "",
    onDismiss: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    topPadding: Dp = 10.dp,
    materialSettingsStyle: Boolean = false,
) {
    val resolvedDismissText = dismissText.ifBlank { stringResource(com.ovolife.app.R.string.action_cancel) }
    when (LocalUiMode.current) {
        UiMode.Miuix -> Row(
            modifier = Modifier.fillMaxWidth().padding(top = topPadding),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp),
        ) {
            if (onDismiss != null) {
                GlassDialogButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    MiuixText(resolvedDismissText)
                }
            }
            GlassDialogButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            ) {
                MiuixText(confirmText)
            }
        }

        UiMode.Material -> Row(
            modifier = Modifier.fillMaxWidth().padding(top = topPadding),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
        ) {
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text(resolvedDismissText) }
            }
            if (!materialSettingsStyle) Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                colors = ButtonDefaults.textButtonColors(),
            ) { Text(confirmText) }
        }
    }
}

private object PasswordMask : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val length = length
        if (length == 0) return
        replace(0, length, "•".repeat(length))
    }
}


















