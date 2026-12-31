package com.sztu.life.timetable.ui

import com.ovolife.app.ui.component.dialog.MiuixDialogGroup
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.domain.parseScheduleMinute
import androidx.compose.ui.semantics.selected
import java.util.UUID
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.UiMode
import com.sztu.life.timetable.domain.CourseGroup
import com.sztu.life.timetable.domain.ScheduleTime
import com.ovolife.app.ui.util.LocalPageBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import androidx.compose.foundation.rememberScrollState
import com.sztu.life.timetable.domain.WeeklySlot
import com.sztu.life.timetable.domain.formatMinute
import kotlin.math.max

internal fun weekRanges(weeks: Set<Int>): String {
    val sorted = weeks.sorted()
    return buildList {
        var start = 0
        for (i in sorted.indices) {
            if (sorted.getOrNull(i + 1) == sorted[i] + 1) continue
            add(if (i == start) sorted[i].toString() else "${sorted[start]}–${sorted[i]}")
            start = i + 1
        }
    }.joinToString(", ")
}

@Composable
internal fun WeekSelection(count: Int, selected: Set<Int>, enabled: Boolean, update: (Set<Int>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf(selected.toIntArray()) }
    val label = stringResource(R.string.course_detail_weeks)
    val value = if (selected.isEmpty()) stringResource(R.string.timetable_week_picker_title)
        else stringResource(R.string.course_detail_weeks_label, weekRanges(selected))
    EditorRow(label, value, if (!enabled) null else { {
        pending = selected.toIntArray()
        open = true
    } })
    ScheduleDialog(show = open, title = stringResource(R.string.timetable_week_picker_title),
        onDismissRequest = { open = false }) {
        val scroll = rememberScrollState()
        val all = remember(count) { (1..count).toSet() }
        val allowDrag = scroll.maxValue == 0
        Column(Modifier.weight(1f, fill = false).teachingWeekScroll(scroll)) {
            val presets = @Composable {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                    WeekPreset(stringResource(R.string.schedule_odd_weeks), enabled) {
                        pending = (1..count step 2).toList().toIntArray()
                    }
                    WeekPreset(stringResource(R.string.schedule_even_weeks), enabled && count >= 2) {
                        pending = (2..count step 2).toList().toIntArray()
                    }
                    val allSelected = pending.size == count
                    WeekPreset(stringResource(if (allSelected) R.string.schedule_clear else R.string.schedule_select_all), enabled) {
                        pending = if (allSelected) intArrayOf() else all.toIntArray()
                    }
                }
            }
            if (LocalUiMode.current == UiMode.Miuix) {
                MiuixDialogGroup { presets() }
            } else presets()
            if (allowDrag) {
                EditorHint(stringResource(R.string.schedule_drag))
                Spacer(Modifier.height(4.dp))
            }
            TeachingWeekGrid(count, pending.toSet(), enabled, drag = allowDrag) { pending = it.toIntArray() }
        }
        ScheduleDialogActions(
            stringResource(R.string.dialog_save), { update(pending.toSet()); open = false },
            stringResource(R.string.dialog_cancel), { open = false }, confirmEnabled = enabled && pending.isNotEmpty(),
        )
    }
}

private data class RuleRender(val identity: String, val number: Int, val slot: WeeklySlot, val weeks: Set<Int>, val inheritedRoom: String)

