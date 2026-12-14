package com.sztu.life.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardOptions
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog

/**
 * Dialog container following the UI skills: Miuix `OverlayDialog` in Miuix mode, Material 3
 * surface dialog in Material mode. Buttons live in the content slot for both hosts.
 */
@Composable
fun AppDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> OverlayDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }

        UiMode.Material -> {
            val transitionState = remember { MutableTransitionState(false) }
            transitionState.targetState = show
            if (transitionState.currentState || transitionState.targetState) {
                Dialog(
                    onDismissRequest = onDismissRequest,
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        AnimatedVisibility(
                            visibleState = transitionState,
                            enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.92f),
                            exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.92f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                tonalElevation = 6.dp,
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
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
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
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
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

/** Dialog action row; uses Miuix `TextButton` or Material 3 `TextButton` per current mode. */
@Composable
fun AppDialogActions(
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String = "",
    onDismiss: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    topPadding: Dp = 10.dp,
) {
    val resolvedDismissText = dismissText.ifBlank { stringResource(com.ovolife.app.R.string.action_cancel) }
    when (LocalUiMode.current) {
        UiMode.Miuix -> Row(
            modifier = Modifier.fillMaxWidth().padding(top = topPadding),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp),
        ) {
            if (onDismiss != null) {
                MiuixTextButton(
                    text = resolvedDismissText,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
            MiuixTextButton(
                text = confirmText,
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.weight(1f),
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
            )
        }

        UiMode.Material -> Row(
            modifier = Modifier.fillMaxWidth().padding(top = topPadding),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
        ) {
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text(resolvedDismissText) }
            }
            Spacer(Modifier.weight(1f))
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


















