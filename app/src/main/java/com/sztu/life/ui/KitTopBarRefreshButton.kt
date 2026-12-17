package com.sztu.life.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Keep both toolbar refresh actions in the same fixed slot and use the campus card's 20 dp ring. */
@Composable
internal fun KitTopBarRefreshButton(
    refreshing: Boolean,
    contentDescription: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    roundFeedback: Boolean = false,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val slotSize = if (isMiuix) GlassTopAppBarDefaults.ButtonSize else 48.dp
    val spinnerColor = if (isMiuix) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
    AnimatedContent(
        targetState = refreshing,
        modifier = modifier.size(slotSize),
        contentAlignment = Alignment.Center,
        transitionSpec = {
            (fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.8f)) togetherWith
                (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.8f)) using
                SizeTransform(clip = false)
        },
        label = "toolbar-refresh",
    ) { busy ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.requiredSize(20.dp),
                    color = spinnerColor,
                    strokeWidth = 2.dp,
                )
            } else {
                KitTopBarIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = contentDescription,
                    onClick = onRefresh,
                    glass = true,
                    roundFeedback = roundFeedback,
                )
            }
        }
    }
}
