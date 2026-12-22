package com.poupoutch.cnsnn.state

import com.poupoutch.cnsnn.data.cloudCatching

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.poupoutch.cnsnn.core.Attempt
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.DailyScore
import com.poupoutch.cnsnn.core.CardPicker
import com.poupoutch.cnsnn.core.Category
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.DailyStanding
import com.poupoutch.cnsnn.core.Difficulty
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.Guesses
import com.poupoutch.cnsnn.core.SecretDaily
import com.poupoutch.cnsnn.core.TypedAnswer
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.data.Diagnostics
import com.poupoutch.cnsnn.data.CloudRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * One game, the Android twin of the iPhone's GameSession. The Mot du jour is always the official,
 * server-timed game: the consonants appear once the server has recorded the start, each guess is
 * counted by the server (20 a day) then checked by the security rules, and the word is revealed
 * only once the game is over.
 */
class GameViewModel : ViewModel() {
    sealed interface Phase { data object Loading : Phase; data object Playing : Phase; data class Failed(val message: String) : Phase }

    var phase by mutableStateOf<Phase>(Phase.Playing); private set
    var card by mutableStateOf<Card?>(null); private set
    var answer by mutableStateOf("")
    /** The caret in the answer (TypedAnswer.cursor): null at the end. */
    var cursor by mutableStateOf<Int?>(null); private set
    var feedback by mutableStateOf<String?>(null); private set
    /** Second hint: the sentence. */
    var usedHint by mutableStateOf(false); private set
    /** First hint: the word's vowels light up on the keyboard. */
    var usedVowels by mutableStateOf(false); private set
    /** The vowels lit on the keyboard (WordEngine.vowels), once the first hint is taken. */
    var vowels by mutableStateOf<String?>(null); private set
    /** Mot du jour, after the sentence: the vowels placed in the word one by one (30 s each). */
    var lettersUsed by mutableStateOf(0); private set
    /** How many vowels a secret word places (the last one reveals it), null until known. */
    private var letterCount by mutableStateOf<Int?>(null)
    /** The word with its placed vowels ("OEVR"), shown on the board instead of the consonants. */
    var placed by mutableStateOf<String?>(null); private set
    /** The last hint revealed the word: the game ends, ranked after every found word. */
    var revealedWord by mutableStateOf(false); private set
    /** 0, 1, 2 hints taken, then one more for each placed vowel. */
    val hintsTaken: Int get() = if (usedHint) 2 + lettersUsed else if (usedVowels) 1 else 0
    /** The Mot du jour and Classique place vowels after the sentence (not the tutorial). */
    private val placesLetters: Boolean get() = (mode == GameMode.DAILY && dailyKey != null) || mode == GameMode.CLASSIC
    /** A secret word's count comes from the server; otherwise the word is known here. */
    private val lettersToPlace: Int? get() = if (secret) letterCount else card?.wordFull?.takeIf { it.isNotEmpty() }?.let { WordEngine.placedVowels(it).letters }
    /** The next hint shows the whole word and ends the game. */
    val nextRevealsWord: Boolean get() = usedHint && placesLetters && lettersUsed + 1 >= (lettersToPlace ?: Int.MAX_VALUE)
    /** Another hint can still be taken. */
    val hintAvailable: Boolean get() = result == null && (!usedHint || (placesLetters && lettersToPlace != null))
    var result by mutableStateOf<Attempt?>(null); private set
    var wrongAnswers by mutableStateOf(0); private set
    val wrongGuesses = mutableStateListOf<String>()
    var ranked by mutableStateOf(false); private set
    /** The finish is recorded on this phone and waits for the network to become official. */
    var pendingOfficial by mutableStateOf(false); private set
    var standing by mutableStateOf<DailyStanding?>(null); private set
    /** The word was just found in this game: the screen celebrates it once. */
    var celebrate = false
    /** The found word is being completed and burst on the board: the board's own letters hide meanwhile. */
    var bursting by mutableStateOf(false)
    /** Where the board's letters sit on screen (root coordinates): the celebration draws the word there. */
    var boardBounds: androidx.compose.ui.geometry.Rect? = null
    /** A guess or the hint is on its way to the server. */
    var checking by mutableStateOf(false); private set
    /** Why the last check could not reach the server, shown under the board. */
    var notice by mutableStateOf<String?>(null); private set
    /** Bumped on each wrong guess, so the answer line shakes. */
    var mistakeTick by mutableStateOf(0); private set
    var finishedHere by mutableStateOf(false); private set
    /** "Plus que 3 essais" under the board once few guesses remain on the Mot du jour. */
    val remainingText: String? get() = if (ranked && result == null) Guesses.remainingText(wrongAnswers) else null

