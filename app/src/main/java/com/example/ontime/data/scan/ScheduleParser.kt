package com.example.ontime.data.scan

import com.example.ontime.data.model.Lesson
import com.example.ontime.data.model.LessonType
import kotlin.math.abs
import kotlin.math.roundToInt

/** One recognized word and where it is on the picture. */
data class OcrWord(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = bottom - top
}

/**
 * Turns the words of a timetable screenshot into lessons.
 * The timetable has days as columns (Mo ... Su) and hours as rows (08:30 / 09:20 ...).
 */
object ScheduleParser {

    private val dayNames = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val timeRegex = Regex("^(\\d{1,2})[:.-](\\d{2})$")
    private val subjectRegex = Regex("^[A-Z]{2,4}$")
    private val numberRegex = Regex("^\\d{3}[A-Z]?$")
    private val joinedCodeRegex = Regex("^([A-Z]{2,4})(\\d{3})$")
    private val groupRegex = Regex("\\[?(\\d{1,2})[-.](\\w)]?")
    private val roomRegex = Regex("([A-Z]{1,3}) ?(\\d{1,3})")

    private const val LESSON_MINUTES = 50

    fun parse(words: List<OcrWord>): List<Lesson> {
        val columns = findDayColumns(words) ?: return emptyList()
        val rows = findTimeRows(words, columns.firstCenter, columns.headerY) ?: return emptyList()

        val codes = findCodes(words)
        val found = codes.mapNotNull { code ->
            val day = columns.dayAt(code.centerX) ?: return@mapNotNull null
            if (isRoomLine(code, codes, rows.rowHeight)) return@mapNotNull null
            val start = rows.startAt(code.centerY)
            val cellWords = words.filter { columns.dayAt(it.centerX) == day }
            val group = findGroup(code, cellWords)
            Lesson(
                id = 0,
                name = code.text,
                type = typeOf(group),
                group = group,
                room = findRoom(code, cellWords, rows.rowHeight),
                dayOfWeek = day,
                startTime = formatTime(start),
                endTime = formatTime(rows.endFor(start))
            )
        }
        return mergeConsecutive(fixRoomIcons(found))
    }

    // ---------- Days (columns) ----------

    private class Columns(
        private val centers: Map<Int, Float>,
        private val width: Float,
        val headerY: Float
    ) {
        val firstCenter: Float get() = centers.values.min()
        fun dayAt(x: Float): Int? {
            val (day, center) = centers.minBy { abs(it.value - x) }
            return if (abs(center - x) <= width / 2) day else null
        }
    }

    private fun findDayColumns(words: List<OcrWord>): Columns? {
        // Header words like "Mo", "Tu" ... in the highest row where they appear
        val headers = words.filter { it.text.uppercase() in dayNames }
        if (headers.size < 2) return null
        val headerTop = headers.minOf { it.centerY }
        val known = headers
            .filter { abs(it.centerY - headerTop) < it.height * 1.5f }
            .associate { dayNames.indexOf(it.text.uppercase()) + 1 to it.centerX }
        if (known.size < 2) return null

        // Straight line x = a + b * day, so missing headers can be filled in
        val (a, b) = fitLine(known.map { it.key.toFloat() to it.value })
        val lastDay = if (known.containsKey(7)) 7 else 6
        val centers = (1..lastDay).associateWith { known[it] ?: (a + b * it) }
        return Columns(centers, b, headerTop)
    }

    // ---------- Hours (rows) ----------

    private class Rows(
        private val starts: List<Pair<Int, Float>>,   // minutes to y
        private val ends: Map<Int, Int>,              // start minutes to end minutes
        private val a: Float,
        private val b: Float
    ) {
        val rowHeight: Float get() = b * 60

        fun startAt(y: Float): Int {
            val (minutes, labelY) = starts.minBy { abs(it.second - y) }
            if (abs(labelY - y) < rowHeight / 2) return minutes
            // The label was not recognized: estimate the time from the y position
            val estimated = ((y - a) / b).roundToInt()
            return (estimated / 5f).roundToInt() * 5
        }

        fun endFor(start: Int): Int = ends[start] ?: (start + LESSON_MINUTES)
    }

