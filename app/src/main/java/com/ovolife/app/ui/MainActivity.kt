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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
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
import com.ovolife.app.R
import com.ovolife.app.ui.util.LatestVersionInfo
import com.ovolife.app.ui.util.UpdateDownloader
import com.ovolife.app.ui.util.checkNewVersionResult
import com.ovolife.app.ui.util.isNewerVersion
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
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
import com.ovolife.app.ui.navigation3.MainPagerGestureMode
import com.ovolife.app.ui.navigation3.MainTabPager
import com.ovolife.app.ui.navigation3.TIMETABLE_TAB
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
import com.sztu.life.timetable.ui.ScheduleEditorPage
import com.sztu.life.timetable.ui.LocalScheduleReviewHost
import com.sztu.life.timetable.ui.ScheduleReviewHost
import com.sztu.life.timetable.ui.ScheduleReviewOverlay
import com.sztu.life.timetable.ui.ScheduleOccurrencesPage
import com.ovolife.app.ui.component.dialog.DialogTransitions
import com.ovolife.app.ui.component.dialog.LocalDialogTransitions
import com.ovolife.app.ui.component.dialog.InterruptiblePopupHost
import com.ovolife.app.ui.component.dialog.interruptCardExits
import com.ovolife.app.ui.theme.TemplateTheme
import com.ovolife.app.ui.theme.LocalColorMode
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBar
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBarBlur
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.ovolife.app.ui.util.rememberGlassBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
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

/** Shared by cold starts and SINGLE_TOP warm entries; refresh before revealing the old page. */
internal fun widgetPageOnEntry(intent: Intent?, campusCard: com.sztu.life.campuscard.CampusCardController): Int {
    val page = intent?.getIntExtra("page", -1) ?: -1
    if (page == 1) campusCard.onCardVisible()
    return page
}

private const val UPDATE_DIALOG_EXIT_MILLIS = 320L

class MainActivity : ComponentActivity() {

    private val pendingPage = MutableStateFlow(-1)

    override fun onStop() {
        super.onStop()
        com.ovolife.app.templateApp.services.campusCard.onAppStopped()
    }

