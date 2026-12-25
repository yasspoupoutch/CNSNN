package com.poupoutch.cnsnn.core

import java.time.Instant

/**
 * 1.7.1 progression (notes/modes-a-debloquer, Yasin 12 Dec): a new player starts with the Mot du jour and
 * Classique; Survie, Sprint and Tournoi open with the words found (Duel: open from the start, 1.7.2), and the words found climb
 * milestones (10, 50, 100…) in place of the old Classique levels. Players from before 1.7.1 keep
 * everything open. A friend's duel or challenge link always opens, whatever is locked. iPhone: Progression.swift.
 */
enum class Unlockable(val key: String, val words: Int, val title: String, val mode: PlayMode?) {
    // Yasin 15 Dec (build 60): 30 was too far. Survie 5, Sprint and Double sens 10, Tournoi 15.
    // Yasin 25 Dec (1.7.2): the Duel is open from the install, nothing to find first.
    SURVIVAL("survival", 5, "Survie", PlayMode.SURVIVAL),
    SPRINT("sprint", 10, "Sprint", PlayMode.SPRINT),
    DUO("duo", 10, "Double sens", PlayMode.DUO),
    DUEL("duel", 0, "Duel", null),
    TOURNAMENT("tournament", 15, "Tournoi", null);

    /** Opens at the same number of words as another one: a single moment for both, the other's. */
    val openedWith: Unlockable? get() = when (this) { DUO -> SPRINT; else -> null }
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
        /** 1.7.1: a badge of the Mots du jour found reached (1 Bronze I … 18 Légende III), full screen. */
        data class DailyBadge(val level: Int) : Moment
    }

    /** What opened or was reached since the last time the phone celebrated (see Progression.swift). */
    fun pending(progress: Progress, veteranHere: Boolean, seenUnlocks: Set<String>, seenMilestone: Int): List<Moment> {
        val moments = mutableListOf<Moment>()
        for (item in Unlockable.entries) {
            // Open from the install (Duel): nothing to celebrate.
            if (item.words == 0 || item.key in seenUnlocks || !isOpen(item, progress, veteranHere)) continue
            // Sprint and Double sens too: the Sprint's.
            if (item.openedWith?.let { Moment.Unlocked(it) in moments } == true) continue
            moments += Moment.Unlocked(item)
        }
        val reached = milestone(wordsFound(progress))
        if (reached > seenMilestone) moments += Moment.Milestone(reached)
        return moments
    }

    /** What a moment marks as new on the home page: the mode itself and the one opened with it. */
    fun opened(item: Unlockable): Set<String> = (listOf(item) + Unlockable.entries.filter { it.openedWith == item }).map { it.key }.toSet()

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
 * 1.7.1 (Yasin 15 Dec, card): under the time, for a player far down the day's ranking (no place shown), the best
 * true progress of his own: his best time on a Mot du jour, faster than yesterday, else his count and the next
 * badge. Always positive, computed on the phone. iPhone: DailyCheer.
 */
object DailyCheer {
    fun line(progress: Progress, today: String): String {
        val won = progress.attempts.filter { it.mode == GameMode.DAILY && it.correct && it.catchUp != true && it.dailyKey != null }
        fun time(a: Attempt) = a.scoreMs ?: a.timeMs
        won.firstOrNull { it.dailyKey == today }?.let { mine ->
            val before = won.filter { it.dailyKey!! < today }
            val best = before.minOfOrNull { time(it) }
            if (best != null && time(mine) < best) return "Votre meilleur temps sur un mot du jour !"
            val yesterday = before.firstOrNull { it.dailyKey == java.time.LocalDate.parse(today).minusDays(1).toString() }
            if (yesterday != null && time(yesterday) > time(mine)) return "${clock(time(yesterday) - time(mine))} plus vite qu’hier"
        }
        val found = progress.dailyWins
        val count = if (found == 1) "1er mot du jour trouvé" else "${found}e mot du jour trouvé"
        val next = DailyBadge.next(found) ?: return count
        return count + ", encore ${next.second - found} pour le badge " + DailyBadge.name(next.first)
    }
    private fun clock(ms: Int): String { val s = maxOf(1, ms / 1000); return "%d:%02d".format(s / 60, s % 60) }
}

