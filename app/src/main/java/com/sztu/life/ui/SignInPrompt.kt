package com.sztu.life.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedListItem
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
internal fun PageStatusPrompt(
    colors: PageColors,
    icon: ImageVector,
    title: String,
    subtitle: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    failure: Boolean = false,
) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Avoid attaching a competing scroll target to empty pager tabs. Keep the
        // fallback for landscape, narrow windows and large accessibility fonts.
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val scroll = if (maxHeight < 340.dp * maxOf(1f, fontScale) || maxWidth < 300.dp) {
            Modifier.verticalScroll(rememberScrollState())
        } else Modifier
        Column(
            scroll.padding(bottom = 64.dp).widthIn(max = 480.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(60.dp).background(
                    if (failure) colors.error.copy(alpha = .10f) else colors.primaryContainer.copy(alpha = .5f),
                    CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                PageIcon(icon, null, if (failure) colors.error else colors.primary, Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            PageText(title, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            PageText(subtitle, fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            when (LocalUiMode.current) {
                UiMode.Miuix -> if (failure) {
                    PageAction(action, onClick = onClick)
                } else Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(title = action, onClick = onClick)
                }
                UiMode.Material -> if (failure) {
                    FilledTonalButton(onClick = onClick) { Text(action) }
                } else SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    content = listOf({
                        SegmentedListItem(
                            onClick = onClick,
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceBright,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
                            ),
                            headlineContent = { Text(action) },
                        )
                    }),
                )
            }
        }
    }
}
