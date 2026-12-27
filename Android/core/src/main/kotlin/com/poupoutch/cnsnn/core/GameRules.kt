package com.poupoutch.cnsnn.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The Mot du jour is scored on time only, the lower the better. Two hints, one after the other: the
 * word's vowels light up on the keyboard (30 s), then the sentence (30 s more, one minute in all, as the
 * single hint of older versions). A lost (or unplayed) day counts ten minutes, the most a day can cost. Same arithmetic as firestore.rules
 * (`dailyScore`, `dailyRank`, `monthIndex`, `tallyMonth`) and Core/GameRules.swift.
 */
object DailyScore {
    /** Both hints together, or the sentence alone (older versions offer only that one). */
    const val HINT_PENALTY_MS = 60_000
    /** The vowels alone. */
    const val VOWELS_PENALTY_MS = 30_000
    /** Each vowel placed in the word after the sentence (Mot du jour). */
    const val LETTER_PENALTY_MS = 30_000
    /** A word revealed by the last hint: after every found word, before the lost ones (rules' `revealedRank`). */
    const val REVEALED_FROM = 600_001
    const val REVEALED_TO = 999_998
    const val MISSED_MS = 600_000
    /** Days from 1970-01-01 to 2024-01-01, where DailySchedule.dayNumber starts. */
    const val EPOCH_OFFSET = 19_723
    /** Spread of one day in `rank` and of one month in `monthRank`. */
    const val DAY_SPAN = 1_000_000L
    const val MONTH_SPAN = 100_000_000L
    /** A lost day sorts after every found one. */
    const val LOST_RANK = 999_999

    fun penaltyMs(usedHint: Boolean, usedVowels: Boolean, letters: Int = 0): Int =
        (if (usedHint) HINT_PENALTY_MS else if (usedVowels) VOWELS_PENALTY_MS else 0) + letters * LETTER_PENALTY_MS
    fun scoreMs(timeMs: Int, usedHint: Boolean, correct: Boolean, usedVowels: Boolean = false, letters: Int = 0): Int =
        if (correct) minOf(timeMs + penaltyMs(usedHint, usedVowels, letters), MISSED_MS) else MISSED_MS
    /** Rattrapage: a missed day played later counts in the week with 5 minutes more (firestore.rules `catchUpScore`). */
    const val CATCH_UP_PENALTY_MS = 300_000
    fun catchUpScoreMs(timeMs: Int, usedHint: Boolean, correct: Boolean, usedVowels: Boolean = false, letters: Int = 0): Int =
        if (correct) minOf(scoreMs(timeMs, usedHint, true, usedVowels, letters) + CATCH_UP_PENALTY_MS, MISSED_MS) else MISSED_MS
    /** Days since 1970 for a yyyy-MM-dd key, as the rules' `dayIndex`. */
    fun dayIndex(day: String): Long? = DailySchedule.dayNumber(day)?.let { it.toLong() + EPOCH_OFFSET }
    /** The first rank of a day: every result of that day sorts between base and base + 999 999. */
    fun dayBase(day: String): Long? = dayIndex(day)?.let { it * DAY_SPAN }
    /** One number per result that sorts the day's results: the day first, then the score (lost last). */
    fun rank(day: String, scoreMs: Int, correct: Boolean): Long? = dayBase(day)?.let { it + if (correct) scoreMs else LOST_RANK }
    /** A word revealed by the last hint: after every found word, the fastest first. */
    fun revealedRank(day: String, timeMs: Int): Long? = dayBase(day)?.let { it + REVEALED_FROM + minOf(timeMs, REVEALED_TO - REVEALED_FROM) }
    /** year * 12 + month - 1. */
    fun monthIndex(day: String): Int? {
        val parts = day.split("-").mapNotNull { it.toIntOrNull() }
        return if (parts.size == 3) parts[0] * 12 + parts[1] - 1 else null
    }
    fun monthRank(month: Int, saved: Int): Long = month * MONTH_SPAN + saved
    /** The month's total time after `dayOfMonth` days: every day costs ten minutes minus what was saved. */
    fun monthTotal(saved: Int, dayOfMonth: Int): Int = maxOf(0, MISSED_MS * dayOfMonth - saved)
    fun dayOfMonth(day: String): Int = day.split("-").lastOrNull()?.toIntOrNull() ?: 1

