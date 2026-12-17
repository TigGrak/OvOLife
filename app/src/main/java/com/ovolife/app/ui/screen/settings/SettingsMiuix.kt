package com.ovolife.app.ui.screen.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.bottombar.useNavigationRail
import com.ovolife.app.ui.component.dialog.rememberLoadingDialog
import com.ovolife.app.ui.component.miuix.SendLogDialog
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.ovolife.app.ui.util.overScrollTopAppBar
import com.ovolife.app.ui.util.rememberGlassBackdrop
import com.sztu.life.settings.FeatureSettingsCardMiuix
import com.sztu.life.settings.WidgetAutoRevertCardMiuix
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * @author weishu
 * @date 2023/1/1.
 */
@Composable
fun SettingPagerMiuix(
    uiState: SettingsUiState,
    actions: SettingsScreenActions,
    bottomInnerPadding: Dp,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberGlassBackdrop(enableBlur)
    val loadingDialog = rememberLoadingDialog()
    val showSendLogDialog = rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = colorScheme.surface,
        topBar = {
            GlassTopAppBar(
                expandable = !useNavigationRail(enableFloatingBottomBar = false),
                backdrop = backdrop,
                progressiveBlur = true,
                title = stringResource(R.string.settings),
                scrollBehavior = scrollBehavior,
            )
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier
                    .focusRestorer()
                    .fillMaxHeight()
                    .scrollEndHaptic()
                    .overScrollTopAppBar(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 12.dp),
                contentPadding = innerPadding,
                overscrollEffect = null,
            ) {
                item {
                    Card(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                    ) {
                        GlassDropdownPreference(
                            backdrop = LocalPageBackdrop.current,
                            title = stringResource(id = R.string.settings_check_update),
                            summary = stringResource(id = R.string.settings_check_update_summary),
                            items = listOf(
                                stringResource(R.string.update_channel_never),
                                stringResource(R.string.update_channel_stable),
                                stringResource(R.string.update_channel_prerelease),
                            ),
                            selectedIndex = uiState.updateChannel.coerceIn(0, 2),
                            onSelectedIndexChange = actions.onSetUpdateChannel,
                        )
                    }

                    Card(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                    ) {
                        GlassDropdownPreference(
                            backdrop = LocalPageBackdrop.current,
                            title = stringResource(id = R.string.settings_ui_mode),
                            summary = stringResource(id = R.string.settings_ui_mode_summary),
                            items = UiMode.entries.map { it.name },
                            selectedIndex = if (uiState.uiMode == UiMode.Material.value) 1 else 0,
                            onSelectedIndexChange = actions.onSetUiModeIndex
                        )
                        ArrowPreference(
                            title = stringResource(id = R.string.settings_theme),
                            summary = stringResource(id = R.string.settings_theme_summary),
                            onClick = actions.onOpenTheme
                        )
                    }

                    FeatureSettingsCardMiuix()
                    WidgetAutoRevertCardMiuix()

                    Card(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(),
                    ) {
                        val miuixContext = androidx.compose.ui.platform.LocalContext.current
                        val batteryOptimization = rememberBatteryOptimizationState()
                        ArrowPreference(
                            title = stringResource(R.string.settings_background_autostart),
                            summary = stringResource(R.string.settings_background_autostart_summary),
                            onClick = {
                                runCatching {
                                    miuixContext.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            android.net.Uri.parse("package:${miuixContext.packageName}"),
                                        ),
                                    )
                                }
                            },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_ignore_battery_optimization),
                            summary = if (batteryOptimization.ignoring) {
                                stringResource(R.string.settings_ignore_battery_optimization_active)
                            } else {
                                stringResource(R.string.settings_ignore_battery_optimization_summary)
                            },
                            onClick = { batteryOptimization.request() },
                        )
                    }

                    Card(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .fillMaxWidth(),
                    ) {
                        val about = stringResource(id = R.string.about)
                        val sendLogText = stringResource(id = R.string.send_log)
                        ArrowPreference(
                            title = sendLogText,
                            onClick = { showSendLogDialog.value = true },
                        )
                        ArrowPreference(
                            title = about,
                            onClick = actions.onOpenAbout,
                        )
                    }
                    Spacer(Modifier.height(bottomInnerPadding))
                }
            }
        }
    }

    SendLogDialog(
        show = showSendLogDialog.value,
        onDismissRequest = { showSendLogDialog.value = false },
        loadingDialog = loadingDialog,
    )
}
















