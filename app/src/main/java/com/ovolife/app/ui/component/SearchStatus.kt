// Adapted from tiann/KernelSU a3958a6a (GPL-3.0), SearchStatus.kt. OvOLife integration.
package com.ovolife.app.ui.component

import androidx.compose.runtime.Stable

@Stable
data class SearchStatus(
    val label: String,
    val searchText: String = "",
    val current: Status = Status.COLLAPSED,
    val resultStatus: ResultStatus = ResultStatus.DEFAULT
) {
    fun isCollapsed() = current == Status.COLLAPSED
    fun shouldExpand() = current == Status.EXPANDED

    enum class Status { EXPANDED, COLLAPSED }
    enum class ResultStatus { DEFAULT, EMPTY, LOAD, SHOW }
}