    /** One player's month: its index, the time saved against ten minutes a day, and the days played. */
    data class Month(val month: Int = 0, val saved: Int = 0, val played: Int = 0) {
        val rank: Long get() = DailyScore.monthRank(month, saved)
    }
    /**
     * The month after one more result: a new month starts from zero, and a late result from an older
     * month (finished after midnight) leaves the current one alone, as the rules' `tallyMonth`.
     */
    fun tally(old: Month, day: String, scoreMs: Int): Month {
        val month = monthIndex(day) ?: return old
        if (month < old.month) return old
        val same = month == old.month
        return Month(month, (if (same) old.saved else 0) + MISSED_MS - scoreMs, (if (same) old.played else 0) + 1)
    }

    // The week's ranking (Monday to Sunday): the most words found first, then the lowest total time of
    // the found days, hint minutes included. A lost or unplayed day adds nothing: no invented time.
    /** Weeks since Monday 1969-12-29 (1970-01-01, day 0, was a Thursday), as the rules' `weekIndex`. */
    fun weekIndex(day: String): Int? = dayIndex(day)?.let { ((it + 3) / 7).toInt() }
    /** 1 on Monday to 7 on Sunday. */
    fun dayOfWeek(day: String): Int = dayIndex(day)?.let { ((it + 3) % 7 + 1).toInt() } ?: 1
    /** Above the most a week can add up to (7 days of 10 minutes), so the time fits in the rank's last digits. */
    const val WEEK_TIME_CAP = 9_999_999
    /** One number sorts the week, best first when descending: the week, the words found, then the time. */
    fun weekRank(week: Int, found: Int, timeMs: Int): Long = week * 100_000_000L + found * 10_000_000L + (WEEK_TIME_CAP - timeMs)

    /** One player's week: its index, the words found, their total time and the days played. */
    data class Week(val week: Int = 0, val found: Int = 0, val timeMs: Int = 0, val played: Int = 0) {
        val rank: Long get() = DailyScore.weekRank(week, found, timeMs)
    }
    /**
     * The week after one more result: a new week starts from zero, and a late result from an older
     * week leaves the current one alone (same as the rules' `tallyWeek`).
     */
    fun tally(old: Week, day: String, correct: Boolean, scoreMs: Int): Week {
        val week = weekIndex(day) ?: return old
        if (week < old.week) return old
        val same = week == old.week
        return Week(week, (if (same) old.found else 0) + (if (correct) 1 else 0),
            (if (same) old.timeMs else 0) + (if (correct) scoreMs else 0), (if (same) old.played else 0) + 1)
    }
}

/** Classique has no points: the level grows with the words found, 20 per level. */
object ClassicLevel {
    const val WORDS_PER_LEVEL = 20
    fun level(words: Int): Int = words / WORDS_PER_LEVEL + 1
    fun into(words: Int): Int = words % WORDS_PER_LEVEL
}

/**
 * The Mot du jour calendar: one word per day, keyed yyyy-MM-dd on the phone's own time zone, so the
 * word changes at the player's local midnight (firestore.rules accepts a day while it is that day
 * somewhere on Earth).
 */
object DailySchedule {
    val zone: ZoneId get() = ZoneId.systemDefault()
    private val reference: LocalDate = LocalDate.of(2024, 1, 1)