    var mode = GameMode.CLASSIC; private set
    /** Rattrapage: a missed daily word of the week, played later and counted with 5 minutes more (see CatchUp). */
    var catchUpDay by mutableStateOf<String?>(null); private set
    private var category: Category? = null
    private var difficulty: Difficulty? = null
    private var dailyKey: String? = null
    private var dailyStart: Instant? = null
    private var started = SystemClock.elapsedRealtime()
    private var elapsedBeforePause = 0L
    private var paused = false
    private var loaded = false
    /** The last guess the server counted, which a win must name. */
    private var lastGuess: String? = null

    fun loadOnce(mode: GameMode, category: Category?, difficulty: Difficulty?, state: AppViewModel, catchUp: String? = null) {
        if (loaded) return
        loaded = true; this.mode = mode; this.category = category; this.difficulty = difficulty; catchUpDay = catchUp
        load(state)
    }

    /** The first-launch tutorial: the Mot du jour page with an example word, nothing recorded or sent. */
    var tutorial = false; private set
    fun loadTutorial(example: Card) {
        if (loaded) return
        tutorial = true
        loaded = true; mode = GameMode.DAILY; card = example; phase = Phase.Playing; ranked = false
        started = SystemClock.elapsedRealtime()
    }

    private fun load(state: AppViewModel) {
        answer = ""; feedback = null; result = null; usedHint = false; usedVowels = false; vowels = null; wrongAnswers = 0; wrongGuesses.clear()
        lettersUsed = 0; letterCount = null; placed = null; revealedWord = false
        started = SystemClock.elapsedRealtime(); elapsedBeforePause = 0; paused = false; dailyKey = null; dailyStart = null; lastGuess = null
        ranked = false; pendingOfficial = false; standing = null; phase = Phase.Playing; checking = false; notice = null; finishedHere = false
        val catchUp = catchUpDay
        if (mode == GameMode.DAILY) {
            val key = catchUp ?: DailySchedule.key(); dailyKey = key
            ranked = true; phase = Phase.Loading
            viewModelScope.launch {
                if (state.uid == null) state.refreshAll()
                val uid = state.uid ?: run { phase = Phase.Failed(if (state.isServerFull) CloudError.serverFull() else CloudError.Kind.OFFLINE.message); return@launch }
                if (state.isSuspended && cloudCatching { state.cloud.dailySession(uid, key) }.getOrNull() == null) {
                    phase = Phase.Failed(AppViewModel.SUSPENDED_TEXT); return@launch
                }
                loadRankedDaily(key, catchUp != null, state.cloud, uid, state)
            }
        } else {
            card = testCardId?.let { id -> state.cards.firstOrNull { it.id == id } }
                ?: CardPicker.candidates(state.cards, category, difficulty, state.progress.recentCards).randomOrNull()
        }
    }

