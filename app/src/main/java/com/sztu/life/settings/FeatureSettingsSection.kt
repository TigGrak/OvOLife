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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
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
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.sztu.life.SztuServices
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedItem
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

private val REFRESH_DAYS = listOf(1, 3, 7, 14, 30)
private val REMINDER_MINUTES = listOf(5, 10, 15, 20, 25, 30)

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

/**
 * SztuLife rows appended to the UI Kit's own settings page — same cards and preference rows, no
 * extra section headings, so the page stays the built-in settings layout.
 */
@Composable
fun FeatureSettingsCardMiuix() {
    val services = templateApp.services
    val mainPagerState = com.ovolife.app.ui.LocalMainPagerState.current
    val features by services.featurePreferences.values.collectAsState()
    val timetable by services.timetableStore.timetable.collectAsState()
    val semesterStart = features.semesterStartFor(timetable)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by rememberSaveable { mutableStateOf(false) }
    val toggleNotifications = rememberNotificationsToggle()
    val exactAlarm = rememberExactAlarmPermissionState()
    val refreshDayLabels = REFRESH_DAYS.map { stringResource(R.string.settings_auto_refresh_days, it) } +
        stringResource(R.string.settings_auto_refresh_never)
    val reminderMinuteLabels = REMINDER_MINUTES.map { stringResource(R.string.settings_reminder_minutes, it) }

    Spacer(Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = stringResource(R.string.settings_semester_start),
            summary = semesterStart.ifBlank { stringResource(R.string.settings_semester_start_unset) } +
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
    AccountSettingsRows(services, { clearConfirm = true })
    Spacer(Modifier.height(12.dp))
    AcademicSettingsCard()

    SemesterStartDialog(
        show = showSemesterDialog,
        current = semesterStart,
        onDismiss = { showSemesterDialog = false },
        onSave = { value ->
            services.featurePreferences.update { it.copy(semesterStart = value, legacySemesterStart = "") }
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
    val timetable by services.timetableStore.timetable.collectAsState()
    val semesterStart = features.semesterStartFor(timetable)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var clearConfirm by remember { mutableStateOf(false) }
    var showSemesterDialog by rememberSaveable { mutableStateOf(false) }
    val toggleNotifications = rememberNotificationsToggle()
    val exactAlarm = rememberExactAlarmPermissionState()
    val refreshDayLabels = REFRESH_DAYS.map { stringResource(R.string.settings_auto_refresh_days, it) } +
        stringResource(R.string.settings_auto_refresh_never)
    val reminderMinuteLabels = REMINDER_MINUTES.map { stringResource(R.string.settings_reminder_minutes, it) }

    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = buildList {
            add {
                SegmentedListItem(
                    onClick = { showSemesterDialog = true },
                    headlineContent = { Text(stringResource(R.string.settings_semester_start)) },
                    supportingContent = {
                        Text(
                            semesterStart.ifBlank { stringResource(R.string.settings_semester_start_unset) } +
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

    AccountSettingsRows(services, { clearConfirm = true })
    AcademicSettingsCard()

    SemesterStartDialog(
        show = showSemesterDialog,
        current = semesterStart,
        onDismiss = { showSemesterDialog = false },
        onSave = { value ->
            services.featurePreferences.update { it.copy(semesterStart = value, legacySemesterStart = "") }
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
private fun AcademicSettingsCard() {
    val nav = LocalNavigator.current
    val entries = listOf(R.string.training_plan_title to Route.TrainingPlan, R.string.study_progress_title to Route.StudyProgress)
    if (LocalUiMode.current == UiMode.Miuix) {
        Card(modifier = Modifier.fillMaxWidth()) {
            entries.forEach { (label, route) ->
                ArrowPreference(title = stringResource(label), onClick = { nav.push(route) })
            }
        }
    } else {
        SegmentedColumn(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), content = entries.map { (label, route) ->
            @Composable {
                SegmentedListItem(
                    onClick = { nav.push(route) },
                    headlineContent = { Text(stringResource(label)) },
                    leadingContent = {
                        Icon(if (route == Route.TrainingPlan) Icons.Rounded.CalendarMonth else Icons.Rounded.Dashboard, null)
                    },
                )
            }
        })
    }
}

private data class AccountSettingsRow(
    val title: Int,
    val summary: String?,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val visible: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun AccountSettingsRows(services: SztuServices, onClearTimetable: () -> Unit) {
    val pager = com.ovolife.app.ui.LocalMainPagerState.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val features by services.featurePreferences.values.collectAsState()
    val loginRequired by services.timetableLoginRequired.collectAsState()
    val openAcademicSignIn = com.sztu.life.login.LocalAcademicSignIn.current
    val timetablePresent by remember(services) {
        services.sessions.observePresence(SessionKind.TIMETABLE)
    }.collectAsState(initial = null)
    val campusPresent by remember(services) {
        services.sessions.observePresence(SessionKind.CAMPUS_CARD)
    }.collectAsState(initial = null)
    val rememberedTimetable by services.timetableCredential.remembered.collectAsState()
    val campusUsername by produceState<String?>(null, services, campusPresent) {
        value = if (campusPresent == false) {
            withContext(Dispatchers.IO) { services.accounts.username(AccountKind.CAMPUS_CARD) }
        } else null
    }

    var confirmForget by remember { mutableStateOf(false) }
    var signOutPrompt by remember { mutableStateOf(false) }
    var confirmCampus by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    val timetableActive = timetablePresent == true && !loginRequired
    val forgetSummary = stringResource(R.string.settings_forget_timetable_login_summary)
    val timetableSummary = stringResource(when {
        !loginRequired -> R.string.account_timetable_summary
        features.autoRefreshDays > 0 -> R.string.settings_timetable_auto_refresh_paused
        else -> R.string.settings_timetable_relogin_needed
    })
    val campusSummary = campusUsername?.let { stringResource(R.string.account_saved_summary, it) }
        ?: stringResource(R.string.account_campus_card_summary)
    val rows = listOf(
        AccountSettingsRow(R.string.account_timetable_label, timetableSummary, Icons.Rounded.School,
            (timetablePresent == false || loginRequired) && !forgetting, openAcademicSignIn),
        AccountSettingsRow(R.string.settings_forget_timetable_login, forgetSummary, Icons.Rounded.Logout,
            rememberedTimetable || timetablePresent == true) {
            if (!forgetting) {
                signOutPrompt = timetableActive
                confirmForget = true
            }
        },
        AccountSettingsRow(R.string.account_campus_card_label, campusSummary, Icons.Rounded.CreditCard,
            campusPresent == false) {
            services.campusLoginTrigger.value++
            scope.launch { pager.animateToPage(1) }
        },
        AccountSettingsRow(R.string.campus_logout_title, null, Icons.Rounded.Logout,
            campusPresent == true) { confirmCampus = true },
        AccountSettingsRow(R.string.settings_clear_timetable, stringResource(R.string.settings_clear_timetable_summary),
            Icons.Rounded.Delete, true, onClearTimetable),
    )

    val miuix = com.ovolife.app.ui.LocalUiMode.current == com.ovolife.app.ui.UiMode.Miuix
    val content: @Composable (AccountSettingsRow) -> Unit = { row ->
        val click = { if (row.visible) row.onClick() }
        AnimatedVisibility(
            visible = row.visible,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(150)),
        ) {
            if (miuix) {
                ArrowPreference(title = stringResource(row.title), summary = row.summary, onClick = click)
            } else {
                SegmentedListItem(
                    onClick = click,
                    headlineContent = { Text(stringResource(row.title)) },
                    supportingContent = row.summary?.let { summary -> { Text(summary) } },
                    leadingContent = { Icon(row.icon, null) },
                )
            }
        }
    }
    if (miuix) {
        Card(modifier = Modifier.fillMaxWidth()) { rows.forEach { content(it) } }
    } else {
        val visibleCount = rows.count { it.visible }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, row ->
                val visibleIndex = rows.take(index).count { it.visible }.coerceAtMost(visibleCount - 1)
                SegmentedItem(visibleIndex, visibleCount) { content(row) }
            }
        }
    }

    AppDialog(
        show = confirmForget,
        title = stringResource(if (signOutPrompt) R.string.settings_timetable_logout_title else R.string.settings_forget_timetable_login),
        summary = forgetSummary,
        onDismissRequest = { confirmForget = false },
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.confirm),
            onConfirm = {
                confirmForget = false
                forgetting = true
                scope.launch {
                    try {
                        if (!services.forgetTimetableLogin()) {
                            Toast.makeText(context, R.string.login_forget_failed, Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        forgetting = false
                    }
                }
            },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = { confirmForget = false },
        )
    }
    AppDialog(
        show = confirmCampus,
        title = stringResource(R.string.campus_logout_title),
        summary = stringResource(R.string.campus_logout_summary_optional),
        onDismissRequest = { confirmCampus = false },
    ) {
        AppDialogActions(
            confirmText = stringResource(R.string.confirm),
            onConfirm = {
                confirmCampus = false
                services.campusCard.logout()
            },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = { confirmCampus = false },
        )
    }
}