    private fun findTimeRows(words: List<OcrWord>, firstDayCenter: Float, headerY: Float): Rows? {
        // Times in the left column under the days row: "08:30" (start) with "09:20" (end) below it.
        // A time above the table (for example the print date "16:38" in a PDF) is skipped.
        val times = words
            .filter { it.centerX < firstDayCenter && it.centerY > headerY }
            .mapNotNull { word -> toMinutes(word.text)?.let { it to word } }
            .sortedBy { it.second.centerY }
        if (times.isEmpty()) return null

        val starts = mutableListOf<Pair<Int, Float>>()
        val ends = mutableMapOf<Int, Int>()
        var i = 0
        while (i < times.size) {
            val (minutes, word) = times[i]
            val next = times.getOrNull(i + 1)
            starts += minutes to word.centerY
            if (next != null && next.first > minutes && next.first - minutes < 60 &&
                next.second.centerY - word.centerY < word.height * 2.5f
            ) {
                ends[minutes] = next.first
                i += 2
            } else {
                i += 1
            }
        }
        if (starts.size < 2) return null

        val (a, b) = fitLine(starts.map { it.first.toFloat() to it.second })
        return Rows(starts, ends, a, b)
    }

    // ---------- Lesson details ----------

    /** "CSS" + "312" on the same line become one word "CSS 312". */
    private fun findCodes(words: List<OcrWord>): List<OcrWord> {
        val codes = mutableListOf<OcrWord>()
        for (word in words) {
            joinedCodeRegex.matchEntire(word.text)?.let { match ->
                codes += word.copy(text = "${match.groupValues[1]} ${match.groupValues[2]}")
            }
            val subject = fixSubject(word.text)
            if (!subjectRegex.matches(subject)) continue
            val number = words
                .filter { numberRegex.matches(it.text) && it.left > word.left }
                .filter { abs(it.centerY - word.centerY) < word.height / 2f }
                .filter { it.left - word.right < word.height * 2 }
                .minByOrNull { it.left }
                ?: continue
            codes += OcrWord(
                text = "$subject ${number.text}",
                left = word.left,
                top = minOf(word.top, number.top),
                right = number.right,
                bottom = maxOf(word.bottom, number.bottom)
            )
        }
        return codes
    }

    /** ML Kit sometimes reads "CSS" as "cSs", "css" or "c$S". */
    private fun fixSubject(text: String): String =
        text.uppercase().replace('$', 'S').replace('5', 'S')

    /** A room like "VR 130" looks like a code, but it is right under another code. */
    private fun isRoomLine(code: OcrWord, codes: List<OcrWord>, rowHeight: Float): Boolean =
        codes.any { other ->
            abs(other.centerX - code.centerX) < rowHeight &&
                    other.centerY < code.centerY &&
                    code.centerY - other.centerY < rowHeight * 0.5f
        }

    /** "[01-N]" to the right of the code on the same line. */
    private fun findGroup(code: OcrWord, cellWords: List<OcrWord>): String {
        val word = cellWords
            .filter { it.left >= code.right - 2 && abs(it.centerY - code.centerY) < code.height }
            .sortedBy { it.left }
            .firstOrNull { groupRegex.containsMatchIn(it.text) }
            ?: return ""
        val match = groupRegex.find(word.text) ?: return ""
        val number = match.groupValues[1].padStart(2, '0')
        val letter = when (val c = match.groupValues[2].uppercase()) {
            "1", "I", "|" -> "L"
            else -> c
        }
        return "$number-$letter"
    }

    /** The room is on the line under the code, for example ": VR 22". */
    private fun findRoom(code: OcrWord, cellWords: List<OcrWord>, rowHeight: Float): String {
        val line = cellWords
            .filter { it.centerY > code.bottom && it.centerY < code.centerY + rowHeight * 0.7f }
            .sortedBy { it.left }
            .joinToString(" ") { it.text }
        val text = line.substringAfterLast(':').uppercase()
        // "I 309": the letter I is often read as the digit 1 ("1309" or "1 309")
        Regex("^\\s*[1|] ?(\\d{3})$").find(text)?.let { return "I ${it.groupValues[1]}" }
        val match = roomRegex.find(text) ?: return ""
        // Always with a space, the same for every room: "VR 22", "D 218", "F 108"
        return "${match.groupValues[1]} ${match.groupValues[2]}"
    }

