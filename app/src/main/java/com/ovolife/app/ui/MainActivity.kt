package com.ovolife.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults.flingBehavior
import androidx.compose.foundation.pager.PagerDefaults.pageNestedScrollConnection
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import com.ovolife.app.BuildConfig
import com.ovolife.app.ui.util.LatestVersionInfo
import com.ovolife.app.ui.util.UpdateDownloader
import com.ovolife.app.ui.util.checkNewVersion
import com.ovolife.app.ui.util.isNewerVersion
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.ovolife.app.ui.component.bottombar.BottomBar
import com.ovolife.app.ui.component.bottombar.MainPagerState
import com.ovolife.app.ui.component.bottombar.SideRail
import com.ovolife.app.ui.component.bottombar.rememberMainPagerState
import com.ovolife.app.ui.component.bottombar.useNavigationRail
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Navigator
import com.ovolife.app.ui.navigation3.Route
import com.ovolife.app.ui.navigation3.rememberNavigator
import com.ovolife.app.data.repository.SettingsRepositoryImpl
import com.ovolife.app.templateApp
import com.ovolife.app.ui.screen.about.AboutScreen
import com.ovolife.app.ui.screen.colorpalette.ColorPaletteScreen
import com.ovolife.app.ui.screen.settings.SettingPager
import com.sztu.life.campuscard.CampusCardPager
import com.sztu.life.timetable.ui.TimetablePager
import com.ovolife.app.ui.screen.home.HomePager
import com.ovolife.app.ui.screen.permission.PermissionScreen
import com.ovolife.app.ui.screen.settings.SettingPager
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.theme.LocalColorMode
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBar
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBarBlur
import com.ovolife.app.ui.util.rememberBlurBackdrop
import com.ovolife.app.ui.util.rememberContentReady
import com.ovolife.app.ui.viewmodel.MainActivityViewModel
import com.ovolife.app.ui.viewmodel.MainPagerConfig
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride

class MainActivity : ComponentActivity() {

    private val intentState = MutableStateFlow(0)
    private val pendingPage = MutableStateFlow(-1)

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    private var campusCardSession: com.sztu.life.campuscard.CampusCardSession? = null