@Composable
internal fun RuleList(plan: com.sztu.life.timetable.domain.SchedulePlan, count: Int, enabled: Boolean,
    fallbackSourceRow: Int?, inheritedRoom: (Int?) -> String, update: (List<WeeklySlot>) -> Unit,
) {
    val days = stringArrayResource(R.array.weekday_long)
    // Legacy rules get the same canonical token before and after the first edit.
    val rules = plan.slots.mapIndexed { index, slot ->
        val rule = slot.token(plan.slots.take(index).count { it.sourceRow == slot.sourceRow })
        RuleRender("${slot.sourceRow}:$rule", index + 1, slot, slot.sourceWeeks ?: plan.weeks, inheritedRoom(slot.sourceRow))
    }
    val retained = remember { mutableStateListOf<RuleRender>().apply { addAll(rules) } }
    val existing = remember { rules.mapTo(mutableSetOf()) { it.identity } }
    var editing by rememberSaveable { mutableStateOf("") }

    SideEffect {
        rules.forEach { row ->
            val index = retained.indexOfFirst { it.identity == row.identity }
            if (index < 0) retained.add(row) else if (retained[index] != row) retained[index] = row
        }
    }

    fun replace(i: Int, slot: WeeklySlot) = update(plan.slots.toMutableList().apply {
        set(i, slot.copy(ruleId = slot.token(plan.slots.take(i).count { it.sourceRow == slot.sourceRow })))
    })

    retained.forEach { retainedRule ->
        val id = retainedRule.identity
        key(id) {
            val current = rules.firstOrNull { it.identity == id }
            val row = current ?: retainedRule
            val index = row.number - 1
            val slot = row.slot
            val visible = remember { MutableTransitionState(id in existing) }.apply { targetState = current != null }
            LaunchedEffect(visible.isIdle, visible.currentState, current == null, id) {
                if (current == null && visible.isIdle && !visible.currentState) {
                    retained.removeAll { it.identity == id }
                    existing.remove(id)
                }
            }
            AnimatedVisibility(visibleState = visible, enter = ScheduleEnter, exit = ScheduleExit) {
                val location = slot.room ?: row.inheritedRoom
                val weeks = stringResource(R.string.course_detail_weeks_label, weekRanges(row.weeks))
                val detail = listOf(weeks, days[slot.weekday - 1], slot.time.label(), location)
                    .filter { it.isNotBlank() }.joinToString(" · ")
                val active = enabled && current != null
                ScheduleRowGroup {
                    RuleHeading(stringResource(R.string.schedule_rule_number, row.number), detail,
                        editing == id, active) { editing = if (editing == id) "" else id }
                    ScheduleAnimated(editing == id) {
                        Column {
                            ScheduleRowDivider()
                            WeekSelection(count, row.weeks, active) { replace(index, slot.copy(sourceWeeks = it)) }
                            ScheduleRowDivider()
                            ScheduleDayChoice(stringResource(R.string.schedule_weekday), days.toList(), slot.weekday - 1, active) {
                                replace(index, slot.copy(weekday = it + 1))
                            }
                            val mode = if (slot.firstPeriod != null && slot.lastPeriod != null) 0 else 1
                            ScheduleRowDivider()
                            ScheduleDayChoice(stringResource(R.string.schedule_time_type), listOf(
                                stringResource(R.string.schedule_periods), stringResource(R.string.schedule_clock_time),
                            ), mode, active) { next ->
                                if (next == 1) replace(index, slot.copy(firstPeriod = null, lastPeriod = null))
                                else {
                                    val first = WeekMath.periods.minBy { kotlin.math.abs(parseScheduleMinute(it.start)!! - slot.time.start) }
                                    val last = WeekMath.periods.filter {
                                        parseScheduleMinute(it.end)!! >= parseScheduleMinute(first.end)!!
                                    }.minBy { kotlin.math.abs(parseScheduleMinute(it.end)!! - slot.time.end) }
                                    replace(index, slot.copy(firstPeriod = first.index, lastPeriod = last.index,
                                        time = ScheduleTime(parseScheduleMinute(first.start)!!, parseScheduleMinute(last.end)!!)))
                                }
                            }
                            ScheduleAnimated(mode == 0) {
                                val periods = WeekMath.periods
                                val startIndex = periods.indexOfFirst { it.index == slot.firstPeriod }.coerceAtLeast(0)
                                val endIndex = periods.indexOfFirst { it.index == slot.lastPeriod }.coerceAtLeast(startIndex)
                                val choices = periods.map { p -> stringResource(R.string.schedule_period_number, p.index) }
                                Column {
                                    ScheduleRowDivider()
                                    ScheduleDayChoice(stringResource(R.string.schedule_start_time), choices, startIndex, active) { chosen ->
                                        val first = periods[chosen]
                                        val last = periods[max(chosen, endIndex)]
                                        replace(index, slot.copy(firstPeriod = first.index, lastPeriod = last.index,
                                            time = ScheduleTime(parseScheduleMinute(first.start)!!, parseScheduleMinute(last.end)!!)))
                                    }
                                    ScheduleRowDivider()
                                    ScheduleDayChoice(stringResource(R.string.schedule_end_time), choices, endIndex, active) { chosen ->
                                        val first = periods[minOf(chosen, startIndex)]
                                        val last = periods[chosen]
                                        replace(index, slot.copy(firstPeriod = first.index, lastPeriod = last.index,
                                            time = ScheduleTime(parseScheduleMinute(first.start)!!, parseScheduleMinute(last.end)!!)))
                                    }
                                }
                            }
                            ScheduleAnimated(mode == 1) {
                                Column {
                                    ScheduleRowDivider()
                                    ScheduleTimeRows(slot.time, active) { replace(index, slot.copy(time = it)) }
                                }
                            }
                            ScheduleRowDivider()
                            RuleLocation(location, row.inheritedRoom, active) { replace(index, slot.copy(room = it)) }
                            ScheduleInset {
                            EditorAction(stringResource(R.string.schedule_remove_slot), false, active) {
                                val survivors = plan.slots.mapIndexedNotNull { pos, other ->
                                    when {
                                        pos == index -> null
                                        pos > index && other.sourceRow == slot.sourceRow -> other.copy(
                                            ruleId = other.token(plan.slots.take(pos).count { it.sourceRow == other.sourceRow }),
                                        )
                                        else -> other
                                    }
                                }
                                update(survivors)
                                editing = ""
                            }
                            }
                        }
                    }
                }
            }
        }
    }
    EditorAction(stringResource(R.string.schedule_add_slot), true, enabled) {
        val last = plan.slots.lastOrNull()
        val next = WeeklySlot(weekday = (last?.weekday ?: 0) % 7 + 1,
            time = last?.time ?: ScheduleTime(540, 600), ruleId = UUID.randomUUID().toString(),
            sourceRow = last?.sourceRow ?: fallbackSourceRow, sourceWeeks = last?.sourceWeeks ?: plan.weeks.ifEmpty { setOf(1) })
        update(plan.slots + next)
        val destination = next.sourceRow
        editing = "$destination:${next.ruleId}"
    }
}

