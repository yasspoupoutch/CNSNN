package com.poupoutch.cnsnn.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

// The Éclairs ⚡ of the live duels: won and lost duel after duel, they rank the players and, later, bring
// together players of the same level. Same rules as Core/DuelRanking.swift; the server checks every change
// (duelRanking/{uid} in Firebase/firestore.rules).

/** A player's line in the duel ranking. */
@Serializable
data class DuelRating(
    val uid: String,
    val name: String,
    val bolts: Int = 0,
    /** The most Éclairs ever held: what an emote needs stays earned after a defeat. */
    val best: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    /** The day (UTC) of the last duel counted, and how many counted that day against each opponent. */
    val day: String = "",
    val today: Map<String, Int> = emptyMap(),
    val avatar: Int? = null,
    val sign: String? = null,
) {
    /** "8 V · 5 D". */
    val tally: String get() = "$wins V · $losses D"
    fun countedToday(opponent: String, day: String): Int = if (day == this.day) today[opponent] ?: 0 else 0
}

object DuelBolts {
    const val WIN = 3
    const val LOSS = 1
    /** One more for beating a player who had more Éclairs. */
    const val UPSET = 1
    /** Against the same opponent, only the first duels of the day count (no win handed over again and again). */
    const val PER_OPPONENT = 3
    const val TOP = 50

    /** What a result brings, before the floor at zero. */
    fun change(result: LiveDuel.Result, mine: Int?, theirs: Int?): Int = when (result) {
        LiveDuel.Result.WON -> WIN + if (mine != null && theirs != null && theirs > mine) UPSET else 0
        LiveDuel.Result.LOST -> -LOSS
        LiveDuel.Result.DRAW -> 0
    }

    /** The line after a duel; null when it changes nothing (a draw, or too many duels today against this player). */
    fun after(rating: DuelRating, duel: LiveDuel, result: LiveDuel.Result, day: String): DuelRating? {
        val opponent = duel.theirs(rating.uid)
        val counted = rating.countedToday(opponent.uid, day)
        if (result == LiveDuel.Result.DRAW || counted >= PER_OPPONENT) return null
        val bolts = maxOf(0, rating.bolts + change(result, duel.mine(rating.uid).bolts, opponent.bolts))
        return rating.copy(bolts = bolts, best = maxOf(rating.best, bolts),
            wins = rating.wins + if (result == LiveDuel.Result.WON) 1 else 0,
            losses = rating.losses + if (result == LiveDuel.Result.LOST) 1 else 0,
            day = day, today = (if (day == rating.day) rating.today else emptyMap()) + (opponent.uid to counted + 1))
    }
}

/** Where a player stands: their place, how many are ranked, and what the next place asks for. */
data class DuelStanding(val rank: Int, val players: Int, val next: Next? = null) {
    data class Next(val rank: Int, val bolts: Int)
}

/**
 * The random opponent: the closest in Éclairs among those waiting. Taking someone far away beats taking
 * nobody, so while few players are around everyone is taken at once ([LEVEL_WAIT_MS] at 0); once the line
 * is busy, raising it makes the first seconds of a search wait for someone of the same level.
 */
object DuelMatch {
    data class Place(val uid: String, val name: String, val bolts: Int?, val atMs: Long)

    const val LEVEL_WAIT_MS = 0L
    const val CLOSE_BOLTS = 20

    /** Who to take, best first. A player on an older version (no Éclairs known) comes after the others. */
    fun order(places: List<Place>, mine: Int, waitedMs: Long, levelWaitMs: Long = LEVEL_WAIT_MS): List<Place> {
        fun gap(place: Place) = place.bolts?.let { abs(it - mine) } ?: Int.MAX_VALUE
        val allowed = if (waitedMs < levelWaitMs) places.filter { gap(it) <= CLOSE_BOLTS } else places
        return allowed.sortedWith(compareBy({ gap(it) }, { it.atMs }))
    }
}

/**
 * What players send each other during a duel: Yoyo, animated, with a sound. The id travels and names the files
 * (Android assets/emotes and drawable emote_<id>, iPhone App/Resources/Emotes). [ms]: how long the animation
 * plays. [bolts]: the best Éclairs that open it for good (0: everyone has it).
 */
data class DuelEmote(val id: String, val label: String, val ms: Long, val bolts: Int = 0)

object DuelEmotes {
    val all = listOf(
        DuelEmote("mdr", "Mort de rire", 1767),
        DuelEmote("pleure", "Snif…", 3167),
        DuelEmote("facile", "Trop facile", 3167),
        DuelEmote("respect", "Respect", 3433),
        DuelEmote("reflexion", "Je réfléchis…", 3367, bolts = 10),
        DuelEmote("quoi", "Quoi ?!", 2367, bolts = 20),
        DuelEmote("eureka", "Eurêka !", 2600, bolts = 35),
        DuelEmote("tictac", "Tic tac !", 2933, bolts = 60),
        DuelEmote("rage", "Grrr !", 2933, bolts = 100),
    )
    /** One emote every 5 s: longer than any of them. */
    const val EVERY_MS = 5_000L

    /** Null for an emote of a newer version: nothing is shown. */
    fun of(id: String?): DuelEmote? = all.firstOrNull { it.id == id }
    fun owned(best: Int, among: List<DuelEmote> = all): List<DuelEmote> = among.filter { best >= it.bolts }
    fun next(best: Int, among: List<DuelEmote> = all): DuelEmote? = among.filter { best < it.bolts }.minByOrNull { it.bolts }
    /** The one a duel has just opened, when the best Éclairs went from [before] to [after]. */
    fun opened(before: Int, after: Int, among: List<DuelEmote> = all): DuelEmote? = among.filter { it.bolts in before + 1..after }.maxByOrNull { it.bolts }
}