    override fun onResume() {
        super.onResume()
        com.sztu.life.notification.ReminderScheduler.reschedule(this)
        runCatching { com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(this) }
        val updatePrefs = getSharedPreferences("ovolife_update", MODE_PRIVATE)
        if (updatePrefs.getBoolean("pending_install", false)) {
            updatePrefs.edit().putBoolean("pending_install", false).apply()
            com.ovolife.app.ui.util.UpdateDownloader.install(this)
        }
        val pendingUrl = updatePrefs.getString("pending_download_url", null)
        val pendingAt = updatePrefs.getLong("pending_download_time", 0L)
        if (!pendingUrl.isNullOrBlank() && System.currentTimeMillis() - pendingAt < 5 * 60_000L &&
            packageManager.canRequestPackageInstalls()
        ) {
            updatePrefs.edit().remove("pending_download_url").remove("pending_download_time").apply()
            com.ovolife.app.ui.util.UpdateDownloader.start(this, pendingUrl)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingPage.value = intent?.getIntExtra("page", -1) ?: -1

        setContent {
            val viewModel = viewModel<MainActivityViewModel>()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val selectedMainPage by viewModel.selectedMainPage.collectAsStateWithLifecycle()
            val appSettings = uiState.appSettings
            val uiMode = uiState.uiMode
            val darkMode = appSettings.colorMode.isDark || (appSettings.colorMode.isSystem && isSystemInDarkTheme())

            DisposableEffect(darkMode) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { darkMode },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { darkMode },
                )
                window.isNavigationBarContrastEnforced = false
                onDispose { }
            }

            val navigator = rememberNavigator(Route.Main)
            val systemDensity = LocalDensity.current
            val density = remember(systemDensity, uiState.pageScale) {
                Density(systemDensity.density * uiState.pageScale, systemDensity.fontScale)
            }

            CompositionLocalProvider(
                LocalNavigator provides navigator,
                LocalDensity provides density,
                LocalColorMode provides appSettings.colorMode.value,
                LocalEnableBlur provides uiState.enableBlur,
                LocalEnableFloatingBottomBar provides uiState.enableFloatingBottomBar,
                LocalEnableFloatingBottomBarBlur provides uiState.enableFloatingBottomBarBlur,
                LocalUiMode provides uiMode,
            ) {
                TemplateTheme(appSettings = appSettings, uiMode = uiMode) {
                    val swipeDismiss = if (uiState.enableSwipeDismiss) {
                        if (LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                            NavSwipeDirection.RightToLeft
                        } else {
                            NavSwipeDirection.LeftToRight
                        }
                    } else {
                        NavSwipeDirection.None
                    }
                    val mainScreenEntry = @Composable {
                        MainScreen(
                            initialPage = selectedMainPage,
                            pagerInterceptionMode = uiState.pagerInterceptionMode,
                            onPageChanged = viewModel::setSelectedMainPage,
                            pendingPage = pendingPage,
                        )
                    }

                    val navDisplay = @Composable {
                        NavDisplay(
                            backStack = navigator.backStack,
                            effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
                            onBack = {
                                navigator.pop()
                            },
                        ) {
                            entry<Route.Main>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                            entry<Route.About>(swipeDismiss = swipeDismiss) { AboutScreen() }
                            entry<Route.ColorPalette>(swipeDismiss = swipeDismiss) { ColorPaletteScreen() }
                            entry<Route.Permissions>(swipeDismiss = swipeDismiss) { PermissionScreen() }
                            entry<Route.Home>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                            entry<Route.Settings>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                        }
                    }

                    when (uiMode) {
                        UiMode.Material -> androidx.compose.material3.Scaffold { navDisplay() }
                        UiMode.Miuix -> Scaffold { navDisplay() }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val page = intent.getIntExtra("page", -1)
        if (page in 0..2) pendingPage.value = page
        // Increment intentState to trigger LaunchedEffect re-execution
        intentState.value += 1
    }
}

val LocalMainPagerState = staticCompositionLocalOf<MainPagerState> { error("LocalMainPagerState not provided") }

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(
    initialPage: Int = 0,
    pagerInterceptionMode: Int = PagerInterceptionMode.CrossAxisInterceptor.ordinal,
    onPageChanged: (Int) -> Unit = {},
    pendingPage: MutableStateFlow<Int> = MutableStateFlow(-1),
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var updateInfo by remember { mutableStateOf<LatestVersionInfo?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (BuildConfig.DEBUG) {
            UpdateDownloader.start(context, "https://github.com/TigGrak/OvOLife/releases/download/v0.11.1-pre/OvOLife_v0.11.1_12-release.apk")
        }
    }
    LaunchedEffect(Unit) {
        if (templateApp.services.updateCheckDone) return@LaunchedEffect
        templateApp.services.updateCheckDone = true
        val channel = SettingsRepositoryImpl().updateChannel
        if (channel != 0) {
            val info = withContext(Dispatchers.IO) {
                runCatching { checkNewVersion(channel) }.getOrNull()
            }
            if (info != null && isNewerVersion(info.versionName, BuildConfig.VERSION_NAME)) {
                updateInfo = info
            }
        }
    }
    val navController = LocalNavigator.current
    val featureContext = androidx.compose.ui.platform.LocalContext.current
    val featureServices = templateApp.services
    val pendingUpdate by featureServices.pendingUpdate.collectAsState()
    val pendingTimetableChanges by featureServices.pendingTimetableChanges.collectAsState()
    LaunchedEffect(pendingUpdate) {
        pendingUpdate?.let {
            updateInfo = it
            featureServices.pendingUpdate.value = null
        }
    }
    val updateTrigger by featureServices.updateCheckTrigger.collectAsState()
    LaunchedEffect(updateTrigger) {
        if (updateTrigger == 0) return@LaunchedEffect
        val silent = updateTrigger < 0
        featureServices.updateCheckTrigger.value = 0
        val channel = SettingsRepositoryImpl().updateChannel
        if (channel == 0) {
            if (!silent) {
                android.widget.Toast.makeText(context, "已关闭更新检查", android.widget.Toast.LENGTH_SHORT).show()
            }
            return@LaunchedEffect
        }
        val info = withContext(Dispatchers.IO) {
            runCatching { checkNewVersion(channel) }.getOrNull()
        }
        if (info != null && isNewerVersion(info.versionName, BuildConfig.VERSION_NAME)) {
            updateInfo = info
        } else if (!silent) {
            android.widget.Toast.makeText(context, "已是最新版本", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val featureActivity = featureContext as? androidx.activity.ComponentActivity
    val campusSession = remember(featureActivity, featureServices) {
        featureActivity?.let { com.sztu.life.campuscard.CampusCardSession(it, featureServices.campusCard) }
    }
    androidx.compose.runtime.DisposableEffect(campusSession) {
        onDispose { campusSession?.cancel() }
    }
    val campusLoginTrigger by featureServices.campusLoginTrigger.collectAsState()
    val timetableLoginTrigger by featureServices.timetableLoginTrigger.collectAsState()
    var handledCampusTrigger by rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(campusLoginTrigger) {
        if (campusLoginTrigger > handledCampusTrigger) {
            handledCampusTrigger = campusLoginTrigger
            campusSession?.startLogin()
        }
    }
    androidx.compose.runtime.LaunchedEffect(campusSession) {
        if (featureServices.campusStartupRefreshDone || campusSession == null) return@LaunchedEffect
        featureServices.campusStartupRefreshDone = true
        kotlinx.coroutines.delay(600)
        if (featureServices.accounts.username(com.sztu.life.account.AccountKind.CAMPUS_CARD) != null) {
            val state = featureServices.campusCard.state.value
            if (state !is com.sztu.life.campuscard.CampusCardState.Ready &&
                state !is com.sztu.life.campuscard.CampusCardState.Loading
            ) {
                campusSession.startLogin()
            }
        }
    }
    val enableBlur = LocalEnableBlur.current
    val enableFloatingBottomBar = LocalEnableFloatingBottomBar.current
    val enableFloatingBottomBarBlur = LocalEnableFloatingBottomBarBlur.current
    val useNavigationRail = useNavigationRail(enableFloatingBottomBar)
    pendingTimetableChanges?.let { changes ->
        val summaryText = buildString {
            if (changes.added.isNotEmpty()) appendLine("新增课程：${changes.added.joinToString("、")}")
            if (changes.removed.isNotEmpty()) appendLine("移除课程：${changes.removed.joinToString("、")}")
            if (changes.roomChanged.isNotEmpty()) appendLine("教室变更：${changes.roomChanged.joinToString("、")}")
            if (changes.timeChanged.isNotEmpty()) appendLine("时间变更：${changes.timeChanged.joinToString("、")}")
            if (changes.examAdded.isNotEmpty()) appendLine("新增考试：${changes.examAdded.joinToString("、")}")
            if (changes.examRemoved.isNotEmpty()) appendLine("移除考试：${changes.examRemoved.joinToString("、")}")
        }.trim()
        AppDialog(
            show = true,
            title = "课表已更新",
            summary = null,
            onDismissRequest = { featureServices.pendingTimetableChanges.value = null },
        ) {
            val pageColors = com.sztu.life.ui.rememberPageColors()
            androidx.compose.foundation.layout.Box(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    .heightIn(
                        max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.45f)
                            .dp.coerceAtMost(320.dp),
                    )
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                if (com.ovolife.app.ui.LocalUiMode.current == com.ovolife.app.ui.UiMode.Miuix) {
                    Text(
                        text = summaryText,
                        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2,
                        color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackground,
                    )
                } else {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AppDialogActions(
                confirmText = "知道了",
                onConfirm = { featureServices.pendingTimetableChanges.value = null },
                dismissText = "关闭",
                onDismiss = { featureServices.pendingTimetableChanges.value = null },
            )
        }
    }
    updateInfo?.let { info ->
        AppDialog(
            show = true,
            title = "发现新版本",
            summary = null,
            onDismissRequest = { updateInfo = null },
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    .heightIn(
                        max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.30f)
                            .dp.coerceAtMost(240.dp),
                    )
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                com.ovolife.app.ui.util.MarkdownText(
                    markdown = info.changelog.ifBlank { "有新的版本可用" },
                )
            }
            AppDialogActions(
                confirmText = "更新",
                onConfirm = {
                    updateInfo = null
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.POST_NOTIFICATIONS,
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                    UpdateDownloader.start(context, info.downloadUrl)
                },
                dismissText = "稍后",
                onDismiss = { updateInfo = null },
            )
        }
    }
    val pending by pendingPage.collectAsState()
    val startPage = if (pending in 0 until MainPagerConfig.PAGE_COUNT) pending else initialPage
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { MainPagerConfig.PAGE_COUNT })
    val mainPagerState = rememberMainPagerState(pagerState, animatePageChanges = !useNavigationRail)
    val lifecycleOwner = LocalLifecycleOwner.current
    val pagerScope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner, pagerState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pagerScope.launch {
                    val offset = pagerState.currentPageOffsetFraction
                    val target = (pagerState.currentPage + offset).roundToInt()
                        .coerceIn(0, (pagerState.pageCount - 1).coerceAtLeast(0))
                    if (offset != 0f || pagerState.isScrollInProgress) {
                        pagerState.scrollToPage(target)
                    }
                    mainPagerState.syncPage()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val pagerMode = PagerInterceptionMode.entries.getOrElse(pagerInterceptionMode) { PagerInterceptionMode.Native }
    val interceptPagerGestures = pagerMode == PagerInterceptionMode.CrossAxisInterceptor
    val uiMode = LocalUiMode.current
    val surfaceColor = when (uiMode) {
        UiMode.Material -> MaterialTheme.colorScheme.surface // Blur is not used in Material, this is just a placeholder
        UiMode.Miuix -> MiuixTheme.colorScheme.surface
    }
    val blurBackdrop = rememberBlurBackdrop(enableBlur)

    val backdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    val settledPage = mainPagerState.pagerState.settledPage
    LaunchedEffect(settledPage) {
        onPageChanged(settledPage)
    }
    LaunchedEffect(pending) {
        if (pending in 0 until MainPagerConfig.PAGE_COUNT) {
            pagerState.scrollToPage(pending)
            pendingPage.value = -1
        }
    }
    LaunchedEffect(initialPage) {
        if (pagerState.currentPage != initialPage) {
            pagerState.animateScrollToPage(initialPage)
        }
    }

    val currentPage = mainPagerState.pagerState.currentPage
    LaunchedEffect(currentPage) {
        mainPagerState.syncPage()
    }

    MainScreenBackHandler(mainPagerState, navController)

    CompositionLocalProvider(
        LocalMainPagerState provides mainPagerState
    ) {
        val contentReady = rememberContentReady()
        val pagerContent = @Composable { bottomInnerPadding: Dp ->
            Box(modifier = if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier) {
                HorizontalPager(
                    modifier = Modifier
                        .then(if (enableFloatingBottomBar && enableFloatingBottomBarBlur) Modifier.layerBackdrop(backdrop) else Modifier),
                    state = mainPagerState.pagerState,
                    beyondViewportPageCount = if (contentReady) 1 else 0,
                    overscrollEffect = null,
                    userScrollEnabled = mainPagerState.pagerState.currentPage != 0,
                    pageNestedScrollConnection = if (mainPagerState.pagerState.currentPage == 0) {
                        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {}
                    } else {
                        pageNestedScrollConnection(
                            state = mainPagerState.pagerState,
                            orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                        )
                    },
                    flingBehavior = flingBehavior(
                        state = mainPagerState.pagerState,
                        snapAnimationSpec = PagerNavigationSpringSpec,
                    ),
                ) { page ->
                    val isCurrentPage = page == settledPage
                    if (isCurrentPage || contentReady) {
                        when (page) {
                            0 -> TimetablePager(templateApp.services, timetableLoginTrigger, bottomInnerPadding)
                            1 -> campusSession?.let { CampusCardPager(it, featureServices.campusCard, campusLoginTrigger, bottomInnerPadding) }
                            2 -> SettingPager(navController, bottomInnerPadding)
                        }
                    }
                }
            }
        }

        if (useNavigationRail) {
            val startInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Start)
            val navBarBottomPadding = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

            when (uiMode) {
                UiMode.Material -> androidx.compose.material3.Scaffold {
                    Row {
                        SideRail()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .consumeWindowInsets(startInsets)
                        ) {
                            pagerContent(navBarBottomPadding)
                        }
                    }
                }

                UiMode.Miuix -> Scaffold { _ ->
                    Row {
                        SideRail()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .consumeWindowInsets(startInsets)
                        ) {
                            pagerContent(navBarBottomPadding)
                        }
                    }
                }
            }
        } else {
            val bottomBar = @Composable {
                Box(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BottomBar(
                        blurBackdrop = blurBackdrop,
                        backdrop = backdrop,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            when (uiMode) {
                UiMode.Material -> androidx.compose.material3.Scaffold(bottomBar = bottomBar) { innerPadding ->
                    pagerContent(innerPadding.calculateBottomPadding())
                }

                UiMode.Miuix -> Scaffold(bottomBar = bottomBar) { innerPadding ->
                    pagerContent(innerPadding.calculateBottomPadding())
                }
            }
        }
    }
}

@Composable
private fun MainScreenBackHandler(
    mainState: MainPagerState,
    navController: Navigator,
) {
    val isPagerBackHandlerEnabled by remember {
        derivedStateOf {
            navController.current() is Route.Main && navController.backStackSize() == 1 && mainState.selectedPage != 0
        }
    }

    val navEventState = rememberNavigationEventState(NavigationEventInfo.None)

    NavigationBackHandler(
        state = navEventState,
        isBackEnabled = isPagerBackHandlerEnabled,
        onBackCompleted = {
            mainState.animateToPage(0)
        }
    )
}




















































































