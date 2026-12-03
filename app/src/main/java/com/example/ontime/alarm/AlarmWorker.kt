package com.example.ontime.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

// Runs when a lesson alarm rings and shows a notification like "CSS 341 in 10 min"
class AlarmWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val lessonId = inputData.getInt(KEY_LESSON_ID, -1)
        val name = inputData.getString(KEY_NAME) ?: return Result.failure()
        val room = inputData.getString(KEY_ROOM).orEmpty()
        val startTime = inputData.getString(KEY_START_TIME).orEmpty()
        val minutesBefore = inputData.getInt(KEY_MINUTES_BEFORE, 0)

        val title = if (minutesBefore == 0) "$name starts now" else "$name in $minutesBefore min"
        val text = if (room.isBlank()) "Starts at $startTime" else "Room $room, starts at $startTime"

        AlarmNotifications.show(applicationContext, lessonId, title, text)
        return Result.success()
    }

    companion object {
        const val KEY_LESSON_ID = "lessonId"
        const val KEY_NAME = "name"
        const val KEY_ROOM = "room"
        const val KEY_START_TIME = "startTime"
        const val KEY_MINUTES_BEFORE = "minutesBefore"
    }
}
