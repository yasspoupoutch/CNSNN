package com.poupoutch.cnsnn.state

import com.poupoutch.cnsnn.data.cloudCatching

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.poupoutch.cnsnn.core.ChallengeGame
import com.poupoutch.cnsnn.core.ChallengeRules
import com.poupoutch.cnsnn.core.DuelEmote
import com.poupoutch.cnsnn.core.DuelEmotes
import com.poupoutch.cnsnn.core.DuelMode
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.core.LiveDuelRules
import com.poupoutch.cnsnn.core.ModeRandom
import com.poupoutch.cnsnn.core.ServerClock
import com.poupoutch.cnsnn.core.TypedAnswer
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.core.YoyoBot
import com.poupoutch.cnsnn.data.CloudError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A live duel on screen, the Android twin of the iPhone's LiveDuelSession: looking for a random
 * opponent, or waiting for a friend with a link, then the 3-2-1, the words (5, or those of a minute), the
 * result with its Éclairs, and the rematch. The duel's document is listened to the whole time (one read per
 * change), so each player sees the other move forward and their emotes. Times are the server's (core LiveDuel.kt).
 */
class LiveDuelViewModel : ViewModel() {
    sealed interface Phase {
        data object Connecting : Phase
        /** Looking for a random opponent; since when (this phone's clock). */
        data class Searching(val sinceMs: Long) : Phase
        /** Nobody was looking at the same time. */
        data object Nobody : Phase
        /** The link is ready: waiting for the friend. */
        data object Waiting : Phase
        /** The duel itself: its state says countdown, playing, finished or over. */
        data object Live : Phase
        data class Failed(val message: String) : Phase
    }

    /** The rematch, on the result of the last duel. */
    sealed interface Rematch {
        data object None : Rematch
        /** I asked: the other player has [LiveDuelRules.REMATCH_MS] to accept. */
        data class Asked(val duel: LiveDuel) : Rematch
        /** The other player asks. */
        data class Offered(val duel: LiveDuel) : Rematch
        /** Nobody answered (or they had left): a 48-hour challenge instead. */
        data object Missed : Rematch
    }

    /** "random", "link", "link-chrono" or "join:ID". */
    var start = ""; private set
    var phase by mutableStateOf<Phase>(Phase.Connecting); private set
    var duel by mutableStateOf<LiveDuel?>(null); private set
    var game: ChallengeGame? = null; private set
    /** Goes up when the opponent arrives (the screen plays DuelSound). */
    var foundTick by mutableIntStateOf(0)
        private set
    val clock = ServerClock()
    var answer by mutableStateOf("")
    var answerWrong by mutableStateOf(false); private set
    var cursor by mutableStateOf<Int?>(null); private set
    /** The core game is a plain object: this counter tells the screen it changed. */
    var version by mutableIntStateOf(0); private set
    var mistakeTick by mutableIntStateOf(0); private set
    var successTick by mutableIntStateOf(0); private set
    var passed by mutableStateOf<String?>(null); private set
    var passedTick by mutableIntStateOf(0); private set
    var rematch by mutableStateOf<Rematch>(Rematch.None); private set
    /** The rematch button is waiting for the server. */
    var rematchBusy by mutableStateOf(false); private set
    var notice by mutableStateOf<String?>(null)
    /** The last emote of each player, and when this phone showed it (0: never). */
    var myEmote by mutableStateOf<DuelEmote?>(null); private set
    var myEmoteAt by mutableStateOf(0L); private set
    var theirEmote by mutableStateOf<DuelEmote?>(null); private set
    var theirEmoteAt by mutableStateOf(0L); private set
    /** Goes up when the opponent finds a word; when, on this phone's clock. */
    var scoredTick by mutableIntStateOf(0); private set
    var scoredAt by mutableStateOf(0L); private set
    private var duelListener: ListenerRegistration? = null
    private var againListener: ListenerRegistration? = null
    private var settledId: String? = null
    private var queueListener: ListenerRegistration? = null
    private var searchJob: Job? = null
    private var counted = false
    private var loaded = false
    /** Against Yoyo: played on this phone alone, nothing sent, no Éclairs (YoyoBot). */
    val againstYoyo: Boolean get() = start == "yoyo"
    /** Nothing goes to the server: the test pictures, and Yoyo. */
    private val offline: Boolean get() = start.startsWith("demo") || againstYoyo
    private var yoyoJob: Job? = null
    private var yoyoLevel: YoyoBot.Level? = null
    val mode: DuelMode get() = duel?.mode ?: if (start == "link-chrono" || start == "demo-chrono") DuelMode.CHRONO else DuelMode.WORDS

