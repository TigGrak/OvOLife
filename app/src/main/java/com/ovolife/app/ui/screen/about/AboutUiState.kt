package com.ovolife.app.ui.screen.about

import androidx.compose.runtime.Immutable

@Immutable
data class AboutUiState(
    val title: String,
    val appName: String,
    val versionName: String,
    val starLabel: String,
    val starCount: Int?,
    val links: List<AboutEntry>,
)

@Immutable
data class AboutScreenActions(
    val onBack: () -> Unit,
    val onStar: () -> Unit,
)

data class AboutEntry(val fullText: String, val open: () -> Unit)

