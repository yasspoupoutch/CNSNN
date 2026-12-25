package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ProgressionTest {
    private val now = Instant.parse("2026-12-20T10:00:00Z")
    private fun found(n: Int, date: Instant = now) = Progress().copy(attempts = List(n) { Attempt(cardID = "c$it", mode = GameMode.CLASSIC, correct = true, timeMs = 1000, date = date) })

    @Test fun dailyCheer() {
        fun daily(day: String, ms: Int) = Attempt(cardID = day, mode = GameMode.DAILY, correct = true, timeMs = ms, date = now, dailyKey = day)
        assertEquals("Votre meilleur temps sur un mot du jour !",
            DailyCheer.line(Progress().copy(attempts = listOf(daily("2026-12-13", 30_000), daily("2026-12-14", 60_000), daily("2026-12-15", 20_000))), "2026-12-15"))
        assertEquals("0:20 plus vite qu’hier",
            DailyCheer.line(Progress().copy(attempts = listOf(daily("2026-12-13", 10_000), daily("2026-12-14", 60_000), daily("2026-12-15", 40_000))), "2026-12-15"))
        assertEquals("3e mot du jour trouvé, encore 4 pour le badge Bronze III",
            DailyCheer.line(Progress().copy(attempts = listOf(daily("2026-12-13", 10_000), daily("2026-12-14", 20_000), daily("2026-12-15", 40_000))), "2026-12-15"))
        assertEquals("1er mot du jour trouvé, encore 2 pour le badge Bronze II",
            DailyCheer.line(Progress().copy(attempts = listOf(daily("2026-12-15", 40_000))), "2026-12-15"))
    }

    @Test fun newPlayerOpensModesWithWords() {
        val four = found(4)
        assertFalse(Progression.isOpen(Unlockable.SURVIVAL, four, false))
        assertEquals(1, Progression.wordsLeft(Unlockable.SURVIVAL, four, false))
        assertEquals(0, Progression.wordsLeft(Unlockable.DUEL, four, false))
        assertEquals(11, Progression.wordsLeft(Unlockable.TOURNAMENT, four, false))
        val five = found(5)
        assertTrue(Progression.isOpen(Unlockable.SURVIVAL, five, false))
        assertTrue(Progression.isOpen(Unlockable.DUEL, Progress(), false))
        assertFalse(Progression.isOpen(Unlockable.SPRINT, five, false))
        assertTrue(Progression.isOpen(Unlockable.TOURNAMENT, found(30), false))
    }

    @Test fun sprintAndSurvivalWordsCount() {
        val (p, _) = found(5).recordingMode(PlayMode.SURVIVAL, mapOf(ModeStat.WORDS to 12), mapOf(ModeStat.GAMES to 1, ModeStat.FOUND to 12), "d")
        assertEquals(17, Progression.wordsFound(p))
        assertTrue(Progression.isOpen(Unlockable.SPRINT, p, false))
    }

    @Test fun veteransKeepEverything() {
        val old = found(1, Instant.parse("2026-11-01T10:00:00Z"))
        assertTrue(Unlockable.entries.all { Progression.isOpen(it, old, false) })
        assertTrue(Progression.isOpen(Unlockable.DUEL, Progress(), true))
    }

    @Test fun milestones() {
        assertEquals(0, Progression.milestone(9)); assertEquals(10, Progression.milestone(10)); assertEquals(100, Progression.milestone(249))
        assertEquals(50, Progression.nextMilestone(10)); assertNull(Progression.nextMilestone(10_000))
    }

    @Test fun pendingMoments() {
        val seen = Progression.initialSeen(found(4), false)
        assertEquals(setOf("duel"), seen.first); assertEquals(0, seen.second)
        assertEquals(listOf(Progression.Moment.Unlocked(Unlockable.SURVIVAL)), Progression.pending(found(5), false, seen.first, seen.second))
        val all = Progression.pending(found(30), false, setOf("survival", "duel"), 0)
        assertEquals(listOf(Progression.Moment.Unlocked(Unlockable.SPRINT), Progression.Moment.Unlocked(Unlockable.TOURNAMENT), Progression.Moment.Milestone(10)), all)
        assertEquals(setOf("survival"), Progression.opened(Unlockable.SURVIVAL))
        // The Duel is open from the install: never a moment, even on a phone that never noted it.
        assertEquals(listOf<Progression.Moment>(), Progression.pending(found(0), false, setOf(), 0))
        assertEquals(setOf("tournament"), Progression.opened(Unlockable.TOURNAMENT))
    }
}

class JoinedThisWeekTest {
    private fun daily(day: String) = Attempt(cardID = "c", mode = GameMode.DAILY, correct = true, timeMs = 1000, date = Instant.EPOCH, dailyKey = day)
    @Test fun firstWordMidWeek() {
        assertTrue(GoldWord.joinedThisWeek(Progress().copy(attempts = listOf(daily("2026-12-03"))), "2026-12-03"))
        assertFalse(GoldWord.joinedThisWeek(Progress().copy(attempts = listOf(daily("2026-11-30"), daily("2026-12-03"))), "2026-12-03"))
        assertFalse(GoldWord.joinedThisWeek(Progress().copy(attempts = listOf(daily("2026-11-20"))), "2026-12-03"))
        assertFalse(GoldWord.joinedThisWeek(Progress(), "2026-12-03"))
    }
}
