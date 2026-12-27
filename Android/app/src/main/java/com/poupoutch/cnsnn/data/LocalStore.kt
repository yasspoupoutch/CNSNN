package com.poupoutch.cnsnn.data

import android.content.Context
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.Challenge
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.core.DuoGame
import com.poupoutch.cnsnn.core.Glance
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.SeenCards
import com.poupoutch.cnsnn.core.Progress
import com.poupoutch.cnsnn.core.ProgressJson
import com.poupoutch.cnsnn.core.SprintGame
import com.poupoutch.cnsnn.core.SurvivalGame
import com.poupoutch.cnsnn.core.UsageTally
import com.poupoutch.cnsnn.reminders.Reminders
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.util.UUID

/**
 * Progress kept on the phone, one copy per account (like the iPhone's per-UID archives),
 * plus small settings. A file that cannot be read is never overwritten.
 */
class LocalStore(context: Context) {
    private companion object { const val ENDLESS_RUN = "defiRun.grille.illimite" }
    private val prefs = context.getSharedPreferences("cnsnn", Context.MODE_PRIVATE)

    private fun key(scope: String?) = if (scope == null) "progress" else "progress.$scope"
    /** Null when the saved copy is unreadable. */
    fun load(scope: String? = null): Progress? {
        val json = prefs.getString(key(scope), null) ?: return Progress()
        return runCatching { Progress.fromJson(json) }.getOrNull()
    }
    fun save(progress: Progress, scope: String? = null) { prefs.edit().putString(key(scope), progress.toJson()).apply() }
    fun erase(scope: String? = null) { prefs.edit().remove(key(scope)).apply() }
    /** Yoyo's level in the duel against him, on this phone only (null: never played him). */
    var yoyoLevel: com.poupoutch.cnsnn.core.YoyoBot.Level?
        get() = prefs.getLong("yoyo.wordMs", 0L).takeIf { it > 0 }?.let { com.poupoutch.cnsnn.core.YoyoBot.Level(it, prefs.getInt("yoyo.played", 0)) }
        set(value) {
            if (value == null) prefs.edit().remove("yoyo.wordMs").remove("yoyo.played").apply()
            else prefs.edit().putLong("yoyo.wordMs", value.wordMs).putInt("yoyo.played", value.played).apply()
        }
    /** Mot d'or hints taken on this phone, per Sunday (they come back when the screen reopens). */
    /** 1.7.1 progression: this phone had already played before 1.7.1 (taken once, at its first launch; null before). */
    var progressionVeteran: Boolean?
        get() = if (prefs.contains("progression.veteran")) prefs.getBoolean("progression.veteran", false) else null
        set(value) { if (value == null) prefs.edit().remove("progression.veteran").apply() else prefs.edit().putBoolean("progression.veteran", value).apply() }
    /** The Mot d'or badge last celebrated on this phone (-1: not yet known, the first value is taken silently). */
    var badgeSeen: Int
        get() = prefs.getInt("badge.seen", -1)
        set(value) { prefs.edit().putInt("badge.seen", value).apply() }
    /** 1.7.1: the Mots du jour badge (DailyBadge level) last celebrated on this phone (-1: not yet known). */
    var dailyBadgeSeen: Int
        get() = prefs.getInt("dailyBadge.seen", -1)
        set(value) { prefs.edit().putInt("dailyBadge.seen", value).apply() }
    /** 1.7.1: the streak last shown on the home page (-1: not yet), so a +1 is celebrated once. */
    /** 1.7.1: the welcome Mot d'or was found (the gift leaves the home page), its gift already dropped in, the reminder re-offered. */
    var welcomeGoldDone: Boolean
        get() = prefs.getBoolean("welcomeGold.done", false)
        set(value) { prefs.edit().putBoolean("welcomeGold.done", value).apply() }
    var welcomeGoldAnnounced: Boolean
        get() = prefs.getBoolean("welcomeGold.announced", false)
        set(value) { prefs.edit().putBoolean("welcomeGold.announced", value).apply() }
    var reminderReoffered: Boolean
        get() = prefs.getBoolean("reminders.reoffered", false)
        set(value) { prefs.edit().putBoolean("reminders.reoffered", value).apply() }
    var streakShown: Int
        get() = prefs.getInt("streak.shown", -1)
        set(value) { prefs.edit().putInt("streak.shown", value).apply() }
    /** The Monday of the last week whose result (1.7.1, ui/WeeklyResult.kt) was shown on this phone. */
    var weekResultSeen: String
        get() = prefs.getString("weekResult.seen", "") ?: ""
        set(value) { prefs.edit().putString("weekResult.seen", value).apply() }
    fun goldHints(sunday: String): Int = prefs.getInt("gold.hints.$sunday", 0)
    fun setGoldHints(sunday: String, n: Int) { prefs.edit().putInt("gold.hints.$sunday", n).apply() }

