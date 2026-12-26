package com.poupoutch.cnsnn.core

// Yoyo, the mascot, plays a duel when nobody else is there (Yasin, 27 Dec 2026). Openly Yoyo, never a fake
// pseudo; played on the phone alone (nothing written on the server, no Éclairs won or lost). Real players
// always come first: he is offered only once the search found nobody. The same rules as Core/YoyoBot.swift.
//
// His level: a time per word, chosen before the start and never changed by the score of the duel. It begins
// a little slower than the player's usual time (their past 5-word duels and challenges), then after each duel
// against him he goes a little faster when the player won, a little slower when the player lost. These steps
// settle where the player wins about 6 duels out of 10, whatever their speed (YoyoBotTest simulates it).

object YoyoBot {
    const val UID = "yoyo"
    const val NAME = "Yoyo"
    /** His picture: Yoyo à lunettes. */
    const val SIGN = "facile"

    /** Without any 5-word result yet: a calm pace, so a new player wins the first duels. */
    const val FIRST_WORD_MS = 25_000L
    const val MIN_WORD_MS = 3_000L
    const val MAX_WORD_MS = 45_000L
    /** He starts this much slower than the player's usual time per word. */
    const val EASE = 1.15
    /** After a duel the player won, then lost: about 6 wins out of 10 in the long run (ln 1.08 / (ln 1.08 − ln 0.95)). */
    const val AFTER_WIN = 0.95
    const val AFTER_LOSS = 1.08
    /** One word out of 12, he passes it (and takes the 20 s, like everyone). */
    const val SKIP_ONE_IN = 12

    /** Where Yoyo stands for this player, kept on the phone. */
    data class Level(val wordMs: Long, val played: Int = 0)

    /** The first level: from the player's 5-word scores (duels and challenges), or a calm pace. */
    fun firstLevel(myScoresMs: List<Long>): Level {
        val scores = myScoresMs.filter { it > 0 }.sorted()
        val usual = if (scores.isEmpty()) FIRST_WORD_MS else (scores[scores.size / 2] / ChallengeRules.WORDS * EASE).toLong()
        return Level(clamp(usual))
    }

    /**
     * After a duel against him, with the player's own time when they finished. The first 3 times he takes the
     * player's rhythm from that time (a little slower); after that, small steps only.
     */
    fun next(level: Level, result: LiveDuel.Result, myScoreMs: Long? = null): Level {
        if (level.played < LEARNING && myScoreMs != null && myScoreMs > 0) return Level(clamp((myScoreMs / ChallengeRules.WORDS * EASE).toLong()), level.played + 1)
        val steps = if (level.played < 2 * LEARNING) 2 else 1
        val factor = when (result) { LiveDuel.Result.WON -> AFTER_WIN; LiveDuel.Result.LOST -> AFTER_LOSS; LiveDuel.Result.DRAW -> 1.0 }
        var ms = level.wordMs.toDouble()
        repeat(steps) { ms *= factor }
        return Level(clamp(ms.toLong()), level.played + 1)
    }
    /** Duels in which he learns the player's rhythm from their time. */
    const val LEARNING = 3

    /** The moment (ms after the start) he is done with each word, and which ones he passes: all fixed before the start. */
    data class Plan(val doneMs: List<Long>, val skipped: List<Boolean>) {
        /** His side of the duel, [elapsedMs] after the start. */
        fun side(base: LiveDuel.Side, startMs: Long, elapsedMs: Long): LiveDuel.Side {
            val done = doneMs.count { it <= elapsedMs }
            return base.copy(done = done, skips = skipped.take(done).count { it },
                finishedMs = if (done == doneMs.size) startMs + doneMs.last() else null)
        }
        val scoreMs: Long get() = doneMs.last() + skipped.count { it } * ChallengeRules.SKIP_PENALTY_MS
    }

    /** Slower on hard words, a little luck on each one. */
    fun plan(cards: List<Card>, level: Level, seed: ULong): Plan {
        val random = ModeRandom(seed)
        var at = 0L
        val done = mutableListOf<Long>()
        val skipped = mutableListOf<Boolean>()
        for (card in cards) {
            val pass = random.int(SKIP_ONE_IN) == 0
            val weight = when (card.difficulty) { Difficulty.EASY -> 0.8; Difficulty.MEDIUM -> 1.0; Difficulty.HARD -> 1.3 }
            // From 0.6 to 1.4 times his pace, 1 on average.
            val luck = 0.6 + 0.8 * random.int(1001) / 1000.0
            at += if (pass) (level.wordMs * 0.6).toLong() else (level.wordMs * weight * luck).toLong()
            done += at
            skipped += pass
        }
        return Plan(done, skipped)
    }

    private fun clamp(ms: Long) = ms.coerceIn(MIN_WORD_MS, MAX_WORD_MS)
}
