package com.sztu.life.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.sztu.life.widget.TodayTimetableWidgetProvider
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference

private val REVERT_OPTIONS = listOf(0, 3, 5, 8, 10)

private fun indexOfSeconds(seconds: Int): Int =
    REVERT_OPTIONS.indexOf(seconds).takeIf { it >= 0 } ?: 1

@Composable
internal fun WidgetAutoRevertMiuix() {
    val services = templateApp.services
    val context = LocalContext.current
    val features by services.featurePreferences.values.collectAsState()
    val revertLabels = listOf(stringResource(R.string.widget_auto_revert_never)) +
        REVERT_OPTIONS.filter { it > 0 }.map { stringResource(R.string.widget_auto_revert_seconds, it) }
    GlassDropdownPreference(
        backdrop = LocalPageBackdrop.current,
        title = stringResource(R.string.widget_auto_revert_title),
        summary = stringResource(R.string.widget_auto_revert_summary),
        items = revertLabels,
        selectedIndex = indexOfSeconds(features.widgetAutoRevertSeconds),
        onSelectedIndexChange = { index ->
            services.featurePreferences.update {
                it.copy(widgetAutoRevertSeconds = REVERT_OPTIONS[index])
            }
            TodayTimetableWidgetProvider.syncAutoRevert(context)
        },
    )
}

@Composable
internal fun WidgetAutoRevertMaterial() {
    val services = templateApp.services
    val context = LocalContext.current
    val features by services.featurePreferences.values.collectAsState()
    val revertLabels = listOf(stringResource(R.string.widget_auto_revert_never)) +
        REVERT_OPTIONS.filter { it > 0 }.map { stringResource(R.string.widget_auto_revert_seconds, it) }
    SegmentedDropdownItem(
        icon = Icons.Rounded.Autorenew,
        title = stringResource(R.string.widget_auto_revert_title),
        summary = stringResource(R.string.widget_auto_revert_summary),
        items = revertLabels,
        selectedIndex = indexOfSeconds(features.widgetAutoRevertSeconds),
        onItemSelected = { index ->
            services.featurePreferences.update {
                it.copy(widgetAutoRevertSeconds = REVERT_OPTIONS[index])
            }
            TodayTimetableWidgetProvider.syncAutoRevert(context)
        },
    )
}
