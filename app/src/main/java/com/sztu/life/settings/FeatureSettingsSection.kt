package com.sztu.life.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.sztu.life.SztuServices
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.component.material.SegmentedSwitchItem
import com.sztu.life.account.AccountKind
import com.sztu.life.notification.ReminderAlarmPolicy
import com.sztu.life.notification.ReminderScheduler
import com.sztu.life.session.SessionKind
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
 * Shared notification toggle for both Miuix and Material: the preference only becomes true after
 * POST_NOTIFICATIONS is actually granted (Android 13+).
 */
private data class ExactAlarmPermissionUiState(
    val needsPermission: Boolean,
    val request: () -> Unit,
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
        if (needsPermission) {
            runCatching { launcher.launch(ReminderAlarmPolicy.requestIntent(context)) }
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
            ReminderScheduler.reschedule(context)
            exactAlarm.request()
        }
        pendingEnable = false
    }
    return { value ->
        if (!value) {
            services.featurePreferences.update { it.copy(notificationsEnabled = false) }
            ReminderScheduler.reschedule(context)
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
                ReminderScheduler.reschedule(context)
                exactAlarm.request()
            }
        }
    }
}

@Composable
private fun sessionSummary(services: SztuServices, kind: AccountKind, session: SessionKind): String {
    if (services.sessions.has(session)) return stringResource(R.string.settings_session_active)
    services.accounts.username(kind)?.let { username ->
        return stringResource(R.string.account_saved_summary, username)
    }
    return stringResource(
        when (kind) {
            AccountKind.TIMETABLE -> R.string.account_timetable_summary
            AccountKind.CAMPUS_CARD -> R.string.account_campus_card_summary
        },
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
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by remember { mutableStateOf(false) }
    val colorScheme = MiuixTheme.colorScheme
    val toggleNotifications = rememberNotificationsToggle()
    val exactAlarm = rememberExactAlarmPermissionState()
    val refreshDayLabels = REFRESH_DAYS.map { stringResource(R.string.settings_auto_refresh_days, it) } +
        stringResource(R.string.settings_auto_refresh_never)
    val reminderMinuteLabels = REMINDER_MINUTES.map { stringResource(R.string.settings_reminder_minutes, it) }

    Card(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth(),
    ) {
        SwitchPreference(
            title = stringResource(R.string.settings_show_weekends),
            summary = stringResource(R.string.settings_show_weekends_summary),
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
            title = stringResource(R.string.settings_auto_refresh),
            summary = stringResource(R.string.settings_auto_refresh_summary),
            startAction = {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            items = refreshDayLabels,
            selectedIndex = REFRESH_DAYS.indexOf(features.autoRefreshDays)
                .let { if (it < 0) REFRESH_DAYS.size else it },
            onSelectedIndexChange = { index ->
                val days = if (index >= REFRESH_DAYS.size) 0 else REFRESH_DAYS[index]
                services.featurePreferences.update { it.copy(autoRefreshDays = days) }
                com.sztu.life.sync.TimetableSyncScheduler.reschedule(context, days)
            },
        )
        SwitchPreference(
            title = stringResource(R.string.settings_class_reminders),
            summary = stringResource(R.string.settings_class_reminders_summary),
            startAction = {
                Icon(
                    Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            checked = features.notificationsEnabled,
            onCheckedChange = { value -> toggleNotifications(value) },
        )
        AnimatedVisibility(
            visible = features.notificationsEnabled,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
        ) {
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_reminder_lead_time),
                summary = stringResource(R.string.settings_reminder_lead_time_summary),
                startAction = {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = colorScheme.onBackground,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
                items = reminderMinuteLabels,
                selectedIndex = REMINDER_MINUTES.indexOf(features.reminderMinutes).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    services.featurePreferences.update { it.copy(reminderMinutes = REMINDER_MINUTES[index]) }
                    ReminderScheduler.reschedule(context)
                },
            )
        }
        AnimatedVisibility(
            visible = features.notificationsEnabled,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
        ) {
            ArrowPreference(
                title = stringResource(R.string.settings_exact_alarm_title),
                summary = stringResource(
                    if (exactAlarm.needsPermission) {
                        R.string.settings_exact_alarm_denied
                    } else {
                        R.string.settings_exact_alarm_granted
                    },
                ),
                startAction = {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = colorScheme.onBackground,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
                onClick = { exactAlarm.request() },
            )
        }
        ArrowPreference(
            title = accountLabel(AccountKind.TIMETABLE),
            summary = sessionSummary(services, AccountKind.TIMETABLE, SessionKind.TIMETABLE),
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
            title = accountLabel(AccountKind.CAMPUS_CARD),
            summary = sessionSummary(services, AccountKind.CAMPUS_CARD, SessionKind.CAMPUS_CARD),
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
            title = stringResource(R.string.settings_semester_start),
            summary = features.semesterStart.ifBlank { stringResource(R.string.settings_semester_start_unset) } +
                "\n" + stringResource(R.string.settings_semester_start_hint),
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
        ArrowPreference(
            title = stringResource(R.string.settings_clear_timetable),
            summary = stringResource(R.string.settings_clear_timetable_summary),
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
                ReminderScheduler.reschedule(context)
                showSemesterDialog = false
            },
        )
    }

    if (clearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.settings_clear_timetable),
            message = stringResource(R.string.settings_clear_timetable_confirm_message),
            onDismiss = { clearConfirm = false },
            onConfirm = {
                services.clearTimetableData()
                clearConfirm = false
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
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by remember { mutableStateOf(false) }
    val toggleNotifications = rememberNotificationsToggle()
    val exactAlarm = rememberExactAlarmPermissionState()
    val refreshDayLabels = REFRESH_DAYS.map { stringResource(R.string.settings_auto_refresh_days, it) } +
        stringResource(R.string.settings_auto_refresh_never)
    val reminderMinuteLabels = REMINDER_MINUTES.map { stringResource(R.string.settings_reminder_minutes, it) }

    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = buildList {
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
                        com.sztu.life.sync.TimetableSyncScheduler.reschedule(context, days)
                    },
                )
            }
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
                        ReminderScheduler.reschedule(context)
                    },
                )
                }
            }
            add {
                AnimatedVisibility(
                    visible = features.notificationsEnabled,
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
                ) {
                    SegmentedListItem(
                        onClick = { exactAlarm.request() },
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
            }
            add {
                SegmentedListItem(
                    onClick = {
                templateApp.services.timetableLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(0) }
            },
                    headlineContent = { Text(accountLabel(AccountKind.TIMETABLE)) },
                    supportingContent = {
                        Text(sessionSummary(services, AccountKind.TIMETABLE, SessionKind.TIMETABLE))
                    },
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.School, null) },
                )
            }
            add {
                SegmentedListItem(
                    onClick = { templateApp.services.campusLoginTrigger.value++
                scope.launch { mainPagerState.animateToPage(1) } },
                    headlineContent = { Text(accountLabel(AccountKind.CAMPUS_CARD)) },
                    supportingContent = {
                        Text(sessionSummary(services, AccountKind.CAMPUS_CARD, SessionKind.CAMPUS_CARD))
                    },
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.CreditCard, null) },
                )
            }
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
                    leadingContent = { androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null) },
                )
            }
            add {
                SegmentedListItem(
                    onClick = { clearConfirm = true },
                    headlineContent = { Text(stringResource(R.string.settings_clear_timetable)) },
                    supportingContent = { Text(stringResource(R.string.settings_clear_timetable_summary)) },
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
                ReminderScheduler.reschedule(context)
                showSemesterDialog = false
            },
        )
    }

    if (clearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.settings_clear_timetable),
            message = stringResource(R.string.settings_clear_timetable_confirm_message),
            onDismiss = { clearConfirm = false },
            onConfirm = {
                services.clearTimetableData()
                clearConfirm = false
            },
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
            confirmText = stringResource(R.string.settings_clear_timetable_confirm),
            onConfirm = onConfirm,
            dismissText = stringResource(R.string.dialog_cancel),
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
            ) { androidx.compose.material3.Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { androidx.compose.material3.Text(stringResource(R.string.dialog_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
    }
}















