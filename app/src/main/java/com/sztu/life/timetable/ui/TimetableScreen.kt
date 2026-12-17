package com.sztu.life.timetable.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as MaterialThemeButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.ovolife.app.ui.theme.LocalEnableFloatingBottomBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.sztu.life.timetable.data.FeaturePreferences
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import com.sztu.life.timetable.model.Timetable
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.KitTopBarIconButton
import com.sztu.life.ui.KitTopBarRefreshButton
import com.sztu.life.ui.PageColors
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults as MiuixTopAppBarDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val courseColors = listOf(
    Color(0xFF3B82F6),
    Color(0xFF10B981),
    Color(0xFF8B5CF6),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
    Color(0xFF06B6D4),
    Color(0xFF84CC16),
    Color(0xFFF97316),
)


@Composable
fun TimetableContent(
    timetable: Timetable,
    preferences: FeaturePreferences,
    colors: PageColors,
    onImport: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    var today by remember { mutableStateOf(WeekMath.today()) }
    var nowTime by remember { mutableStateOf(WeekMath.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            today = WeekMath.today()
            nowTime = WeekMath.now()
        }
    }
    val firstMonday = WeekMath.parseDate(preferences.semesterStart)
        ?: WeekMath.parseDate(timetable.firstMonday)
    val currentWeek = WeekMath.weekNumber(firstMonday, today).let { if (it <= 0) 1 else it }
    val maxWeek = remember(timetable) {
        timetable.courses.flatMap { it.weeks }.maxOfOrNull { it.end }?.coerceAtLeast(1) ?: 16
    }
    val coursesByWeek = remember(timetable.revision, maxWeek) {
        (1..maxWeek).associateWith { week -> timetable.courses.filter { it.activeIn(week) } }
    }
    val weekPagerState = rememberPagerState(
        initialPage = (currentWeek - 1).coerceIn(0, maxWeek - 1),
        pageCount = { maxWeek },
    )
    val week = weekPagerState.currentPage + 1
    val scope = rememberCoroutineScope()
    val visibleDays = if (preferences.showWeekends) 7 else 5
    val defaultDay = (today.dayOfWeek.ordinal + 1).coerceIn(1, visibleDays)
    var selectedDay by rememberSaveable { mutableIntStateOf(defaultDay) }
    var showWeekPicker by remember { mutableStateOf(false) }
    var selectedCourse by remember { mutableStateOf<Course?>(null) }

    LaunchedEffect(timetable.revision) {
        weekPagerState.animateScrollToPage((currentWeek - 1).coerceIn(0, maxWeek - 1))
    }
    LaunchedEffect(today) {
        if (weekPagerState.currentPage != (currentWeek - 1).coerceIn(0, maxWeek - 1)) {
            weekPagerState.animateScrollToPage((currentWeek - 1).coerceIn(0, maxWeek - 1))
        }
    }

    val isMaterial = LocalUiMode.current == UiMode.Material
    val headerBackdrop = rememberTimetableBackdrop(
        enabled = !isMaterial && !timetable.isEmpty && LocalEnableBlur.current && isRuntimeShaderSupported(),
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

    Box(modifier.fillMaxSize()) {
        if (timetable.isEmpty) {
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
                    showWeekends = preferences.showWeekends,
                    courses = coursesByWeek[pageWeek].orEmpty(),
                    nowTime = nowTime,
                    selectedDay = selectedDay.coerceIn(1, visibleDays),
                    colors = colors,
                    onSelectDay = { selectedDay = it },
                    onCourseClick = { selectedCourse = it },
                    modifier = Modifier.fillMaxSize(),
                    bottomInset = if (LocalEnableFloatingBottomBar.current) contentBottomPadding else 0.dp,
                    topInset = headerInset,
                    gridScroll = sharedGridScroll,
                )
            }
        }

        val dates = WeekMath.datesOfWeek(firstMonday, week)
        val weekdayStrip: @Composable () -> Unit = {
            Column {
                Spacer(Modifier.height(4.dp))
                if (timetable.isEmpty) {
                    Spacer(Modifier.height(weekdayHeight))
                } else {
                    WeekdayHeader(
                        dates = dates,
                        today = today,
                        showWeekends = preferences.showWeekends,
                        selectedDay = selectedDay,
                        onSelectDay = { selectedDay = it },
                        colors = colors,
                        isMaterial = isMaterial,
                    )
                }
            }
        }
        val onJumpToCurrentWeek: () -> Unit = {
            scope.launch {
                weekPagerState.animateScrollToPage((currentWeek - 1).coerceIn(0, maxWeek - 1))
            }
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
                    hasTimetable = !timetable.isEmpty,
                    refreshing = refreshing,
                    onWeekClick = { showWeekPicker = true },
                    onRefresh = onRefresh,
                    onJumpToCurrentWeek = onJumpToCurrentWeek,
                )
                weekdayStrip()
            } else {
                MiuixTimetableHeader(
                    week = week,
                    rangeLabel = WeekMath.rangeLabel(dates),
                    colors = colors,
                    isCurrentWeek = week == currentWeek,
                    hasTimetable = !timetable.isEmpty,
                    refreshing = refreshing,
                    scrolled = sharedGridScroll.canScrollBackward,
                    backdrop = headerBackdrop,
                    onWeekClick = { showWeekPicker = true },
                    onRefresh = onRefresh,
                    onJumpToCurrentWeek = onJumpToCurrentWeek,
                    weekdayStrip = weekdayStrip,
                )
            }
        }
    }

    WeekPickerDialog(
        show = showWeekPicker,
        currentWeek = currentWeek,
            maxWeek = maxWeek,
            selectedWeek = week,
            colors = colors,
            onDismiss = { showWeekPicker = false },
            onSelect = { selected ->
                scope.launch {
                    weekPagerState.animateScrollToPage((selected - 1).coerceIn(0, maxWeek - 1))
                }
                scope.launch {
                    kotlinx.coroutines.delay(150)
                    showWeekPicker = false
                }
            },
        )

    var lastCourse by remember { mutableStateOf<Course?>(null) }
    LaunchedEffect(selectedCourse) {
        if (selectedCourse != null) lastCourse = selectedCourse
    }
    lastCourse?.let { course ->
        CourseDetailDialog(
            show = selectedCourse != null,
            course = course,
            term = timetable.term,
            colors = colors,
            onDismiss = { selectedCourse = null },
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
    refreshing: Boolean,
    scrolled: Boolean,
    backdrop: LayerBackdrop?,
    onWeekClick: () -> Unit,
    onRefresh: () -> Unit,
    onJumpToCurrentWeek: () -> Unit,
    weekdayStrip: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val actionWidth = if (isCurrentWeek) 64.dp else 116.dp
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
                            Icon(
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
                        KitTopBarRefreshButton(
                            refreshing = refreshing,
                            contentDescription = stringResource(R.string.timetable_refresh_action),
                            onRefresh = onRefresh,
                            roundFeedback = true,
                        )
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
    courses: List<Course>,
    nowTime: kotlinx.datetime.LocalTime,
    selectedDay: Int,
    colors: PageColors,
    onSelectDay: (Int) -> Unit,
    onCourseClick: (Course) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    topInset: Dp = 0.dp,
    gridScroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
) {
    val isMaterial = LocalUiMode.current == UiMode.Material
    val days = if (showWeekends) (1..7).toList() else (1..5).toList()
    val coursesByDay = remember(courses) { courses.groupBy { it.weekday } }
    val hourCount = 24
    Box(modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val viewport = maxHeight
            val hourHeight = 54.dp
            val density = androidx.compose.ui.platform.LocalDensity.current
            LaunchedEffect(viewport, hourCount) {
                if (com.ovolife.app.templateApp.services.timetableAutoCentered) return@LaunchedEffect
                val position = (WeekMath.now().hour * 60 + WeekMath.now().minute) / 60f
                if (position != null) {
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
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The child grid owns vertical flings; attaching here keeps the week pager
                    // (including its precomposed neighbours) out of this haptic path.
                    .then(
                        if (!isMaterial && days.any(coursesByDay::containsKey)) Modifier.scrollEndHaptic()
                        else Modifier,
                    )
                    .verticalScroll(gridScroll),
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().height(topInset + hourHeight * hourCount + bottomInset),
                ) {
                    val axisWidth = 26.dp
                    val columnWidth = (maxWidth - axisWidth) / days.size
            val todayIndex = days.indexOfFirst { dates[it - 1] == today }
            val isCurrentWeek = today in dates
            val nowMinutes = nowTime.hour * 60 + nowTime.minute
            val timePosition = nowMinutes / 60f
            val selectedIndex = days.indexOf(selectedDay)
            if (selectedIndex >= 0 && selectedIndex != todayIndex) {
                Box(
                    modifier = Modifier
                        .offset(x = axisWidth + columnWidth * selectedIndex, y = topInset)
                        .width(columnWidth)
                        .height(hourHeight * hourCount)
                        .background(colors.primary.copy(alpha = 0.06f)),
                )
            }
            if (todayIndex >= 0) {
                Box(
                    modifier = Modifier
                        .offset(x = axisWidth + columnWidth * todayIndex, y = topInset)
                        .width(columnWidth)
                        .height(hourHeight * hourCount)
                        .background(colors.primary.copy(alpha = 0.12f)),
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val axisPx = axisWidth.toPx()
                val hourPx = hourHeight.toPx()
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
                    Text(
                        text = if (hour == hourCount) "24:00" else "%02d:00".format(hour),
                        fontSize = 5.sp,
                        lineHeight = 7.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }

            days.forEachIndexed { dayIndex, d ->
                coursesByDay[d].orEmpty().forEach { course ->
                    val color = courseColors[kotlin.math.abs(course.name.hashCode()) % courseColors.size]
                    Box(
                        modifier = Modifier
                            .offset(
                                x = axisWidth + (maxWidth - axisWidth) / days.size * dayIndex + 1.dp,
                                y = topInset + hourHeight * (periodStartMinutes(course) / 60f),
                            )
                            .width((maxWidth - axisWidth) / days.size - 2.dp)
                            .height(
                                (hourHeight * ((periodEndMinutes(course) - periodStartMinutes(course)) / 60f))
                                    .coerceAtLeast(42.dp) - 2.dp,
                            )
                            .padding(1.dp)
                            .clip(RoundedCornerShape(if (isMaterial) 12.dp else 8.dp))
                            .background(color.copy(alpha = if (isMaterial) 0.26f else 0.32f))
                            .then(
                                if (isMaterial) {
                                    Modifier
                                } else {
                                    Modifier.border(
                                        0.9.dp,
                                        color.copy(alpha = 0.85f),
                                        RoundedCornerShape(8.dp),
                                    )
                                },
                            )
                            .clickable { onCourseClick(course) }
                            .padding(start = 4.dp, end = 4.dp, top = 3.dp, bottom = 1.dp),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val lineHeightDp = 10.dp
                            val metaLineHeightDp = 7.dp
                            val gap = 1.dp
                            val startTime = WeekMath.period(course.startPeriod)?.start.orEmpty()
                            val available = (maxHeight - 2.dp).coerceAtLeast(lineHeightDp)
                            val nameLines = (
                                (available - metaLineHeightDp * 2 - gap * 2) / lineHeightDp
                                ).toInt().coerceIn(2, 12)
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                if (startTime.isNotBlank()) {
                                    Text(
                                        text = startTime,
                                        fontSize = 6.5.sp,
                                        lineHeight = 7.sp,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = course.name,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = if (isMaterial) FontWeight.Medium else FontWeight.SemiBold,
                                    color = colors.onBackground,
                                    maxLines = nameLines,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (course.room.isNotBlank()) {
                                    Text(
                                        text = course.room,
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

            if (timePosition >= 0f) {
                val lineY = hourHeight * timePosition
                if (todayIndex >= 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = axisWidth + columnWidth * todayIndex, y = topInset + lineY)
                            .width(columnWidth)
                            .height(2.dp)
                            .background(colors.primary),
                    )
                }
                if (isCurrentWeek) {
                    Box(
                        modifier = Modifier
                            .offset(x = 4.dp, y = topInset + lineY - 4.dp)
                            .width(18.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = buildString {
                                append(nowTime.hour.toString().padStart(2, '0'))
                                append(":")
                                append(nowTime.minute.toString().padStart(2, '0'))
                            },
                            fontSize = 5.sp,
                            lineHeight = 7.sp,
                            color = colors.onPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }            }
                }
            }
        }
    }
}

@Composable
fun TimetableEmptyState(colors: PageColors, onImport: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(colors.pageBackground)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FileDownload,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.timetable_empty_title), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.timetable_empty_subtitle),
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onImport) {
                Text(stringResource(R.string.timetable_empty_action), color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun WeekPickerDialog(
    show: Boolean,
    currentWeek: Int,
    maxWeek: Int,
    selectedWeek: Int,
    colors: PageColors,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AppDialog(
        show = show,
        title = stringResource(R.string.timetable_week_picker_title),
        summary = stringResource(R.string.timetable_week_picker_summary, maxWeek),
        onDismissRequest = onDismiss,
    ) {
        val rows = (1..maxWeek).chunked(5)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    row.forEach { w ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    when {
                                        w == selectedWeek -> colors.primary
                                        w == currentWeek -> colors.primaryContainer
                                        else -> colors.primary.copy(alpha = 0.08f)
                                    },
                                )
                                .border(
                                    width = 0.5.dp,
                                    color = if (w == selectedWeek) colors.primary else colors.outline.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(9.dp),
                                )
                                .clickable { onSelect(w) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$w",
                                fontSize = 14.sp,
                                color = when {
                                    w == selectedWeek -> colors.onPrimary
                                    w == currentWeek -> colors.onPrimaryContainer
                                    else -> colors.onBackground
                                },
                            )
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        AppDialogActions(
            confirmText = stringResource(R.string.dialog_close),
            onConfirm = onDismiss,
            onDismiss = null,
            topPadding = 6.dp,
        )
    }
}
@Composable
private fun CourseDetailDialog(
    show: Boolean,
    course: Course,
    term: String,
    colors: PageColors,
    onDismiss: () -> Unit,
) {
    val weekdayLabels = stringArrayResource(R.array.weekday_long)
    val timePeriodLabel = stringResource(
        R.string.course_detail_time_period_line,
        weekdayLabels.getOrElse(course.weekday - 1) { "" },
        course.startPeriod,
        course.endPeriod,
    )
    val weeksLabel = weeksLabel(course)
    AppDialog(
        show = show,
        title = course.name,
        summary = if (term.isNotBlank()) term else null,
        onDismissRequest = onDismiss,
    ) {
        DetailRow(stringResource(R.string.course_detail_teacher), course.teacher, colors)
        DetailRow(
            stringResource(R.string.course_detail_time),
            buildString {
                append(timePeriodLabel)
                val start = WeekMath.period(course.startPeriod)
                val end = WeekMath.period(course.endPeriod)
                if (start != null && end != null) append(" · ${start.start}-${end.end}")
            },
            colors,
        )
        DetailRow(stringResource(R.string.course_detail_location), course.room, colors)
        DetailRow(stringResource(R.string.course_detail_weeks), weeksLabel, colors)
        if (course.note.isNotBlank()) {
            DetailRow(stringResource(R.string.course_detail_note), course.note, colors)
        }
        AppDialogActions(
            confirmText = stringResource(R.string.dialog_got_it),
            onConfirm = onDismiss,
            onDismiss = null,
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
private fun DetailRow(label: String, value: String, colors: PageColors) {
    if (value.isBlank()) return
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant)
        Text(value, fontSize = 14.sp, color = colors.onBackground)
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
                    .background(
                        when {
                            d == selectedDay -> colors.primary.copy(alpha = 0.12f)
                            isToday -> colors.primary.copy(alpha = 0.18f)
                            else -> Color.Transparent
                        },
                    )
                    .clickable { onSelectDay(d) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = weekdayShortLabels[d - 1],
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (isToday) colors.primary else colors.onSurfaceVariant,
                )
                Text(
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
    refreshing: Boolean,
    onWeekClick: () -> Unit,
    onRefresh: () -> Unit,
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
            if (hasTimetable) {
                if (refreshing) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.onSurfaceVariant,
                            strokeWidth = 2.dp,
                        )
                    }
                } else {
                    com.sztu.life.ui.KitTopBarIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.timetable_refresh_action),
                        onClick = onRefresh,
                        roundFeedback = true,
                    )
                }
            }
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








private fun periodStartMinutes(course: Course): Int =
    WeekMath.period(course.startPeriod)?.start?.let(::timeToMinutes) ?: 0

private fun periodEndMinutes(course: Course): Int =
    WeekMath.period(course.endPeriod)?.end?.let(::timeToMinutes)
        ?: (periodStartMinutes(course) + 45)

private fun periodTimeStartMinutes(period: com.sztu.life.timetable.domain.PeriodTime): Int =
    timeToMinutes(period.start)

private fun periodTimeEndMinutes(period: com.sztu.life.timetable.domain.PeriodTime): Int =
    timeToMinutes(period.end)

private fun timeToMinutes(value: String): Int {
    val parts = value.split(":")
    return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
        (parts.getOrNull(1)?.toIntOrNull() ?: 0)
}



















































