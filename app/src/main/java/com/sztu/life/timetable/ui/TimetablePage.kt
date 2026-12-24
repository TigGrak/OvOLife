package com.sztu.life.timetable.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.canManagePersonalSchedule
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.util.BlurredBar
import com.sztu.life.SztuServices
import com.sztu.life.account.TimetableCredential
import com.sztu.life.login.LoginEntry
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.importer.WebImportActivity
import com.sztu.life.ui.KitTopBarIconButton
import com.sztu.life.timetable.remote.TimetableRefreshResult
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.rememberPageColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRenderEffectSupported

@Composable
fun TimetablePager(
    services: SztuServices,
    loginTrigger: Int,
    contentBottomPadding: Dp,
    active: Boolean,
) {
    TimetableHost(services, loginTrigger, contentBottomPadding, active)
}

@Composable
private fun TimetableHost(
    services: SztuServices,
    loginTrigger: Int,
    contentBottomPadding: Dp,
    active: Boolean,
) {
    val context = LocalContext.current
    val timetable by services.timetableStore.timetable.collectAsState()
    val local by services.personalScheduleStore.state.collectAsState()
    val navigator = LocalNavigator.current
    val savedDate by navigator.observeResult<String>(SCHEDULE_EDITOR_RESULT).collectAsState(initial = "")
    val preferences by services.featurePreferences.values.collectAsState()
    val colors = rememberPageColors()
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var fallbackDialogVisible by remember { mutableStateOf(false) }
    var loginBusy by remember { mutableStateOf(false) }
    var rememberCandidate by remember { mutableStateOf<Triple<TimetableCredential, Long, String>?>(null) }

    val startLogin = LoginEntry(
        kind = SessionKind.TIMETABLE,
        onBusyChange = { loginBusy = it },
        onRememberCandidate = { value, revision ->
            rememberCandidate = Triple(value, revision, services.sessions.timetableScope())
        },
    ) {
        refreshing = true
        refreshTick++
    }
    val manualLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }
    fun startManualFallback() {
        fallbackDialogVisible = false
        manualLauncher.launch(Intent(context, WebImportActivity::class.java))
    }
    fun startRefresh() {
        if (loginBusy) return
        if (!services.consent.state.value.accepted || !services.sessions.has(SessionKind.TIMETABLE)) {
            startLogin()
        } else if (!refreshing) {
            refreshTick++
        }
    }

    val addedTemplate = stringResource(R.string.timetable_refresh_added)
    val removedTemplate = stringResource(R.string.timetable_refresh_removed)
    val addedRemovedTemplate = stringResource(R.string.timetable_refresh_added_removed)

    LaunchedEffect(refreshTick) {
        if (refreshTick == 0) return@LaunchedEffect
        refreshing = true
        val candidate = rememberCandidate
        rememberCandidate = null
        when (val result = services.timetableImporter.refresh()) {
            is TimetableRefreshResult.Success -> {
                services.setTimetableLoginRequired(false)
                // A cookie name or a redirect alone does not prove the password worked. Only
                // persist after the authenticated timetable can actually be read.
                candidate?.takeIf { it.third == result.timetable.accountScope }?.let { (value, revision) ->
                    services.saveTimetableCredential(value, revision) {
                        Toast.makeText(context, R.string.login_remember_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                val before = result.previous.courses.map { it.name }.toSet()
                val after = result.timetable.courses.map { it.name }.toSet()
                val added = after - before
                val removed = before - after
                val message = when {
                    added.isEmpty() && removed.isEmpty() -> null
                    added.isNotEmpty() && removed.isEmpty() ->
                        addedTemplate.format(added.size)
                    added.isEmpty() && removed.isNotEmpty() ->
                        removedTemplate.format(removed.size)
                    else -> addedRemovedTemplate.format(added.size, removed.size)
                }
                message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            }
            TimetableRefreshResult.Superseded -> Unit
            TimetableRefreshResult.SessionExpired -> {
                services.setTimetableLoginRequired(true)
                startLogin()
            }
            TimetableRefreshResult.Failure -> {
                fallbackDialogVisible = true
            }
        }
        refreshing = false
    }

    val refreshRequested by services.timetableRefreshTrigger.collectAsState()
    LaunchedEffect(refreshRequested, active) {
        if (active && refreshRequested && services.timetableRefreshTrigger.compareAndSet(true, false)) {
            startRefresh()
        }
    }

    LaunchedEffect(loginTrigger) {
        if (loginTrigger != 0 && services.timetableLoginTrigger.compareAndSet(loginTrigger, 0)) {
            startLogin()
        }
    }

    val customEnabled = timetable.canManagePersonalSchedule()
    if (timetable.isEmpty) {
        EmptyTimetablePage(
            refreshing = refreshing || loginBusy,
            colors = colors,
            onImport = { startLogin() },
            contentBottomPadding = contentBottomPadding,
        )
    } else {
        TimetableContent(
            timetable = timetable,
            preferences = preferences,
            colors = colors,
            onImport = { startLogin() },
            refreshing = refreshing || loginBusy,
            contentBottomPadding = contentBottomPadding,
            local = if (customEnabled) local else PersonalSchedule(),
            onAdd = if (customEnabled) { date ->
                if (services.timetableStore.timetable.value.canManagePersonalSchedule()) {
                    navigator.push(Route.ScheduleEditor(date.toString()))
                }
            } else null,
            onEdit = if (customEnabled) { item, week ->
                if (services.timetableStore.timetable.value.canManagePersonalSchedule()) {
                    val occurrence = item.occurrence?.let {
                        kotlinx.serialization.json.Json.encodeToString(com.sztu.life.timetable.domain.OccurrenceRef.serializer(), it)
                    }.orEmpty()
                    navigator.push(Route.ScheduleEditor(item.date.toString(), item.eventId.orEmpty(), item.course?.id.orEmpty(), week, occurrence))
                }
            } else null,
            savedDate = savedDate,
            onSavedDateConsumed = { navigator.clearResult(SCHEDULE_EDITOR_RESULT) },
        )
    }

    AppDialog(
        show = fallbackDialogVisible,
        title = stringResource(R.string.timetable_refresh_failed),
        summary = stringResource(R.string.timetable_refresh_failed_summary),
        onDismissRequest = { fallbackDialogVisible = false },
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.timetable_manual_import_action),
            onConfirm = { startManualFallback() },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = { fallbackDialogVisible = false },
        )
    }
}

