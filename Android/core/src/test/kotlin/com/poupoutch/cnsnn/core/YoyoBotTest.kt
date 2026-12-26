package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.random.Random

class YoyoBotTest {
    private fun card(d: Difficulty) = Card("c", "MOT", "indice", Category.entries.first(), d)
    private val five = listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD, Difficulty.EASY, Difficulty.MEDIUM).map(::card)

    @Test fun firstLevelFromUsualTime() {
        assertEquals(YoyoBot.FIRST_WORD_MS, YoyoBot.firstLevel(emptyList()).wordMs)
        // Median 50 s for 5 words = 10 s a word, a little slower: 11.5 s.
        assertEquals(11_500L, YoyoBot.firstLevel(listOf(40_000, 50_000, 90_000)).wordMs)
        assertEquals(YoyoBot.MIN_WORD_MS, YoyoBot.firstLevel(listOf(1_000)).wordMs)
        assertEquals(YoyoBot.MAX_WORD_MS, YoyoBot.firstLevel(listOf(900_000)).wordMs)
    }

    @Test fun fasterAfterAWinSlowerAfterALoss() {
        val level = YoyoBot.Level(10_000, played = 10)
        assertEquals(9_500L, YoyoBot.next(level, LiveDuel.Result.WON).wordMs)
        assertEquals(10_800L, YoyoBot.next(level, LiveDuel.Result.LOST).wordMs)
        assertEquals(10_000L, YoyoBot.next(level, LiveDuel.Result.DRAW).wordMs)
        assertEquals(11, YoyoBot.next(level, LiveDuel.Result.DRAW).played)
        // The first duels: the player's own rhythm, a little slower (40 s for 5 words = 8 s, then 9.2 s).
        assertEquals(9_200L, YoyoBot.next(YoyoBot.Level(25_000), LiveDuel.Result.WON, 40_000).wordMs)
        // Then bigger steps for a while.
        assertTrue(YoyoBot.next(YoyoBot.Level(10_000, 3), LiveDuel.Result.LOST).wordMs > 11_500)
    }

    @Test fun planIsFixedAndGoesForward() {
        val level = YoyoBot.Level(10_000)
        val plan = YoyoBot.plan(five, level, 7uL)
        assertEquals(plan, YoyoBot.plan(five, level, 7uL))
        assertEquals(5, plan.doneMs.size)
        assertTrue(plan.doneMs.zipWithNext().all { (a, b) -> b > a })
        val base = LiveDuel.Side(YoyoBot.UID, YoyoBot.NAME)
        assertEquals(0, plan.side(base, 1_000, 0).done)
        val end = plan.side(base, 1_000, plan.doneMs.last())
        assertEquals(5, end.done)
        assertEquals(1_000 + plan.doneMs.last(), end.finishedMs)
        // As a duel would count it: finish minus start, plus 20 s per word passed.
        val duel = LiveDuel("y", emptyList(), 0, 1_000, LiveDuel.Side("me", "Moi"), end)
        assertEquals(plan.scoreMs, duel.scoreMs(end))
    }

    /** The same draws as on the iPhone: seed 7, 10 s a word (YoyoBotTests.swift testSameDrawsAsAndroid). */
    @Test fun sameDrawsAsIphone() {
        assertEquals(listOf(7_686L, 17_910L, 29_557L, 39_061L, 46_797L), YoyoBot.plan(five, YoyoBot.Level(10_000), 7uL).doneMs)
    }

    /** Players from very fast to very slow: about 6 duels out of 10 won once Yoyo has found their level, and the first one easy. */
    @Test fun aboutSixWinsOutOfTen() {
        for (usualMs in listOf(4_000L, 8_000L, 12_000L, 20_000L)) {
            var won = 0; var counted = 0; var firstWon = 0
            repeat(200) { run ->
                val random = Random(run * 31 + usualMs)
                fun player(): Long {
                    var t = 0L; var skips = 0
                    for (c in five) {
                        val weight = when (c.difficulty) { Difficulty.EASY -> 0.8; Difficulty.MEDIUM -> 1.0; Difficulty.HARD -> 1.3 }
                        val w = (usualMs * weight * exp(random.nextDouble(-0.6, 0.6))).toLong()
                        if (w > usualMs * 2.5) { t += usualMs * 3 / 2; skips++ } else t += w
                    }
                    return t + skips * ChallengeRules.SKIP_PENALTY_MS
                }
                var level = YoyoBot.firstLevel(emptyList())
                for (duel in 0 until 40) {
                    val mine = player()
                    val result = if (mine < YoyoBot.plan(five, level, random.nextLong().toULong()).scoreMs) LiveDuel.Result.WON else LiveDuel.Result.LOST
                    if (duel == 0 && result == LiveDuel.Result.WON) firstWon++
                    if (duel >= 10) { counted++; if (result == LiveDuel.Result.WON) won++ }
                    level = YoyoBot.next(level, result, mine)
                }
            }
            val rate = won.toDouble() / counted
            assertTrue("$usualMs ms a word: $rate", rate in 0.52..0.70)
            assertTrue("$usualMs ms a word, first duel: $firstWon/200", firstWon >= 150)
        }
    }
}
