package com.poupoutch.cnsnn.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.poupoutch.cnsnn.core.DuelBolts
import com.poupoutch.cnsnn.core.DuelEmote
import com.poupoutch.cnsnn.core.DuelEmotes
import com.poupoutch.cnsnn.core.DuelLog
import com.poupoutch.cnsnn.core.DuelRating
import com.poupoutch.cnsnn.core.DuelStanding
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.core.ServerClock
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.data.cloudCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The player's duels as this phone knows them, the Android twin of the iPhone's DuelStore: their Éclairs and
 * place, their last duels (kept on the phone, only the new ones are read), the ranking. Read when the Duel
 * screen is open, at most every 3 minutes, and brought up to date by each duel played.
 */
class DuelStore {
    /** What a duel brought: "+3 ⚡", the new total, and the emote it opened, if any. */
    data class Gain(val duel: String, val change: Int, val total: Int, val counted: Boolean, val opened: List<DuelEmote> = emptyList())

    var uid: String? = null; private set
    var rating by mutableStateOf<DuelRating?>(null); private set
    var standing by mutableStateOf<DuelStanding?>(null); private set
    /** The Éclairs have been read once (before that, no "0 ⚡" shown by mistake). */
    var ready by mutableStateOf(false); private set
    var log by mutableStateOf<List<LiveDuel>>(emptyList()); private set
    var revenged by mutableStateOf<Set<String>>(emptySet()); private set
    var top by mutableStateOf<List<DuelRating>?>(null); private set
    var friends by mutableStateOf<List<DuelRating>?>(null); private set
    var gain by mutableStateOf<Gain?>(null); private set
    /** The server's time, learnt from the last write it stamped. */
    val clock = ServerClock()
    private var readAt = 0L
    private var topReadAt = 0L
    private var friendsReadAt = 0L
    /** One duel taken into the Éclairs at a time: two at once would start from the same total. */
    private val counting = Mutex()

    val bolts: Int get() = rating?.bolts ?: 0

    private fun attach(state: AppViewModel): String? {
        val user = state.uid ?: return null
        if (user != uid) {
            uid = user; rating = null; standing = null; ready = false; top = null; friends = null; gain = null
            readAt = 0; topReadAt = 0; friendsReadAt = 0
            log = state.local.loadDuels(user)
            revenged = state.local.revenged(user)
        }
        return user
    }

    /** The Duel screen: my new duels, those not counted yet (app closed too early), then my line and place. */
    suspend fun refresh(state: AppViewModel, force: Boolean = false) {
        val user = attach(state) ?: return
        val now = System.currentTimeMillis()
        if (!force && now - readAt < FRESH_MS) return
        cloudCatching { state.cloud.duelsAfter(user, DuelLog.cursor(log, user, clock.now())) }.getOrNull()?.let { keep(it, state, user) }
        for ((duel, result) in DuelLog.toCount(log.filter { it.cardIds.isNotEmpty() }, user, clock.now())) {
            if (cloudCatching { count(duel, result, state, user) }.exceptionOrNull()?.let { CloudError.code(it) != CloudError.Code.PERMISSION_DENIED } == true) break
        }
        cloudCatching { state.cloud.duelRating(user) }.onSuccess { line ->
            if (uid != user) return
            rating = line; ready = true; readAt = now
        }
        readStanding(state)
    }
    private suspend fun readStanding(state: AppViewModel) {
        val line = rating ?: run { standing = null; return }
        cloudCatching { state.cloud.duelStanding(line.bolts) }.onSuccess { standing = it }
    }

    /** My Éclairs just now, as the server knows them: a duel carries them, and the rules compare. */
    suspend fun freshBolts(state: AppViewModel): Int {
        val user = attach(state) ?: throw CloudError(CloudError.Kind.OFFLINE)
        val line = state.cloud.duelRating(user)
        rating = line; ready = true
        return line?.bolts ?: 0
    }

    private fun keep(fresh: List<LiveDuel>, state: AppViewModel, user: String) {
        if (uid != user) return
        log = DuelLog.merge(log, fresh)
        state.local.saveDuels(user, log)
    }