@Composable
private fun RuleHeading(label: String, detail: String, expanded: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(if (expanded) R.string.schedule_rule_expanded else R.string.schedule_rule_collapsed)
    val modifier = Modifier.semantics {
        selected = expanded
        stateDescription = description
    }
    if (LocalUiMode.current == UiMode.Miuix) {
        BasicComponent(
            modifier = modifier, title = label, summary = detail, onClick = onClick, enabled = enabled,
            holdDownState = expanded,
            endActions = { ScheduleDropdownChevron(expanded, enabled) },
        )
    } else ScheduleMaterialRow { colors ->
        SegmentedListItem(
            modifier = modifier, onClick = onClick, enabled = enabled, colors = colors,
            headlineContent = { Text(label) }, supportingContent = { Text(detail) },
            trailingContent = { ScheduleDropdownChevron(expanded, enabled) },
        )
    }
}

@Composable
private fun ScheduleDropdownChevron(expanded: Boolean, enabled: Boolean) {
    val angle by animateFloatAsState(
        if (expanded) 180f else 0f,
        animationSpec = tween(if (expanded) SCHEDULE_REVEAL_MILLIS else SCHEDULE_COLLAPSE_MILLIS),
        label = "Schedule dropdown chevron",
    )
    if (LocalUiMode.current == UiMode.Miuix) {
        val colors = MiuixTheme.colorScheme
        MiuixIcon(MiuixIcons.Symbol.ChevronForward.toImageVector(), contentDescription = null,
            tint = if (enabled) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant,
            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 90f + angle })
    } else {
        val colors = MaterialTheme.colorScheme
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null,
            tint = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = .38f),
            modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = angle })
    }
}

