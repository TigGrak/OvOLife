package com.ovolife.app.ui.screen.colorpalette

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.ovolife.app.R
import com.ovolife.app.ui.navigation3.MainPagerGestureMode
import com.ovolife.app.ui.component.miuix.ScaleDialog
import com.ovolife.app.ui.theme.AppSettings
import com.ovolife.app.ui.theme.ColorMode
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.theme.keyColorOptions
import com.ovolife.app.ui.theme.miuixPaletteStyles
import com.ovolife.app.ui.theme.rememberMiuixThemeController
import com.ovolife.app.ui.theme.themeModeForFollowSystem
import com.ovolife.app.ui.theme.usesDarkColors
import com.ovolife.app.ui.theme.withPureBlackBackground
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.ovolife.app.ui.util.overScrollTopAppBar
import com.ovolife.app.ui.util.rememberGlassBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

// Layout and mode illustrations follow KernelSU's Miuix theme page (dc37f2c).
@Composable
fun ColorPaletteScreenMiuix(
    state: ColorPaletteUiState,
    actions: ColorPaletteScreenActions,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberGlassBackdrop(LocalEnableBlur.current)
    val wide = isWideThemeWindow()
    var showScaleDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = stringResource(R.string.settings_theme),
                expandable = !wide,
                backdrop = backdrop,
                progressiveBlur = true,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = actions.onBack) {
                        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        Icon(
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = stringResource(R.string.action_back),
                            modifier = Modifier.size(28.dp).graphicsLayer { if (rtl) scaleX = -1f },
                            tint = colorScheme.onBackground,
                        )
                    }
                },
            )
        },
        popupHost = {},
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .scrollEndHaptic()
                    .overScrollTopAppBar(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = innerPadding,
                overscrollEffect = null,
            ) {
                item(key = "theme-mode") {
                    ThemeModeCards(state, wide, actions.onSetThemeMode)
                }
                item(key = "theme-preferences") {
                    ThemePreferences(state, actions)
                }
                item(key = "interface") {
                    ThemeSettingsGroup(R.string.settings_theme_group_interface) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            SwitchPreference(
                                title = stringResource(R.string.settings_enable_blur),
                                summary = stringResource(R.string.settings_enable_blur_summary),
                                checked = state.uiState.enableBlur,
                                onCheckedChange = actions.onSetEnableBlur,
                            )
                        }
                        var scale by remember(state.uiState.pageScale) { mutableFloatStateOf(state.uiState.pageScale) }
                        ArrowPreference(
                            title = stringResource(R.string.settings_page_scale),
                            summary = stringResource(R.string.settings_page_scale_summary),
                            endActions = {
                                Text(
                                    text = "${(scale * 100).toInt()}%",
                                    color = colorScheme.onSurfaceVariantActions,
                                    style = textStyles.body2,
                                )
                            },
                            onClick = { showScaleDialog = true },
                            holdDownState = showScaleDialog,
                            bottomAction = {
                                Slider(
                                    value = scale,
                                    onValueChange = { scale = it },
                                    onValueChangeFinished = { actions.onSetPageScale(scale) },
                                    valueRange = 0.8f..1.1f,
                                    showKeyPoints = true,
                                    keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                                    magnetThreshold = 0.01f,
                                    hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                                )
                            },
                        )
                    }
                }
                item(key = "navigation") {
                    NavigationPreferences(state, actions)
                }
                item(key = "bottom-inset") {
                    Spacer(
                        Modifier.height(
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                                WindowInsets.captionBar.asPaddingValues().calculateBottomPadding() + 12.dp,
                        ),
                    )
                }
            }
        }

        ScaleDialog(
            show = showScaleDialog,
            onDismissRequest = { showScaleDialog = false },
            volumeState = { state.uiState.pageScale },
            onVolumeChange = actions.onSetPageScale,
        )
    }
}

