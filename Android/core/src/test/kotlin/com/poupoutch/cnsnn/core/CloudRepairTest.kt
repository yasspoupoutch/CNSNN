package com.poupoutch.cnsnn.core

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class CloudRepairTest {
    private val day = CloudRepair.MIN_GAP_MS

    private fun fail(times: Int, from: CloudRepairState = CloudRepairState(), online: Boolean = true, now: Long = 10 * day): CloudRepairState {
        var s = from
        repeat(times) { s = CloudRepair.failed(s, online, now) }
        return s
    }

    @Test fun threeFailuresOnlineAskForARepair() {
        assertFalse(fail(2).pending)
        assertTrue(fail(3).pending)
    }

    @Test fun offlineFailuresNeverCount() {
        assertEquals(CloudRepairState(), fail(10, online = false))
    }

    @Test fun aSuccessStartsAgain() {
        val s = CloudRepair.succeeded(fail(2))
        assertEquals(0, s.failures)
        assertFalse(fail(2, s).pending)
        // A pending repair is dropped too once the server answers again.
        assertFalse(CloudRepair.succeeded(fail(3)).pending)
    }

    @Test fun theRepairRunsOnceAtLaunch() {
        val (run, after) = CloudRepair.launch(fail(3), 10 * day)
        assertTrue(run)
        assertEquals(CloudRepairState(lastRepairMs = 10 * day), after)
        assertFalse(CloudRepair.launch(after, 10 * day + 1).first)
    }

    @Test fun atMostOnceADay() {
        val repaired = CloudRepairState(lastRepairMs = 10 * day)
        assertFalse(fail(5, repaired, now = 10 * day + day - 1).pending)
        assertTrue(fail(3, repaired, now = 11 * day).pending)
    }
}