/** The last duels of the player, kept on the phone and brought up to date with the new ones only. */
object DuelLog {
    const val SHOWN = 5
    private const val KEPT = 20
    /** A duel older than this has a result for good. */
    private const val SETTLED_MS = 15 * 60_000L
    /** Looked up at most this far back on a new phone. */
    private const val WINDOW_MS = 7 * 24 * 3_600_000L

    private fun settled(duel: LiveDuel, uid: String, now: Long) =
        now >= duel.createdMs + SETTLED_MS && (duel.mine(uid).counted || duel.isOpen || duel.isAsked)

    /** Duels with a greater id are read again: everything after the last one that can no longer change. */
    fun cursor(kept: List<LiveDuel>, uid: String, now: Long): String {
        val floor = (now - WINDOW_MS).coerceAtLeast(0).toString().padStart(13, '0')
        val oldest = kept.filter { !settled(it, uid, now) && it.id > floor }.minOfOrNull { it.id }
        val known = if (oldest != null) kept.filter { it.id < oldest } else kept
        return known.maxOfOrNull { it.id }?.takeIf { it > floor } ?: floor
    }
    fun merge(kept: List<LiveDuel>, fresh: List<LiveDuel>): List<LiveDuel> {
        val ids = fresh.map { it.id }.toSet()
        return (kept.filter { it.id !in ids } + fresh).filter { !it.isOpen }.sortedByDescending { it.id }.take(KEPT)
    }
    /** The duels with a result, latest first. */
    fun results(kept: List<LiveDuel>, uid: String, now: Long): List<Pair<LiveDuel, LiveDuel.Result>> =
        kept.mapNotNull { duel -> duel.result(uid, now)?.let { duel to it } }
    /** Those whose result is not in the player's Éclairs yet, oldest first. */
    fun toCount(kept: List<LiveDuel>, uid: String, now: Long): List<Pair<LiveDuel, LiveDuel.Result>> =
        results(kept, uid, now).filter { !it.first.mine(uid).counted }.reversed()
    /** The player met most often in the duels kept (2 at least), the latest on a tie: "Ton rival" in Profil. */
    data class Rival(val uid: String, val name: String, val wins: Int, val losses: Int)
    fun rival(kept: List<LiveDuel>, uid: String, now: Long): Rival? {
        data class Line(val rival: Rival, val played: Int, val latest: String)
        val seen = LinkedHashMap<String, Line>()
        for ((duel, result) in results(kept, uid, now)) {
            val other = duel.theirs(uid)
            if (other.uid.isEmpty()) continue
            val line = seen[other.uid] ?: Line(Rival(other.uid, other.name, 0, 0), 0, duel.id)
            seen[other.uid] = line.copy(played = line.played + 1, rival = line.rival.copy(
                wins = line.rival.wins + if (result == LiveDuel.Result.WON) 1 else 0,
                losses = line.rival.losses + if (result == LiveDuel.Result.LOST) 1 else 0))
        }
        return seen.values.filter { it.played >= 2 }.maxWithOrNull(compareBy<Line>({ it.played }, { it.latest }))?.rival
    }
    /** Everyone met in the duels kept: the player card's "Défier" works for them as for friends. */
    fun opponents(kept: List<LiveDuel>, uid: String): Set<String> = kept.map { it.theirs(uid).uid }.filter { it.isNotEmpty() }.toSet()
    /** Nobody is searching: the last opponents, once each, whose last duel has not had its 48-hour rematch yet. */
    fun toChallenge(kept: List<LiveDuel>, uid: String, now: Long, revenged: Set<String>, max: Int = 3): List<Pair<LiveDuel, LiveDuel.Result>> =
        results(kept, uid, now).distinctBy { it.first.theirs(uid).uid }.filter { it.first.id !in revenged }.take(max)
    /** "0:20 contre 0:35", or "9 mots contre 7". */
    fun score(duel: LiveDuel, uid: String): String {
        val me = duel.mine(uid); val other = duel.theirs(uid)
        if (me.quit || other.quit) return if (me.quit) "vous avez quitté" else "a quitté"
        if (duel.mode == DuelMode.CHRONO) return "${me.found} mot${if (me.found > 1) "s" else ""} contre ${other.found}"
        fun time(side: LiveDuel.Side) = duel.scoreMs(side)?.let(ChallengeFormat::time) ?: "—"
        return "${time(me)} contre ${time(other)}"
    }
}

/**
 * While looking for an opponent: easy words to complete by touching their vowels, one gap after the other.
 * For fun: nothing is counted nor kept.
 */
object DuelWarmup {
    private val vowels = "AEIOUY"
    /** Short words of letters only, with two to four vowels to find. */
    fun fits(word: String): Boolean = word.length in 4..8 && word.all { it.isLetter() && it !in "ŒÆœæ" } && word.count { WordEngine.isVowel(it) } in 2..4
    val pool: List<Card> by lazy { ChallengeRules.pool.filter { it.difficulty == Difficulty.EASY && fits(it.wordFull) } }
    /** The key of a letter: É is found with E. */
    fun key(letter: Char): Char? = WordEngine.normalize(letter.toString()).singleOrNull()?.takeIf { it in vowels }
    /** Where the vowels are, in order. */
    fun gaps(word: String): List<Int> = word.indices.filter { WordEngine.isVowel(word[it]) }
}
