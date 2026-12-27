package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuelRankingTest {
    private fun duel(id: String = "d", mine: Int? = 10, theirs: Int? = 10, created: Long = 0, counted: Boolean = false) = LiveDuel(id, emptyList(), created, created + 5_000,
        LiveDuel.Side("me", "Moi", done = 5, finishedMs = created + 25_000, bolts = mine, counted = counted),
        LiveDuel.Side("lea", "Léa", done = 5, finishedMs = created + 40_000, bolts = theirs))
    private val me = DuelRating("me", "Moi", bolts = 10, best = 12, wins = 4, losses = 2)

    @Test fun boltsWonAndLost() {
        assertEquals(3, DuelBolts.change(LiveDuel.Result.WON, 10, 10))
        assertEquals(4, DuelBolts.change(LiveDuel.Result.WON, 10, 11))
        assertEquals(3, DuelBolts.change(LiveDuel.Result.WON, 10, null))
        assertEquals(-1, DuelBolts.change(LiveDuel.Result.LOST, 10, 50))
        val won = DuelBolts.after(me, duel(theirs = 30), LiveDuel.Result.WON, "2026-12-24")!!
        assertEquals(14, won.bolts); assertEquals(14, won.best); assertEquals("5 V · 2 D", won.tally)
        assertEquals(mapOf("lea" to 1), won.today)
        val lost = DuelBolts.after(me, duel(), LiveDuel.Result.LOST, "2026-12-24")!!
        assertEquals(9, lost.bolts); assertEquals(12, lost.best); assertEquals(3, lost.losses)
        assertEquals(0, DuelBolts.after(DuelRating("me", "Moi"), duel(), LiveDuel.Result.LOST, "2026-12-24")!!.bolts)
        assertNull(DuelBolts.after(me, duel(), LiveDuel.Result.DRAW, "2026-12-24"))
    }

    @Test fun threeDuelsADayAgainstTheSamePlayer() {
        var rating = me
        repeat(3) { rating = DuelBolts.after(rating, duel(), LiveDuel.Result.WON, "2026-12-24")!! }
        assertNull(DuelBolts.after(rating, duel(), LiveDuel.Result.WON, "2026-12-24"))
        assertEquals(1, DuelBolts.after(rating, duel(), LiveDuel.Result.WON, "2026-12-25")!!.today["lea"])
    }

    @Test fun closestOpponentFirst() {
        val places = listOf(DuelMatch.Place("old", "Ancien", null, 1), DuelMatch.Place("far", "Loin", 200, 2),
            DuelMatch.Place("near", "Proche", 45, 4), DuelMatch.Place("near2", "Proche2", 35, 3))
        assertEquals(listOf("near2", "near", "far", "old"), DuelMatch.order(places, 40, 0).map { it.uid })
        // Once the line is busy: only the same level at first, then anyone.
        assertEquals(listOf("near2", "near"), DuelMatch.order(places, 40, 3_000, levelWaitMs = 8_000).map { it.uid })
        assertEquals(4, DuelMatch.order(places, 40, 8_000, levelWaitMs = 8_000).size)
        assertEquals(1, DuelMatch.order(places.take(1), 40, 0).size)
    }

    @Test fun emotesOpenWithBolts() {
        assertEquals(listOf("mdr", "pleure", "facile", "respect"), DuelEmotes.owned(0).map { it.id })
        assertEquals(DuelEmotes.all, DuelEmotes.owned(100))
        assertEquals(DuelEmotes.all.size, DuelEmotes.all.map { it.id }.toSet().size)
        // The server takes these ids only, and an emote ends before the next one can go.
        assertTrue(DuelEmotes.all.all { Regex("[a-z0-9]{1,16}").matches(it.id) && it.ms < DuelEmotes.EVERY_MS - 1_000 })
        assertEquals(listOf(4, 6, 6, 7, 7, 8, 8, 9), listOf(14, 15, 29, 30, 59, 60, 99, 100).map { DuelEmotes.owned(it).size })
        assertEquals("reflexion", DuelEmotes.next(14)?.id); assertNull(DuelEmotes.next(100))
        assertEquals(listOf("reflexion", "quoi"), DuelEmotes.opened(13, 16).map { it.id }); assertEquals(listOf("rage"), DuelEmotes.opened(97, 100).map { it.id })
        assertTrue(DuelEmotes.opened(16, 16).isEmpty() && DuelEmotes.opened(16, 19).isEmpty())
        assertNull(DuelEmotes.of("inconnue"))
    }

    @Test fun logReadsOnlyWhatIsNew() {
        val now = 2_000_000_000_000L
        fun id(ms: Long) = ChallengeRules.newId(ms, "x")
        val old = duel(id(now - 3_600_000), created = now - 3_600_000, counted = true)
        val pending = duel(id(now - 1_800_000), created = now - 1_800_000)
        val last = duel(id(now - 1_700_000), created = now - 1_700_000, counted = true)
        assertEquals(last.id, DuelLog.cursor(listOf(last, old), "me", now))
        // A duel not counted yet is read again, with those after it.
        assertEquals(old.id, DuelLog.cursor(listOf(last, pending, old), "me", now))
        assertTrue(DuelLog.cursor(emptyList(), "me", now) < old.id)
        val kept = DuelLog.merge(listOf(pending, old), listOf(last, pending))
        assertEquals(listOf(last.id, pending.id, old.id), kept.map { it.id })
        assertEquals(listOf(pending.id), DuelLog.toCount(kept, "me", now).map { it.first.id })
        assertEquals(LiveDuel.Result.WON, DuelLog.results(kept, "me", now).first().second)
        assertEquals("0:20 contre 0:35", DuelLog.score(last, "me"))
        val chrono = last.copy(mode = DuelMode.CHRONO, from = last.from.copy(done = 9), to = last.to.copy(done = 8, skips = 1))
        assertEquals("9 mots contre 7", DuelLog.score(chrono, "me"))
        // Nobody is searching: each opponent once, with their last duel, unless its rematch was already sent.
        val other = last.copy(id = id(now - 1_600_000), to = last.to.copy(uid = "third", name = "Noah"))
        val all = DuelLog.merge(kept, listOf(other))
        assertEquals(listOf(other.id, last.id), DuelLog.toChallenge(all, "me", now, emptySet()).map { it.first.id })
        assertEquals(listOf(other.id), DuelLog.toChallenge(all, "me", now, setOf(last.id)).map { it.first.id })
        assertEquals(1, DuelLog.toChallenge(all, "me", now, emptySet(), max = 1).size)
    }

    /** The words to complete while waiting: short, easy, accents found with the plain key. */
    @Test fun warmupWords() {
        assertTrue(DuelWarmup.pool.size > 100)
        assertTrue(DuelWarmup.pool.all { it.difficulty == Difficulty.EASY && DuelWarmup.fits(it.wordFull) })
        assertEquals(listOf(1, 3, 6), DuelWarmup.gaps("LÉGENDE"))
        assertEquals('E', DuelWarmup.key('É'))
        assertNull(DuelWarmup.key('L'))
        for (refused in listOf("Œuf", "Brest", "Pomme de terre", "Ouistiti", "Porte-clé")) assertFalse(refused, DuelWarmup.fits(refused))
    }

    @Test fun rivalIsTheOpponentMetMost() {
        val now = 2_000_000_000_000L
        fun id(ms: Long) = ChallengeRules.newId(ms, "x")
        val won = duel(id(now - 3_600_000), created = now - 3_600_000, counted = true)
        val lost = won.copy(id = id(now - 3_000_000), createdMs = now - 3_000_000, startMs = now - 2_995_000,
            from = won.from.copy(finishedMs = now - 2_900_000), to = won.to.copy(finishedMs = now - 2_960_000))
        val tom = won.copy(id = id(now - 2_000_000), to = won.to.copy(uid = "tom", name = "Tom"))
        assertNull(DuelLog.rival(listOf(won, tom), "me", now))
        assertEquals(DuelLog.Rival("lea", "Léa", 1, 1), DuelLog.rival(listOf(tom, lost, won), "me", now))
        assertEquals(setOf("lea", "tom"), DuelLog.opponents(listOf(tom, lost, won), "me"))
    }
}
