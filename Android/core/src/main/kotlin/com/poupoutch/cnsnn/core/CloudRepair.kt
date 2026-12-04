package com.poupoutch.cnsnn.core

/**
 * Phones left stuck after the 1.6 crash loop (December 2026): Internet works, yet every read from the
 * server fails, the rankings stay "indisponible" and the app falls back to a guest. The local copy that
 * Firebase keeps on the phone is the likely culprit. After a few such failures in a row the app asks for
 * a repair: at its next launch, before anything talks to the server, that local copy is wiped (the
 * account, the progress saved by the app and the server's data are untouched). At most once a day.
 */
data class CloudRepairState(
    /** Failures in a row while the phone was online; a successful read starts again from 0. */
    val failures: Int = 0,
    /** A repair waits for the next launch. */
    val pending: Boolean = false,
    /** When the last repair ran (ms since 1970), 0 if never. */
    val lastRepairMs: Long = 0,
)

object CloudRepair {
    const val FAILURES = 3
    const val MIN_GAP_MS = 24 * 3_600_000L

    /** A server call failed. Only failures while online count: offline is not a stuck phone. */
    fun failed(state: CloudRepairState, online: Boolean, nowMs: Long): CloudRepairState {
        if (!online) return state
        val failures = state.failures + 1
        val due = failures >= FAILURES && (state.lastRepairMs == 0L || nowMs - state.lastRepairMs >= MIN_GAP_MS)
        return state.copy(failures = failures, pending = state.pending || due)
    }

    /** A server read worked: the phone is fine. */
    fun succeeded(state: CloudRepairState): CloudRepairState =
        if (state.failures == 0 && !state.pending) state else state.copy(failures = 0, pending = false)

    /** At launch: true when the repair must run now, and the state to keep. */
    fun launch(state: CloudRepairState, nowMs: Long): Pair<Boolean, CloudRepairState> =
        if (state.pending) true to CloudRepairState(lastRepairMs = nowMs) else false to state
}
