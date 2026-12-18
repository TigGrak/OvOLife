package com.sztu.life.campuscard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.utils.overScrollVertical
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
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
import com.sztu.life.login.LoginCard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ovolife.app.R
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.KitTopBarRefreshButton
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
) {
    var showLogin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var loginBusy by remember { mutableStateOf(false) }
    if (showLogin) {
        LoginCard(
            kind = com.sztu.life.session.SessionKind.CAMPUS_CARD,
            onBusyChange = { loginBusy = it },
        ) { success ->
            showLogin = false
            loginBusy = false
            if (success) controller.refresh()
        }
    }
    when (LocalUiMode.current) {
        UiMode.Material -> CampusCardMaterial(
            controller = controller,
            loginTrigger = loginTrigger,
            active = active,
            contentBottomPadding = contentBottomPadding,
            loginBusy = loginBusy,
            onOpenLogin = { showLogin = true },
        )
        UiMode.Miuix -> CampusCardMiuix(
            controller = controller,
            loginTrigger = loginTrigger,
            active = active,
            contentBottomPadding = contentBottomPadding,
            loginBusy = loginBusy,
            onOpenLogin = { showLogin = true },
        )
    }
}

@Composable
private fun CampusCardMiuix(
    controller: CampusCardController,
    loginTrigger: Int,
    active: Boolean,
    contentBottomPadding: Dp,
    loginBusy: Boolean,
    onOpenLogin: () -> Unit,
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
                actions = {
                    CampusTopActions(state, controller, loginBusy, receipt)
                },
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
                onOpenLogin = onOpenLogin,
                modifier = Modifier,
                contentBottomPadding = contentBottomPadding + 16.dp,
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
    loginBusy: Boolean,
    onOpenLogin: () -> Unit,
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
                title = { Text(stringResource(R.string.tab_campus)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.pageBackground,
                    scrolledContainerColor = colors.pageBackground,
                ),
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
                scrollBehavior = scrollBehavior,
                actions = {
                    CampusTopActions(state, controller, loginBusy, receipt)
                },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)) {
            CampusCardBody(
                state = state,
                receipt = receipt,
                controller = controller,
                active = active,
                loginTrigger = loginTrigger,
                onOpenLogin = onOpenLogin,
                modifier = Modifier,
                contentBottomPadding = contentBottomPadding + 16.dp,
                contentTopPadding = innerPadding.calculateTopPadding(),
            )
        }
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
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
    miuixScrollBehavior: ScrollBehavior? = null,
) {
    val colors = rememberPageColors()
    val context = LocalContext.current
    var showLogoutConfirm by remember { mutableStateOf(false) }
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
        if (loginTrigger != 0 && com.ovolife.app.templateApp.services.campusLoginTrigger.compareAndSet(loginTrigger, 0)) {
            openLogin()
        }
    }
    LaunchedEffect(active, controller, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.onCardVisible()
            // Polling belongs to the process; only repeat the freshness check on the next resume.
            kotlinx.coroutines.awaitCancellation()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)

    ) {
        when (state) {
            CampusCardState.LoggedOut -> LoggedOutCard(
                colors = colors,
                onLogin = { openLogin() },
                modifier = Modifier.fillMaxSize(),
            )
            CampusCardState.Loading -> LoggedOutCard(
                colors = colors,
                onLogin = null,
                modifier = Modifier.fillMaxSize(),
                title = stringResource(R.string.campus_loading_title),
            )

            is CampusCardState.Ready -> {
                if (miuixScrollBehavior != null) {
                    ReadyCardMiuix(
                        data = state.data,
                        receipt = receipt,
                        scrollBehavior = miuixScrollBehavior,
                        colors = colors,
                        onRefresh = { controller.refresh() },
                        onLogout = { showLogoutConfirm = true },
                        modifier = Modifier.fillMaxSize(),
                        contentBottomPadding = contentBottomPadding,
                        contentTopPadding = contentTopPadding,
                    )
                } else {
                    ReadyCard(
                        data = state.data,
                        receipt = receipt,
                        colors = colors,
                        onRefresh = { controller.refresh() },
                        onLogout = { showLogoutConfirm = true },
                        modifier = Modifier.fillMaxSize(),
                        contentBottomPadding = contentBottomPadding,
                        contentTopPadding = contentTopPadding,
                    )
                }
            }

            CampusCardState.Failed -> FailedCard(
                colors = colors,
                onRetry = { openLogin() },
                onOpenWeb = { openWeb() },
                onLogout = { showLogoutConfirm = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    AppDialog(
        show = showLogoutConfirm,
        title = stringResource(R.string.campus_logout_title),
        summary = stringResource(R.string.campus_logout_summary),
        onDismissRequest = { showLogoutConfirm = false },
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.campus_logout_confirm),
            onConfirm = {
                showLogoutConfirm = false
                controller.logout()
            },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = { showLogoutConfirm = false },
        )
    }
}

@Composable
private fun LoggedOutCard(
    colors: PageColors,
    onLogin: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val resolvedTitle = title ?: stringResource(R.string.campus_logged_out_title)
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = colors.primary, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(resolvedTitle, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            if (onLogin != null) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.campus_logged_out_subtitle), fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onLogin) {
                    Text(stringResource(R.string.campus_login_action), color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ReadyCard(
    data: CampusCardData,
    receipt: CampusQrReceipt,
    colors: PageColors,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    Column(
        modifier = modifier
            .then(
                if (com.ovolife.app.ui.LocalUiMode.current == com.ovolife.app.ui.UiMode.Miuix) {
                    Modifier.scrollEndHaptic().overScrollVertical()
                } else {
                    Modifier
                },
            )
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = colors.onPrimaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.campus_balance_label), fontSize = 12.sp, color = colors.onSurfaceVariant)
                    Text(data.balance, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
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
    colors: PageColors,
    onRetry: () -> Unit,
    onOpenWeb: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.campus_load_failed), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.campus_load_failed_summary), fontSize = 13.sp, color = colors.error, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onOpenWeb) {
                    Text(stringResource(R.string.campus_open_web_action), color = colors.primary)
                }
                TextButton(onClick = onLogout) {
                    Text(stringResource(R.string.campus_logout_confirm), color = colors.primary)
                }
            }
            TextButton(onClick = onRetry) { Text(stringResource(R.string.campus_relogin_action), color = colors.primary) }
        }
    }
}
@Composable
internal fun CampusCardScrollColumn(
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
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
            .scrollEndHaptic()
            .overScrollTopAppBar(scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(state = contentScroll, overscrollEffect = null)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun ReadyCardMiuix(
    data: CampusCardData,
    receipt: CampusQrReceipt,
    scrollBehavior: ScrollBehavior,
    colors: PageColors,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    val colorScheme = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    CampusCardScrollColumn(
        scrollBehavior = scrollBehavior,
        modifier = modifier,
        contentPadding = PaddingValues(top = contentTopPadding + 12.dp, bottom = contentBottomPadding + 24.dp),
    ) {
        top.yukonga.miuix.kmp.basic.Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.campus_balance_label), fontSize = 12.sp, color = colorScheme.onBackgroundVariant)
                    Text(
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
                    now = receipt.elapsedMs(),
                    colors = colors,
                    unavailable = stringResource(R.string.campus_code_none),
                )
            }
        }
    }
}








