package com.poupoutch.cnsnn.core

import kotlinx.serialization.Serializable
import java.time.Instant

/** What the home screen widget and the reminders need: the last daily result and the streak. */
@Serializable
data class Glance(
    val lastDailyKey: String? = null,
    val lastDailyCorrect: Boolean = false,
    val lastDailyTimeMs: Int = 0,
    /** Streak of found daily words, counted up to the last win. */
    val streak: Int = 0,
    val lastWinKey: String? = null,
    /** The last two weeks' days whose Mot du jour was played on its own day (Mot d'or reminders). */
    val onTimeDays: List<String>? = null,
) {
    /** The way to the Mot d'or this week, as the reminders see it. */
    fun gold(today: String): GoldWord.Status = GoldWord.status(onTimeDays.orEmpty().toSet(), today)
    fun playedToday(at: Instant = Instant.now()): Boolean = lastDailyKey == DailySchedule.key(at)
    /** The streak still counts while the last win is today or yesterday. */
    fun currentStreak(at: Instant = Instant.now()): Int {
        val today = DailySchedule.key(at)
        return if (lastWinKey == today || lastWinKey == DailySchedule.shift(today, -1)) streak else 0
    }
    fun toJson(): String = ProgressJson.encodeToString(serializer(), this)

    companion object {
        fun of(progress: Progress, streak: Int): Glance {
            val last = progress.attempts.filter { it.mode == GameMode.DAILY && it.dailyKey != null }.maxByOrNull { it.dailyKey!! }
            val lastWin = progress.attempts.filter { it.mode == GameMode.DAILY && it.correct && it.onTime }.mapNotNull { it.dailyKey }.maxOrNull()
            val onTime = progress.attempts.filter { it.mode == GameMode.DAILY && it.onTime }.mapNotNull { it.dailyKey }.toSortedSet().toList().takeLast(14)
            return Glance(last?.dailyKey, last?.correct ?: false, last?.timeMs ?: 0, streak, lastWin, onTime)
        }
        fun fromJson(json: String?): Glance? = json?.let { runCatching { ProgressJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}
