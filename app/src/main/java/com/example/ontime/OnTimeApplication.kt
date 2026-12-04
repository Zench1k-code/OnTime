package com.example.ontime

import android.app.Application
import com.example.ontime.alarm.AlarmNotifications
import com.example.ontime.alarm.AlarmScheduler
import com.example.ontime.data.local.AppDatabase
import com.example.ontime.data.repository.AlarmRepository
import com.example.ontime.data.repository.AssignmentRepository
import com.example.ontime.data.repository.LessonRepository
import com.example.ontime.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class OnTimeApplication : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getDatabase(this)
        LessonRepository.init(database.lessonDao())
        AssignmentRepository.init(database.assignmentDao())
        AlarmRepository.init(database.alarmDao())
        SettingsRepository.init(this)
        AlarmNotifications.createChannel(this)
        AlarmScheduler.init(this)

        // Schedules all enabled alarms when the app starts and again after every change
        scope.launch {
            combine(LessonRepository.lessons, AlarmRepository.alarms) { lessons, alarms -> lessons to alarms }
                .collect { (lessons, alarms) -> AlarmScheduler.syncAll(lessons, alarms) }
        }
    }
}
