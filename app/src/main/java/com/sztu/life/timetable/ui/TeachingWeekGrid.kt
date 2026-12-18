package com.sztu.life.timetable.ui

import android.graphics.Paint as AndroidPaint
import android.graphics.Rect as AndroidRect
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import kotlin.math.ceil
import kotlin.math.max
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun Modifier.teachingWeekScroll(state: ScrollState): Modifier {
    val viewport = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Only the body scrolls, so the dialog's confirm/cancel actions stay on screen.
    return fillMaxWidth().heightIn(max = (viewport - 232.dp).coerceIn(60.dp, 420.dp)).verticalScroll(state)
}

@Composable
internal fun WeekPreset(label: String, enabled: Boolean, onClick: () -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) {
        val colors = MiuixTheme.colorScheme
        MiuixTextButton(
            text = label, enabled = enabled, onClick = onClick,
            minWidth = 0.dp, minHeight = 48.dp, insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            colors = MiuixButtonDefaults.textButtonColors(
                color = Color.Transparent, disabledColor = Color.Transparent, textColor = colors.primary,
            ),
        )
    } else TextButton(enabled = enabled, onClick = onClick) { Text(label) }
}

/** A single adaptive grid for both jumping to a week and editing a rule's weekly mask. */
@Composable
internal fun TeachingWeekGrid(
    count: Int, selected: Set<Int>, enabled: Boolean,
    drag: Boolean = false, currentWeek: Int? = null, single: Boolean = false,
    update: (Set<Int>) -> Unit,
) {
    if (count < 1) return
    val miuix = LocalUiMode.current == UiMode.Miuix
    val style = if (miuix) MiuixTheme.textStyles.body1 else MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val measurements = remember(count, measurer, style, density) {
        (1..count).map { measurer.measure(it.toString(), style = style, maxLines = 1, softWrap = false).size }
    }
    val widest = with(density) { measurements.maxOf { it.width }.toDp() }
    val tallest = with(density) { measurements.maxOf { it.height }.toDp() }
    // Measure the two- or three-digit labels at the user's font scale before
    // picking columns. Chip insets and button hit areas must fit as well.
    val minCellWidth = maxOf(54.dp, widest + if (miuix) 22.dp else 36.dp)
    val cellHeight = maxOf(54.dp, tallest + 22.dp)
    // Keep drag preview confined to the dialog; commit to the editor on release.
    val preview = remember(count) { mutableStateOf<Set<Int>?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val current by rememberUpdatedState(selected)
    val onChange by rememberUpdatedState(update)
    val all = remember(count) { (1..count).toSet() }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        val columns = (maxWidth / minCellWidth).toInt().coerceIn(1, minOf(7, count))
        val rows = (count + columns - 1) / columns
        Column(Modifier.fillMaxWidth().pointerInput(count, columns, enabled, rtl, drag, single) {
            if (!enabled || !drag || single) return@pointerInput
            val width = size.width.toFloat() / columns
            if (width <= 0f || size.height == 0) return@pointerInput
            val height = size.height.toFloat() / rows
            fun weekAt(pos: Offset): Int? {
                if (pos.x !in 0f..<size.width.toFloat() || pos.y !in 0f..<size.height.toFloat()) return null
                val col = (pos.x / width).toInt()
                val index = (pos.y / height).toInt() * columns + (if (rtl) columns - 1 - col else col) + 1
                return index.takeIf { it in 1..count }
            }
            var previous = Offset.Zero
            var result = emptySet<Int>()
            var selecting = true
            fun paint(point: Offset) {
                val delta = point - previous
                val steps = max(1, ceil(delta.getDistance() / (minOf(width, height) / 2)).toInt())
                val before = result
                for (step in 1..steps) {
                    val week = weekAt(previous + delta * (step.toFloat() / steps)) ?: continue
                    if ((week in result) != selecting) result = if (selecting) result + week else result - week
                }
                previous = point
                if (before != result) preview.value = result
            }
            detectDragGestures(
                onDragStart = { down ->
                    previous = down
                    result = current.intersect(all)
                    selecting = weekAt(previous) !in result
                    paint(previous)
                },
                onDragEnd = {
                    preview.value = null
                    if (result != current) onChange(result)
                },
                onDragCancel = { preview.value = null },
                onDrag = { change, _ -> change.consume(); paint(change.position) },
            )
        }) {
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(columns) { col ->
                        val week = row * columns + col + 1
                        if (week > count) Spacer(Modifier.weight(1f)) else {
                            val checked = week in selected
                            WeekTile(
                                week, currentWeek == week, { preview.value?.contains(week) ?: checked },
                                enabled, single, Modifier.weight(1f).height(cellHeight).padding(3.dp),
                            ) {
                                update(when {
                                    single -> setOf(week)
                                    checked -> selected - week
                                    else -> selected + week
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekTile(
    week: Int, current: Boolean, active: () -> Boolean, enabled: Boolean,
    single: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val selectedWeek = active()
    val label = stringResource(R.string.timetable_week_number, week)
    val tile = modifier.semantics {
        contentDescription = label
        role = if (single) Role.RadioButton else Role.Checkbox
        if (single) selected = selectedWeek else toggleableState = ToggleableState(selectedWeek)
    }
    if (LocalUiMode.current == UiMode.Miuix) {
        val colors = MiuixTheme.colorScheme
        MiuixTextButton(
            text = week.toString(), onClick = onClick, modifier = tile, enabled = enabled,
            textStyle = MiuixTheme.textStyles.body1, cornerRadius = 13.dp,
            insideMargin = PaddingValues(horizontal = 6.dp),
            minWidth = 0.dp, minHeight = 0.dp,
            colors = when {
                selectedWeek -> MiuixButtonDefaults.textButtonColorsPrimary()
                current -> MiuixButtonDefaults.textButtonColors(textColor = colors.primary)
                else -> MiuixButtonDefaults.textButtonColors()
            },
        )
    } else {
        val colors = MaterialTheme.colorScheme
        val container = if (selectedWeek || current) colors.secondaryContainer else Color.Transparent
        val ink = when {
            !enabled -> colors.onSurface.copy(alpha = 0.38f)
            selectedWeek || current -> colors.onSecondaryContainer
            else -> colors.onSurface
        }
        // This is an equal grid cell, not a text-and-icon chip. Selection and
        // its border never affect the center of the numeral or the hit box.
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.small,
            color = container,
            contentColor = ink,
            border = if (selectedWeek) null else BorderStroke(1.dp, colors.outlineVariant),
        ) {
            val action = if (single) Modifier.selectable(selectedWeek, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            else Modifier.toggleable(selectedWeek, enabled, Role.Checkbox) { onClick() }
            Box(
                Modifier.fillMaxSize().clearAndSetSemantics {
                    contentDescription = label
                    role = if (single) Role.RadioButton else Role.Checkbox
                    if (single) selected = selectedWeek else toggleableState = ToggleableState(selectedWeek)
                    if (enabled) onClick { onClick(); true } else disabled()
                }.then(action),
                contentAlignment = Alignment.Center,
            ) {
                CenteredWeekNumber(week, ink)
            }
        }
    }
}

@Composable
private fun CenteredWeekNumber(week: Int, ink: Color) {
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val sizePx = with(density) { style.fontSize.toPx() }
    val face = LocalFontFamilyResolver.current.resolve(
        style.fontFamily, style.fontWeight ?: FontWeight.Normal, style.fontStyle ?: FontStyle.Normal,
        style.fontSynthesis ?: FontSynthesis.All,
    ).value as? Typeface
    val paint = remember(ink, face, sizePx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.SUBPIXEL_TEXT_FLAG).apply {
            color = ink.toArgb()
            typeface = face ?: Typeface.DEFAULT
            textSize = sizePx
        }
    }
    val numeral = week.toString()
    val inkBounds = remember(numeral, paint) {
        AndroidRect().also { paint.getTextBounds(numeral, 0, numeral.length, it) }
    }
    Canvas(Modifier.fillMaxSize()) {
        // Advances include unused space; e.g. the glyph in "11" can sit
        // noticeably to one side at a large font scale. Center its actual ink.
        val x = center.x - inkBounds.exactCenterX()
        val baseline = center.y - inkBounds.exactCenterY()
        drawIntoCanvas { it.nativeCanvas.drawText(numeral, x, baseline, paint) }
    }
}
