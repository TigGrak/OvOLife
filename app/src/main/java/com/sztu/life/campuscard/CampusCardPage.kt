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
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.AppTextField
import com.sztu.life.ui.PageColors
import com.sztu.life.ui.rememberPageColors
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop

@Composable
fun CampusCardPager(
    session: CampusCardSession,
    controller: CampusCardController,
    loginTrigger: Int,
    contentBottomPadding: Dp,
    contentTopPadding: Dp = 0.dp,
) {
    when (LocalUiMode.current) {
        UiMode.Material -> CampusCardMaterial(session, controller, loginTrigger, contentBottomPadding)
        UiMode.Miuix -> CampusCardMiuix(session, controller, loginTrigger, contentBottomPadding)
    }
}

@Composable
private fun CampusCardMiuix(
    session: CampusCardSession,
    controller: CampusCardController,
    loginTrigger: Int,
    contentBottomPadding: Dp,
    contentTopPadding: Dp = 0.dp,
) {
    val rawState by controller.state.collectAsState()
    val debugReady = (androidx.compose.ui.platform.LocalContext.current as? android.app.Activity)
        ?.intent?.getBooleanExtra("debug_campus_ready", false) == true
    val state = if (debugReady) {
        CampusCardState.Ready(CampusCardData(balance = "¥ 128.00", qrImageBase64 = ""))
    } else {
        rawState
    }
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
                    title = "校园卡",
                    color = barColor,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        CampusTopActions(state, session, controller)
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = (if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            val baseHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            val loggingHaptic = remember(baseHaptic) {
                object : androidx.compose.ui.hapticfeedback.HapticFeedback {
                    override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) {
                        android.util.Log.d("HapticTest", "campus haptic fired")
                        baseHaptic.performHapticFeedback(hapticFeedbackType)
                    }
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalHapticFeedback provides loggingHaptic,
            ) {
                CampusCardBody(
                    state = state,
                    controller = controller,
                    session = session,
                    loginTrigger = loginTrigger,
                    modifier = Modifier,
                    contentBottomPadding = contentBottomPadding + if (debugReady) 900.dp else 16.dp,
                    contentTopPadding = innerPadding.calculateTopPadding(),
                )
            }
        }
    }
}