@Composable
internal fun EmptyTimetablePage(
    refreshing: Boolean,
    colors: com.sztu.life.ui.PageColors,
    onImport: () -> Unit,
    contentBottomPadding: Dp,
) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> {
            val scrollBehavior = MiuixScrollBehavior()
            val enableBlur = com.ovolife.app.ui.theme.LocalEnableBlur.current
            val backdrop = rememberTimetableBackdrop(enableBlur, colors.pageBackground)
            val barColor = if (backdrop != null) Color.Transparent else colors.pageBackground
            MiuixScaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = colors.pageBackground,
                contentWindowInsets = WindowInsets.systemBars
                    .add(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal),
                topBar = {
                    BlurredBar(backdrop) {
                        TopAppBar(
                            title = stringResource(R.string.tab_timetable),
                            largeTitle = stringResource(R.string.tab_timetable),
                            color = barColor,
                            scrollBehavior = scrollBehavior,
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                        .background(colors.pageBackground),
                ) {
                    com.sztu.life.timetable.ui.TimetableEmptyState(
                        colors = colors,
                        onImport = onImport,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(bottom = contentBottomPadding),
                    )
                    RefreshProgress(refreshing, Modifier.padding(top = innerPadding.calculateTopPadding()))
                }
            }
        }

        UiMode.Material -> {
            val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
            androidx.compose.material3.Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = colors.pageBackground,
                contentWindowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = { Text(stringResource(R.string.tab_timetable)) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = colors.pageBackground,
                            scrolledContainerColor = colors.pageBackground,
                        ),
                        windowInsets = WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
            ) { innerPadding ->
                Box(Modifier.fillMaxSize().padding(innerPadding)) {
                    TimetableEmptyState(
                        colors = colors,
                        onImport = onImport,
                        modifier = Modifier.fillMaxSize().padding(bottom = contentBottomPadding),
                    )
                    RefreshProgress(refreshing)
                }
            }
        }
    }
}

@Composable
internal fun rememberTimetableBackdrop(enabled: Boolean, pageBackground: Color): LayerBackdrop? {
    if (!enabled || !isRenderEffectSupported()) return null
    // The opaque background is drawn inside the capture. Invalidate that capture on palette
    // changes without giving the timetable itself a new key (which would reset its pager/scroll).
    return key(pageBackground) { rememberLayerBackdrop() }
}
