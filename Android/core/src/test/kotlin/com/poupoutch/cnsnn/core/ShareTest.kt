package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** The Wordle-like share of the Mot du jour (same numbers as Tests/Core/DailyScheduleTests.swift). */
class ShareTest {
    private fun attempt(timeMs: Int, scoreMs: Int?, catchUp: Boolean? = null) =
        Attempt(cardID = "c", mode = GameMode.DAILY, correct = true, timeMs = timeMs, date = Instant.EPOCH, dailyKey = "2026-12-06", catchUp = catchUp, scoreMs = scoreMs)

    @Test fun numberStartsOnTheFirstMotDuJour() {
        assertEquals(1, DailySchedule.shareNumber("2026-10-14"))
        assertEquals(54, DailySchedule.shareNumber("2026-12-06"))
    }

    @Test fun hintsComeBackFromTheRankedTime() {
        assertEquals(0, DailySchedule.hintsTaken(attempt(50_000, null)))
        assertEquals(0, DailySchedule.hintsTaken(attempt(50_000, 50_000)))
        assertEquals(1, DailySchedule.hintsTaken(attempt(50_000, 80_000)))
        assertEquals(4, DailySchedule.hintsTaken(attempt(50_000, 170_000)))
        assertEquals(2, DailySchedule.hintsTaken(attempt(50_000, 410_000, catchUp = true)))
    }
}
