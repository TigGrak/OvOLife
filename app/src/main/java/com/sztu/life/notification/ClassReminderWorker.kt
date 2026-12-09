package com.sztu.life.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class ClassReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val name = inputData.getString(KEY_NAME) ?: return Result.success()
        val room = inputData.getString(KEY_ROOM).orEmpty()
        val startTime = inputData.getString(KEY_TIME).orEmpty()
        ClassReminderNotifier.notify(applicationContext, name, room, startTime)
        return Result.success()
    }

    companion object {
        const val KEY_NAME = "course_name"
        const val KEY_ROOM = "course_room"
        const val KEY_TIME = "course_start"
    }
}
