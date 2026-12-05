package com.poupoutch.cnsnn.core

import kotlinx.serialization.Serializable

/** A hidden word of the Grille du jour: its full spelling, its clue, and its cells (index row * 6 + column, in reading order of the word). */
data class DefiWord(val word: String, val clue: String, val cells: List<Int>) {
    val consonants: String get() = WordEngine.consonants(word)
}

/**
 * The Grille du jour (1.7): 6 × 6 consonants. Each word sits on a straight line (8 directions); once they are all
 * found, the cells left over hold the consonants of the mystery word, shuffled, and the player types the word.
 * Same rules as Core/Defi.swift (Scripts/generate_defi.py builds the grids).
 */
data class DefiGrid(val theme: String, val mystery: String, val clue: String, val letters: String, val words: List<DefiWord>) {
    /** The cells of no word: the mystery word's consonants. */
    val freeCells: List<Int> get() {
        val used = words.flatMap { it.cells }.toSet()
        return (0 until SIZE * SIZE).filter { it !in used }
    }

    fun letter(cell: Int): Char = letters[cell]

    /** The word under a straight selection (either way), among the words not found yet; null when none. */
    fun match(selection: List<Int>, found: Set<Int>): Int? {
        if (selection.size < 2) return null
        val read = selection.map { letters[it] }.joinToString("")
        val back = read.reversed()
        return words.indices.firstOrNull { it !in found && (words[it].consonants == read || words[it].consonants == back) }
    }

    fun mysteryMatches(answer: String): Boolean = WordEngine.matches(answer, mystery)

    companion object {
        const val SIZE = 6

        /** The cells from `a` to `b` when they are on one line (row, column or diagonal), else null. */
        fun line(a: Int, b: Int): List<Int>? {
            val ar = a / SIZE; val ac = a % SIZE; val br = b / SIZE; val bc = b % SIZE
            val dr = br - ar; val dc = bc - ac
            if (!(dr == 0 || dc == 0 || kotlin.math.abs(dr) == kotlin.math.abs(dc))) return null
            val length = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
            val sr = Integer.signum(dr); val sc = Integer.signum(dc)
            return (0..length).map { (ar + sr * it) * SIZE + ac + sc * it }
        }
    }
}

/** The Phrase du jour: a well-known proverb, its moral as the clue. */
data class DefiPhrase(val text: String, val moral: String) {
    /** The board: each word's consonants, "–" for a word without any. */
    val shown: String get() = WordEngine.shownConsonants(text)
    val wordCount: Int get() = shown.split(" ").size
    fun matches(answer: String): Boolean = WordEngine.matches(answer, text)
    /** Hint n (1…): the first n words given in full, the rest still in consonants. */
    /** How many words at the start of the answer are already right (Yasin, 5 Dec: typed "LA", the word hint must give the next word). */
    fun rightWords(answer: String): Int {
        val split = Regex("[\\s\\-‐‑–—]+")
        val full = text.split(split).map { WordEngine.normalize(it) }.filter { it.isNotEmpty() }
        val typed = answer.split(split).map { WordEngine.normalize(it) }.filter { it.isNotEmpty() }
        return typed.zip(full).takeWhile { it.first == it.second }.size
    }
    /** The words shown in full after a word hint: one after those already shown or already typed right. */
    fun nextWords(shown: Int, answer: String): Int = minOf(wordCount, maxOf(shown, rightWords(answer)) + 1)
    fun hinted(words: Int): String {
        val full = text.split(Regex("[\\s\\-‐‑–—]+")).filter { WordEngine.normalize(it).isNotEmpty() }
        val board = shown.split(" ")
        // A word given in full keeps its accents ("VÉRITÉ", Yasin 5 Dec); only punctuation around it goes.
        fun shownWord(word: String) = word.uppercase(java.util.Locale.FRENCH).filter { c -> c.isLetter() || c in "'’" }
        return board.indices.joinToString(" ") { if (it < words && it < full.size) shownWord(full[it]) else board[it] }
    }
}

/** One finished Défi game (grid or phrase): its time with the hints' penalty already in. */
@Serializable
data class DefiResult(val timeMs: Int, val hints: Int = 0)

/** What this player did of a day's Défi besides the Mot du jour (kept in the progress, synced). */
@Serializable
data class DefiDay(val grid: DefiResult? = null, val phrase: DefiResult? = null) {
    fun merged(other: DefiDay): DefiDay = DefiDay(best(grid, other.grid), best(phrase, other.phrase))
    private fun best(a: DefiResult?, b: DefiResult?): DefiResult? = when {
        a == null -> b
        b == null -> a
        else -> if (b.timeMs < a.timeMs) b else a
    }
}