    fun key(at: Instant = Instant.now(), zone: ZoneId = this.zone): String = at.atZone(zone).toLocalDate().toString()
    fun shift(key: String, days: Long): String = LocalDate.parse(key).plusDays(days).toString()
    /** Days since Monday 2024-01-01. */
    fun dayNumber(key: String): Int? = runCatching { ChronoUnit.DAYS.between(reference, LocalDate.parse(key)).toInt() }.getOrNull()
    /** The Mot du jour's number in shares, like Wordle's: #1 on the first one (14 Oct 2026, Firebase/tools/daily.mjs). */
    fun shareNumber(key: String): Int? = dayNumber(key)?.let { day -> dayNumber("2026-10-14")?.let { day - it + 1 } }
    /** Hints taken in a Mot du jour, read back from its ranked time (each one costs 30 s; a catch-up's 5 min left out). */
    fun hintsTaken(attempt: Attempt): Int =
        maxOf(0, ((attempt.scoreMs ?: attempt.timeMs) - attempt.timeMs - (if (attempt.catchUp == true) DailyScore.CATCH_UP_PENALTY_MS else 0)) / DailyScore.LETTER_PENALTY_MS)
    /** Monday-Tuesday easy, Wednesday-Friday medium, weekend hard (same table as firestore.rules). */
    fun difficulty(key: String): Difficulty? = dayNumber(key)?.let {
        when (((it % 7) + 7) % 7) { 0, 1 -> Difficulty.EASY; 2, 3, 4 -> Difficulty.MEDIUM; else -> Difficulty.HARD }
    }
    /** The next local midnight, when the Mot du jour changes. */
    fun nextDay(at: Instant = Instant.now(), zone: ZoneId = this.zone): Instant =
        at.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
}

object CardPicker {
    /** Classique cards remembered per player, so the same card does not come back for a long while. */
    const val MEMORY = 1000

    /** Cards matching the filters, preferring those not seen recently. */
    fun candidates(cards: List<Card>, category: Category?, difficulty: Difficulty?, recent: List<String>): List<Card> {
        val eligible = cards.filter { it.status == ReviewStatus.APPROVED && (category == null || category.includes(it.category)) && (difficulty == null || it.difficulty == difficulty) }
        val seen = recent.toHashSet()
        val fresh = eligible.filter { it.id !in seen }
        if (fresh.isNotEmpty()) return fresh
        return listOfNotNull(eligible.minByOrNull { recent.indexOf(it.id) })
    }

    /**
     * 1.7.2 (Yasin 22 Dec): a new player's first Classique words are easy ones, unless a level was chosen,
     * because the new players who miss their first words almost never come back (21 % against 42 %).
     */
    const val BEGINNER_WORDS = 5
    fun classicWordsFound(progress: Progress): Int = progress.attempts.count { it.correct && it.mode == GameMode.CLASSIC }
    /**
     * Yasin 24 Dec (thread "Améliorer le premier jour des nouveaux"): the first words stay a real challenge,
     * but never an expression, a place, a film or a footballer (DR BNJR, Saint-Christophe-et-Niévès…):
     * one everyday word. A category chosen on purpose keeps its own cards.
     */
    val BEGINNER_LEFT_OUT = setOf(Category.GEOGRAPHY, Category.CINEMA, Category.FOOTBALL)
    fun isBeginnerWord(card: Card, category: Category?): Boolean {
        if (card.wordFull.any { it == ' ' || it == '-' || it == '\'' || it == '’' }) return false
        return category != null || card.category !in BEGINNER_LEFT_OUT
    }
    fun deal(cards: List<Card>, category: Category?, difficulty: Difficulty?, progress: Progress): List<Card> {
        if (difficulty == null && classicWordsFound(progress) < BEGINNER_WORDS) {
            val first = candidates(cards.filter { isBeginnerWord(it, category) }, category, Difficulty.EASY, progress.recentCards)
            if (first.isNotEmpty()) return first
            val easy = candidates(cards, category, Difficulty.EASY, progress.recentCards)
            if (easy.isNotEmpty()) return easy
        }
        return candidates(cards, category, difficulty, progress.recentCards)
    }
}

/** Secret daily words: the card id names the day ("secret-2026-10-14"). */
object SecretDaily {
    fun cardId(day: String) = "secret-$day"
    fun day(cardId: String): String? = if (cardId.startsWith("secret-")) cardId.removePrefix("secret-") else null
}

object Mistakes {
    /** "sans faute", "1 erreur", "3 erreurs": wrong guesses on the day's word. */
    fun text(count: Int): String = when {
        count <= 0 -> "sans faute"
        count == 1 -> "1 erreur"
        else -> "$count erreurs"
    }
}