    val nowMs: Long get() = clock.now()
    /** My time so far, since the start. */
    val elapsedMs: Long get() = duel?.startMs?.let { (nowMs - it).coerceAtLeast(0) } ?: 0

    fun loadOnce(start: String, state: AppViewModel) {
        if (loaded) return
        loaded = true
        begin(start, state)
    }

    fun begin(start: String, state: AppViewModel) {
        this.start = start
        viewModelScope.launch {
            val uid = state.uid ?: run { phase = Phase.Failed(CloudError.Kind.OFFLINE.message); return@launch }
            if (state.isSuspended) { phase = Phase.Failed(CloudError.Kind.SUSPENDED.message); return@launch }
            phase = Phase.Connecting
            try {
                when {
                    start.startsWith("demo") -> demo(start, state)
                    start == "yoyo" -> yoyo(state)
                    start.startsWith("link") -> {
                        val (made, learnt) = state.cloud.createLinkDuel(uid, state.progress.username, draw(state, mode), mode, state.duels.freshBolts(state))
                        learn(learnt, state)
                        watch(made, state)
                    }
                    start.startsWith("join:") -> {
                        val (joined, learnt) = state.cloud.joinDuel(start.removePrefix("join:"), uid, state.progress.username, state.duels.freshBolts(state))
                        learn(learnt, state)
                        watch(joined, state)
                    }
                    else -> search(state)
                }
            } catch (e: Exception) { phase = Phase.Failed(CloudError.message(e)) }
        }
    }
    private fun draw(state: AppViewModel, mode: DuelMode = DuelMode.WORDS) = LiveDuelRules.draw(ModeRandom.seed(), state.progress.recentCards, mode)
    private fun learn(learnt: ServerClock?, state: AppViewModel) {
        learnt?.let { clock.offsetMs = it.offsetMs; state.duels.clock.offsetMs = it.offsetMs }
    }

    // ---- Pictures (tests only: "demo", "demo-chrono", "demo-link" or "demo-nobody", never offered by the app)