    /** The account whose archive is in use, so a relaunch opens the right copy before the network answers. */
    var activeScope: String?
        get() = prefs.getString("activeScope", null)
        set(value) { prefs.edit().putString("activeScope", value).apply() }

    /** Anonymous attendance counts waiting to be sent (core Usage.kt), whatever the account. */
    var usage: UsageTally
        get() = UsageTally.fromJson(prefs.getString("usage.tally", null))
        set(value) { prefs.edit().putString("usage.tally", value.toJson()).apply() }

    var avatar: Int
        get() = prefs.getInt("avatar", 0)
        set(value) { prefs.edit().putInt("avatar", value).apply() }
    /** The sign chosen in Profil (AvatarSign), null for the pseudo's initial. */
    var sign: String?
        get() = prefs.getString("avatar.sign", null)
        set(value) { prefs.edit().putString("avatar.sign", value).apply() }
    /** The vowels' colour chosen in Profil (VowelColor key), gold when absent (1.7). */
    var vowelColor: String?
        get() = prefs.getString("vowelColor", null)
        set(value) { prefs.edit().putString("vowelColor", value).apply() }
    /** 1.7: the Défi tab shown once with a halo; the grid tutorial played once. */
    var defiIntroSeen: Boolean
        get() = prefs.getBoolean("defiIntroSeen", false)
        set(value) { prefs.edit().putBoolean("defiIntroSeen", value).apply() }
    var gridTutorialSeen: Boolean
        get() = prefs.getBoolean("gridTutorialSeen", false)
        set(value) { prefs.edit().putBoolean("gridTutorialSeen", value).apply() }
    /** A Grille or Phrase in progress: "day|startedAtMs|hints|found,found…", so leaving does not restart the clock. */
    fun loadDefiRun(kind: com.poupoutch.cnsnn.core.DefiKind, day: String, catchUp: Boolean = false): DefiRun {
        val parts = prefs.getString(defiRunKey(kind, catchUp), null)?.split("|")
        if (parts != null && parts.size >= 4 && parts[0] == day) {
            return DefiRun(day, parts[1].toLongOrNull() ?: System.currentTimeMillis(), parts[2].toIntOrNull() ?: 0,
                parts[3].split(",").mapNotNull { it.toIntOrNull() }, parts.getOrNull(4)?.toIntOrNull()?.takeIf { it >= 0 }, catchUp)
        }
        return DefiRun(day, System.currentTimeMillis(), catchUp = catchUp).also { saveDefiRun(kind, it) }
    }
    /** Grilles en illimité: the grid in progress (its seed in `day`), so leaving brings the same grid back; else a new one. */
    fun loadEndlessRun(): DefiRun {
        val parts = prefs.getString(ENDLESS_RUN, null)?.split("|")
        if (parts != null && parts.size >= 4 && parts[0].toULongOrNull() != null) {
            return DefiRun(parts[0], parts[1].toLongOrNull() ?: System.currentTimeMillis(), parts[2].toIntOrNull() ?: 0,
                parts[3].split(",").mapNotNull { it.toIntOrNull() })
        }
        return DefiRun(kotlin.random.Random.nextLong().toULong().toString(), System.currentTimeMillis()).also { saveEndlessRun(it) }
    }
    fun saveEndlessRun(run: DefiRun) {
        prefs.edit().putString(ENDLESS_RUN, "${run.day}|${run.startedAt}|${run.hints}|${run.found.joinToString(",")}").apply()
    }
    /** Finished: the next unlimited grid will be a new one. */
    fun clearEndlessRun() { prefs.edit().remove(ENDLESS_RUN).apply() }
    /** How many unlimited grids this phone has finished (practice only: kept on the phone, never sent). */
    var endlessGrids: Int
        get() = prefs.getInt("endlessGrids", 0)
        set(value) { prefs.edit().putInt("endlessGrids", value).apply() }
    /** A catch-up run has its own key: it never replaces today's run in progress. */
    private fun defiRunKey(kind: com.poupoutch.cnsnn.core.DefiKind, catchUp: Boolean) = "defiRun.${kind.key}" + if (catchUp) ".rattrapage" else ""
    fun saveDefiRun(kind: com.poupoutch.cnsnn.core.DefiKind, run: DefiRun) {
        prefs.edit().putString(defiRunKey(kind, run.catchUp), "${run.day}|${run.startedAt}|${run.hints}|${run.found.joinToString(",")}" + (run.words?.let { "|$it" } ?: "")).apply()
    }
    /** Players this phone chose to hide from the leaderboards. */
    /** Challenges by link whose joiner was added to the friends (so it is done once). */
    fun befriended(uid: String): Set<String> = prefs.getStringSet("challenge.befriended.$uid", emptySet())!!.toSet()
    fun setBefriended(uid: String, ids: Set<String>) { prefs.edit().putStringSet("challenge.befriended.$uid", ids).apply() }

