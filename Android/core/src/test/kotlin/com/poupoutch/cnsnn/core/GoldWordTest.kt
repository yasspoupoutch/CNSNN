package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GoldWordTest {
    private fun daily(day: String, catchUp: Boolean? = null) =
        Attempt(cardID = "c", mode = GameMode.DAILY, correct = false, timeMs = 1000, date = Instant.now(), dailyKey = day, catchUp = catchUp)

    @Test fun weekRunsMondayToSunday() {
        assertEquals(listOf("2026-11-30", "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06"), GoldWord.week("2026-12-03"))
        assertEquals("2026-11-30", GoldWord.week("2026-12-06").first())
    }
    @Test fun sevenDaysOnTheirDayOpenTheWord() {
        val week = GoldWord.week("2026-12-06")
        assertTrue(GoldWord.status(Progress(attempts = week.map { daily(it) }), "2026-12-06").unlocked)
        val status = GoldWord.status(Progress(attempts = week.map { daily(it, catchUp = if (it == "2026-12-02") true else null) }), "2026-12-06")
        assertFalse(status.unlocked); assertTrue(status.missed); assertEquals(6, status.played)
        assertEquals(3, GoldWord.status(Progress(attempts = week.take(3).map { daily(it) }), "2026-12-03").played)
        // Monday to Wednesday played: Thursday is not missed yet (it is today), Friday is.
        assertFalse(GoldWord.status(Progress(attempts = week.take(3).map { daily(it) }), "2026-12-03").missed)
        assertTrue(GoldWord.status(Progress(attempts = week.take(3).map { daily(it) }), "2026-12-04").missed)
    }
    @Test fun neverOpenBeforeSunday() {
        // Monday to Saturday all played: still closed on Saturday, even at 23:59; Sunday's word is what opens it.
        val week = GoldWord.week("2026-12-06")
        val sixDays = week.dropLast(1).map { daily(it) }
        for (day in week.dropLast(1)) assertFalse(day, GoldWord.status(Progress(attempts = sixDays), day).unlocked)
        assertFalse(GoldWord.status(Progress(attempts = sixDays), "2026-12-06").unlocked)
        assertTrue(GoldWord.status(Progress(attempts = sixDays + daily("2026-12-06")), "2026-12-06").unlocked)
        // The Monday after: a new week, closed again.
        assertFalse(GoldWord.status(Progress(attempts = week.map { daily(it) }), "2026-12-07").unlocked)
    }
    @Test fun badgesFromCompleteWeeks() {
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 5, 6, 6), listOf(0, 1, 2, 3, 5, 10, 20, 40, 90).map { GoldWord.badge(it) })
        assertEquals(2 to true, GoldWord.decode(7))
    }
}