    /**
     * An invented duel against Léa, played on its own: the search, the 3-2-1, both players moving
     * forward (she passes a word and finishes first, then you), and the result. Nothing is sent.
     */
    private fun demo(start: String, state: AppViewModel) {
        val uid = state.uid ?: return
        val me = LiveDuel.Side(uid, state.progress.username, bolts = 42)
        if (start == "demo-chrono") { demoChrono(me, state); return }
        if (start == "demo-nobody") { phase = Phase.Nobody; return }
        if (start == "demo-link") {
            duel = LiveDuel("demo", ChallengeRules.draw(21uL), System.currentTimeMillis(), null, me, LiveDuel.Side("", ""), "K7M2QX")
            phase = Phase.Waiting
            return
        }
        phase = Phase.Searching(System.currentTimeMillis())
        searchJob = viewModelScope.launch {
            delay(4_000)
            val startMs = System.currentTimeMillis() + LiveDuelRules.COUNTDOWN_MS
            var current = LiveDuel("demo", ChallengeRules.draw(21uL), System.currentTimeMillis(), startMs, me, LiveDuel.Side("demo-lea", "Léa", bolts = 51))
            apply(current, state)
            delay(LiveDuelRules.COUNTDOWN_MS)
            // Every 0.5 s: Léa moves every 3 s (a word passed, then the finish at 15 s), and you every
            // 4 s, the next answer half typed in between.
            var lea = 0
            var mine = 0
            for (tick in 1..40) {
                delay(500)
                val game = game ?: return@launch
                val elapsed = tick * 500L
                if (elapsed % 3_000 == 0L && lea < ChallengeRules.WORDS) {
                    lea++
                    current = current.copy(to = current.to.copy(done = lea, skips = if (lea >= 2) 1 else 0,
                        finishedMs = if (lea == ChallengeRules.WORDS) startMs + elapsed else null,
                        emote = if (lea >= 3) "mdr" else null, emoteMs = if (lea >= 3) startMs + 9_000 else null))
                }
                val card = game.card
                if (elapsed % 4_000 == 0L && mine < ChallengeRules.WORDS && card != null) {
                    mine++
                    game.answer(card.wordFull)
                    answer = ""; successTick++
                    current = current.copy(from = current.from.copy(done = mine,
                        finishedMs = if (mine == ChallengeRules.WORDS) startMs + elapsed else null))
                } else if (elapsed % 4_000 == 1_500L && card != null) {
                    answer = card.wordFull.uppercase().take(3)
                }
                version++
                apply(current, state)
                if (mine == ChallengeRules.WORDS) return@launch
            }
        }
    }
    /** The minute, on its own: Léa finds a word every 4 s, you every 3 s; started 40 s in, so the picture is quick. */
    private fun demoChrono(me: LiveDuel.Side, state: AppViewModel) {
        searchJob = viewModelScope.launch {
            val startMs = System.currentTimeMillis() - 40_000
            var current = LiveDuel("demo", LiveDuelRules.draw(21uL, mode = DuelMode.CHRONO), startMs, startMs, me.copy(done = 7),
                LiveDuel.Side("demo-lea", "Léa", 6, bolts = 51), mode = DuelMode.CHRONO)
            apply(current, state)
            repeat(7) { game?.card?.let { card -> game?.answer(card.wordFull) } }
            for (tick in 1..42) {
                delay(500)
                if (tick % 6 == 0 && nowMs < startMs + LiveDuelRules.CHRONO_MS) { game?.card?.let { game?.answer(it.wordFull) }; successTick++; version++ }
                current = current.copy(from = current.from.copy(done = game?.index ?: 0), to = current.to.copy(done = 6 + minOf(tick, 38) / 8))
                val over = nowMs >= startMs + LiveDuelRules.CHRONO_MS
                if (over) current = current.copy(from = current.from.copy(finishedMs = startMs + 60_000), to = current.to.copy(finishedMs = startMs + 60_000))
                apply(current, state)
                if (over) return@launch
            }
        }
    }

    // ---- Yoyo, when nobody else is there

    /**
     * A duel against Yoyo, on this phone alone: his moments on each word are drawn before the start from his
     * level (YoyoBot), then he moves forward on his own. Nothing is written anywhere but his level on the phone.
     */
    private fun yoyo(state: AppViewModel) {
        val uid = state.uid ?: return
        clock.offsetMs = 0
        val ids = draw(state)
        val cards = ChallengeRules.cards(ids) ?: run { phase = Phase.Failed(CloudError.Kind.DUEL_UPDATE.message); return }
        val level = state.local.yoyoLevel ?: YoyoBot.firstLevel(myScores(state, uid))
        val plan = YoyoBot.plan(cards, level, ModeRandom.seed())
        yoyoLevel = level
        val startMs = nowMs + LiveDuelRules.COUNTDOWN_MS
        val id = "yoyo-$startMs"
        apply(LiveDuel(id, ids, nowMs, startMs, LiveDuel.Side(uid, state.progress.username), LiveDuel.Side(YoyoBot.UID, YoyoBot.NAME)), state)
        yoyoJob?.cancel()
        yoyoJob = viewModelScope.launch {
            while (true) {
                delay(200)
                val d = duel?.takeIf { it.id == id } ?: return@launch
                if (d.result(uid, nowMs) != null) return@launch
                val elapsed = nowMs - startMs
                if (elapsed < 0) continue
                val side = plan.side(d.to, startMs, elapsed)
                if (side != d.to) apply(d.copy(to = side), state)
            }
        }
    }
    /** The player's 5-word times: their duels and their challenges. */
    private fun myScores(state: AppViewModel, uid: String): List<Long> =
        state.duels.log.filter { it.mode == DuelMode.WORDS && !it.mine(uid).quit }.mapNotNull { it.scoreMs(it.mine(uid)) } +
            state.challenges.mapNotNull { it.mine(uid).scoreMs }
    /** The duel against Yoyo is over: his next level, and his reaction. */
    private fun yoyoOver(d: LiveDuel, result: LiveDuel.Result, state: AppViewModel) {
        val uid = state.uid ?: return
        val level = yoyoLevel ?: return
        yoyoLevel = null
        val me = d.mine(uid)
        state.local.yoyoLevel = YoyoBot.next(level, result, d.scoreMs(me).takeIf { !me.quit })
        val emote = when (result) { LiveDuel.Result.WON -> "respect"; LiveDuel.Result.LOST -> "mdr"; LiveDuel.Result.DRAW -> null }
        if (!me.quit) DuelEmotes.of(emote)?.let { theirEmote = it; theirEmoteAt = System.currentTimeMillis() }
    }