enum class DefiKind(val key: String, val title: String) { GRID("grille", "Grille du jour"), PHRASE("phrase", "Phrase du jour") }

object DefiSchedule {
    /** The first day of the Défi: from here the grids and phrases follow each other, one per day. */
    const val START = "2026-12-07"
    /** Each hint costs 20 seconds. */
    const val HINT_MS = 20_000
    /** Rankings: one number per result, the day first, then the time (as dailyRank, ×10 for 1 h). */
    const val DAY_SPAN = 10_000_000L
    const val MIN_MS = 3_000
    /** A time counts 30 min at most, like the Mot du jour's 10 min (Yasin, 5 Dec). The rules accept up to 1 h. */
    const val MAX_MS = 1_800_000

    private fun index(key: String, count: Int): Int {
        val day = DailySchedule.dayNumber(key) ?: 0
        val start = DailySchedule.dayNumber(START) ?: 0
        return Math.floorMod(day - start, count)
    }
    fun grid(key: String): DefiGrid = if (longest) longestGrid else DefiContent.dated[key]?.first ?: DefiContent.grids[index(key, DefiContent.grids.size)]
    fun phrase(key: String): DefiPhrase = if (longest) longestPhrase else DefiContent.dated[key]?.second ?: DefiContent.phrases[index(key, DefiContent.phrases.size)]
    /** Screen tests only (DefiSmallScreenTest): every day shows the longest mystery word and the longest phrase. */
    @Volatile var longest = false
    private val longestGrid by lazy { (DefiContent.grids + DefiContent.dated.values.map { it.first }).maxBy { it.mystery.length } }
    private val longestPhrase by lazy { (DefiContent.phrases + DefiContent.dated.values.map { it.second }).maxBy { it.text.length } }
    fun rank(day: String, timeMs: Int): Long? = DailyScore.dayIndex(day)?.let { it * DAY_SPAN + timeMs.coerceIn(MIN_MS, MAX_MS) }
    fun dayBase(day: String): Long? = DailyScore.dayIndex(day)?.let { it * DAY_SPAN }
}

/** Where a player stands in the Défi: today's three steps, the week's dots, the streak and the unlocked rewards. */
object DefiProgress {
    /** The Mot du jour counts once played on its day (found, revealed or lost: it is done). */
    fun dailyDone(progress: Progress, day: String): Boolean =
        progress.attempts.any { it.mode == GameMode.DAILY && it.dailyKey == day && it.onTime }

    fun steps(progress: Progress, day: String): List<Boolean> {
        val d = progress.defi?.get(day)
        return listOf(dailyDone(progress, day), d?.grid != null, d?.phrase != null)
    }
    fun done(progress: Progress, day: String): Int = steps(progress, day).count { it }
    fun complete(progress: Progress, day: String): Boolean = done(progress, day) == 3

    /** Days with the three steps done, all time: what unlocks colours and signs. */
    fun completedDays(progress: Progress): Int =
        (progress.defi?.keys ?: emptySet()).count { complete(progress, it) }

    /** Full days in a row, up to today (or yesterday while today is not complete yet). */
    fun streak(progress: Progress, today: String): Int {
        var day = if (complete(progress, today)) today else DailySchedule.shift(today, -1)
        var count = 0
        while (complete(progress, day)) { count++; day = DailySchedule.shift(day, -1) }
        return count
    }

    /** Monday to Sunday of the week holding `day`. */
    fun week(day: String): List<String> {
        val n = DailySchedule.dayNumber(day) ?: 0
        val monday = DailySchedule.shift(day, -Math.floorMod(n, 7).toLong())
        return (0 until 7).map { DailySchedule.shift(monday, it.toLong()) }
    }
}

/** The vowels' colour, unlocked by completed Défi days (gold is everyone's). */
enum class VowelColor(val key: String, val title: String, val defis: Int) {
    GOLD("or", "Or", 0), MINT("menthe", "Menthe", 3), CORAL("corail", "Corail", 7),
    LAVENDER("lavande", "Lavande", 15), SKY("ciel", "Ciel", 30), PLATINUM("platine", "Platine", 60);

    companion object {
        fun of(key: String?): VowelColor = entries.firstOrNull { it.key == key } ?: GOLD
        /** The next colour to unlock, null once they all are. */
        fun next(done: Int): VowelColor? = entries.firstOrNull { it.defis > done }
        fun unlocked(color: VowelColor, done: Int): Boolean = done >= color.defis
    }
}

