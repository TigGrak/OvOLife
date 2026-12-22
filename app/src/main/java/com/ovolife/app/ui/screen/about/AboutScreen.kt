package com.ovolife.app.ui.screen.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.ovolife.app.BuildConfig
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route

@Composable
fun AboutScreen() {
    val navigator = LocalNavigator.current
    PrepareLegalDocuments()
    val uriHandler = LocalUriHandler.current
    val htmlString = stringResource(
        id = R.string.about_source_link,
        "<b><a href=\"https://github.com/TigGrak/OvOLife\">Github</a></b>"
    )
    val state = AboutUiState(
        title = stringResource(R.string.about),
        appName = stringResource(R.string.app_name),
        versionName = BuildConfig.VERSION_NAME,
        links = listOf(
            AboutEntry(stringResource(R.string.about_user_guide)) { uriHandler.openUri("https://ovolife.pages.dev/guide") },
            AboutEntry(stringResource(R.string.legal_terms), { if (navigator.current() == Route.About) navigator.push(Route.Terms) }),
            AboutEntry(stringResource(R.string.legal_source), { if (navigator.current() == Route.About) navigator.push(Route.OpenSource) }),
        ) + extractLinks(htmlString).map { link -> AboutEntry(link.fullText) { uriHandler.openUri(link.url) } },
    )
    val actions = AboutScreenActions(
        onBack = { if (navigator.current() == Route.About) navigator.pop() },
    )

    when (LocalUiMode.current) {
        UiMode.Miuix -> AboutScreenMiuix(state, actions)
        UiMode.Material -> AboutScreenMaterial(state, actions)
    }
}



