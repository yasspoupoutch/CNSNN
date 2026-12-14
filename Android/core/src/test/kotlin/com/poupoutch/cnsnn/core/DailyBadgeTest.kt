package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyBadgeTest {
    @Test fun firstBadgeOnDayOne() {
        assertEquals(0, DailyBadge.level(0))
        assertEquals(1, DailyBadge.level(1))
        assertEquals("Bronze I", DailyBadge.name(1))
        assertEquals(Triple(2, 3, 1), DailyBadge.next(1))
        assertEquals(Triple(1, 1, 0), DailyBadge.next(0))
    }
    @Test fun ladderTop() {
        assertEquals("Légende III", DailyBadge.name(18))
        assertEquals(6, DailyBadge.metal(16))
        assertEquals(18, DailyBadge.level(5000))
        assertNull(DailyBadge.next(1000))
    }
    @Test fun reminderTime() {
        assertEquals(8 * 60, ReminderTime.minutes(6, 10))
        assertEquals(12 * 60 + 30, ReminderTime.minutes(12, 44))
        assertEquals(19 * 60 + 45, ReminderTime.minutes(23, 5))
        assertEquals("18 h 30", ReminderTime.label(18 * 60 + 30))
        assertEquals("9 h", ReminderTime.label(9 * 60))
    }
}
