package com.sztu.life.timetable.ui

import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.util.BlurredBar
import com.ovolife.app.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.sztu.life.SztuServices
import com.sztu.life.account.AccountKind
import com.sztu.life.timetable.importer.AutoImportRunner
import com.sztu.life.timetable.importer.TimetableLoginDialog
import com.sztu.life.timetable.importer.WebImportActivity
import com.sztu.life.ui.rememberPageColors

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
    val context = androidx.compose.ui.platform.LocalContext.current
    val timetable by services.timetableStore.timetable.collectAsState()
    androidx.compose.runtime.LaunchedEffect(timetable.revision) {
        if (timetable.revision > 0) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.sztu.life.timetable.sync.SemesterApi.syncBaseline(context, services) }
            }
        }
    }
    val preferences by services.featurePreferences.values.collectAsState()
    val colors = rememberPageColors()
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var handledTrigger by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(loginTrigger) {
        if (loginTrigger > handledTrigger) {
            handledTrigger = loginTrigger
            services.timetableLoginTrigger.value = 0
            showImport = true
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    var runner by remember { mutableStateOf<AutoImportRunner?>(null) }

    fun refreshNow() {
        val credential = services.accounts.load(AccountKind.TIMETABLE)
        if (credential == null || activity == null) {
            showImport = true
            return
        }
        refreshing = true
        val before = services.timetableStore.timetable.value.courses.map { it.name }.toSet()
        val autoRunner = AutoImportRunner(
            activity = activity,
            services = services,
            username = credential.username,
            password = credential.password,
            onSuccess = {
                refreshing = false
                val after = services.timetableStore.timetable.value.courses.map { it.name }.toSet()
                val added = after - before
                val removed = before - after
                val message = when {
                    added.isEmpty() && removed.isEmpty() -> "已是最新，没有课程变动"
                    added.isNotEmpty() && removed.isEmpty() -> "已更新，新增 ${added.size} 门课程"
                    added.isEmpty() && removed.isNotEmpty() -> "已更新，移除 ${removed.size} 门课程"
                    else -> "已更新，新增 ${added.size} 门、移除 ${removed.size} 门课程"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            },
            onFailure = { message ->
                refreshing = false
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                showImport = true
            },
        )
        runner = autoRunner
        autoRunner.start()
    }

    if (timetable.isEmpty) {
        EmptyTimetablePage(
            colors = colors,
            onImport = { showImport = true },
            contentBottomPadding = contentBottomPadding,
        )
    } else {
        Box(modifier = Modifier.fillMaxSize().background(colors.pageBackground)) {
            TimetableContent(
                timetable = timetable,
                preferences = preferences,
                colors = colors,
                onImport = { showImport = true },
                onRefresh = { refreshNow() },
                refreshing = refreshing,
                contentBottomPadding = contentBottomPadding,
            )
        }
    }

    ImportDialogHost(
        show = showImport,
        services = services,
        onDismiss = { showImport = false },
    )

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            runner?.cancel()
            runner = null
        }
    }
}

@Composable
private fun ImportDialogHost(
    show: Boolean,
    services: SztuServices,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val manualLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { }
    TimetableLoginDialog(
        show = show,
        services = services,
        onDismiss = onDismiss,
        onManualLogin = {
            onDismiss()
            manualLauncher.launch(android.content.Intent(context, WebImportActivity::class.java))
        },
    )
}



@androidx.compose.runtime.Composable
private fun EmptyTimetablePage(
    colors: com.sztu.life.ui.PageColors,
    onImport: () -> Unit,
    contentBottomPadding: Dp,
) {
    when (LocalUiMode.current) {
        UiMode.Miuix -> {
            val scrollBehavior = MiuixScrollBehavior()
            val enableBlur = com.ovolife.app.ui.theme.LocalEnableBlur.current
            val backdrop = rememberBlurBackdrop(enableBlur)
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
                            title = "课表",
                            largeTitle = "课表",
                            color = barColor,
                            scrollBehavior = scrollBehavior,
                        )
                    }
                },
            ) { innerPadding ->
                Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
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
                        title = { Text("课表") },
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







