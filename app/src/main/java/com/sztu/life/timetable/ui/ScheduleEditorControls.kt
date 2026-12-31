package com.sztu.life.timetable.ui

import com.ovolife.app.ui.component.dialog.MiuixDialogGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.sztu.life.ui.AnimatedMaterialDialog
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.Info
import com.ovolife.app.ui.component.material.TonalCard
import com.ovolife.app.ui.component.material.LocalListItemShapes
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.screen.colorpalette.isWideThemeWindow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.LocalEnableBlur
import com.ovolife.app.ui.util.overScrollTopAppBar
import com.ovolife.app.ui.util.rememberGlassBackdrop
import com.sztu.life.settings.ScheduleNumberWheel
import com.sztu.life.timetable.domain.MINUTES_PER_DAY
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.KitTopBarIconButton
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Same vertical reveal used by the timetable and theme preference sections. Compose
// applies the environment's motion duration scale, including the disabled setting.
internal const val SCHEDULE_REVEAL_MILLIS = 220
internal const val SCHEDULE_COLLAPSE_MILLIS = 180
internal val ScheduleEnter: EnterTransition = expandVertically(
    animationSpec = tween(SCHEDULE_REVEAL_MILLIS), expandFrom = Alignment.Top,
) + fadeIn(tween(SCHEDULE_REVEAL_MILLIS))
internal val ScheduleExit: ExitTransition = shrinkVertically(
    animationSpec = tween(SCHEDULE_COLLAPSE_MILLIS), shrinkTowards = Alignment.Top,
) + fadeOut(tween(150))

@Composable
internal fun ScheduleAnimated(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = ScheduleEnter, exit = ScheduleExit) { content() }
}

@Composable
internal fun ScheduleDialog(
    show: Boolean, title: String, summary: String? = null, onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)? = null, uninterruptedExit: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) = AppDialog(show, title, summary, onDismissRequest, onDismissFinished, uninterruptedExit,
    materialSettingsStyle = true, content = content)

@Composable
internal fun ScheduleDialogActions(
    confirmText: String, onConfirm: () -> Unit, dismissText: String = "", onDismiss: (() -> Unit)? = null,
    confirmEnabled: Boolean = true, topPadding: Dp = 10.dp,
) = AppDialogActions(confirmText, onConfirm, dismissText, onDismiss, confirmEnabled, topPadding, materialSettingsStyle = true)

@Composable
internal fun ScheduleFormPage(
    title: String,
    onBack: () -> Unit,
    canSave: Boolean,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val save = @Composable {
        AnimatedVisibility(visible = canSave) {
            val label = stringResource(R.string.dialog_save)
            if (LocalUiMode.current == UiMode.Miuix) {
                KitTopBarIconButton(icon = MiuixIcons.Symbol.Ok.toImageVector(), contentDescription = label,
                    onClick = onSave, enabled = canSave, glass = true, roundFeedback = true)
            } else {
                IconButton(onClick = onSave, enabled = canSave) { Icon(Icons.Rounded.Check, label) }
            }
        }
    }
    DetailPageScaffold(title, onBack, save) { modifier, inner, _ ->
        if (LocalUiMode.current == UiMode.Miuix) {
            Column(modifier.verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(inner).padding(bottom = 12.dp), content = content)
        } else {
            Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
internal fun DetailPageScaffold(
    title: String,
    onBack: () -> Unit,
    action: @Composable () -> Unit,
    content: @Composable (Modifier, PaddingValues, top.yukonga.miuix.kmp.basic.ScrollBehavior?) -> Unit,
) {
    val wide = isWideThemeWindow()
    val safe = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    when (LocalUiMode.current) {
        UiMode.Miuix -> {
            val scroll = MiuixScrollBehavior()
            val backdrop = rememberGlassBackdrop(LocalEnableBlur.current)
            MiuixScaffold(
                topBar = {
                    GlassTopAppBar(
                        // Match Miuix's settings pages regardless of title length: large,
                        // start-aligned at the top, compact and centered after scrolling.
                        title = title, expandable = !wide,
                        backdrop = backdrop, progressiveBlur = true,
                        scrollBehavior = scroll,
                        actions = {
                            // Keep the compact title's measured insets symmetric, even when
                            // Save is hidden. The toolbar applies its native compact ellipsis.
                            Box(Modifier.width(GlassTopAppBarDefaults.ButtonSize), contentAlignment = Alignment.Center) {
                                action()
                            }
                        },
                        navigationIcon = {
                            GlassIconButton(onClick = onBack) {
                                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                                MiuixIcon(
                                    imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                                    contentDescription = stringResource(R.string.action_back),
                                    modifier = Modifier.size(28.dp).graphicsLayer { if (rtl) scaleX = -1f },
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            }
                        },
                    )
                },
                popupHost = {},
                contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal),
            ) { inner ->
                Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
                    contentAlignment = Alignment.TopCenter) {
                    content(Modifier.fillMaxSize().navigationBarsPadding().imePadding()
                            .scrollEndHaptic().overScrollTopAppBar(scroll).nestedScroll(scroll.nestedScrollConnection), inner, scroll)
                }
            }
        }
        UiMode.Material -> {
            val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
            LaunchedEffect(Unit) { scroll.state.heightOffset = scroll.state.heightOffsetLimit }
            Scaffold(
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                            }
                        },
                        actions = { action() },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        windowInsets = safe, scrollBehavior = scroll,
                    )
                },
                contentWindowInsets = safe,
            ) { inner ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    content(Modifier.fillMaxSize().padding(inner).navigationBarsPadding().imePadding()
                            .nestedScroll(scroll.nestedScrollConnection), PaddingValues(0.dp), null)
                }
            }
        }
    }
}