    /**
     * One server session per day. A finished day always shows its official result. A caught-up day
     * ([catchUp]) runs the same way: its answer stays secret until the week is over.
     */
    private suspend fun loadRankedDaily(key: String, catchUp: Boolean, cloud: CloudRepository, uid: String, state: AppViewModel) {
        try {
            val session = cloud.dailySession(uid, key)
            if (session != null) {
                usedHint = session.hintUsed
                card = state.card(session.cardId)
                if (session.finished) cloud.dailySecret(key)?.let { state.storeDailyWord(it, key); card = it }
                else if (card == null) cloud.dailyPuzzle(key)?.let { state.storeDailyWord(it, key); card = it }
                val masked = card
                if (session.hintUsed && !session.finished && masked != null && masked.hint.isEmpty()) {
                    card = masked.copy(hint = cloud.dailyHint(key) ?: ""); state.storeDailyWord(card!!, key)
                }
                if (session.finished) {
                    // The hints taken come back before the result shows: its time with their penalties, its rank,
                    // and "Voici le mot du jour" for a word shown by the last hint (audit 6 Dec, same as the iPhone).
                    usedVowels = session.vowelsUsed; lettersUsed = session.lettersUsed; revealedWord = session.revealed
                    val official = cloud.publishDailyResult(uid, key)
                    if (official != null) {
                        state.recordOfficial(official); result = official; loadStanding(cloud, official)
                    } else state.progress.attempts.firstOrNull { it.dailyKey == key }?.let { result = it; pendingOfficial = true }
                    phase = Phase.Playing
                    return
                }
                usedHint = session.hintUsed; usedVowels = session.vowelsUsed
                if (session.vowelsUsed || session.hintUsed) {
                    // Taken before leaving: lit again (a secret word's vowels come back from the server).
                    vowels = if (secret) cloudCatching { cloud.dailyVowels(key) }.getOrNull() else card?.let { WordEngine.vowels(it.wordFull) }
                }
                if (session.hintUsed) {
                    // The vowels already placed come back too.
                    lettersUsed = session.lettersUsed
                    loadLetters(cloud, key)
                }
                dailyStart = session.startedAt
                // Every guess counted so far was wrong (a right one ends the game).
                wrongAnswers = session.guesses; lastGuess = session.guess
                state.progress.attempts.firstOrNull { it.dailyKey == key }?.let { local ->
                    // Finished on this phone but the finish never reached the server: send it again.
                    if (local.correct) wrongAnswers = maxOf(0, session.guesses - 1)
                    result = local; pendingOfficial = true; phase = Phase.Playing
                    makeOfficial(cloud, uid, key, local.correct, state)
                    return
                }
            } else {
                state.progress.attempts.firstOrNull { it.dailyKey == key }?.let { local ->
                    // Already played on this phone before the account existed: no second try.
                    result = local; card = state.card(local.cardID); ranked = false; phase = Phase.Playing
                    return
                }
                val puzzle = cloud.dailyPuzzle(key) ?: run { phase = Phase.Failed("Le mot du jour est indisponible."); return }
                val started = cloud.startDaily(uid, key, puzzle.id, catchUp)
                card = puzzle; dailyStart = started.startedAt
                state.storeDailyWord(puzzle, key)
            }
            card?.let { c ->
                state.update { it.copy(dailyStarted = it.dailyStarted + (key to c.id), dailyStartedAt = it.dailyStartedAt + (key to dailyStart!!)) }
            }
            phase = if (card == null) Phase.Failed("Cette carte n’existe pas dans cette version. Mettez l’application à jour.") else Phase.Playing
        } catch (e: Exception) {
            state.note(e)
            phase = Phase.Failed(CloudError.message(e))
        }
    }

    fun retry(state: AppViewModel) = load(state)
    fun next(state: AppViewModel) = load(state)

    val secret: Boolean get() = card?.id?.let { SecretDaily.day(it) } != null
    /** The Mot du jour's official time: the vowels add 30 s, the sentence a minute in all, a lost day counts ten. */
    fun officialMs(attempt: Attempt): Int = DailyScore.scoreMs(attempt.timeMs, usedHint, attempt.correct, usedVowels, lettersUsed)

    /**
     * Indice: first the vowels, then the sentence. A player of an older version who took the sentence
     * alone already paid the full minute, so the vowels come with it for free.
     */
    fun revealHint(state: AppViewModel) {
        if (!usedHint) { if (usedVowels) revealSentence(state) else revealVowels(state); return }
        if (!placesLetters) return
        if (lettersUsed + 1 < (lettersToPlace ?: 1)) placeLetter(state) else revealWord(state)
    }

