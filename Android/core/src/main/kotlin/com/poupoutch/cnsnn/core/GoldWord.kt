package com.poupoutch.cnsnn.core

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Le Mot d'or, as Core/GoldWord.swift: a player who plays the Mot du jour on each of the 7 days of a
 * week (Monday to Sunday, each on its own day: catch-ups do not count, found or not) may guess a very
 * hard word on Sunday. Badges come from the complete weeks (Firebase/tools/champions.mjs,
 * meta/champions.badges): 7 days = +1 week, 4 to 6 = unchanged, 0 to 3 = down one badge.
 */
object GoldWord {
    val badgeNames = listOf("Bronze", "Argent", "Or", "Platine", "Diamant", "Légende")
    /** Complete weeks needed for each badge. */
    val badgeWeeks = listOf(1, 3, 5, 10, 20, 40)
    /** 0 (no badge) to 6 (Légende). */
    fun badge(weeks: Int): Int = badgeWeeks.count { weeks >= it }
    /** A code of meta/champions.badges: complete weeks * 2, + 1 if that player found last week's Mot d'or. */
    fun decode(code: Int): Pair<Int, Boolean> = badge(code / 2) to (code % 2 == 1)

    /** The 7 day keys (Monday first) of the week of [day]. */
    fun week(day: String): List<String> {
        val monday = runCatching { LocalDate.parse(day).with(DayOfWeek.MONDAY) }.getOrNull() ?: return emptyList()
        return (0L until 7L).map { monday.plusDays(it).toString() }
    }

    data class Status(val played: Int, val missed: Boolean, val weekday: Int, val week: List<String>) {
        val sunday: String get() = week.lastOrNull() ?: ""
        /** Sunday, all 7 played: the word is open. */
        val unlocked: Boolean get() = played == 7
        val left: Int get() = 7 - played
    }
    fun status(progress: Progress, today: String): Status =
        status(progress.attempts.filter { it.mode == GameMode.DAILY && it.onTime }.mapNotNull { it.dailyKey }.toSet(), today)
    /** From the days whose Mot du jour was played on its own day. */
    fun status(played: Set<String>, today: String): Status {
        val week = week(today)
        val weekday = week.indexOf(today).coerceAtLeast(0) + 1
        val missed = week.take(weekday - 1).any { it !in played }
        return Status(week.count { it in played }, missed, weekday, week)
    }

    /** The reminders' words (no word, no letter, no hint: only the week). Noon: null keeps the usual text. */
    fun noonText(s: Status): String? {
        if (s.missed || s.weekday < 2) return null
        return if (s.weekday == 7) "Dernier jour : jouez le mot du jour pour débloquer le Mot d’or."
        else "Jour ${s.weekday}/7 vers le Mot d’or : ne cassez pas votre semaine."
    }
    /** Evening (20h): null means no evening reminder for the Mot d'or. */
    fun eveningText(s: Status): Pair<String, String>? {
        if (s.missed || s.weekday < 2) return null
        return "Votre Mot d’or est en jeu" to (if (s.weekday == 7) "Jouez le mot du jour avant minuit pour débloquer le Mot d’or."
        else "Jour ${s.weekday}/7 : le mot du jour s’arrête à minuit.")
    }
}
