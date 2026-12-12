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
import androidx.compose.ui.unit.dp
import com.ovolife.app.templateApp
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedSwitchItem
import com.sztu.life.widget.TodayTimetableWidgetProvider
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun WidgetAutoRevertCardMiuix() {
    val services = templateApp.services
    val context = LocalContext.current
    val features by services.featurePreferences.values.collectAsState()
    Card(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth(),
    ) {
        SwitchPreference(
            title = "小组件自动返回",
            summary = "切到明天后 3 秒自动回到今天",
            startAction = {
                Icon(
                    Icons.Rounded.Autorenew,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(end = 6.dp),
                )
            },
            checked = features.widgetAutoRevert,
            onCheckedChange = { value ->
                services.featurePreferences.update { it.copy(widgetAutoRevert = value) }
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
    SegmentedColumn(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        content = listOf(
            {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.Autorenew,
                    title = "小组件自动返回",
                    summary = "切到明天后 3 秒自动回到今天",
                    checked = features.widgetAutoRevert,
                    onCheckedChange = { value ->
                        services.featurePreferences.update { it.copy(widgetAutoRevert = value) }
                        TodayTimetableWidgetProvider.syncAutoRevert(context)
                    },
                )
            },
        ),
    )
}

