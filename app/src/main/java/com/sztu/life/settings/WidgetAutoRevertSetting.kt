package com.sztu.life.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.sztu.life.widget.TodayTimetableWidgetProvider
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val REVERT_OPTIONS = listOf(0, 3, 5, 8, 10)

private fun indexOfSeconds(seconds: Int): Int =
    REVERT_OPTIONS.indexOf(seconds).takeIf { it >= 0 } ?: 1

@Composable
fun WidgetAutoRevertCardMiuix() {
    val services = templateApp.services
    val context = LocalContext.current
    val features by services.featurePreferences.values.collectAsState()
    val revertLabels = listOf(stringResource(R.string.widget_auto_revert_never)) +
        REVERT_OPTIONS.filter { it > 0 }.map { stringResource(R.string.widget_auto_revert_seconds, it) }
    Card(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth(),
    ) {
        OverlayDropdownPreference(
            title = stringResource(R.string.widget_auto_revert_title),
            summary = stringResource(R.string.widget_auto_revert_summary),
            startAction = {
                Icon(
                    Icons.Rounded.Autorenew,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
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
}

@Composable
fun WidgetAutoRevertColumnMaterial() {
    val services = templateApp.services
    val context = LocalContext.current
    val features by services.featurePreferences.values.collectAsState()
    val revertLabels = listOf(stringResource(R.string.widget_auto_revert_never)) +
        REVERT_OPTIONS.filter { it > 0 }.map { stringResource(R.string.widget_auto_revert_seconds, it) }
    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = listOf(
            {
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
            },
        ),
    )
}