    override fun onResume() {
        super.onResume()
        com.ovolife.app.templateApp.services.campusCard.onAppResumed()
        val preferences = com.ovolife.app.templateApp.services.featurePreferences
        if (preferences.values.value.notificationsEnabled &&
            getSystemService(android.app.NotificationManager::class.java)?.areNotificationsEnabled() != true
        ) {
            preferences.update { it.copy(notificationsEnabled = false) }
        }
        com.ovolife.app.templateApp.services.refreshOnResume()
        if (!com.ovolife.app.templateApp.services.updateCheckDone) {
            // Silent retry: only increments after a failed previous check; success sets done.
            com.ovolife.app.templateApp.services.updateCheckTrigger.value -= 1
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        UpdateDownloader.onResumed(this)
    }

    override fun onPause() {
        UpdateDownloader.onPaused(this)
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("pendingConsentLogin")?.let { saved ->
            com.sztu.life.session.SessionKind.entries.firstOrNull { it.name == saved }?.let {
                templateApp.services.consent.request(it)
            }
        }
        pendingPage.value = savedInstanceState?.getInt("pendingPage", -1)
            ?: widgetPageOnEntry(intent, templateApp.services.campusCard)

        setContent {
            val viewModel = viewModel<MainActivityViewModel>()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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

            val scheduleReviews = remember { ScheduleReviewHost() }
            // MainScreen may be detached while a secondary destination is visible.
            // Unwind here, before the pager gets to consume the QR request.
            LaunchedEffect(navigator) {
                pendingPage.collect { page ->
                    if (page == 1 && navigator.current() != Route.Main) {
                        scheduleReviews.interruptForCard()
                        navigator.popUntil { it == Route.Main }
                    }
                }
            }
            CompositionLocalProvider(
                LocalScheduleReviewHost provides scheduleReviews,
                LocalDialogTransitions provides remember { DialogTransitions() },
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
                            initialPage = remember(viewModel) { viewModel.selectedMainPage.value },
                            pagerInterceptionMode = uiState.pagerInterceptionMode,
                            onPageChanged = viewModel::setSelectedMainPage,
                            pendingPage = pendingPage,
                        )
                    }

                    val navDisplay = @Composable {
                        val services = templateApp.services
                        val access by services.consent.state.collectAsState()
                        var pendingAcademicSignIn by rememberSaveable { mutableStateOf(false) }
                        var importAfterSignIn by rememberSaveable { mutableStateOf(false) }
                        var academicLoginBusy by remember { mutableStateOf(false) }
                        var academicLoginRevision by remember { mutableIntStateOf(0) }
                        val academicSignInScope = rememberCoroutineScope()
                        var restoringAcademicLogin by remember { mutableStateOf(false) }
                        val launchAcademicSignIn = com.sztu.life.login.LoginEntry(
                            kind = com.sztu.life.session.SessionKind.TIMETABLE,
                            onBusyChange = { academicLoginBusy = it },
                        ) {
                            academicLoginRevision++
                            if (importAfterSignIn) services.refreshTimetableAfterSignIn()
                        }
                        fun tryAcademicSignIn() {
                            if (restoringAcademicLogin || academicLoginBusy) return
                            val destination = navigator.current()
                            restoringAcademicLogin = true
                            academicSignInScope.launch {
                                try {
                                    val signedIn = services.signInWithSavedTimetableLogin(this@MainActivity)
                                    if (navigator.current() != destination) return@launch
                                    if (signedIn) {
                                        academicLoginRevision++
                                        if (importAfterSignIn) services.refreshTimetableAfterSignIn()
                                    } else if (services.consent.allows(com.sztu.life.session.SessionKind.TIMETABLE)) {
                                        launchAcademicSignIn()
                                    }
                                } finally {
                                    restoringAcademicLogin = false
                                }
                            }
                        }
                        val openAcademicSignIn: () -> Unit = letSignIn@{
                            if (restoringAcademicLogin || academicLoginBusy) return@letSignIn
                            importAfterSignIn = navigator.current() == Route.Main
                            if (services.consent.request(com.sztu.life.session.SessionKind.TIMETABLE)) tryAcademicSignIn()
                            else pendingAcademicSignIn = true
                        }
                        LaunchedEffect(access) {
                            if (!access.accepted && access.pending == null) pendingAcademicSignIn = false
                        }
                        val scheduleSwipe = if (navigator.currentDismissalBlocked()) NavSwipeDirection.None else swipeDismiss
                        NavDisplay(
                            backStack = navigator.backStack,
                            effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
                            onBack = {
                                navigator.pop()
                            },
                        ) {
                            entry<Route.Main>(swipeDismiss = swipeDismiss) {
                                CompositionLocalProvider(com.sztu.life.login.LocalAcademicSignIn provides openAcademicSignIn) {
                                    mainScreenEntry()
                                }
                            }
                            entry<Route.Wallet>(swipeDismiss = scheduleSwipe) {
                                com.sztu.life.campuscard.WalletPage(templateApp.services.wallet)
                            }
                            entry<Route.TrainingPlan>(swipeDismiss = scheduleSwipe) {
                                androidx.compose.runtime.key(academicLoginRevision) {
                                    com.sztu.life.timetable.ui.TrainingPlanPage(academicLoginBusy || restoringAcademicLogin, openAcademicSignIn)
                                }
                            }
                            entry<Route.StudyProgress>(swipeDismiss = swipeDismiss) {
                                androidx.compose.runtime.key(academicLoginRevision) {
                                    com.sztu.life.timetable.ui.StudyProgressPage(academicLoginBusy || restoringAcademicLogin, openAcademicSignIn)
                                }
                            }
                            entry<Route.Terms>(swipeDismiss = swipeDismiss) {
                                com.ovolife.app.ui.screen.about.LegalPage(terms = true)
                            }
                            entry<Route.OpenSource>(swipeDismiss = swipeDismiss) {
                                com.ovolife.app.ui.screen.about.LegalPage(terms = false)
                            }
                            entry<Route.License>(swipeDismiss = swipeDismiss) {
                                com.ovolife.app.ui.screen.about.LegalPage(terms = false, license = true)
                            }
                            entry<Route.About>(swipeDismiss = swipeDismiss) { AboutScreen() }
                            entry<Route.ColorPalette>(swipeDismiss = swipeDismiss) { ColorPaletteScreen() }
                            entry<Route.ScheduleEditor>(swipeDismiss = scheduleSwipe) { route ->
                                ScheduleEditorPage(templateApp.services, route, uiState.enablePredictiveBack)
                            }
                            entry<Route.ScheduleOccurrences>(swipeDismiss = scheduleSwipe) { route ->
                                ScheduleOccurrencesPage(templateApp.services, route, uiState.enablePredictiveBack)
                            }
                        }
                        ScheduleReviewOverlay(scheduleReviews)
                        com.ovolife.app.ui.screen.about.ConsentHost(onTimetableConsent = {
                            if (pendingAcademicSignIn) {
                                pendingAcademicSignIn = false
                                tryAcademicSignIn()
                            } else {
                                services.timetableLoginTrigger.value++
                            }
                        })
                    }

                    // Page top bars already apply their own status-bar insets. Keep the outer
                    // Scaffold handling the bottom/edge insets so the pre-audit top-bar
                    // position is preserved in both Material and Miuix.
                    val outerInsets = WindowInsets.systemBars.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                    )
                    when (uiMode) {
                        UiMode.Material -> androidx.compose.material3.Scaffold(
                            contentWindowInsets = outerInsets,
                        ) { innerPadding ->
                            Box(modifier = Modifier.padding(innerPadding).interruptCardExits()) { navDisplay() }
                        }
                        UiMode.Miuix -> {
                            val pageBackdrop = rememberGlassBackdrop(uiState.enableBlur)
                            Scaffold(contentWindowInsets = outerInsets, popupHost = { InterruptiblePopupHost() }) { innerPadding ->
                                CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
                                    Box(
                                        modifier = Modifier.padding(innerPadding).interruptCardExits()
                                            .then(if (pageBackdrop != null) Modifier.layerBackdrop(pageBackdrop) else Modifier)
                                    ) { navDisplay() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("pendingPage", pendingPage.value)
        outState.putString("pendingConsentLogin", templateApp.services.consent.state.value.pending?.name)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val page = widgetPageOnEntry(intent, com.ovolife.app.templateApp.services.campusCard)
        if (page in 0..2) pendingPage.value = page
    }
}

val LocalMainPagerState = staticCompositionLocalOf<MainPagerState> { error("LocalMainPagerState not provided") }

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(
    initialPage: Int = 0,
    pagerInterceptionMode: Int = MainPagerGestureMode.CrossAxis.storedValue,
    onPageChanged: (Int) -> Unit = {},
    pendingPage: MutableStateFlow<Int> = MutableStateFlow(-1),
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val notificationPermissionRequiredText = stringResource(R.string.update_notification_permission_required)
    val updateCheckDisabledText = stringResource(R.string.update_check_disabled)
    val updateUpToDateText = stringResource(R.string.update_up_to_date)
    val updateCheckFailedText = stringResource(R.string.update_check_failed)
    val updateReleaseUnavailableText = stringResource(R.string.update_release_apk_unavailable)
    var updateInfo by remember { mutableStateOf<LatestVersionInfo?>(null) }
    var updateDialogVisible by remember { mutableStateOf(false) }
    val checkScope = rememberCoroutineScope()
    // Keep just the user-approved asset across permission dialogs and activity recreation.
    var pendingUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSha by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingBuild by rememberSaveable { mutableStateOf(0) }
    fun clearPending() {
        pendingUrl = null
        pendingSha = null
        pendingBuild = 0
    }
    fun startPending() {
        val url = pendingUrl ?: return
        val digest = pendingSha
        val build = pendingBuild
        clearPending()
        UpdateDownloader.start(context, url, digest, build)
    }
    val sourcesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) startPending() else clearPending()
    }
    fun requestInstallAccess() {
        if (pendingUrl == null) return
        if (context.packageManager.canRequestPackageInstalls()) {
            startPending()
        } else {
            android.widget.Toast.makeText(context, R.string.update_allow_unknown_sources_continue, android.widget.Toast.LENGTH_LONG).show()
            runCatching { sourcesLauncher.launch(UpdateDownloader.sourcesIntent(context)) }.onFailure {
                clearPending()
                android.widget.Toast.makeText(context, R.string.update_installer_unavailable, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) requestInstallAccess() else {
            clearPending()
            android.widget.Toast.makeText(context, notificationPermissionRequiredText, android.widget.Toast.LENGTH_LONG).show()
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
            updateDialogVisible = true
            featureServices.pendingUpdate.value = null
        }
    }
    // Keep the card content composed while AppDialog's exit transition runs.
    LaunchedEffect(updateDialogVisible, updateInfo) {
        if (updateInfo != null && !updateDialogVisible) {
            delay(UPDATE_DIALOG_EXIT_MILLIS)
            if (!updateDialogVisible) updateInfo = null
        }
    }
    val updateTrigger by featureServices.updateCheckTrigger.collectAsState()
    val access by featureServices.consent.state.collectAsState()
    LaunchedEffect(updateTrigger, access.accepted) {
        if (updateTrigger < 0 && !access.accepted) return@LaunchedEffect
        if (updateTrigger == 0) return@LaunchedEffect
        val silent = updateTrigger < 0
        featureServices.updateCheckTrigger.value = 0
        // Launch outside this LaunchedEffect: resetting the trigger above changes this effect's
        // key and would cancel an in-effect network request for newer versions.
        checkScope.launch {
            featureServices.updateCheckMutex.withLock {
                val channel = SettingsRepositoryImpl().updateChannel
                if (channel == 0) {
                    featureServices.updateCheckDone = true
                    if (!silent) {
                        android.widget.Toast.makeText(context, updateCheckDisabledText, android.widget.Toast.LENGTH_SHORT).show()
                    }
                    return@withLock
                }
                val result = withContext(Dispatchers.IO) { checkNewVersionResult(channel, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE) }
                val latestChannel = SettingsRepositoryImpl().updateChannel
                if (latestChannel != channel) return@withLock
                if (result.isSuccess) {
                    featureServices.updateCheckDone = true
                    val info = result.getOrNull()
                    if (info != null && isNewerVersion(info, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
                        updateInfo = info
                        updateDialogVisible = true
                    } else if (!silent) {
                        android.widget.Toast.makeText(context, updateUpToDateText, android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else if (!silent) {
                    val message = if (result.exceptionOrNull() is com.ovolife.app.ui.util.UnavailableReleaseApkException) {
                        updateReleaseUnavailableText
                    } else updateCheckFailedText
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val campusLoginTrigger by featureServices.campusLoginTrigger.collectAsState()
    val timetableLoginTrigger by featureServices.timetableLoginTrigger.collectAsState()
    LaunchedEffect(access.card, access.accepted) {
        if (!access.allows(com.sztu.life.session.SessionKind.CAMPUS_CARD)) return@LaunchedEffect
        if (featureServices.campusStartupRefreshDone) return@LaunchedEffect
        featureServices.campusStartupRefreshDone = true
        // Native HTTP refresh only; no hidden WebView and no password auto-login.
        featureServices.campusCard.restoreSession()
    }
    val enableBlur = LocalEnableBlur.current
    val enableFloatingBottomBar = LocalEnableFloatingBottomBar.current
    val enableFloatingBottomBarBlur = LocalEnableFloatingBottomBarBlur.current
    val useNavigationRail = useNavigationRail(enableFloatingBottomBar)
    TimetableChangesDialog(pendingTimetableChanges) { displayed ->
        featureServices.pendingTimetableChanges.compareAndSet(displayed, null)
    }
    val update = updateInfo
    AppDialog(
        show = updateDialogVisible && update != null && access.step == null && access.pending == null,
        title = stringResource(R.string.update_new_version_title),
        summary = null,
        onDismissRequest = { updateDialogVisible = false },
    ) {
        if (update != null) {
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
                    markdown = update.changelog.ifBlank { stringResource(R.string.update_new_version_summary) },
                )
            }
            AppDialogActions(
                confirmText = stringResource(R.string.update),
                onConfirm = {
                    updateDialogVisible = false
                    pendingUrl = update.downloadUrl
                    pendingSha = update.sha256
                    pendingBuild = update.versionCode
                    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.POST_NOTIFICATIONS,
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (needsPermission) {
                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        requestInstallAccess()
                    }
                },
                dismissText = stringResource(R.string.dialog_later),
                onDismiss = { updateDialogVisible = false },
            )
        }
    }
    val pending by pendingPage.collectAsState()
    val startPage = if (pending in 0 until MainPagerConfig.PAGE_COUNT) pending else initialPage
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { MainPagerConfig.PAGE_COUNT })
    val mainPagerState = rememberMainPagerState(pagerState, animatePageChanges = !useNavigationRail)
    com.ovolife.app.ui.screen.about.StarPromptHost(
        eligible = navController.current() == Route.Main && pending == -1 &&
            pagerState.settledPage == TIMETABLE_TAB && pagerState.targetPage == TIMETABLE_TAB &&
            !pagerState.isScrollInProgress && access.accepted && access.step == null && access.pending == null &&
            pendingTimetableChanges == null && pendingUpdate == null && updateInfo == null && pendingUrl == null &&
            campusLoginTrigger == 0 && timetableLoginTrigger == 0,
        checkingUpdate = { featureServices.updateCheckMutex.isLocked },
    )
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
    val pagerMode = MainPagerGestureMode.fromStored(pagerInterceptionMode)
    val uiMode = LocalUiMode.current
    val surfaceColor = when (uiMode) {
        UiMode.Material -> MaterialTheme.colorScheme.surface // Blur is not used in Material, this is just a placeholder
        UiMode.Miuix -> MiuixTheme.colorScheme.surface
    }
    val blurBackdrop = rememberGlassBackdrop(
        uiMode == UiMode.Miuix && enableBlur && !useNavigationRail && !enableFloatingBottomBar,
    )
    val backdrop = rememberLayerBackdrop(backgroundColor = surfaceColor)

    // Persist only completed selections. Feeding this value back as another
    // animation races a new gesture and invalidates the entire activity.
    val reportPage by rememberUpdatedState(onPageChanged)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { reportPage(it) }
    }
    LaunchedEffect(mainPagerState) {
        snapshotFlow { pagerState.currentPage }.collect { mainPagerState.syncPage() }
    }
    val ready = pending != 1 || navController.current() == Route.Main
    LaunchedEffect(pending, ready) {
        if (ready && pending in 0 until MainPagerConfig.PAGE_COUNT) {
            pagerState.scrollToPage(pending)
            mainPagerState.syncPage()
            pendingPage.compareAndSet(pending, -1)
        }
    }
    MainScreenBackHandler(mainPagerState, navController)

    CompositionLocalProvider(
        LocalMainPagerState provides mainPagerState
    ) {
        val contentReady = rememberContentReady()
        val pagerContent = @Composable { bottomInnerPadding: Dp ->
            Box(modifier = if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier) {
                MainTabPager(
                    modifier = Modifier
                        .then(
                            if (uiMode == UiMode.Miuix && enableFloatingBottomBar &&
                                enableFloatingBottomBarBlur && isRuntimeShaderSupported()
                            ) Modifier.layerBackdrop(backdrop) else Modifier
                        ),
                    navigation = mainPagerState,
                    mode = pagerMode,
                    // Three fixed tabs. Avoid building Settings or rebuilding
                    // the week grid in the middle of a two-tab transition.
                    beyondViewportPageCount = if (contentReady) MainPagerConfig.LAST_PAGE_INDEX else 0,
                ) { page ->
                    if (contentReady || page == pagerState.settledPage) {
                        when (page) {
                            TIMETABLE_TAB -> TimetablePager(templateApp.services, timetableLoginTrigger, bottomInnerPadding, active = pagerState.settledPage == TIMETABLE_TAB)
                            1 -> CampusCardPager(
                                controller = featureServices.campusCard,
                                onBalance = { navController.push(Route.Wallet) },
                                loginTrigger = campusLoginTrigger,
                                active = pagerState.settledPage == 1,
                                contentBottomPadding = bottomInnerPadding,
                            )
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


















































































