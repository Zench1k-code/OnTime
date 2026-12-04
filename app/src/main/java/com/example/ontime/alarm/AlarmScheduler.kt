package com.example.ontime.alarm

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.ontime.data.model.Lesson
import com.example.ontime.data.model.LessonAlarm
import com.example.ontime.util.minutesUntilRing
import java.util.Calendar
import java.util.concurrent.TimeUnit

private const val WEEK_MILLIS = 7 * 24 * 60 * 60 * 1000L

/**
 * Milliseconds until the alarm rings. [minutesUntil] comes from minutesUntilRing(),
 * which ignores seconds, so the seconds already passed in this minute are taken away.
 * If the ring minute has already started, the alarm rings next week.
 */
fun delayMillis(minutesUntil: Int, secondsIntoMinute: Int): Long {
    val millis = minutesUntil * 60_000L - secondsIntoMinute * 1000L
    return if (millis < 0) millis + WEEK_MILLIS else millis
}

// One unique work per lesson. It repeats every week because the schedule repeats every week.
object AlarmScheduler {

    private lateinit var workManager: WorkManager

    // Lessons seen in the last sync, to find the ones that were deleted since then
    private var knownLessonIds = emptySet<Int>()

    fun init(context: Context) {
        workManager = WorkManager.getInstance(context)
    }

    private fun workName(lessonId: Int) = "lesson_alarm_$lessonId"

    fun schedule(lesson: Lesson, alarm: LessonAlarm) {
        val minutes = minutesUntilRing(lesson.dayOfWeek, lesson.startTime, alarm.minutesBefore)
        val delay = delayMillis(minutes, Calendar.getInstance().get(Calendar.SECOND))

        val request = PeriodicWorkRequestBuilder<AlarmWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    AlarmWorker.KEY_LESSON_ID to lesson.id,
                    AlarmWorker.KEY_NAME to lesson.name,
                    AlarmWorker.KEY_ROOM to lesson.room,
                    AlarmWorker.KEY_START_TIME to lesson.startTime,
                    AlarmWorker.KEY_MINUTES_BEFORE to alarm.minutesBefore
                )
            )
            .build()

        // A new time replaces the old work of the same lesson
        workManager.enqueueUniquePeriodicWork(
            workName(lesson.id),
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            request
        )
    }

    fun cancel(lessonId: Int) {
        workManager.cancelUniqueWork(workName(lessonId))
    }

    // Called when the app starts and every time lessons or alarms change
    // (alarm saved or turned on/off, lesson added, edited or deleted, schedule imported).
    fun syncAll(lessons: List<Lesson>, alarms: Map<Int, LessonAlarm>) {
        lessons.forEach { lesson ->
            val alarm = alarms[lesson.id] ?: LessonAlarm(lesson.id)
            if (alarm.isEnabled) schedule(lesson, alarm) else cancel(lesson.id)
        }
        val currentIds = lessons.map { it.id }.toSet()
        (knownLessonIds - currentIds).forEach { cancel(it) }
        knownLessonIds = currentIds
    }
}
