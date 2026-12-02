package com.example.ontime.data.file

import android.content.Context
import android.net.Uri
import com.example.ontime.data.model.Lesson
import com.example.ontime.data.model.LessonType
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * One lesson in the JSON file.
 * Fields are nullable because a file from outside can miss some of them.
 */
data class LessonJson(
    val name: String? = null,
    val type: String? = null,      // "LECTURE", "PRACTICE", "LAB", "OTHER"
    val group: String? = null,
    val room: String? = null,
    val dayOfWeek: Int? = null,    // 1 = Monday ... 7 = Sunday
    val startTime: String? = null, // "09:30"
    val endTime: String? = null,
    val note: String? = null
)

/** The whole file: a small header and the list of lessons. */
data class ScheduleJson(
    val app: String = "OnTime",
    val version: Int = 1,
    val lessons: List<LessonJson>? = null
)

object ScheduleFileRepository {

    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val timeRegex = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

    /** Writes all lessons to the file the user has chosen. */
    suspend fun exportLessons(context: Context, uri: Uri, lessons: List<Lesson>) {
        withContext(Dispatchers.IO) {
            val json = gson.toJson(ScheduleJson(lessons = lessons.map { it.toJson() }))
            val stream = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Cannot open the file")
            stream.use { it.write(json.toByteArray()) }
        }
    }

    /** Reads lessons from a JSON file. Wrong lessons in the file are skipped. */
    suspend fun importLessons(context: Context, uri: Uri): List<Lesson> =
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Cannot open the file")
            val json = stream.use { it.readBytes().decodeToString() }
            val file: ScheduleJson? = gson.fromJson(json, ScheduleJson::class.java)
            file?.lessons.orEmpty().mapNotNull { it.toLessonOrNull() }
        }

    private fun Lesson.toJson() = LessonJson(
        name = name,
        type = type.name,
        group = group,
        room = room,
        dayOfWeek = dayOfWeek,
        startTime = startTime,
        endTime = endTime,
        note = note
    )

    /** Returns null when the lesson in the file is not valid. */
    private fun LessonJson.toLessonOrNull(): Lesson? {
        val name = name?.trim().orEmpty()
        val day = dayOfWeek ?: return null
        val start = startTime ?: return null
        val end = endTime ?: return null
        if (name.isEmpty() || day !in 1..7) return null
        if (!timeRegex.matches(start) || !timeRegex.matches(end) || start >= end) return null

        return Lesson(
            id = 0,
            name = name,
            type = LessonType.entries.find { it.name == type } ?: LessonType.OTHER,
            group = group.orEmpty(),
            room = room.orEmpty(),
            dayOfWeek = day,
            startTime = start,
            endTime = end,
            note = note.orEmpty()
        )
    }
}