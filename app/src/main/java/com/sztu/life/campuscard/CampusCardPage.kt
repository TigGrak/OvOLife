package com.sztu.life.campuscard

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import com.sztu.life.ui.PageAction
import com.sztu.life.ui.PageText
import com.sztu.life.ui.PageIcon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.util.overScrollTopAppBar
import com.ovolife.app.ui.util.rememberGlassBackdrop
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sztu.life.login.WebLoginActivity
import com.sztu.life.login.LoginEntry
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ovolife.app.R
import com.sztu.life.ui.PageColors
import com.sztu.life.ui.rememberPageColors
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar

@Composable
fun CampusCardPager(
    controller: CampusCardController,
    loginTrigger: Int,
    active: Boolean,
    contentBottomPadding: Dp,
    contentTopPadding: Dp = 0.dp,
    onBalance: () -> Unit = {},
) {
    var loginBusy by remember { mutableStateOf(false) }
    val startLogin = LoginEntry(
        kind = com.sztu.life.session.SessionKind.CAMPUS_CARD,
        onBusyChange = { loginBusy = it },
        onSuccess = controller::onLoginSuccess,
    )
    when (LocalUiMode.current) {
        UiMode.Material -> CampusCardMaterial(
            controller = controller,
            loginTrigger = loginTrigger,
            active = active,
            contentBottomPadding = contentBottomPadding,
            onBalance = onBalance,
            loginBusy = loginBusy,
            onOpenLogin = startLogin,
        )
        UiMode.Miuix -> CampusCardMiuix(
            controller = controller,
            loginTrigger = loginTrigger,
            active = active,
            contentBottomPadding = contentBottomPadding,
            onBalance = onBalance,
            loginBusy = loginBusy,
            onOpenLogin = startLogin,
        )
    }
}

@Composable
private fun CampusCardMiuix(
    controller: CampusCardController,
    loginTrigger: Int,
    active: Boolean,
    contentBottomPadding: Dp,
    onOpenLogin: () -> Unit,
    loginBusy: Boolean,
    onBalance: () -> Unit,
    contentTopPadding: Dp = 0.dp,
) {
    val state by controller.state.collectAsState()
    val colors = rememberPageColors()
    val receipt = rememberCampusQrReceipt(state, colors, controller.elapsedMs)
    val scrollBehavior = MiuixScrollBehavior()
    val enableBlur = com.ovolife.app.ui.theme.LocalEnableBlur.current
    val backdrop = rememberGlassBackdrop(enableBlur)
    val ready = state is CampusCardState.Ready
    LaunchedEffect(ready, scrollBehavior.state) {
        if (!ready) {
            scrollBehavior.state.heightOffset = 0f
            scrollBehavior.state.contentOffset = 0f
            scrollBehavior.state.overscrollOffset = 0f
        }
    }

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.pageBackground,
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
        topBar = {
            GlassTopAppBar(
                title = stringResource(R.string.tab_campus),
                backdrop = backdrop,
                progressiveBlur = true,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
        ) {
            CampusCardBody(
                state = state,
                receipt = receipt,
                controller = controller,
                active = active,
                loginTrigger = loginTrigger,
                onBalance = onBalance,
                onOpenLogin = onOpenLogin,
                loginBusy = loginBusy,
                modifier = Modifier,
                contentBottomPadding = contentBottomPadding,
                contentTopPadding = innerPadding.calculateTopPadding(),
                miuixScrollBehavior = scrollBehavior,
            )
        }
    }
}

@Composable
private fun CampusCardMaterial(
    controller: CampusCardController,
    loginTrigger: Int,
    active: Boolean,
    contentBottomPadding: Dp,
    onOpenLogin: () -> Unit,
    loginBusy: Boolean,
    onBalance: () -> Unit,
    contentTopPadding: Dp = 0.dp,
) {
    val state by controller.state.collectAsState()
    val colors = rememberPageColors()
    val receipt = rememberCampusQrReceipt(state, colors, controller.elapsedMs)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.pageBackground,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
        ),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { PageText(stringResource(R.string.tab_campus)) },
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
        CampusCardBody(
            state = state,
            receipt = receipt,
            controller = controller,
            active = active,
            loginTrigger = loginTrigger,
            onBalance = onBalance,
            onOpenLogin = onOpenLogin,
            loginBusy = loginBusy,
            // The app bar must consume downward scroll before pull-to-refresh.
            materialScroll = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            contentBottomPadding = contentBottomPadding,
            contentTopPadding = innerPadding.calculateTopPadding(),
        )
    }
}