/**
 * 1.7.1 (Yasin 13 Dec): a welcome Mot d'or for every player at the 3rd Mot du jour found, whatever the day he
 * started (his own hard word, not the Sunday one), then the Sunday Mot d'or after a full week. iPhone: WelcomeGold.
 */
object WelcomeGold {
    const val WORDS_NEEDED = 3
    /** The first days: the end of the Mot du jour shows the way to it, after that the next badge. */
    fun showsWay(found: Int): Boolean = found <= WORDS_NEEDED
    /** Open from the 3rd Mot du jour found until it is found, whatever day the player started. */
    /** Never for a player from before 1.7.1 ([veteran], Progression.isVeteran): it welcomes new players only. */
    fun isOpen(found: Int, done: Boolean, veteran: Boolean = false): Boolean = found >= WORDS_NEEDED && !done && !veteran
    private val pool: List<Card> by lazy {
        (SeedCards.all + ExtraCards.all).filter { card ->
            val word = WordEngine.normalize(card.wordFull)
            card.difficulty == Difficulty.HARD && card.wordFull.all { it.isLetter() } && word.length in 6..10 &&
                WordEngine.consonants(card.wordFull).length >= 3
        }.sortedBy { it.id }
    }
    /** The player's own hard word, the same for a seed (uid, else pseudo) on every phone. iPhone: WelcomeGold.card. */
    fun card(seed: String): Card? = if (pool.isEmpty()) null else pool[(fnv1a(seed) % pool.size.toUInt()).toInt()]
    /** FNV-1a 32 bits over the UTF-8 bytes: the same index on iPhone and Android. */
    fun fnv1a(text: String): UInt {
        var hash = 2_166_136_261u
        for (byte in text.encodeToByteArray()) hash = (hash xor (byte.toUByte().toUInt())) * 16_777_619u
        return hash
    }
}

/**
 * 1.7.1 (Yasin 13 Dec): Classique's long-term goal, the collection of its categories. Three stars per category:
 * a quarter, half, then all of its words found. Never a number on screen (a total makes the game look small),
 * only stars and a gauge. iPhone: CategoryCollection.
 */
object CategoryCollection {
    private val builtIn: List<Card> by lazy { SeedCards.all + ExtraCards.all }
    private val categoryOf: Map<String, Category> by lazy { builtIn.associate { it.id to it.category } }
    /** Built-in Classique cards by picker category (Sports holds Football). */
    val totals: Map<Category, Int> by lazy {
        Category.choices.associateWith { choice -> builtIn.count { choice.includes(it.category) } }.filterValues { it > 0 }
    }
    /** Distinct built-in cards found in Classique, by picker category. */
    fun found(progress: Progress): Map<Category, Int> {
        val ids = progress.attempts.filter { it.mode == GameMode.CLASSIC && it.correct }.map { it.cardID }.toSet()
        val counts = mutableMapOf<Category, Int>()
        for (id in ids) {
            val category = categoryOf[id] ?: continue
            for (choice in Category.choices) if (choice.includes(category)) counts[choice] = (counts[choice] ?: 0) + 1
        }
        return counts
    }
    /** 0 to 3 stars. */
    fun stars(found: Int, total: Int): Int = when {
        total <= 0 -> 0
        found >= total -> 3
        found * 2 >= total -> 2
        found * 4 >= total -> 1
        else -> 0
    }
    /** The share found (0…1), for the gauge. */
    fun share(found: Int, total: Int): Float = if (total > 0) (found.toFloat() / total).coerceAtMost(1f) else 0f
    /** The category and its new star count when the word just found earned a star (null otherwise). */
    fun starJustEarned(progress: Progress, cardID: String): Pair<Category, Int>? {
        val category = categoryOf[cardID] ?: return null
        if (progress.attempts.count { it.mode == GameMode.CLASSIC && it.correct && it.cardID == cardID } != 1) return null
        val choice = Category.choices.firstOrNull { it.includes(category) } ?: return null
        val total = totals[choice] ?: return null
        val have = found(progress)[choice] ?: 0
        val now = stars(have, total)
        return if (now > stars(have - 1, total)) choice to now else null
    }
}