object Format {
    /** 1:05, then 1:02:05 past an hour (a daily word opened the night before and found the next evening). */
    fun clock(ms: Int): String {
        val total = maxOf(0, ms / 1000)
        if (total >= 3600) return "${total / 3600}:" + "%02d:%02d".format(total % 3600 / 60, total % 60)
        return "${total / 60}:" + "%02d".format(total % 60)
    }
    /** A result: "1,8 s" under 10 seconds (tenths cut, never rounded up to "10,0 s"), then like clock. */
    fun time(ms: Int): String { val t = maxOf(0, ms); return if (t < 10_000) "${t / 1000},${t % 1000 / 100} s" else clock(t) }
    /** French grouping with a narrow no-break space: 12 345. */
    fun number(value: Int): String = "%,d".format(java.util.Locale.US, value).replace(',', ' ')
    /** "0 mot trouvé", "1 mot trouvé", "459 mots trouvés" (French: plural from 2). */
    fun wordsFound(value: Int): String = number(value) + if (value > 1) " mots trouvés" else " mot trouvé"
    /** 1er, 2e, 3e… */
    fun ordinal(value: Int): String = if (value == 1) "1er" else "${number(value)}e"
    fun seconds(ms: Int?): String = ms?.let { String.format(java.util.Locale.FRENCH, "%.1f s", it / 1000.0) } ?: "—"
    fun countdown(seconds: Long): String { val s = maxOf(0, seconds); return "%02d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) }
    /** Time left before the next daily word, calm: "20 h", then "45 min" in the last hour. */
    fun nextWord(seconds: Long): String { val s = maxOf(0, seconds); return if (s >= 3600) "${s / 3600} h" else "${maxOf(1, (s + 59) / 60)} min" }
    /** "mardi" for a yyyy-MM-dd key. */
    fun weekday(key: String): String = runCatching {
        LocalDate.parse(key).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.FRENCH)
    }.getOrDefault(key)
    /** "Mardi 21 octobre" for a yyyy-MM-dd key. */
    fun day(key: String): String = runCatching {
        LocalDate.parse(key).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.FRENCH)).replaceFirstChar { it.uppercase() }
    }.getOrDefault(key)
}

/** Letters and digits that cannot be confused when read aloud or typed (no I, O, 0, 1). */
object FriendCode {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun normalize(text: String): String = text.uppercase().filter { it in ALPHABET }.take(6)
    fun random(): String = (1..6).map { ALPHABET.random() }.joinToString("")
}

/** The public site: rules, privacy policy, and the link that ends every share. */
object Site {
    const val URL = "https://cnsnn-9ctosy.web.app"
    const val RULES = "$URL/regles"
    const val PRIVACY = "$URL/confidentialite"
    /** What shares end with: opens CNSNN when installed, otherwise the App Store or Google Play of that phone. */
    const val APP = "$URL/app"
    fun friendInvite(code: String) = FriendInvite.shareText(code)
}

/** The community rules every player accepts (same text and version as the iPhone app and the site). */
object CommunityRules {
    const val VERSION = 1
    const val TITLE = "Règles de la communauté"
    val items = listOf(
        "Un pseudo correct : pas d’insulte, de propos haineux ou sexuels, ni d’usurpation d’identité.",
        "Des cartes pour tous : les mots et indices proposés ne contiennent rien d’offensant ni de données personnelles.",
        "Pas de triche : ni programme, ni aide automatique, ni comptes multiples pour fausser les classements.",
        "Du respect : pas de harcèlement, pas de signalements abusifs.",
        "La modération peut refuser une carte, masquer un pseudo ou suspendre un compte. Une question : jeucnsnn@gmail.com.",
    )
    /**
     * A player who chose their pseudo and has not accepted the current version yet. A player with the
     * automatic pseudo has written nothing others can see: they accept when they choose a pseudo or propose a word.
     */
    fun mustAccept(progress: Progress): Boolean =
        progress.username.isNotEmpty() && !NameFilter.isAutomatic(progress.username) && !accepted(progress)
    fun accepted(progress: Progress): Boolean = (progress.rulesVersion ?: 0) >= VERSION
}