    /**
     * The house icon before the room is sometimes read as the letter "A": "AVR 23" instead of "VR 23".
     * If other lessons have a room "VR ...", the extra first letter is removed.
     */
    private fun fixRoomIcons(lessons: List<Lesson>): List<Lesson> {
        val knownLetters = lessons.map { roomLetters(it.room) }.filter { it.isNotEmpty() }.toSet()
        return lessons.map { lesson ->
            val letters = roomLetters(lesson.room)
            if (letters.length >= 2 && letters.drop(1) in knownLetters) {
                lesson.copy(room = lesson.room.drop(1))
            } else {
                lesson
            }
        }
    }

    /** "VR 23" -> "VR", "G304" -> "G". */
    private fun roomLetters(room: String): String = room.takeWhile { it.isLetter() }

    private fun typeOf(group: String): LessonType = when (group.substringAfter('-', "")) {
        "N" -> LessonType.LECTURE
        "P" -> LessonType.PRACTICE
        "L" -> LessonType.LAB
        else -> LessonType.OTHER
    }

    /** Two hours in a row of the same lesson become one lesson: 12:30-13:20 + 13:30-14:20 = 12:30-14:20. */
    private fun mergeConsecutive(lessons: List<Lesson>): List<Lesson> {
        val result = mutableListOf<Lesson>()
        lessons.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime })).forEach { lesson ->
            val last = result.lastOrNull()
            val isSameLesson = last != null &&
                    last.dayOfWeek == lesson.dayOfWeek &&
                    last.name == lesson.name &&
                    sameOrEmpty(last.group, lesson.group) &&
                    sameRoom(last.room, lesson.room) &&
                    toMinutes(lesson.startTime)!! - toMinutes(last.endTime)!! in 0..15
            if (isSameLesson) {
                result[result.lastIndex] = last.copy(
                    endTime = lesson.endTime,
                    type = if (last.type == LessonType.OTHER) lesson.type else last.type,
                    group = last.group.ifEmpty { lesson.group },
                    room = listOf(last.room, lesson.room).filter { it.isNotEmpty() }
                        .minByOrNull { it.length }.orEmpty()
                )
            } else {
                result += lesson
            }
        }
        return result
    }

    // ---------- Helpers ----------

    /** The same value, or one of them is empty because it was not recognized. */
    private fun sameOrEmpty(a: String, b: String): Boolean = a == b || a.isEmpty() || b.isEmpty()

    /** "VR 15", "VR15" and "EVR 15" (the room icon read as a letter) are the same room. */
    private fun sameRoom(a: String, b: String): Boolean {
        val x = a.replace(" ", "")
        val y = b.replace(" ", "")
        return x.isEmpty() || y.isEmpty() || x.endsWith(y) || y.endsWith(x)
    }

    private fun toMinutes(text: String): Int? {
        val match = timeRegex.matchEntire(text) ?: return null
        val hours = match.groupValues[1].toInt()
        val minutes = match.groupValues[2].toInt()
        return if (hours < 24 && minutes < 60) hours * 60 + minutes else null
    }

    private fun formatTime(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

    /** Least squares line y = a + b * x. */
    private fun fitLine(points: List<Pair<Float, Float>>): Pair<Float, Float> {
        val n = points.size
        val meanX = points.sumOf { it.first.toDouble() } / n
        val meanY = points.sumOf { it.second.toDouble() } / n
        val sxx = points.sumOf { (it.first - meanX) * (it.first - meanX) }
        val sxy = points.sumOf { (it.first - meanX) * (it.second - meanY) }
        val b = (sxy / sxx).toFloat()
        val a = (meanY - b * meanX).toFloat()
        return a to b
    }
}