    /** Sprint: the clock (ms) at each word of this phone's record game, for the ghost on the bar. */
    var sprintGhost: List<Int>
        get() = prefs.getString("sprint.ghost", null)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: emptyList()
        set(value) { prefs.edit().putString("sprint.ghost", value.joinToString(",")).apply() }

    var hiddenPlayers: Set<String>
        get() = prefs.getStringSet("hiddenPlayers", emptySet())!!.toSet()
        set(value) { prefs.edit().putStringSet("hiddenPlayers", value).apply() }

    /** The first-launch tutorial was seen (or skipped). */
    var tutorialSeen: Boolean
        get() = prefs.getBoolean("tutorial.seen", false)
        set(value) { prefs.edit().putBoolean("tutorial.seen", value).apply() }

    /** The crowns of the home page, kept so they show at once. */
    var champions: Champions?
        get() = Champions.decode(prefs.getString("champions", null))
        set(value) { prefs.edit().putString("champions", value?.encode()).apply() }

    /** The home TOURNOI card's last line ("week|1|line"), shown at launch until the tournament is read. */
    var tournamentCardLine: String
        get() = prefs.getString("tournament.cardLine", "") ?: ""
        set(value) { prefs.edit().putString("tournament.cardLine", value).apply() }

    var remindersEnabled: Boolean
        get() = prefs.getBoolean("reminders.enabled", false)
        set(value) { prefs.edit().putBoolean("reminders.enabled", value).apply() }
    /** Minutes after midnight, 12:00 by default. */
    var reminderMinutes: Int
        get() = prefs.getInt("reminders.minutes", Reminders.DEFAULT_MINUTES)
        set(value) { prefs.edit().putInt("reminders.minutes", value).apply() }
    /** The 12h reminder was offered once after a found daily word (accepted or not): never again. */
    var reminderOffered: Boolean
        get() = prefs.getBoolean("reminders.offered", false)
        set(value) { prefs.edit().putBoolean("reminders.offered", value).apply() }
    /**
     * The automatic pseudo ("Joueur4821") the choice of a pseudo was last offered to, on a first result
     * (see PseudoOfferOnResult): a new account, with a new automatic pseudo, is offered again.
     */
    var pseudoOfferedTo: String?
        get() = prefs.getString("pseudo.offeredTo", null)
        set(value) { prefs.edit().putString("pseudo.offeredTo", value).apply() }
    /** Offered once to every player without the reminder, new ones and those from before 1.2. */
    val reminderOfferDue: Boolean get() = !remindersEnabled && !reminderOffered