@Composable
private fun CampusTopActions(
    state: CampusCardState,
    controller: CampusCardController,
    loginBusy: Boolean,
    receipt: CampusQrReceipt,
) {
    val ready = state as? CampusCardState.Ready
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    var showLogoutConfirm by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = ready != null,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.85f),
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.85f),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (isMiuix) 8.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KitTopBarRefreshButton(
                refreshing = receipt.busy(ready?.data) || loginBusy,
                contentDescription = stringResource(R.string.action_refresh),
                onRefresh = { controller.refresh() },
            )
            com.sztu.life.ui.KitTopBarIconButton(
                icon = Icons.Rounded.Logout,
                contentDescription = stringResource(R.string.campus_logout_confirm),
                onClick = { showLogoutConfirm = true },
                glass = true,
            )
        }
    }

    AppDialog(
        show = showLogoutConfirm,
        title = stringResource(R.string.campus_logout_title),
        summary = stringResource(R.string.campus_logout_summary_optional),
        onDismissRequest = { showLogoutConfirm = false },
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.campus_logout_confirm),
            onConfirm = {
                showLogoutConfirm = false
                controller.logout()
            },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = { showLogoutConfirm = false },
        )
    }
}

// One presentation receipt per successful snapshot and tint. Both theme toolbars keep
// their normal loading indicator until this specific replacement is recorded on screen.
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