    // ---- Random opponent

    private suspend fun search(state: AppViewModel) {
        val uid = state.uid ?: return
        val since = System.currentTimeMillis()
        phase = Phase.Searching(since)
        val username = state.progress.username
        val bolts: Int
        try {
            bolts = state.duels.freshBolts(state)
            state.cloud.takeOpponent(uid, username, draw(state), clock, bolts, 0)?.let { (taken, learnt) ->
                learn(learnt, state)
                watch(taken, state)
                return
            }
            learn(state.cloud.enterDuelQueue(uid, username, bolts), state)
        } catch (e: Exception) { phase = Phase.Failed(CloudError.message(e)); return }
        queueListener = state.cloud.listenDuelQueue(uid) { id -> taken(id, state) }
        // Someone may have come in at the same moment: a new look now and then, then give up.
        searchJob = viewModelScope.launch {
            while (System.currentTimeMillis() - since < LiveDuelRules.SEARCH_MS) {
                delay(LiveDuelRules.SEARCH_EVERY_MS)
                if (phase !is Phase.Searching) return@launch
                val found = cloudCatching { state.cloud.takeOpponent(uid, username, draw(state), clock, bolts, System.currentTimeMillis() - since) }.getOrNull()
                if (found != null) {
                    stopQueue()
                    learn(found.second, state)
                    watch(found.first, state)
                    return@launch
                }
            }
            if (phase !is Phase.Searching) return@launch
            queueListener?.remove(); queueListener = null
            val id = state.cloud.leaveDuelQueue(uid)
            if (id != null) taken(id, state) else phase = Phase.Nobody
        }
    }

    private fun taken(id: String, state: AppViewModel) {
        if (duel != null) return
        stopQueue()
        viewModelScope.launch {
            val found = cloudCatching { state.cloud.duel(id) }.getOrNull()
                ?: run { phase = Phase.Failed(CloudError.Kind.OFFLINE.message); return@launch }
            state.uid?.let { state.cloud.leaveDuelQueue(it) }
            watch(found, state)
        }
    }
    private fun stopQueue() {
        searchJob?.cancel(); searchJob = null
        queueListener?.remove(); queueListener = null
    }
    /** Looks again (after "personne pour l'instant"). */
    fun searchAgain(state: AppViewModel) {
        if (start != "random") return
        viewModelScope.launch { search(state) }
    }

    // ---- The duel

