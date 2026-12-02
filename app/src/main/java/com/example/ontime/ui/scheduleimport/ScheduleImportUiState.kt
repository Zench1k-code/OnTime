package com.example.ontime.ui.scheduleimport

import com.example.ontime.data.model.Lesson

sealed interface ScheduleImportUiState {
    /** Nothing is happening, the screen shows the buttons. */
    data object Idle : ScheduleImportUiState

    /** Reading a picture or a file. */
    data class Working(val message: String) : ScheduleImportUiState

    /** Lessons were found, the user checks them before they are added. */
    data class Preview(val lessons: List<Lesson>, val source: String) : ScheduleImportUiState

    /** Something finished well, for example "Added 15 lessons". */
    data class Message(val text: String) : ScheduleImportUiState

    data class Error(val message: String) : ScheduleImportUiState
}