package com.sztu.life.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.ColorFilter
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.currentState
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ovolife.app.R
import com.ovolife.app.ui.MainActivity
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.domain.WeekMath
import com.sztu.life.timetable.model.Course
import kotlinx.datetime.plus

class TodayTimetableWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val preferences = FeaturePreferencesStore(context).values.value
        val timetable = TimetableStore(context).timetable.value
        provideContent {
            val widgetState = currentState<androidx.datastore.preferences.core.Preferences>()
            val showTomorrow = widgetState[SHOW_TOMORROW] ?: false
            val dayOffset = if (showTomorrow) 1 else 0
            GlanceTheme {
                WidgetContent(
                    context = context,
                    timetable = timetable,
                    courses = coursesForDay(
                        timetable.courses,
                        dayOffset,
                        preferences.showWeekends,
                        if (preferences.semesterStart.isNotBlank()) preferences.semesterStart else timetable.firstMonday,
                    ),
                    showTomorrow = showTomorrow,
                )
            }
        }
    }

    private fun coursesForDay(
        courses: List<Course>,
        dayOffset: Int,
        showWeekends: Boolean,
        firstMonday: String,
    ): List<Course> {
        val target = WeekMath.today().plus(dayOffset, kotlinx.datetime.DateTimeUnit.DAY)
        val weekday = target.dayOfWeek.ordinal + 1
        if (!showWeekends && weekday > 5) return emptyList()
        val baseline = runCatching { kotlinx.datetime.LocalDate.parse(firstMonday) }.getOrNull()
        val week = WeekMath.weekNumber(baseline, target)
        return courses
            .filter { it.weekday == weekday && (week < 1 || it.activeIn(week)) }
            .sortedBy { it.startPeriod }
    }
}

class TodayTimetableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayTimetableWidget()
}

class OpenCampusAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.startActivity(
            Intent(context, MainActivity::class.java).apply {
                putExtra("page", 1)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
        )
    }
}

class ShowTodayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply { this[SHOW_TOMORROW] = false }
        }
        TodayTimetableWidget().update(context, glanceId)
    }
}

class ShowTomorrowAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply { this[SHOW_TOMORROW] = true }
        }
        TodayTimetableWidget().update(context, glanceId)
    }
}

class ToggleTomorrowAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                this[SHOW_TOMORROW] = !(this[SHOW_TOMORROW] ?: false)
            }
        }
        TodayTimetableWidget().update(context, glanceId)
    }
}

private val SHOW_TOMORROW = androidx.datastore.preferences.core.booleanPreferencesKey("show_tomorrow")

@androidx.compose.runtime.Composable
private fun WidgetContent(
    context: Context,
    timetable: com.sztu.life.timetable.model.Timetable,
    courses: List<Course>,
    showTomorrow: Boolean,
) {
    val colors = GlanceTheme.colors
    val now = WeekMath.now()
    val nowMinutes = now.hour * 60 + now.minute
    val completed = courses.filter { course ->
        val end = WeekMath.period(course.endPeriod)?.end ?: return@filter false
        val parts = end.split(":")
        val endMinutes = (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
        !showTomorrow && nowMinutes >= endMinutes
    }.toSet()
    val remaining = courses.size - completed.size

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(colors.surface)
            .cornerRadius(20.dp)
            .padding(12.dp),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (showTomorrow) "明日课程" else "今日课程",
                style = TextStyle(
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
                    .clickable(actionStartActivity<MainActivity>()),
            )
            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .clickable(actionRunCallback<ToggleTomorrowAction>())
                    .cornerRadius(18.dp)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(
                        if (showTomorrow) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right,
                    ),
                    contentDescription = if (showTomorrow) "回到今天" else "查看明天",
                    modifier = GlanceModifier.size(22.dp),
                    colorFilter = ColorFilter.tint(colors.primary),
                )
            }
            Spacer(GlanceModifier.width(4.dp))
            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .clickable(actionRunCallback<OpenCampusAction>())
                    .cornerRadius(18.dp)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_qr_code),
                    contentDescription = "校园码",
                    modifier = GlanceModifier.size(22.dp),
                    colorFilter = ColorFilter.tint(colors.primary),
                )
            }
        }
        Text(
            text = if (timetable.term.isBlank()) "OvOLife" else timetable.term,
            style = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp),
            modifier = GlanceModifier.padding(top = 1.dp),
        )
        Spacer(GlanceModifier.height(6.dp))
        if (courses.isEmpty()) {
            Text(
                text = "没有课程",
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp),
                modifier = GlanceModifier.padding(top = 8.dp),
            )
        } else {
            androidx.glance.appwidget.lazy.LazyColumn {
                items(courses.size) { index ->
                    val course = courses[index]
                    val isCompleted = course in completed
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .width(4.dp)
                                .height(26.dp)
                                .cornerRadius(2.dp)
                                .background(
                                    ColorProvider(
                                        if (isCompleted) Color(0xFF9E9E9E)
                                        else courseColor(course),
                                    ),
                                ),
                        ) {}
                        Spacer(GlanceModifier.width(8.dp))
                        Column(modifier = GlanceModifier.width(150.dp)) {
                            Text(
                                text = course.name,
                                style = TextStyle(
                                    color = if (isCompleted) colors.onSurfaceVariant else colors.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = "${WeekMath.period(course.startPeriod)?.start.orEmpty()} · ${course.room}",
                                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 9.sp),
                                maxLines = 1,
                            )
                        }
                        if (isCompleted) {
                            Text(
                                text = "已结束",
                                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 9.sp),
                            )
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = if (remaining > 0) "还剩 $remaining 节" else "今天的课已结束",
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp),
            )
        }
    }
}

private fun courseColor(course: Course): Color {
    val palette = listOf(
        Color(0xFF3B82F6),
        Color(0xFF10B981),
        Color(0xFF8B5CF6),
        Color(0xFFF59E0B),
        Color(0xFFEC4899),
        Color(0xFF06B6D4),
        Color(0xFF84CC16),
        Color(0xFFF97316),
    )
    return palette[kotlin.math.abs(course.name.hashCode()) % palette.size]
}














