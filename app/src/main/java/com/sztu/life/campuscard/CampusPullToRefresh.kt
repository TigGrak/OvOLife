package com.sztu.life.campuscard

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.ScrollBehavior

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampusPullToRefresh(
    refreshing: Boolean,
    failed: Boolean,
    inner: PaddingValues,
    scroll: ScrollBehavior?,
    onPull: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        PullToRefresh(
            isRefreshing = refreshing, onRefresh = onPull,
            modifier = modifier.fillMaxSize(), contentPadding = inner,
            refreshTexts = listOf(
                stringResource(R.string.wallet_pull),
                stringResource(R.string.wallet_release),
                stringResource(R.string.wallet_refreshing),
                stringResource(if (failed) R.string.wallet_refresh_failed else R.string.wallet_refreshed),
            ),
            topAppBarScrollBehavior = scroll, content = content,
        )
    } else {
        val state = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = onPull, state = state,
            modifier = modifier.fillMaxSize(),
            indicator = {
                Box(Modifier.align(Alignment.TopCenter).padding(top = inner.calculateTopPadding())) {
                    PullToRefreshDefaults.Indicator(state = state, isRefreshing = refreshing)
                }
            },
        ) { content() }
    }
}
