package com.sztu.life.timetable.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.foundation.progressSemantics
import com.sztu.life.ui.PageStatusPrompt
import com.sztu.life.ui.PageText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ovolife.app.R
import com.ovolife.app.ui.theme.LocalEnableBlur
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.data.TimetableMerge
import com.sztu.life.timetable.domain.PersonalSchedule
import com.sztu.life.timetable.domain.ScheduleColors
import com.sztu.life.timetable.domain.ScheduleItem
import com.sztu.life.timetable.domain.ScheduleResolver
import com.sztu.life.timetable.domain.ScheduleWindow
import com.sztu.life.timetable.domain.formatMinute
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.ui.KitTopBarIconButton
import com.sztu.life.ui.PageColors
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults as MiuixTopAppBarDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun SettleIdleWeekPager(state: PagerState) {
    LaunchedEffect(state) {
        // A cancelled nested fling can leave the pager idle between weeks.
        // Allow the normal handoff from drag to fling before intervening.
        fun stranded() = !state.isScrollInProgress && abs(state.currentPageOffsetFraction) > .001f
        snapshotFlow { stranded() }.collect { idleBetweenPages ->
            if (idleBetweenPages) {
                repeat(2) { withFrameNanos { } }
                if (stranded() && state.pageCount > 0) {
                    // A fresh touch can cancel this child without stopping observation.
                    launch { state.animateScrollToPage(state.currentPage) }
                }
            }
        }
    }
}

@Composable
private fun rememberTimetableClock(): kotlinx.datetime.LocalDateTime {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val snapshot = remember {
        mutableStateOf(WeekMath.localDateTime())
    }
    LifecycleStartEffect(app) {
        snapshot.value = WeekMath.localDateTime()
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                snapshot.value = WeekMath.localDateTime()
            }
        }
        val timeChanges = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_TIME_TICK)
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
            addAction(android.content.Intent.ACTION_DATE_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            app, receiver, timeChanges, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onStopOrDispose { app.unregisterReceiver(receiver) }
    }
    return snapshot.value
}

