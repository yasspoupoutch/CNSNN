package com.poupoutch.cnsnn.state

import com.poupoutch.cnsnn.data.cloudCatching

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.poupoutch.cnsnn.core.Attempt
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.CardPicker
import com.poupoutch.cnsnn.core.Challenge
import com.poupoutch.cnsnn.core.ChallengeGame
import com.poupoutch.cnsnn.core.ChallengeRules
import com.poupoutch.cnsnn.core.ChallengeTally
import com.poupoutch.cnsnn.core.ModeRandom
import com.poupoutch.cnsnn.core.CommunityRules
import com.poupoutch.cnsnn.core.DailyPool
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.DefiDay
import com.poupoutch.cnsnn.core.DefiKind
import com.poupoutch.cnsnn.core.DefiResult
import com.poupoutch.cnsnn.core.DefiSchedule
import com.poupoutch.cnsnn.core.ExtraCards
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.Glance
import com.poupoutch.cnsnn.core.LeaderboardEntry
import com.poupoutch.cnsnn.core.ModeCatalogue
import com.poupoutch.cnsnn.core.NameFilter
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.SeenCards
import com.poupoutch.cnsnn.core.Progress
import com.poupoutch.cnsnn.core.recordingMode
import com.poupoutch.cnsnn.core.hasPlayedAFirstGame
import com.poupoutch.cnsnn.core.SecretDaily
import com.poupoutch.cnsnn.core.SeedCards
import com.poupoutch.cnsnn.core.Submission
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.core.CatchUp
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.data.CloudHealth
import com.poupoutch.cnsnn.data.Diagnostics
import com.poupoutch.cnsnn.data.CloudProfile
import com.poupoutch.cnsnn.data.CloudRepository
import com.poupoutch.cnsnn.data.LocalStore
import com.poupoutch.cnsnn.data.fallbackName
import com.poupoutch.cnsnn.reminders.ChallengeWatch
import com.poupoutch.cnsnn.reminders.Reminders
import com.poupoutch.cnsnn.widget.DailyWidget
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/** The player's state for the whole app, the Android twin of the iPhone's AppState. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val local = LocalStore(app)
    val cloud = CloudRepository()

    var progress by mutableStateOf(Progress()); private set
    var cards by mutableStateOf(SeedCards.all + ExtraCards.all); private set
    var error by mutableStateOf<String?>(null)
    var isBusy by mutableStateOf(false); private set
    var uid by mutableStateOf<String?>(null); private set
    var isAnonymous by mutableStateOf(true); private set
    var email by mutableStateOf<String?>(null); private set
    var isAdmin by mutableStateOf(false); private set
    /** A moderator suspended this account: no ranked daily, proposals or reports. */
    var isSuspended by mutableStateOf(false); private set
    /** Official totals from the leaderboard, when signed in. */
    var official by mutableStateOf<LeaderboardEntry?>(null); private set
    /** True while a returning player's profile is fetched at launch: onboarding stays hidden meanwhile. */
    var isRestoring by mutableStateOf(false); private set
    var avatar by mutableStateOf(local.avatar.also { cloud.avatar = it }); private set
    /** The sign chosen in Profil (AvatarSign), null for the pseudo's initial. */
    var sign by mutableStateOf(local.sign.also { cloud.sign = it }); private set
    var hiddenPlayers by mutableStateOf(local.hiddenPlayers); private set
    /** Friend challenges sent and received (see core Challenge.kt). */
    var challenges by mutableStateOf<List<Challenge>>(emptyList()); private set
    /** Asks Profil to open "Proposer un mot" (from the daily result). */
    var proposeRequest by mutableStateOf(0)
    /** "Choisir mon pseudo" on the home screen: Profil opens the pseudo box. */
    var renameRequest by mutableStateOf(0)
    /** Asks the home page to open the challenge sheet (from the daily result). */
    var challengeRequest by mutableStateOf(0)
    /** The code of a challenge link the app was opened with, waiting for the challenge sheet to join it. */
    var inviteCode by mutableStateOf<String?>(null)
    /** The friend code of a friend link (…/a/CODE) the app was opened with, added once signed in. */
    var friendInviteCode by mutableStateOf<String?>(null)
    /** What came of that friend link, shown once. */
    var friendInviteResult by mutableStateOf<String?>(null)
    /** Asks the shell to show the leaderboard (from the home page). */
    var leaderboardRequest by mutableStateOf(0)
    /** Shows the first-launch tutorial again (Profil). */
    var tutorialRequest by mutableStateOf(0)
    /** Admin, Profil: shows the weekly result (last week's, or an example) on the home page. */
    var weeklyResultPreview by mutableStateOf(0)
    /** This week's daily words, Monday to Sunday: found, lost, to catch up, today, coming. */
    fun dailyWeek(now: Instant = Instant.now()): List<CatchUp.Day> = CatchUp.week(DailySchedule.key(now), dailyResults(), now)
    /** The week's daily words before today: played on time, caught up, or still to catch up. */
    fun catchUpDays(now: Instant = Instant.now()): List<CatchUp.Day> = CatchUp.days(DailySchedule.key(now), dailyResults(), now)
    /** Day to found, for every daily word played on this account. */
    private fun dailyResults(): Map<String, Boolean> =
        progress.attempts.mapNotNull { a -> a.dailyKey?.let { it to a.correct } }.reversed().toMap()
    /** Set by a found daily word while the 12h reminder was never offered; offered once back on the home page. */
    var reminderPending by mutableStateOf(false)
    /** One question per launch at most (reminder, ad measurement or rating): two in a row after the Mot du jour
     *  was too much (Yasin 15 Dec, build 60). The next one waits for another launch. */
    var askedThisLaunch by mutableStateOf(false)
    /** The pseudo window showed on a game's result: nothing else is asked back on the home page. */
    var pseudoJustOffered = false
    /** A found daily word asks for Google Play's rating prompt once back on the home page (see ReviewPrompt). */
    var reviewPending by mutableStateOf(false)

    private var scope: String? = local.activeScope
    private var savingAllowed = true
    private var cloudSave: Job? = null
    private var lastSync = 0L

    init {
        val saved = local.load(scope)
        if (saved == null) { savingAllowed = false; error = "La sauvegarde locale est illisible. Elle n’a pas été écrasée." }
        else progress = saved
        local.cachedCards?.let { cards = withCommunity(it) }
        isRestoring = progress.username.isEmpty() && cloud.hasCurrentUser
        com.poupoutch.cnsnn.ui.VowelTheme.chosen = com.poupoutch.cnsnn.core.VowelColor.of(local.vowelColor)
        if (saved != null) finishInterruptedSprint()
        // 1.7.1 progression: taken once, at the first launch of a version that has it (a phone that had played keeps every mode).
        if (local.progressionVeteran == null && !com.poupoutch.cnsnn.ui.isTesting()) local.progressionVeteran = progress.hasPlayedAFirstGame
        // 1.7.2 news (Duel, Grilles en illimité): taken once, at the first launch of 1.7.2; only a phone that had played.
        if (local.whatsNew172 == null && !com.poupoutch.cnsnn.ui.isTesting()) local.whatsNew172 = progress.hasPlayedAFirstGame
        viewModelScope.launch { connect() }
    }

    // ---- Progression (1.7.1, notes/modes-a-debloquer; iPhone: AppState's Progression extension)

    /** This phone had already played before 1.7.1. Interface tests play as such a player unless [testNewPlayer]. */
    val veteranHere: Boolean get() = if (com.poupoutch.cnsnn.ui.isTesting()) !testNewPlayer else local.progressionVeteran == true
    val wordsFound: Int get() = com.poupoutch.cnsnn.core.Progression.wordsFound(progress)
    fun isOpen(item: com.poupoutch.cnsnn.core.Unlockable): Boolean = com.poupoutch.cnsnn.core.Progression.isOpen(item, progress, veteranHere)
    fun wordsLeft(item: com.poupoutch.cnsnn.core.Unlockable): Int = com.poupoutch.cnsnn.core.Progression.wordsLeft(item, progress, veteranHere)
    /** Modes opened during this launch (their card says "NOUVEAU" until played), by Unlockable key. */
    var freshlyOpened by mutableStateOf(setOf<String>())
    /** 1.7.1 (Yasin, build 59): modes opened and celebrated inside a Classique game; the way home leaves them out. */
    var unlockedInGame = setOf<String>()
    /** Taken when a game opens (once per trip; the tutorial's words are not saved), compared on the way back. */
    var progressionBefore: Pair<Set<String>, Int>? = null
    /** The moments to show on the home page, first one on screen. */
    var moments by mutableStateOf(listOf<com.poupoutch.cnsnn.core.Progression.Moment>())
    /** Back on the home page: what opened or was reached during the trip becomes moments. */
    fun collectMoments() {
        // A new badge of the Mots du jour found (Bronze I on the first one): full screen, before the rest.
        val level = com.poupoutch.cnsnn.core.DailyBadge.level(progress.dailyWins)
        val seen = local.dailyBadgeSeen
        if (seen >= 0 && level > seen) {
            local.dailyBadgeSeen = level
            if (!com.poupoutch.cnsnn.ui.isTesting()) moments = moments + com.poupoutch.cnsnn.core.Progression.Moment.DailyBadge(level)
        }
        val before = progressionBefore ?: run { unlockedInGame = emptySet(); return }
        progressionBefore = null
        val inGame = unlockedInGame
        unlockedInGame = emptySet()
        val found = progressionMoments(before).filterNot { it is com.poupoutch.cnsnn.core.Progression.Moment.Unlocked && it.item.key in inGame }
            // 1.7.2: 10 words is the moment Sprint and Grilles open (celebrated on its own, often in the game): no second window.
            .filterNot { it is com.poupoutch.cnsnn.core.Progression.Moment.Milestone && it.words <= 10 }
        if (found.isEmpty()) return
        for (m in found) if (m is com.poupoutch.cnsnn.core.Progression.Moment.Unlocked) freshlyOpened = freshlyOpened + com.poupoutch.cnsnn.core.Progression.opened(m.item)
        moments = moments + found
    }
    /** 1.7.2: the player's latest words found (Mot du jour, Classique), in consonants, for the milestone moment. */
    fun recentFoundConsonants(limit: Int = 32): List<String> = progress.attempts.asReversed().asSequence()
        .filter { it.correct }
        .mapNotNull { card(it.cardID)?.wordFull?.takeIf { w -> w.isNotEmpty() } }
        .map { com.poupoutch.cnsnn.core.WordEngine.consonants(it) }
        .filter { it.length in 2..8 }
        .distinct().take(limit).toList()
    /** What is open and reached now, taken when a game opens: what differs when it closes is celebrated. */
    fun progressionSnapshot(): Pair<Set<String>, Int> = com.poupoutch.cnsnn.core.Progression.initialSeen(progress, veteranHere)
    fun progressionMoments(since: Pair<Set<String>, Int>): List<com.poupoutch.cnsnn.core.Progression.Moment> =
        com.poupoutch.cnsnn.core.Progression.pending(progress, veteranHere, since.first, since.second)

    val streak: Int get() = official?.currentStreak() ?: progress.streak()

    // ---- Saving

    /** Saves on the phone at once, then online shortly after (grouping quick successive changes). */
    fun update(change: (Progress) -> Progress) { progress = change(progress); persist() }
    private fun persist() {
        if (!savingAllowed) return
        local.save(progress, scope)
        scheduleCloudSave()
        refreshGlance()
    }
    fun refreshGlance(force: Boolean = false) {
        val glance = Glance.of(progress, streak)
        if (force || glance != local.glance) {
            local.glance = glance
            DailyWidget.refresh(getApplication())
            Reminders.schedule(getApplication())
        }
    }
    private fun scheduleCloudSave() {
        val user = uid ?: return
        cloudSave?.cancel()
        cloudSave = viewModelScope.launch {
            delay(1500)
            if (uid == user) runCatching { saveOnline(user) }
        }
    }
    /**
     * Merges this phone's copy into the online one (a transaction: another device's games are never
     * overwritten), then takes back what the other devices added. Offline it fails and changes nothing.
     */
    private suspend fun saveOnline(user: String) {
        val saved = cloud.saveCloudProgress(progress, user)
        if (uid != user) return
        val merged = progress.merged(saved)
        if (merged != progress) {
            progress = merged
            if (savingAllowed) local.save(progress, scope)
            refreshGlance()
        }
    }
    /** Brings the online copy and this phone together, so a reinstall or a second device finds everything. */
    private suspend fun syncProgress() {
        val user = uid ?: return
        lastSync = System.currentTimeMillis()
        try {
            cloud.cloudProgress(user)?.let { remote ->
                val merged = progress.merged(remote)
                progress = merged.copy(username = progress.username.ifEmpty { remote.username })
                if (savingAllowed) local.save(progress, scope)
                refreshGlance()
            }
            cloudSave?.cancel()
            saveOnline(user)
        } catch (_: Exception) { /* Offline: the next change, launch or return to the app syncs again. */ }
    }
    /**
     * Back in the app: anything played on another device is synced again after a while (changes made
     * here are saved at once), and a launch refused by a full server tries again once the quota is back.
     */
    fun onForeground() {
        if (uid == null) {
            if (progress.username.isNotEmpty() && !isServerFull && !isBusy) viewModelScope.launch { connect() }
            return
        }
        if (System.currentTimeMillis() - lastSync < 600_000) return
        viewModelScope.launch { syncProgress() }
    }

    // ---- Session

    fun chooseAvatar(index: Int) { avatar = index; local.avatar = index; cloud.avatar = index }
    fun chooseSign(id: String?) { sign = id; local.sign = id; cloud.sign = id }
    /** The vowels' colour (1.7), once unlocked by the Défi du jour. */
    fun chooseVowelColor(color: com.poupoutch.cnsnn.core.VowelColor) {
        if (!com.poupoutch.cnsnn.core.VowelColor.unlocked(color, com.poupoutch.cnsnn.core.DefiProgress.completedDays(progress))) return
        local.vowelColor = color.key
        com.poupoutch.cnsnn.ui.VowelTheme.chosen = color
    }
    /** A new sign in Profil: published like the colour. */
    fun pickSign(id: String?) { chooseSign(id); pickAvatar(avatar) }
    private var avatarSync: Job? = null
    /** A new colour in Profil: onto the public lines once the player stops tapping (a few small writes, no read). */
    fun pickAvatar(index: Int) {
        chooseAvatar(index)
        avatarSync?.cancel()
        val user = uid ?: return
        if (isServerFull) return
        avatarSync = viewModelScope.launch { delay(2000); cloud.setAvatar(user, avatar, sign) }
    }
    /**
     * The colour of a player's avatar: the one chosen in Profil (mine at once, the others' as published with
     * their lines), or one drawn from the id for a player whose app does not publish it yet.
     */
    fun avatarOf(player: String, published: Int? = null): Int {
        if (player == uid) return avatar
        published?.let { return it }
        knownAvatars[player]?.let { return it }
        return player.sumOf { it.code }
    }
    /** The sign in a player's avatar (null: the initial), like [avatarOf]. A line with a colour and no sign means the initial. */
    fun signOf(player: String, color: Int? = null, published: String? = null): String? {
        if (player == uid) return sign
        if (player == com.poupoutch.cnsnn.core.YoyoBot.UID) return com.poupoutch.cnsnn.core.YoyoBot.SIGN
        if (color != null) return published
        return knownLooks[player]?.second
    }
    private val knownAvatars: Map<String, Int> get() = knownLooks.mapValues { it.value.first }
    /** The colours and signs read with the rankings already on this phone (no extra read), for challenges and duels. */
    private val knownLooks: Map<String, Pair<Int, String?>> get() {
        val looks = mutableMapOf<String, Pair<Int, String?>>()
        (rankings.fastest + rankings.players).forEach { e -> e.avatar?.let { looks[e.uid] = it to e.sign } }
        rankings.today.forEach { r -> r.avatar?.let { looks[r.uid] = it to r.sign } }
        rankings.sprint.forEach { r -> r.avatar?.let { looks[r.uid] = it to r.sign } }
        rankings.friends.forEach { f -> f.avatar?.let { looks[f.uid] = it to f.sign } }
        return looks
    }

    /**
     * First launch: no question, the player plays at once under an automatic pseudo ("Joueur4821"),
     * which they can change in Profil (the community rules are accepted then).
     */
    fun start() = viewModelScope.launch {
        if (isBusy) return@launch
        isBusy = true
        var name = NameFilter.automatic()
        testPseudo?.let { chosen ->
            name = chosen
            progress = progress.copy(rulesVersion = maxOf(progress.rulesVersion ?: 0, CommunityRules.VERSION))
        }
        try {
            activate(cloud.bootstrap(name, progress.rulesVersion), preservingGuest = true)
        } catch (e: Exception) {
            // Offline, or the free quota used up for today: play as a guest, the account is made at the next launch.
            note(e); update { it.copy(username = name) }; return@launch
        } finally { isBusy = false }
        refreshAll()
    }
    private suspend fun connect() {
        try {
            if (progress.username.isEmpty() && !cloud.hasCurrentUser) return
            isBusy = true
            try {
                activate(cloud.bootstrap(progress.username.ifEmpty { fallbackName() }), preservingGuest = true)
            } catch (e: Exception) {
                if (e is CloudError && e.kind == CloudError.Kind.DELETION_PENDING) { resumeDeletion(); return }
                // Offline launches stay quiet: Classique works and the home screen says it is offline.
                note(e)
                val code = CloudError.code(e)
                if (code !in listOf(CloudError.Code.NETWORK, CloudError.Code.UNAVAILABLE, CloudError.Code.SERVER_FULL) && e !is CloudError) error = CloudError.message(e)
                return
            } finally { isBusy = false }
            refreshAll()
        } finally { isRestoring = false }
    }
    /** Everything that follows a successful sign-in. */
    suspend fun refreshAll() {
        syncProgress()
        refreshCards()
        finishPendingDaily()
        refreshOfficial()
        refreshChallenges()
        isAdmin = cloudCatching { cloud.isAdmin() }.getOrDefault(false)
        uid?.let { user -> isSuspended = cloudCatching { cloud.isSuspended(user) }.getOrDefault(isSuspended) }
        sendUsage()
    }
    fun refreshModeration() = viewModelScope.launch {
        isAdmin = cloudCatching { cloud.isAdmin() }.getOrDefault(isAdmin)
        uid?.let { user -> isSuspended = cloudCatching { cloud.isSuspended(user) }.getOrDefault(isSuspended) }
    }

    private fun activate(profile: CloudProfile, preservingGuest: Boolean) {
        if (uid != profile.uid) {
            val restored = local.load(profile.uid) ?: throw IllegalStateException("La sauvegarde locale est illisible.")
            if (restored.username.isNotEmpty()) progress = if (preservingGuest) restored.merged(progress) else restored
            else if (!preservingGuest) progress = Progress()
            scope = profile.uid; local.activeScope = profile.uid
        }
        uid = profile.uid; isAnonymous = profile.anonymous; email = profile.email
        val accepted = listOfNotNull(progress.rulesVersion, profile.rulesVersion).maxOrNull()
        progress = progress.copy(username = profile.username, rulesVersion = accepted)
        persist()
        // Accepted on this phone (offline, or before the profile kept it): record it on the profile too.
        if (accepted != null && (profile.rulesVersion ?: 0) < accepted) {
            viewModelScope.launch { cloudCatching { cloud.acceptRules(profile.uid, accepted) } }
        }
    }

    /** The player accepted the current community rules (existing players, after an update). */
    fun acceptRules() {
        update { it.copy(rulesVersion = CommunityRules.VERSION) }
        val user = uid ?: return
        viewModelScope.launch { cloudCatching { cloud.acceptRules(user, CommunityRules.VERSION) } }
    }
    fun signOut() {
        persist(); cloudSave?.cancel()
        cloud.signOut()
        resetToGuest()
    }
    private fun resetToGuest() {
        uid = null; isAnonymous = true; email = null; isAdmin = false; isSuspended = false; official = null; challenges = emptyList()
        challengesReadAt = 0L; rankings = Rankings()
        friendRequestsIn = emptyList(); friendRequestsSent = emptyList()
        ChallengeWatch.setActive(getApplication(), false)
        progress = Progress(); cards = SeedCards.all + ExtraCards.all
        local.clearRuns()
        scope = null; local.activeScope = null; persist()
    }

    // ---- Accounts

    /** Saves the guest as a permanent account (same UID, nothing moves). */
    suspend fun createAccount(email: String, password: String) {
        activate(cloud.createPermanentAccount(email, password), preservingGuest = true)
        refreshAll()
    }
    /** Switches to an existing account. Practice games on this phone join it; official results stay with their profile. */
    suspend fun signIn(email: String, password: String) {
        val guestPractice = progress.copy(attempts = progress.attempts.filter { it.mode == GameMode.CLASSIC },
            dailyStarted = emptyMap(), dailyStartedAt = emptyMap(), submissions = emptyList(),
            // The guest's Grille and Phrase du jour stay with the guest, on the ranking under its name (Yasin, 6 Dec).
            defi = null)
        persist()
        val profile = try { cloud.signIn(email, password) } catch (e: CloudError) {
            if (e.kind == CloudError.Kind.DELETION_PENDING) { resumeDeletion(); return } else throw e
        }
        activate(profile, preservingGuest = false)
        // The guest's unfinished Grille or Phrase does not go on under the account (Yasin, 7 Dec).
        local.clearDefiRuns()
        progress = progress.merged(guestPractice).copy(username = profile.username)
        persist()
        refreshAll()
        // The colour chosen on the account's other phone, published with its totals.
        official?.let { entry -> entry.avatar?.let { chooseAvatar(it); chooseSign(entry.sign) } }
    }
    /** Deletes the account and everything stored for it, online and on this phone. */
    suspend fun deleteAccount(password: String?) {
        val user = uid ?: return
        cloudSave?.cancel()
        cloud.deleteAccount(user, password)
        local.erase(user); local.erase(null); local.clearChallenges(user); local.clearDuels(user)
        chooseAvatar(0); chooseSign(null)
        resetToGuest()
    }

    /**
     * Finishes a deletion that was cut off halfway (the profile is gone, the tombstone is there): at
     * launch, or when the player signs in again. Nothing is brought back.
     */
    suspend fun resumeDeletion() {
        val user = cloud.currentUid ?: return
        try {
            cloud.deleteAccount(user, null)
            error = "La suppression de votre compte est terminée."
        } catch (e: Exception) { Diagnostics.report(e);
            if (CloudError.code(e) != CloudError.Code.RECENT_LOGIN) {
                // Offline: still signed in, so the next launch tries again.
                error = "La suppression de votre compte n’est pas terminée. Elle reprendra au prochain lancement avec du réseau."
                return
            }
            // The data is gone; only the sign-in remains, and Firebase wants a fresh password for it.
            cloud.signOut()
            error = "Vos données sont supprimées. Reconnectez-vous une fois avec votre email pour supprimer aussi le compte."
        }
        local.erase(user); local.clearChallenges(user); local.clearDuels(user)
        resetToGuest()
    }

    // ---- Profile and catalogue

    fun rename(name: String) = viewModelScope.launch { renaming(name)?.let { error = it } }
    /** Renames the player; returns the problem (refused, taken, offline…) or null once saved. */
    suspend fun renaming(name: String): String? {
        val clean = name.trim()
        if (clean.length !in 2..20) return "Le pseudo doit contenir 2 à 20 caractères."
        if (!NameFilter.isAllowed(clean)) return REFUSED_NAME
        return try {
            uid?.let { cloud.rename(it, clean) }
            update { it.copy(username = clean) }
            // The kept rankings still show the old pseudo: read them again.
            forgetRankings()
            uid?.let { me -> challenges = challenges.map { it.renaming(mapOf(me to clean)) } }
            refreshOfficial()
            null
        } catch (e: Exception) { CloudError.message(e) }
    }
    /**
     * Classique plays the built-in cards plus every approved community card. The catalogue is
     * downloaded again only when its version (`meta/cards`) moved: one read instead of up to 500.
     * A player checks it at most every 12 hours (a busy moderation day would otherwise cost every
     * player the whole catalogue each time); the moderator (`force`) sees a change at once.
     */
    suspend fun refreshCards(force: Boolean = false) {
        if (uid == null) return
        try {
            val cached = local.cachedCards
            val now = System.currentTimeMillis()
            if (!force && cached != null && now - local.cardsCheckedAt < 12 * 3600 * 1000L) { cards = withCommunity(cached); return }
            val version = cloud.cardsVersion()
            val stale = when {
                cached == null -> true
                // No version on the server yet: download at most once a day.
                version == null -> local.cardsVersion != 0L || now - local.cardsFetchedAt > 24 * 3600 * 1000L
                else -> version != local.cardsVersion
            }
            val community = if (stale || cached == null) cloud.cards().also { local.storeCards(it, version ?: 0L, now) } else cached
            if (version != null) local.cardsCheckedAt = now
            cards = withCommunity(community)
        } catch (_: Exception) { /* Offline: the built-in and cached cards remain. */ }
    }
    private fun withCommunity(community: List<Card>): List<Card> {
        val known = (SeedCards.all + ExtraCards.all + DailyPool.all).map { WordEngine.normalize(it.wordFull) }.toSet()
        return SeedCards.all + ExtraCards.all + community.filter { WordEngine.normalize(it.wordFull) !in known }
    }
    fun card(id: String): Card? {
        SecretDaily.day(id)?.let { return progress.dailyWords?.get(it) }
        return DailyPool.card(id) ?: cards.firstOrNull { it.id == id } ?: ModeCatalogue.cards.firstOrNull { it.id == id }
    }

    // ---- Mot du jour

    /** Keeps a secret daily word on this phone: masked while playing, revealed once the game is over. */
    fun storeDailyWord(card: Card, day: String) {
        val known = progress.dailyWords?.get(day)
        if (known != null && known.wordFull.isNotEmpty() && card.wordFull.isEmpty()) return
        val oldest = DailySchedule.key(Instant.now().minusSeconds(400L * 86_400))
        update { p -> p.copy(dailyWords = ((p.dailyWords ?: emptyMap()) + (day to card)).filterKeys { it >= oldest }) }
    }
    /** Publishes results whose finish reached the server but whose result did not (app closed, network lost). */
    private suspend fun finishPendingDaily() {
        val user = uid ?: return
        val today = DailySchedule.key()
        // Yesterday, today, and the days caught up this week whose finish may not have reached the server.
        val week = CatchUp.days(today, emptyMap()).map { it.key }.toSet()
        val caughtUp = progress.attempts.filter { it.catchUp == true }.mapNotNull { it.dailyKey }.filter { it in week }
        for (day in (listOf(DailySchedule.shift(today, -1), today) + caughtUp).distinct()) {
            val session = cloudCatching { cloud.dailySession(user, day) }.getOrNull() ?: continue
            if (!session.finished) continue
            cloudCatching { cloud.publishDailyResult(user, day) }.getOrNull()?.let { recordOfficial(it) }
        }
    }
    suspend fun refreshOfficial() {
        val user = uid ?: return
        try {
            cloud.leaderboardEntry(user)?.let { official = it; refreshGlance() }
            serverFullUntil = 0L
        } catch (e: Exception) { note(e) }
    }

    /**
     * Set when Firestore refused a request as overloaded (RESOURCE_EXHAUSTED): for a few minutes the app
     * says so once instead of failing everywhere and reads nothing more, then it tries again by itself.
     */
    var serverFullUntil by mutableStateOf(0L); private set
    val isServerFull: Boolean get() = System.currentTimeMillis() < serverFullUntil
    private var serverFullRetry: Job? = null
    private fun pauseForFullServer() {
        serverFullUntil = System.currentTimeMillis() + CloudError.SERVER_FULL_PAUSE_MS
        serverFullRetry?.cancel()
        serverFullRetry = viewModelScope.launch {
            delay(CloudError.SERVER_FULL_PAUSE_MS)
            serverFullUntil = 0L
            // A launch refused by the full server connects again; otherwise the next action simply retries.
            if (uid == null && progress.username.isNotEmpty() && !isBusy) connect()
        }
    }
    fun note(error: Throwable) {
        Diagnostics.report(error)
        val code = CloudError.code(error)
        if (code == CloudError.Code.SERVER_FULL) pauseForFullServer()
        // Failures the app expects (full quota, a pseudo taken, offline seen by the app) are not a stuck phone.
        else if (error !is CloudError && code != CloudError.Code.TOO_MANY) CloudHealth.failed(getApplication(), error)
    }

    // ---- Results

    fun record(attempt: Attempt) {
        if (attempt.dailyKey != null && progress.attempts.any { it.dailyKey == attempt.dailyKey }) return
        if (attempt.dailyKey != null) forgetRankings()
        update { p ->
            p.copy(attempts = p.attempts + attempt, recentCards = (p.recentCards.filter { it != attempt.cardID } + attempt.cardID).takeLast(CardPicker.MEMORY))
        }
        notePlayed(if (attempt.mode == GameMode.DAILY) "daily" else "classic")
    }
    /** The server's result replaces this phone's measurement for that day. */
    fun recordOfficial(attempt: Attempt) {
        val day = attempt.dailyKey ?: return
        forgetRankings()
        val index = progress.attempts.indexOfFirst { it.dailyKey == day }
        if (index < 0) { record(attempt); return }
        update { p -> p.copy(attempts = p.attempts.toMutableList().also { it[index] = attempt.copy(id = p.attempts[index].id) }) }
    }

    // ---- Sprint, Survie, Double sens

    /** Adds a finished game to the personal records (synced like the rest; never on a leaderboard). */
    /** [seen]: the game's cards (Sprint, Survie), kept with the account so the next games avoid them. */
    fun recordMode(mode: PlayMode, best: Map<String, Int>, add: Map<String, Int>, seen: List<String> = emptyList()): Set<String> {
        val (recorded, beaten) = progress.recordingMode(mode, best, add, local.deviceID)
        val next = if (seen.isEmpty()) recorded else recorded.copy(seenCards = SeenCards.combine(recorded.seenCards.orEmpty(), local.recent(mode), seen))
        if (seen.isNotEmpty()) local.remember(seen, mode)
        progress = next; persist()
        notePlayed(mode.key)
        return beaten
    }
    /** A Sprint whose app was closed during play is over: it counts as it stood (its clock never stops). */
    fun finishInterruptedSprint() {
        val game = local.loadRun(PlayMode.SPRINT)?.sprint ?: return
        local.clearRun(PlayMode.SPRINT)
        game.stop()
        recordMode(PlayMode.SPRINT, game.best, game.add, game.used)
    }
    /**
     * The score of the last Sprint on its way to the ranking. The next game's start waits for it: a
     * quick « Rejouer » used to move the game's start on the server before the score got there, and
     * the rules then refused the score (it no longer came from the game just started).
     */
    private var sprintPublishing: Job? = null
    /** A Sprint starts: the server notes the time, so the score can go on the Sprint ranking at the end. */
    fun startSprintRun() {
        val user = uid ?: return
        if (isSuspended || isServerFull) return
        val pending = sprintPublishing?.takeIf { it.isActive } ?: return cloud.startSprint(user)
        viewModelScope.launch { pending.join(); cloud.startSprint(user) }
    }
    /**
     * A Sprint ended on time: a new best goes on the Sprint ranking (the rules check the game).
     * Best effort: offline, or a game that started offline, simply stays a personal record.
     */
    fun publishSprint(found: Int) {
        val user = uid ?: return
        if (isSuspended || isServerFull || found <= 0) return
        val name = progress.username.ifEmpty { "Joueur" }
        val previous = sprintPublishing
        sprintPublishing = viewModelScope.launch {
            previous?.join()
            if (cloudCatching { cloud.publishSprint(user, name, found) }.getOrDefault(false)) {
                rankings = rankings.copy(readAt = rankings.readAt - "sprint" - "sprintLeader")
                viewModelScope.launch { refreshSprintLeader() }
            }
        }
    }

    // ---- Attendance

    /** The app is on screen (launch, or back from the background): counted once a day, anonymously. */
    fun noteOpen() {
        local.usage = local.usage.open(DailySchedule.key(), "Android", returning = progress.username.isNotEmpty() || progress.attempts.isNotEmpty())
    }
    private fun notePlayed(mode: String) { local.usage = local.usage.play(mode, DailySchedule.key()) }
    /** Sends what is waiting: once signed in, and when the app leaves the screen (one write a day or so). While the free quota is used up, the counts wait on the phone. */
    fun sendUsage() {
        if (isServerFull) return
        val (counts, left) = local.usage.take(DailySchedule.shift(DailySchedule.key(), -3), signedIn = uid != null)
        if (counts.isEmpty()) return
        cloudCatching { cloud.addUsage(counts) }.onSuccess { local.usage = left }
    }

    // ---- Community

    suspend fun submit(card: Card): Boolean = try {
        val word = WordEngine.normalize(card.wordFull)
        if ((cards + DailyPool.all).any { WordEngine.normalize(it.wordFull) == word }) throw CloudError(CloudError.Kind.WORD_IN_GAME)
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        val stored = cloud.submit(card, user)
        update { it.copy(submissions = it.submissions + Submission(card = stored)) }
        true
    } catch (e: Exception) { error = CloudError.message(e); false }
    fun refreshSubmissions() = viewModelScope.launch {
        val user = uid ?: return@launch
        cloudCatching { cloud.submissions(user) }.onSuccess { list -> update { it.copy(submissions = list) } }
    }

    // ---- Friend challenges

    fun refreshChallengesSoon() { viewModelScope.launch { refreshChallenges() } }
    /**
     * The public rankings, kept a few minutes: everybody reads the same lines, so opening the page
     * again (or switching tabs back and forth) costs nothing until they may have moved.
     */
    data class Rankings(
        val today: List<com.poupoutch.cnsnn.data.DailyRank> = emptyList(),
        val players: List<LeaderboardEntry> = emptyList(),
        val fastest: List<LeaderboardEntry> = emptyList(),
        /** The Sprint top 10, and the player's own line and place when it is not in it. */
        val sprint: List<com.poupoutch.cnsnn.data.SprintRecord> = emptyList(),
        val sprintMine: Pair<com.poupoutch.cnsnn.data.SprintRecord, Int>? = null,
        /** The Sprint record holder alone, for the home page when the ranking was not read. */
        val sprintLeader: com.poupoutch.cnsnn.data.SprintRecord? = null,
        val myRank: Pair<Int, Int>? = null,
        /** 1.7.1: outside the week's top 25, the 3 players just ahead and the 5 just behind (null inside it). */
        val weekAround: Pair<List<LeaderboardEntry>, List<LeaderboardEntry>>? = null,
        /** Today's place among the players of the day's ranking: null before today's word, a null place when it was lost. */
        val dayRank: Pair<Int?, Int>? = null,
        /** The day [dayRank] was read for: yesterday's rank never shows on today's card. */
        val dayRankDay: String? = null,
        val friends: List<com.poupoutch.cnsnn.core.FriendStanding> = emptyList(),
        val friendCode: String? = null,
        /** Friends in the list when it was last read, to notice one who typed my code since. */
        val friendCount: Int? = null,
        val readAt: Map<String, Long> = emptyMap(),
    )
    var rankings by mutableStateOf(Rankings())
    /**
     * Current pseudos, by player: the totals (leaderboard) are renamed with the profile, whereas a
     * day's result, a challenge or a friend keeps the pseudo of when it was saved.
     */
    val currentNames: Map<String, String> get() {
        val names = mutableMapOf<String, String>()
        (rankings.fastest + rankings.players).forEach { names[it.uid] = it.username }
        rankings.friends.forEach { names[it.uid] = it.username }
        official?.let { names[it.uid] = it.username }
        val me = uid
        if (me != null && progress.username.isNotEmpty()) names[me] = progress.username
        return names
    }
    /**
     * Whether a ranking needs reading: after 3 minutes, or 30 seconds when the player pulls to refresh.
     * The player's own result shows at once: its confirmation forgets the kept rankings (recordOfficial).
     */
    fun rankingIsStale(key: String, force: Boolean): Boolean {
        if (isServerFull) return false
        val at = rankings.readAt[key] ?: return true
        return System.currentTimeMillis() - at > if (force) RANKING_REFRESH_MS else RANKING_KEEP_MS
    }
    /**
     * The Sprint ranking moves little: kept 5 minutes, even when arriving on the page. A pull to refresh
     * reads it again after 30 s, and a new record of the player's own at once.
     */
    fun sprintRankingIsStale(pulled: Boolean): Boolean {
        if (isServerFull) return false
        val at = rankings.readAt["sprint"] ?: return true
        return System.currentTimeMillis() - at > if (pulled) RANKING_REFRESH_MS else SPRINT_KEEP_MS
    }
    /** The Sprint record holder, shown as a crown on the home page's Sprint card when it is the player. */
    val sprintLeader: com.poupoutch.cnsnn.data.SprintRecord? get() =
        if ((rankings.readAt["sprint"] ?: 0L) >= (rankings.readAt["sprintLeader"] ?: 0L)) rankings.sprint.firstOrNull() else rankings.sprintLeader
    /**
     * Reads the record holder for the home page: 2 reads at most every 15 minutes, none when the
     * Sprint ranking was read in the last 5 minutes (its first line is the holder).
     */
    suspend fun refreshSprintLeader() {
        if (uid == null || !sprintRankingIsStale(false)) return
        val at = rankings.readAt["sprintLeader"]
        if (at != null && System.currentTimeMillis() - at < SPRINT_LEADER_KEEP_MS) return
        val top = cloudCatching { cloud.sprintTop(1) }.getOrNull() ?: return
        rankings = rankings.copy(sprintLeader = top.firstOrNull(), readAt = rankings.readAt + ("sprintLeader" to System.currentTimeMillis()))
    }
    fun refreshSprintLeaderSoon() { viewModelScope.launch { refreshSprintLeader() } }

    /**
     * Today's rank on the home page's daily card ("12e / 140 joueurs"): one read and two counts, at most
     * every 3 minutes, and again as soon as the server confirms a result (recordOfficial forgets readAt).
     */
    suspend fun refreshHomeDayRank() {
        val day = DailySchedule.key()
        val me = uid ?: return
        if (isServerFull || progress.attempts.none { it.dailyKey == day }) return
        val at = rankings.readAt["homeDayRank"]
        if (rankings.dayRankDay == day && at != null && System.currentTimeMillis() - at < RANKING_KEEP_MS) return
        val read = cloudCatching { cloud.dayRank(me, day) }.getOrNull() ?: return
        rankings = rankings.copy(dayRank = read, dayRankDay = day, readAt = rankings.readAt + ("homeDayRank" to System.currentTimeMillis()))
    }
    /** Today's rank, only when it was read today. */
    fun homeDayRank(day: String): Pair<Int?, Int>? = if (rankings.dayRankDay == day) rankings.dayRank else null

    // ---- Défi du jour (1.7): the day's three steps (Mot du jour, Grille, Phrase), kept in the progress and,
    // once finished, on the day's Grille and Phrase rankings.

    /** "Continuer le défi" at the end of the Mot du jour: the shell opens the Défi tab. */
    var defiRequest by mutableStateOf(0)
    /** 1.7.1: the daily reminder was tapped: straight into today's Mot du jour (home page if already played). */
    var dailyRequest by mutableStateOf(0)
    /** 1.7.1: the Défi game the daily word's result leads into, opened once back on the main screen. */
    var defiAfterDaily by mutableStateOf<com.poupoutch.cnsnn.core.DefiKind?>(null)
    /** 1.7.2: "Jouer un mot en Classique" (a new player's Mot du jour or Défi result): a Classique game opens next. */
    var classicAfterGame by mutableStateOf(false)
    /** 1.7.2: fewer than 5 Classique words found: the results offer Classique, and its words are easy ones. */
    val isClassicBeginner: Boolean get() = com.poupoutch.cnsnn.core.CardPicker.classicWordsFound(progress) < com.poupoutch.cnsnn.core.CardPicker.BEGINNER_WORDS
    /** The Grille and Phrase top 25, by "grille-2026-12-07", and the player's place by the same key. */
    var defiTop by mutableStateOf<Map<String, List<com.poupoutch.cnsnn.data.DefiRank>>>(emptyMap()); private set
    var defiPlaces by mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap()); private set
    fun defiResult(kind: DefiKind, day: String = DailySchedule.key()): DefiResult? =
        progress.defi?.get(day)?.let { if (kind == DefiKind.GRID) it.grid else it.phrase }
    fun defiPlace(kind: DefiKind, day: String = DailySchedule.key()): Pair<Int, Int>? =
        com.poupoutch.cnsnn.ui.DefiTestHooks.place ?: defiPlaces[kind.key + "-" + day]

    /** A finished Grille or Phrase: saved at once (the first finish of the day stays), then sent to the ranking. */
    fun recordDefi(kind: DefiKind, timeMs: Int, hints: Int, day: String = DailySchedule.key()) {
        if (defiResult(kind, day) != null) return
        val result = DefiResult(timeMs.coerceAtMost(DefiSchedule.MAX_MS), hints)
        update { p ->
            val entry = p.defi?.get(day) ?: DefiDay()
            val next = if (kind == DefiKind.GRID) entry.copy(grid = result) else entry.copy(phrase = result)
            p.copy(defi = (p.defi ?: emptyMap()) + (day to next))
        }
        val me = uid ?: return
        if (isSuspended) return
        viewModelScope.launch {
            runCatching { cloud.publishDefi(kind, me, progress.username.ifEmpty { "Joueur" }, day, result.timeMs, hints) }
                .onFailure { note(it); return@launch }
            rankings = rankings.copy(readAt = rankings.readAt - (kind.key + "-" + day))
            refreshDefiPlace(kind, day, force = true)
        }
    }

    /** "12e / 55 joueurs" for a finished Grille or Phrase: two counts, kept like the other rankings. */
    suspend fun refreshDefiPlace(kind: DefiKind, day: String = DailySchedule.key(), force: Boolean = false) {
        if (uid == null) return
        val result = defiResult(kind, day) ?: return
        val key = "place-" + kind.key + "-" + day
        if (!rankingIsStale(key, force)) return
        val place = runCatching { cloud.defiPlace(kind, day, result.timeMs) }.getOrElse { note(it); return } ?: return
        defiPlaces = defiPlaces + ((kind.key + "-" + day) to place)
        rankingRead(key)
    }
    /** The day's Grille or Phrase top 25 for the Classement chips (kept 3 minutes, like the other rankings). */
    suspend fun refreshDefiRanking(kind: DefiKind, force: Boolean) {
        if (uid == null) return
        val day = DailySchedule.key()
        val key = kind.key + "-" + day
        if (!rankingIsStale(key, force)) return
        val top = cloud.defiRanking(kind, day)
        defiTop = defiTop + (key to top)
        rankingRead(key)
    }

    /** The crowns of the home page: read again every 6 hours (pictures: set by the test). */
    var champions by mutableStateOf(local.champions)
    private var championsReadAt = 0L
    suspend fun refreshChampions() {
        if (uid == null || isServerFull || System.currentTimeMillis() - championsReadAt < 6 * 3_600_000L) return
        val read = cloudCatching { cloud.champions() }.getOrNull() ?: return
        champions = read; championsReadAt = System.currentTimeMillis(); local.champions = read
    }
    // ---- Update prompt and message of CNSNN (1.7.2, Yasin 20-21 Dec 2026, core/AppNotice.kt)

    var appConfig by mutableStateOf(local.appConfig)
    var updateSeen by mutableStateOf(local.updateSeen)
    var messagesSeen by mutableStateOf(local.messagesSeen)
    private var appConfigReadAt = 0L
    /** 1.7.2: this phone played before 1.7.2 and has not seen the news yet. */
    var whatsNewPending by mutableStateOf(local.whatsNew172 == true && !com.poupoutch.cnsnn.ui.isTesting())
    /** "Voir" on the news: the home page goes down to "Jouer aussi" (HomeScreen), the new cards say NOUVEAU. */
    var showModes by mutableStateOf(false)
    /** What to say now: a forced update, Yasin's message, or a new version. */
    val appNotice: com.poupoutch.cnsnn.core.AppNotice?
        get() = com.poupoutch.cnsnn.core.AppNotice.next(appConfig, com.poupoutch.cnsnn.BuildConfig.VERSION_NAME, "android", uid,
            DailySchedule.key(), updateSeen, messagesSeen,
            if (whatsNewPending) com.poupoutch.cnsnn.core.AppNotice.news(isOpen(com.poupoutch.cnsnn.core.Unlockable.DUEL), isOpen(com.poupoutch.cnsnn.core.Unlockable.DUO)) else null)
    fun markSeen(notice: com.poupoutch.cnsnn.core.AppNotice) {
        when (notice) {
            is com.poupoutch.cnsnn.core.AppNotice.Update -> { updateSeen = notice.latest; local.updateSeen = notice.latest }
            is com.poupoutch.cnsnn.core.AppNotice.Message -> { messagesSeen = (messagesSeen + notice.message.id).toList().takeLast(50).toSet(); local.messagesSeen = messagesSeen }
            com.poupoutch.cnsnn.core.AppNotice.Forced -> Unit
            is com.poupoutch.cnsnn.core.AppNotice.WhatsNew -> { whatsNewPending = false; local.whatsNew172 = false }
        }
    }
    /** One read of `meta/app`, at most every 6 hours, and the app version written on the profile once per version. */
    suspend fun refreshAppConfig() {
        val me = uid ?: return
        if (isServerFull) return
        val version = com.poupoutch.cnsnn.BuildConfig.VERSION_NAME
        if (local.appVersionSent != "$me|$version" && cloudCatching { cloud.reportAppVersion(me, version) }.isSuccess) local.appVersionSent = "$me|$version"
        if (System.currentTimeMillis() - appConfigReadAt < 6 * 3_600_000L) return
        val read = cloudCatching { cloud.appConfig() }.getOrNull() ?: return
        appConfig = read; appConfigReadAt = System.currentTimeMillis(); local.appConfig = read
    }
    /** Pictures only: the crowns shown without reading them. */
    fun showChampions(value: com.poupoutch.cnsnn.data.Champions) { champions = value; championsReadAt = Long.MAX_VALUE / 2 }
    fun rankingRead(key: String) {
        rankings = rankings.copy(readAt = rankings.readAt + (key to System.currentTimeMillis()))
        // Only a real answer from the server counts (a profile read at launch can come from the phone's copy).
        CloudHealth.succeeded(getApplication())
    }
    fun forgetRankings() { rankings = rankings.copy(readAt = emptyMap()) }
    /** A new friend: the friends ranking is read again next time it shows. */
    /** A friend link: adds that player as soon as there is an account (a new player picks a pseudo first). */
    suspend fun acceptFriendInvite() {
        val code = friendInviteCode ?: return
        val user = uid ?: return
        friendInviteCode = null
        friendInviteResult = try {
            val name = cloud.addFriendByCode(code, user, progress.username.ifEmpty { "Joueur" })
            ChallengeWatch.setActive(getApplication(), true)
            forgetFriendsRanking()
            "$name fait partie de vos amis."
        } catch (e: Exception) { CloudError.message(e) }
    }
    fun forgetFriendsRanking() { rankings = rankings.copy(readAt = rankings.readAt.filterKeys { !it.startsWith("friends-") }) }

    private var challengesReadAt = 0L
    /**
     * Reads the challenges of the last two days only (a few documents) and keeps the older ones on
     * the phone, since a challenge never changes after its 50 hours. The whole list is read on the
     * first launch and then once a week. Back-to-back calls (home, return to the app) share one read.
     */
    suspend fun refreshChallenges(force: Boolean = false) {
        val user = uid ?: return
        val now = System.currentTimeMillis()
        if (!force && now - challengesReadAt < 30_000) return
        val cached = local.loadChallenges(user)
        var fullAt = cached?.second ?: 0L
        val list = if (cached != null && now - cached.second < ChallengeRules.FULL_REFRESH_MS) {
            val recent = cloudCatching { cloud.recentChallenges(user, now) }.getOrNull() ?: return
            ChallengeRules.merge(cached.first, recent, now)
        } else {
            val all = cloudCatching { cloud.challenges(user) }.getOrNull() ?: return
            fullAt = now
            all
        }.map { it.renaming(currentNames) }
        if (uid != user) return
        challengesReadAt = now
        local.challengesReadAt = now
        local.saveChallenges(user, list, fullAt)
        challenges = list
        ChallengeWatch.markSeen(getApplication(), list, user)
        sendPendingChallenges(list, user)
        befriendJoiners(list, user)
        // Background checks only for players someone can challenge (one read, once a week at most).
        if (list.isNotEmpty()) ChallengeWatch.setActive(getApplication(), true)
        else if (fullAt == now) ChallengeWatch.setActive(getApplication(), cloudCatching { cloud.hasFriends(user) }.getOrDefault(local.challengeWatch))
    }
    /**
     * The challenge the home tile shows: a friend's challenge to play first (the closest deadline),
     * then one of mine left unfinished, then the latest one waiting for the friend.
     */
    fun featuredChallenge(now: Long = System.currentTimeMillis()): Pair<Challenge, Challenge.State>? {
        val user = uid ?: return null
        val open = challenges.mapNotNull { c ->
            val state = c.state(user, now)
            if (state is Challenge.State.Over || ChallengeRules.cards(c.cardIds) == null) null else c to state
        }
        return open.filter { it.second == Challenge.State.YourTurn }.minByOrNull { it.first.createdMs }
            ?: open.firstOrNull { it.second == Challenge.State.Playing }
            ?: open.firstOrNull { it.second == Challenge.State.Waiting }
    }
    // Friend requests (1.7.3, from a player card). iPhone: AppState.
    /** Sent to me and sent by me, waiting; read with Profil and Mes amis, at most every 2 minutes. */
    var friendRequestsIn by mutableStateOf<List<com.poupoutch.cnsnn.data.FriendRequest>>(emptyList()); private set
    var friendRequestsSent by mutableStateOf<List<com.poupoutch.cnsnn.data.FriendRequest>>(emptyList()); private set
    private var friendRequestsRead: Pair<String, Long>? = null
    suspend fun refreshFriendRequests(force: Boolean = false) {
        val user = uid ?: return
        if (isServerFull) return
        val read = friendRequestsRead
        if (!force && read != null && read.first == user && System.currentTimeMillis() - read.second < 120_000) return
        val found = runCatching { cloud.friendRequests(user) }.getOrNull() ?: return
        if (uid != user) return
        friendRequestsIn = found.first; friendRequestsSent = found.second
        friendRequestsRead = user to System.currentTimeMillis()
    }
    suspend fun sendFriendRequest(player: String, name: String) {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        if (isSuspended) throw CloudError(CloudError.Kind.SUSPENDED)
        try { cloud.sendFriendRequest(user, progress.username, player, name) }
        catch (e: Exception) { if (CloudError.code(e) != CloudError.Code.PERMISSION_DENIED) throw e /* else: already sent, from another phone */ }
        val mine = com.poupoutch.cnsnn.data.FriendRequest(user + "_" + player, user, progress.username, player, name)
        if (friendRequestsSent.none { it.id == mine.id }) friendRequestsSent = friendRequestsSent + mine
    }
    suspend fun acceptFriendRequest(request: com.poupoutch.cnsnn.data.FriendRequest) {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        cloud.acceptFriendRequest(request, user, progress.username.ifEmpty { "Joueur" })
        friendRequestsIn = friendRequestsIn.filter { it.id != request.id }
    }
    suspend fun refuseFriendRequest(request: com.poupoutch.cnsnn.data.FriendRequest) {
        cloud.dropFriendRequest(request)
        friendRequestsIn = friendRequestsIn.filter { it.id != request.id }
    }
    fun challengeTally(friend: String? = null): ChallengeTally {
        val user = uid ?: return ChallengeTally()
        return ChallengeTally.of(challenges, user, friend, System.currentTimeMillis())
    }
    /** Draws 5 public words (avoiding the player's recent ones) and starts the challenger's clock. */
    suspend fun sendChallenge(friend: String, name: String): Challenge {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        if (isSuspended) throw CloudError(CloudError.Kind.SUSPENDED)
        val ids = ChallengeRules.draw(ModeRandom.seed(), progress.recentCards)
        val challenge = cloud.createChallenge(user, progress.username, friend, name, ids)
        challenges = listOf(challenge) + challenges
        ChallengeWatch.setActive(getApplication(), true)
        return challenge
    }
    /** A challenge by link: same words and clock as for a friend, but anyone with the code can join. */
    suspend fun sendOpenChallenge(): Challenge {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        if (isSuspended) throw CloudError(CloudError.Kind.SUSPENDED)
        val ids = ChallengeRules.draw(ModeRandom.seed(), progress.recentCards)
        val challenge = cloud.createOpenChallenge(user, progress.username, ids)
        challenges = listOf(challenge) + challenges
        ChallengeWatch.setActive(getApplication(), true)
        return challenge
    }
    /** "Revanche" once the opponent of a live duel has left: they have 48 h to answer, friend or not. */
    suspend fun sendRevenge(last: com.poupoutch.cnsnn.core.LiveDuel): Challenge {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        if (isSuspended) throw CloudError(CloudError.Kind.SUSPENDED)
        val challenge = cloud.sendRevenge(last, user, progress.username, ChallengeRules.draw(ModeRandom.seed(), progress.recentCards))
        challenges = listOf(challenge) + challenges
        ChallengeWatch.setActive(getApplication(), true)
        return challenge
    }
    /** Joins a challenge by its code (typed, or from an opened link); its author becomes a friend. */
    suspend fun joinChallenge(code: String): Challenge {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        if (isSuspended) throw CloudError(CloudError.Kind.SUSPENDED)
        val challenge = cloud.joinChallenge(code, user, progress.username)
        replace(challenge)
        forgetFriendsRanking()
        ChallengeWatch.setActive(getApplication(), true)
        return challenge
    }
    /**
     * A code typed or opened from a link: a friend challenge (joined here) or a live duel (joined by
     * its own screen, so the 3-2-1 is not missed). Gives the challenge, or the duel's id.
     */
    suspend fun openInvite(code: String): Pair<Challenge?, String?> {
        uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        if (isSuspended) throw CloudError(CloudError.Kind.SUSPENDED)
        return when (val target = cloud.inviteTarget(code)) {
            is CloudRepository.InviteTarget.OfDuel -> null to target.id
            is CloudRepository.InviteTarget.OfChallenge -> joinChallenge(code) to null
        }
    }
    /** The Duel screen ("hub"), a live duel to open ("random", "link", "link-chrono" or "join:ID"), or "tournament": the app's navigation takes it. */
    var liveDuelRequest by mutableStateOf<String?>(null)
    /** The live duels: Éclairs, place, last duels and ranking, read when the Duel screen is open. */
    val duels = DuelStore()
    /** The weekly tournament (sign-ups, bracket), read when it is on screen. */
    val tournament = TournamentStore().also { store ->
        store.changed = { if (!store.demo) com.poupoutch.cnsnn.reminders.TournamentAlarms.update(getApplication(), store) }
    }
    /** A live duel counts as a challenge played in the attendance numbers. */
    fun noteLiveDuelPlayed() = notePlayed("challenge")

    /** Whoever joined my challenges by link becomes a friend too, once (remembered on the phone). */
    private suspend fun befriendJoiners(list: List<Challenge>, user: String) {
        val done = local.befriended(user).toMutableSet()
        val before = done.size
        for (c in list) {
            if (c.code == null || c.from.uid != user || c.isOpen || c.id in done) continue
            if (cloudCatching { cloud.addFriend(user, c.to.uid, c.to.name) }.isSuccess) done += c.id
        }
        if (done.size != before) { local.setBefriended(user, done); forgetFriendsRanking() }
    }
    /** Starts (or resumes) my side of a challenge: the friend's clock starts on the server here. */
    suspend fun startChallenge(challenge: Challenge): Challenge {
        val user = uid ?: throw CloudError(CloudError.Kind.OFFLINE)
        val fresh = if (challenge.to.uid == user) cloud.startChallenge(challenge, user) else challenge
        replace(fresh)
        ChallengeWatch.setActive(getApplication(), true)
        return fresh
    }
    /** Stamps my finish on the server, then reads back the official times. */
    /** What the server made of a finished challenge game. */
    enum class ChallengeSend { CONFIRMED, PENDING, EXPIRED }
    /**
     * Sends the finish, then reads the challenge back: only the server's copy says it counts. Sending
     * twice is harmless (the rules accept one finish), so a retry after a lost answer is safe.
     */
    suspend fun finishChallenge(challenge: Challenge, skips: Int, errors: Int): Pair<Challenge, ChallengeSend> {
        val user = uid ?: return challenge to ChallengeSend.PENDING
        val refused = cloudCatching { cloud.finishChallenge(challenge, user, skips, errors) }
            .exceptionOrNull()?.let { CloudError.code(it) == CloudError.Code.PERMISSION_DENIED } ?: false
        val fresh = cloudCatching { cloud.challenge(challenge.id) }.getOrNull() ?: return challenge to ChallengeSend.PENDING
        replace(fresh)
        if (fresh.mine(user).finished && !challenge.mine(user).finished) notePlayed("challenge")
        return fresh to when {
            fresh.mine(user).finished -> ChallengeSend.CONFIRMED
            refused && System.currentTimeMillis() >= fresh.finishDeadlineMs -> ChallengeSend.EXPIRED
            else -> ChallengeSend.PENDING
        }
    }
    /** Finished games the server has not confirmed yet (network lost, app closed): sent again. */
    private suspend fun sendPendingChallenges(list: List<Challenge>, user: String) {
        for (challenge in list) {
            if (challenge.mine(user).finished) continue
            val saved = local.loadChallengeRun(challenge.id) ?: continue
            val cards = ChallengeRules.cards(challenge.cardIds) ?: continue
            val game = ChallengeGame.restore(cards, saved.first)?.takeIf { it.finished } ?: continue
            if (finishChallenge(challenge, game.skips, game.errors).second != ChallengeSend.PENDING) local.clearChallengeRun(challenge.id)
        }
    }
    private fun replace(challenge: Challenge) {
        challenges = if (challenges.any { it.id == challenge.id }) challenges.map { if (it.id == challenge.id) challenge else it } else listOf(challenge) + challenges
    }

    fun hide(player: String) { hiddenPlayers = hiddenPlayers + player; local.hiddenPlayers = hiddenPlayers }
    fun showAllPlayers() { hiddenPlayers = emptySet(); local.hiddenPlayers = emptySet() }

    companion object {
        const val RANKING_KEEP_MS = 180_000L
        const val RANKING_REFRESH_MS = 30_000L
        const val SPRINT_KEEP_MS = 300_000L
        const val SPRINT_LEADER_KEEP_MS = 900_000L
        /** Interface tests: plays as a player who chose this pseudo instead of "Joueur4821". */
        @androidx.annotation.VisibleForTesting var testPseudo: String? = null
        /** Interface tests: play as a brand-new player, with the 1.7.1 locked modes. */
        @androidx.annotation.VisibleForTesting var testNewPlayer = false
        const val REFUSED_NAME = "Ce pseudo n’est pas autorisé. Choisissez-en un autre."
        const val SUSPENDED_TEXT = "Votre compte est suspendu par la modération : le mot du jour classé, les propositions et les signalements ne sont plus disponibles. Contactez le support depuis votre profil."
    }
}
