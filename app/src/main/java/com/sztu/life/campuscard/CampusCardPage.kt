package com.sztu.life.campuscard

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.util.BlurredBar
import com.ovolife.app.ui.util.rememberBlurBackdrop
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
import com.sztu.life.ui.PageColors
import com.sztu.life.ui.rememberPageColors
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop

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
                    title = stringResource(R.string.tab_campus),
                    color = barColor,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        CampusTopActions(state, controller, loginBusy)
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = (if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            CampusCardBody(
                state = state,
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
                    CampusTopActions(state, controller, loginBusy)
                },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)) {
            CampusCardBody(
                state = state,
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
    controller: CampusCardController,
    loginTrigger: Int,
    active: Boolean,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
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
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                if (controller.state.value is CampusCardState.Ready) controller.refresh()
            }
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
                onLogin = { },
                modifier = Modifier.fillMaxSize(),
                title = stringResource(R.string.campus_loading_title),
                subtitle = stringResource(R.string.campus_loading_subtitle),
            )

            is CampusCardState.Ready -> {
                if (com.ovolife.app.ui.LocalUiMode.current == com.ovolife.app.ui.UiMode.Miuix) {
                    ReadyCardMiuix(
                        data = state.data,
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
                        colors = colors,
                        onRefresh = { controller.refresh() },
                        onLogout = { showLogoutConfirm = true },
                        modifier = Modifier.fillMaxSize(),
                        contentBottomPadding = contentBottomPadding,
                        contentTopPadding = contentTopPadding,
                    )
                }
            }

            is CampusCardState.Failed -> FailedCard(
                message = state.message,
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
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
) {
    val resolvedTitle = title ?: stringResource(R.string.campus_logged_out_title)
    val resolvedSubtitle = subtitle ?: stringResource(R.string.campus_logged_out_subtitle)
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
            Spacer(Modifier.height(6.dp))
            Text(resolvedSubtitle, fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onLogin) {
                Text(stringResource(R.string.campus_login_action), color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ReadyCard(
    data: CampusCardData,
    colors: PageColors,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    val (qrBackground, qrForeground) = campusQrColors(colors)
    val qr = rememberCampusQrImage(
        payload = data.qrPayload,
        base64 = data.qrImageBase64,
        foreground = qrForeground,
        background = qrBackground,
    )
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
                Box(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(qrBackground)
                        .then(if (data.refreshing) Modifier.blur(14.dp) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val qrBitmap = qr
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = stringResource(R.string.campus_code_content_description),
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text(stringResource(R.string.campus_code_unavailable), fontSize = 12.sp, color = qrForeground)
                    }
                }
            }
        }
    }
}

@Composable
private fun FailedCard(
    message: String,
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
            Text(message, fontSize = 13.sp, color = colors.error, textAlign = TextAlign.Center)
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
private fun decodeBase64(value: String): ImageBitmap? {
    if (value.isBlank()) return null
    return runCatching {
        val bytes = Base64.decode(value, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
















@Composable
private fun ReadyCardMiuix(
    data: CampusCardData,
    colors: PageColors,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    val (qrBackground, qrForeground) = campusQrColors(colors)
    val qr = rememberCampusQrImage(
        payload = data.qrPayload,
        base64 = data.qrImageBase64,
        foreground = qrForeground,
        background = qrBackground,
    )
    val colorScheme = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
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
                Box(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(qrBackground)
                        .padding(10.dp)
                        .then(if (data.refreshing) Modifier.blur(14.dp) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val qrBitmap = qr
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = stringResource(R.string.campus_code_content_description),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text(stringResource(R.string.campus_code_none), fontSize = 12.sp, color = qrForeground)
                    }
                }
            }
        }
    }
}








@Composable
private fun CampusTopActions(
    state: CampusCardState,
    controller: CampusCardController,
    loginBusy: Boolean,
) {
    val colors = rememberPageColors()
    val ready = state as? CampusCardState.Ready
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val iconColor = if (isMiuix) {
        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = ready != null,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.85f),
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.85f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.animation.AnimatedContent(
                targetState = ready?.data?.refreshing == true || loginBusy,
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)) +
                        androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(150), initialScale = 0.8f)) togetherWith
                        (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) +
                            androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(120), targetScale = 0.8f)) using
                        androidx.compose.animation.SizeTransform(clip = false)
                },
                label = "campus-refresh",
            ) { loading ->
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = iconColor,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        com.sztu.life.ui.KitTopBarIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                            onClick = { controller.refresh() },
                        )
                    }
                }
            }
            com.sztu.life.ui.KitTopBarIconButton(
                icon = Icons.Rounded.Logout,
                contentDescription = stringResource(R.string.campus_logout_confirm),
                onClick = { showLogoutConfirm = true },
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





@Composable
internal fun rememberQrImage(base64: String) = produceState<ImageBitmap?>(initialValue = null, base64) {
    value = withContext(Dispatchers.Default) { decodeBase64(base64) }
}

private fun campusQrColors(colors: PageColors): Pair<Color, Color> {
    // Both tokens switch with light/dark and Monet, so the QR panel follows the active
    // Miuix or MD3 theme without a separate hard-coded light/dark palette.
    return colors.surfaceHigh to colors.onBackground
}

@Composable
private fun rememberCampusQrImage(
    payload: String?,
    base64: String,
    foreground: Color,
    background: Color,
): ImageBitmap? {
    if (!payload.isNullOrBlank()) {
        val content = payload
        val qr by produceState<ImageBitmap?>(initialValue = null, content, foreground, background) {
            value = withContext(Dispatchers.Default) {
                runCatching {
                    CampusCardQrCode.encodeBitmap(
                        content = content,
                        foreground = foreground.toArgb(),
                        background = background.toArgb(),
                    ).asImageBitmap()
                }.getOrNull()
            }
        }
        return qr
    }
    val qr by rememberQrImage(base64)
    return qr
}