@Composable
fun TimetableContent(
    timetable: Timetable,
    preferences: FeaturePreferences,
    colors: PageColors,
    onImport: () -> Unit,
    refreshing: Boolean,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier,
    local: PersonalSchedule = PersonalSchedule(),
    onAdd: ((LocalDate) -> Unit)? = null,
    onEdit: ((ScheduleItem, Int) -> Unit)? = null,
    savedDate: String = "",
    onSavedDateConsumed: () -> Unit = {},
) {
    val timetableClock = rememberTimetableClock()
    val today = timetableClock.date
    val nowTime = timetableClock.time
    val semesterStart = preferences.semesterStartFor(timetable)
    val window = remember(timetable, semesterStart, local, today) {
        ScheduleWindow.of(timetable, semesterStart, local, today)
    }
    val firstMonday = window.firstMonday
    val maxWeek = window.maxWeek
    val scheduleByWeek = remember(timetable, local, window) {
        ScheduleResolver.schedule(timetable, local, window)
    }
    val nameColors = remember(timetable.courses, local.events, local.eventColors) {
        ScheduleColors.forSchedule(timetable, local)
    }
    val hasSchedule = !timetable.isEmpty || scheduleByWeek.values.any { it.isNotEmpty() }
    fun showWeekends(week: Int): Boolean = preferences.showWeekends ||
        scheduleByWeek[week].orEmpty().any { (it.eventId != null || it.isEdited) && it.date.dayOfWeek.ordinal >= 5 }
    val currentWeek = WeekMath.pageWeek(firstMonday, today, maxWeek)
    val todayPage = currentWeek - 1
    val weekPagerState = rememberPagerState(
        initialPage = todayPage,
        pageCount = { maxWeek },
    )
    SettleIdleWeekPager(weekPagerState)
    val week = weekPagerState.currentPage + 1
    val scope = rememberCoroutineScope()
    val visibleDays = if (showWeekends(week)) 7 else 5
    val defaultDay = (today.dayOfWeek.ordinal + 1).coerceIn(1, visibleDays)
    var selectedDay by rememberSaveable { mutableIntStateOf(defaultDay) }
    var showWeekPicker by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<ScheduleItem?>(null) }
    var lastItem by remember { mutableStateOf<ScheduleItem?>(null) }
    var candidates by remember(timetable, local) { mutableStateOf(emptyList<ScheduleItem>()) }
    var choosing by remember(timetable, local) { mutableStateOf(false) }
    fun select(item: ScheduleItem) {
        choosing = false
        selectedItem = item
        lastItem = item
    }
    var lastTodayKey by rememberSaveable { mutableStateOf("") }

    // Reopen the same week from the secondary editor, but still follow a changed semester baseline.
    LaunchedEffect(firstMonday, today, todayPage, savedDate) {
        val todayKey = "$firstMonday|$today|$todayPage"
        val saved = WeekMath.parseDate(savedDate)?.takeIf(window::includes)
        val target = when {
            saved != null -> window.weekOf(saved) - 1
            lastTodayKey.isNotEmpty() && lastTodayKey != todayKey -> todayPage
            else -> null
        }
        lastTodayKey = todayKey
        if (saved != null) selectedDay = saved.dayOfWeek.ordinal + 1
        if (savedDate.isNotEmpty()) onSavedDateConsumed()
        // Consuming the editor result recomposes this effect. Let the pager own the
        // movement so a new gesture can cancel it without replaying the saved date.
        if (target != null && target != weekPagerState.currentPage) {
            scope.launch {
                if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    weekPagerState.animateScrollToPage(target)
                } else {
                    weekPagerState.scrollToPage(target)
                }
            }
        }
    }

    val isMaterial = LocalUiMode.current == UiMode.Material
    val headerBackdrop = rememberTimetableBackdrop(
        enabled = !isMaterial && hasSchedule && LocalEnableBlur.current && isRuntimeShaderSupported(),
        pageBackground = colors.pageBackground,
    )
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val weekdayHeight = if (isMaterial) 38.dp else 42.dp
    val toolbarHeight = if (isMaterial) 58.dp else MiuixTopAppBarDefaults.CollapsedHeight
    val headerHeight = statusTop + toolbarHeight + 4.dp + weekdayHeight
    val sharedGridScroll = rememberScrollState()
    var measuredHeaderPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val headerInset = if (measuredHeaderPx > 0) with(density) { measuredHeaderPx.toDp() } else headerHeight
    // MainScreen draws its navigation over the pager in both themes. Keep the
    // last minutes and the 24:00 tick in the reachable viewport above that bar.
    val gridBottomInset = contentBottomPadding + 6.dp

    Box(modifier.fillMaxSize()) {
        if (!hasSchedule) {
            TimetableEmptyState(colors = colors, onImport = onImport, modifier = Modifier.fillMaxSize())
        } else {
            HorizontalPager(
                state = weekPagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier)
                    .background(colors.pageBackground),
                beyondViewportPageCount = 1,
            ) { page ->
                val pageWeek = page + 1
                WeekGrid(
                    dates = WeekMath.datesOfWeek(firstMonday, pageWeek),
                    today = today,
                    showWeekends = showWeekends(pageWeek),
                    items = scheduleByWeek[pageWeek].orEmpty().filter {
                        preferences.showWeekends || it.eventId != null || it.isEdited || it.date.dayOfWeek.ordinal < 5
                    },
                    nameColors = nameColors,
                    nowTime = nowTime,
                    selectedDay = selectedDay.coerceIn(1, visibleDays),
                    colors = colors,
                    onItemClick = { hits ->
                        if (hits.size == 1) select(hits.single()) else if (hits.size > 1) {
                            candidates = hits
                            choosing = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    bottomInset = gridBottomInset,
                    topInset = headerInset,
                    gridScroll = sharedGridScroll,
                )
            }
        }

        val dates = WeekMath.datesOfWeek(firstMonday, week)
        val weekdayStrip: @Composable () -> Unit = {
            Column {
                Spacer(Modifier.height(4.dp))
                if (!hasSchedule) {
                    Spacer(Modifier.height(weekdayHeight))
                } else {
                    WeekdayHeader(
                        dates = dates,
                        today = today,
                        showWeekends = showWeekends(week),
                        selectedDay = selectedDay,
                        onSelectDay = { selectedDay = it },
                        colors = colors,
                        isMaterial = isMaterial,
                    )
                }
            }
        }
        val onJumpToCurrentWeek: () -> Unit = {
            selectedDay = defaultDay
            scope.launch { weekPagerState.animateScrollToPage(todayPage) }
        }

        // Measure just the pinned foreground, not its decorative blur overhang. The grid
        // and the fixed weekday strip continue to share the same width and top offset.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { measuredHeaderPx = it.height }
                .then(if (headerBackdrop == null) Modifier.background(colors.pageBackground) else Modifier),
        ) {
            if (isMaterial) {
                MaterialTimetableHeader(
                    week = week,
                    rangeLabel = WeekMath.rangeLabel(dates),
                    colors = colors,
                    isCurrentWeek = week == currentWeek,
                    hasTimetable = hasSchedule,
                    onWeekClick = { showWeekPicker = true },
                    onAdd = onAdd?.let { add -> { add(dates[selectedDay.coerceIn(1, visibleDays) - 1]) } },
                    onJumpToCurrentWeek = onJumpToCurrentWeek,
                )
                weekdayStrip()
            } else {
                MiuixTimetableHeader(
                    week = week,
                    rangeLabel = WeekMath.rangeLabel(dates),
                    colors = colors,
                    isCurrentWeek = week == currentWeek,
                    hasTimetable = hasSchedule,
                    scrolled = sharedGridScroll.canScrollBackward,
                    backdrop = headerBackdrop,
                    onWeekClick = { showWeekPicker = true },
                    onAdd = onAdd?.let { add -> { add(dates[selectedDay.coerceIn(1, visibleDays) - 1]) } },
                    onJumpToCurrentWeek = onJumpToCurrentWeek,
                    weekdayStrip = weekdayStrip,
                )
            }
        }
        RefreshProgress(refreshing, Modifier.offset(y = headerInset))
    }

    WeekPickerDialog(
        show = showWeekPicker,
        currentWeek = currentWeek,
        maxWeek = maxWeek,
        selectedWeek = week,
        onDismiss = { showWeekPicker = false },
        onSelect = { selected ->
            scope.launch {
                weekPagerState.animateScrollToPage((selected - 1).coerceIn(0, maxWeek - 1))
            }
            showWeekPicker = false
        },
    )

    ScheduleDialog(
        show = choosing, title = stringResource(R.string.schedule_choose_overlap),
        onDismissRequest = { choosing = false },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            ScheduleDialogRows {
                candidates.forEachIndexed { index, candidate ->
                    if (index > 0) ScheduleRowDivider()
                    val detail = listOf(candidate.time.label(), candidate.room, candidate.course?.teacher.orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    EditorRow(candidate.name, detail) { select(candidate) }
                }
            }
        }
    }
    lastItem?.let { item ->
        val canEdit = item.eventId != null || (item.courseKey != null && item.course?.let(TimetableMerge::isExam) != true)
        ScheduleDetailDialog(
            show = selectedItem != null,
            item = item,
            term = timetable.term,
            colors = colors,
            onDismiss = { selectedItem = null },
            onEdit = if (canEdit && onEdit != null) {
                { selectedItem = null; onEdit(item, window.weekOf(item.date)) }
            } else null,
        )
    }
}