@Composable
internal fun EditorGroup(
    title: String, groupedRows: Boolean = true, content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        Column {
            SmallTitle(text = title)
            MiuixCard(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
                content = content,
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title, style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
            if (groupedRows) ScheduleRowGroup(content)
            else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

// Material route surfaces own the outer corners; constituent controls share
// one fill and maintain native settings behavior without drawing mini-cards.
private val scheduleRowShape = RoundedCornerShape(0.dp)
private val scheduleRowShapes = ListItemShapes(
    scheduleRowShape, scheduleRowShape, scheduleRowShape, scheduleRowShape, scheduleRowShape, scheduleRowShape,
)

@Composable
internal fun ScheduleDialogRows(content: @Composable ColumnScope.() -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) MiuixDialogGroup(content = content)
    else ScheduleRowGroup(content)
}

@Composable
internal fun ScheduleRowGroup(content: @Composable ColumnScope.() -> Unit) {
    if (LocalUiMode.current == UiMode.Material) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            CompositionLocalProvider(LocalListItemShapes provides scheduleRowShapes) {
                Column(content = content)
            }
        }
    } else Column(content = content)
}

@Composable
internal fun ScheduleInset(content: @Composable ColumnScope.() -> Unit) {
    val inset = LocalUiMode.current == UiMode.Material
    Column(Modifier.then(if (inset) Modifier.padding(horizontal = 12.dp) else Modifier), content = content)
}

