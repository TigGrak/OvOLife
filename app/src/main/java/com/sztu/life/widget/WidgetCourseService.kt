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

    override fun onCreate() = refresh()

    override fun onDataSetChanged() = refresh()

    private fun refresh() {
        val prefs = context.getSharedPreferences("widget_state", Context.MODE_PRIVATE)
        tomorrow = prefs.getBoolean("show_tomorrow", false)
        courses = WidgetData.courses(context, tomorrow)
    }

    override fun onDestroy() {
        courses = emptyList()
    }

    override fun getCount(): Int = courses.size

    override fun getViewAt(position: Int): RemoteViews? {
        val course = courses.getOrNull(position) ?: return null
        val row = RemoteViews(context.packageName, R.layout.widget_course_item)
        val done = WidgetData.isCompleted(course, tomorrow)
        row.setTextViewText(R.id.course_name, course.name)
        row.setTextViewText(
            R.id.course_time,
            "${com.sztu.life.timetable.domain.WeekMath.period(course.startPeriod)?.start.orEmpty()} · ${course.room}",
        )
        fun cs(colorRes: Int) = android.content.res.ColorStateList.valueOf(context.getColor(colorRes))
        row.setColorStateList(
            R.id.course_name,
            "setTextColor",
            cs(R.color.widget_title_light),
            cs(R.color.widget_title_night),
        )
        row.setColorStateList(
            R.id.course_time,
            "setTextColor",
            cs(R.color.widget_subtitle_light),
            cs(R.color.widget_subtitle_night),
        )
        row.setColorStateList(
            R.id.course_badge,
            "setTextColor",
            cs(R.color.widget_subtitle_light),
            cs(R.color.widget_subtitle_night),
        )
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




