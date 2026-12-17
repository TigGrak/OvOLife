package com.ovolife.app.ui.component.bottombar

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalMainPagerState
import com.ovolife.app.ui.component.FloatingBottomBar
import com.ovolife.app.ui.component.FloatingBottomBarItem
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBar
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBarBlur
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Schedule
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun BottomBarMiuix(
    blurBackdrop: LayerBackdrop?,
    backdrop: Backdrop,
    modifier: Modifier,
) {
    val mainState = LocalMainPagerState.current
    val enableFloatingBottomBar = LocalEnableFloatingBottomBar.current
    val enableFloatingBottomBarBlur = LocalEnableFloatingBottomBarBlur.current

    val items = BottomBarDestination.entries.map { destination ->
        NavigationItem(
            label = stringResource(destination.label),
            icon = destination.icon,
        )
    }
    // Match the KSU tap guard so gaps in the glass bar don't activate the page underneath.
    val guardedModifier = modifier.pointerInput(Unit) { detectTapGestures {} }
    if (!enableFloatingBottomBar) {
        GlassNavigationBar(
            items = items.map { GlassNavigationItem(icon = it.icon, label = it.label) },
            selectedIndex = mainState.selectedPage,
            onSelect = mainState::animateToPage,
            backdrop = blurBackdrop,
            modifier = guardedModifier.padding(horizontal = 24.dp).widthIn(max = 400.dp),
        )
    } else {
        val navigationInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottomPadding = if (navigationInset > 0.dp) navigationInset + 8.dp else 28.dp
        val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
        val sidePadding = ((windowWidth - 252.dp) / 2).coerceIn(0.dp, 28.dp)
        FloatingBottomBar(
            modifier = guardedModifier.padding(start = sidePadding, end = sidePadding, bottom = bottomPadding),
            selectedIndex = mainState.selectedPage,
            onSelected = { mainState.animateToPage(it) },
            backdrop = backdrop,
            tabsCount = items.size,
            isBlurEnabled = enableFloatingBottomBarBlur && isRuntimeShaderSupported(),
        ) {
            items.forEachIndexed { index, item ->
                FloatingBottomBarItem(
                    selected = mainState.selectedPage == index,
                    onClick = {
                        mainState.animateToPage(index)
                    },
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = MiuixTheme.colorScheme.onSurface
                    )
                    Text(
                        text = item.label,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible
                    )
                }
            }
        }
    }
}

enum class BottomBarDestination(
    @get:StringRes val label: Int,
    val icon: ImageVector,
) {
    Timetable(R.string.tab_timetable, MiuixIcons.Symbol.Schedule.toImageVector()),
    CampusCard(R.string.tab_campus, Icons.Rounded.CreditCard),
    Setting(R.string.tab_settings, MiuixIcons.Symbol.AppSettings.toImageVector())
}