    /** The app version (versionName) for which Google Play's rating prompt was last asked: once per version. */
    var reviewAskedVersion: String?
        get() = prefs.getString("review.askedVersion", null)
        set(value) { prefs.edit().putString("review.askedVersion", value).apply() }

    // 1.7.2: `meta/app` as last read, the last soft update offered, the messages shown, the version written on the profile.
    var appConfig: com.poupoutch.cnsnn.core.AppConfig?
        get() = prefs.getString("appConfig", null)?.let { runCatching { ProgressJson.decodeFromString(com.poupoutch.cnsnn.core.AppConfig.serializer(), it) }.getOrNull() }
        set(value) { prefs.edit().putString("appConfig", value?.let { ProgressJson.encodeToString(com.poupoutch.cnsnn.core.AppConfig.serializer(), it) }).apply() }
    /** 1.7.2 news (Duel, Grilles en illimité): true while this phone, which played before 1.7.2, has not seen them; null before. */
    var whatsNew172: Boolean?
        get() = if (prefs.contains("whatsNew.1.7.2")) prefs.getBoolean("whatsNew.1.7.2", false) else null
        set(value) { if (value == null) prefs.edit().remove("whatsNew.1.7.2").apply() else prefs.edit().putBoolean("whatsNew.1.7.2", value).apply() }
    var updateSeen: String?
        get() = prefs.getString("update.seen", null)
        set(value) { prefs.edit().putString("update.seen", value).apply() }
    var messagesSeen: Set<String>
        get() = prefs.getStringSet("messages.seen", null)?.toSet() ?: emptySet()
        set(value) { prefs.edit().putStringSet("messages.seen", value).apply() }
    var appVersionSent: String?
        get() = prefs.getString("appVersion.sent", null)
        set(value) { prefs.edit().putString("appVersion.sent", value).apply() }

    var glance: Glance?
        get() = Glance.fromJson(prefs.getString("glance", null))
        set(value) { prefs.edit().putString("glance", value?.toJson()).apply() }

    /**
     * Approved community cards kept on the phone with the catalogue version (`meta/cards`, in ms,
     * 0 when the server has none yet) and the download time, so they are fetched again only when they changed.
     */
    val cachedCards: List<Card>?
        get() = prefs.getString("cards", null)?.let { json -> runCatching { ProgressJson.decodeFromString(ListSerializer(Card.serializer()), json) }.getOrNull() }
    val cardsVersion: Long get() = prefs.getLong("cards.version", -1)
    val cardsFetchedAt: Long get() = prefs.getLong("cards.fetchedAt", 0)
    /** The last time the catalogue version was checked: at most every 12 hours (see AppViewModel.refreshCards). */
    var cardsCheckedAt: Long
        get() = prefs.getLong("cards.checkedAt", 0)
        set(value) { prefs.edit().putLong("cards.checkedAt", value).apply() }
    fun storeCards(cards: List<Card>, version: Long, fetchedAt: Long) {
        prefs.edit().putString("cards", ProgressJson.encodeToString(ListSerializer(Card.serializer()), cards))
            .putLong("cards.version", version).putLong("cards.fetchedAt", fetchedAt).apply()
    }

    // ---- Sprint, Survie and Double sens