    /**
     * A duel just over: into the last duels, then into the Éclairs. False when the server does not see its end
     * yet (its clock is a moment behind): asked again a little later.
     */
    suspend fun settle(duel: LiveDuel, result: LiveDuel.Result, state: AppViewModel): Boolean {
        val user = attach(state) ?: return true
        keep(listOf(duel), state, user)
        if (gain?.duel == duel.id) return true
        val done = cloudCatching { count(duel, result, state, user) }
        if (done.isSuccess) readStanding(state)
        return done.isSuccess
    }
    private suspend fun count(duel: LiveDuel, result: LiveDuel.Result, state: AppViewModel, user: String) = counting.withLock {
        if (log.firstOrNull { it.id == duel.id }?.mine(user)?.counted == true) return@withLock
        val name = state.progress.username
        val before = state.cloud.duelRating(user) ?: DuelRating(user, name)
        val day = java.time.Instant.ofEpochMilli(clock.now()).toString().take(10)
        val after = DuelBolts.after(before, duel, result, day)
        state.cloud.countDuel(duel, user, name, after)
        if (uid != user) return@withLock
        val line = after ?: before
        // The place is no longer the one read before: asked again just after.
        rating = line; standing = null; ready = true; readAt = 0; topReadAt = 0; friendsReadAt = 0
        gain = Gain(duel.id, line.bolts - before.bolts, line.bolts, after != null, DuelEmotes.opened(before.best, line.best))
        val marked = if (duel.from.uid == user) duel.copy(from = duel.from.copy(counted = true)) else duel.copy(to = duel.to.copy(counted = true))
        keep(listOf(marked), state, user)
    }

    /** The ranking of everyone, or of my friends (with me): read again after 3 minutes, or after a duel. */
    suspend fun loadTop(state: AppViewModel, onlyFriends: Boolean) {
        val user = attach(state) ?: return
        val now = System.currentTimeMillis()
        if (now - (if (onlyFriends) friendsReadAt else topReadAt) < FRESH_MS) return
        val list = if (onlyFriends) state.cloud.duelRatings(listOf(user) + state.cloud.friends(user).map { it.first }) else state.cloud.duelTop()
        if (uid != user) return
        if (onlyFriends) { friends = list; friendsReadAt = now } else { top = list; topReadAt = now }
        if (standing == null) refresh(state)
    }

    /** "Revanche" from the last duels: a 48-hour challenge to that opponent, once per duel. */
    suspend fun revenge(duel: LiveDuel, state: AppViewModel): com.poupoutch.cnsnn.core.Challenge {
        val user = attach(state) ?: throw CloudError(CloudError.Kind.OFFLINE)
        try {
            return state.sendRevenge(duel).also { remember(duel.id, state, user) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // Already sent (from another phone): said plainly, and not offered again.
            if (CloudError.code(e) != CloudError.Code.PERMISSION_DENIED) throw e
            remember(duel.id, state, user)
            throw CloudError(CloudError.Kind.REVENGE_SENT)
        }
    }
    private fun remember(id: String, state: AppViewModel, user: String) {
        revenged = (revenged + id).toList().takeLast(100).toSet()
        state.local.setRevenged(user, revenged)
    }

    /** Pictures only: an invented player, their duels and the ranking; nothing is read or sent. */
    fun showDemo(state: AppViewModel) {
        val user = state.uid ?: return
        val now = System.currentTimeMillis()
        uid = user; ready = true
        rating = DuelRating(user, state.progress.username, 42, 45, 8, 5)
        standing = DuelStanding(12, 58, DuelStanding.Next(11, 47))
        fun side(id: String, name: String, seconds: Long, start: Long) = LiveDuel.Side(id, name, 5, 0, start + seconds * 1000, bolts = 40, counted = true)
        fun words(n: Int, id: String, name: String, mine: Long, theirs: Long): LiveDuel {
            val start = now - n * 3_600_000L
            return LiveDuel("$start-demo$n", listOf("demo"), start, start, side(user, state.progress.username, mine, start), side(id, name, theirs, start))
        }
        val start = now - 5 * 3_600_000L
        log = listOf(words(1, "demo-lea", "Léa", 20, 35), words(3, "demo-n", "noritchou", 41, 29),
            LiveDuel("$start-demo5", listOf("demo"), start, start, LiveDuel.Side(user, state.progress.username, 10, 1, start + 60_000, counted = true),
                LiveDuel.Side("demo-g", "Geo", 8, 1, start + 60_000, counted = true), mode = com.poupoutch.cnsnn.core.DuelMode.CHRONO))
        val names = listOf("noritchou" to 203, "Kenza" to 171, "adam77" to 149, "Geo" to 118, "motus_max" to 104, "Sarah.b" to 97, "tomtom" to 88, "Inès" to 81, "Léa" to 76)
        top = names.mapIndexed { i, (name, bolts) -> DuelRating("demo-$i", name, bolts, bolts, 40 - 3 * i, 12 + i, avatar = i % 5) }
        friends = listOf(top!![0], top!![8], rating!!)
        readAt = now + 3_600_000; topReadAt = readAt; friendsReadAt = readAt
    }

    private companion object { const val FRESH_MS = 3 * 60_000L }
}