    /** Reads how many vowels the word places and the word as already placed (after the sentence). */
    private suspend fun loadLetters(cloud: CloudRepository, day: String) {
        val known = card?.wordFull?.takeIf { it.isNotEmpty() && !secret }
        if (known != null) {
            val local = WordEngine.placedVowels(known)
            placed = local.steps.getOrNull(lettersUsed - 1)
            return
        }
        letterCount = cloudCatching { cloud.dailyLetterCount(day) }.getOrNull()
        if (lettersUsed > 0) placed = cloudCatching { cloud.dailyLetters(day, lettersUsed) }.getOrNull()
    }
    /** One more vowel in its place in the word (30 s). */
    private fun placeLetter(state: AppViewModel) {
        if (checking || result != null || !placesLetters) return
        val uid = state.uid; val day = dailyKey
        val k = lettersUsed + 1
        if (!secret) {
            val steps = card?.wordFull?.let { WordEngine.placedVowels(it).steps } ?: return
            placed = steps.getOrNull(k - 1) ?: return; lettersUsed = k
            if (ranked && uid != null && day != null) viewModelScope.launch { cloudCatching { state.cloud.revealSecretLetter(uid, day, k) } }
            return
        }
        if (uid == null || day == null) return
        // The server opens the word with this vowel only once it has recorded the hint.
        checking = true; notice = null
        viewModelScope.launch {
            try {
                val shown = state.cloud.revealSecretLetter(uid, day, k)
                if (shown == null) { notice = CloudError.Kind.OFFLINE.message; return@launch }
                lettersUsed = k; placed = shown
            } catch (e: Exception) { state.note(e); notice = CloudError.message(e) } finally { checking = false }
        }
    }
    /** The last hint: the word is shown and the game ends, ranked after every found word. */
    private fun revealWord(state: AppViewModel) {
        if (checking || result != null) return
        revealedWord = true; finishedHere = true
        val uid = state.uid; val day = dailyKey
        if (!secret || uid == null || day == null) { finish(false, state); return }
        checking = true; notice = null
        viewModelScope.launch {
            try {
                val ok = cloudCatching { recordLoss(state.cloud, uid, day) }.getOrDefault(false)
                if (!ok) { revealedWord = false; notice = CloudError.Kind.OFFLINE.message; return@launch }
                reveal(state, day)
                finish(false, state, alreadyFinished = true)
            } finally { checking = false }
        }
    }

    private fun localVowels(): String? = card?.wordFull?.takeIf { it.isNotEmpty() }?.let { WordEngine.vowels(it) }

    private fun revealVowels(state: AppViewModel) {
        if (usedVowels || usedHint || result != null || checking) return
        val uid = state.uid; val day = dailyKey
        if (!ranked || uid == null || day == null || !secret) {
            vowels = localVowels(); usedVowels = true
            if (ranked && uid != null && day != null) viewModelScope.launch { cloudCatching { state.cloud.revealSecretVowels(uid, day) } }
            return
        }
        // The server opens the vowels only once it has recorded their use.
        checking = true; notice = null
        viewModelScope.launch {
            try {
                val found = state.cloud.revealSecretVowels(uid, day)
                if (found == null) { notice = CloudError.Kind.OFFLINE.message; return@launch }
                usedVowels = true
                checking = false
                // A day published before the vowels existed: the sentence comes instead (one minute in all).
                if (found.isEmpty()) revealSentence(state) else vowels = found
            } catch (e: Exception) { notice = CloudError.message(e) } finally { checking = false }
        }
    }

    private fun revealSentence(state: AppViewModel) {
        if (usedHint || result != null || checking) return
        val uid = state.uid; val day = dailyKey
        if (!ranked || uid == null || day == null) { usedHint = true; vowels = vowels ?: localVowels(); return }
        // The server opens the hint only once it has recorded its use.
        checking = true; notice = null
        viewModelScope.launch {
            try {
                val hint = state.cloud.revealSecretHint(uid, day)
                val shown = card
                if (hint == null || shown == null) { notice = CloudError.Kind.OFFLINE.message; return@launch }
                card = shown.copy(hint = hint); usedHint = true
                state.storeDailyWord(card!!, day)
                if (vowels.isNullOrEmpty()) vowels = cloudCatching { state.cloud.dailyVowels(day) }.getOrNull()
                loadLetters(state.cloud, day)
            } catch (e: Exception) { notice = CloudError.message(e) } finally { checking = false }
        }
    }

    fun pause() { if (!paused && result == null) { elapsedBeforePause += SystemClock.elapsedRealtime() - started; paused = true } }
    fun resume() { if (paused) { started = SystemClock.elapsedRealtime(); paused = false } }
    val elapsedMs: Int get() {
        dailyStart?.let { return maxOf(0, Duration.between(it, Instant.now()).toMillis().toInt()) }
        return (elapsedBeforePause + if (paused) 0 else SystemClock.elapsedRealtime() - started).toInt()
    }

