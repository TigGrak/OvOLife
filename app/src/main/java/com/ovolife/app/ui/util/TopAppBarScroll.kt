package com.ovolife.app.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * As in the KernelSU manager, install this before the app bar's nested-scroll connection.
 * The bar gets the unconsumed scroll first; only the remainder stretches the content.
 */
@Composable
internal fun Modifier.overScrollTopAppBar(scrollBehavior: ScrollBehavior): Modifier {
    val state = scrollBehavior.state
    val onOffsetChanged = remember(state) { { offset: Float -> state.overscrollOffset = offset } }
    return overScrollVertical(onOffsetChanged = onOffsetChanged)
}
