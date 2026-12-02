package com.example.ontime.ui.scheduleimport

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ontime.data.file.ScheduleFileRepository
import com.example.ontime.data.model.Lesson
import com.example.ontime.data.repository.AlarmRepository
import com.example.ontime.data.repository.AssignmentRepository
import com.example.ontime.data.repository.LessonRepository
import com.example.ontime.data.scan.OcrWord
import com.example.ontime.data.scan.ScheduleParser
import com.example.ontime.data.scan.TextScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ScheduleImportViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<ScheduleImportUiState>(ScheduleImportUiState.Idle)
    val uiState: StateFlow<ScheduleImportUiState> = _uiState.asStateFlow()

    /** Export is possible only when there is at least one lesson. */
    val hasLessons: StateFlow<Boolean> = LessonRepository.lessons
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val context get() = getApplication<Application>()

    // ---------- Screenshot and PDF ----------

    fun scanScreenshot(uri: Uri) {
        scan(source = "screenshot") { TextScanner.readWords(context, uri) }
    }

    fun scanPdf(uri: Uri) {
        scan(source = "PDF") { TextScanner.readWordsFromPdf(context, uri) }
    }

    private fun scan(source: String, readWords: suspend () -> List<OcrWord>) {
        _uiState.value = ScheduleImportUiState.Working("Reading the $source...")
        viewModelScope.launch {
            _uiState.value = try {
                val lessons = ScheduleParser.parse(readWords())
                if (lessons.isEmpty()) {
                    ScheduleImportUiState.Error(
                        "No lessons were found. The $source must show the whole timetable " +
                                "with the days (Mo, Tu ...) and the time column."
                    )
                } else {
                    ScheduleImportUiState.Preview(lessons, source = source)
                }
            } catch (e: Exception) {
                ScheduleImportUiState.Error("Could not read the $source.")
            }
        }
    }

    // ---------- JSON ----------

    fun importJson(uri: Uri) {
        _uiState.value = ScheduleImportUiState.Working("Reading the file...")
        viewModelScope.launch {
            _uiState.value = try {
                val lessons = ScheduleFileRepository.importLessons(context, uri)
                if (lessons.isEmpty()) {
                    ScheduleImportUiState.Error("There are no lessons in this file.")
                } else {
                    ScheduleImportUiState.Preview(lessons, source = "file")
                }
            } catch (e: Exception) {
                ScheduleImportUiState.Error("This is not an OnTime schedule file.")
            }
        }
    }

    fun exportJson(uri: Uri) {
        val lessons = LessonRepository.lessons.value
        if (lessons.isEmpty()) {
            _uiState.value = ScheduleImportUiState.Error("There are no lessons to export.")
            return
        }
        _uiState.value = ScheduleImportUiState.Working("Saving the file...")
        viewModelScope.launch {
            _uiState.value = try {
                ScheduleFileRepository.exportLessons(context, uri, lessons)
                ScheduleImportUiState.Message("Saved ${lessonsText(lessons.size)} to the file.")
            } catch (e: Exception) {
                ScheduleImportUiState.Error("Could not save the file.")
            }
        }
    }

    // ---------- Preview and delete ----------

    fun removeFromPreview(lesson: Lesson) {
        val state = _uiState.value as? ScheduleImportUiState.Preview ?: return
        val left = state.lessons - lesson
        _uiState.value = if (left.isEmpty()) ScheduleImportUiState.Idle else state.copy(lessons = left)
    }

    fun addPreviewLessons() {
        val state = _uiState.value as? ScheduleImportUiState.Preview ?: return
        val existing = LessonRepository.lessons.value
        // A lesson that is already in the schedule is not added twice
        val newLessons = state.lessons.filter { lesson -> existing.none { it.isSameAs(lesson) } }
        newLessons.forEach { LessonRepository.addLesson(it) }

        val skipped = state.lessons.size - newLessons.size
        val text = buildString {
            append("Added ${lessonsText(newLessons.size)}.")
            if (skipped > 0) append(" ${lessonsText(skipped)} were already in the schedule.")
        }
        _uiState.value = ScheduleImportUiState.Message(text)
    }

    fun deleteAllLessons() {
        val lessons = LessonRepository.lessons.value
        // Assignments and alarms of a lesson are deleted with it, the same as on the lesson screen
        lessons.forEach { lesson ->
            AssignmentRepository.deleteAssignmentsOfLesson(lesson.id)
            AlarmRepository.deleteAlarm(lesson.id)
        }
        LessonRepository.deleteAllLessons()
        _uiState.value = ScheduleImportUiState.Message("Deleted ${lessonsText(lessons.size)}.")
    }

    fun dismiss() {
        _uiState.value = ScheduleImportUiState.Idle
    }

    private fun Lesson.isSameAs(other: Lesson): Boolean =
        name == other.name && dayOfWeek == other.dayOfWeek && startTime == other.startTime

    private fun lessonsText(count: Int): String = if (count == 1) "1 lesson" else "$count lessons"
}
