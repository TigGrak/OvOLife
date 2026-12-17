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
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.util.BlurredBar
import com.sztu.life.SztuServices
import com.sztu.life.login.LoginCard
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.importer.WebImportActivity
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
) {
    TimetableHost(services, loginTrigger, contentBottomPadding)
}

@Composable
private fun TimetableHost(
    services: SztuServices,
    loginTrigger: Int,
    contentBottomPadding: Dp,
) {
    val context = LocalContext.current
    val timetable by services.timetableStore.timetable.collectAsState()
    val preferences by services.featurePreferences.values.collectAsState()
    val colors = rememberPageColors()
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var fallbackDialogVisible by remember { mutableStateOf(false) }
    var loginBusy by remember { mutableStateOf(false) }

    var showLogin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (showLogin) {
        LoginCard(
            kind = com.sztu.life.session.SessionKind.TIMETABLE,
            onBusyChange = { loginBusy = it },
        ) { success ->
            showLogin = false
            loginBusy = false
            if (success) {
                refreshing = true
                refreshTick++
            }
        }
    }
    val manualLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }
    fun startLogin() {
        showLogin = true
    }
    fun startManualFallback() {
        fallbackDialogVisible = false
        manualLauncher.launch(Intent(context, WebImportActivity::class.java))
    }
    fun startRefresh() {
        if (showLogin || loginBusy) return
        if (!services.sessions.has(SessionKind.TIMETABLE)) {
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
        val before = services.timetableStore.timetable.value.courses.map { it.name }.toSet()
        when (val result = services.timetableImporter.refresh()) {
            is TimetableRefreshResult.Success -> {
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
            TimetableRefreshResult.SessionExpired -> startLogin()
            TimetableRefreshResult.Failure -> {
                fallbackDialogVisible = true
            }
        }
        refreshing = false
    }

    LaunchedEffect(loginTrigger) {
        if (loginTrigger != 0 && services.timetableLoginTrigger.compareAndSet(loginTrigger, 0)) {
            startLogin()
        }
    }

    if (timetable.isEmpty) {
        EmptyTimetablePage(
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
            onRefresh = { startRefresh() },
            refreshing = refreshing || loginBusy,
            contentBottomPadding = contentBottomPadding,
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
private fun EmptyTimetablePage(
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
                TimetableEmptyState(
                    colors = colors,
                    onImport = onImport,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(bottom = contentBottomPadding),
                )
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
