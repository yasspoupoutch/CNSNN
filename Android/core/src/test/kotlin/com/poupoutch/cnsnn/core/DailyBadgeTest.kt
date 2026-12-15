package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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

class CategoryCollectionTest {
    @Test fun stars() {
        assertEquals(0, CategoryCollection.stars(0, 100))
        assertEquals(1, CategoryCollection.stars(25, 100))
        assertEquals(2, CategoryCollection.stars(50, 100))
        assertEquals(3, CategoryCollection.stars(100, 100))
    }
    @Test fun everyPickerCategoryHasCards() {
        assertEquals(Category.choices.toSet(), CategoryCollection.totals.keys)
    }
    @Test fun foundCountsDistinctCards() {
        val card = (SeedCards.all + ExtraCards.all).first { it.category == Category.ANIMALS }
        val attempt = Attempt(cardID = card.id, mode = GameMode.CLASSIC, correct = true, timeMs = 1000, date = java.time.Instant.now())
        val p = Progress(attempts = listOf(attempt, attempt.copy(id = "x")))
        assertEquals(1, CategoryCollection.found(p)[Category.ANIMALS])
    }

    @Test fun welcomeGoldIsOneHardWordPerPlayer() {
        assertEquals(0xe40c292cu, WelcomeGold.fnv1a("a"))
        val card = WelcomeGold.card("uid-123")!!
        assertEquals(Difficulty.HARD, card.difficulty)
        assertEquals(card.id, WelcomeGold.card("uid-123")!!.id)
        assertTrue(WelcomeGold.isOpen(found = 3, done = false))
        assertFalse(WelcomeGold.isOpen(found = 2, done = false))
        assertFalse(WelcomeGold.isOpen(found = 9, done = true))
        // A player from before 1.7.1 never gets the welcome Mot d'or.
        assertFalse(WelcomeGold.isOpen(found = 40, done = false, veteran = true))
    }
}
