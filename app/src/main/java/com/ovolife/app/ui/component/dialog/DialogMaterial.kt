package com.ovolife.app.ui.component.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sztu.life.ui.AnimatedMaterialDialog
import com.ovolife.app.ui.component.markdown.MarkdownContent

@Composable
fun LoadingDialogMaterial(showDialog: MutableState<Boolean>) {
    AnimatedMaterialDialog(showDialog.value, {}) {
        Surface(
            modifier = Modifier.size(100.dp), shape = RoundedCornerShape(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
        }
    }
}

@Composable
fun ConfirmDialogMaterial(
    visuals: ConfirmDialogVisuals,
    confirm: () -> Unit,
    dismiss: () -> Unit,
    showDialog: MutableState<Boolean>
) {
    fun finish(action: () -> Unit) {
        if (showDialog.value) {
            showDialog.value = false
            action()
        }
    }
    AnimatedMaterialDialog(showDialog.value, { finish(dismiss) }) {
        Surface(
            modifier = Modifier.padding(24.dp).widthIn(max = 560.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(visuals.title, style = MaterialTheme.typography.headlineSmall)
                visuals.content?.let { content ->
                    Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        when {
                            visuals.isMarkdown -> MarkdownContent(content = content, isMarkdown = true)
                            visuals.isHtml -> MarkdownContent(content = content, isMarkdown = false)
                            else -> Text(content)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { finish(dismiss) }) {
                        Text(visuals.dismiss ?: stringResource(android.R.string.cancel))
                    }
                    TextButton(onClick = { finish(confirm) }) {
                        Text(visuals.confirm ?: stringResource(android.R.string.ok))
                    }
                }
            }
        }
    }
}