@Composable
internal fun ScheduleRowDivider() {
    if (LocalUiMode.current == UiMode.Material) {
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun ScheduleMaterialRow(grouped: Boolean = true, content: @Composable (ListItemColors) -> Unit) {
    val colors = ListItemDefaults.segmentedColors().copy(
        containerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
        supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (LocalListItemShapes.current === scheduleRowShapes) content(colors)
    else if (grouped) ScheduleRowGroup { content(colors) }
    else CompositionLocalProvider(LocalListItemShapes provides scheduleRowShapes) { content(colors) }
}

@Composable
internal fun EditorRow(label: String, value: String, action: (() -> Unit)? = null) {
    // An empty subtitle still reserves a second line in Miuix.
    val summary = value.takeIf { it.isNotBlank() }
    if (LocalUiMode.current == UiMode.Miuix) {
        if (action != null) {
            ArrowPreference(title = label, summary = summary, onClick = action)
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                MiuixText(label)
                if (summary != null) MiuixText(summary, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    } else ScheduleMaterialRow { colors ->
        val supporting = summary?.let { text -> @Composable { Text(text) } }
        if (action != null) {
            SegmentedListItem(
                onClick = action, colors = colors, headlineContent = { Text(label) },
                supportingContent = supporting,
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            )
        } else {
            ListItem(
                supportingContent = supporting,
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            ) { Text(label) }
        }
    }
}

@Composable
internal fun EditorField(
    state: TextFieldState, label: String, limit: Int, enabled: Boolean,
    multiline: Boolean = false, inCard: Boolean = false,
) {
    val lines = if (multiline) TextFieldLineLimits.MultiLine(1, 5) else TextFieldLineLimits.SingleLine
    val transformation = remember(limit) { InputTransformation.maxLengthReject(limit) }
    val options = if (inCard && !multiline) KeyboardOptions(imeAction = ImeAction.Done) else KeyboardOptions.Default
    val modifier = Modifier.fillMaxWidth().padding(vertical = if (inCard) 4.dp else 7.dp)
    if (LocalUiMode.current == UiMode.Miuix) {
        if (inCard) GlassTextField(
            state = state, label = label, useLabelAsPlaceholder = true, modifier = modifier,
            lineLimits = lines, inputTransformation = transformation, enabled = enabled, keyboardOptions = options,
        ) else top.yukonga.miuix.kmp.basic.TextField(
            state = state, label = label, useLabelAsPlaceholder = true,
            modifier = modifier.padding(horizontal = 12.dp),
            lineLimits = lines, inputTransformation = transformation, enabled = enabled,
        )
    } else {
        OutlinedTextField(
            state = state, label = { Text(label) }, lineLimits = lines, inputTransformation = transformation,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), enabled = enabled, keyboardOptions = options,
            shape = MaterialTheme.shapes.medium,
        )
    }
}

@Composable
internal fun ScheduleTextInputCard(
    show: Boolean, title: String, state: TextFieldState, previous: String, isName: Boolean,
    onDismiss: () -> Unit, onApply: (String) -> Unit,
) {
    ScheduleDialog(show, title, onDismissRequest = onDismiss) {
        val focus = LocalFocusManager.current
        val value = state.text.toString()
        // Do not promote an uncommitted IME candidate to a schedule name or to
        // the same-name lookup. The keyboard's Done finishes input, not the card.
        val canApply = !isName || (value.isNotBlank() && state.composition == null)
        val clearsNote = !isName && previous.isNotBlank() && value.isBlank()
        EditorField(state, title, if (isName) 100 else 300, true, multiline = !isName, inCard = true)
        ScheduleDialogActions(
            stringResource(if (clearsNote) R.string.schedule_clear else R.string.dialog_save),
            onConfirm = {
                if (show && canApply) {
                    focus.clearFocus()
                    onApply(if (isName) value.trim() else value)
                }
            },
            dismissText = stringResource(R.string.dialog_cancel),
            onDismiss = {
                focus.clearFocus()
                onDismiss()
            },
            confirmEnabled = canApply,
        )
    }
}

@Composable
internal fun EditorAction(label: String, restore: Boolean, enabled: Boolean, onClick: () -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) {
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center) {
            MiuixText(label, style = MiuixTheme.textStyles.body1,
                color = if (restore) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.error)
        }
    } else {
        val buttonColors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (restore) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
            contentColor = if (restore) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
        )
        FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).heightIn(min = 48.dp),
            enabled = enabled, colors = buttonColors) { Text(label, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
internal fun ConflictNotice(message: String, inset: Boolean = true, miuixContainer: Color? = null) {
    val miuix = LocalUiMode.current == UiMode.Miuix
    val accent = if (miuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer
    val modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    val row = @Composable {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (miuix) {
                MiuixIcon(MiuixIcons.Symbol.Info.toImageVector(), null, Modifier.size(20.dp), tint = accent)
                MiuixText(message, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurface)
            } else {
                Icon(Icons.Rounded.Info, null, Modifier.size(20.dp), tint = accent)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = accent)
            }
        }
    }
    if (miuix) {
        MiuixCard(
            modifier = if (inset) modifier.padding(horizontal = 12.dp, vertical = 4.dp) else modifier,
            colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
                color = miuixContainer ?: MiuixTheme.colorScheme.surfaceContainer,
            ),
        ) { row() }
    } else {
        TonalCard(modifier, containerColor = MaterialTheme.colorScheme.secondaryContainer) { row() }
    }
}

@Composable
internal fun EditorHint(value: String, error: Boolean = false) {
    if (error) {
        ConflictNotice(value)
        return
    }
    if (LocalUiMode.current == UiMode.Miuix) {
        MiuixText(value, Modifier.padding(horizontal = 12.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2)
    } else {
        Text(value, Modifier.padding(horizontal = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ScheduleClockPicker(
    show: Boolean,
    session: Int,
    title: String,
    initial: Int,
    allowMidnight: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val saveLabel = stringResource(R.string.dialog_save)
    val cancelLabel = stringResource(R.string.dialog_cancel)
    if (LocalUiMode.current == UiMode.Miuix) {
        ScheduleDialog(show = show, title = title, onDismissRequest = onDismiss) {
            var selected by rememberSaveable(session) { mutableIntStateOf(initial) }
            val hour = selected / 60
            val minute = selected % 60
            val format = { number: Int -> number.toString().padStart(2, '0') }
            MiuixWheelTray {
                ScheduleNumberWheel(
                    stringResource(R.string.schedule_hour), format, hour, 0..(if (allowMidnight) 24 else 23),
                    3, 46.dp, Modifier.weight(1f),
                ) { next -> selected = next * 60 + if (next == 24) 0 else minute }
                ScheduleNumberWheel(
                    stringResource(R.string.schedule_minute), format, minute, 0..(if (hour == 24) 0 else 59),
                    3, 46.dp, Modifier.weight(1f),
                ) { next -> selected = hour * 60 + next }
            }
            ScheduleDialogActions(saveLabel, { onSelect(selected) }, cancelLabel, onDismiss)
        }
    } else {
        val vertical = LocalWindowInfo.current.containerSize.let { it.height >= it.width }
        AnimatedMaterialDialog(show, onDismiss) {
            val state = key(session) { rememberTimePickerState(initial % MINUTES_PER_DAY / 60, initial % 60, is24Hour = true) }
            Surface(
                modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = if (vertical) 360.dp else 560.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
                    TimePicker(state = state, layoutType = if (vertical) TimePickerLayoutType.Vertical else TimePickerLayoutType.Horizontal)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (allowMidnight) TextButton(onClick = { onSelect(MINUTES_PER_DAY) }) { Text("24:00") }
                        TextButton(onClick = onDismiss) { Text(cancelLabel) }
                        TextButton(onClick = { onSelect(state.hour * 60 + state.minute) }) { Text(saveLabel) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixWheelTray(content: @Composable RowScope.() -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        Spacer(
            Modifier.fillMaxWidth().height(46.dp)
                .background(MiuixTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.76f), RoundedCornerShape(14.dp)),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}
