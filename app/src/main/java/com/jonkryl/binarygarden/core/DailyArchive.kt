package com.jonkryl.binarygarden.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Daily IDs follow the original UTC launch day and generator seed. */
object DailyArchive {
    const val SIZE = 8
    private const val WINDOW_DAYS = 7
    private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    private val utc = TimeZone.getTimeZone("UTC")

    fun today(nowMillis: Long = System.currentTimeMillis()): String = formatter().format(Date(nowMillis))

    fun recentDays(nowMillis: Long = System.currentTimeMillis()): List<String> {
        val formatter = formatter()
        val cursor = Calendar.getInstance(utc, Locale.US).apply { timeInMillis = nowMillis }
        return List(WINDOW_DAYS) {
            formatter.format(cursor.time).also { cursor.add(Calendar.DATE, -1) }
        }
    }

    fun seed(day: String): Long {
        require(datePattern.matches(day) && runCatching { formatter().parse(day) != null }.getOrDefault(false)) {
            "Invalid UTC date"
        }
        return day.replace("-", "").toLong()
    }

    fun gameKey(day: String): String {
        seed(day)
        return "game_daily:$day"
    }

    fun completionKey(day: String): String = "completed:$SIZE:${seed(day)}"

    fun load(day: String, saved: String?, legacy: String?): GameState? {
        val expectedSeed = seed(day)
        return sequenceOf(saved, legacy).filterNotNull().mapNotNull(GameState::decode)
            .firstOrNull { it.daily && it.day == day && it.puzzle.size == SIZE && it.puzzle.seed == expectedSeed }
    }

    fun newGame(day: String): GameState = GameState(PuzzleGenerator.generate(SIZE, seed(day)), daily = true, day = day)

    private fun formatter() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = utc
        isLenient = false
    }
}
