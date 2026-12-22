package com.ovolife.app.ui.screen.about

import androidx.compose.runtime.Immutable

@Immutable
data class AboutUiState(
    val title: String,
    val appName: String,
    val versionName: String,
    val links: List<AboutEntry>,
)

@Immutable
data class AboutScreenActions(
    val onBack: () -> Unit,
)

data class AboutEntry(val fullText: String, val open: () -> Unit)