@Composable
private fun MiuixTimetableHeader(
    week: Int,
    rangeLabel: String,
    colors: PageColors,
    isCurrentWeek: Boolean,
    hasTimetable: Boolean,
    scrolled: Boolean,
    backdrop: LayerBackdrop?,
    onWeekClick: () -> Unit,
    onAdd: (() -> Unit)?,
    onJumpToCurrentWeek: () -> Unit,
    weekdayStrip: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val actionWidth = (if (isCurrentWeek) 64.dp else 116.dp) + if (onAdd != null) 52.dp else 0.dp
        val selectorWidth = (maxWidth - actionWidth).coerceIn(0.dp, 176.dp)
        GlassTopAppBar(
            title = if (hasTimetable) "" else stringResource(R.string.tab_timetable),
            expandable = false,
            isContentScrolled = hasTimetable && (scrolled || backdrop == null),
            backdrop = backdrop,
            progressiveBlur = true,
            // GlassTopAppBar handles the status bar itself. Use the same horizontal
            // viewport for its bottom slot and the timetable below.
            defaultWindowInsetsPadding = false,
            navigationIcon = {
                if (hasTimetable) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = selectorWidth)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button, onClick = onWeekClick)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiuixText(
                                text = stringResource(R.string.timetable_week_number, week),
                                fontSize = 19.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            top.yukonga.miuix.kmp.basic.Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        MiuixText(
                            text = rangeLabel,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            actions = {
                if (hasTimetable) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedVisibility(
                            visible = !isCurrentWeek,
                            enter = fadeIn() + scaleIn(initialScale = 0.7f),
                            exit = fadeOut() + scaleOut(targetScale = 0.7f),
                        ) {
                            KitTopBarIconButton(
                                icon = Icons.Rounded.MyLocation,
                                contentDescription = stringResource(R.string.timetable_jump_current_week),
                                onClick = onJumpToCurrentWeek,
                                roundFeedback = true,
                                glass = true,
                            )
                        }
                        if (onAdd != null) ScheduleAddButton(onAdd, glass = true)
                    }
                }
            },
            bottomContent = weekdayStrip,
        )
    }
}