@Composable
private fun RuleLocation(location: String, inherited: String, enabled: Boolean, update: (String?) -> Unit) {
    val label = stringResource(R.string.course_detail_location)
    val state = rememberTextFieldState()
    var show by rememberSaveable { mutableStateOf(false) }
    EditorRow(label, location, if (!enabled) null else { {
        state.setTextAndPlaceCursorAtEnd(location)
        show = true
    } })
    ScheduleDialog(show, label, onDismissRequest = { show = false }) {
        EditorField(state, label, 120, enabled)
        ScheduleDialogActions(stringResource(R.string.dialog_save), {
            update(state.text.toString().trim().takeUnless { it == inherited })
            show = false
        }, stringResource(R.string.dialog_cancel), { show = false })
    }
}

@Composable
internal fun ScheduleDayChoice(title: String, options: List<String>, index: Int, enabled: Boolean, update: (Int) -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) {
        ScheduleMiuixDropdown(title, options, index, enabled, update)
    } else ScheduleMaterialRow { colors ->
        SegmentedDropdownItem(title = title, items = options, selectedIndex = index, colors = colors,
            enabled = enabled, expandedIndicator = { ScheduleDropdownChevron(it, enabled) }, onItemSelected = update)
    }
}

@Composable
private fun ScheduleMiuixDropdown(title: String, options: List<String>, index: Int, enabled: Boolean, update: (Int) -> Unit) {
    val expansion = remember { mutableStateOf(false) }
    var expanded by expansion
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    val canOpen = enabled && options.isNotEmpty()
    val show = expanded && canOpen
    val state = stringResource(if (show) R.string.schedule_rule_expanded else R.string.schedule_rule_collapsed)
    val backdrop = LocalPageBackdrop.current
    val feedback = LocalHapticFeedback.current
    LaunchedEffect(canOpen) { if (!canOpen) expanded = false }
    BasicComponent(
        title = title,
        modifier = Modifier.semantics { stateDescription = state },
        enabled = canOpen,
        role = Role.DropdownList,
        holdDownState = show,
        onClick = {
            if (!anchorBounds.isEmpty) {
                expanded = !expanded
                if (expanded) feedback.performHapticFeedback(HapticFeedbackType.ContextClick)
            }
        },
        endActions = {
            val colors = MiuixTheme.colorScheme
            Row(
                Modifier.onGloballyPositioned { anchorBounds = it.boundsInWindow() },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiuixText(options.getOrNull(index).orEmpty(), Modifier.weight(1f, fill = false),
                    style = MiuixTheme.textStyles.body2, textAlign = TextAlign.End,
                    color = if (canOpen) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant)
                ScheduleDropdownChevron(show, canOpen)
            }
        },
    )
    PopupLayout(
        visible = expansion, enableWindowDim = false, enableBackHandler = false,
        enterTransition = EnterTransition.None, exitTransition = fadeOut(tween(SCHEDULE_COLLAPSE_MILLIS)),
    ) {
        Box(Modifier.fillMaxSize()) {
            GlassDropdownPopup(show, onDismissRequest = { expanded = false }, anchorBounds = anchorBounds, backdrop = backdrop) {
                options.forEachIndexed { option, label ->
                    GlassPopupItem(text = label, selected = index == option, onClick = {
                        expanded = false
                        feedback.performHapticFeedback(HapticFeedbackType.Confirm)
                        update(option)
                    })
                }
            }
        }
    }
}

@Composable
internal fun ScheduleTimeRows(time: ScheduleTime, enabled: Boolean, update: (ScheduleTime) -> Unit) {
    var choose by rememberSaveable { mutableIntStateOf(-1) }
    var session by rememberSaveable { mutableIntStateOf(0) }
    EditorRow(stringResource(R.string.schedule_start_time), formatMinute(time.start),
        if (!enabled) null else { { choose = 0; session++ } })
    ScheduleRowDivider()
    EditorRow(stringResource(R.string.schedule_end_time), formatMinute(time.end),
        if (!enabled) null else { { choose = 1; session++ } })
    ScheduleClockPicker(
        show = choose >= 0, session = session,
        title = stringResource(if (choose == 0) R.string.schedule_start_time else R.string.schedule_end_time),
        initial = if (choose == 0) time.start else time.end,
        allowMidnight = choose != 0, onDismiss = { choose = -1 },
    ) { value ->
        update(if (choose == 0) time.copy(start = value) else time.copy(end = value))
        choose = -1
    }
}