    /** The game in progress of a mode, saved after every move (never synced: only finished games become records). */
    fun loadRun(mode: PlayMode): ModeRun? =
        prefs.getString("run.${mode.key}", null)?.let { json -> runCatching { ProgressJson.decodeFromString(ModeRun.serializer(), json) }.getOrNull() }
    fun saveRun(run: ModeRun) { prefs.edit().putString("run.${run.mode}", ProgressJson.encodeToString(ModeRun.serializer(), run)).apply() }
    fun clearRun(mode: PlayMode) { prefs.edit().remove("run.${mode.key}").apply() }
    fun clearRuns() {
        PlayMode.entries.forEach(::clearRun)
        clearDefiRuns()
    }
    /** A Grille or Phrase started by one player never goes on under another (Yasin, 5 and 7 Dec). */
    fun clearDefiRuns() {
        com.poupoutch.cnsnn.core.DefiKind.entries.forEach { prefs.edit().remove("defiRun.${it.key}").remove("defiRun.${it.key}.rattrapage").apply() }
        clearEndlessRun()
    }

    /** An unfinished friend challenge: "index,found,skips,errors", the play time and when it was saved. */
    fun loadChallengeRun(id: String): Triple<String, Long, Long>? {
        val game = prefs.getString("challenge.$id", null) ?: return null
        return Triple(game, prefs.getLong("challenge.$id.elapsed", 0), prefs.getLong("challenge.$id.savedAt", 0))
    }
    fun saveChallengeRun(id: String, game: String, elapsedMs: Long, savedAt: Long = System.currentTimeMillis()) {
        prefs.edit().putString("challenge.$id", game).putLong("challenge.$id.elapsed", elapsedMs).putLong("challenge.$id.savedAt", savedAt).apply()
    }
    fun clearChallengeRun(id: String) {
        prefs.edit().remove("challenge.$id").remove("challenge.$id.elapsed").remove("challenge.$id.savedAt").apply()
    }

    /** The challenges list kept on this phone, per player, and when it was last read whole. */
    fun loadChallenges(uid: String): Pair<List<Challenge>, Long>? {
        val json = prefs.getString("challenges.cache.$uid", null) ?: return null
        val list = runCatching { ProgressJson.decodeFromString(ListSerializer(Challenge.serializer()), json) }.getOrNull() ?: return null
        return list to prefs.getLong("challenges.cache.$uid.full", 0)
    }
    fun saveChallenges(uid: String, list: List<Challenge>, fullAtMs: Long) {
        prefs.edit().putString("challenges.cache.$uid", ProgressJson.encodeToString(ListSerializer(Challenge.serializer()), list))
            .putLong("challenges.cache.$uid.full", fullAtMs).apply()
    }
    fun clearChallenges(uid: String) { prefs.edit().remove("challenges.cache.$uid").remove("challenges.cache.$uid.full").apply() }
    /** The player's last live duels (core DuelLog), so only the new ones are read. */
    fun loadDuels(uid: String): List<LiveDuel> = prefs.getString("duels.cache.$uid", null)?.let { json ->
        runCatching { ProgressJson.decodeFromString(ListSerializer(LiveDuel.serializer()), json) }.getOrNull() } ?: emptyList()
    fun saveDuels(uid: String, list: List<LiveDuel>) {
        prefs.edit().putString("duels.cache.$uid", ProgressJson.encodeToString(ListSerializer(LiveDuel.serializer()), list)).apply()
    }
    /** Duels a 48-hour rematch was already sent for (one each). */
    fun revenged(uid: String): Set<String> = prefs.getStringSet("duels.revenged.$uid", emptySet())!!.toSet()
    fun setRevenged(uid: String, ids: Set<String>) { prefs.edit().putStringSet("duels.revenged.$uid", ids).apply() }
    fun clearDuels(uid: String) { prefs.edit().remove("duels.cache.$uid").remove("duels.revenged.$uid").apply() }
    /** When the app last read the challenges itself: the background check then has nothing new to find. */
    var challengesReadAt: Long
        get() = prefs.getLong("challenges.readAt", 0)
        set(value) { prefs.edit().putLong("challenges.readAt", value).apply() }

