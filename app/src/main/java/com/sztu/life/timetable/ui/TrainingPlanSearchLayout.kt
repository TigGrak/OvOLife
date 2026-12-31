package com.sztu.life.timetable.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.ovolife.app.ui.component.miuix.searchPageModifier
import com.ovolife.app.ui.screen.colorpalette.isWideThemeWindow
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.util.overScrollTopAppBar
import com.ovolife.app.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.SearchStatus
import com.ovolife.app.ui.component.material.SearchAppBar
import com.ovolife.app.ui.component.material.TopBarBackButton
import com.ovolife.app.ui.component.miuix.GlassSearchButton
import com.ovolife.app.ui.component.miuix.GlassSearchRoute
import com.ovolife.app.ui.component.miuix.SearchPager

// KernelSU a3958a6a, screen/sulog: the route owns the overlay, the pager owns result scrolling.
@Composable
internal fun TrainingPlanSearchLayout(
    browseState: LazyListState,
    detailOpen: Boolean,
    onBack: () -> Unit,
    onSearchVisible: (Boolean) -> Unit,
    content: @Composable (Modifier, PaddingValues) -> Unit,
    results: @Composable (String, LazyListState, PaddingValues) -> Unit,
) {
    val title = stringResource(R.string.training_plan_title)
    var query by rememberSaveable { mutableStateOf("") }
    if (LocalUiMode.current == UiMode.Miuix) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        val status = SearchStatus(
            label = stringResource(R.string.training_plan_search_hint),
            searchText = query,
            current = if (expanded) SearchStatus.Status.EXPANDED else SearchStatus.Status.COLLAPSED,
            resultStatus = if (query.isBlank()) SearchStatus.ResultStatus.DEFAULT else SearchStatus.ResultStatus.SHOW,
        )
        SideEffect { onSearchVisible(expanded) }
        GlassSearchRoute(active = !detailOpen) {
            val enableBlur = LocalEnableBlur.current
            val backdrop = rememberBlurBackdrop(enableBlur)
            val scrollBehavior = MiuixScrollBehavior()
            MiuixScaffold(
                modifier = status.searchPageModifier(),
                topBar = {
                    val overlap = remember(browseState, scrollBehavior) {
                        derivedStateOf { browseState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f }
                    }
                    GlassTopAppBar(
                        expandable = !isWideThemeWindow(),
                        contentModifier = Modifier.glassSearchBarTransition(status.shouldExpand(), enableBlur) { 1f },
                        backdrop = backdrop,
                        progressiveBlur = true,
                        title = title,
                        navigationIcon = {
                            GlassIconButton(onClick = onBack) {
                                val layoutDirection = LocalLayoutDirection.current
                                Icon(
                                    modifier = Modifier.size(28.dp).graphicsLayer {
                                        if (layoutDirection == LayoutDirection.Rtl) scaleX = -1f
                                    },
                                    imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        },
                        actions = {
                            GlassSearchButton(stringResource(R.string.search)) { expanded = true }
                        },
                        scrollBehavior = scrollBehavior,
                        isContentScrolled = overlap.value,
                        backgroundAlpha = { if (overlap.value) 1f else 0f },
                    )
                },
                popupHost = {},
                contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
            ) { inner ->
                content(
                    Modifier.fillMaxSize()
                        .then(if (backdrop == null) Modifier else Modifier.layerBackdrop(backdrop))
                        .navigationBarsPadding()
                        .scrollEndHaptic()
                        .overScrollTopAppBar(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    inner,
                )
            }
            status.SearchPager(onSearchStatusChange = {
                expanded = it.shouldExpand()
                query = it.searchText
            }) { state, padding -> results(query, state, padding) }
        }
    } else {
        val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
        val list = rememberLazyListState()
        val update: (String) -> Unit = {
            if (it != query) list.requestScrollToItem(0)
            query = it
        }
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            topBar = {
                SearchAppBar(
                    title = { Text(title) },
                    searchText = query,
                    onSearchTextChange = update,
                    onClearClick = { update("") },
                    onSearchVisible = onSearchVisible,
                    snackbarHostState = remember { SnackbarHostState() },
                    navigationIcon = { TopBarBackButton(onBack, contentDescription = stringResource(R.string.action_back)) },
                    scrollBehavior = scroll,
                    searchContent = { bottom, _ ->
                        if (query.isNotBlank()) results(query, list, PaddingValues(bottom = bottom))
                    },
                )
            },
        ) { inner -> content(Modifier.fillMaxSize().padding(inner), PaddingValues(0.dp)) }
    }
}
