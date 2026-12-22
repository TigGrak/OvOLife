package com.sztu.life.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.sztu.life.SztuServices
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.component.material.SegmentedSwitchItem
import com.sztu.life.account.AccountKind
import com.sztu.life.notification.ReminderAlarmPolicy
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.session.SessionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import androidx.compose.material3.Icon
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

private suspend fun forgetTimetableLogin(services: SztuServices, context: android.content.Context) {
    val cleared = withContext(Dispatchers.IO) { services.timetableCredential.clear() }
    if (!cleared) Toast.makeText(context, R.string.login_forget_failed, Toast.LENGTH_SHORT).show()
}

private val REFRESH_DAYS = listOf(1, 3, 7, 14, 30)
private val REMINDER_MINUTES = listOf(5, 10, 15, 30)

private data class ExactAlarmPermissionUiState(
    val needsPermission: Boolean,
    val openSettings: () -> Unit,
)

@Composable
private fun rememberExactAlarmPermissionState(): ExactAlarmPermissionUiState {
    val context = LocalContext.current
    var canExact by remember { mutableStateOf(ReminderAlarmPolicy.canScheduleExact(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        canExact = ReminderAlarmPolicy.canScheduleExact(context)
        ReminderScheduler.reschedule(context)
    }
    LifecycleResumeEffect(Unit) {
        canExact = ReminderAlarmPolicy.canScheduleExact(context)
        onPauseOrDispose { }
    }
    val needsPermission = ReminderAlarmPolicy.requiresExactAlarmPermission(Build.VERSION.SDK_INT) && !canExact
    return ExactAlarmPermissionUiState(needsPermission) {
        if (!ReminderAlarmPolicy.openExactAlarmSettings(context) { launcher.launch(it) }) {
            Toast.makeText(context, R.string.settings_exact_alarm_settings_unavailable, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun rememberNotificationsToggle(): (Boolean) -> Unit {
    val services = templateApp.services
    val context = LocalContext.current
    val exactAlarm = rememberExactAlarmPermissionState()
    var pendingEnable by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && pendingEnable) {
            services.featurePreferences.update { it.copy(notificationsEnabled = true) }
            if (exactAlarm.needsPermission) exactAlarm.openSettings()
        }
        pendingEnable = false
    }
    return { value ->
        if (!value) {
            services.featurePreferences.update { it.copy(notificationsEnabled = false) }
        } else {
            val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            if (needsPermission) {
                pendingEnable = true
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                services.featurePreferences.update { it.copy(notificationsEnabled = true) }
                if (exactAlarm.needsPermission) exactAlarm.openSettings()
            }
        }
    }
}

@Composable
private fun sessionSummary(services: SztuServices, kind: AccountKind, session: SessionKind): String {
    val status by produceState<Pair<Boolean, String?>>(false to null, services, kind, session) {
        services.sessions.observePresence(session).collect { active ->
            val username = if (!active && kind == AccountKind.CAMPUS_CARD) {
                withContext(Dispatchers.IO) { services.accounts.username(kind) }
            } else null
            value = active to username
        }
    }
    if (status.first) return stringResource(R.string.settings_session_active)
    status.second?.let { return stringResource(R.string.account_saved_summary, it) }
    return stringResource(
        when (kind) {
            AccountKind.TIMETABLE -> R.string.account_timetable_summary
            AccountKind.CAMPUS_CARD -> R.string.account_campus_card_summary
        },
    )
}

@Composable
private fun timetableSessionSummary(services: SztuServices, autoRefreshEnabled: Boolean): String {
    val loginRequired by services.timetableLoginRequired.collectAsState()
    if (!loginRequired) {
        return sessionSummary(services, AccountKind.TIMETABLE, SessionKind.TIMETABLE)
    }
    return stringResource(
        if (autoRefreshEnabled) R.string.settings_timetable_auto_refresh_paused
        else R.string.settings_timetable_relogin_needed,
    )
}

@Composable
private fun accountLabel(kind: AccountKind): String = stringResource(
    when (kind) {
        AccountKind.TIMETABLE -> R.string.account_timetable_label
        AccountKind.CAMPUS_CARD -> R.string.account_campus_card_label
    },
)

/**
 * SztuLife rows appended to the UI Kit's own settings page — same cards and preference rows, no
 * extra section headings, so the page stays the built-in settings layout.
 */
@Composable
fun FeatureSettingsCardMiuix() {
    val services = templateApp.services
    val mainPagerState = com.ovolife.app.ui.LocalMainPagerState.current
    val features by services.featurePreferences.values.collectAsState()
    val rememberedTimetable by services.timetableCredential.remembered.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by rememberSaveable { mutableStateOf(false) }
    val toggleNotifications = rememberNotificationsToggle()
    val exactAlarm = rememberExactAlarmPermissionState()
    val refreshDayLabels = REFRESH_DAYS.map { stringResource(R.string.settings_auto_refresh_days, it) } +
        stringResource(R.string.settings_auto_refresh_never)
    val reminderMinuteLabels = REMINDER_MINUTES.map { stringResource(R.string.settings_reminder_minutes, it) }

    val logout = campusLogoutAction(services)

    Spacer(Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = stringResource(R.string.settings_semester_start),
            summary = features.semesterStart.ifBlank { stringResource(R.string.settings_semester_start_unset) } +
                "\n" + stringResource(R.string.settings_semester_start_hint),
            onClick = { showSemesterDialog = true },
        )
        SwitchPreference(
            title = stringResource(R.string.settings_show_weekends),
            summary = stringResource(R.string.settings_show_weekends_summary),
            checked = features.showWeekends,
            onCheckedChange = { value -> services.featurePreferences.update { it.copy(showWeekends = value) } },
        )
        GlassDropdownPreference(
            backdrop = LocalPageBackdrop.current,
            title = stringResource(R.string.settings_auto_refresh),
            summary = stringResource(R.string.settings_auto_refresh_summary),
            items = refreshDayLabels,
            selectedIndex = REFRESH_DAYS.indexOf(features.autoRefreshDays)
                .let { if (it < 0) REFRESH_DAYS.size else it },
            onSelectedIndexChange = { index ->
                val days = if (index >= REFRESH_DAYS.size) 0 else REFRESH_DAYS[index]
                services.featurePreferences.update { it.copy(autoRefreshDays = days) }
                com.sztu.life.sync.TimetableSyncScheduler.reschedule(context, if (services.consent.state.value.accepted) days else 0)
            },
        )
        WidgetAutoRevertMiuix()
        ArrowPreference(
            title = stringResource(R.string.timetable_refresh_action),
            onClick = {
                services.timetableRefreshTrigger.value = true
                scope.launch { mainPagerState.animateToPage(0) }
            },
        )
    }

    Spacer(Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        SwitchPreference(
            title = stringResource(R.string.settings_class_reminders),
            summary = stringResource(R.string.settings_class_reminders_summary),
            checked = features.notificationsEnabled,
            onCheckedChange = { value -> toggleNotifications(value) },
        )
        AnimatedVisibility(
            visible = features.notificationsEnabled,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
        ) {
            GlassDropdownPreference(
                backdrop = LocalPageBackdrop.current,
                title = stringResource(R.string.settings_reminder_lead_time),
                summary = stringResource(R.string.settings_reminder_lead_time_summary),
                items = reminderMinuteLabels,
                selectedIndex = REMINDER_MINUTES.indexOf(features.reminderMinutes).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    services.featurePreferences.update { it.copy(reminderMinutes = REMINDER_MINUTES[index]) }
                },
            )
        }
        // The timetable widget uses exact alarms even with class reminders disabled.
        if (ReminderAlarmPolicy.requiresExactAlarmPermission(Build.VERSION.SDK_INT)) {
            ArrowPreference(
                title = stringResource(R.string.settings_exact_alarm_title),
                summary = stringResource(
                    if (exactAlarm.needsPermission) {
                        R.string.settings_exact_alarm_denied
                    } else {
                        R.string.settings_exact_alarm_granted
                    },
                ),
                onClick = exactAlarm.openSettings,
            )
        }
    }

    Spacer(Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = accountLabel(AccountKind.TIMETABLE),
            summary = timetableSessionSummary(services, features.autoRefreshDays > 0),
            onClick = {
                templateApp.services.timetableLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(0) }
            },
        )
        if (rememberedTimetable) {
            ArrowPreference(
                title = stringResource(R.string.settings_forget_timetable_login),
                summary = stringResource(R.string.settings_forget_timetable_login_summary),
                onClick = {
                    scope.launch { forgetTimetableLogin(services, context) }
                },
            )
        }
        ArrowPreference(
            title = accountLabel(AccountKind.CAMPUS_CARD),
            summary = sessionSummary(services, AccountKind.CAMPUS_CARD, SessionKind.CAMPUS_CARD),
            onClick = {
                services.campusLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(1) }
            },
        )
        if (logout != null) {
            ArrowPreference(
                title = stringResource(R.string.campus_logout_title),
                onClick = logout,
            )
        }
        ArrowPreference(
            title = stringResource(R.string.settings_clear_timetable),
            summary = stringResource(R.string.settings_clear_timetable_summary),
            onClick = { clearConfirm = true },
        )
    }

    SemesterStartDialog(
        show = showSemesterDialog,
        current = features.semesterStart,
        onDismiss = { showSemesterDialog = false },
        onSave = { value ->
            services.featurePreferences.update { it.copy(semesterStart = value) }
            showSemesterDialog = false
        },
    )

    ConfirmDialog(
        show = clearConfirm,
        title = stringResource(R.string.settings_clear_timetable),
        message = stringResource(R.string.settings_clear_timetable_confirm_message),
        onDismiss = { clearConfirm = false },
        onConfirm = {
            services.clearTimetableData()
            clearConfirm = false
        },
    )
}