@Composable
private fun WeekGrid(
    dates: List<LocalDate>,
    today: LocalDate,
    showWeekends: Boolean,
    items: List<ScheduleItem>,
    nameColors: Map<String, Int>,
    nowTime: kotlinx.datetime.LocalTime,
    selectedDay: Int,
    colors: PageColors,
    onItemClick: (List<ScheduleItem>) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    topInset: Dp = 0.dp,
    gridScroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
) {
    val isMaterial = LocalUiMode.current == UiMode.Material
    val days = if (showWeekends) (1..7).toList() else (1..5).toList()
    val cardsByDay = remember(items) { items.groupBy { it.date.dayOfWeek.ordinal + 1 }.mapValues { (_, day) ->
        ScheduleResolver.layoutDay(day)
    } }
    val hourCount = 24
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val hourLabels = remember(locale) { List(hourCount) { "%02d:00".format(locale, it) } }
    val axisWidth = 26.dp
    val gridRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val clickItems by rememberUpdatedState(onItemClick)
    Box(modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val viewport = maxHeight
            val hourHeight = 54.dp
            val density = androidx.compose.ui.platform.LocalDensity.current
            LaunchedEffect(viewport, hourCount) {
                if (com.ovolife.app.templateApp.services.timetableAutoCentered) return@LaunchedEffect
                val position = WeekMath.now().let { (it.hour * 60 + it.minute) / 60f }
                val target = with(density) {
                    (topInset + hourHeight * position - (viewport - bottomInset) / 2).toPx()
                }
                val maxScroll = with(density) {
                    (topInset + hourHeight * hourCount + bottomInset - viewport).toPx()
                }
                gridScroll.animateScrollTo(
                    target.toInt().coerceIn(0, maxScroll.toInt().coerceAtLeast(0)),
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 550),
                )
                com.ovolife.app.templateApp.services.timetableAutoCentered = true
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The child grid owns vertical flings; attaching here keeps the week pager
                    // (including its precomposed neighbours) out of this haptic path.
                    .then(
                        if (!isMaterial && days.any(cardsByDay::containsKey)) Modifier.scrollEndHaptic()
                        else Modifier,
                    )
                    .verticalScroll(gridScroll),
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().height(topInset + hourHeight * hourCount + bottomInset)
                        .pointerInput(cardsByDay, days, topInset, gridRtl) {
                            // Do not consume the down event: the normal week and vertical
                            // swipe recognizers still win when this is not a tap.
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                                val axis = axisWidth.toPx()
                                val x = if (gridRtl) size.width - up.position.x else up.position.x
                                val col = (size.width - axis) / days.size
                                if (x < axis || x >= size.width || col <= 0f) return@awaitEachGesture
                                val day = days.getOrNull(((x - axis) / col).toInt()) ?: return@awaitEachGesture
                                val minute = (up.position.y - topInset.toPx()) / hourHeight.toPx() * 60f
                                val found = ScheduleResolver.cardsForTap(cardsByDay[day].orEmpty(), minute)
                                if (found.isNotEmpty()) {
                                    up.consume()
                                    clickItems(found)
                                }
                            }
                        },
                ) {
                    val columnWidth = (maxWidth - axisWidth) / days.size
            val todayIndex = days.indexOfFirst { dates[it - 1] == today }
            val highlights = days.mapIndexed { index, day ->
                animateFloatAsState(
                    when {
                        index == todayIndex -> .12f
                        day == selectedDay -> .06f
                        else -> 0f
                    },
                    tween(highlightDuration()), label = "Day column highlight",
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val axisPx = axisWidth.toPx()
                val hourPx = hourHeight.toPx()
                highlights.forEachIndexed { index, opacity ->
                    if (opacity.value > 0f) {
                        val column = columnWidth.toPx()
                        val x = axisWidth.toPx() + column * index
                        drawRect(
                            colors.primary.copy(alpha = opacity.value),
                            topLeft = androidx.compose.ui.geometry.Offset(
                                if (gridRtl) size.width - x - column else x, topInset.toPx(),
                            ),
                            size = androidx.compose.ui.geometry.Size(column, hourPx * hourCount),
                        )
                    }
                }
                val lineColor = colors.outline.copy(alpha = if (isMaterial) 0.16f else 0.26f)
                val stroke = (if (isMaterial) 0.5.dp else 0.7.dp).toPx()
                for (hour in 0..hourCount) {
                    val y = topInset.toPx() + hourPx * hour
                    if (y <= size.height) {
                        drawLine(
                            color = lineColor,
                            start = androidx.compose.ui.geometry.Offset(axisPx, y),
                            end = androidx.compose.ui.geometry.Offset(size.width, y),
                            strokeWidth = stroke,
                        )
                    }
                }
                val columnWidthPx = (size.width - axisPx) / days.size
                for (index in 0..days.size) {
                    val x = axisPx + columnWidthPx * index
                    drawLine(
                        color = lineColor,
                        start = androidx.compose.ui.geometry.Offset(x, topInset.toPx()),
                        end = androidx.compose.ui.geometry.Offset(x, topInset.toPx() + hourPx * hourCount),
                        strokeWidth = stroke,
                    )
                }
            }

            for (hour in 0..hourCount) {
                Box(
                    modifier = Modifier
                        .offset(
                            x = 0.dp,
                            y = if (hour == 0) topInset + 7.dp else topInset + hourHeight * hour - 5.dp,
                        )
                        .width(axisWidth),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    PageText(
                        text = if (hour == hourCount) "24:00" else hourLabels[hour],
                        fontSize = 5.sp,
                        lineHeight = 7.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }

            days.forEachIndexed { dayIndex, d ->
                val cards = cardsByDay[d].orEmpty()
                cards.forEach { card ->
                    val item = card.item
                    val estimatedTime = item.course?.let(ScheduleResolver::isExamTimeEstimated) == true
                    val timeLabel = if (estimatedTime) stringResource(R.string.exam_estimated_time, item.time.label()) else item.time.label()
                    val color = nameColors[ScheduleColors.key(item.name)]?.let { Color(it) } ?: colors.primary
                    val cardHeight = hourHeight * ((card.end - card.start) / 60f)
                    val compact = cardHeight < 30.dp
                    val labeled = cardHeight >= 11.dp
                    val corner = RoundedCornerShape(if (isMaterial) 12.dp else 8.dp)
                    Box(
                        modifier = Modifier
                            .offset(
                                x = axisWidth + columnWidth * dayIndex + 1.dp,
                                y = topInset + hourHeight * (card.start / 60f),
                            )
                            .width((columnWidth - 2.dp).coerceAtLeast(0.dp))
                            .height(cardHeight)
                            .clip(corner)
                            .background(color.copy(alpha = if (isMaterial) 0.26f else 0.32f).compositeOver(colors.pageBackground))
                            .border(
                                width = if (isMaterial) 0.7.dp else 0.9.dp,
                                color = color.copy(alpha = if (isMaterial) 0.65f else 0.85f),
                                shape = corner,
                            )
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                if (compact) contentDescription = listOf(item.name, timeLabel, item.room)
                                    .filter { it.isNotBlank() }.joinToString(" · ")
                                // A screen reader targets this card directly, without a coordinate.
                                onClick { clickItems(listOf(item)); true }
                            }
                            .padding(horizontal = 4.dp, vertical = if (compact) 0.dp else 3.dp),
                    ) {
                        if (compact && labeled) {
                            PageText(item.name, Modifier.align(Alignment.CenterStart), color = colors.onBackground,
                                fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else if (!compact) BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val lineHeightDp = 10.dp
                            val metaLineHeightDp = 7.dp
                            val gap = 1.dp
                            val startTime = formatMinute(item.time.start).let {
                                if (estimatedTime) stringResource(R.string.exam_estimated_time, it) else it
                            }
                            val available = (maxHeight - 2.dp).coerceAtLeast(lineHeightDp)
                            val nameLines = (
                                (available - metaLineHeightDp * 2 - gap * 2) / lineHeightDp
                                ).toInt().coerceIn(2, 12)
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                if (startTime.isNotBlank()) {
                                    PageText(
                                        text = startTime,
                                        fontSize = 6.5.sp,
                                        lineHeight = 7.sp,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                PageText(
                                    text = item.name,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = if (isMaterial) FontWeight.Medium else FontWeight.SemiBold,
                                    color = colors.onBackground,
                                    maxLines = nameLines,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = item.room
                                if (meta.isNotBlank()) {
                                    PageText(
                                        text = meta,
                                        fontSize = 6.5.sp,
                                        lineHeight = 7.sp,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

            TimeMarker(
                day = today.takeIf { it in dates },
                minutes = nowTime.hour * 60 + nowTime.minute,
                lineX = if (todayIndex >= 0) axisWidth + columnWidth * todayIndex else null,
                columnWidth = columnWidth,
                hourHeight = hourHeight,
                colors = colors,
                modifier = Modifier.offset(y = topInset),
            )
            }
                }
            }
        }
    }
}

private fun highlightDuration() = if (android.animation.ValueAnimator.areAnimatorsEnabled()) 180 else 0

private data class TimeMark(val day: LocalDate, val minutes: Int, val lineX: Dp?)

// Fade between dates rather than travelling backwards through the entire timetable.
// Within a date both marks ride the same subpixel layer.
@Composable
internal fun TimeMarker(
    day: LocalDate?,
    minutes: Int,
    lineX: Dp?,
    columnWidth: Dp,
    hourHeight: Dp,
    colors: PageColors,
    modifier: Modifier = Modifier,
) {
    val target = day?.let { TimeMark(it, minutes, lineX) }
    var displayed by remember { mutableStateOf(target) }
    val position = remember { Animatable(minutes.toFloat()) }
    val opacity = remember { Animatable(if (day == null) 0f else 1f) }
    LaunchedEffect(target) {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            displayed = target
            if (target != null) position.snapTo(target.minutes.toFloat())
            opacity.snapTo(if (target == null) 0f else 1f)
            return@LaunchedEffect
        }
        if (target?.day != displayed?.day) {
            if (displayed != null) opacity.animateTo(0f, tween(140))
            if (target != null) position.snapTo(target.minutes.toFloat())
        }
        displayed = target
        if (target != null) {
            if (opacity.value < 1f) opacity.animateTo(1f, tween(180))
            if (position.value != target.minutes.toFloat()) {
                position.animateTo(target.minutes.toFloat(), tween(420))
            }
        }
    }
    val marker = displayed ?: return
    Box(modifier.fillMaxWidth().height(10.dp).graphicsLayer {
        // Anchor the measured center of both marks to the exact minute on the grid.
        translationY = hourHeight.toPx() * position.value / 60f - size.height / 2f
        alpha = opacity.value
    }) {
        marker.lineX?.let { x ->
            Canvas(Modifier.offset(x = x).width(columnWidth).fillMaxHeight()) {
                drawLine(
                    color = colors.primary,
                    start = androidx.compose.ui.geometry.Offset(0f, center.y),
                    end = androidx.compose.ui.geometry.Offset(size.width, center.y),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
        Box(
            Modifier.offset(x = 4.dp).width(18.dp).height(10.dp)
                .clip(RoundedCornerShape(5.dp)).background(colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            PageText(
                text = (marker.minutes / 60).toString().padStart(2, '0') + ":" +
                    (marker.minutes % 60).toString().padStart(2, '0'),
                fontSize = 5.sp, lineHeight = 7.sp, color = colors.onPrimary, maxLines = 1,
            )
        }
    }
}

@Composable
fun TimetableEmptyState(colors: PageColors, onImport: () -> Unit, modifier: Modifier = Modifier) {
    PageStatusPrompt(
        colors = colors,
        icon = Icons.Rounded.FileDownload,
        title = stringResource(R.string.timetable_empty_title),
        subtitle = stringResource(R.string.timetable_empty_subtitle),
        action = stringResource(R.string.timetable_empty_action),
        onClick = onImport,
        modifier = modifier.padding(horizontal = 12.dp),
    )
}

@Composable
private fun WeekPickerDialog(
    show: Boolean,
    currentWeek: Int,
    maxWeek: Int,
    selectedWeek: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    ScheduleDialog(
        show = show,
        title = stringResource(R.string.timetable_week_picker_title),
        summary = stringResource(R.string.timetable_week_picker_summary, maxWeek),
        onDismissRequest = onDismiss,
    ) {
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f, fill = false).teachingWeekScroll(scroll)) {
            TeachingWeekGrid(
                maxWeek, setOf(selectedWeek), show,
                currentWeek = currentWeek, single = true,
            ) { next -> next.singleOrNull()?.let(onSelect) }
        }
        ScheduleDialogActions(
            confirmText = stringResource(R.string.dialog_close),
            onConfirm = onDismiss,
            onDismiss = null,
            topPadding = 6.dp,
        )
    }
}
@Composable
private fun ScheduleDetailDialog(
    show: Boolean,
    item: ScheduleItem,
    term: String,
    colors: PageColors,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)?,
) {
    val course = item.course
    val weekdays = stringArrayResource(R.array.weekday_long)
    ScheduleDialog(
        show = show,
        title = item.name,
        summary = if (course == null) stringResource(R.string.schedule_personal)
            else term.takeIf { it.isNotBlank() },
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        ) {
            if (course != null) DetailRow(stringResource(R.string.course_detail_teacher), course.teacher, colors)
            course?.let {
                DetailRow(stringResource(R.string.course_detail_code), it.selectionCourseCode, colors)
                val plan = it.compatiblePlanDetails()
                val credits = it.selectionCourseCredits.ifBlank { plan?.credits.orEmpty() }
                val attribute = it.selectionCourseAttribute.ifBlank { plan?.attribute.orEmpty() }
                DetailRow(stringResource(R.string.course_detail_credits), credits, colors)
                DetailRow(stringResource(R.string.course_detail_attribute), attribute, colors)
            }
            DetailRow(stringResource(R.string.schedule_date), "${item.date} · ${weekdays[item.date.dayOfWeek.ordinal]}", colors)
            val time = item.time.label()
            val displayedTime = if (course != null && ScheduleResolver.isExamTimeEstimated(course)) {
                stringResource(R.string.exam_estimated_time, time)
            } else time
            DetailRow(stringResource(R.string.course_detail_time), displayedTime, colors)
            if (course != null) {
                if (item.time != ScheduleResolver.originalTime(course)) {
                    DetailRow(stringResource(R.string.schedule_source_time), ScheduleResolver.originalTime(course).label(), colors)
                } else if (!course.exam) {
                    DetailRow(
                        stringResource(R.string.schedule_source_time),
                        stringResource(R.string.course_detail_time_period_line, weekdays[course.weekday - 1], course.startPeriod, course.endPeriod),
                        colors,
                    )
                }
                val weeks = item.coursePlan?.plan?.weeks?.sorted()?.joinToString(", ") ?: weeksLabel(course)
                DetailRow(stringResource(R.string.course_detail_weeks), weeks, colors)
            }
            DetailRow(stringResource(R.string.course_detail_location), item.room, colors)
            DetailRow(stringResource(R.string.course_detail_note), item.note, colors)
        }
        ScheduleDialogActions(
            confirmText = stringResource(R.string.dialog_got_it),
            onConfirm = onDismiss,
            dismissText = stringResource(R.string.schedule_edit),
            onDismiss = onEdit,
        )
    }
}

@Composable
private fun weeksLabel(course: Course): String {
    if (course.weeks.isEmpty()) return stringResource(R.string.course_detail_weeks_tbd)
    val ranges = course.weeks.sortedBy { it.start }.joinToString(",") { range ->
        if (range.start == range.end) "${range.start}" else "${range.start}-${range.end}"
    }
    return stringResource(R.string.course_detail_weeks_label, ranges)
}

@Composable
internal fun DetailRow(label: String, value: String, colors: PageColors) {
    if (value.isBlank()) return
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (LocalUiMode.current == UiMode.Miuix) {
            MiuixText(label, fontSize = 11.sp, color = colors.onSurfaceVariant)
            MiuixText(value, fontSize = 14.sp, color = colors.onBackground)
        } else {
            Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant)
            Text(value, fontSize = 14.sp, color = colors.onBackground)
        }
    }
}





















































@Composable
private fun WeekdayHeader(
    dates: List<kotlinx.datetime.LocalDate>,
    today: kotlinx.datetime.LocalDate,
    showWeekends: Boolean,
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    colors: PageColors,
    isMaterial: Boolean,
) {
    val days = if (showWeekends) (1..7).toList() else (1..5).toList()
    val weekdayShortLabels = stringArrayResource(R.array.weekday_short)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isMaterial) 38.dp else 42.dp),
    ) {
        val axis = 26.dp
        val column = (maxWidth - axis) / days.size
        days.forEachIndexed { index, d ->
            val date = dates[d - 1]
            val isToday = date == today
            val highlight = animateFloatAsState(
                when {
                    d == selectedDay -> .12f
                    isToday -> .18f
                    else -> 0f
                },
                tween(highlightDuration()), label = "Weekday highlight",
            )
            Column(
                modifier = Modifier
                    .offset(x = axis + column * index)
                    .width(column)
                    .fillMaxHeight()
                    .padding(bottom = if (isMaterial) 3.dp else 0.dp)
                    .clip(if (isMaterial) CircleShape else RoundedCornerShape(9.dp))
                    .border(
                        width = if (isToday && !isMaterial) 1.dp else 0.dp,
                        color = if (isToday) colors.primary.copy(alpha = 0.60f) else Color.Transparent,
                        shape = if (isMaterial) CircleShape else RoundedCornerShape(9.dp),
                    )
                    .drawBehind { drawRect(colors.primary.copy(alpha = highlight.value)) }
                    .clickable { onSelectDay(d) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PageText(
                    text = weekdayShortLabels[d - 1],
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (isToday) colors.primary else colors.onSurfaceVariant,
                )
                PageText(
                    text = WeekMath.shortDate(date),
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = if (isToday) colors.primary else colors.onSurfaceVariant,
                )
                if (isToday) {
                    Box(
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                    )
                }
            }
        }
    }
}
@Composable
private fun MaterialTimetableHeader(
    week: Int,
    rangeLabel: String,
    colors: PageColors,
    isCurrentWeek: Boolean,
    hasTimetable: Boolean,
    onWeekClick: () -> Unit,
    onAdd: (() -> Unit)?,
    onJumpToCurrentWeek: () -> Unit,
) {
    androidx.compose.material3.TopAppBar(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = hasTimetable, onClick = onWeekClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (hasTimetable) {
                        stringResource(R.string.timetable_week_number, week)
                    } else {
                        stringResource(R.string.tab_timetable)
                    },
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                )
                if (hasTimetable) {
                    Text(
                        text = rangeLabel,
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        },
        actions = {
            if (!isCurrentWeek) {
                com.sztu.life.ui.KitTopBarIconButton(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.timetable_jump_current_week),
                    onClick = onJumpToCurrentWeek,
                    roundFeedback = true,
                )
            }
            if (onAdd != null) ScheduleAddButton(onAdd)
        },
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = colors.pageBackground,
            scrolledContainerColor = colors.pageBackground,
        ),
        windowInsets = WindowInsets.statusBars.only(
            androidx.compose.foundation.layout.WindowInsetsSides.Top +
                androidx.compose.foundation.layout.WindowInsetsSides.Horizontal,
        ),
    )
}

@Composable
internal fun RefreshProgress(visible: Boolean, modifier: Modifier = Modifier, delayMillis: Long = 0L) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible && delayMillis > 0) kotlinx.coroutines.delay(delayMillis)
        shown = visible
    }
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        val miuix = LocalUiMode.current == UiMode.Miuix
        val bar = Modifier.fillMaxWidth().height(if (miuix) 2.dp else 4.dp)
        if (miuix) {
            top.yukonga.miuix.kmp.basic.LinearProgressIndicator(bar.progressSemantics(), height = 2.dp)
        } else {
            androidx.compose.material3.LinearProgressIndicator(bar)
        }
    }
}

@Composable
private fun ScheduleAddButton(onAdd: () -> Unit, glass: Boolean = false) {
    KitTopBarIconButton(
        icon = Icons.Rounded.Add,
        contentDescription = stringResource(R.string.schedule_add),
        onClick = onAdd,
        roundFeedback = true,
        glass = glass,
    )
}



















































