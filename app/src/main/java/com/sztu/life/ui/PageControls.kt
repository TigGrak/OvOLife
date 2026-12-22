package com.sztu.life.ui

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton

@Composable
internal fun PageSpinner(size: Dp = 20.dp) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> InfiniteProgressIndicator(size = size, color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary)
        UiMode.Material -> CircularProgressIndicator(Modifier.size(size), strokeWidth = 2.dp,
            color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun PageAction(label: String, onClick: () -> Unit, secondary: Boolean = false, fullWidth: Boolean = false) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> MiuixTextButton(text = label, onClick = onClick,
            modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier,
            colors = if (secondary) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColorsPrimary())
        UiMode.Material -> TextButton(onClick = onClick) { Text(label) }
    }
}

@Composable
internal fun PageText(
    text: String, modifier: Modifier = Modifier, color: Color = rememberPageColors().onBackground,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    lineHeight: TextUnit = TextUnit.Unspecified, textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        MiuixText(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
            lineHeight = lineHeight, textAlign = textAlign, maxLines = maxLines, overflow = overflow)
    } else {
        Text(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
            lineHeight = lineHeight, textAlign = textAlign, maxLines = maxLines, overflow = overflow)
    }
}

@Composable
internal fun PageIcon(
    imageVector: ImageVector, contentDescription: String?, tint: Color, modifier: Modifier = Modifier,
) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> top.yukonga.miuix.kmp.basic.Icon(imageVector, contentDescription, modifier, tint)
        UiMode.Material -> androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
    }
}