    fun press(letter: String) {
        if (result != null) return
        edit { it.insert(letter) }
    }
    fun delete() = edit { it.deleteBackward() }
    /** A slide on the space bar. */
    fun moveCursor(steps: Int) = edit { it.move(steps) }
    /** A touch on the answer. */
    fun placeCursor(index: Int) = edit { it.place(index) }
    private fun edit(change: (TypedAnswer) -> TypedAnswer) {
        val typed = change(TypedAnswer(answer, cursor))
        answer = typed.text; cursor = typed.cursor
    }

    fun submit(state: AppViewModel) {
        val shown = card ?: return
        if (result != null || checking) return
        if (WordEngine.normalize(answer).isEmpty()) { mistakeTick++; return }
        if (ranked && state.uid != null && dailyKey != null) { submitRanked(state); return }
        if (!WordEngine.matches(answer, shown.wordFull)) { missed(); return }
        finishedHere = true
        finish(true, state)
    }
    private fun missed(counted: Int? = null) {
        wrongAnswers = counted ?: (wrongAnswers + 1); wrongGuesses += answer; feedback = "Pas encore. Essayez une autre idée."; mistakeTick++; answer = ""
    }
    /**
     * The server counts the guess first (20 a day, one per second), then the guess goes as the finish
     * of the session: the rules accept it only if it is the word. A refused finish is a wrong guess.
     */
    private fun submitRanked(state: AppViewModel) {
        val uid = state.uid ?: return; val day = dailyKey ?: return; val shown = card ?: return
        val guess = WordEngine.normalize(answer)
        checking = true; notice = null
        viewModelScope.launch {
            try {
                val count = state.cloud.registerGuess(uid, day, guess)
                lastGuess = guess
                // A secret word is checked by the server only; a known one is checked here first.
                if (secret || WordEngine.matches(answer, shown.wordFull)) {
                    // The rules accept a win only 1.5 s after the server start: a very quick right answer waits
                    // for it, then gets one more try if the phone's clock runs behind (instead of a "Pas encore").
                    (Guesses.EARLIEST_WIN_MS - elapsedMs).let { if (it > 0) delay(it.toLong()) }
                    val confirmed = try { state.cloud.finishDaily(uid, day, true, count - 1, guess) } catch (e: Exception) {
                        if (CloudError.code(e) != CloudError.Code.PERMISSION_DENIED) { Diagnostics.report(e); throw e }
                        if (elapsedMs < Guesses.EARLY_WIN_RETRY_MS) {
                            delay(2_000)
                            try { state.cloud.finishDaily(uid, day, true, count - 1, guess) } catch (e2: Exception) {
                                if (CloudError.code(e2) != CloudError.Code.PERMISSION_DENIED) { Diagnostics.report(e2); throw e2 }
                                null
                            }
                        } else null
                    }
                    if (confirmed == false) {
                        // Not confirmed in time. If it was right, the server keeps it and the next opening shows the result.
                        wrongAnswers = count - 1
                        notice = "Connexion trop lente. Vérifiez le réseau puis réessayez."; return@launch
                    }
                    if (confirmed == true) {
                        wrongAnswers = count - 1
                        if (secret) reveal(state, day)
                        finishedHere = true
                        finish(true, state, alreadyFinished = true)
                        return@launch
                    }
                }
                missed(count)
                // The 20th wrong guess ends the game as lost.
                if (count >= Guesses.MAX) outOfGuesses(state, uid, day)
            } catch (e: Exception) { Diagnostics.report(e);
                when ((e as? CloudError)?.kind) {
                    CloudError.Kind.GUESS_LIMIT -> { wrongAnswers = Guesses.MAX; outOfGuesses(state, uid, day) }
                    // Finished on another device: show the official result.
                    CloudError.Kind.DAILY_FINISHED -> { checking = false; load(state) }
                    else -> { state.note(e); notice = CloudError.message(e) }
                }
            } finally { checking = false }
        }
    }
    private suspend fun outOfGuesses(state: AppViewModel, uid: String, day: String) {
        finishedHere = true
        if (secret) loseSecret(state, uid, day)
        else { checking = false; finish(false, state) }
    }
    /** Records the loss on the server, then reveals the word and shows the result. */
    private suspend fun loseSecret(state: AppViewModel, uid: String, day: String) {
        val ok = cloudCatching { recordLoss(state.cloud, uid, day) }.getOrDefault(false)
        if (!ok) { notice = CloudError.Kind.OFFLINE.message; return }
        reveal(state, day)
        finish(false, state, alreadyFinished = true)
    }
    /**
     * A loss carries the server's count of guesses as its wrong answers. If the server counted
     * differently (another device, a lost reply), the session is read again and the finish retried once.
     */
    private suspend fun recordLoss(cloud: CloudRepository, uid: String, day: String): Boolean = try {
        cloud.finishDaily(uid, day, false, wrongAnswers, revealed = revealedWord)
    } catch (e: Exception) { Diagnostics.report(e);
        if (CloudError.code(e) != CloudError.Code.PERMISSION_DENIED) throw e
        val session = cloud.dailySession(uid, day) ?: throw e
        if (session.finished) true
        else { wrongAnswers = session.guesses; cloud.finishDaily(uid, day, false, session.guesses, revealed = revealedWord) }
    }
    private suspend fun reveal(state: AppViewModel, day: String) {
        cloudCatching { state.cloud.dailySecret(day) }.getOrNull()?.let { card = it; state.storeDailyWord(it, day) }
    }