    /** Challenge notifications already shown (or seen in the app), newest last, at most 300. */
    val seenChallengeAlerts: Set<String> get() = prefs.getString("challenge.alerts.seen", "")!!.split("\n").filter { it.isNotEmpty() }.toSet()
    fun rememberChallengeAlerts(keys: List<String>) {
        val list = prefs.getString("challenge.alerts.seen", "")!!.split("\n").filter { it.isNotEmpty() }
        val fresh = keys.filter { it !in list }
        if (fresh.isEmpty()) return
        prefs.edit().putString("challenge.alerts.seen", (list + fresh).takeLast(300).joinToString("\n")).apply()
    }
    /** Set while the player has friends or challenges: nobody to hear from means no background work. */
    var challengeWatch: Boolean
        get() = prefs.getBoolean("challenge.watch", false)
        set(value) { prefs.edit().putBoolean("challenge.watch", value).apply() }

    /** Cards (Sprint, Survie) or duos (Double sens) played lately, so a new game draws other ones. */
    fun recent(mode: PlayMode): List<String> =
        prefs.getString(recentKey(mode), null)?.let { json -> runCatching { ProgressJson.decodeFromString(ListSerializer(String.serializer()), json) }.getOrNull() } ?: emptyList()
    fun remember(ids: List<String>, mode: PlayMode) {
        val limit = if (mode == PlayMode.DUO) 100 else SeenCards.LIMIT
        val list = (recent(mode).filter { it !in ids } + ids).takeLast(limit)
        prefs.edit().putString(recentKey(mode), ProgressJson.encodeToString(ListSerializer(String.serializer()), list)).apply()
    }
    private fun recentKey(mode: PlayMode) = "recent." + if (mode == PlayMode.DUO) "duo" else "cards"

    /** One id per installation: each device counts its own games, so merging never adds a game twice. */
    val deviceID: String
        get() = prefs.getString("deviceID", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("deviceID", it).apply() }
}

/** A Sprint, Survie or Double sens game in progress, with its game time and the wall clock when saved. */
@Serializable
data class ModeRun(
    val mode: String,
    val sprint: SprintGame? = null,
    val survival: SurvivalGame? = null,
    val duo: DuoGame? = null,
    val elapsedMs: Int,
    val savedAt: Long,
) {
    val finished: Boolean get() = sprint?.finished ?: survival?.finished ?: duo?.finished ?: true
    /** The game time once reopened: the Sprint and Double sens clocks never stop, time away included. */
    fun resumedElapsedMs(now: Long = System.currentTimeMillis()): Int = elapsedMs + maxOf(0L, now - savedAt).coerceAtMost(Int.MAX_VALUE.toLong() / 2).toInt()
}

/** A Grille or Phrase in progress (see LocalStore.loadDefiRun). */
/** [words]: Phrase only, the words shown in full (null in a run saved before 5 Dec: one per word hint). */
/** [catchUp]: a missed day of the week played later, 5 minutes more on the clock from the start (like the Mot du jour). */
data class DefiRun(val day: String, val startedAt: Long, val hints: Int = 0, val found: List<Int> = emptyList(), val words: Int? = null,
                   val catchUp: Boolean = false) {
    fun elapsedMs(now: Long = System.currentTimeMillis()): Int = (now - startedAt).coerceIn(0L, Int.MAX_VALUE.toLong() / 2).toInt()
    /** The time counted: the clock plus 20 s per hint. */
    fun totalMs(now: Long = System.currentTimeMillis()): Int =
        minOf(elapsedMs(now) + hints * com.poupoutch.cnsnn.core.DefiSchedule.HINT_MS + (if (catchUp) com.poupoutch.cnsnn.core.DailyScore.CATCH_UP_PENALTY_MS else 0),
            com.poupoutch.cnsnn.core.DefiSchedule.MAX_MS)
}
