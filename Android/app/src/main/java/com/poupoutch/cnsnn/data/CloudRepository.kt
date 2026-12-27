package com.poupoutch.cnsnn.data

import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.poupoutch.cnsnn.core.Attempt
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.Category
import com.poupoutch.cnsnn.core.Challenge
import com.poupoutch.cnsnn.core.DailyScore
import com.poupoutch.cnsnn.core.ChallengeInvite
import com.poupoutch.cnsnn.core.ChallengeRules
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.DailyVariant
import com.poupoutch.cnsnn.core.DailyStanding
import com.poupoutch.cnsnn.core.DefiKind
import com.poupoutch.cnsnn.core.DefiSchedule
import com.poupoutch.cnsnn.core.Difficulty
import com.poupoutch.cnsnn.core.NameFilter
import com.poupoutch.cnsnn.core.FriendCode
import com.poupoutch.cnsnn.core.FriendStanding
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.Guesses
import com.poupoutch.cnsnn.core.LeaderboardEntry
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.core.LiveDuelRules
import com.poupoutch.cnsnn.core.DuelBolts
import com.poupoutch.cnsnn.core.DuelEmote
import com.poupoutch.cnsnn.core.DuelMatch
import com.poupoutch.cnsnn.core.DuelMode
import com.poupoutch.cnsnn.core.DuelRating
import com.poupoutch.cnsnn.core.DuelStanding
import com.poupoutch.cnsnn.core.ServerClock
import com.poupoutch.cnsnn.core.Progress
import com.poupoutch.cnsnn.core.ReviewStatus
import com.poupoutch.cnsnn.core.SecretDaily
import com.poupoutch.cnsnn.core.SprintRecords
import com.poupoutch.cnsnn.core.TournamentPlayer
import com.poupoutch.cnsnn.core.TournamentRules
import com.poupoutch.cnsnn.core.TournamentRun
import com.poupoutch.cnsnn.core.Submission
import com.poupoutch.cnsnn.core.WordEngine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

data class CloudProfile(val uid: String, val anonymous: Boolean, val username: String, val email: String? = null,
                        /** Community rules version recorded on the profile, null when never accepted there. */
                        val rulesVersion: Int? = null)
data class CardReport(val id: String, val cardId: String, val reason: String, val word: String? = null)
/** A pseudo reported from the leaderboard. */
data class PlayerReport(val id: String, val playerId: String, val username: String, val reason: String)
/** A player a moderator suspended. */
data class SuspendedPlayer(val id: String, val username: String, val reason: String)
/** A player's best Sprint (`sprintRecords/{uid}`): words found in 90 s, checked by the server since 1.3.1. */
/** A friend request waiting (1.7.3): id "from_to". */
data class FriendRequest(val id: String, val from: String, val fromName: String, val to: String, val toName: String)

data class SprintRecord(val uid: String, val username: String, val best: Int, val avatar: Int? = null, val sign: String? = null)
/** One line of a Défi ranking (Grille or Phrase du jour): the time with the hints' penalty. */
data class DefiRank(val uid: String, val username: String, val timeMs: Int, val hints: Int, val avatar: Int? = null, val sign: String? = null)
/** One day of anonymous attendance (`stats/{day}`): counter name to value. */
data class DayUsage(val day: String, val counts: Map<String, Int>)
/** One line of the day's ranking. `scoreMs` is the official time: the hint minute included, 10 min for a lost day. */
data class DailyRank(val uid: String, val username: String, val timeMs: Int, val scoreMs: Int, val usedHint: Boolean, val wrongAnswers: Int, val correct: Boolean = true,
                     val usedVowels: Boolean = false,
                     /** Vowels placed in the word after the sentence (30 s each). */
                     val usedLetters: Int = 0,
                     /** The last hint revealed the word: ranked after every found word, on its time. */
                     val revealed: Boolean = false,
                     /** The colour chosen in Profil, null when unknown (older app). */
                     val avatar: Int? = null,
                     val sign: String? = null)
/** Server state of today's Mot du jour for the signed-in player. */
data class DailySession(val day: String, val cardId: String, val startedAt: Instant, val hintUsed: Boolean, val finished: Boolean,
                        /** Guesses the server has counted, and the last one (normalized). */
                        val guesses: Int = 0, val guess: String? = null,
                        /** First hint: the word's vowels lit on the keyboard. */
                        val vowelsUsed: Boolean = false,
                        /** Vowels placed in the word (hints after the sentence). */
                        val lettersUsed: Int = 0,
                        /** The last hint showed the word. */
                        val revealed: Boolean = false)

/**
 * Everything the app reads and writes on Firebase. The documents and fields are exactly those of
 * the iPhone app (App/Firebase/FirebaseRepository.swift): Firebase/firestore.rules checks both.
 */
/** Pseudos are unique whatever the case: the same key as the iPhone app and the server rules (`lower()`). */
fun nameKey(name: String): String = name.lowercase()
/** A pseudo that cannot name a Firestore document (a slash, ".." or __x__) cannot be reserved. */
fun reservable(name: String): Boolean {
    val key = nameKey(name)
    return '/' !in key && key != "." && key != ".." && !(key.startsWith("__") && key.endsWith("__"))
}
/** The pseudo given to an account that signs in without a profile yet (made on the web, say). */
fun fallbackName(): String = NameFilter.automatic()

