package com.sztu.life.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.ovolife.app.R
import com.sztu.life.timetable.model.Course

class WidgetCourseService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        WidgetCourseFactory(applicationContext)
}

class WidgetCourseFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private var courses: List<Course> = emptyList()
    private var tomorrow = false
    private var night = false

    override fun onCreate() = refresh()

    override fun onDataSetChanged() = refresh()

    private fun refresh() {
        val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
        tomorrow = prefs.getBoolean("show_tomorrow", false)
        val appPrefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val mode = appPrefs.getInt("color_mode", 0)
        val systemNight = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        night = mode == 2 || mode == 3 || (mode == 0 && systemNight)
        courses = WidgetData.courses(context, tomorrow)
    }

    override fun onDestroy() {
        courses = emptyList()
    }

    override fun getCount(): Int = courses.size

    override fun getViewAt(position: Int): RemoteViews? {
        val course = courses.getOrNull(position) ?: return null
        val row = RemoteViews(context.packageName, R.layout.widget_course_item)
        val title = if (night) 0xFFFFFFFF.toInt() else 0xFF1B1B1F.toInt()
        val subtitle = if (night) 0xFFA8A8B0.toInt() else 0xFF5A5A63.toInt()
        val done = WidgetData.isCompleted(course, tomorrow)
        row.setTextViewText(R.id.course_name, course.name)
        row.setTextViewText(
            R.id.course_time,
            "${com.sztu.life.timetable.domain.WeekMath.period(course.startPeriod)?.start.orEmpty()} · ${course.room}",
        )
        row.setTextColor(R.id.course_name, title)
        row.setTextColor(R.id.course_time, subtitle)
        row.setTextColor(R.id.course_badge, subtitle)
        row.setInt(
            R.id.course_bar,
            "setBackgroundColor",
            if (done) android.graphics.Color.GRAY else WidgetData.colorFor(course),
        )
        row.setViewVisibility(R.id.course_badge, if (done) android.view.View.VISIBLE else android.view.View.GONE)
        return row
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false
}

