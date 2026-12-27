package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNoticeTest {
    private fun next(config: AppConfig?, version: String = "1.7.2", uid: String? = "u1", updateSeen: String? = null, seen: Set<String> = emptySet()) =
        AppNotice.next(config, version, "android", uid, "2026-12-25", updateSeen, seen)

    @Test fun versionsCompareByNumbers() {
        assertEquals(1, AppNotice.compare("1.7.10", "1.7.9"))
        assertEquals(-1, AppNotice.compare("1.7.2", "1.7.3"))
        assertEquals(0, AppNotice.compare("1.8", "1.8.0"))
    }

    @Test fun nothingWhenUpToDate() {
        assertNull(next(null))
        assertNull(next(AppConfig()))
        assertNull(next(AppConfig(latest = "1.7.2")))
        assertNull(next(AppConfig(latest = "1.7.1", minimum = "1.7.0")))
    }

    @Test fun softUpdateOncePerVersionAndForcedBelowMinimum() {
        assertEquals(AppNotice.Update("1.7.3"), next(AppConfig(latest = "1.7.3")))
        assertNull(next(AppConfig(latest = "1.7.3"), updateSeen = "1.7.3"))
        assertEquals(AppNotice.Forced, next(AppConfig(latest = "1.7.3", minimum = "1.7.3"), updateSeen = "1.7.3"))
        assertNull(next(AppConfig(minimum = " ")))
    }

    @Test fun messageOnceThenUpdate() {
        val m = AppMessage("noel", "Joyeux Noël", "Merci !")
        assertEquals(AppNotice.Message(m), next(AppConfig(latest = "1.7.3", message = m)))
        assertEquals(AppNotice.Update("1.7.3"), next(AppConfig(latest = "1.7.3", message = m), seen = setOf("noel")))
    }

    @Test fun messageTargets() {
        fun shows(m: AppMessage, uid: String? = "u1") = next(AppConfig(message = m), uid = uid) != null
        assertTrue(shows(AppMessage("a", "T", "x", platform = "android")))
        assertFalse(shows(AppMessage("a", "T", "x", platform = "ios")))
        assertTrue(shows(AppMessage("a", "T", "x", below = "1.7.3")))
        assertFalse(shows(AppMessage("a", "T", "x", below = "1.7.2")))
        assertFalse(shows(AppMessage("a", "T", "x", uids = listOf("u2"))))
        assertFalse(shows(AppMessage("a", "T", "x", uids = listOf("u1")), uid = null))
        assertTrue(shows(AppMessage("a", "T", "x", until = "2026-12-25")))
        assertFalse(shows(AppMessage("a", "T", "x", until = "2026-12-24")))
    }

    @Test fun whatsNewOnlyWhatIsOpenAfterMessageBeforeUpdate() {
        assertNull(AppNotice.news(duelOpen = false, gridsOpen = false))
        val news = AppNotice.news(duelOpen = true, gridsOpen = false)
        assertEquals(AppNotice.WhatsNew(duel = true, grids = false), news)
        fun call(config: AppConfig?) = AppNotice.next(config, "1.7.2", "android", "u1", "2026-12-25", null, emptySet(), news)
        assertEquals(news, call(null))
        assertEquals(news, call(AppConfig(latest = "1.7.3")))
        val message = AppMessage("noel", "T", "x")
        assertEquals(AppNotice.Message(message), call(AppConfig(message = message)))
        assertEquals(AppNotice.Forced, call(AppConfig(minimum = "1.7.3")))
    }
}