@Composable
private fun ThemePreferences(state: ColorPaletteUiState, actions: ColorPaletteScreenActions) {
    val settings = state.uiState
    val dark = state.currentColorMode.usesDarkColors(isSystemInDarkTheme())
    Card(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        SwitchPreference(
            title = stringResource(R.string.settings_theme_mode_system),
            checked = state.currentColorMode.isSystem,
            onCheckedChange = { actions.onSetThemeMode(themeModeForFollowSystem(it, dark).value) },
        )
        SwitchPreference(
            title = stringResource(R.string.settings_monet),
            checked = settings.miuixMonet,
            onCheckedChange = actions.onSetMiuixMonet,
        )
        AnimatedVisibility(visible = settings.miuixMonet) {
            Column {
                val colorValues = listOf(0) + keyColorOptions
                GlassDropdownPreference(
                    backdrop = LocalPageBackdrop.current,
                    title = stringResource(R.string.settings_key_color),
                    items = seedColorLabels.map { stringResource(it) },
                    selectedIndex = colorValues.indexOf(settings.keyColor).coerceAtLeast(0),
                    onSelectedIndexChange = { index -> colorValues.getOrNull(index)?.let(actions.onSetKeyColor) },
                )
                GlassDropdownPreference(
                    backdrop = LocalPageBackdrop.current,
                    title = stringResource(R.string.settings_color_style),
                    items = miuixPaletteStyles.map { it.name },
                    selectedIndex = miuixPaletteStyles.indexOf(state.currentPaletteStyle).coerceAtLeast(0),
                    onSelectedIndexChange = { index -> actions.onSetColorStyle(miuixPaletteStyles[index].name) },
                )
                val usesCmf = state.currentPaletteStyle is PaletteStyle.Cmf
                val specs = if (usesCmf) listOf(ColorSpec.SpecVersion.SPEC_2026) else supportedColorSpecs
                GlassDropdownPreference(
                    backdrop = LocalPageBackdrop.current,
                    title = stringResource(R.string.settings_color_spec),
                    items = specs.map { it.name },
                    selectedIndex = specs.indexOf(state.currentColorSpec).coerceAtLeast(0),
                    enabled = !usesCmf,
                    onSelectedIndexChange = { index -> actions.onSetColorSpec(specs[index].name) },
                )
                SwitchPreference(
                    title = stringResource(R.string.settings_theme_pure_black),
                    summary = stringResource(R.string.settings_theme_pure_black_summary),
                    checked = settings.miuixPureBlack,
                    onCheckedChange = actions.onSetMiuixPureBlack,
                )
            }
        }
    }
}