@Composable
fun FeatureSettingsColumnMaterial() {
    val services = templateApp.services
    val mainPagerState = com.ovolife.app.ui.LocalMainPagerState.current
    val features by services.featurePreferences.values.collectAsState()
    val rememberedTimetable by services.timetableCredential.remembered.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by rememberSaveable { mutableStateOf(false) }
    val toggleNotifications = rememberNotificationsToggle()
    val exactAlarm = rememberExactAlarmPermissionState()
    val refreshDayLabels = REFRESH_DAYS.map { stringResource(R.string.settings_auto_refresh_days, it) } +
        stringResource(R.string.settings_auto_refresh_never)
    val reminderMinuteLabels = REMINDER_MINUTES.map { stringResource(R.string.settings_reminder_minutes, it) }

    val logout = campusLogoutAction(services)

    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = buildList {
            add {
                SegmentedListItem(
                    onClick = { showSemesterDialog = true },
                    headlineContent = { Text(stringResource(R.string.settings_semester_start)) },
                    supportingContent = {
                        Text(
                            features.semesterStart.ifBlank { stringResource(R.string.settings_semester_start_unset) } +
                                "\n" + stringResource(R.string.settings_semester_start_hint),
                        )
                    },
                    leadingContent = { Icon(Icons.Rounded.CalendarMonth, null) },
                )
            }
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.CalendarMonth,
                    title = stringResource(R.string.settings_show_weekends),
                    summary = stringResource(R.string.settings_show_weekends_summary),
                    checked = features.showWeekends,
                    onCheckedChange = { value -> services.featurePreferences.update { it.copy(showWeekends = value) } },
                )
            }
            add {
                SegmentedDropdownItem(
                    icon = Icons.Rounded.Refresh,
                    title = stringResource(R.string.settings_auto_refresh),
                    summary = stringResource(R.string.settings_auto_refresh_summary),
                    items = refreshDayLabels,
                    selectedIndex = REFRESH_DAYS.indexOf(features.autoRefreshDays)
                        .let { if (it < 0) REFRESH_DAYS.size else it },
                    onItemSelected = { index ->
                        val days = if (index >= REFRESH_DAYS.size) 0 else REFRESH_DAYS[index]
                        services.featurePreferences.update { it.copy(autoRefreshDays = days) }
                        com.sztu.life.sync.TimetableSyncScheduler.reschedule(context, if (services.consent.state.value.accepted) days else 0)
                    },
                )
            }
            add { WidgetAutoRevertMaterial() }
            add {
                SegmentedListItem(
                    onClick = {
                        services.timetableRefreshTrigger.value = true
                        scope.launch { mainPagerState.animateToPage(0) }
                    },
                    headlineContent = { Text(stringResource(R.string.timetable_refresh_action)) },
                    leadingContent = { Icon(Icons.Rounded.Refresh, null) },
                )
            }
        },
    )

    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = buildList {
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.settings_class_reminders),
                    summary = stringResource(R.string.settings_class_reminders_summary),
                    checked = features.notificationsEnabled,
                    onCheckedChange = { value -> toggleNotifications(value) },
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
                    title = stringResource(R.string.settings_reminder_lead_time),
                    summary = stringResource(R.string.settings_reminder_lead_time_summary),
                    items = reminderMinuteLabels,
                    selectedIndex = REMINDER_MINUTES.indexOf(features.reminderMinutes).coerceAtLeast(0),
                    onItemSelected = { index ->
                        services.featurePreferences.update { it.copy(reminderMinutes = REMINDER_MINUTES[index]) }
                    },
                )
                }
            }
            if (ReminderAlarmPolicy.requiresExactAlarmPermission(Build.VERSION.SDK_INT)) add {
                SegmentedListItem(
                    onClick = exactAlarm.openSettings,
                    headlineContent = { Text(stringResource(R.string.settings_exact_alarm_title)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                if (exactAlarm.needsPermission) {
                                    R.string.settings_exact_alarm_denied
                                } else {
                                    R.string.settings_exact_alarm_granted
                                },
                            ),
                        )
                    },
                    leadingContent = { Icon(Icons.Rounded.NotificationsActive, null) },
                )
            }
        },
    )

    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = buildList {
            add {
                SegmentedListItem(
                    onClick = {
                        services.timetableLoginTrigger.value++
                        scope.launch { mainPagerState.animateToPage(0) }
                    },
                    headlineContent = { Text(accountLabel(AccountKind.TIMETABLE)) },
                    supportingContent = {
                        Text(timetableSessionSummary(services, features.autoRefreshDays > 0))
                    },
                    leadingContent = { Icon(Icons.Rounded.School, null) },
                )
            }
            if (rememberedTimetable) add {
                SegmentedListItem(
                    onClick = { scope.launch { forgetTimetableLogin(services, context) } },
                    headlineContent = { Text(stringResource(R.string.settings_forget_timetable_login)) },
                    supportingContent = { Text(stringResource(R.string.settings_forget_timetable_login_summary)) },
                )
            }
            add {
                SegmentedListItem(
                    onClick = {
                        services.campusLoginTrigger.value++
                        scope.launch { mainPagerState.animateToPage(1) }
                    },
                    headlineContent = { Text(accountLabel(AccountKind.CAMPUS_CARD)) },
                    supportingContent = {
                        Text(sessionSummary(services, AccountKind.CAMPUS_CARD, SessionKind.CAMPUS_CARD))
                    },
                    leadingContent = { Icon(Icons.Rounded.CreditCard, null) },
                )
            }
            if (logout != null) add {
                SegmentedListItem(
                    onClick = logout,
                    headlineContent = { Text(stringResource(R.string.campus_logout_title)) },
                    leadingContent = { Icon(Icons.Rounded.Logout, null) },
                )
            }
            add {
                SegmentedListItem(
                    onClick = { clearConfirm = true },
                    headlineContent = { Text(stringResource(R.string.settings_clear_timetable)) },
                    supportingContent = { Text(stringResource(R.string.settings_clear_timetable_summary)) },
                    leadingContent = { Icon(Icons.Rounded.Delete, null) },
                )
            }
        },
    )


    SemesterStartDialog(
        show = showSemesterDialog,
        current = features.semesterStart,
        onDismiss = { showSemesterDialog = false },
        onSave = { value ->
            services.featurePreferences.update { it.copy(semesterStart = value) }
            showSemesterDialog = false
        },
    )

    ConfirmDialog(
        show = clearConfirm,
        title = stringResource(R.string.settings_clear_timetable),
        message = stringResource(R.string.settings_clear_timetable_confirm_message),
        onDismiss = { clearConfirm = false },
        onConfirm = {
            services.clearTimetableData()
            clearConfirm = false
        },
    )
}

@Composable
private fun ConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppDialog(
        show = show,
        title = title,
        summary = message,
        onDismissRequest = onDismiss,
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.settings_clear_timetable_confirm),
            onConfirm = onConfirm,
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun campusLogoutAction(services: SztuServices): (() -> Unit)? {
    val active by remember(services) {
        services.sessions.observePresence(SessionKind.CAMPUS_CARD)
    }.collectAsState(initial = false)
    var confirm by remember(active) { mutableStateOf(false) }
    AppDialog(
        show = confirm,
        title = stringResource(R.string.campus_logout_title),
        summary = stringResource(R.string.campus_logout_summary_optional),
        onDismissRequest = { confirm = false },
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.campus_logout_confirm),
            onConfirm = {
                confirm = false
                services.campusCard.logout()
            },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = { confirm = false },
        )
    }
    return if (active) ({ confirm = true }) else null
}
