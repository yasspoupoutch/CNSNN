package com.poupoutch.cnsnn.core

import java.time.Instant

/**
 * 1.7.1 progression (notes/modes-a-debloquer, Yasin 12 Dec): a new player starts with the Mot du jour and
 * Classique; Survie, Sprint, Duel and Tournoi open with the words found, and the words found climb
 * milestones (10, 50, 100…) in place of the old Classique levels. Players from before 1.7.1 keep
 * everything open. A friend's duel or challenge link always opens, whatever is locked. iPhone: Progression.swift.
 */
enum class Unlockable(val key: String, val words: Int, val title: String, val mode: PlayMode?) {
    SURVIVAL("survival", 5, "Survie", PlayMode.SURVIVAL),
    SPRINT("sprint", 15, "Sprint", PlayMode.SPRINT),
    DUEL("duel", 30, "Duel", null),
    TOURNAMENT("tournament", 30, "Tournoi", null),
}

object Progression {
    /** Word milestones, celebrated once each. */
    val milestones = listOf(10, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000)
    /** Accounts that played before this day keep every mode open, on any phone (1.7.1 is not out before it). */
    val veteranBefore: Instant = Instant.parse("2026-12-15T00:00:00Z")

    /** Words found in every mode: Mot du jour and Classique (attempts), Sprint and Survie (their counter, 1.7.1 on). */
    fun wordsFound(progress: Progress): Int =
        progress.correctAnswers + PlayMode.entries.sumOf { progress.records(it).total(ModeStat.FOUND) }

    /**
     * A player from before 1.7.1: `veteranHere` is the phone's own note, taken at the first launch of 1.7.1
     * (it had already played), the date covers the same account on a new phone.
     */
    fun isVeteran(progress: Progress, veteranHere: Boolean): Boolean =
        veteranHere || progress.attempts.any { it.date.isBefore(veteranBefore) }

    fun isOpen(item: Unlockable, progress: Progress, veteranHere: Boolean): Boolean {
        if (isVeteran(progress, veteranHere)) return true
        val mode = item.mode
        if (mode != null && progress.records(mode).total(ModeStat.GAMES) > 0) return true
        return wordsFound(progress) >= item.words
    }

    /** Words still to find (0 when open). */
    fun wordsLeft(item: Unlockable, progress: Progress, veteranHere: Boolean): Int =
        if (isOpen(item, progress, veteranHere)) 0 else maxOf(0, item.words - wordsFound(progress))

    /** The highest milestone reached (0 before 10 words). */
    fun milestone(words: Int): Int = milestones.lastOrNull { words >= it } ?: 0
    /** The next milestone, null past the last one. */
    fun nextMilestone(words: Int): Int? = milestones.firstOrNull { it > words }

    /** One moment to celebrate on the way back home, in order: modes first, then the milestone. */
    sealed interface Moment {
        data class Unlocked(val item: Unlockable) : Moment
        data class Milestone(val words: Int) : Moment
        /** A Mot d'or badge reached (1 Bronze … 6 Légende), seen on the home page after Monday's update. */
        data class Badge(val badge: Int) : Moment
    }

    /** What opened or was reached since the last time the phone celebrated (see Progression.swift). */
    fun pending(progress: Progress, veteranHere: Boolean, seenUnlocks: Set<String>, seenMilestone: Int): List<Moment> {
        val moments = mutableListOf<Moment>()
        for (item in Unlockable.entries) {
            if (item.key in seenUnlocks || !isOpen(item, progress, veteranHere)) continue
            // Duel and Tournoi open together: one moment, the duel's.
            if (item == Unlockable.TOURNAMENT && Moment.Unlocked(Unlockable.DUEL) in moments) continue
            moments += Moment.Unlocked(item)
        }
        val reached = milestone(wordsFound(progress))
        if (reached > seenMilestone) moments += Moment.Milestone(reached)
        return moments
    }

    /** The state to record without any celebration (first launch of 1.7.1, veterans, or sign-in to an account). */
    fun initialSeen(progress: Progress, veteranHere: Boolean): Pair<Set<String>, Int> {
        val open = Unlockable.entries.filter { isOpen(it, progress, veteranHere) }.map { it.key }.toSet()
        return open to milestone(wordsFound(progress))
    }
}

/**
 * 1.7.1: the daily reminder is set to the hour the player just played (rounded down to the quarter hour),
 * kept between 8:00 and 19:45 so it never rings at night nor after the 20:00 streak alert. iPhone: ReminderTime.
 */
object ReminderTime {
    fun minutes(hour: Int, minute: Int): Int = (hour * 60 + minute).let { it / 15 * 15 }.coerceIn(8 * 60, 19 * 60 + 45)
    fun minutes(now: java.time.LocalTime = java.time.LocalTime.now()): Int = minutes(now.hour, now.minute)
    /** "12 h", "18 h 30". */
    fun label(minutes: Int): String = if (minutes % 60 == 0) "${minutes / 60} h" else "${minutes / 60} h %02d".format(minutes % 60)
}

/**
 * 1.7.1 badges (Yasin 13 Dec): they count the Mots du jour found in total (no streak needed; Grille and Phrase
 * do not count), easy first, then harder. 18 steps: Bronze I…III to Légende I…III. iPhone: DailyBadge.
 */
object DailyBadge {
    val tiers = listOf(1, 3, 7, 15, 30, 50, 75, 100, 150, 200, 250, 300, 365, 450, 550, 700, 850, 1000)
    val metals = listOf("Bronze", "Argent", "Or", "Platine", "Diamant", "Légende")
    /** Steps reached with [found] daily words (0 before the first). */
    fun level(found: Int): Int = tiers.count { found >= it }
    /** The metal (1 Bronze … 6 Légende) of a step (1…18). */
    fun metal(level: Int): Int = (level.coerceIn(1, tiers.size) - 1) / 3 + 1
    /** "Bronze II". */
    fun name(level: Int): String = level.coerceIn(1, tiers.size).let { metals[(it - 1) / 3] + " " + listOf("I", "II", "III")[(it - 1) % 3] }
    /** The next step: its level, the daily words it needs and those of the step before (null at the top). */
    fun next(found: Int): Triple<Int, Int, Int>? {
        val l = level(found)
        if (l >= tiers.size) return null
        return Triple(l + 1, tiers[l], if (l == 0) 0 else tiers[l - 1])
    }
}

/**
 * 1.7.1 (Yasin 13 Dec): a welcome Mot d'or for every player at the 3rd Mot du jour found, whatever the day he
 * started (his own hard word, not the Sunday one), then the Sunday Mot d'or after a full week. iPhone: WelcomeGold.
 */
object WelcomeGold {
    const val WORDS_NEEDED = 3
    /** The first days: the end of the Mot du jour shows the way to it, after that the next badge. */
    fun showsWay(found: Int): Boolean = found <= WORDS_NEEDED
}
