package com.sztu.life.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.AppTextField
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ovolife.app.templateApp
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.component.material.SegmentedSwitchItem
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val REFRESH_DAYS = listOf(1, 3, 7, 14, 30)
private val REMINDER_MINUTES = listOf(5, 10, 15, 30)

/**
 * SztuLife rows appended to the UI Kit's own settings page — same cards and preference rows, no
 * extra section headings, so the page stays the built-in settings layout.
 */
@Composable
fun FeatureSettingsCardMiuix() {
    val services = templateApp.services
    val mainPagerState = com.ovolife.app.ui.LocalMainPagerState.current
    val features by services.featurePreferences.values.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var accountKind by remember { mutableStateOf<AccountKind?>(null) }
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by remember { mutableStateOf(false) }
    val colorScheme = MiuixTheme.colorScheme
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    Card(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth(),
    ) {
        SwitchPreference(
            title = "显示周末",
            summary = "在课表中显示周六、周日",
            startAction = {
                Icon(
                    Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            checked = features.showWeekends,
            onCheckedChange = { value -> services.featurePreferences.update { it.copy(showWeekends = value) } },
        )
        OverlayDropdownPreference(
            title = "自动刷新",
            summary = "定期检查课表变化",
            startAction = {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            items = REFRESH_DAYS.map { "$it 天" } + "不自动刷新",
            selectedIndex = REFRESH_DAYS.indexOf(features.autoRefreshDays)
                .let { if (it < 0) REFRESH_DAYS.size else it },
            onSelectedIndexChange = { index ->
                val days = if (index >= REFRESH_DAYS.size) 0 else REFRESH_DAYS[index]
                services.featurePreferences.update { it.copy(autoRefreshDays = days) }
                ReminderScheduler.reschedule(context)
                com.sztu.life.sync.TimetableSyncScheduler.reschedule(context, days)
            },
        )
        ArrowPreference(
            title = "第一周第一天",
            summary = features.semesterStart.ifBlank { "未设置" },
            startAction = {
                Icon(
                    Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            onClick = { showSemesterDialog = true },
        )
        SwitchPreference(
            title = "课程提醒",
            summary = "上课前发送本地通知",
            startAction = {
                Icon(
                    Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            checked = features.notificationsEnabled,
            onCheckedChange = { value ->
                if (
                    value &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                services.featurePreferences.update { it.copy(notificationsEnabled = value) }
                ReminderScheduler.reschedule(context)
            },
        )
        AnimatedVisibility(
            visible = features.notificationsEnabled,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
        ) {
            OverlayDropdownPreference(
                title = "提前提醒",
                summary = "上课前多久发送通知",
                startAction = {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = colorScheme.onBackground,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
                items = REMINDER_MINUTES.map { "$it 分钟" },
                selectedIndex = REMINDER_MINUTES.indexOf(features.reminderMinutes).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    services.featurePreferences.update { it.copy(reminderMinutes = REMINDER_MINUTES[index]) }
                    ReminderScheduler.reschedule(context)
                },
            )
        }
        ArrowPreference(
            title = AccountKind.TIMETABLE.label,
            summary = services.accounts.summary(AccountKind.TIMETABLE) ?: AccountKind.TIMETABLE.summary,
            startAction = {
                Icon(
                    Icons.Rounded.School,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            onClick = {
                templateApp.services.timetableLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(0) }
            },
        )
        ArrowPreference(
            title = AccountKind.CAMPUS_CARD.label,
            summary = services.accounts.summary(AccountKind.CAMPUS_CARD) ?: AccountKind.CAMPUS_CARD.summary,
            startAction = {
                Icon(
                    Icons.Rounded.CreditCard,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            onClick = { templateApp.services.campusLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(1) } },
        )
        ArrowPreference(
            title = "清除课表",
            summary = "删除本机保存的课表数据",
            startAction = {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            onClick = { clearConfirm = true },
        )
    }

    if (showSemesterDialog) {
        SemesterStartDialog(
            current = features.semesterStart,
            dark = colorScheme.background.luminance() < 0.5f,
            onDismiss = { showSemesterDialog = false },
            onSave = { value ->
                services.featurePreferences.update { it.copy(semesterStart = value) }
                showSemesterDialog = false
            },
        )
    }

    accountKind?.let { kind ->
        AccountDialog(
            kind = kind,
            store = services.accounts,
            onDismiss = { accountKind = null },
            onSaved = { accountKind = null },
        )
    }
    if (clearConfirm) {
        ConfirmDialog(
            title = "清除课表",
            message = "将删除本机保存的课表数据，此操作不可撤销。",
            onDismiss = { clearConfirm = false },
            onConfirm = {
                scope.launch {
                    services.timetableStore.clear()
                    clearConfirm = false
                }
            },
        )
    }
}

@Composable
fun FeatureSettingsColumnMaterial() {
    val services = templateApp.services
    val mainPagerState = com.ovolife.app.ui.LocalMainPagerState.current
    val features by services.featurePreferences.values.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var accountKind by remember { mutableStateOf<AccountKind?>(null) }
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = buildList {
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "显示周末",
                    summary = "在课表中显示周六、周日",
                    checked = features.showWeekends,
                    onCheckedChange = { value -> services.featurePreferences.update { it.copy(showWeekends = value) } },
                )
            }
            add {
                SegmentedDropdownItem(
                    icon = Icons.Rounded.Refresh,
                    title = "自动刷新",
                    summary = "定期检查课表变化",
                    items = REFRESH_DAYS.map { "$it 天" } + "不自动刷新",
                    selectedIndex = REFRESH_DAYS.indexOf(features.autoRefreshDays)
                        .let { if (it < 0) REFRESH_DAYS.size else it },
                    onItemSelected = { index ->
                        val days = if (index >= REFRESH_DAYS.size) 0 else REFRESH_DAYS[index]
                        services.featurePreferences.update { it.copy(autoRefreshDays = days) }
                        com.sztu.life.sync.TimetableSyncScheduler.reschedule(context, days)
                    },
                )
            }
            add {
                SegmentedListItem(
                    onClick = { showSemesterDialog = true },
                    headlineContent = { Text("第一周第一天") },
                    supportingContent = { Text(features.semesterStart.ifBlank { "未设置" }) },
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null) },
                )
            }
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "课程提醒",
                    summary = "上课前发送本地通知",
                    checked = features.notificationsEnabled,
                    onCheckedChange = { value ->
                        services.featurePreferences.update { it.copy(notificationsEnabled = value) }
                        ReminderScheduler.reschedule(context)
                    },
                )
            }
            add {
                AnimatedVisibility(
                    visible = features.notificationsEnabled,
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
                ) {
                    SegmentedDropdownItem(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "提前提醒",
                    summary = "上课前多久发送通知",
                    items = REMINDER_MINUTES.map { "$it 分钟" },
                    selectedIndex = REMINDER_MINUTES.indexOf(features.reminderMinutes).coerceAtLeast(0),
                    onItemSelected = { index ->
                        services.featurePreferences.update { it.copy(reminderMinutes = REMINDER_MINUTES[index]) }
                        ReminderScheduler.reschedule(context)
                    },
                )
                }
            }
            add {
                SegmentedListItem(
                    onClick = {
                templateApp.services.timetableLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(0) }
            },
                    headlineContent = { Text(AccountKind.TIMETABLE.label) },
                    supportingContent = {
                        Text(services.accounts.summary(AccountKind.TIMETABLE) ?: AccountKind.TIMETABLE.summary)
                    },
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.School, null) },
                )
            }
            add {
                SegmentedListItem(
                    onClick = { templateApp.services.campusLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(1) } },
                    headlineContent = { Text(AccountKind.CAMPUS_CARD.label) },
                    supportingContent = {
                        Text(services.accounts.summary(AccountKind.CAMPUS_CARD) ?: AccountKind.CAMPUS_CARD.summary)
                    },
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.CreditCard, null) },
                )
            }
            add {
                SegmentedListItem(
                    onClick = { clearConfirm = true },
                    headlineContent = { Text("清除课表") },
                    supportingContent = { Text("删除本机保存的课表数据") },
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.Delete, null) },
                )
            }
        },
    )

    if (showSemesterDialog) {
        SemesterStartDialog(
            current = features.semesterStart,
            dark = androidx.compose.material3.MaterialTheme.colorScheme.surface.luminance() < 0.5f,
            onDismiss = { showSemesterDialog = false },
            onSave = { value ->
                services.featurePreferences.update { it.copy(semesterStart = value) }
                showSemesterDialog = false
            },
        )
    }

    accountKind?.let { kind ->
        AccountDialog(
            kind = kind,
            store = services.accounts,
            onDismiss = { accountKind = null },
            onSaved = { accountKind = null },
        )
    }
    if (clearConfirm) {
        ConfirmDialog(
            title = "清除课表",
            message = "将删除本机保存的课表数据，此操作不可撤销。",
            onDismiss = { clearConfirm = false },
            onConfirm = {
                scope.launch {
                    services.timetableStore.clear()
                    clearConfirm = false
                }
            },
        )
    }
}