    /** Ends the card. Giving up on a secret word records the loss on the server first, then reveals the word. */
    fun giveUp(state: AppViewModel) { finishedHere = true; finish(false, state) }

    private fun finish(correct: Boolean, state: AppViewModel, alreadyFinished: Boolean = false) {
        if (result != null || (checking && !alreadyFinished)) return
        val uid = state.uid; val day = dailyKey
        if (secret && !correct && !alreadyFinished && uid != null && day != null) {
            checking = true; notice = null
            viewModelScope.launch {
                try { loseSecret(state, uid, day) } finally { checking = false }
            }
            return
        }
        val shown = card ?: return
        val ms = elapsedMs
        val score = if (day == null) null else if (catchUpDay != null) DailyScore.catchUpScoreMs(ms, usedHint, correct, usedVowels, lettersUsed)
            else DailyScore.scoreMs(ms, usedHint, correct, usedVowels, lettersUsed)
        val attempt = Attempt(cardID = shown.id, mode = mode, correct = correct, timeMs = ms, date = Instant.now(), dailyKey = day,
            catchUp = if (catchUpDay != null) true else null, scoreMs = score)
        celebrate = correct && !revealedWord
        result = attempt
        state.record(attempt)
        if (ranked && uid != null && day != null) {
            pendingOfficial = true
            viewModelScope.launch { makeOfficial(state.cloud, uid, day, correct, state, finished = alreadyFinished) }
        }
    }
    /** Stamps the finish on the server, then shows the server's time instead of the local one. */
    private suspend fun makeOfficial(cloud: CloudRepository, uid: String, day: String, correct: Boolean, state: AppViewModel, finished: Boolean = false) {
        try {
            if (!finished) {
                val ok = if (correct) cloud.finishDaily(uid, day, true, wrongAnswers, lastGuess ?: return) else recordLoss(cloud, uid, day)
                if (!ok) return
            }
            val official = cloud.publishDailyResult(uid, day) ?: return
            state.recordOfficial(official)
            result = official.copy(id = result?.id ?: official.id)
            pendingOfficial = false
            state.refreshOfficial()
            loadStanding(cloud, official)
        } catch (_: Exception) {
            // Stays pending: the next launch publishes it.
        }
    }
    private suspend fun loadStanding(cloud: CloudRepository, attempt: Attempt) {
        // A caught-up day is out of the day's ranking.
        if (catchUpDay != null) return
        val day = attempt.dailyKey ?: return
        val rank = DailyScore.rank(day, officialMs(attempt), attempt.correct) ?: return
        standing = cloudCatching { cloud.standing(day, rank, attempt.correct) }.getOrNull()
    }

    companion object {
        /** Tests only: the Classique card to deal (LongWordsTest). */
        var testCardId: String? = null
    }
}