@Composable
private fun NavigationPreferences(state: ColorPaletteUiState, actions: ColorPaletteScreenActions) {
    val settings = state.uiState
    ThemeSettingsGroup(R.string.settings_theme_group_navigation) {
        GlassDropdownPreference(
            backdrop = LocalPageBackdrop.current,
            title = stringResource(R.string.settings_floating_bottom_bar),
            items = listOf(stringResource(R.string.settings_bottom_bar_style_default), "iOS"),
            selectedIndex = if (settings.enableFloatingBottomBar) 1 else 0,
            onSelectedIndexChange = { actions.onSetEnableFloatingBottomBar(it == 1) },
        )
        AnimatedVisibility(visible = settings.enableFloatingBottomBar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SwitchPreference(
                title = stringResource(R.string.settings_enable_glass),
                summary = stringResource(R.string.settings_enable_glass_summary),
                checked = settings.enableFloatingBottomBarBlur,
                onCheckedChange = actions.onSetEnableFloatingBottomBarBlur,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            SwitchPreference(
                title = stringResource(R.string.settings_enable_predictive_back),
                summary = stringResource(R.string.settings_enable_predictive_back_summary),
                checked = settings.enablePredictiveBack,
                onCheckedChange = actions.onSetEnablePredictiveBack,
            )
        }
        SwitchPreference(
            title = stringResource(R.string.settings_enable_swipe_dismiss),
            summary = stringResource(R.string.settings_enable_swipe_dismiss_summary),
            checked = settings.enableSwipeDismiss,
            onCheckedChange = actions.onSetEnableSwipeDismiss,
        )
        val gestureMode = MainPagerGestureMode.fromStored(settings.pagerInterceptionMode)
        GlassDropdownPreference(
            backdrop = LocalPageBackdrop.current,
            title = stringResource(R.string.settings_pager_gesture_mode),
            items = MainPagerGestureMode.entries.map { stringResource(it.label) },
            selectedIndex = gestureMode.ordinal,
            onSelectedIndexChange = { actions.onSetPagerInterceptionMode(MainPagerGestureMode.entries[it].storedValue) },
        )
    }
}

@Composable
private fun ThemeModeCards(state: ColorPaletteUiState, wide: Boolean, onSetThemeMode: (Int) -> Unit) {
    val dark = state.currentColorMode.usesDarkColors(isSystemInDarkTheme())
    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 12.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeModeCard(
            title = stringResource(R.string.settings_theme_mode_light),
            dark = false,
            wide = wide,
            palette = modeIllustrationColors(state, dark = false),
            selected = !dark,
            onClick = { onSetThemeMode(ColorMode.LIGHT.value) },
            modifier = Modifier.weight(1f),
        )
        ThemeModeCard(
            title = stringResource(R.string.settings_theme_mode_dark),
            dark = true,
            wide = wide,
            palette = modeIllustrationColors(state, dark = true),
            selected = dark,
            onClick = { onSetThemeMode(ColorMode.DARK.value) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun modeIllustrationColors(state: ColorPaletteUiState, dark: Boolean): Colors? {
    if (!state.uiState.miuixMonet) return null
    val settings = AppSettings(
        colorMode = if (dark) ColorMode.MONET_DARK else ColorMode.MONET_LIGHT,
        keyColor = state.uiState.keyColor,
        paletteStyle = state.currentPaletteStyle,
        colorSpec = state.currentColorSpec,
        miuixPureBlack = state.uiState.miuixPureBlack,
    )
    val palette = rememberMiuixThemeController(settings, dark).currentColors()
    return if (dark && settings.miuixPureBlack) palette.withPureBlackBackground() else palette
}

@Composable
private fun ThemeModeCard(
    title: String,
    dark: Boolean,
    wide: Boolean,
    palette: Colors?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val accent = colorScheme.primary
    val gradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }
    Card(
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(bottom = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        Canvas(
            modifier = Modifier.fillMaxWidth()
                .squircleBorder(3.dp, if (selected) accent else Color.Transparent, 26.dp)
                .padding(6.dp)
                .aspectRatio(if (wide) 2f else 1f)
                .squircleClip(20.dp),
        ) {
            if (palette == null) drawRect(brush = gradient) else drawRect(color = palette.background)
            val panelFallback = if (dark) Color.Black.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.20f)
            val lineFallback = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.60f)
            val width = size.width * if (wide) 0.7f else 1f
            val start = (size.width - width) / 2f
            val unitX = width / 680f
            val unitY = size.height / 680f
            val corner = minOf(unitX, unitY)
            repeat(2) { panel ->
                val top = 148f + panel * 208f
                val fill = if (panel == 0) palette?.secondaryContainerVariant else palette?.surfaceContainer
                val ink = if (panel == 0) palette?.onSecondaryContainerVariant else palette?.onSurfaceContainer
                drawRoundRect(
                    color = fill ?: panelFallback,
                    topLeft = Offset(start + 48f * unitX, top * unitY),
                    size = Size(584f * unitX, 176f * unitY),
                    cornerRadius = CornerRadius(44f * corner),
                )
                repeat(2) { line ->
                    drawRoundRect(
                        color = ink ?: lineFallback,
                        topLeft = Offset(start + 112f * unitX, (top + 52f + line * 48f) * unitY),
                        size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                        cornerRadius = CornerRadius(12f * corner),
                    )
                }
            }
        }
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (selected) accent else colorScheme.onSurfaceSecondary,
            style = textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeSettingsGroup(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column {
        SmallTitle(text = stringResource(title))
        Card(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            content = content,
        )
    }
}

@Composable
internal fun isWideThemeWindow(): Boolean {
    val density = Density(LocalResources.current.displayMetrics.density)
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.systemBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout)
    val safeWidth = LocalWindowInfo.current.containerSize.width -
        insets.getLeft(density, direction) - insets.getRight(density, direction)
    return safeWidth >= 840f * density.density
}

private val seedColorLabels = listOf(
    R.string.settings_key_color_default, R.string.color_red, R.string.color_pink,
    R.string.color_purple, R.string.color_deep_purple, R.string.color_indigo,
    R.string.color_blue, R.string.color_cyan, R.string.color_teal, R.string.color_green,
    R.string.color_yellow, R.string.color_amber, R.string.color_orange,
    R.string.color_brown, R.string.color_blue_grey, R.string.color_sakura,
)