@Composable
private fun AccountDialog(
    kind: AccountKind,
    store: SecureAccountStore,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val existing = remember(kind) { store.load(kind) }
    var username by remember(kind) { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember(kind) { mutableStateOf("") }

    AppDialog(
        show = true,
        title = kind.label,
        summary = "密码使用 Android Keystore 加密后保存在本机",
        onDismissRequest = onDismiss,
    ) {
        AppTextField(value = username, onValueChange = { username = it }, label = "学号 / 用户名")
        AppTextField(
            value = password,
            onValueChange = { password = it },
            label = if (existing != null) "新密码（留空不修改）" else "密码",
            password = true,
        )
        if (existing != null) {
            androidx.compose.material3.TextButton(
                onClick = {
                    store.clear(kind)
                    onSaved()
                },
            ) {
                androidx.compose.material3.Text(
                    text = "删除账号",
                    color = MiuixTheme.colorScheme.error,
                )
            }
        }
        AppDialogActions(
            confirmText = "保存",
            onConfirm = {
                val finalPassword = password.ifBlank { existing?.password.orEmpty() }
                if (username.isNotBlank() && finalPassword.isNotBlank()) {
                    store.save(kind, username.trim(), finalPassword)
                }
                onSaved()
            },
            dismissText = "取消",
            onDismiss = onDismiss,
            confirmEnabled = username.isNotBlank(),
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppDialog(
        show = true,
        title = title,
        summary = message,
        onDismissRequest = onDismiss,
    ) {
        AppDialogActions(
            confirmText = "清除",
            onConfirm = onConfirm,
            dismissText = "取消",
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun SemesterStartDialog(
    current: String,
    dark: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val initial = com.sztu.life.timetable.domain.WeekMath.parseDate(current)
        ?: com.sztu.life.timetable.domain.WeekMath.today()
    val initialMillis = kotlinx.datetime.LocalDate(initial.year, initial.monthNumber, initial.dayOfMonth)
        .atStartOfDayIn(kotlinx.datetime.TimeZone.UTC)
        .toEpochMilliseconds()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    androidx.compose.material3.MaterialTheme(
        colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme(),
    ) {
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val date = kotlinx.datetime.Instant.fromEpochMilliseconds(millis)
                            .toLocalDateTime(kotlinx.datetime.TimeZone.UTC)
                            .date
                        onSave(date.toString())
                    }
                },
            ) { androidx.compose.material3.Text("保存") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { androidx.compose.material3.Text("取消") }
        },
    ) {
        DatePicker(state = state)
    }
    }
}













