package com.sztu.life.settings

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sztu.life.ui.AnimatedMaterialDialog
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.dialog.MiuixPopupCard
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.ui.AppDialogActions
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Preserve the full range of the previous MD3 picker in both interfaces.
internal val SemesterDateYearRange = 1900..2100

internal fun semesterDateWithinRange(date: LocalDate): LocalDate = when {
    date.year < SemesterDateYearRange.first -> LocalDate(SemesterDateYearRange.first, 1, 1)
    date.year > SemesterDateYearRange.last -> LocalDate(SemesterDateYearRange.last, 12, 31)
    else -> date
}

internal fun semesterDateWithParts(year: Int, month: Int, day: Int): LocalDate =
    LocalDate(year, month, day.coerceIn(1, YearMonth.of(year, month).lengthOfMonth()))

internal fun materialSemesterDialogWidth(availableWidth: Dp): Dp {
    val margin = if (availableWidth >= 376.dp) 24.dp else 16.dp
    val preferred = (availableWidth - margin * 2).coerceIn(0.dp, 360.dp)
    // Seven 40 dp date circles plus two 12 dp grid insets need about 304 dp.
    // On a scaled phone, use part of the side margin to keep that grid, with
    // at least 10 dp of gutter per side and room for whole-pixel rounding.
    return if (availableWidth >= 326.dp && preferred < 306.dp) 306.dp else preferred
}

@Composable
internal fun SemesterStartDialog(
    show: Boolean,
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val title = stringResource(R.string.settings_semester_start)
    when (LocalUiMode.current) {
        UiMode.Miuix -> MiuixPopupCard(show = show, title = title, onDismissRequest = onDismiss) {
            // Lives inside the popup's animated content so an unsaved draft is discarded when
            // it closes, without dropping content partway through the Glass exit animation.
            val initial = remember(current) {
                semesterDateWithinRange(WeekMath.parseDate(current) ?: WeekMath.today())
            }
            var draft by rememberSaveable { mutableStateOf(initial.toString()) }
            val date = remember(draft) { LocalDate.parse(draft) }
            MiuixSemesterDateWheels(date = date, onDateChange = { draft = it.toString() })
            AppDialogActions(
                confirmText = stringResource(R.string.dialog_save),
                onConfirm = { if (show) onSave(draft) },
                dismissText = stringResource(R.string.dialog_cancel),
                onDismiss = onDismiss,
                topPadding = 16.dp,
            )
        }

        UiMode.Material -> {
            val initial = remember(current) {
                semesterDateWithinRange(WeekMath.parseDate(current) ?: WeekMath.today())
            }
            MaterialSemesterStartDialog(initial, title, onDismiss, onSave, show)
        }
    }
}

private enum class DateField(val pattern: Char, @StringRes val label: Int, val weight: Float) {
    Year('y', R.string.settings_semester_date_year, 1.18f),
    Month('M', R.string.settings_semester_date_month, 1f),
    Day('d', R.string.settings_semester_date_day, 1f),
}