/** The Mot du jour allows 20 guesses, each counted by the server before it is checked. */
object Guesses {
    const val MAX = 20
    /** The rules accept a win only 1.5 s after the server start (`finishes`); a little margin for the trip. */
    const val EARLIEST_WIN_MS = 1_800
    /** A refused win this early may only be the phone's clock running behind the server's: try once more. */
    const val EARLY_WIN_RETRY_MS = 6_000
    /** "Plus que 3 essais" once 5 or fewer remain, null before. */
    fun remainingText(used: Int): String? {
        val left = MAX - used
        return when {
            left > 5 || left < 1 -> null
            left == 1 -> "Plus qu’un essai"
            else -> "Plus que $left essais"
        }
    }
}

/**
 * Rattrapage: the daily words of the week (Monday to yesterday) a player missed can be played later.
 * They count in the week's ranking with 5 minutes more, and stay out of the day's ranking. A day opens
 * at the player's own midnight (firestore.rules `catchUpOpen` accepts it once the day is over somewhere).
 * Same rule as CatchUp in Core/GameRules.swift.
 */
object CatchUp {
    sealed interface Status {
        /** Played, on the day or caught up: found or not. */
        data class Played(val found: Boolean) : Status
        /** Missed, can be caught up now. */
        data object Open : Status
        /** Missed, not over on this phone yet: opens at that time. */
        data class Later(val at: Instant) : Status
        /** Today, not played yet. */
        data object Today : Status
        /** Later this week. */
        data object Coming : Status
    }
    data class Day(val key: String, val status: Status)

    /** The midnight that ends the day in `zone`. */
    fun opensAt(day: String, zone: ZoneId = ZoneId.systemDefault()): Instant? = runCatching { LocalDate.parse(day).plusDays(1).atStartOfDay(zone).toInstant() }.getOrNull()

    /** Monday to Sunday of today's week. `results`: day to found. */
    fun week(today: String, results: Map<String, Boolean>, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): List<Day> {
        val date = runCatching { LocalDate.parse(today) }.getOrNull() ?: return emptyList()
        val monday = date.minusDays(date.dayOfWeek.value - 1L)
        return (0L until 7L).map { offset ->
            val day = monday.plusDays(offset)
            val key = day.toString()
            val opens = opensAt(key, zone)
            val found = results[key]
            Day(key, when {
                found != null -> Status.Played(found)
                day.isAfter(date) -> Status.Coming
                day == date -> Status.Today
                opens != null && opens.isAfter(now) -> Status.Later(opens)
                else -> Status.Open
            })
        }
    }
    /** The days of today's week before today, Monday first (none on Monday). */
    fun days(today: String, results: Map<String, Boolean>, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): List<Day> {
        val date = runCatching { LocalDate.parse(today) }.getOrNull() ?: return emptyList()
        return week(today, results, now, zone).take(date.dayOfWeek.value - 1)
    }
    /** Missed days still to play, open now or later today. */
    fun toPlay(days: List<Day>): Int = days.count { it.status == Status.Open || it.status is Status.Later }
}

/**
 * Trap day of the Mot du jour (1.7.1, Yasin 11 Dec): everyone sees the same consonants, but each account has
 * its own word, so a word whispered by someone else is refused. Variant 0 is the usual word (older apps all
 * play it); the others are read at their index in the day's lists. Same as firestore.rules uidBucket /
 * variantOf, Firebase/tools/daily.mjs and iOS Core/GameRules.swift DailyVariant.
 */
object DailyVariant {
    /** The account's variant: named by hand in [assign], else from the uid's last character. */
    fun of(uid: String, variants: Int, assign: Map<String, Int> = emptyMap()): Int {
        if (variants <= 1) return 0
        assign[uid]?.let { if (it in 0 until variants) return it }
        return bucket(uid) % variants
    }
    /** 0 for 0-9 A-K, 1 for L-Z a-f, 2 for g-z (the uid's last character). */
    fun bucket(uid: String): Int = when (uid.lastOrNull()) {
        null -> 0
        in '0'..'9', in 'A'..'K' -> 0
        in 'L'..'Z', in 'a'..'f' -> 1
        else -> 2
    }
    /** Element [variant] of a list read from Firestore, else the usual value. */
    fun <T> pick(list: List<T>?, variant: Int, usual: T?): T? =
        if (variant > 0 && list != null && variant < list.size) list[variant] else usual
}
