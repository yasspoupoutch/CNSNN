package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Trap day (1.7.1): same buckets as firestore.rules, Firebase/tests/daily.test.mjs and iOS DailyScheduleTests. */
class DailyVariantTest {
    @Test fun variantPerAccount() {
        assertEquals(listOf(0, 0, 1, 1, 1, 1, 2, 2), listOf("x0", "xK", "xL", "xZ", "xa", "xf", "xg", "xz").map(DailyVariant::bucket))
        assertEquals(2, DailyVariant.of("abcg", 3))
        assertEquals(0, DailyVariant.of("abcg", 2))
        assertEquals(0, DailyVariant.of("abcg", 1))
        assertEquals(2, DailyVariant.of("Lyn1", 3, mapOf("Lyn1" to 2)))
        assertEquals("b", DailyVariant.pick(listOf("a", "b"), 1, "u"))
        assertEquals("u", DailyVariant.pick(listOf("a", "b"), 0, "u"))
        assertEquals("u", DailyVariant.pick(null, 1, "u"))
    }
}
