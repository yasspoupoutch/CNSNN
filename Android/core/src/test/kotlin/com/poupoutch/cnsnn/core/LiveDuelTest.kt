package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveDuelTest {
    private fun duel(start: Long? = 10_000, from: LiveDuel.Side? = null, to: LiveDuel.Side? = null) =
        LiveDuel("d", emptyList(), 0, start, from ?: LiveDuel.Side("alice", "Alice"), to ?: LiveDuel.Side("bob", "Bob"))

    @Test fun waitingCountdownPlaying() {
        var d = duel(start = null, to = LiveDuel.Side("", ""))
        assertTrue(d.isOpen)
        assertEquals(LiveDuel.State.Waiting, d.state("alice", 1_000))
        assertFalse(d.joinClosed(14 * 60_000))
        assertTrue(d.joinClosed(15 * 60_000))
        d = d.copy(to = LiveDuel.Side("bob", "Bob"), startMs = 10_000)
        assertEquals(LiveDuel.State.Countdown, d.state("bob", 6_000))
        assertEquals(LiveDuel.State.Playing, d.state("bob", 10_000))
    }

    @Test fun firstToFinishWinsOnceTheOtherCanNoLongerCatchUp() {
        val d = duel(from = LiveDuel.Side("alice", "Alice", done = 5, skips = 1, finishedMs = 60_000))
        assertEquals(LiveDuel.State.Finished, d.state("alice", 60_000))
        assertNull(d.result("bob", 70_000))
        assertEquals(10_000L, d.leftToBeatMs("alice", 70_000))
        assertEquals(LiveDuel.Result.WON, d.result("alice", 80_001))
        assertEquals(LiveDuel.Result.LOST, d.result("bob", 80_001))
        val passed = d.copy(to = d.to.copy(skips = 1))
        assertEquals(LiveDuel.Result.WON, passed.result("alice", 60_001))
    }

    @Test fun bothFinishedBestScoreThenDraw() {
        val d = duel(from = LiveDuel.Side("alice", "Alice", done = 5, skips = 1, finishedMs = 60_000),
            to = LiveDuel.Side("bob", "Bob", done = 5, finishedMs = 75_000))
        assertEquals(LiveDuel.Result.WON, d.result("bob", 75_000))
        assertEquals(LiveDuel.Result.DRAW, d.copy(to = d.to.copy(finishedMs = 80_000)).result("alice", 80_000))
    }

    @Test fun quitLosesAndTimeLimit() {
        var d = duel()
        d = d.copy(to = d.to.copy(quit = true))
        assertEquals(LiveDuel.Result.WON, d.result("alice", 20_000))
        assertEquals(LiveDuel.Result.LOST, d.result("bob", 20_000))
        d = d.copy(from = d.from.copy(quit = true))
        assertEquals(LiveDuel.Result.DRAW, d.result("bob", 20_000))
        val slow = duel()
        assertNull(slow.result("alice", 10_000 + LiveDuelRules.MAX_MS - 1))
        assertEquals(LiveDuel.Result.DRAW, slow.result("alice", 10_000 + LiveDuelRules.MAX_MS))
    }

    @Test fun serverClock() {
        val clock = ServerClock()
        clock.learn(serverMs = 10_500, sentMs = 1_000, receivedMs = 1_400)
        assertEquals(9_300L, clock.offsetMs)
        assertEquals(11_300L, clock.now(2_000))
    }

    @Test fun inviteTextCarriesTheLink() {
        assertTrue(LiveDuelInvite.shareText("ABC234").contains("https://cnsnn-9ctosy.web.app/d/ABC234"))
        assertTrue(LiveDuelInvite.shareText("ABC234", DuelMode.CHRONO).contains("1 minute"))
    }

    @Test fun chronoMostWordsAfterTheMinute() {
        val start = 10_000L; val end = start + LiveDuelRules.CHRONO_MS
        val d = duel(start).copy(mode = DuelMode.CHRONO, from = LiveDuel.Side("alice", "Alice", done = 9, skips = 2, errors = 3),
            to = LiveDuel.Side("bob", "Bob", done = 6))
        assertEquals(7, d.from.found)
        assertEquals(LiveDuel.State.Playing, d.state("alice", end - 1))
        assertEquals(1L, d.leftMs(end - 1))
        // The minute is over: the last words are on their way, then the result.
        assertEquals(LiveDuel.State.Finished, d.state("alice", end))
        assertNull(d.result("alice", end + LiveDuelRules.CHRONO_GRACE_MS - 1))
        assertEquals(LiveDuel.Result.WON, d.result("alice", end + LiveDuelRules.CHRONO_GRACE_MS))
        assertEquals(LiveDuel.Result.LOST, d.result("bob", end + LiveDuelRules.CHRONO_GRACE_MS))
        // Both said they were done: no need to wait. A tie goes to fewer errors, then it is a draw.
        val both = d.copy(from = d.from.copy(finishedMs = end), to = d.to.copy(done = 7, finishedMs = end))
        assertEquals(LiveDuel.Result.LOST, both.result("alice", end))
        assertEquals(LiveDuel.Result.DRAW, both.copy(to = both.to.copy(errors = 3)).result("alice", end))
        assertEquals(LiveDuel.Result.WON, d.copy(to = d.to.copy(quit = true)).result("alice", start + 1))
        assertNull(d.scoreMs(d.from)); assertNull(both.leftToBeatMs("alice", end))
    }

    @Test fun chronoWordsAreKnownToEveryVersion() {
        val ids = LiveDuelRules.draw(21uL, mode = DuelMode.CHRONO)
        assertEquals(LiveDuelRules.CHRONO_WORDS, ids.toSet().size)
        assertTrue(ids.all { it in DuelCards.ids })
        val cards = ChallengeRules.cards(ids, LiveDuelRules.CHRONO_WORDS)!!
        assertTrue(cards.all { it.wordFull.length <= 9 && ' ' !in it.wordFull })
        assertEquals(listOf(20, 16, 4), listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD).map { level -> cards.count { it.difficulty == level } })
        assertEquals(ids, LiveDuelRules.draw(21uL, mode = DuelMode.CHRONO))
        assertNull(ChallengeRules.cards(ids))
        assertEquals(ChallengeRules.draw(21uL), LiveDuelRules.draw(21uL))
    }

    @Test fun modesOfADocument() {
        assertEquals(DuelMode.WORDS, DuelMode.of(null))
        assertEquals(DuelMode.CHRONO, DuelMode.of("chrono"))
        assertNull(DuelMode.of("teams"))
    }

    @Test fun rematchWaitsForAnAnswer() {
        val asked = duel(start = null)
        assertTrue(asked.isAsked); assertFalse(asked.isOpen)
        assertEquals(LiveDuel.State.Waiting, asked.state("alice", 1_000))
        assertFalse(asked.askClosed(29_999)); assertTrue(asked.askClosed(30_000))
    }
}