    private fun watch(found: LiveDuel, state: AppViewModel) {
        apply(found, state)
        if (duelListener != null) return
        duelListener = state.cloud.listenDuel(found.id) { fresh ->
            if (fresh != null) apply(fresh, state)
            else if (duel?.isOpen == true) phase = Phase.Failed(CloudError.Kind.DUEL_GONE.message)
        }
    }
    private fun apply(fresh: LiveDuel, state: AppViewModel) {
        val before = duel
        duel = fresh
        if (fresh.isOpen) { phase = Phase.Waiting; return }
        val cards = if (game == null) ChallengeRules.cards(fresh.cardIds, LiveDuelRules.words(fresh.mode)) else null
        if (game == null && cards == null) {
            // Words from another app version: no game to show. Leave (the other one wins) and say why.
            leave(state)
            phase = Phase.Failed(CloudError.Kind.DUEL_UPDATE.message)
            return
        }
        phase = Phase.Live
        if (cards != null) {
            // Someone was found (or the friend arrived): the screen plays a little chime before the 3-2-1.
            if (fresh.startMs?.let { nowMs < it } != false) foundTick++
            game = ChallengeGame(cards); version++
            if (!counted) { counted = true; if (!offline) state.noteLiveDuelPlayed() }
        }
        val uid = state.uid ?: return
        if (before?.id != fresh.id) return
        val was = before.theirs(uid)
        val other = fresh.theirs(uid)
        if (other.found > was.found) { scoredTick++; scoredAt = System.currentTimeMillis() }
        // The first snapshot only tells what was already there: an emote shows when it changes.
        if (other.emoteMs != null && other.emoteMs != was.emoteMs) DuelEmotes.of(other.emote)?.let { theirEmote = it; theirEmoteAt = System.currentTimeMillis() }
        fresh.again?.takeIf { it != before.again }?.let { watchRematch(it, state) }
    }

    // ---- Emotes

    /** The emotes open to this player: four from the start, the others with their best Éclairs. */
    fun emotes(state: AppViewModel): List<DuelEmote> = DuelEmotes.owned(state.duels.rating?.best ?: 0)
    /** One every 5 s. */
    fun emoteReady(nowMs: Long) = nowMs - myEmoteAt >= DuelEmotes.EVERY_MS
    /** The emote each player shows right now: as long as its animation. */
    fun myShownEmote(nowMs: Long) = myEmote?.takeIf { nowMs - myEmoteAt < it.ms }
    fun theirShownEmote(nowMs: Long) = theirEmote?.takeIf { nowMs - theirEmoteAt < it.ms }
    fun send(emote: DuelEmote, state: AppViewModel) {
        val uid = state.uid ?: return
        val d = duel ?: return
        val now = System.currentTimeMillis()
        if (!emoteReady(now) || d.startMs == null) return
        myEmote = emote; myEmoteAt = now
        if (!offline) state.cloud.sendEmote(d, uid, emote)
    }

    // ---- The end: Éclairs, then the rematch