@Composable
private fun MiuixSemesterDateWheels(date: LocalDate, onDateChange: (LocalDate) -> Unit) {
    val config = LocalConfiguration.current
    val context = LocalContext.current
    val locale = config.locales[0] ?: Locale.ROOT
    val fields = remember(context, locale) {
        DateFormat.getDateFormatOrder(context).asList().mapNotNull { pattern ->
            DateField.entries.firstOrNull { it.pattern == pattern }
        }.distinct().takeIf { it.size == DateField.entries.size } ?: DateField.entries
    }
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale).apply { isGroupingUsed = false } }
    val summaryFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val summary = remember(date, summaryFormat) { date.toJavaLocalDate().format(summaryFormat) }
    val density = LocalDensity.current
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val visibleItems = if (height < 560.dp || density.fontScale > 1.35f) 3 else 5
    val itemHeight = (30f * density.fontScale + 12f).coerceAtLeast(45f).dp
    val colors = MiuixTheme.colorScheme

    MiuixText(
        text = summary,
        modifier = Modifier.fillMaxWidth(),
        color = colors.onSurfaceVariantSummary,
        style = MiuixTheme.textStyles.body2,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        fields.forEach { field ->
            MiuixText(
                text = stringResource(field.label),
                modifier = Modifier.weight(field.weight),
                color = colors.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
                textAlign = TextAlign.Center,
            )
        }
    }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier.fillMaxWidth().height(itemHeight)
                .background(colors.surfaceContainerHighest.copy(alpha = 0.76f), RoundedCornerShape(14.dp)),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            fields.forEach { field ->
                val value = when (field) {
                    DateField.Year -> date.year
                    DateField.Month -> date.monthNumber
                    DateField.Day -> date.dayOfMonth
                }
                val range = when (field) {
                    DateField.Year -> SemesterDateYearRange
                    DateField.Month -> 1..12
                    DateField.Day -> 1..YearMonth.of(date.year, date.monthNumber).lengthOfMonth()
                }
                ScheduleNumberWheel(
                    label = stringResource(field.label),
                    format = numbers::format,
                    value = value,
                    range = range,
                    visibleItems = visibleItems,
                    itemHeight = itemHeight,
                    modifier = Modifier.weight(field.weight),
                    onValueChange = { next ->
                        onDateChange(
                            when (field) {
                                DateField.Year -> semesterDateWithParts(next, date.monthNumber, date.dayOfMonth)
                                DateField.Month -> semesterDateWithParts(date.year, next, date.dayOfMonth)
                                DateField.Day -> LocalDate(date.year, date.monthNumber, next)
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun ScheduleNumberWheel(
    label: String,
    format: (Int) -> String,
    value: Int,
    range: IntRange,
    visibleItems: Int,
    itemHeight: Dp,
    modifier: Modifier,
    onValueChange: (Int) -> Unit,
) {
    fun select(next: Int): Boolean {
        val clamped = next.coerceIn(range)
        if (clamped == value) return false
        onValueChange(clamped)
        return true
    }
    NumberPicker(
        value = value,
        onValueChange = onValueChange,
        range = range,
        label = format,
        visibleItemCount = visibleItems,
        itemHeight = itemHeight,
        modifier = modifier
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> select(value - 1)
                    Key.DirectionDown -> select(value + 1)
                    else -> false
                }
            }
            .focusable()
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = format(value)
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                    steps = (range.last - range.first - 1).coerceAtLeast(0),
                )
                setProgress { select(it.roundToInt()) }
            },
    )
}

@Composable
private fun MaterialSemesterStartDialog(
    initial: LocalDate, title: String, onDismiss: () -> Unit, onSave: (String) -> Unit,
    show: Boolean,
) {
    val colors = DatePickerDefaults.colors()
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val direction = LocalLayoutDirection.current
    // The IME changes neither the window width nor the user's selected display mode.
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safeWidth = with(density) {
        (window.width - insets.getLeft(density, direction) - insets.getRight(density, direction)).toDp()
    }
    val safeHeight = with(density) {
        (window.height - insets.getTop(density) - insets.getBottom(density)).toDp()
    }
    val width = materialSemesterDialogWidth(safeWidth)
    // Alpha28 reserves 12 dp on each side. Keep seven whole-pixel slots, at least
    // as wide as the native 40 dp date circle, without shrinking the final column.
    val cellPixels = with(density) {
        ((width.roundToPx() - 2 * 12.dp.roundToPx()) / 7).coerceAtLeast(0)
    }
    val calendarCellSize = with(density) { cellPixels.toDp().coerceAtMost(48.dp) }
    val inputOnly = cellPixels < with(density) { 40.dp.roundToPx() } || safeHeight < 440.dp
    AnimatedMaterialDialog(show, onDismiss) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            yearRange = SemesterDateYearRange,
        )
        // The library saves the selected date and user's display mode. A compact layout
        // only overrides the mode it presents, so expanding/rotating restores their choice.
        val compactState = remember(state) {
            object : DatePickerState by state {
                override var displayMode: DisplayMode
                    get() = DisplayMode.Input
                    set(value) {}

                override var selectedDateMillis: Long?
                    get() = state.selectedDateMillis
                    set(value) {
                        state.selectedDateMillis = value
                        value?.let { state.displayedMonthMillis = it }
                    }
            }
        }
        val displayedState = if (inputOnly) compactState else state
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        Surface(
            modifier = Modifier.width(width).semantics { paneTitle = title },
            shape = DatePickerDefaults.shape,
            color = colors.containerColor,
            tonalElevation = DatePickerDefaults.TonalElevation,
        ) {
            Column {
                Box(Modifier.weight(1f, fill = false)) {
                    AnimatedContent(
                        targetState = displayedState.displayMode,
                        transitionSpec = {
                            (fadeIn(tween(110)) togetherWith fadeOut(tween(75))).using(
                                SizeTransform(clip = true) { _, _ -> tween(150, easing = FastOutSlowInEasing) },
                            )
                        },
                        label = "semester-date-mode",
                    ) { mode ->
                        // Each MD3 picker renders one fixed mode; only this outer transition resizes
                        // the dialog, avoiding the library's simultaneous slide and spring resize.
                        val modeState = remember(displayedState, mode, focus, keyboard) {
                            object : DatePickerState by displayedState {
                                override var displayMode: DisplayMode
                                    get() = mode
                                    set(value) {
                                        if (value == DisplayMode.Picker) {
                                            focus.clearFocus()
                                            keyboard?.hide()
                                        }
                                        displayedState.displayMode = value
                                    }
                            }
                        }
                        val scrollCalendar = !inputOnly && mode == DisplayMode.Picker && safeHeight < 580.dp
                        Box(if (scrollCalendar) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
                            CompositionLocalProvider(
                                LocalMinimumInteractiveComponentSize provides
                                    if (mode == DisplayMode.Picker) calendarCellSize
                                    else LocalMinimumInteractiveComponentSize.current,
                            ) {
                                DatePicker(
                                    state = modeState,
                                    modifier = Modifier.fillMaxWidth().then(
                                        if (scrollCalendar) Modifier.heightIn(max = 540.dp) else Modifier,
                                    ),
                                    colors = colors,
                                    showModeToggle = !inputOnly,
                                    // Let a tap on the field open the IME; don't start a second resize
                                    // or steal keyboard focus during the mode transition.
                                    focusRequester = null,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
                    TextButton(
                        enabled = state.selectedDateMillis != null,
                        onClick = {
                            state.selectedDateMillis?.let { millis ->
                                val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
                                onSave(date.toString())
                            }
                        },
                    ) { Text(stringResource(R.string.dialog_save)) }
                }
            }
        }
    }
}
