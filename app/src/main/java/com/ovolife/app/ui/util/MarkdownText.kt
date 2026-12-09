package com.ovolife.app.ui.util

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * Minimal GitHub-flavoured markdown renderer for release notes:
 * headings, bullet lists, bold, inline code and links.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val text = rememberMarkdown(markdown)
    if (LocalUiMode.current == UiMode.Miuix) {
        Text(
            text = text,
            modifier = modifier,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onBackground,
        )
    } else {
        Text(
            text = text,
            modifier = modifier,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun rememberMarkdown(source: String): AnnotatedString =
    androidx.compose.runtime.remember(source) { buildMarkdown(source) }

private fun buildMarkdown(source: String): AnnotatedString = buildAnnotatedString {
    val lines = source.replace("\r\n", "\n").split("\n")
    lines.forEachIndexed { index, raw ->
        var line = raw.trimEnd()
        if (line.isBlank()) {
            if (index != lines.lastIndex) append("\n")
            return@forEachIndexed
        }
        val headingLevel = line.takeWhile { it == '#' }.length
        if (headingLevel in 1..6 && line.length > headingLevel && line[headingLevel] == ' ') {
            line = line.substring(headingLevel + 1)
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)) {
                appendInline(line)
            }
        } else {
            val bullet = line.startsWith("- ") || line.startsWith("* ")
            if (bullet) line = "• " + line.substring(2)
            else if (line.matches(Regex("^\\d+\\.\\s.*"))) {
                line = line.replaceFirst(Regex("^(\\d+)\\.\\s"), "$1. ")
            }
            appendInline(line)
        }
        if (index != lines.lastIndex) append("\n")
    }
}

private fun AnnotatedString.Builder.appendInline(line: String) {
    var i = 0
    while (i < line.length) {
        when {
            line.startsWith("**", i) -> {
                val end = line.indexOf("**", i + 2)
                if (end > i) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(line.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(line[i]); i++
                }
            }
            line.startsWith("`", i) -> {
                val end = line.indexOf('`', i + 1)
                if (end > i) {
                    withStyle(SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)) {
                        append(line.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(line[i]); i++
                }
            }
            line.startsWith("[", i) -> {
                val close = line.indexOf(']', i + 1)
                val openParen = if (close >= 0) line.indexOf('(', close) else -1
                val closeParen = if (openParen >= 0) line.indexOf(')', openParen) else -1
                if (close > i && openParen == close + 1 && closeParen > openParen) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) {
                        append(line.substring(i + 1, close))
                    }
                    i = closeParen + 1
                } else {
                    append(line[i]); i++
                }
            }
            else -> {
                append(line[i]); i++
            }
        }
    }
}