class CloudRepository(
    private val auth: FirebaseAuth = com.poupoutch.cnsnn.Cloud.auth,
    private val db: FirebaseFirestore = com.poupoutch.cnsnn.Cloud.db,
) {
    val hasCurrentUser: Boolean get() = auth.currentUser != null
    val currentUid: String? get() = auth.currentUser?.uid
    val currentEmail: String? get() = auth.currentUser?.email
    /** The colour chosen in Profil, published with the player's lines so the rankings show it (kept by AppViewModel). */
    var avatar: Int = 0
    /** The sign chosen in Profil, null for the initial (kept by AppViewModel). */
    var sign: String? = null

    // ---- Profile

    /** Signs in (as a guest if needed) and creates the profile once. `rulesVersion`: community rules accepted at creation. */
    suspend fun bootstrap(username: String, rulesVersion: Int? = null): CloudProfile {
        val user = auth.currentUser ?: auth.signInAnonymously().await().user ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        val ref = db.collection("users").document(user.uid)
        // Falls back to the cached profile offline, so a returning player keeps their identity.
        val doc = ref.get().await()
        var username = username
        if (!doc.exists()) {
            if (doc.metadata.isFromCache) throw CloudError(CloudError.Kind.OFFLINE)
            // A deletion cut off halfway (network, app closed) must finish, never bring the profile back.
            if (db.collection("deletedUsers").document(user.uid).get(Source.SERVER).await().exists()) throw CloudError(CloudError.Kind.DELETION_PENDING)
            // The pseudo is reserved in the same batch: the server refuses a profile whose pseudo is taken.
            // An automatic pseudo already taken is simply drawn again.
            val batch = db.batch()
            for (attempt in 1..5) {
                try { reserve(username, user.uid, batch); break }
                catch (e: CloudError) {
                    if (e.kind != CloudError.Kind.USERNAME_TAKEN || attempt == 5 || !NameFilter.isAutomatic(username)) throw e
                    username = NameFilter.automatic()
                }
            }
            val data = mutableMapOf<String, Any?>("uid" to user.uid, "username" to username, "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
                "score" to 0, "gamesPlayed" to 0, "correctAnswers" to 0, "bestTimeMs" to null, "currentStreak" to 0)
            if (rulesVersion != null) { data["rulesVersion"] = rulesVersion; data["rulesAcceptedAt"] = FieldValue.serverTimestamp() }
            batch.set(ref, data)
            batch.commit().await()
            return CloudProfile(user.uid, user.isAnonymous, username, user.email, rulesVersion)
        }
        return CloudProfile(user.uid, user.isAnonymous, doc.getString("username") ?: username, user.email, doc.getLong("rulesVersion")?.toInt())
    }

    /** Records on the profile that the player accepted the community rules (allowed even while suspended). */
    suspend fun acceptRules(uid: String, version: Int) {
        db.collection("users").document(uid).update(mapOf("rulesVersion" to version, "rulesAcceptedAt" to FieldValue.serverTimestamp())).await()
    }

    /** Renames the profile and, in the same batch, the public leaderboard line. The new pseudo is reserved and the player's other reservations freed. */
    suspend fun rename(uid: String, username: String) {
        val batch = db.batch()
        reserve(username, uid, batch)
        db.collection("usernames").whereEqualTo("uid", uid).get(Source.SERVER).await().documents
            .filter { it.id != nameKey(username) }.forEach { batch.delete(it.reference) }
        batch.update(db.collection("users").document(uid), mapOf("username" to username, "updatedAt" to FieldValue.serverTimestamp()))
        if (leaderboardEntry(uid) != null) {
            batch.update(db.collection("leaderboard").document(uid), mapOf("username" to username, "updatedAt" to FieldValue.serverTimestamp()))
        }
        batch.commit().await()
        // Today's result too, if played (the ranking of the day shows it). Best effort, no read:
        // without a result today the write is simply refused.
        resultRef(uid, DailySchedule.key()).update("username", username)
        // The Sprint ranking too, if the player has a line there (refused otherwise).
        db.collection("sprintRecords").document(uid).update("username", username)
        // And the duel ranking, the same way.
        db.collection("duelRanking").document(uid).update("username", username)
        // Today's Grille and Phrase too, so every player sees the new pseudo there (refused if not played).
        for (kind in listOf(DefiKind.GRID, DefiKind.PHRASE)) defiCollection(kind).document(uid + "_" + DailySchedule.key()).update("username", username)
    }
    /**
     * The colour chosen in Profil, onto the player's public lines (totals, today's result, Sprint record), so
     * every ranking shows it. Best effort and no read: a line that does not exist simply refuses the write.
     */
    fun setAvatar(uid: String, index: Int, sign: String?) {
        val look = mapOf<String, Any>("avatar" to index, "sign" to (sign ?: FieldValue.delete()))
        db.collection("leaderboard").document(uid).update(look)
        resultRef(uid, DailySchedule.key()).update(look)
        db.collection("sprintRecords").document(uid).update(look)
        db.collection("duelRanking").document(uid).update(look)
    }

    // ---- Unique pseudos: usernames/{pseudo in lower case} names the player holding it, whatever the case.

    /** Adds the reservation of `name` to the batch, unless the player already holds it. */
    private suspend fun reserve(name: String, uid: String, batch: WriteBatch) {
        if (!reservable(name)) throw CloudError(CloudError.Kind.USERNAME_INVALID)
        val ref = db.collection("usernames").document(nameKey(name))
        val held = ref.get(Source.SERVER).await()
        if (held.exists()) {
            if (held.getString("uid") != uid) throw CloudError(CloudError.Kind.USERNAME_TAKEN)
        } else {
            batch.set(ref, mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
        }
    }

    // ---- Accounts

    /** Turns the guest into a permanent account. Linking keeps the UID, so nothing is lost. */
    suspend fun createPermanentAccount(email: String, password: String): CloudProfile {
        val address = email.trim()
        val current = auth.currentUser
        if (current != null) {
            if (!current.isAnonymous) throw CloudError(CloudError.Kind.PERMANENT_ACCOUNT_CONNECTED)
            current.linkWithCredential(EmailAuthProvider.getCredential(address, password)).await()
        } else {
            auth.createUserWithEmailAndPassword(address, password).await()
        }
        return bootstrap(fallbackName())
    }
    suspend fun signIn(email: String, password: String): CloudProfile {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        return bootstrap(fallbackName())
    }
    suspend fun resetPassword(email: String) { auth.sendPasswordResetEmail(email.trim()).await() }
    fun signOut() = auth.signOut()

    /** Deletes every document of the player, then the Firebase account itself. */
    suspend fun deleteAccount(uid: String, password: String?) {
        val user = auth.currentUser?.takeIf { it.uid == uid } ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        val email = user.email
        if (password != null && email != null) user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        val users = db.collection("users").document(uid)
        val refs = mutableListOf<DocumentReference>(users.collection("private").document("progress"), db.collection("leaderboard").document(uid),
            db.collection("sprintRecords").document(uid), db.collection("sprintRuns").document(uid), db.collection("duelRanking").document(uid))
        refs += users.collection("friends").get(Source.SERVER).await().documents.map { it.reference }
        refs += db.collection("friendCodes").whereEqualTo("uid", uid).get(Source.SERVER).await().documents.map { it.reference }
        refs += db.collection("usernames").whereEqualTo("uid", uid).get(Source.SERVER).await().documents.map { it.reference }
        refs += db.collection("challengeInvites").whereEqualTo("from", uid).get(Source.SERVER).await().documents.map { it.reference }
        // Live duels, and the place in the waiting line for a random opponent.
        for (field in listOf("from", "to")) refs += db.collection("duels").whereEqualTo(field, uid).get(Source.SERVER).await().documents.map { it.reference }
        refs += db.collection("duelQueue").document(uid)
        // Weekly tournaments since they began: the sign-up and each round's run, deleted without reading.
        for (week in TournamentRules.weeks(System.currentTimeMillis())) {
            refs += db.collection("tournaments").document(week).collection("players").document(uid)
            refs += (1..6).map { db.collection("tournaments").document(week).collection("runs").document("${it}_$uid") }
        }
        for (collection in listOf("dailyResults", "dailySessions", "reports", "playerReports")) {
            refs += db.collection(collection).whereEqualTo("userId", uid).get(Source.SERVER).await().documents.map { it.reference }
        }
        // Défi du jour (1.7): the Grille and Phrase results.
        for (collection in listOf("gridResults", "phraseResults")) {
            refs += db.collection(collection).whereEqualTo("uid", uid).get(Source.SERVER).await().documents.map { it.reference }
        }
        // Friend challenges, sent or received: they carry the player's name.
        for (field in listOf("from", "to")) {
            refs += db.collection("challenges").whereEqualTo(field, uid).get(Source.SERVER).await().documents.map { it.reference }
            // 1.7.3 friend requests, sent or received.
            refs += db.collection("friendRequests").whereEqualTo(field, uid).get(Source.SERVER).await().documents.map { it.reference }
        }
        // Approved cards stay in the game without the author's name or id; the other proposals go.
        val authored = db.collection("cards").whereEqualTo("createdBy", uid).get(Source.SERVER).await().documents
        refs += authored.filter { it.getString("status") != "approved" }.map { it.reference }
        val writes = refs.map { deleting(it) }.toMutableList()
        authored.filter { it.getString("status") == "approved" }.forEach { card ->
            writes.add { it.update(card.reference, mapOf("createdBy" to "deleted", "authorName" to FieldValue.delete())) }
        }
        // The profile goes first, with the tombstone that lets friends drop this account and any
        // suspension: the rules only let the daily history and the reports go once the profile is gone.
        // The tombstone can only be created once, so a deletion cut off halfway resumes without it.
        val tombstoneRef = db.collection("deletedUsers").document(uid)
        val tombstone: (WriteBatch) -> Unit = { it.set(tombstoneRef, mapOf("deletedAt" to FieldValue.serverTimestamp())) }
        val first = listOfNotNull(deleting(users), tombstone.takeUnless { tombstoneRef.get(Source.SERVER).await().exists() },
            deleting(db.collection("banned").document(uid)))
        commitInBatches(first + writes)
        // Reports naming this player can only be read once the profile is gone.
        val aboutMe = db.collection("playerReports").whereEqualTo("playerId", uid).get(Source.SERVER).await().documents
        commitInBatches(aboutMe.map { deleting(it.reference) })
        // Mot d'or results, one per Sunday since the first one (6 Dec 2026), deleted without reading. Apart and
        // best effort: rules older than 1.7 refuse it, and that must not stop the rest of the deletion.
        val gold = mutableListOf<DocumentReference>()
        var sunday = "2026-12-06"
        while (sunday <= DailySchedule.key()) { gold += db.collection("goldResults").document(uid + "_" + sunday); sunday = DailySchedule.shift(sunday, 7) }
        runCatching { commitInBatches(gold.map { deleting(it) }) }
        try {
            user.delete().await()
        } catch (error: Exception) {
            // A guest cannot sign in again: its data is already gone, so simply leave the account.
            if (CloudError.code(error) == CloudError.Code.RECENT_LOGIN && user.isAnonymous) auth.signOut() else throw error
        }
    }

    // ---- Synced progress (practice, not official), shared with the iPhone app

    private fun progressRef(uid: String) = db.collection("users").document(uid).collection("private").document("progress")
    suspend fun cloudProgress(uid: String): Progress? =
        progressRef(uid).get().await().getString("json")?.let { Progress.fromJson(it) }
    /**
     * Merges this copy into the online one in a transaction, so two devices saving at once never lose
     * a game. Returns what was saved. Needs the network: offline it fails and overwrites nothing.
     */
    suspend fun saveCloudProgress(progress: Progress, uid: String): Progress {
        val ref = progressRef(uid)
        return db.runTransaction { transaction ->
            val json = transaction.get(ref).getString("json")
            // An online copy this version cannot read is never overwritten.
            val merged = if (json == null) progress else progress.merged(Progress.fromJson(json))
            val encoded = merged.toJson()
            if (encoded.length > 900_000) throw CloudError(CloudError.Kind.PROGRESS_TOO_LARGE)
            transaction.set(ref, mapOf("json" to encoded, "schema" to 1, "updatedAt" to FieldValue.serverTimestamp()))
            merged
        }.await()
    }

    // ---- Mot du jour (secret word: consonants first, hint once used, word once finished)

    private fun sessionRef(uid: String, day: String) = db.collection("dailySessions").document("${uid}_$day")
    private fun resultRef(uid: String, day: String) = db.collection("dailyResults").document("${uid}_$day")

    // Trap day (1.7.1): the variant this account starts with (from the puzzle), then the one its session
    // records (authoritative: a session started without one, by an older app, plays the usual word).
    private val puzzleVariants = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val sessionVariants = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private suspend fun variant(day: String): Int {
        sessionVariants[day]?.let { return it }
        currentUid?.let { uid -> runCatching { dailySession(uid, day) } }
        return sessionVariants[day] ?: 0
    }
    /** Only a trap day's documents carry the lists: any other day needs no variant (and no extra read). */
    private suspend fun variant(day: String, list: Any?): Int = if (list == null) 0 else variant(day)
    @Suppress("UNCHECKED_CAST")
    private fun <T> listField(d: DocumentSnapshot, field: String): List<T>? = d.get(field) as? List<T>

    suspend fun dailyPuzzle(day: String): Card? {
        val d = db.collection("dailyPuzzles").document(day).get().await()
        val consonants = d.getString("consonants")?.takeIf { it.isNotEmpty() } ?: return null
        val category = Category.of(d.getString("category")) ?: return null
        val difficulty = Difficulty.of(d.getString("difficulty")) ?: return null
        currentUid?.let { uid ->
            val assign = (d.get("assign") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.let { key to it.toInt() } } }.toMap()
            puzzleVariants[day] = DailyVariant.of(uid, d.getLong("variants")?.toInt() ?: 1, assign)
        }
        return Card(SecretDaily.cardId(day), "", "", category, difficulty, masked = consonants)
    }
    suspend fun dailyHint(day: String): String? {
        val d = db.collection("dailyHints").document(day).get().await()
        return DailyVariant.pick(listField<String>(d, "hints"), variant(day, d.get("hints")), d.getString("hint"))
    }
    /** The day's vowels (WordEngine.vowels), open once the player took the first hint. Null for a day published before they existed. */
    suspend fun dailyVowels(day: String): String? {
        val d = db.collection("dailyVowels").document(day).get().await()
        val v = variant(day, d.get("variants"))
        return if (v > 0) listField<Map<String, Any?>>(d, "variants")?.getOrNull(v)?.get("vowels") as? String else d.getString("vowels")
    }
    suspend fun dailySecret(day: String): Card? {
        val d = db.collection("dailySecrets").document(day).get().await()
        val v = variant(day, d.get("words"))
        val word = DailyVariant.pick(listField<String>(d, "words"), v, d.getString("word")) ?: return null
        val hint = DailyVariant.pick(listField<String>(d, "hints"), v, d.getString("hint")) ?: return null
        val category = Category.of(d.getString("category")) ?: return null
        val difficulty = Difficulty.of(d.getString("difficulty")) ?: return null
        return Card(SecretDaily.cardId(day), word, hint, category, difficulty)
    }
    suspend fun dailySession(uid: String, day: String): DailySession? {
        // A query, not a direct read: the rules refuse to read a session that does not exist yet
        // (they check its owner), so the first game of the day would be refused.
        val d = db.collection("dailySessions").whereEqualTo("userId", uid).whereEqualTo("day", day).limit(1)
            .get(Source.SERVER).await().documents.firstOrNull() ?: return null
        val cardId = d.getString("cardId") ?: return null
        val started = d.getTimestamp("startedAt") ?: return null
        sessionVariants[day] = d.getLong("variant")?.toInt() ?: 0
        return DailySession(day, cardId, started.toInstant(), d.getBoolean("hintUsed") ?: false, d.contains("finishedAt"),
            (d.getLong("guesses") ?: 0).toInt(), d.getString("guess"), d.getBoolean("vowelsUsed") ?: false, (d.getLong("lettersUsed") ?: 0).toInt(),
            d.getBoolean("revealed") == true)
    }
    /**
     * Starts today's clock on the server. Returns only once the server has recorded the start.
     * [catchUp]: a missed day of the week, played later (see CatchUp).
     */
    suspend fun startDaily(uid: String, day: String, cardId: String, catchUp: Boolean = false): DailySession {
        val data = mutableMapOf<String, Any>("userId" to uid, "day" to day, "cardId" to cardId, "startedAt" to FieldValue.serverTimestamp(), "hintUsed" to false)
        if (catchUp) data["catchUp"] = true
        puzzleVariants[day]?.takeIf { it > 0 }?.let { data["variant"] = it }
        val ok = awaitWrite(sessionRef(uid, day).set(data))
        if (!ok) throw CloudError(CloudError.Kind.OFFLINE)
        return dailySession(uid, day) ?: throw CloudError(CloudError.Kind.OFFLINE)
    }
    /**
     * Records the first hint on the server, then reads the day's vowels (the rules open them only after).
     * Null when the network did not confirm; empty for a day published before the vowels existed.
     */
    suspend fun revealSecretVowels(uid: String, day: String): String? {
        if (!awaitWrite(sessionRef(uid, day).update("vowelsUsed", true))) return null
        return dailyVowels(day) ?: ""
    }
    /** How many vowels the hints after the sentence place (the last one reveals the word): 1 for a day published before them. */
    suspend fun dailyLetterCount(day: String): Int {
        val d = db.collection("dailyVowels").document(day).get().await()
        val v = variant(day, d.get("variants"))
        val letters = if (v > 0) listField<Map<String, Any?>>(d, "variants")?.getOrNull(v)?.get("letters") as? Number else d.getLong("letters")
        return letters?.toInt() ?: 1
    }
    /** The word with its first [k] vowels placed (the rules open it once the session counts k). */
    suspend fun dailyLetters(day: String, k: Int): String? {
        val d = db.collection("dailyLetters").document("${day}_$k").get().await()
        return DailyVariant.pick(listField<String>(d, "variants"), variant(day, d.get("variants")), d.getString("shown"))
    }
    /** Records the k-th placed vowel on the server first, then reads the word with it. */
    suspend fun revealSecretLetter(uid: String, day: String, k: Int): String? {
        if (!awaitWrite(sessionRef(uid, day).update("lettersUsed", k))) return null
        return dailyLetters(day, k)
    }
    /** Records the hint on the server first, since the rules open the hint only after that. */
    suspend fun revealSecretHint(uid: String, day: String): String? {
        if (!awaitWrite(sessionRef(uid, day).update("hintUsed", true))) return null
        return dailyHint(day)
    }
    /**
     * Counts one more guess on the server before it can be checked (at most 20 a day, one per second),
     * in a transaction. Returns the number of guesses so far, this one included.
     */
    suspend fun registerGuess(uid: String, day: String, guess: String): Int {
        val ref = sessionRef(uid, day)
        val count = try {
            withTimeoutOrNull(15_000) {
                db.runTransaction { transaction ->
                    val session = transaction.get(ref)
                    if (!session.exists() || session.contains("finishedAt")) -1L
                    else {
                        val next = (session.getLong("guesses") ?: 0L) + 1
                        if (next > Guesses.MAX) 0L
                        else {
                            // Every guess in order (1.7.1): a wrong word stays visible after the right one (trap day).
                            @Suppress("UNCHECKED_CAST")
                            val tried = (session.get("tried") as? List<String>).orEmpty() + guess
                            transaction.update(ref, mapOf("guesses" to next, "guess" to guess, "guessAt" to FieldValue.serverTimestamp(), "tried" to tried))
                            next
                        }
                    }
                }.await()
            } ?: throw CloudError(CloudError.Kind.OFFLINE)
        } catch (error: FirebaseFirestoreException) {
            // The rules refuse a guess less than a second after the previous one.
            throw CloudError(if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) CloudError.Kind.GUESS_TOO_SOON else CloudError.Kind.OFFLINE)
        }
        return when (count) {
            -1L -> throw CloudError(CloudError.Kind.DAILY_FINISHED)
            0L -> throw CloudError(CloudError.Kind.GUESS_LIMIT)
            else -> count.toInt()
        }
    }
    /**
     * Stamps the finish with the server time. False if the network did not confirm in time: the write
     * stays queued. A win names the last registered guess (`answer`, normalized) with
     * `wrongAnswers` = guesses - 1; a loss has no answer and `wrongAnswers` = guesses. Anything else is refused.
     */
    suspend fun finishDaily(uid: String, day: String, correct: Boolean, wrongAnswers: Int, answer: String? = null, revealed: Boolean = false): Boolean {
        val data = mutableMapOf<String, Any>("finishedAt" to FieldValue.serverTimestamp(), "correct" to correct, "wrongAnswers" to wrongAnswers)
        if (answer != null) data["answer"] = answer
        // The last hint showed the word (after the sentence and every other placed vowel).
        if (revealed) data["revealed"] = true
        return awaitWrite(sessionRef(uid, day).update(data))
    }
    suspend fun dailyResult(uid: String, day: String): Pair<Attempt, Int>? {
        val d = resultRef(uid, day).get(Source.SERVER).await()
        return attempt(day, d.data ?: return null)?.let { it to ((d.getLong("wrongAnswers") ?: 0).toInt()) }
    }
    /**
     * Publishes the official result of a finished session together with the leaderboard tally,
     * exactly as the security rules recompute them. Returns the existing result if already published.
     */
    suspend fun publishDailyResult(uid: String, day: String): Attempt? {
        dailyResult(uid, day)?.let { return it.first }
        val s = sessionRef(uid, day).get(Source.SERVER).await()
        val started = s.getTimestamp("startedAt") ?: return null
        val finished = s.getTimestamp("finishedAt") ?: return null
        val cardId = s.getString("cardId") ?: return null
        val correct = s.getBoolean("correct") ?: false
        val usedHint = s.getBoolean("hintUsed") ?: false
        val usedVowels = s.getBoolean("vowelsUsed") ?: false
        val letters = (s.getLong("lettersUsed") ?: 0).toInt()
        val revealed = s.getBoolean("revealed") == true
        val wrong = (s.getLong("wrongAnswers") ?: 0).toInt()
        val timeMs = (millis(finished) - millis(started)).toInt()
        // A caught-up day counts with 5 minutes more, and stays out of the day's ranking (rank 0).
        val catchUp = s.getBoolean("catchUp") == true
        val scoreMs = if (catchUp) DailyScore.catchUpScoreMs(timeMs, usedHint, correct, usedVowels, letters) else DailyScore.scoreMs(timeMs, usedHint, correct, usedVowels, letters)
        // A word revealed by the last hint ranks after every found word, by time.
        val rank = if (catchUp) 0 else (if (revealed) DailyScore.revealedRank(day, timeMs) else DailyScore.rank(day, scoreMs, correct)) ?: return null
        val username = db.collection("users").document(uid).get(Source.SERVER).await().getString("username") ?: "Joueur"
        val old = leaderboardEntry(uid, Source.SERVER)
        // The whole line is replaced: an old `points` field goes, as the rules require.
        val tally = LeaderboardEntry.tally(old, uid, username, day, correct, timeMs, scoreMs, catchUp, avatar, sign) + ("updatedAt" to FieldValue.serverTimestamp())
        val result = mapOf("userId" to uid, "username" to username, "day" to day, "cardId" to cardId, "correct" to correct, "usedHint" to usedHint,
            "wrongAnswers" to wrong, "timeMs" to timeMs, "scoreMs" to scoreMs, "rank" to rank, "startedAt" to started, "finishedAt" to finished) +
            (if (catchUp) mapOf("catchUp" to true) else emptyMap()) +
            // Older versions write no usedVowels: the rules read absent as not used.
            (if (usedVowels) mapOf("usedVowels" to true) else emptyMap()) +
            (if (letters > 0) mapOf("usedLetters" to letters) else emptyMap()) +
            (if (revealed) mapOf("revealed" to true) else emptyMap()) +
            // The colour chosen in Profil, so the day's ranking shows it (no extra read).
            mapOf("avatar" to avatar) + (sign?.let { mapOf("sign" to it) } ?: emptyMap())
        val batch = db.batch()
        batch.set(resultRef(uid, day), result)
        batch.set(db.collection("leaderboard").document(uid), tally)
        awaitWrite(batch.commit())
        return Attempt(cardID = cardId, mode = GameMode.DAILY, correct = correct, timeMs = timeMs, date = finished.toInstant(), dailyKey = day,
            catchUp = if (catchUp) true else null, scoreMs = scoreMs)
    }

    // ---- Leaderboard

    suspend fun leaderboardEntry(uid: String, source: Source = Source.DEFAULT): LeaderboardEntry? =
        db.collection("leaderboard").document(uid).get(source).await().data?.let { entry(uid, it) }
    /**
     * This week's ranking (Monday to Sunday): the most words found first, then the lowest total time.
     * One number sorts it (single-field `weekRank`), as on the iPhone. 25 lines (1.7.1: a player further down sees
     * the lines around his own, see [weekAround]).
     */
    suspend fun weekPlayers(today: String = DailySchedule.key(), limit: Int = 25): List<LeaderboardEntry> {
        val week = DailyScore.weekIndex(today) ?: return emptyList()
        return visible(weekRange(week).orderBy("weekRank", Query.Direction.DESCENDING), limit).mapNotNull { d -> d.data?.let { entry(d.id, it) } }
    }
    private fun weekRange(week: Int): Query = db.collection("leaderboard")
        .whereGreaterThanOrEqualTo("weekRank", DailyScore.weekRank(week, 0, DailyScore.WEEK_TIME_CAP))
        .whereLessThan("weekRank", DailyScore.weekRank(week + 1, 0, DailyScore.WEEK_TIME_CAP))
    /** My place in this week's ranking and the players this week; null without a result this week. */
    suspend fun weekRank(entry: LeaderboardEntry, today: String = DailySchedule.key()): Pair<Int, Int>? {
        val mine = entry.thisWeek(today) ?: return null
        val range = weekRange(mine.week)
        return (count(range.whereGreaterThan("weekRank", mine.rank)) + 1) to count(range)
    }
    /**
     * 1.7.1 (Yasin 13 Dec): for a player outside the week's top 25, the 3 lines just ahead (best first) and the
     * 5 just behind. Two small queries on the same number as the ranking (about 10 reads). iPhone: weekAround.
     */
    suspend fun weekAround(entry: LeaderboardEntry, today: String = DailySchedule.key()): Pair<List<LeaderboardEntry>, List<LeaderboardEntry>> {
        val mine = entry.thisWeek(today) ?: return emptyList<LeaderboardEntry>() to emptyList()
        val range = weekRange(mine.week)
        val ahead = range.whereGreaterThan("weekRank", mine.rank).orderBy("weekRank").limit(4).get().await().documents
        val behind = range.whereLessThan("weekRank", mine.rank).orderBy("weekRank", Query.Direction.DESCENDING).limit(5).get().await().documents
        fun lines(docs: List<DocumentSnapshot>, count: Int) = docs.filter { it.getBoolean("suspended") != true }.mapNotNull { d -> d.data?.let { entry(d.id, it) } }.take(count)
        return lines(ahead, 2).reversed() to lines(behind, 3)
    }
    suspend fun fastestPlayers(limit: Int = 25): List<LeaderboardEntry> =
        visible(db.collection("leaderboard").whereGreaterThan("bestTimeMs", 0).orderBy("bestTimeMs"), limit).mapNotNull { d -> d.data?.let { entry(d.id, it) } }
    // ---- Sprint ranking

    /** The server notes when a Sprint starts (one write per game), so its score can be checked at the end. */
    fun startSprint(uid: String) {
        db.collection("sprintRuns").document(uid).set(mapOf("startedAt" to FieldValue.serverTimestamp()))
    }
    /**
     * Puts the game just played on the Sprint ranking when it beats the player's line. Two reads, and a
     * write only for a new record; the rules check the game's start, its length and the score's pace.
     */
    suspend fun publishSprint(uid: String, username: String, found: Int): Boolean {
        if (found !in 1..SprintRecords.MAX_WORDS) return false
        val startedAt = db.collection("sprintRuns").document(uid).get(Source.SERVER).await().getTimestamp("startedAt") ?: return false
        val ref = db.collection("sprintRecords").document(uid)
        val old = ref.get(Source.SERVER).await()
        // The same game may raise its line: its score is saved when the app leaves the screen, then at the end.
        if (found <= (old.getLong("best") ?: 0L)) return false
        ref.set(mapOf("uid" to uid, "username" to username, "best" to found, "rank" to SprintRecords.rank(found, millis(startedAt)),
            "startedAt" to startedAt, "at" to FieldValue.serverTimestamp(), "avatar" to avatar) + (sign?.let { mapOf("sign" to it) } ?: emptyMap())).await()
        return true
    }
    /** The best Sprints, a few more than shown so suspended players can be left out (2 reads for the leader alone). */
    suspend fun sprintTop(limit: Int = 10): List<SprintRecord> =
        db.collection("sprintRecords").orderBy("rank", Query.Direction.DESCENDING).limit(limit + maxOf(1, limit / 2).toLong()).get().await().documents
            .filter { it.getBoolean("suspended") != true }.take(limit).mapNotNull { sprintRecord(it) }
    /** The player's own line and place, for when they are not in the top (one read and one count). */
    suspend fun sprintPlace(uid: String): Pair<SprintRecord, Int>? {
        val doc = db.collection("sprintRecords").document(uid).get().await()
        val record = sprintRecord(doc) ?: return null
        val rank = doc.getLong("rank") ?: return null
        return record to count(db.collection("sprintRecords").whereGreaterThan("rank", rank)) + 1
    }
    private fun sprintRecord(d: DocumentSnapshot): SprintRecord? {
        val best = d.getLong("best")?.toInt() ?: return null
        return SprintRecord(d.id, d.getString("username") ?: "Joueur", best, d.getLong("avatar")?.toInt(), d.getString("sign"))
    }

    /** A few more than needed, so the list stays full once suspended players are left out. */
    private suspend fun visible(query: Query, limit: Int): List<DocumentSnapshot> =
        query.limit(limit + 10L).get().await().documents.filter { it.getBoolean("suspended") != true }.take(limit)
    /**
     * My place in today's ranking (found words, then the words revealed by the last hint) and how many players
     * it holds: null before today's word, a null place when it was lost. One read and two counts.
     */
    suspend fun dayRank(uid: String, day: String): Pair<Int?, Int>? {
        val base = DailyScore.dayBase(day) ?: return null
        val mine = resultRef(uid, day).get().await().getLong("rank") ?: return null
        val results = db.collection("dailyResults")
        // Out of everyone who played today's word: found, revealed or lost (Yasin 2026-11-30).
        val players = count(results.whereGreaterThanOrEqualTo("rank", base).whereLessThanOrEqualTo("rank", base + DailyScore.LOST_RANK))
        if (mine > base + DailyScore.REVEALED_TO) return null to players
        val ahead = if (mine > base) count(results.whereGreaterThanOrEqualTo("rank", base).whereLessThan("rank", mine)) else 0
        return (ahead + 1) to maxOf(players, 1)
    }
    /** Today's found words, fastest first (the hints included), then the words revealed by the last hint: one range on the single-field `rank`. */
    suspend fun dailyRanking(day: String, limit: Int = 25): List<DailyRank> {
        val base = DailyScore.dayBase(day) ?: return emptyList()
        return visible(db.collection("dailyResults").whereGreaterThanOrEqualTo("rank", base).whereLessThanOrEqualTo("rank", base + DailyScore.REVEALED_TO)
            .orderBy("rank"), limit).mapNotNull { dailyRank(it) }
    }
    private fun dailyRank(d: DocumentSnapshot): DailyRank? {
        val uid = d.getString("userId") ?: return null
        val timeMs = d.getLong("timeMs")?.toInt() ?: return null
        val usedHint = d.getBoolean("usedHint") ?: false
        val correct = d.getBoolean("correct") ?: false
        val usedVowels = d.getBoolean("usedVowels") ?: false
        val letters = (d.getLong("usedLetters") ?: 0).toInt()
        val scoreMs = d.getLong("scoreMs")?.toInt() ?: DailyScore.scoreMs(timeMs, usedHint, correct, usedVowels, letters)
        return DailyRank(uid, d.getString("username") ?: "Joueur", timeMs, scoreMs, usedHint, (d.getLong("wrongAnswers") ?: 0).toInt(), correct, usedVowels,
            letters, d.getBoolean("revealed") ?: false, d.getLong("avatar")?.toInt(), d.getString("sign"))
    }
    /**
     * "3e sur 4 aujourd'hui": my rank in the day's ranking, out of everyone who played (found, revealed or
     * lost), counted on the single field `rank` from DailyScore.rank; "plus rapide que 98 %" counts
     * slower players and those who did not find it. Suspended players are hidden from the ranking, so
     * they are taken off every count too.
     */
    suspend fun standing(day: String, rank: Long, correct: Boolean): DailyStanding {
        val base = DailyScore.dayBase(day) ?: return DailyStanding(null, 0, null)
        val results = db.collection("dailyResults")
        val hidden = suspendedResults(day)
        val tried = count(results.whereGreaterThanOrEqualTo("rank", base).whereLessThanOrEqualTo("rank", base + DailyScore.LOST_RANK)) - hidden.size
        val finders = count(results.whereGreaterThanOrEqualTo("rank", base).whereLessThanOrEqualTo("rank", base + DailyScore.MISSED_MS)) -
            hidden.count { it <= base + DailyScore.MISSED_MS }
        if (!correct) return DailyStanding(null, finders, null, tried)
        val faster = count(results.whereGreaterThanOrEqualTo("rank", base).whereLessThan("rank", rank)) - hidden.count { it < rank }
        val slower = count(results.whereGreaterThan("rank", rank).whereLessThanOrEqualTo("rank", base + DailyScore.LOST_RANK)) - hidden.count { it > rank }
        val others = tried - 1
        // "12e sur 87": out of everyone who played today's word, found, revealed or lost (Yasin 2026-11-30).
        return DailyStanding(faster + 1, maxOf(tried, faster + 1), if (others > 0) minOf(100, maxOf(0, slower) * 100 / others) else null, tried)
    }
    /** The `rank` of today's results of suspended players (rarely any): their totals carry the flag, a single-field query. */
    private suspend fun suspendedResults(day: String): List<Long> =
        db.collection("leaderboard").whereEqualTo("suspended", true).limit(100).get(Source.SERVER).await().documents.mapNotNull { player ->
            resultRef(player.id, day).get(Source.SERVER).await().takeIf { it.getBoolean("suspended") == true }?.getLong("rank")
        }
    private suspend fun count(query: Query): Int = query.count().get(AggregateSource.SERVER).await().count.toInt()

    // ---- Défi du jour (1.7): Grille and Phrase rankings

    private fun defiCollection(kind: DefiKind) = db.collection(if (kind == DefiKind.GRID) "gridResults" else "phraseResults")
    /** The day's results, sorted by one number (the day, then the time): single-field queries, no index to build. */
    private fun defiDay(kind: DefiKind, day: String): Query? {
        val base = DefiSchedule.dayBase(day) ?: return null
        return defiCollection(kind).whereGreaterThanOrEqualTo("rank", base).whereLessThan("rank", base + DefiSchedule.DAY_SPAN)
    }
    /** The first finish of the day goes on the ranking (one write, refused by the rules for a second try). */
    suspend fun publishDefi(kind: DefiKind, uid: String, username: String, day: String, timeMs: Int, hints: Int) {
        val time = timeMs.coerceIn(DefiSchedule.MIN_MS, DefiSchedule.MAX_MS)
        val rank = DefiSchedule.rank(day, time) ?: return
        val ref = defiCollection(kind).document("${uid}_$day")
        if (ref.get(Source.SERVER).await().exists()) return
        ref.set(mapOf("uid" to uid, "username" to username, "day" to day, "timeMs" to time, "hints" to hints.coerceIn(0, 40), "rank" to rank,
            "at" to FieldValue.serverTimestamp(), "avatar" to avatar) + (sign?.let { mapOf("sign" to it) } ?: emptyMap())).await()
    }
    /** The day's fastest, a few more than shown so suspended players can be left out. */
    suspend fun defiRanking(kind: DefiKind, day: String, limit: Int = 25): List<DefiRank> {
        val query = defiDay(kind, day) ?: return emptyList()
        return query.orderBy("rank").limit(limit + 10L).get().await().documents.filter { it.getBoolean("suspended") != true }.take(limit).mapNotNull { d ->
            val time = d.getLong("timeMs")?.toInt() ?: return@mapNotNull null
            DefiRank(d.getString("uid") ?: return@mapNotNull null, d.getString("username") ?: "Joueur", time, d.getLong("hints")?.toInt() ?: 0,
                d.getLong("avatar")?.toInt(), d.getString("sign"))
        }
    }
    /** "12e / 55 joueurs": the place of a time among the day's results (two counts, no document read). */
    suspend fun defiPlace(kind: DefiKind, day: String, timeMs: Int): Pair<Int, Int>? {
        val all = defiDay(kind, day) ?: return null
        val mine = DefiSchedule.rank(day, timeMs.coerceIn(DefiSchedule.MIN_MS, DefiSchedule.MAX_MS)) ?: return null
        val base = DefiSchedule.dayBase(day) ?: return null
        val players = count(all)
        val faster = count(defiCollection(kind).whereGreaterThanOrEqualTo("rank", base).whereLessThan("rank", mine))
        return (faster + 1) to maxOf(players, faster + 1)
    }

    // ---- Friends

    /** The player's friend code, created on first use. The code is the document id, so it is unique. */
    suspend fun friendCode(uid: String, username: String): String {
        db.collection("friendCodes").whereEqualTo("uid", uid).limit(1).get(Source.SERVER).await().documents.firstOrNull()?.let { return it.id }
        repeat(5) {
            val code = FriendCode.random()
            try {
                if (!awaitWrite(db.collection("friendCodes").document(code).set(mapOf("uid" to uid, "username" to username, "createdAt" to FieldValue.serverTimestamp())))) {
                    throw CloudError(CloudError.Kind.OFFLINE)
                }
                return code
            } catch (error: Exception) {
                if (CloudError.code(error) != CloudError.Code.PERMISSION_DENIED) throw error // Taken: draw another code.
            }
        }
        throw CloudError(CloudError.Kind.OFFLINE)
    }
    /**
     * Adds the owner of a friend code to the player's friends, and the player to theirs, so both
     * see each other at once. Returns the friend's pseudo.
     */
    suspend fun addFriendByCode(code: String, uid: String, username: String): String {
        val clean = FriendCode.normalize(code)
        if (clean.length != 6) throw CloudError(CloudError.Kind.FRIEND_NOT_FOUND)
        val doc = db.collection("friendCodes").document(clean).get(Source.SERVER).await()
        val friend = doc.getString("uid") ?: throw CloudError(CloudError.Kind.FRIEND_NOT_FOUND)
        if (friend == uid) throw CloudError(CloudError.Kind.FRIEND_IS_YOU)
        val name = leaderboardEntry(friend, Source.SERVER)?.username ?: doc.getString("username") ?: "Joueur"
        val saved = awaitWrite(db.collection("users").document(uid).collection("friends").document(friend)
            .set(mapOf("username" to name, "addedAt" to FieldValue.serverTimestamp())))
        if (!saved) throw CloudError(CloudError.Kind.OFFLINE)
        // Their side: the code proves they gave it (see firestore.rules). Best effort, theirs is a bonus.
        runCatching {
            awaitWrite(db.collection("users").document(friend).collection("friends").document(uid)
                .set(mapOf("username" to username, "addedAt" to FieldValue.serverTimestamp(), "code" to clean)))
        }
        return name
    }
    // Friend requests (1.7.3, from a player card; firestore.rules friendRequests). iPhone: FirebaseRepository.
    /** One per pair (id from_to): sent again over itself, the rules refuse it (already sent). */
    suspend fun sendFriendRequest(uid: String, username: String, to: String, toName: String) {
        val data = mapOf("from" to uid, "fromName" to username, "to" to to, "toName" to toName, "createdAt" to FieldValue.serverTimestamp())
        if (!awaitWrite(db.collection("friendRequests").document(uid + "_" + to).set(data))) throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** The requests sent to me and those I sent, waiting. */
    suspend fun friendRequests(uid: String): Pair<List<FriendRequest>, List<FriendRequest>> {
        suspend fun read(field: String) = db.collection("friendRequests").whereEqualTo(field, uid).limit(30).get(Source.SERVER).await().documents.map {
            FriendRequest(it.id, it.getString("from") ?: "", it.getString("fromName") ?: "Joueur", it.getString("to") ?: "", it.getString("toName") ?: "Joueur")
        }
        return read("to") to read("from")
    }
    /** Accepted: each in the other's friends, and the request gone, together. */
    suspend fun acceptFriendRequest(request: FriendRequest, uid: String, username: String) {
        val batch = db.batch()
        batch.set(db.collection("users").document(request.from).collection("friends").document(uid), mapOf("username" to username, "addedAt" to FieldValue.serverTimestamp()))
        batch.set(db.collection("users").document(uid).collection("friends").document(request.from), mapOf("username" to request.fromName, "addedAt" to FieldValue.serverTimestamp()))
        batch.delete(db.collection("friendRequests").document(request.id))
        if (!awaitWrite(batch.commit())) throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** Refused (or taken back): only the request goes. */
    suspend fun dropFriendRequest(request: FriendRequest) {
        if (!awaitWrite(db.collection("friendRequests").document(request.id).delete())) throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** One read: how many friends the player has, to notice one added from their phone. */
    suspend fun friendCount(uid: String): Int = count(db.collection("users").document(uid).collection("friends"))
    suspend fun removeFriend(uid: String, friend: String) {
        db.collection("users").document(uid).collection("friends").document(friend).delete().await()
    }
    /** The player and their friends, with today's Mot du jour result for each. */
    suspend fun friendsBoard(uid: String, username: String, day: String): List<FriendStanding> {
        val friends = db.collection("users").document(uid).collection("friends").limit(100).get(Source.SERVER).await().documents
        val players = listOf(uid to username) + friends.map { it.id to (it.getString("username") ?: "Joueur") }
        val rows = mutableListOf<FriendStanding>()
        for ((player, name) in players) {
            val board = db.collection("leaderboard").document(player).get(Source.SERVER).await()
            val entry = board.data?.let { entry(player, it) }
            if (player != uid) {
                // A suspended friend is hidden like on the public rankings.
                if (board.getBoolean("suspended") == true) continue
                // A friend who deleted their account leaves the list for good (no totals left, so check only then).
                if (entry == null && db.collection("deletedUsers").document(player).get(Source.SERVER).await().exists()) {
                    runCatching { removeFriend(uid, player) }
                    continue
                }
            }
            // A friend who renamed: their totals carry the new pseudo, the list saved the old one.
            // Writing it back (rarely) keeps the challenge list and new challenges up to date too.
            val current = entry?.username
            if (player != uid && current != null && current != name) {
                db.collection("users").document(uid).collection("friends").document(player)
                    .set(mapOf("username" to current, "addedAt" to FieldValue.serverTimestamp()))
            }
            val result = resultRef(player, day).get(Source.SERVER).await()
            val today = result.data?.let { attempt(day, it) }
            val vowels = result.getBoolean("usedVowels") ?: false
            val hint = (result.getBoolean("usedHint") ?: false) || vowels
            val score = today?.let { result.getLong("scoreMs")?.toInt() ?: DailyScore.scoreMs(it.timeMs, result.getBoolean("usedHint") ?: false, it.correct, vowels) }
            rows += FriendStanding(player, entry?.username ?: name, entry?.thisWeek(day), entry?.currentStreak() ?: 0, today,
                result.getLong("wrongAnswers")?.toInt(), score, hint, entry?.avatar, entry?.sign)
        }
        return FriendStanding.ordered(rows)
    }

    /** The friends' ids and names only (one read each, for the challenge list). */
    suspend fun friends(uid: String): List<Pair<String, String>> =
        db.collection("users").document(uid).collection("friends").limit(100).get(Source.SERVER).await().documents
            .map { it.id to (it.getString("username") ?: "Joueur") }.sortedBy { it.second.lowercase() }

    // ---- Friend challenges (same documents as the iPhone app, see Firebase/firestore.rules)

    /** Sends a challenge to a friend and starts the challenger's clock on the server at once. */
    suspend fun createChallenge(uid: String, username: String, friend: String, friendName: String, cardIds: List<String>): Challenge {
        val random = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        val ref = db.collection("challenges").document(ChallengeRules.newId(System.currentTimeMillis(), random))
        val data = mapOf("from" to uid, "fromName" to username, "to" to friend, "toName" to friendName, "cardIds" to cardIds,
            "createdAt" to FieldValue.serverTimestamp(), "fromStartedAt" to FieldValue.serverTimestamp())
        if (!awaitWrite(ref.set(data))) throw CloudError(CloudError.Kind.OFFLINE)
        return challenge(ref.id) ?: throw CloudError(CloudError.Kind.OFFLINE)
    }
    /**
     * A challenge by link: nobody named yet, a 6-character code to share. The challenger's clock starts
     * at once, as for a friend. The code is the invite's id, so a code already taken is refused: new one.
     */
    suspend fun createOpenChallenge(uid: String, username: String, cardIds: List<String>): Challenge {
        val random = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        val ref = db.collection("challenges").document(ChallengeRules.newId(System.currentTimeMillis(), random))
        for (attempt in 1..3) {
            val code = ChallengeInvite.newCode()
            val batch = db.batch()
            batch.set(ref, mapOf("from" to uid, "fromName" to username, "to" to "", "toName" to "", "code" to code, "cardIds" to cardIds,
                "createdAt" to FieldValue.serverTimestamp(), "fromStartedAt" to FieldValue.serverTimestamp()))
            batch.set(db.collection("challengeInvites").document(code),
                mapOf("challenge" to ref.id, "from" to uid, "createdAt" to FieldValue.serverTimestamp()))
            val written = try { awaitWrite(batch.commit()) } catch (e: Exception) {
                if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED && attempt < 3) continue
                throw e
            }
            if (!written) throw CloudError(CloudError.Kind.OFFLINE)
            return challenge(ref.id) ?: throw CloudError(CloudError.Kind.OFFLINE)
        }
        throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** Takes the empty place of a challenge by link, then adds its author to the player's friends. */
    suspend fun joinChallenge(code: String, uid: String, username: String): Challenge {
        val id = db.collection("challengeInvites").document(code).get(Source.SERVER).await().getString("challenge")
            ?: throw CloudError(CloudError.Kind.INVITE_NOT_FOUND)
        // Once someone joined, only the two players may read it.
        val open = try { challenge(id) } catch (e: Exception) {
            if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED) throw CloudError(CloudError.Kind.INVITE_TAKEN)
            throw e
        } ?: throw CloudError(CloudError.Kind.INVITE_NOT_FOUND)
        if (open.to.uid == uid) return open
        if (open.from.uid == uid) throw CloudError(CloudError.Kind.INVITE_IS_YOURS)
        if (!open.isOpen) throw CloudError(CloudError.Kind.INVITE_TAKEN)
        if (System.currentTimeMillis() >= open.startDeadlineMs) throw CloudError(CloudError.Kind.INVITE_EXPIRED)
        val ref = db.collection("challenges").document(id)
        if (!awaitWrite(ref.update(mapOf("to" to uid, "toName" to username)))) throw CloudError(CloudError.Kind.OFFLINE)
        runCatching { addFriend(uid, open.from.uid, open.from.name) }
        return challenge(id) ?: throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** Adds a player met through a challenge to the friends, once (no write when already there). */
    suspend fun addFriend(uid: String, friend: String, name: String) {
        val ref = db.collection("users").document(uid).collection("friends").document(friend)
        if (!ref.get(Source.SERVER).await().exists()) {
            ref.set(mapOf("username" to name, "addedAt" to FieldValue.serverTimestamp())).await()
        }
    }
    /** Starts the friend's clock (once), and adds the challenger to their friends so the scores show up. */
    suspend fun startChallenge(challenge: Challenge, uid: String): Challenge {
        if (challenge.to.startedMs == null) {
            val ref = db.collection("challenges").document(challenge.id)
            if (!awaitWrite(ref.update("toStartedAt", FieldValue.serverTimestamp()))) throw CloudError(CloudError.Kind.OFFLINE)
            runCatching { addFriend(uid, challenge.from.uid, challenge.from.name) }
        }
        return challenge(challenge.id) ?: throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** Stamps the finish with the server time. False if the network did not confirm in time (the write stays queued). */
    suspend fun finishChallenge(challenge: Challenge, uid: String, skips: Int, errors: Int): Boolean {
        val side = if (challenge.from.uid == uid) "from" else "to"
        return awaitWrite(db.collection("challenges").document(challenge.id)
            .update(mapOf(side + "FinishedAt" to FieldValue.serverTimestamp(), side + "Skips" to skips, side + "Errors" to errors)))
    }
    suspend fun challenge(id: String): Challenge? =
        db.collection("challenges").document(id).get(Source.SERVER).await().data?.let { challenge(id, it) }
    /**
     * The challenges of the last ~52 hours, the only ones a notification can be about. The ids start
     * with the time, so a cursor on the id keeps this to a few reads (no composite index needed).
     */
    suspend fun recentChallenges(uid: String, nowMs: Long): List<Challenge> {
        val all = mutableListOf<Challenge>()
        for (field in listOf("from", "to")) {
            all += db.collection("challenges").whereEqualTo(field, uid).orderBy(FieldPath.documentId())
                .startAfter(ChallengeRules.recentFromId(nowMs)).limit(50).get(Source.SERVER).await().documents
                .mapNotNull { doc -> doc.data?.let { challenge(doc.id, it) } }
        }
        return all
    }
    // ---- Live duels (same documents as the iPhone app, see Firebase/firestore.rules)

    /** What a 6-character code names: a friend challenge or a live duel (same invites, same links). */
    sealed interface InviteTarget { data class OfChallenge(val id: String) : InviteTarget; data class OfDuel(val id: String) : InviteTarget }
    suspend fun inviteTarget(code: String): InviteTarget {
        val doc = db.collection("challengeInvites").document(code).get(Source.SERVER).await()
        (doc.getString("duel") ?: doc.getString("chrono"))?.let { return InviteTarget.OfDuel(it) }
        doc.getString("challenge")?.let { return InviteTarget.OfChallenge(it) }
        throw CloudError(CloudError.Kind.INVITE_NOT_FOUND)
    }
    private fun newDuelRef(): DocumentReference {
        val random = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        return db.collection("duels").document(ChallengeRules.newId(System.currentTimeMillis(), random))
    }
    /** Writes, then reads back what the server stamped: the gap tells how far this phone's clock is. */
    private suspend fun stamped(ref: DocumentReference, field: String, write: () -> Task<*>): Pair<Map<String, Any?>, ServerClock?> {
        val sent = System.currentTimeMillis()
        if (!awaitWrite(write())) throw CloudError(CloudError.Kind.OFFLINE)
        val received = System.currentTimeMillis()
        val data = ref.get(Source.SERVER).await().data ?: throw CloudError(CloudError.Kind.DUEL_GONE)
        val clock = (data[field] as? Timestamp)?.let { ServerClock().apply { learn(millis(it), sent, received) } }
        return data to clock
    }
    /** A duel by link: a code to share, the words come once a friend opens it (within 15 min). */
    suspend fun createLinkDuel(uid: String, username: String, cardIds: List<String>, mode: DuelMode, bolts: Int): Pair<LiveDuel, ServerClock?> {
        val ref = newDuelRef()
        for (attempt in 1..3) {
            val code = ChallengeInvite.newCode()
            val batch = db.batch()
            batch.set(ref, mapOf("from" to uid, "fromName" to username, "to" to "", "toName" to "", "code" to code, "cardIds" to cardIds,
                "fromBolts" to bolts, "createdAt" to FieldValue.serverTimestamp()) + modeField(mode))
            // A Chrono code goes under another key: an older version then says it does not know this code, instead of a wrong duel.
            batch.set(db.collection("challengeInvites").document(code),
                mapOf((if (mode == DuelMode.CHRONO) "chrono" else "duel") to ref.id, "from" to uid, "createdAt" to FieldValue.serverTimestamp()))
            val (data, clock) = try { stamped(ref, "createdAt") { batch.commit() } } catch (e: Exception) {
                if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED && attempt < 3) continue
                throw e
            }
            return (duel(ref.id, data) ?: throw CloudError(CloudError.Kind.OFFLINE)) to clock
        }
        throw CloudError(CloudError.Kind.OFFLINE)
    }
    private fun modeField(mode: DuelMode): Map<String, Any> = if (mode == DuelMode.WORDS) emptyMap() else mapOf("mode" to mode.key)
    /** Withdraws a link nobody joined (and its code), or a rematch nobody accepted. */
    suspend fun cancelLinkDuel(duel: LiveDuel) {
        val batch = db.batch()
        batch.delete(db.collection("duels").document(duel.id))
        duel.code?.let { batch.delete(db.collection("challengeInvites").document(it)) }
        runCatching { awaitWrite(batch.commit()) }
    }
    /** Takes the empty place of a duel by link: the words come 5 s later for both. */
    suspend fun joinDuel(id: String, uid: String, username: String, bolts: Int): Pair<LiveDuel, ServerClock?> {
        val ref = db.collection("duels").document(id)
        val open = try { duel(id) } catch (e: Exception) {
            if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED) throw CloudError(CloudError.Kind.INVITE_TAKEN)
            throw e
        } ?: throw CloudError(CloudError.Kind.DUEL_GONE)
        if (open.to.uid == uid) return open to null
        if (open.from.uid == uid) throw CloudError(CloudError.Kind.INVITE_IS_YOURS)
        if (!open.isOpen) throw CloudError(CloudError.Kind.INVITE_TAKEN)
        // Words or a mode this version does not know: say so before taking the place, the friend's duel stays open.
        if (ChallengeRules.cards(open.cardIds, LiveDuelRules.words(open.mode)) == null) throw CloudError(CloudError.Kind.DUEL_UPDATE)
        val (data, clock) = stamped(ref, "readyAt") {
            ref.update(mapOf("to" to uid, "toName" to username, "toBolts" to bolts, "readyAt" to FieldValue.serverTimestamp()))
        }
        return (duel(id, data) ?: throw CloudError(CloudError.Kind.OFFLINE)) to clock
    }
    suspend fun duel(id: String): LiveDuel? = db.collection("duels").document(id).get(Source.SERVER).await().data?.let { duel(id, it) }
    /** Every change of the duel, the other player's included: one read each. */
    fun listenDuel(id: String, change: (LiveDuel?) -> Unit): ListenerRegistration =
        db.collection("duels").document(id).addSnapshotListener { snapshot, _ ->
            if (snapshot != null) change(snapshot.data?.let { duel(id, it) })
        }
    /**
     * My words behind me so far (the total: a write lost on the way is caught up by the next one).
     * The 5th is the finish, stamped by the server. Not awaited: Firestore sends them in order.
     */
    fun moveInDuel(duel: LiveDuel, uid: String, done: Int, skips: Int) {
        val side = side(duel, uid)
        val data = mutableMapOf<String, Any>(side + "Done" to done, side + "Skips" to skips)
        if (done >= ChallengeRules.WORDS) data[side + "FinishedAt"] = FieldValue.serverTimestamp()
        db.collection("duels").document(duel.id).update(data)
    }
    /** Chrono: my totals so far; [finish] once the minute is over (or no word is left). */
    fun moveInChrono(duel: LiveDuel, uid: String, done: Int, skips: Int, errors: Int, finish: Boolean) {
        val side = side(duel, uid)
        val data = mutableMapOf<String, Any>(side + "Done" to done, side + "Skips" to skips, side + "Errors" to errors.coerceAtMost(500))
        if (finish) data[side + "FinishedAt"] = FieldValue.serverTimestamp()
        db.collection("duels").document(duel.id).update(data)
    }
    private fun side(duel: LiveDuel, uid: String) = if (duel.from.uid == uid) "from" else "to"
    fun quitDuel(duel: LiveDuel, uid: String) {
        db.collection("duels").document(duel.id).update(side(duel, uid) + "Quit", true)
    }
    /** An emote (its id only) for the other player, stamped by the server. Best effort. */
    fun sendEmote(duel: LiveDuel, uid: String, emote: DuelEmote) {
        val side = side(duel, uid)
        db.collection("duels").document(duel.id).update(mapOf(side + "Emote" to emote.id, side + "EmoteAt" to FieldValue.serverTimestamp()))
    }

    /**
     * "Revanche", while both are still on the result: a new duel between the same two, which the last one
     * names in the same batch, so the other player's screen hears of it. It starts once they accept.
     */
    suspend fun askRematch(last: LiveDuel, uid: String, username: String, cardIds: List<String>, bolts: Int): LiveDuel {
        val ref = newDuelRef()
        val other = last.theirs(uid)
        val batch = db.batch()
        batch.set(ref, mapOf("from" to uid, "fromName" to username, "to" to other.uid, "toName" to other.name, "rematch" to last.id, "cardIds" to cardIds,
            "fromBolts" to bolts, "createdAt" to FieldValue.serverTimestamp()) + modeField(last.mode))
        batch.update(db.collection("duels").document(last.id), "again", ref.id)
        if (!awaitWrite(batch.commit())) throw CloudError(CloudError.Kind.OFFLINE)
        return duel(ref.id) ?: throw CloudError(CloudError.Kind.OFFLINE)
    }
    suspend fun acceptRematch(id: String, bolts: Int): Pair<LiveDuel, ServerClock?> {
        val ref = db.collection("duels").document(id)
        val (data, clock) = stamped(ref, "readyAt") { ref.update(mapOf("toBolts" to bolts, "readyAt" to FieldValue.serverTimestamp())) }
        return (duel(id, data) ?: throw CloudError(CloudError.Kind.OFFLINE)) to clock
    }
    /** "Revanche" once the other player has left: a 48-hour challenge, friend or not, once per duel. */
    suspend fun sendRevenge(last: LiveDuel, uid: String, username: String, cardIds: List<String>): Challenge {
        val random = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        val ref = db.collection("challenges").document(ChallengeRules.newId(System.currentTimeMillis(), random))
        val other = last.theirs(uid)
        val batch = db.batch()
        batch.set(ref, mapOf("from" to uid, "fromName" to username, "to" to other.uid, "toName" to other.name, "duel" to last.id, "cardIds" to cardIds,
            "createdAt" to FieldValue.serverTimestamp(), "fromStartedAt" to FieldValue.serverTimestamp()))
        batch.update(db.collection("duels").document(last.id), side(last, uid) + "Defi", ref.id)
        if (!awaitWrite(batch.commit())) throw CloudError(CloudError.Kind.OFFLINE)
        return challenge(ref.id) ?: throw CloudError(CloudError.Kind.OFFLINE)
    }

    // ---- The Éclairs (core/DuelRanking.kt, firestore.rules duelRanking)

    /** A player's line, null before their first duel counted. */
    suspend fun duelRating(uid: String): DuelRating? =
        db.collection("duelRanking").document(uid).get(Source.SERVER).await().data?.let { rating(uid, it) }
    /**
     * Takes a duel into my Éclairs, once: my line and the mark on the duel go together, and the rules check
     * the result on the duel itself. A line left as it was (a draw, too many duels today): only the mark.
     */
    suspend fun countDuel(duel: LiveDuel, uid: String, username: String, rating: DuelRating?) {
        val batch = db.batch()
        if (rating != null) batch.set(db.collection("duelRanking").document(uid), mapOf("username" to username, "bolts" to rating.bolts, "best" to rating.best,
            "wins" to rating.wins, "losses" to rating.losses, "day" to rating.day, "today" to rating.today, "last" to duel.id,
            "at" to FieldValue.serverTimestamp(), "avatar" to avatar) + (sign?.let { mapOf("sign" to it) } ?: emptyMap()))
        batch.update(db.collection("duels").document(duel.id), side(duel, uid) + "Counted", true)
        if (!awaitWrite(batch.commit())) throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** The best in Éclairs, a few more than shown so suspended players can be left out. */
    suspend fun duelTop(limit: Int = DuelBolts.TOP): List<DuelRating> =
        visible(db.collection("duelRanking").orderBy("bolts", Query.Direction.DESCENDING), limit).mapNotNull { d -> d.data?.let { rating(d.id, it) } }
    /** My place, how many are ranked, and the next place up: two counts and at most two more reads. */
    suspend fun duelStanding(bolts: Int): DuelStanding {
        val lines = db.collection("duelRanking")
        val above = count(lines.whereGreaterThan("bolts", bolts))
        val next = if (above == 0) null else lines.whereGreaterThan("bolts", bolts).orderBy("bolts").limit(1).get().await().documents.firstOrNull()
            ?.getLong("bolts")?.toInt()?.let { DuelStanding.Next(count(lines.whereGreaterThan("bolts", it)) + 1, it) }
        return DuelStanding(above + 1, count(lines), next)
    }
    /** The lines of these players (those who have one), best first. */
    suspend fun duelRatings(uids: List<String>): List<DuelRating> = uids.distinct().chunked(30).flatMap { some ->
        db.collection("duelRanking").whereIn(FieldPath.documentId(), some).get().await().documents
            .filter { it.getBoolean("suspended") != true }.mapNotNull { d -> d.data?.let { rating(d.id, it) } }
    }.sortedByDescending { it.bolts }
    /** My duels made after [cursor] (a duel id starts with its creation time). */
    suspend fun duelsAfter(uid: String, cursor: String): List<LiveDuel> = listOf("from", "to").flatMap { field ->
        db.collection("duels").whereEqualTo(field, uid).orderBy(FieldPath.documentId()).startAfter(cursor).limit(50).get(Source.SERVER).await().documents
            .mapNotNull { doc -> doc.data?.let { duel(doc.id, it) } }
    }
    /**
     * Random opponent, first: someone already waiting in the line (the closest in Éclairs, see DuelMatch), taken in one batch
     * with my own place gone. Null when nobody is there (or everyone was taken just before).
     */
    suspend fun takeOpponent(uid: String, username: String, cardIds: List<String>, clock: ServerClock, bolts: Int, waitedMs: Long): Pair<LiveDuel, ServerClock?>? {
        val sinceMs = clock.now() - LiveDuelRules.SEARCH_MS
        val since = Timestamp(sinceMs / 1000, ((sinceMs % 1000) * 1_000_000).toInt())
        val places = db.collection("duelQueue").whereGreaterThan("at", since).orderBy("at").limit(10).get(Source.SERVER).await().documents
        val waiting = places.filter { it.id != uid && it.getString("duel") == "" }.mapNotNull { place ->
            place.getString("name")?.let { DuelMatch.Place(place.id, it, place.getLong("bolts")?.toInt(), place.getTimestamp("at")?.let(::millis) ?: 0) }
        }
        for (place in DuelMatch.order(waiting, bolts, waitedMs)) {
            val ref = newDuelRef()
            val batch = db.batch()
            batch.set(ref, mapOf("from" to uid, "fromName" to username, "to" to place.uid, "toName" to place.name, "random" to true, "cardIds" to cardIds,
                "fromBolts" to bolts, "createdAt" to FieldValue.serverTimestamp(), "readyAt" to FieldValue.serverTimestamp()) +
                (place.bolts?.let { mapOf("toBolts" to it) } ?: emptyMap()))
            batch.update(db.collection("duelQueue").document(place.uid), "duel", ref.id)
            batch.delete(db.collection("duelQueue").document(uid))
            val (data, learnt) = try { stamped(ref, "readyAt") { batch.commit() } } catch (e: Exception) {
                if (CloudError.code(e) == CloudError.Code.PERMISSION_DENIED) continue
                throw e
            }
            return (duel(ref.id, data) ?: continue) to learnt
        }
        return null
    }
    /** Then, a place in the line, at the server's time: whoever comes next takes me. */
    suspend fun enterDuelQueue(uid: String, username: String, bolts: Int): ServerClock? {
        val ref = db.collection("duelQueue").document(uid)
        return stamped(ref, "at") { ref.set(mapOf("name" to username, "at" to FieldValue.serverTimestamp(), "duel" to "", "bolts" to bolts)) }.second
    }
    /** The duel my place was taken for, as soon as someone takes it. */
    fun listenDuelQueue(uid: String, taken: (String) -> Unit): ListenerRegistration =
        db.collection("duelQueue").document(uid).addSnapshotListener { snapshot, _ ->
            val id = snapshot?.getString("duel")
            if (!id.isNullOrEmpty()) taken(id)
        }
    /** Leaves the line, unless someone took my place in the meantime: then that duel. */
    suspend fun leaveDuelQueue(uid: String): String? {
        val ref = db.collection("duelQueue").document(uid)
        val id = runCatching { ref.get(Source.SERVER).await().getString("duel") }.getOrNull()
        runCatching { ref.delete().await() }
        return id?.takeIf { it.isNotEmpty() }
    }

    // ---- Crowns

    /** Last week's number 1 and the last tournament's winner (written by Firebase/tools/champions.mjs). One read. */
    suspend fun champions(): Champions {
        val d = db.collection("meta").document("champions").get().await()
        return Champions(d.getString("weekMonday") ?: "", d.getString("weekUid") ?: "", d.getString("weekName") ?: "",
            d.getString("tournamentWeek") ?: "", d.getString("tournamentUid") ?: "", d.getString("tournamentName") ?: "",
            // 1.7.1: the badge of the Mots du jour (champions.mjs dailyBadges, level * 2 + sparkle), the only badge now.
            (d.get("dailyBadges") as? Map<*, *>)?.mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.let { key to it.toInt() } } }?.toMap() ?: emptyMap())
    }

    // ---- Update prompt and message of CNSNN (1.7.2, core/AppNotice.kt)

    /** `meta/app`, written by Yasin from the console: Android's latest and minimum versions, and the message. One read. */
    suspend fun appConfig(): com.poupoutch.cnsnn.core.AppConfig {
        val d = db.collection("meta").document("app").get().await()
        val mine = d.get("android") as? Map<*, *> ?: emptyMap<String, Any>()
        val m = d.get("message") as? Map<*, *>
        val message = m?.let {
            com.poupoutch.cnsnn.core.AppMessage(it["id"] as? String ?: "", it["title"] as? String ?: "", it["text"] as? String ?: "",
                it["signature"] as? String, it["button"] as? String, it["platform"] as? String, it["below"] as? String,
                (it["uids"] as? List<*>)?.filterIsInstance<String>(), it["until"] as? String)
        }
        return com.poupoutch.cnsnn.core.AppConfig(mine["latest"] as? String, mine["minimum"] as? String, message)
    }
    /** The app version on this phone, on the profile, so the admin can count who has not updated. Once per version. */
    suspend fun reportAppVersion(uid: String, version: String) {
        db.collection("users").document(uid).update(mapOf("appVersion" to version.take(20), "platform" to "android",
            "appSeenAt" to FieldValue.serverTimestamp())).await()
    }

    // ---- Le Mot d'or (core/GoldWord.kt, firestore.rules goldWords / goldResults)

    /** The Mot d'or of a Sunday: consonants, category, hint. Null when it is not written. */
    suspend fun goldPuzzle(sunday: String): GoldPuzzle? {
        val d = db.collection("goldWords").document(sunday).get().await()
        val consonants = d.getString("consonants") ?: return null
        return GoldPuzzle(consonants, d.getString("category") ?: "", d.getString("hint") ?: "")
    }
    /** The hints after the start (firestore.rules goldVowels / goldLetters, from its Sunday on): the word's vowels and
     *  how many placed steps follow. Null when this Sunday has none published. */
    suspend fun goldVowels(sunday: String): Pair<String, Int>? {
        val d = db.collection("goldVowels").document(sunday).get().await()
        val vowels = d.getString("vowels") ?: return null
        return vowels to (d.getLong("letters")?.toInt() ?: 0)
    }
    /** The word with its first k vowels placed (never the whole word). */
    suspend fun goldLetters(sunday: String, k: Int): String? = db.collection("goldLetters").document("${sunday}_$k").get().await().getString("shown")
    /** The player already found this Sunday's word (a missing result cannot be read: false). */
    suspend fun goldFound(uid: String, sunday: String): Boolean =
        runCatching { db.collection("goldResults").document(uid + "_" + sunday).get(Source.SERVER).await().exists() }.getOrDefault(false)
    /** True: found. False: wrong word (the server refuses it). Throws when the network did not answer. */
    suspend fun guessGold(uid: String, sunday: String, days: List<String>, answer: String): Boolean {
        val ref = db.collection("goldResults").document(uid + "_" + sunday)
        val data = mapOf("userId" to uid, "sunday" to sunday, "days" to days, "answer" to WordEngine.normalize(answer), "at" to FieldValue.serverTimestamp())
        return try {
            if (!awaitWrite(ref.set(data), 12_000)) throw CloudError(CloudError.Kind.OFFLINE)
            true
        } catch (error: Exception) {
            if (CloudError.code(error) == CloudError.Code.PERMISSION_DENIED) false else throw error
        }
    }

    // ---- Weekly tournament (Core/Tournament.kt, same documents as the iPhone app)

    private fun tournament(week: String) = db.collection("tournaments").document(week)
    /** The players signed up for a week (the draw takes the first 64, or 96: [TournamentRules.maxPlayers]). */
    suspend fun tournamentPlayers(week: String): List<TournamentPlayer> =
        tournament(week).collection("players").orderBy("at").limit(200).get(Source.SERVER).await().documents.mapNotNull { doc ->
            val at = doc.getTimestamp("at") ?: return@mapNotNull null
            TournamentPlayer(doc.id, doc.getString("name") ?: "Joueur", millis(at))
        }
    /** How many have signed up (one read, whatever the number). */
    suspend fun tournamentCount(week: String): Int = count(tournament(week).collection("players"))
    suspend fun isSignedUp(week: String, uid: String): Boolean =
        tournament(week).collection("players").document(uid).get(Source.SERVER).await().exists()
    /** My place in the sign-ups (1 = the first one), null when I am not signed up: past the places of the
     *  bracket, my place on the waiting list. One read for my sign-up, one for the count before it. */
    suspend fun signUpPlace(week: String, uid: String): Int? {
        val players = tournament(week).collection("players")
        val at = players.document(uid).get(Source.SERVER).await().getTimestamp("at") ?: return null
        return count(players.whereLessThan("at", at)) + 1
    }
    suspend fun signUp(week: String, uid: String, username: String) {
        val ref = tournament(week).collection("players").document(uid)
        if (!awaitWrite(ref.set(mapOf("uid" to uid, "name" to username, "at" to FieldValue.serverTimestamp(), "v" to TournamentRules.VERSION)))) throw CloudError(CloudError.Kind.OFFLINE)
    }
    suspend fun withdraw(week: String, uid: String) {
        if (!awaitWrite(tournament(week).collection("players").document(uid).delete())) throw CloudError(CloudError.Kind.OFFLINE)
    }
    /** The runs of a week from a round on (the earlier ones never change and stay on the phone). */
    suspend fun tournamentRuns(week: String, fromRound: Int): List<TournamentRun> =
        tournament(week).collection("runs").whereGreaterThanOrEqualTo("round", fromRound).limit(300).get(Source.SERVER).await()
            .documents.mapNotNull { it.data?.let(::runOf) }
    suspend fun tournamentRun(week: String, round: Int, uid: String): TournamentRun? =
        tournament(week).collection("runs").document("${round}_$uid").get(Source.SERVER).await().data?.let(::runOf)
    /** Starts my clock for a round (once), then gives its words: drawn by the first player to start. */
    suspend fun startTournamentRound(week: String, round: Int, uid: String): Triple<TournamentRun, List<String>, ServerClock?> {
        val runRef = tournament(week).collection("runs").document("${round}_$uid")
        var run = runRef.get(Source.SERVER).await().data?.let(::runOf)
        var clock: ServerClock? = null
        if (run == null) {
            val (data, learnt) = stamped(runRef, "startedAt") { runRef.set(mapOf("uid" to uid, "round" to round, "startedAt" to FieldValue.serverTimestamp())) }
            run = runOf(data); clock = learnt
        }
        val started = run ?: throw CloudError(CloudError.Kind.OFFLINE)
        val roundRef = tournament(week).collection("rounds").document("$round")
        fun ids(d: Map<String, Any?>?) = (d?.get("cardIds") as? List<*>)?.filterIsInstance<String>()
        ids(roundRef.get(Source.SERVER).await().data)?.let { return Triple(started, it, clock) }
        try {
            awaitWrite(roundRef.set(mapOf("cardIds" to TournamentRules.draw(week, round), "at" to FieldValue.serverTimestamp())))
        } catch (e: Exception) {
            // Someone else drew them just before.
            if (CloudError.code(e) != CloudError.Code.PERMISSION_DENIED) throw e
        }
        val ids = ids(roundRef.get(Source.SERVER).await().data) ?: throw CloudError(CloudError.Kind.OFFLINE)
        return Triple(started, ids, clock)
    }
    suspend fun finishTournamentRound(week: String, round: Int, uid: String, skips: Int, errors: Int): Boolean =
        awaitWrite(tournament(week).collection("runs").document("${round}_$uid")
            .update(mapOf("finishedAt" to FieldValue.serverTimestamp(), "skips" to skips, "errors" to errors)))

    /** One read: whether this player has at least one friend to be challenged by. */
    suspend fun hasFriends(uid: String): Boolean =
        !db.collection("users").document(uid).collection("friends").limit(1).get(Source.SERVER).await().isEmpty

    /** The challenges sent and received, newest first (equality queries only: no composite index needed). */
    suspend fun challenges(uid: String): List<Challenge> {
        val all = mutableListOf<Challenge>()
        for (field in listOf("from", "to")) {
            all += db.collection("challenges").whereEqualTo(field, uid).limit(200).get(Source.SERVER).await().documents
                .mapNotNull { doc -> doc.data?.let { challenge(doc.id, it) } }
        }
        return all.sortedByDescending { it.createdMs }
    }

    // ---- Community cards

    /**
     * Version of the approved catalogue (`meta/cards`, moved by moderators), in milliseconds: one read
     * instead of the whole catalogue. Null while the document does not exist yet.
     */
    suspend fun cardsVersion(): Long? =
        db.collection("meta").document("cards").get().await().getTimestamp("updatedAt")?.let { millis(it) }
    private fun bumpCards(batch: WriteBatch) {
        batch.set(db.collection("meta").document("cards"), mapOf("updatedAt" to FieldValue.serverTimestamp()))
    }
    suspend fun cards(): List<Card> =
        db.collection("cards").whereEqualTo("status", "approved").limit(500).get().await().documents.mapNotNull { d -> d.data?.let { decode(d.id, it) } }

    /**
     * Proposes a card under its normalized word, which makes duplicates impossible, and consumes
     * the anti-spam quota (10 s apart, 10 per 24 h) in the same batch.
     */
    suspend fun submit(card: Card, uid: String): Card {
        val id = WordEngine.normalize(card.wordFull)
        val ref = db.collection("cards").document(id)
        val existing = try {
            ref.get(Source.SERVER).await().let { if (it.exists()) it.getString("status") ?: "" else null }
        } catch (error: Exception) {
            // Someone else's pending or refused proposal: it exists but is private.
            if (CloudError.code(error) == CloudError.Code.PERMISSION_DENIED) "private" else throw error
        }
        if (existing == "approved") throw CloudError(CloudError.Kind.WORD_IN_GAME)
        if (existing != null) throw CloudError(CloudError.Kind.DUPLICATE_WORD)
        val userRef = db.collection("users").document(uid)
        val profile = userRef.get(Source.SERVER).await()
        val now = Instant.now()
        val quota = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp(), "lastProposalAt" to FieldValue.serverTimestamp())
        profile.getTimestamp("lastProposalAt")?.let { if (now.epochSecond - it.seconds < 11) throw CloudError(CloudError.Kind.PROPOSAL_TOO_SOON) }
        val window = profile.getTimestamp("proposalWindowAt")
        if (window != null && now.epochSecond - window.seconds < 24 * 3600 - 60) {
            val count = (profile.getLong("proposalCount") ?: 0).toInt() + 1
            if (count > 10) throw CloudError(CloudError.Kind.PROPOSAL_QUOTA)
            quota["proposalWindowAt"] = window; quota["proposalCount"] = count
        } else {
            quota["proposalWindowAt"] = FieldValue.serverTimestamp(); quota["proposalCount"] = 1
        }
        val author = profile.getString("username") ?: "Joueur"
        val batch = db.batch()
        batch.set(ref, mapOf("wordFull" to card.wordFull, "wordNoVowels" to WordEngine.consonants(card.wordFull), "normalizedAnswer" to id, "hint" to card.hint,
            "category" to card.category.label, "difficulty" to card.difficulty.label, "createdBy" to uid, "createdAt" to FieldValue.serverTimestamp(),
            "status" to "pending", "authorName" to author))
        batch.update(userRef, quota)
        batch.commit().await()
        return card.copy(id = id, author = author, status = ReviewStatus.PENDING)
    }
    suspend fun submissions(uid: String): List<Submission> =
        db.collection("cards").whereEqualTo("createdBy", uid).orderBy("createdAt", Query.Direction.DESCENDING).limit(100).get().await().documents.mapNotNull { d ->
            val card = d.data?.let { decode(d.id, it) } ?: return@mapNotNull null
            Submission(id = d.id, card = card, createdAt = d.getTimestamp("createdAt")?.toInstant() ?: Instant.now())
        }
    suspend fun report(cardId: String, reason: String) {
        val uid = currentUid ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        try {
            db.collection("reports").document("${uid}_$cardId").set(mapOf("userId" to uid, "cardId" to cardId, "reason" to reason,
                "createdAt" to FieldValue.serverTimestamp(), "status" to "pending")).await()
        } catch (error: Exception) {
            if (CloudError.code(error) == CloudError.Code.PERMISSION_DENIED) throw CloudError(CloudError.Kind.ALREADY_REPORTED) else throw error
        }
    }
    /** Reports an offensive pseudo seen on the leaderboard. */
    suspend fun reportPlayer(player: String, username: String) {
        val uid = currentUid ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        try {
            db.collection("playerReports").document("${uid}_$player").set(mapOf("userId" to uid, "playerId" to player, "username" to username,
                "reason" to "Pseudo inapproprié", "createdAt" to FieldValue.serverTimestamp(), "status" to "pending")).await()
        } catch (error: Exception) {
            if (CloudError.code(error) == CloudError.Code.PERMISSION_DENIED) throw CloudError(CloudError.Kind.ALREADY_REPORTED) else throw error
        }
    }

    // ---- Moderation (the rules check the admin role on every write)

    suspend fun isAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.getIdToken(true).await().claims["admin"] == true) return true
        return db.collection("admins").document(user.uid).get(Source.SERVER).await().exists()
    }
    suspend fun isSuspended(uid: String): Boolean = db.collection("banned").document(uid).get(Source.SERVER).await().exists()
    /** Suspends a player and hides them from the rankings. Results and totals are kept, so lifting it gives everything back. */
    suspend fun suspend(player: String, username: String, reason: String) {
        val uid = currentUid ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        val ban = db.collection("banned").document(player)
        val record: (WriteBatch) -> Unit = {
            it.set(ban, mapOf("username" to username.take(40), "reason" to reason.take(300), "bannedAt" to FieldValue.serverTimestamp(), "bannedBy" to uid))
        }
        commitInBatches(listOf(record) + markSuspended(player, true))
    }
    suspend fun unsuspend(player: String) {
        val ban = db.collection("banned").document(player)
        commitInBatches(listOf(deleting(ban)) + markSuspended(player, false))
    }
    /** The `suspended` flag on the player's leaderboard line (when there is one) and on every daily result. */
    private suspend fun markSuspended(player: String, suspended: Boolean): List<(WriteBatch) -> Unit> {
        val value: Any = if (suspended) true else FieldValue.delete()
        val refs = mutableListOf<DocumentReference>()
        val board = db.collection("leaderboard").document(player)
        if (board.get(Source.SERVER).await().exists()) refs += board
        val sprint = db.collection("sprintRecords").document(player)
        if (sprint.get(Source.SERVER).await().exists()) refs += sprint
        val duels = db.collection("duelRanking").document(player)
        if (duels.get(Source.SERVER).await().exists()) refs += duels
        refs += db.collection("dailyResults").whereEqualTo("userId", player).get(Source.SERVER).await().documents.map { it.reference }
        return refs.map { ref -> updating(ref, value) }
    }
    /** Today's wins under 5 seconds, fastest first, for a moderator to check. Suspended players are left out. */
    /** Words found today in under 5 seconds (a hint adds a minute, so these never used one). */
    // ---- Attendance

    /**
     * Adds this phone's anonymous counts to the days' totals (`stats/{day}`, see core Usage.kt).
     * Firestore keeps the write on the phone until it reaches the server: nothing is lost offline.
     */
    fun addUsage(counts: Map<String, Map<String, Int>>) {
        for ((day, fields) in counts) {
            db.collection("stats").document(day).set(fields.mapValues { FieldValue.increment(it.value.toLong()) }, SetOptions.merge())
        }
    }
    /** The counts of the days from `day` on, most recent first (admins only: one read per day). */
    suspend fun usage(since: String): List<DayUsage> =
        db.collection("stats").whereGreaterThanOrEqualTo(FieldPath.documentId(), since).get(Source.SERVER).await().documents
            .map { doc -> DayUsage(doc.id, doc.data.orEmpty().mapNotNull { (k, v) -> (v as? Number)?.let { k to it.toInt() } }.toMap()) }
            .sortedByDescending { it.day }

    suspend fun suspiciousTimes(day: String): List<DailyRank> {
        val base = DailyScore.dayBase(day) ?: return emptyList()
        return db.collection("dailyResults").whereGreaterThanOrEqualTo("rank", base).whereLessThan("rank", base + 5000).orderBy("rank").limit(20)
            .get(Source.SERVER).await().documents.filter { it.getBoolean("suspended") != true }.mapNotNull { dailyRank(it) }
    }
    suspend fun suspendedPlayers(): List<SuspendedPlayer> =
        db.collection("banned").limit(100).get(Source.SERVER).await().documents.map { SuspendedPlayer(it.id, it.getString("username") ?: "Joueur", it.getString("reason") ?: "") }
    suspend fun pendingCards(): List<Card> {
        val docs = db.collection("cards").whereEqualTo("status", "pending").limit(50).get(Source.SERVER).await().documents
        return docs.mapNotNull { d ->
            val card = d.data?.let { decode(d.id, it) } ?: return@mapNotNull null
            if (card.author != null) card
            else card.copy(author = d.getString("createdBy")?.let { runCatching { db.collection("users").document(it).get().await().getString("username") }.getOrNull() })
        }
    }
    suspend fun review(card: Card, approved: Boolean) {
        val uid = currentUid ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        val fields = mutableMapOf<String, Any>("status" to if (approved) "approved" else "rejected", "reviewedAt" to FieldValue.serverTimestamp(), "reviewedBy" to uid,
            "hint" to card.hint, "category" to card.category.label, "difficulty" to card.difficulty.label)
        card.author?.let { fields["authorName"] = it }
        val batch = db.batch()
        batch.update(db.collection("cards").document(card.id), fields)
        bumpCards(batch)
        batch.commit().await()
    }
    suspend fun pendingReports(): List<CardReport> =
        db.collection("reports").whereEqualTo("status", "pending").limit(50).get(Source.SERVER).await().documents.mapNotNull { d ->
            val cardId = d.getString("cardId") ?: return@mapNotNull null
            val word = runCatching { db.collection("cards").document(cardId).get().await().getString("wordFull") }.getOrNull()
            CardReport(d.id, cardId, d.getString("reason") ?: "", word)
        }
    suspend fun withdraw(report: CardReport) {
        val uid = currentUid ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        val batch = db.batch()
        batch.update(db.collection("cards").document(report.cardId), mapOf("status" to "rejected", "reviewedBy" to uid, "reviewedAt" to FieldValue.serverTimestamp()))
        batch.update(db.collection("reports").document(report.id), mapOf("status" to "resolved", "reviewedBy" to uid, "reviewedAt" to FieldValue.serverTimestamp()))
        bumpCards(batch)
        batch.commit().await()
    }
    suspend fun resolve(report: CardReport) = resolve("reports", report.id)
    suspend fun resolve(report: PlayerReport) = resolve("playerReports", report.id)
    private suspend fun resolve(collection: String, id: String) {
        val uid = currentUid ?: throw CloudError(CloudError.Kind.AUTHENTICATION)
        db.collection(collection).document(id).update(mapOf("status" to "resolved", "reviewedBy" to uid, "reviewedAt" to FieldValue.serverTimestamp())).await()
    }
    suspend fun pendingPlayerReports(): List<PlayerReport> =
        db.collection("playerReports").whereEqualTo("status", "pending").limit(50).get(Source.SERVER).await().documents.mapNotNull { d ->
            val player = d.getString("playerId") ?: return@mapNotNull null
            PlayerReport(d.id, player, d.getString("username") ?: return@mapNotNull null, d.getString("reason") ?: "")
        }

    private fun deleting(ref: DocumentReference): (WriteBatch) -> Unit = { it.delete(ref) }
    private fun updating(ref: DocumentReference, suspended: Any): (WriteBatch) -> Unit = { it.update(ref, "suspended", suspended) }
    /** Commits the writes in order, at most 400 per batch (Firestore allows 500). */
    private suspend fun commitInBatches(writes: List<(WriteBatch) -> Unit>) {
        for (chunk in writes.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { it(batch) }
            batch.commit().await()
        }
    }

    // ---- Decoding

    private fun decode(id: String, d: Map<String, Any>): Card? {
        val word = d["wordFull"] as? String ?: return null
        val hint = d["hint"] as? String ?: return null
        val category = Category.of(d["category"] as? String) ?: return null
        val difficulty = Difficulty.of(d["difficulty"] as? String) ?: return null
        val status = when (d["status"]) { "approved" -> ReviewStatus.APPROVED; "pending" -> ReviewStatus.PENDING; "rejected" -> ReviewStatus.REJECTED; else -> return null }
        return Card(id, word, hint, category, difficulty, status, author = d["authorName"] as? String)
    }
    private fun attempt(day: String, d: Map<String, Any>): Attempt? {
        val cardId = d["cardId"] as? String ?: return null
        val timeMs = (d["timeMs"] as? Number)?.toInt() ?: return null
        val date = (d["finishedAt"] as? Timestamp)?.toInstant() ?: Instant.now()
        return Attempt(cardID = cardId, mode = GameMode.DAILY, correct = d["correct"] as? Boolean ?: false, timeMs = timeMs, date = date, dailyKey = day,
            catchUp = if (d["catchUp"] == true) true else null, scoreMs = (d["scoreMs"] as? Number)?.toInt())
    }
    /** A leaderboard line; an old one may still carry `points` (ignored) or lack the month or week fields (zeros). */
    private fun entry(uid: String, d: Map<String, Any>): LeaderboardEntry? {
        if (d["played"] !is Number) return null
        fun int(key: String) = (d[key] as? Number)?.toInt() ?: 0
        return LeaderboardEntry(uid, d["username"] as? String ?: "Joueur", int("played"), int("wins"), int("streak"), int("bestStreak"),
            (d["bestTimeMs"] as? Number)?.toInt(), d["lastWinDay"] as? String ?: "", int("month"), int("monthSaved"), int("monthPlayed"),
            int("week"), int("weekFound"), int("weekTimeMs"), int("weekPlayed"),
            (d["freezes"] as? Number)?.toInt(), (d["frozen"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            (d["avatar"] as? Number)?.toInt(), d["sign"] as? String)
    }

    companion object {
        fun challenge(id: String, d: Map<String, Any?>): Challenge? {
            val from = d["from"] as? String ?: return null
            val to = d["to"] as? String ?: return null
            val ids = (d["cardIds"] as? List<*>)?.filterIsInstance<String>() ?: return null
            val created = d["createdAt"] as? Timestamp ?: return null
            fun ms(key: String) = (d[key] as? Timestamp)?.let { millis(it) }
            fun int(key: String) = (d[key] as? Number)?.toInt() ?: 0
            return Challenge(id, ids, millis(created),
                Challenge.Side(from, d["fromName"] as? String ?: "Joueur", ms("fromStartedAt"), ms("fromFinishedAt"), int("fromSkips"), int("fromErrors")),
                Challenge.Side(to, d["toName"] as? String ?: "Joueur", ms("toStartedAt"), ms("toFinishedAt"), int("toSkips"), int("toErrors")),
                d["code"] as? String)
        }

        fun duel(id: String, d: Map<String, Any?>): LiveDuel? {
            val from = d["from"] as? String ?: return null
            val to = d["to"] as? String ?: return null
            val ids = (d["cardIds"] as? List<*>)?.filterIsInstance<String>() ?: return null
            // A write of ours not yet stamped: the server's time comes with the next snapshot.
            val created = (d["createdAt"] as? Timestamp)?.let { millis(it) } ?: System.currentTimeMillis()
            fun ms(key: String) = (d[key] as? Timestamp)?.let { millis(it) }
            fun int(key: String) = (d[key] as? Number)?.toInt() ?: 0
            fun side(key: String, uid: String) = LiveDuel.Side(uid, d[key + "Name"] as? String ?: "Joueur", int(key + "Done"), int(key + "Skips"),
                ms(key + "FinishedAt"), d[key + "Quit"] as? Boolean ?: false, int(key + "Errors"), (d[key + "Bolts"] as? Number)?.toInt(),
                d[key + "Counted"] as? Boolean ?: false, d[key + "Emote"] as? String, ms(key + "EmoteAt"))
            // A mode made by a newer version: no words to show here, the screen asks for an update.
            val mode = DuelMode.of(d["mode"] as? String)
            return LiveDuel(id, if (mode == null) emptyList() else ids, created, ms("readyAt")?.let { it + LiveDuelRules.COUNTDOWN_MS },
                side("from", from), side("to", to), d["code"] as? String, mode ?: DuelMode.WORDS, d["again"] as? String)
        }

        fun rating(uid: String, d: Map<String, Any?>): DuelRating {
            fun int(key: String) = (d[key] as? Number)?.toInt() ?: 0
            val today = (d["today"] as? Map<*, *>)?.mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.let { key to it.toInt() } } }?.toMap() ?: emptyMap()
            return DuelRating(uid, d["username"] as? String ?: "Joueur", int("bolts"), int("best"), int("wins"), int("losses"),
                d["day"] as? String ?: "", today, (d["avatar"] as? Number)?.toInt(), d["sign"] as? String)
        }

        fun runOf(d: Map<String, Any?>): TournamentRun? {
            val uid = d["uid"] as? String ?: return null
            val round = (d["round"] as? Number)?.toInt() ?: return null
            val started = d["startedAt"] as? Timestamp ?: return null
            return TournamentRun(uid, round, millis(started), (d["finishedAt"] as? Timestamp)?.let { millis(it) },
                (d["skips"] as? Number)?.toInt() ?: 0, (d["errors"] as? Number)?.toInt() ?: 0)
        }

        /** Milliseconds exactly as the rules' `timestamp.toMillis()`. */
        fun millis(t: Timestamp): Long = t.seconds * 1000 + t.nanoseconds / 1_000_000
        private fun Timestamp.toInstant(): Instant = Instant.ofEpochSecond(seconds, nanoseconds.toLong())

        /**
         * Waits for the server to confirm a write, up to `timeoutMs`. Firestore keeps unconfirmed writes
         * queued and sends them later, so a timeout is not a failure, only "not confirmed yet".
         */
        suspend fun awaitWrite(task: Task<*>, timeoutMs: Long = 10_000): Boolean =
            withTimeoutOrNull(timeoutMs) { task.await(); true } ?: false
    }
}

