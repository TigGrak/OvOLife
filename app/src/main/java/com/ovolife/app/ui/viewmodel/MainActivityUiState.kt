package com.ovolife.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.AppSettings

@Immutable
data class MainActivityUiState(
    val appSettings: AppSettings,
    val pageScale: Float,
    val enableBlur: Boolean,
    val enableFloatingBottomBar: Boolean,
    val enableFloatingBottomBarBlur: Boolean,
    val enableSwipeDismiss: Boolean,
    val enablePredictiveBack: Boolean,
    val pagerInterceptionMode: Int,
    val uiMode: UiMode,
)