@Composable
private fun CampusCardBody(
    state: CampusCardState,
    receipt: CampusQrReceipt,
    controller: CampusCardController,
    loginTrigger: Int,
    active: Boolean,
    onOpenLogin: () -> Unit,
    loginBusy: Boolean,
    onBalance: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
    miuixScrollBehavior: ScrollBehavior? = null,
    materialScroll: Modifier = Modifier,
) {
    val colors = rememberPageColors()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val webLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }
    fun openLogin() {
        onOpenLogin()
    }
    fun openWeb() {
        webLauncher.launch(WebLoginActivity.campusViewIntent(context))
    }
    LaunchedEffect(loginTrigger) {
        if (loginTrigger == 0) return@LaunchedEffect
        val services = com.ovolife.app.templateApp.services
        val kind = com.sztu.life.session.SessionKind.CAMPUS_CARD
        val allowed = services.consent.allows(kind)
        val needsLogin = !allowed || controller.needsLoginAfterConsent()
        if (services.campusLoginTrigger.compareAndSet(loginTrigger, 0) && needsLogin &&
            (!allowed || services.consent.allows(kind))) {
            openLogin()
        }
    }
    LaunchedEffect(active, controller, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.onCardVisible()
            // The controller coalesces this check with foreground and widget entry.
            kotlinx.coroutines.awaitCancellation()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)

    ) {
        val emptyModifier = Modifier.fillMaxSize().padding(top = contentTopPadding, bottom = contentBottomPadding)
        val ready = state as? CampusCardState.Ready
        var firstReveal by remember(controller, ready != null) { mutableStateOf(true) }
        val awaitingArtwork = firstReveal && ready != null && receipt.busy(ready.data)
        LaunchedEffect(ready != null, awaitingArtwork) {
            if (ready != null && !awaitingArtwork) firstReveal = false
        }
        when (state) {
            CampusCardState.LoggedOut -> com.sztu.life.ui.PageStatusPrompt(
                colors = colors,
                icon = Icons.Rounded.CreditCard,
                title = stringResource(R.string.campus_logged_out_title),
                subtitle = stringResource(R.string.campus_logged_out_subtitle),
                action = stringResource(R.string.campus_login_action),
                onClick = { openLogin() },
                modifier = emptyModifier,
            )
            CampusCardState.Loading -> Unit

            is CampusCardState.Ready -> {
                var manual by rememberSaveable { mutableStateOf(false) }
                val busy = receipt.busy(state.data)
                LaunchedEffect(manual, busy) {
                    if (!busy) manual = false
                }
                val onPull = {
                    manual = true
                    controller.refresh()
                }
                val container = if (miuixScrollBehavior != null) {
                    Modifier.scrollEndHaptic().overScrollTopAppBar(miuixScrollBehavior)
                        .nestedScroll(miuixScrollBehavior.nestedScrollConnection)
                } else Modifier
                CampusPullToRefresh(
                    manual && busy, state.data.refreshFailed, PaddingValues(top = contentTopPadding),
                    miuixScrollBehavior, onPull, modifier = container,
                ) {
                    if (miuixScrollBehavior != null) {
                        ReadyCardMiuix(
                            onBalance, state.data, receipt, miuixScrollBehavior, colors,
                            showAutoRefresh = !manual && state.data.refreshing,
                            modifier = Modifier.fillMaxSize(),
                            contentBottomPadding = contentBottomPadding + 16.dp, contentTopPadding = contentTopPadding,
                        )
                    } else {
                        ReadyCard(
                            onBalance, state.data, receipt, colors,
                            showAutoRefresh = !manual && state.data.refreshing,
                            modifier = materialScroll.fillMaxSize(),
                            contentBottomPadding = contentBottomPadding + 16.dp, contentTopPadding = contentTopPadding,
                        )
                    }
                }
            }

            CampusCardState.Failed -> FailedCard(
                onBalance = onBalance,
                colors = colors,
                onRetry = { openLogin() },
                onOpenWeb = { openWeb() },
                modifier = Modifier.fillMaxSize(),
            )
        }
        com.sztu.life.timetable.ui.RefreshProgress(
            loginBusy || state == CampusCardState.Loading || awaitingArtwork,
            Modifier.padding(top = contentTopPadding),
            delayMillis = 160L,
        )
    }
}