/**
 * The crowns: last week's number 1 of the Mot du jour (on the daily card) and the winner of the last
 * tournament (on the TOURNOI card). Written each morning by Firebase/tools/champions.mjs.
 */
data class GoldPuzzle(val consonants: String, val category: String, val hint: String)

data class Champions(val weekMonday: String, val weekUid: String, val weekName: String,
                     val tournamentWeek: String, val tournamentUid: String, val tournamentName: String,
                     /** 1.7.1: the badges of the Mots du jour, uid to level * 2 + 1 if last week's Mot d'or was found. */
                     val badges: Map<String, Int> = emptyMap()) {
    /** A player's badge level (1 Bronze I … 18 Légende III) and the Mot d'or sparkle, null without one. */
    fun badge(uid: String): Pair<Int, Boolean>? = badges[uid]?.takeIf { it / 2 > 0 }
        ?.let { minOf(it / 2, com.poupoutch.cnsnn.core.DailyBadge.tiers.size) to (it % 2 == 1) }
    /** Last week's number 1, only during the week after. */
    fun weekCrown(today: String): Pair<String, String>? {
        val week = com.poupoutch.cnsnn.core.DailyScore.weekIndex(weekMonday) ?: return null
        val now = com.poupoutch.cnsnn.core.DailyScore.weekIndex(today) ?: return null
        return if (weekUid.isNotEmpty() && week == now - 1) weekUid to weekName else null
    }
    /** The last tournament's winner, for three weeks at most (a week without a tournament keeps the crown). */
    fun tournamentCrown(nowMs: Long): Pair<String, String>? {
        val start = com.poupoutch.cnsnn.core.TournamentRules.deadlineMs(tournamentWeek) ?: return null
        return if (tournamentUid.isNotEmpty() && nowMs - start < 21 * com.poupoutch.cnsnn.core.TournamentRules.DAY_MS) tournamentUid to tournamentName else null
    }
    fun encode(): String = listOf(weekMonday, weekUid, weekName, tournamentWeek, tournamentUid, tournamentName,
        badges.entries.joinToString(",") { "${it.key}=${it.value}" }).joinToString("\u0001")
    companion object {
        fun decode(text: String?): Champions? = text?.split("\u0001")?.takeIf { it.size == 6 || it.size == 7 }?.let {
            val badges = it.getOrNull(6)?.split(",")?.mapNotNull { pair -> pair.split("=").takeIf { p -> p.size == 2 }?.let { p -> p[1].toIntOrNull()?.let { n -> p[0] to n } } }?.toMap() ?: emptyMap()
            Champions(it[0], it[1], it[2], it[3], it[4], it[5], badges)
        }
    }
}
