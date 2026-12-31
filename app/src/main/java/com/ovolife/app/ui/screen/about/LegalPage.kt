package com.ovolife.app.ui.screen.about

import android.content.res.AssetManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.sztu.life.ConsentStep
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.ui.*
import com.sztu.life.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Section(val heading: String, val paragraphs: List<String>)

private val documents = ConcurrentHashMap<String, List<Section>>()

private fun loadDocument(assets: AssetManager, path: String) = documents.computeIfAbsent(path) {
    val raw = assets.open(path).bufferedReader().use { it.readText().replace("\r\n", "\n") }
    if (path == "LICENSE") raw.trim().split("\n\n").chunked(6).mapIndexed { i, paragraphs ->
        Section(if (i == 0) "GNU GPL v3.0" else "", paragraphs)
    } else raw.split("\n## ").drop(1).map {
        Section(it.substringBefore('\n').trim(), it.substringAfter('\n').trim().split("\n\n"))
    }
}

@Composable
internal fun PrepareLegalDocuments() {
    val assets = LocalContext.current.assets
    LaunchedEffect(assets) {
        withContext(Dispatchers.IO) {
            loadDocument(assets, "TERMS.md")
            loadDocument(assets, "OPEN_SOURCE.md")
        }
    }
}

@Composable
internal fun ConsentHost(onTimetableConsent: () -> Unit) {
    val services = templateApp.services
    val gate = services.consent
    val state by gate.state.collectAsState()
    val nav = LocalNavigator.current
    val route = nav.current()
    val eligible = route == Route.Main || state.pending == SessionKind.TIMETABLE &&
        (route == Route.TrainingPlan || route == Route.StudyProgress)
    // Keep the outgoing card's text until its exit completes, including when opening a document.
    var panel by remember { mutableStateOf(state.step) }
    LaunchedEffect(state, eligible, panel) {
        if (!eligible || panel != null) return@LaunchedEffect
        panel = state.step
        when (gate.consume()) {
            SessionKind.TIMETABLE -> onTimetableConsent()
            SessionKind.CAMPUS_CARD -> services.campusLoginTrigger.value++
            null -> Unit
        }
    }
    val step = panel ?: return
    PrepareLegalDocuments()
    val visible = eligible && step == state.step
    fun canAct() = visible && nav.current() == route && gate.state.value.step == step
    fun openDocument(route: Route) {
        if (canAct()) nav.push(route)
    }
    val campus = step == ConsentStep.CARD
    fun answer(agree: Boolean) {
        if (canAct()) services.answerConsent(agree)
    }
    AppDialog(
        show = visible,
        title = stringResource(if (campus) R.string.legal_card_title else R.string.legal_welcome),
        onDismissRequest = { answer(false) },
        onDismissFinished = { panel = null },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .48f).dp)
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PageText(stringResource(if (campus) R.string.legal_card_summary else R.string.legal_summary),
                fontSize = 15.sp, lineHeight = 22.sp)
            ScheduleDialogRows {
                EditorRow(stringResource(R.string.legal_terms), "") { openDocument(Route.Terms) }
                EditorRow(stringResource(R.string.legal_source), "") { openDocument(Route.OpenSource) }
            }
            PageText(stringResource(if (campus) R.string.legal_card_choice else R.string.legal_choice),
                fontSize = 13.sp, lineHeight = 19.sp, color = rememberPageColors().onSurfaceVariant)
        }
        AppDialogActions(
            confirmText = stringResource(R.string.legal_accept), onConfirm = { answer(true) },
            dismissText = stringResource(R.string.legal_decline), onDismiss = { answer(false) },
        )
    }
}

@Composable
internal fun LegalPage(terms: Boolean, license: Boolean = false) {
    val nav = LocalNavigator.current
    val services = templateApp.services
    val access by services.consent.state.collectAsState()
    val assets = LocalContext.current.assets
    var confirm by rememberSaveable { mutableStateOf(false) }
    val route = if (terms) Route.Terms else if (license) Route.License else Route.OpenSource
    val path = if (terms) "TERMS.md" else if (license) "LICENSE" else "OPEN_SOURCE.md"
    val sections by produceState(documents[path].orEmpty(), path) {
        value = withContext(Dispatchers.IO) { loadDocument(assets, path) }
    }
    DisposableEffect(nav, route, confirm) {
        if (confirm) nav.blockDismissal(route, true)
        onDispose { if (confirm) nav.blockDismissal(route, false) }
    }
    val title = when {
        license -> "GNU GPL v3.0"
        terms -> stringResource(R.string.legal_terms)
        else -> stringResource(R.string.legal_source)
    }
    DetailPageScaffold(title, { if (nav.current() == route && !confirm) nav.pop() }, {}) { modifier, inner, _ ->
        val horizontal = if (LocalUiMode.current == UiMode.Material) 16.dp else 0.dp
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(
                start = horizontal, end = horizontal,
                top = inner.calculateTopPadding() + 8.dp,
                bottom = inner.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!terms && !license) item {
                EditorGroup(stringResource(R.string.legal_license)) {
                    EditorRow("GNU GPL v3.0", stringResource(R.string.legal_license_read)) {
                        if (nav.current() == route) nav.push(Route.License)
                    }
                }
            }
            items(sections) { section ->
                EditorGroup(section.heading) {
                    SelectionContainer {
                        Column(Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (paragraph in section.paragraphs) {
                                PageText(paragraph.replace("**", ""), fontSize = 15.sp, lineHeight = 24.sp,
                                    fontWeight = if (paragraph.startsWith("**")) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
            if (terms && sections.isNotEmpty()) item(key = "consent") {
                EditorGroup(stringResource(R.string.legal_manage)) {
                    if (access.accepted) {
                        EditorRow(stringResource(R.string.legal_withdraw), stringResource(R.string.legal_withdraw_detail)) {
                            confirm = true
                        }
                    } else EditorRow(stringResource(R.string.legal_inactive), "")
                }
            }
        }
    }
    AppDialog(show = confirm, title = stringResource(R.string.legal_withdraw),
        summary = stringResource(R.string.legal_withdraw_detail), onDismissRequest = { confirm = false }) {
        AppDialogActions(confirmText = stringResource(R.string.legal_withdraw),
            onConfirm = { confirm = false; services.withdrawConsent() }, onDismiss = { confirm = false })
    }
}