@Composable
private fun ReadyCard(
    onBalance: () -> Unit,
    data: CampusCardData,
    receipt: CampusQrReceipt,
    colors: PageColors,
    showAutoRefresh: Boolean,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(top = contentTopPadding + 12.dp, bottom = contentBottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.wallet_title), onClick = onBalance)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    PageIcon(Icons.Rounded.CreditCard, contentDescription = null, tint = colors.onPrimaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    PageText(stringResource(R.string.campus_balance_label), fontSize = 12.sp, color = colors.onSurfaceVariant)
                    PageText(data.balance, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CampusQrCode(
                    data = data,
                    onArtworkSettled = receipt::settle,
                    showAutoRefresh = showAutoRefresh,
                    now = receipt.elapsedMs(),
                    colors = colors,
                    unavailable = stringResource(R.string.campus_code_unavailable),
                )
            }
        }
    }
}

@Composable
private fun FailedCard(
    onBalance: () -> Unit,
    colors: PageColors,
    onRetry: () -> Unit,
    onOpenWeb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PageText(stringResource(R.string.campus_load_failed), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Spacer(Modifier.height(6.dp))
            com.sztu.life.timetable.ui.ConflictNotice(stringResource(R.string.campus_load_failed_summary), inset = false)
            val miuix = LocalUiMode.current == UiMode.Miuix
            Spacer(Modifier.height(if (miuix) 20.dp else 10.dp))
            Column(
                modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (miuix) 12.dp else 0.dp),
            ) {
                PageAction(stringResource(R.string.campus_open_web_action), onOpenWeb, secondary = true, fullWidth = true)
                PageAction(stringResource(R.string.wallet_title), onBalance, secondary = true, fullWidth = true)
                PageAction(stringResource(R.string.campus_relogin_action), onRetry, fullWidth = true)
            }
        }
    }
}
@Composable
internal fun CampusCardScrollColumn(
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    parentHandlesScroll: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val contentScroll = rememberScrollState()
    val barState = scrollBehavior.state
    LaunchedEffect(contentScroll, barState) {
        // A drag can reach exactly zero without leaving any positive delta for the bar.
        // Don't reset for short content that stayed at zero while the user collapsed the bar.
        var leftTop = false
        snapshotFlow { contentScroll.value to contentScroll.isScrollInProgress }
            .collect { (offset, scrolling) ->
                if (offset > 0) {
                    leftTop = true
                } else if (leftTop && !scrolling) {
                    leftTop = false
                    barState.heightOffset = 0f
                    barState.contentOffset = 0f
                }
            }
    }
    Column(
        modifier = modifier
            .then(if (parentHandlesScroll) Modifier else Modifier.scrollEndHaptic()
                .overScrollTopAppBar(scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection))
            .verticalScroll(state = contentScroll, overscrollEffect = null)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun ReadyCardMiuix(
    onBalance: () -> Unit,
    data: CampusCardData,
    receipt: CampusQrReceipt,
    scrollBehavior: ScrollBehavior,
    colors: PageColors,
    showAutoRefresh: Boolean,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    val colorScheme = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    CampusCardScrollColumn(
        parentHandlesScroll = true,
        scrollBehavior = scrollBehavior,
        modifier = modifier,
        contentPadding = PaddingValues(top = contentTopPadding + 12.dp, bottom = contentBottomPadding + 24.dp),
    ) {
        top.yukonga.miuix.kmp.basic.Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.wallet_title), onClick = onBalance)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    PageIcon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    PageText(stringResource(R.string.campus_balance_label), fontSize = 12.sp, color = colorScheme.onBackgroundVariant)
                    PageText(
                        data.balance,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                    )
                }
            }
        }
        top.yukonga.miuix.kmp.basic.Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CampusQrCode(
                    data = data,
                    onArtworkSettled = receipt::settle,
                    showAutoRefresh = showAutoRefresh,
                    now = receipt.elapsedMs(),
                    colors = colors,
                    unavailable = stringResource(R.string.campus_code_none),
                )
            }
        }
    }
}

// Keep pull feedback until the replacement bitmap has been recorded.
private class CampusQrReceipt(val elapsedMs: () -> Long) {
    private var settled by mutableStateOf(false)
    fun settle() { settled = true }
    fun busy(data: CampusCardData?): Boolean = data != null &&
        (data.refreshing || (!settled && data.freshAt(elapsedMs())))
}

@Composable
private fun rememberCampusQrReceipt(state: CampusCardState, colors: PageColors, elapsedMs: () -> Long): CampusQrReceipt {
    val data = (state as? CampusCardState.Ready)?.data
    return remember(data?.updatedAtElapsedMs, data?.qrPayload, data?.qrImageBase64, colors.onBackground, elapsedMs) {
        CampusQrReceipt(elapsedMs)
    }
}