    /** The result is known: into the Éclairs, asked again a little later if the server does not see the end yet. */
    fun settle(result: LiveDuel.Result, state: AppViewModel) {
        val d = duel ?: return
        if (settledId == d.id || start.startsWith("demo")) return
        settledId = d.id
        // Against Yoyo: no Éclairs, only his level.
        if (againstYoyo) return yoyoOver(d, result, state)
        // On the app's scope: closing the screen at once must not lose the Éclairs.
        state.viewModelScope.launch {
            for (wait in listOf(0L, 1_500L, 4_000L)) {
                delay(wait)
                if (state.duels.settle(d, result, state)) return@launch
            }
        }
    }
    /** "Revanche": the same opponent and the same kind of duel, as soon as they accept. */
    fun askRematch(state: AppViewModel) {
        val uid = state.uid ?: return
        val last = duel ?: return
        if (rematchBusy) return
        if (againstYoyo) return restart("yoyo", state)
        (rematch as? Rematch.Offered)?.let { return accept(it.duel, state) }
        rematchBusy = true; notice = null
        // On the app's scope: closed meanwhile, the rematch just asked is withdrawn, or the other one would accept it alone.
        state.viewModelScope.launch {
            try {
                val made = state.cloud.askRematch(last, uid, state.progress.username, draw(state, last.mode), state.duels.freshBolts(state))
                if (duelListener == null || duel?.id != last.id) cloudCatching { state.cloud.cancelLinkDuel(made) }
                else if (rematch !is Rematch.Offered) watchRematch(made.id, state, made)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Both asked at the same moment: the other one's came first, and shows with the next snapshot.
                if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED) cloudCatching { state.cloud.duel(last.id) }.getOrNull()?.again?.let { watchRematch(it, state) }
                else notice = CloudError.message(e)
            } finally { rematchBusy = false }
        }
    }
    private fun accept(offered: LiveDuel, state: AppViewModel) {
        rematchBusy = true; notice = null
        viewModelScope.launch {
            try {
                val (joined, learnt) = state.cloud.acceptRematch(offered.id, state.duels.freshBolts(state))
                learn(learnt, state)
                adopt(joined, state)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Too late, or withdrawn just before.
                if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED) rematch = Rematch.None else notice = CloudError.message(e)
            } finally { rematchBusy = false }
        }
    }
    /** The next duel, asked by one or the other: heard until it starts, is withdrawn or runs out of time. */
    private fun watchRematch(id: String, state: AppViewModel, made: LiveDuel? = null) {
        val uid = state.uid ?: return
        val shown = when (val r = rematch) { is Rematch.Asked -> r.duel.id; is Rematch.Offered -> r.duel.id; else -> null }
        if (shown == id) return
        againListener?.remove()
        fun show(next: LiveDuel?) {
            when {
                // Withdrawn or out of time: whoever asked can send a 48-hour challenge, the other one can ask in turn.
                next == null -> rematch = if (rematch is Rematch.Asked) Rematch.Missed else Rematch.None
                next.startMs != null -> adopt(next, state)
                next.askClosed(nowMs) -> rematch = if (next.from.uid == uid) Rematch.Missed else Rematch.None
                next.from.uid == uid -> rematch = Rematch.Asked(next)
                else -> rematch = Rematch.Offered(next)
            }
        }
        made?.let(::show)
        againListener = state.cloud.listenDuel(id) { next -> if (duel?.id != id) show(next) }
    }
    /** Called by the screen's clock: 30 s without an answer. Mine is withdrawn, so another can be asked. */
    fun checkRematch(state: AppViewModel) {
        val waiting = when (val r = rematch) { is Rematch.Asked -> r.duel; is Rematch.Offered -> r.duel; else -> return }
        if (!waiting.askClosed(nowMs) || rematchBusy) return
        val mine = rematch is Rematch.Asked
        dropRematch(state)
        rematch = if (mine) Rematch.Missed else Rematch.None
    }
    private fun dropRematch(state: AppViewModel) {
        againListener?.remove(); againListener = null
        (rematch as? Rematch.Asked)?.let { asked -> state.viewModelScope.launch { state.cloud.cancelLinkDuel(asked.duel) } }
    }
    /** The rematch starts: same screen, new duel. */
    private fun adopt(next: LiveDuel, state: AppViewModel) {
        if (duel?.id == next.id) return
        againListener?.remove(); againListener = null
        duelListener?.remove(); duelListener = null
        clearGame()
        watch(next, state)
    }
    private fun clearGame() {
        duel = null; game = null; answer = ""; answerWrong = false; cursor = null; passed = null; counted = false; version++
        rematch = Rematch.None; notice = null
        myEmote = null; myEmoteAt = 0; theirEmote = null; theirEmoteAt = 0; scoredAt = 0
        chronoSent = false
        yoyoJob?.cancel(); yoyoJob = null
    }

    // ---- Playing

    fun playing(uid: String?): Boolean {
        val d = duel ?: return false
        if (phase != Phase.Live || uid == null) return false
        return d.state(uid, nowMs) == LiveDuel.State.Playing && game?.finished == false
    }

    fun press(letter: String, uid: String?) { if (playing(uid)) edit { it.insert(letter) } }
    fun delete() = edit { it.deleteBackward() }
    fun clear() = edit { TypedAnswer("") }
    fun moveCursor(steps: Int) = edit { it.move(steps) }
    fun placeCursor(index: Int) = edit { it.place(index) }
    private fun edit(change: (TypedAnswer) -> TypedAnswer) {
        val typed = change(TypedAnswer(answer, cursor))
        answer = typed.text; cursor = typed.cursor; answerWrong = false
    }

    fun submit(state: AppViewModel) {
        val current = game
        if (!playing(state.uid) || current == null || WordEngine.normalize(answer).isEmpty()) { mistakeTick++; return }
        when (current.answer(answer)) {
            ChallengeGame.Outcome.RIGHT -> { answer = ""; answerWrong = false; successTick++ }
            // Chrono: the count travels with the next word (it only settles a tie).
            ChallengeGame.Outcome.WRONG -> { answerWrong = true; mistakeTick++; version++; return }
            ChallengeGame.Outcome.OVER -> {}
        }
        version++
        send(state)
    }

    fun skip(state: AppViewModel) {
        val current = game ?: return
        if (!playing(state.uid)) return
        answer = ""; answerWrong = false
        current.card?.let { passed = it.wordFull; passedTick++ }
        current.skip()
        version++
        send(state)
    }

    /** My total so far, after each word: the other player sees it at once. */
    private fun send(state: AppViewModel) {
        val uid = state.uid ?: return
        val d = duel ?: return
        val current = game ?: return
        if (start.startsWith("demo")) return
        if (againstYoyo) {
            val me = d.mine(uid)
            if (current.index > me.done) apply(d.copy(from = me.copy(done = current.index, skips = current.skips, finishedMs = if (current.finished) nowMs else null)), state)
            return
        }
        if (d.mode == DuelMode.CHRONO) {
            if (current.finished) finishChrono(state) else state.cloud.moveInChrono(d, uid, current.index, current.skips, current.errors, finish = false)
            return
        }
        if (current.index <= d.mine(uid).done) return
        state.cloud.moveInDuel(d, uid, current.index, current.skips)
    }
    /** A finish the server did not take (network): sent again. */
    fun resend(state: AppViewModel) { if (mode == DuelMode.WORDS) send(state) }
    private var chronoSent = false
    /** Chrono, called by the screen's clock once the minute is over: my last totals, once. */
    fun finishChrono(state: AppViewModel) {
        val uid = state.uid ?: return
        val d = duel ?: return
        val current = game ?: return
        if (chronoSent || d.mode != DuelMode.CHRONO || d.mine(uid).finished || offline) return
        chronoSent = true
        answer = ""; cursor = null
        state.cloud.moveInChrono(d, uid, current.index, current.skips, current.errors, finish = true)
    }

    /** Leaving before the end loses the duel; a link nobody joined is withdrawn. */
    fun leave(state: AppViewModel) {
        stopQueue()
        dropRematch(state)
        val uid = state.uid
        // Leaving Yoyo before the end: lost, he slows down a little.
        duel?.takeIf { againstYoyo && uid != null && settledId != it.id && it.result(uid, nowMs) == null }?.let { d ->
            settledId = d.id
            yoyoOver(d.copy(from = d.from.copy(quit = true)), LiveDuel.Result.LOST, state)
        }
        yoyoJob?.cancel(); yoyoJob = null
        if (uid != null && !offline) {
            // On the app's scope: this screen's own ends as it closes.
            if (phase is Phase.Searching) state.viewModelScope.launch { state.cloud.leaveDuelQueue(uid) }
            duel?.let { d ->
                if (d.isOpen && d.from.uid == uid) state.viewModelScope.launch { state.cloud.cancelLinkDuel(d) }
                else if (!d.isOpen && d.result(uid, nowMs) == null && !d.mine(uid).finished) state.cloud.quitDuel(d, uid)
            }
        }
        duelListener?.remove(); duelListener = null
    }

    /** "Rejouer", or a link after nobody was found: everything starts again. */
    fun restart(start: String, state: AppViewModel) {
        leave(state)
        clearGame()
        begin(start, state)
    }

    override fun onCleared() {
        yoyoJob?.cancel()
        stopQueue()
        duelListener?.remove()
        againListener?.remove()
    }
}