@Composable
private fun CampusCardMaterial(
    session: CampusCardSession,
    controller: CampusCardController,
    loginTrigger: Int,
    contentBottomPadding: Dp,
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
                title = { Text("校园卡") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.pageBackground,
                    scrolledContainerColor = colors.pageBackground,
                ),
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
                scrollBehavior = scrollBehavior,
                actions = {
                    CampusTopActions(state, session, controller)
                },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)) {
            CampusCardBody(
                state = state,
                controller = controller,
                session = session,
                loginTrigger = loginTrigger,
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
    session: CampusCardSession,
    loginTrigger: Int,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    val colors = rememberPageColors()
    var showLoginDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var handledTrigger by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(state) {
        if (state is CampusCardState.Ready) showLoginDialog = false
    }
    LaunchedEffect(loginTrigger) {
        if (loginTrigger > handledTrigger) {
            handledTrigger = loginTrigger
            showLoginDialog = true
            com.ovolife.app.templateApp.services.campusLoginTrigger.value = 0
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
                onLogin = {
                    showLoginDialog = true
                    session.startLogin()
                },
                modifier = Modifier.fillMaxSize(),
            )
            CampusCardState.Loading -> {
                LoggedOutCard(
                    colors = colors,
                    onLogin = { showLoginDialog = true },
                    modifier = Modifier.fillMaxSize(),
                    title = "正在登录校园卡",
                    subtitle = "请稍候…",
                )
                CampusLoginDialog(
                        show = showLoginDialog,
                        loading = true,
                        captchaBase64 = null,
                        token = 0L,
                        message = null,
                        controller = controller,
                        colors = colors,
                        onDismiss = { showLoginDialog = false },
                        onSubmit = { _, _, _ -> },
                        onRefreshCaptcha = {},
                    )
            }

            is CampusCardState.LoginRequired -> {
                LoggedOutCard(
                    colors = colors,
                    onLogin = { showLoginDialog = true },
                    modifier = Modifier.fillMaxSize(),
                    title = "需要登录校园卡",
                    subtitle = state.message ?: "请输入学号、密码与验证码",
                )
                CampusLoginDialog(
                        show = showLoginDialog,
                        loading = false,
                        captchaBase64 = state.captchaBase64,
                        token = state.token,
                        message = state.message,
                        controller = controller,
                        colors = colors,
                        onDismiss = { showLoginDialog = false },
                        onSubmit = { username, password, captcha ->
                            session.submit(username, password, captcha)
                        },
                        onRefreshCaptcha = { session.refreshCaptchaOnly() },
                    )
            }

            is CampusCardState.Ready -> {
                if (com.ovolife.app.ui.LocalUiMode.current == com.ovolife.app.ui.UiMode.Miuix) {
                    ReadyCardMiuix(
                        data = state.data,
                        onRefresh = { session.refreshData() },
                        onLogout = { showLogoutConfirm = true },
                        modifier = Modifier.fillMaxSize(),
                        contentBottomPadding = contentBottomPadding,
                        contentTopPadding = contentTopPadding,
                    )
                } else {
                    ReadyCard(
                        data = state.data,
                        colors = colors,
                        onRefresh = { session.refreshData() },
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
                onRetry = { session.startLogin() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    AppDialog(
        show = showLogoutConfirm,
        title = "退出校园卡登录",
        summary = "退出后需要重新输入学号和验证码",
        onDismissRequest = { showLogoutConfirm = false },
    ) {
        AppDialogActions(
            confirmText = "退出登录",
            onConfirm = {
                showLogoutConfirm = false
                controller.logout()
            },
            dismissText = "取消",
            onDismiss = { showLogoutConfirm = false },
        )
    }
}

@Composable
private fun LoggedOutCard(
    colors: PageColors,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "还没有登录校园卡",
    subtitle: String = "登录后可查看余额与校园码。",
) {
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
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onLogin) {
                Text("登录校园卡", color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
    val qr by rememberQrImage(data.qrImageBase64)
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
                    Text("校园卡余额", fontSize = 12.sp, color = colors.onSurfaceVariant)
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
                        .size(260.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .then(if (data.refreshing) Modifier.blur(14.dp) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val qrBitmap = qr
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "校园码",
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text("暂未获取校园码", fontSize = 12.sp, color = colors.onSurfaceVariant)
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
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("校园卡加载失败", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(message, fontSize = 13.sp, color = colors.error, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onRetry) { Text("重新登录", color = colors.primary) }
        }
    }
}

@Composable
private fun CampusLoginDialog(
    show: Boolean,
    loading: Boolean,
    captchaBase64: String?,
    token: Long,
    message: String?,
    controller: CampusCardController,
    colors: PageColors,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String) -> Unit,
    onRefreshCaptcha: () -> Unit,
) {
    var username by remember { mutableStateOf(controller.savedUsername()) }
    var password by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    val captchaImage = remember(captchaBase64, token) { decodeBase64(captchaBase64.orEmpty()) }

    AppDialog(
        show = show,
        title = "校园卡登录",
        summary = if (loading) null else message ?: "输入学号、密码与验证码",
        onDismissRequest = onDismiss,
    ) {
        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.primary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text("正在登录…", fontSize = 13.sp, color = colors.onSurfaceVariant)
            }
            AppDialogActions(
                confirmText = "关闭",
                onConfirm = onDismiss,
                onDismiss = null,
                topPadding = 2.dp,
            )
        } else {
            AppTextField(value = username, onValueChange = { username = it }, label = "学号")
            AppTextField(value = password, onValueChange = { password = it }, label = "密码", password = true)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppTextField(
                    value = captcha,
                    onValueChange = { captcha = it },
                    label = "验证码",
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(110.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceHigh)
                        .clickable(onClick = onRefreshCaptcha),
                    contentAlignment = Alignment.Center,
                ) {
                    if (captchaImage != null) {
                        Image(
                            bitmap = captchaImage,
                            contentDescription = "验证码",
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text("点击刷新", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
            AppDialogActions(
                confirmText = "登录",
                onConfirm = { onSubmit(username.trim(), password, captcha.trim()) },
                dismissText = "取消",
                onDismiss = onDismiss,
                confirmEnabled = username.isNotBlank() && password.isNotBlank() && captcha.isNotBlank(),
            )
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
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp,
    contentTopPadding: Dp = 0.dp,
) {
    val qr by rememberQrImage(data.qrImageBase64)
    val colorScheme = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .then(
                if (com.ovolife.app.ui.LocalUiMode.current == com.ovolife.app.ui.UiMode.Miuix) {
                    Modifier.scrollEdgeHaptic(scrollState)
                } else {
                    Modifier
                },
            )
            .verticalScroll(scrollState)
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
                    Text("校园卡余额", fontSize = 12.sp, color = colorScheme.onBackgroundVariant)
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
                        .size(240.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .padding(10.dp)
                        .then(if (data.refreshing) Modifier.blur(14.dp) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val qrBitmap = qr
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "校园码",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text("暂无校园码", fontSize = 12.sp, color = colorScheme.onBackgroundVariant)
                    }
                }
            }
        }
    }
}








@Composable
private fun CampusTopActions(
    state: CampusCardState,
    session: CampusCardSession,
    controller: CampusCardController,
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
                targetState = ready?.data?.refreshing == true,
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
                            contentDescription = "刷新",
                            onClick = { session.refreshData() },
                        )
                    }
                }
            }
            com.sztu.life.ui.KitTopBarIconButton(
                icon = Icons.Rounded.Logout,
                contentDescription = "退出登录",
                onClick = { showLogoutConfirm = true },
            )
        }
    }

    AppDialog(
        show = showLogoutConfirm,
        title = "退出校园卡登录",
        summary = "退出后可能需要重新输入学号和验证码",
        onDismissRequest = { showLogoutConfirm = false },
    ) {
        AppDialogActions(
            confirmText = "退出登录",
            onConfirm = {
                showLogoutConfirm = false
                controller.logout()
            },
            dismissText = "取消",
            onDismiss = { showLogoutConfirm = false },
        )
    }
}





private object QrImageCache {
    var key: String = ""
    var image: ImageBitmap? = null
}

@Composable
private fun rememberQrImage(base64: String) = produceState<ImageBitmap?>(
    initialValue = if (QrImageCache.key == base64) QrImageCache.image else null,
    base64,
) {
    if (value == null) {
        val decoded = withContext(Dispatchers.Default) { decodeBase64(base64) }
        QrImageCache.key = base64
        QrImageCache.image = decoded
        value = decoded
    }
}






















