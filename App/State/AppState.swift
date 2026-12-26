import SwiftUI
import Observation
import CNSNNCore

@MainActor @Observable final class AppState {
    var progress = CNSNNCore.Progress()
    var cards = SeedCards.all + ExtraCards.all
    var error: String?
    /// Set by a game won on the daily word when the rating prompt is due; shown once that game is closed.
    var reviewPending = false
    /// Set by a found daily word while the 12h reminder was never offered; offered once that game is closed.
    var reminderPending = false
    /// One question per launch at most (reminder, ad measurement or rating): two in a row after the Mot du jour
    /// was too much (Yasin 15 Dec, build 60). The next one waits for another launch.
    var askedThisLaunch = false
    /// The pseudo window showed on this game's result: nothing else is asked when the game closes.
    var pseudoJustOffered = false
    var isBusy = false
    var cloud: FirebaseRepository?
    var uid: String?
    var isAnonymous = true
    var email: String?
    var isAdmin = false
    /// A moderator suspended this account: no ranked daily, proposals or reports.
    var isSuspended = false
    /// Official totals from the leaderboard, when signed in.
    var official: LeaderboardEntry?
    /// Today's word when a moderator published one, replacing the built-in schedule.
    var publishedDaily: (day: String, card: Card)?
    /// True while a returning player's profile is being fetched at launch: hide onboarding meanwhile.
    var isRestoring = false
    /// Friend challenges sent and received (see Core/Challenge.swift).
    var challenges: [Challenge] = []
    /// The weekly tournament (sign-ups, bracket), read when it is on screen.
    let tournament = TournamentStore()
    /// The live duels: Éclairs, last duels, ranking.
    let duels = DuelStore()
    /// Asks the home page to open the Duel screen (from the daily result).
    var challengeRequest = 0
    /// Asks Profil to open "Proposer un mot" (from the daily result).
    var proposeRequest = 0
    /// "Choisir mon pseudo" on the home screen: Profil opens the pseudo box.
    var renameRequest = 0
    /// Shows the first-launch tutorial again (Profil).
    var tutorialRequest = 0
    /// Admin, Profil: shows the weekly result (last week's, or an example) on the home page.
    var weeklyResultPreview = 0
    /// The code of a challenge link the app was opened with, waiting for the Duel screen to join it.
    var inviteCode: String?
    /// The friend code of a friend link (…/a/CODE) the app was opened with, added once signed in.
    var friendInviteCode: String?
    /// What came of that friend link, shown once.
    var friendInviteResult: String?
    /// Asks the shell to show the leaderboard (from the home page).
    var leaderboardRequest = 0
    /// Asks the shell to show the Défi tab ("Continuer le défi" on a result).
    var defiRequest = 0
    /// 1.7.1: the daily reminder was tapped: straight into today's Mot du jour (home page if already played).
    var dailyRequest = 0
    /// 1.7.1: the Défi game the daily word's result leads into, opened once the daily's screen has closed.
    var defiAfterDaily: DefiKind?
    /// 1.7.2: "Jouer un mot en Classique" (a new player's Mot du jour or Défi result): a Classique game opens next.
    var classicAfterGame = false
    /// 1.7.2: fewer than 5 Classique words found: the results offer Classique, and its words are easy ones.
    var isClassicBeginner: Bool { CardPicker.classicWordsFound(progress) < CardPicker.beginnerWords }
    /// 1.7.1: modes opened during this launch (their card says "NOUVEAU" until played), by Unlockable raw value.
    var freshlyOpened: Set<String> = []
    /// 1.7.1 (Yasin, build 59): a mode opened during a Classique game is celebrated right there, after the word;
    /// the way back home then leaves it out.
    var unlockedInGame: Set<String> = []
    /// Rattrapage on this iPhone, day: found. Outside every ranking, never sent to the server.
    private var local: any ProgressRepository
    private var savingAllowed = true
    private var cloudSave: Task<Void, Never>?
    private var glanceLater: Task<Void, Never>?
    init(local: any ProgressRepository = LocalRepository()) {
        if RuntimeFlags.isTesting { self.local = MemoryRepository() } else { self.local = local }
        do { progress = try self.local.load() } catch { savingAllowed = false; self.error = "La sauvegarde locale est illisible. Elle n’a pas été écrasée." }
        if !RuntimeFlags.isTesting, let cached = CardCache.load() { cards = Self.catalogue(community: cached.cards) }
        if RuntimeFlags.isTesting, ProcessInfo.processInfo.arguments.contains("--returning-player") { Self.seedReturningPlayer(&progress); champions = Champions.saved }
        isRestoring = !RuntimeFlags.isTesting && progress.username.isEmpty && FirebaseRepository.hasSignedInUser
        AvatarSign.defisDone = DefiProgress.completedDays(progress)
        // 1.7.1 progression: taken once, at the first launch of a version that has it (a phone that had played keeps every mode).
        if !RuntimeFlags.isTesting, UserDefaults.standard.object(forKey: Self.veteranKey) == nil {
            UserDefaults.standard.set(progress.hasPlayedAFirstGame, forKey: Self.veteranKey)
        }
        // 1.7.2 news (Duel, Grilles en illimité): taken once, at the first launch of 1.7.2; only a phone that had played.
        if !RuntimeFlags.isTesting, UserDefaults.standard.object(forKey: Self.whatsNewKey) == nil {
            UserDefaults.standard.set(progress.hasPlayedAFirstGame, forKey: Self.whatsNewKey)
        }
        whatsNewPending = UserDefaults.standard.bool(forKey: Self.whatsNewKey)
    }

    // MARK: Saving

    /// Saves on the device at once, then in the cloud shortly after (grouping quick successive changes).
    func persist() {
        AvatarSign.defisDone = DefiProgress.completedDays(progress)
        guard savingAllowed else { return }
        do { try local.save(progress) } catch { self.error = "La progression n’a pas pu être enregistrée. Réessayez avant de quitter." }
        scheduleCloudSave()
        // The widget and the reminders a moment later: a found word's animation starts at the same instant.
        glanceLater?.cancel()
        glanceLater = Task { [weak self] in
            try? await Task.sleep(for: .seconds(3))
            guard !Task.isCancelled else { return }
            self?.refreshGlance()
        }
    }
    /// Home screen widget and daily reminders.
    func refreshGlance(force: Bool = false) {
        Reminders.update(progress: progress, streak: official?.currentStreak() ?? progress.streak(), force: force)
    }
    private func scheduleCloudSave() {
        guard let cloud, let uid else { return }
        cloudSave?.cancel()
        cloudSave = Task { [weak self] in
            try? await Task.sleep(for: .seconds(1.5))
            guard !Task.isCancelled, let self, self.uid == uid else { return }
            await self.syncProgress()
        }
    }
    /// Brings the cloud copy and this device together, so a reinstall or a second device finds everything.
    /// The cloud copy is merged in a transaction, never overwritten: games saved by another device in the
    /// meantime are kept. Offline, nothing is written and the next change, launch or return to the app syncs again.
    func syncProgress() async {
        guard let cloud, let uid else { return }
        guard let merged = try? await cloud.saveCloudProgress(progress, uid: uid), self.uid == uid else { return }
        syncedAt = Date()
        adopt(merged)
    }
    /// Takes in what another device saved. Saved on this device only: the cloud already has it.
    private func adopt(_ cloudCopy: CNSNNCore.Progress) {
        let merged = progress.merged(with: cloudCopy)
        // Any change, not only new items: a proposal approved on another phone, a word revealed (audit 6 Dec).
        let encoder = JSONEncoder(); encoder.outputFormatting = .sortedKeys
        guard (try? encoder.encode(merged)) != (try? encoder.encode(progress)) else { return }
        progress = merged
        AvatarSign.defisDone = DefiProgress.completedDays(progress)
        guard savingAllowed else { return }
        try? local.save(progress)
        refreshGlance()
    }

    // MARK: Session

    /// First launch: no question, the player plays at once under an automatic pseudo ("Joueur4821"),
    /// which they can change in Profil (the community rules are accepted then).
    func start() async {
        guard !isBusy else { return }
        isBusy = true
        defer { isBusy = false }
        var name = NameFilter.automatic()
        if let chosen = RuntimeFlags.testPseudo { name = chosen; progress.rulesVersion = CommunityRules.version }
        if let cloud {
            do {
                let profile = try await cloud.bootstrap(username: name, rulesVersion: progress.rulesVersion)
                try activate(profile, preservingGuest: true)
            } catch {
                // Offline, or the free quota used up for today: play as a guest, the account is made at the next launch.
                note(error)
            }
        }
        if uid == nil { progress.username = name }
        // Interface tests: today's word already found, the longest one and in hours, to check the home card fits.
        if RuntimeFlags.isTesting, ProcessInfo.processInfo.arguments.contains("--daily-found"),
           let card = ModeCatalogue.cards.max(by: { $0.wordFull.count < $1.wordFull.count }) {
            progress.attempts.append(Attempt(cardID: card.id, mode: .daily, correct: true, timeMs: 71_485_000, points: 50,
                                             date: Date(), dailyKey: DailySchedule.key()))
        }
        // App Store screenshots: an invented, lively profile with rankings (see ScreenshotDemo).
        if ScreenshotDemo.isActive { ScreenshotDemo.fill(self) }
        persist()
        await refreshAll()
    }
    /// Interface tests (1.7): a player of the previous versions opens the new one, their phone already full: two
    /// months of Mot du jour (hints, misses, catch-ups, older saves without the ranking's time), Classique games,
    /// old crowns with the longest accented names, a Mot d'or badge, and a Grille run with stale indices.
    static func seedReturningPlayer(_ progress: inout CNSNNCore.Progress) {
        let calendar = Calendar(identifier: .gregorian)
        let days = (1...60).map { back -> Attempt in
            let date = calendar.date(byAdding: .day, value: -back, to: Date()) ?? Date()
            return Attempt(cardID: "daily-\(back)", mode: .daily, correct: back % 7 != 0, timeMs: 20_000 + back * 1_337, points: 0, date: date,
                           dailyKey: DailySchedule.key(date), catchUp: back % 5 == 0 ? true : nil, scoreMs: back % 3 == 0 ? nil : 80_000 + back)
        }
        let classic = (1...40).map { i in
            Attempt(cardID: "card-\(i)", mode: .classic, correct: i % 4 != 0, timeMs: 9_000 + i * 700, points: 12, date: Date(timeIntervalSinceNow: -Double(i) * 3_600))
        }
        progress.username = "Œdipe_Éléonore_Çàlà"
        progress.rulesVersion = CommunityRules.version
        progress.attempts = days + classic
        let sinceMonday = (calendar.component(.weekday, from: Date()) + 5) % 7
        let thisMonday = calendar.date(byAdding: .day, value: -sinceMonday, to: Date()) ?? Date()
        let lastMonday = calendar.date(byAdding: .day, value: -7, to: thisMonday) ?? Date()
        Champions(weekMonday: DailySchedule.key(lastMonday), weekUid: "someone", weekName: "Noritchou", tournamentWeek: DailySchedule.key(thisMonday), tournamentUid: "someone-else",
                  tournamentName: "Œdipe_Éléonore_Çà", badges: ["someone": 81]).save()
        DefiRun(day: DailySchedule.key(), startedAt: Date(timeIntervalSinceNow: -600), hints: 2, found: [0, 0, 3, 99, -1]).save(.grid)
    }
    func connectIfConfigured() async {
        defer { isRestoring = false }
        noteOpen()
        guard !RuntimeFlags.isTesting, FirebaseRepository.isConfigured else { return }
        guard !isBusy else { return }
        isBusy = true
        defer { isBusy = false }
        cloud = FirebaseRepository()
        guard !progress.username.isEmpty || cloud!.hasCurrentUser else { return }
        do {
            let profile = try await cloud!.bootstrap(username: progress.username.isEmpty ? FirebaseRepository.fallbackName() : progress.username)
            try activate(profile, preservingGuest: true)
        } catch CloudError.deletionPending {
            await resumeDeletion(); return
        } catch {
            // Offline launches stay quiet: Classique works and the home screen says it is offline.
            note(error)
            if ![CloudError.Code.network, .unavailable, .serverFull].contains(CloudError.code(error)), !(error is CloudError) { self.error = CloudError.message(error) }
            return
        }
        await refreshAll()
    }
    /// Everything that follows a successful sign-in.
    func refreshAll() async {
        await syncProgress()
        await refreshCards()
        await refreshDailyChallenge()
        await finishPendingDaily()
        await refreshOfficial()
        await refreshChallenges()
        isAdmin = (try? await cloud?.isAdmin()) ?? false
        if let cloud, let uid { isSuspended = (try? await cloud.isSuspended(uid: uid)) ?? isSuspended }
        sendUsage()
    }
    static let refusedName = "Ce pseudo n’est pas autorisé. Choisissez-en un autre."
    static let suspendedText = "Votre compte est suspendu par la modération : le mot du jour classé, les propositions et les signalements ne sont plus disponibles. Contactez le support depuis votre profil."

    func activate(_ profile: CloudProfile, preservingGuest: Bool) throws {
        if uid != profile.uid {
            let archive = LocalRepository(scope: profile.uid)
            let restored = try archive.load()
            if !restored.username.isEmpty { progress = preservingGuest ? restored.merged(with: progress) : restored }
            else if !preservingGuest { progress = CNSNNCore.Progress() }
            local = archive
        }
        uid = profile.uid; isAnonymous = profile.anonymous; email = profile.email
        progress.username = profile.username; persist()
    }
    func signOut() throws {
        // Keep the current per-UID archive for a future login on this device.
        persist()
        cloudSave?.cancel()
        try cloud?.signOut()
        resetToGuest()
    }
    private func resetToGuest() {
        ModeRunStore.clearAll()
        // A Grille or Phrase started by the account that leaves never goes on to the next one (Yasin, 5 Dec).
        Self.clearDefiRuns()
        uid = nil; isAnonymous = true; email = nil; isAdmin = false; isSuspended = false; official = nil; challenges = []; challengesReadAt = nil; rankings = Rankings()
        friendRequestsIn = []; friendRequestsSent = []
        ChallengeWatch.setActive(false)
        progress = CNSNNCore.Progress(); cards = SeedCards.all + ExtraCards.all
        local = LocalRepository(); persist()
    }

    /// A Grille or Phrase in progress (catch-ups too) belongs to the player who started it.
    private static func clearDefiRuns() {
        for kind in DefiKind.allCases { for catchUp in [false, true] { UserDefaults.standard.removeObject(forKey: DefiRun.key(kind, catchUp: catchUp)) } }
    }

    // MARK: Accounts

    /// Saves the guest as a permanent account (same UID, nothing moves).
    func createAccount(email: String, password: String) async throws {
        guard let cloud else { return }
        let profile = try await cloud.createPermanentAccount(email: email, password: password)
        try activate(profile, preservingGuest: true)
        await refreshAll()
    }
    /// Switches to an existing account. The guest's practice games on this iPhone join that account;
    /// official daily results stay with the profile that played them.
    func signIn(email: String, password: String) async throws {
        guard let cloud else { return }
        var guestPractice = progress
        guestPractice.attempts = guestPractice.attempts.filter { $0.mode == .classic }
        guestPractice.dailyStarted = [:]; guestPractice.dailyStartedAt = [:]; guestPractice.submissions = []
        // The guest's Grille and Phrase du jour are on the ranking under the guest's name: they stay with it, like its Mots du jour
        // (Yasin, 6 Dec: Poupoutch showed them done but was on no ranking, and could not play them again).
        guestPractice.defi = nil
        persist()
        let profile: CloudProfile
        do { profile = try await cloud.signIn(email: email, password: password) }
        catch CloudError.deletionPending { await resumeDeletion(); return }
        try activate(profile, preservingGuest: false)
        // The guest's unfinished Grille or Phrase does not go on under the account (Yasin, 7 Dec: Poupoutch found
        // the guest's grid at the mystery word and its Phrase with 4 words shown).
        Self.clearDefiRuns()
        progress = progress.merged(with: guestPractice)
        progress.username = profile.username
        persist()
        await refreshAll()
        // The colour chosen on the account's other phone, published with its totals.
        if let color = official?.avatar {
            UserDefaults.standard.set(color, forKey: CNSNNTheme.avatarKey)
            UserDefaults.standard.set(official?.sign, forKey: CNSNNTheme.signKey)
        }
    }
    /// Deletes the account and everything stored for it, online and on this iPhone.
    func deleteAccount(password: String?) async throws {
        guard let cloud, let uid else { return }
        cloudSave?.cancel()
        try await cloud.deleteAccount(uid: uid, password: password)
        LocalRepository(scope: uid).erase()
        LocalRepository().erase()
        ChallengeCache.clear(uid: uid)
        DuelCache.clear(uid: uid)
        UserDefaults.standard.removeObject(forKey: CNSNNTheme.avatarKey)
        UserDefaults.standard.removeObject(forKey: CNSNNTheme.signKey)
        resetToGuest()
    }

    /// Finishes a deletion that was cut off halfway (the profile is gone, the tombstone is there):
    /// at launch, or when the player signs in again. Nothing is brought back.
    func resumeDeletion() async {
        guard let cloud, let id = cloud.currentUID else { return }
        do {
            try await cloud.deleteAccount(uid: id, password: nil)
            error = "La suppression de votre compte est terminée."
        } catch where CloudError.code(error) == .requiresRecentLogin {
            // The data is gone; only the sign-in remains, and Firebase wants a fresh password for it.
            try? cloud.signOut()
            self.error = "Vos données sont supprimées. Reconnectez-vous une fois avec votre email pour supprimer aussi le compte."
        } catch {
            Diagnostics.report(error)
            // Offline: still signed in, so the next launch tries again.
            self.error = "La suppression de votre compte n’est pas terminée. Elle reprendra au prochain lancement avec du réseau."
            return
        }
        LocalRepository(scope: id).erase()
        ChallengeCache.clear(uid: id)
        DuelCache.clear(uid: id)
        UserDefaults.standard.removeObject(forKey: CNSNNTheme.avatarKey)
        UserDefaults.standard.removeObject(forKey: CNSNNTheme.signKey)
        resetToGuest()
    }

    // MARK: Profile and catalogue

    /// `quiet`: the problem is only returned (said by the caller), not shown in the app's alert.
    @discardableResult func rename(_ name: String, quiet: Bool = false) async -> String? {
        let name = name.trimmingCharacters(in: .whitespacesAndNewlines)
        func fail(_ message: String) -> String { if !quiet { error = message }; return message }
        guard (2...20).contains(name.count) else { return fail("Le pseudo doit contenir 2 à 20 caractères.") }
        guard NameFilter.isAllowed(name) else { return fail(AppState.refusedName) }
        do {
            if let cloud, let uid { try await cloud.rename(uid: uid, username: name) }
            progress.username = name
            persist()
            // The kept rankings still show the old pseudo: read them again.
            rankings.readAt = [:]
            if let uid { challenges = challenges.map { $0.renaming([uid: name]) } }
            await refreshOfficial()
            return nil
        } catch { return fail(CloudError.message(error)) }
    }
    /// Classic plays the built-in cards plus every approved community card. The community cards are kept
    /// on this device and downloaded again only when a moderator changed the catalogue (`meta/cards`),
    /// so a launch costs one read instead of one per card on the free plan. A player downloads them at most
    /// every 12 hours (a busy moderation day would otherwise cost every player the whole catalogue each time);
    /// the moderator (`force`) sees a change at once.
    func refreshCards(force: Bool = false) async {
        guard let cloud, uid != nil else { return }
        do {
            let cached = CardCache.load()
            if !force, let cached, Date().timeIntervalSince(cached.savedAt) < 12 * 3600 { cards = Self.catalogue(community: cached.cards); return }
            let version = try await cloud.cardsVersion()
            if let cached, cached.isCurrent(version: version) {
                if version != nil { CardCache.save(CardCache(version: cached.version, savedAt: Date(), cards: cached.cards)) }
                cards = Self.catalogue(community: cached.cards); return
            }
            let community = try await cloud.cards()
            CardCache.save(CardCache(version: version ?? 0, savedAt: Date(), cards: community))
            cards = Self.catalogue(community: community)
        } catch { /* Offline: the cards kept on this device remain. */ }
    }
    private static func catalogue(community: [Card]) -> [Card] {
        let known = Set((SeedCards.all + ExtraCards.all).map { WordEngine.normalize($0.wordFull) } + DailyPool.all.map { WordEngine.normalize($0.wordFull) })
        return SeedCards.all + ExtraCards.all + community.filter { !known.contains(WordEngine.normalize($0.wordFull)) }
    }

    // MARK: Community rules

    /// The player has a pseudo but has not accepted the current community rules yet.
    /// A player with the automatic pseudo has written nothing others can see: they accept the rules
    /// when they choose a pseudo or propose a word (Profil), not at launch.
    var needsRulesAcceptance: Bool { !progress.username.isEmpty && !NameFilter.isAutomatic(progress.username) && !rulesAccepted }
    var rulesAccepted: Bool { (progress.rulesVersion ?? 0) >= CommunityRules.version }
    func acceptRules() {
        progress.rulesVersion = CommunityRules.version
        persist()
        if let cloud, let uid { cloud.acceptRules(uid: uid, version: CommunityRules.version) }
    }
    /// 1.7.2: the player's latest words found (Mot du jour, Classique), in consonants, for the milestone moment.
    func recentFoundConsonants(limit: Int = 32) -> [String] {
        var list: [String] = []
        for attempt in progress.attempts.reversed() where attempt.correct {
            guard let word = card(id: attempt.cardID)?.wordFull, !word.isEmpty else { continue }
            let consonants = WordEngine.consonants(word)
            if (2...8).contains(consonants.count), !list.contains(consonants) { list.append(consonants) }
            if list.count >= limit { break }
        }
        return list
    }
    func card(id: String) -> Card? {
        if let day = FirebaseRepository.secretDay(cardID: id) { return progress.dailyWords?[day] }
        if let published = publishedDaily, published.card.id == id { return published.card }
        return DailyPool.card(id: id) ?? cards.first(where: { $0.id == id }) ?? ModeCatalogue.cards.first(where: { $0.id == id })
    }

    // MARK: Mot du jour

    func dailyCard(day: String) -> Card? {
        if let published = publishedDaily, published.day == day { return published.card }
        return DailySchedule.dailyCard(forKey: day)
    }
    /// Keeps a secret daily word on this iPhone: masked while playing, revealed once the game is over.
    func storeDailyWord(_ card: Card, day: String) {
        if let known = progress.dailyWords?[day], !known.wordFull.isEmpty, card.wordFull.isEmpty { return }
        var words = progress.dailyWords ?? [:]
        words[day] = card
        progress.dailyWords = words.filter { $0.key >= DailySchedule.key(Date().addingTimeInterval(-400 * 86_400)) }
        persist()
    }
    func refreshDailyChallenge() async {
        let day = DailySchedule.key()
        guard let cloud, uid != nil, let card = try? await cloud.dailyChallenge(day: day) else { return }
        publishedDaily = (day, card)
    }
    /// Publishes results whose finish reached the server but whose result did not (app closed, network lost).
    func finishPendingDaily() async {
        guard let cloud, let uid else { return }
        let now = Date()
        // Yesterday, today, and the days caught up this week whose finish may not have reached the server.
        var days = [DailySchedule.key(DailySchedule.previousDay(now)), DailySchedule.key(now)]
        let week = Set(CatchUp.days(today: DailySchedule.key(now), results: [:], now: now).map(\.key))
        days += progress.attempts.filter { $0.catchUp == true }.compactMap(\.dailyKey).filter { week.contains($0) && !days.contains($0) }
        for day in days {
            guard let session = try? await cloud.dailySession(uid: uid, day: day), session.finished,
                  let official = try? await cloud.publishDailyResult(uid: uid, day: day) else { continue }
            recordOfficial(official)
        }
    }
    func refreshOfficial() async {
        guard let cloud, let uid else { return }
        do {
            if let entry = try await cloud.leaderboardEntry(uid: uid) { official = entry; refreshGlance() }
            serverFullUntil = nil
        } catch { note(error) }
    }

    /// Set when Firestore refused a request as overloaded (RESOURCE_EXHAUSTED): for a few minutes the app
    /// says so once instead of failing everywhere and reads nothing more, then it tries again by itself.
    var serverFullUntil: Date?
    var isServerFull: Bool { serverFullUntil.map { Date() < $0 } ?? false }
    @ObservationIgnored private var serverFullRetry: Task<Void, Never>?
    private func pauseForFullServer() {
        serverFullUntil = Date().addingTimeInterval(CloudError.serverFullPause)
        serverFullRetry?.cancel()
        serverFullRetry = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(CloudError.serverFullPause * 1_000_000_000))
            guard let self, !Task.isCancelled else { return }
            self.serverFullUntil = nil
            // A launch refused by the full server connects again; otherwise the next action simply retries.
            if self.cloud != nil, self.uid == nil, !self.progress.username.isEmpty { await self.connectIfConfigured() }
        }
    }
    func note(_ error: Error, file: String = #fileID, line: Int = #line, function: String = #function) {
        Diagnostics.report(error, file: file, line: line, function: function)
        if CloudError.code(error) == .serverFull { pauseForFullServer() }
    }
    private var syncedAt: Date?
    /// Back in the app: the progress is merged again after a while (changes made here are saved at once),
    /// and a launch refused by a full server tries again once the quota is back.
    func returnToApp() async {
        if cloud != nil, uid == nil, !progress.username.isEmpty, !isServerFull { await connectIfConfigured(); return }
        if let syncedAt, Date().timeIntervalSince(syncedAt) < 600 { return }
        await syncProgress()
    }

    /// The public rankings, kept a few minutes: everybody reads the same lines, so opening the page
    /// again (or switching tabs back and forth) costs nothing until they may have moved.
    struct Rankings {
        var today: [DailyRank] = []
        var players: [LeaderboardEntry] = []
        var fastest: [LeaderboardEntry] = []
        /// The Sprint top 10, and the player's own line and place when it is not in it.
        var sprint: [SprintRecord] = []
        var sprintMine: (record: SprintRecord, rank: Int)?
        /// The Sprint record holder alone, for the home page when the ranking was not read.
        var sprintLeader: SprintRecord?
        var myRank: (rank: Int, players: Int)?
        /// 1.7.1: outside the week's top 25, the 3 players just ahead and the 5 just behind (nil inside it).
        var weekAround: (ahead: [LeaderboardEntry], behind: [LeaderboardEntry])?
        /// Today's place among the players of the day's ranking: nil before today's word, a nil rank when it was lost.
        var dayRank: (rank: Int?, players: Int)?
        /// The day `dayRank` was read for: yesterday's rank never shows on today's card.
        var dayRankDay: String?
        var friends: [FriendStanding] = []
        var friendCode: String?
        /// Friends in the list when it was last read, to notice one who typed my code since.
        var friendCount: Int?
        /// Défi du jour (1.7): the Grille and Phrase rankings (by DefiKind raw value) and my place in each,
        /// by "kind-day" ("12e / 55 joueurs").
        var defiTop: [String: [DefiRank]] = [:]
        var defiPlace: [String: (rank: Int, players: Int)] = [:]
        var readAt: [String: Date] = [:]
    }
    var rankings = Rankings()
    /// Bumped when the server confirms a daily result, so an open ranking reads again at once.
    var rankingsVersion = 0
    /// Bumped when the reminder is turned on outside Profil (the offer after the first daily word):
    /// every page stays alive, so Profil never appears again and must hear it.
    var remindersVersion = 0
    /// A new friend: the friends ranking is read again next time it shows.
    /// A friend link: adds that player as soon as there is an account (a new player picks a pseudo first).
    func acceptFriendInvite() async {
        guard let code = friendInviteCode, let cloud, let uid else { return }
        friendInviteCode = nil
        let me = progress.username.isEmpty ? "Joueur" : progress.username
        do {
            let name = try await cloud.addFriend(code: code, uid: uid, username: me)
            ChallengeWatch.setActive(true)
            forgetFriendsRanking()
            friendInviteResult = name + " fait partie de vos amis."
        } catch { friendInviteResult = CloudError.message(error) }
    }
    /// The colour of a player's avatar: the one chosen in Profil (mine at once, the others' as published with
    /// their lines), or one drawn from the id for a player whose app does not publish it yet.
    func avatar(of player: String, published: Int? = nil) -> Int {
        if player == uid { return CNSNNTheme.savedAvatar }
        if let published { return published }
        if let known = knownAvatars[player] { return known }
        return avatarIndex(player)
    }
    /// The sign in a player's avatar (nil: the initial), like `avatar(of:)`. A line published with a colour
    /// and no sign means the initial.
    func sign(of player: String, color: Int? = nil, published: String? = nil) -> String? {
        if player == uid { return CNSNNTheme.savedSign }
        if player == YoyoBot.uid { return YoyoBot.sign }
        if color != nil { return published }
        return knownLooks[player]?.sign
    }
    /// The colours and signs read with the rankings already on this iPhone (no extra read), for challenges and duels.
    private var knownAvatars: [String: Int] { knownLooks.mapValues { $0.color } }
    private var knownLooks: [String: (color: Int, sign: String?)] {
        var looks: [String: (color: Int, sign: String?)] = [:]
        for entry in rankings.fastest + rankings.players { if let a = entry.avatar { looks[entry.uid] = (a, entry.sign) } }
        for line in rankings.today { if let a = line.avatar { looks[line.uid] = (a, line.sign) } }
        for record in rankings.sprint { if let a = record.avatar { looks[record.uid] = (a, record.sign) } }
        for friend in rankings.friends { if let a = friend.avatar { looks[friend.uid] = (a, friend.sign) } }
        return looks
    }
    private var avatarSync: Task<Void, Never>?
    /// A new colour or sign in Profil: onto the public lines once the player stops tapping (a few small writes, no read).
    func publishAvatar() {
        avatarSync?.cancel()
        guard let cloud, let uid, !isServerFull else { return }
        avatarSync = Task {
            try? await Task.sleep(for: .seconds(2))
            guard !Task.isCancelled else { return }
            cloud.setAvatar(uid: uid, index: CNSNNTheme.savedAvatar, sign: CNSNNTheme.savedSign)
        }
    }
    func forgetFriendsRanking() { rankings.readAt = rankings.readAt.filter { !$0.key.hasPrefix("friends-") } }
    /// Current pseudos, by player: the totals (leaderboard) are renamed with the profile, whereas a
    /// day's result, a challenge or a friend keeps the pseudo of when it was saved.
    var currentNames: [String: String] {
        var names: [String: String] = [:]
        for entry in rankings.fastest + rankings.players { names[entry.uid] = entry.username }
        for friend in rankings.friends { names[friend.uid] = friend.username }
        if let official { names[official.uid] = official.username }
        if let uid, !progress.username.isEmpty { names[uid] = progress.username }
        return names
    }
    /// Whether a ranking needs reading: after 3 minutes, or 30 seconds when the player pulls to refresh.
    /// The player's own result shows at once: its confirmation forgets the kept rankings (recordOfficial).
    func rankingIsStale(_ key: String, force: Bool) -> Bool {
        guard !isServerFull else { return false }
        guard let at = rankings.readAt[key] else { return true }
        return Date().timeIntervalSince(at) > (force ? Self.rankingRefreshSeconds : Self.rankingKeepSeconds)
    }
    static let rankingKeepSeconds: TimeInterval = 180
    /// The Sprint ranking moves little: kept 5 minutes, even when arriving on the page. A pull to refresh
    /// reads it again after 30 s, and a new record of the player's own at once.
    func sprintRankingIsStale(pulled: Bool) -> Bool {
        guard !isServerFull else { return false }
        guard let at = rankings.readAt["sprint"] else { return true }
        return Date().timeIntervalSince(at) > (pulled ? Self.rankingRefreshSeconds : Self.sprintKeepSeconds)
    }
    static let sprintKeepSeconds: TimeInterval = 300
    /// The Sprint record holder, shown with a crown on the home page's Sprint card.
    var sprintLeader: SprintRecord? {
        let ranking = rankings.readAt["sprint"] ?? .distantPast, leader = rankings.readAt["sprintLeader"] ?? .distantPast
        return ranking >= leader ? rankings.sprint.first : rankings.sprintLeader
    }
    /// Reads the record holder for the home page: 2 reads at most every 15 minutes, none when the
    /// Sprint ranking was read in the last 5 minutes (its first line is the holder).
    func refreshSprintLeader() async {
        guard let cloud, uid != nil, sprintRankingIsStale(pulled: false) else { return }
        if let at = rankings.readAt["sprintLeader"], Date().timeIntervalSince(at) < 900 { return }
        guard let top = try? await cloud.sprintTop(limit: 1) else { return }
        rankings.sprintLeader = top.first
        rankings.readAt["sprintLeader"] = Date()
    }
    static let rankingRefreshSeconds: TimeInterval = 30

    /// Today's rank on the home page's daily card ("12e / 140 joueurs"): one read and two counts, at most
    /// every 3 minutes, and again as soon as the server confirms a result (`record` clears `readAt`).
    func refreshHomeDayRank() async {
        if ScreenshotDemo.isActive { return }
        let day = DailySchedule.key()
        guard let cloud, let uid, !isServerFull, progress.attempts.contains(where: { $0.dailyKey == day }) else { return }
        if rankings.dayRankDay == day, let at = rankings.readAt["homeDayRank"], Date().timeIntervalSince(at) < Self.rankingKeepSeconds { return }
        guard let read = try? await cloud.dayRank(uid: uid, day: day) else { return }
        rankings.dayRank = read; rankings.dayRankDay = day
        rankings.readAt["homeDayRank"] = Date()
    }
    /// Today's rank, only when it was read today.
    func homeDayRank(day: String) -> (rank: Int?, players: Int)? { rankings.dayRankDay == day ? rankings.dayRank : nil }

    /// The crowns of the home page, kept on the phone so they show at once; read again every 6 hours.
    var champions: Champions? = Champions.saved
    private var championsReadAt: Date?
    func refreshChampions() async {
        if ScreenshotDemo.isActive { champions = ScreenshotDemo.duelActive ? ScreenshotDemo.champions : nil; return }
        guard let cloud, uid != nil, !isServerFull else { return }
        if let at = championsReadAt, Date().timeIntervalSince(at) < 6 * 3600 { return }
        guard let read = try? await cloud.champions() else { return }
        champions = read; championsReadAt = Date(); read.save()
    }

    // MARK: Update prompt and message of CNSNN (1.7.2, Yasin 20-21 Dec 2026)

    static let appVersion = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
    /// `meta/app` as last read, kept on the phone so the notice shows at the next launch at once.
    var appConfig: AppConfig? = AppState.savedAppConfig
    private var appConfigReadAt: Date?
    /// The last soft update offered on this phone, and the messages already shown (by id).
    var updateSeen: String? = UserDefaults.standard.string(forKey: "cnsnn.update.seen")
    var messagesSeen = Set(UserDefaults.standard.stringArray(forKey: "cnsnn.messages.seen") ?? [])
    private static let appConfigKey = "cnsnn.appConfig"
    private static var savedAppConfig: AppConfig? {
        UserDefaults.standard.data(forKey: appConfigKey).flatMap { try? JSONDecoder().decode(AppConfig.self, from: $0) }
    }
    /// What to say now: a forced update, Yasin's message, or a new version (see Core/AppNotice.swift).
    var appNotice: AppNotice? {
        guard !RuntimeFlags.isTesting, !ScreenshotDemo.isActive else { return nil }
        let news = whatsNewPending ? AppNotice.news(duelOpen: isOpen(.duel), gridsOpen: isOpen(.duo)) : nil
        return AppNotice.next(config: appConfig, version: Self.appVersion, platform: "ios", uid: uid, today: DailySchedule.key(),
                              updateSeen: updateSeen, messagesSeen: messagesSeen, whatsNew: news)
    }
    /// 1.7.2: true while this phone, which played before 1.7.2, has not seen the news yet (false once seen).
    static let whatsNewKey = "cnsnn.whatsNew.1.7.2"
    var whatsNewPending = false
    /// "Voir" on the news: the home page goes down to "Jouer aussi" (HomeView), the new cards say NOUVEAU.
    var showModes = false
    func markSeen(_ notice: AppNotice) {
        switch notice {
        case .forced: break
        case .update(let latest):
            updateSeen = latest; UserDefaults.standard.set(latest, forKey: "cnsnn.update.seen")
        case .message(let message):
            messagesSeen.insert(message.id)
            UserDefaults.standard.set(Array(messagesSeen.suffix(50)), forKey: "cnsnn.messages.seen")
        case .whatsNew:
            whatsNewPending = false; UserDefaults.standard.set(false, forKey: Self.whatsNewKey)
        }
    }
    /// One read of `meta/app`, at most every 6 hours, and the app version written on the profile once per version.
    func refreshAppConfig() async {
        guard let cloud, let uid, !isServerFull, !RuntimeFlags.isTesting, !ScreenshotDemo.isActive else { return }
        let sent = "\(uid)|\(Self.appVersion)"
        if UserDefaults.standard.string(forKey: "cnsnn.appVersion.sent") != sent, !Self.appVersion.isEmpty,
           (try? await cloud.reportAppVersion(uid: uid, version: Self.appVersion)) != nil {
            UserDefaults.standard.set(sent, forKey: "cnsnn.appVersion.sent")
        }
        if let at = appConfigReadAt, Date().timeIntervalSince(at) < 6 * 3600 { return }
        guard let read = try? await cloud.appConfig() else { return }
        appConfig = read; appConfigReadAt = Date()
        UserDefaults.standard.set(try? JSONEncoder().encode(read), forKey: Self.appConfigKey)
    }

    // MARK: Results

    func record(_ attempt: Attempt) {
        guard attempt.dailyKey == nil || !progress.attempts.contains(where: { $0.dailyKey == attempt.dailyKey }) else { return }
        if attempt.dailyKey != nil { rankings.readAt = [:] }
        progress.attempts.append(attempt)
        progress.recentCards.removeAll { $0 == attempt.cardID }
        progress.recentCards.append(attempt.cardID)
        progress.recentCards = Array(progress.recentCards.suffix(CardPicker.memory))
        persist()
        notePlayed(attempt.mode == .daily ? "daily" : "classic")
    }
    /// This week's daily words, Monday to Sunday: found, lost, to catch up, today, coming.
    func dailyWeek(now: Date = Date()) -> [CatchUp.Day] {
        CatchUp.week(today: DailySchedule.key(now), results: dailyResults, now: now)
    }
    /// The week's daily words before today: played on time, caught up, or still to catch up.
    func catchUpDays(now: Date = Date()) -> [CatchUp.Day] {
        CatchUp.days(today: DailySchedule.key(now), results: dailyResults, now: now)
    }
    /// Day to found, for every daily word played on this account.
    private var dailyResults: [String: Bool] {
        Dictionary(progress.attempts.compactMap { a in a.dailyKey.map { ($0, a.correct) } }, uniquingKeysWith: { first, _ in first })
    }
    /// The server's result replaces this device's measurement for that day.
    func recordOfficial(_ attempt: Attempt) {
        guard let day = attempt.dailyKey else { return }
        rankings.readAt = [:]; rankingsVersion += 1
        if let index = progress.attempts.firstIndex(where: { $0.dailyKey == day }) {
            var official = attempt
            official.id = progress.attempts[index].id
            progress.attempts[index] = official
            persist()
        } else {
            record(attempt)
        }
    }

    // MARK: Sprint, Survie, Double sens

    /// Adds a finished game to the personal records (never to the official leaderboard), saves it on
    /// this device and soon in the cloud. Returns the records it beat.
    /// `seen`: the game's cards (Sprint, Survie), kept with the account so the next games avoid them.
    @discardableResult func recordMode(_ mode: PlayMode, best: [String: Int], add: [String: Int], seen: [String] = []) -> Set<String> {
        let beaten = progress.recordMode(mode, best: best, add: add, device: ModeRunStore.deviceID)
        if !seen.isEmpty {
            progress.seenCards = SeenCards.combine(progress.seenCards ?? [], ModeRunStore.recent(mode), seen)
            ModeRunStore.remember(seen, mode: mode)
        }
        persist()
        notePlayed(mode.rawValue)
        return beaten
    }
    /// A Sprint whose app was closed during play is over: it counts as it stood (its clock never stops).
    func finishInterruptedSprint() {
        guard let run = ModeRunStore.load(.sprint), var game = run.sprint else { return }
        ModeRunStore.clear(.sprint)
        game.stop()
        recordMode(.sprint, best: game.records.best, add: game.records.add, seen: game.used)
    }
    /// The score of the last Sprint on its way to the ranking. The next game's start waits for it: a
    /// quick « Rejouer » used to move the game's start on the server before the score got there, and
    /// the rules then refused the score (it no longer came from the game just started).
    private var sprintPublishing: Task<Void, Never>?
    /// A Sprint starts: the server notes the time, so the score can go on the Sprint ranking at the end.
    func startSprintRun() {
        guard let cloud, let uid, !isSuspended, !isServerFull else { return }
        guard let pending = sprintPublishing else { cloud.startSprint(uid: uid); return }
        Task { await pending.value; cloud.startSprint(uid: uid) }
    }
    /// A Sprint ended on time: a new best goes on the Sprint ranking (the rules check the game).
    /// Best effort: offline, or a game that started offline, simply stays a personal record.
    func publishSprint(found: Int) {
        guard let cloud, let uid, !isSuspended, !isServerFull, found > 0 else { return }
        let name = progress.username.isEmpty ? "Joueur" : progress.username
        // Also called as the app leaves the screen: iOS gives it a few seconds to reach the server.
        let background = UIApplication.shared.beginBackgroundTask(withName: "sprint", expirationHandler: nil)
        let previous = sprintPublishing
        sprintPublishing = Task {
            defer { UIApplication.shared.endBackgroundTask(background) }
            await previous?.value
            guard (try? await cloud.publishSprint(uid: uid, username: name, found: found)) == true else { return }
            rankings.readAt["sprint"] = nil; rankings.readAt["sprintLeader"] = nil
            Task { await refreshSprintLeader() }
        }
    }

    // MARK: Friend challenges

    private var challengesReadAt: Date?
    /// Reads the challenges of the last two days only (a few documents) and keeps the older ones on
    /// the phone, since a challenge never changes after its 50 hours. The whole list is read on the
    /// first launch and then once a week. Back-to-back calls (home, return to the app) share one read.
    func refreshChallenges(force: Bool = false) async {
        guard let cloud, let uid else { return }
        if !force, let challengesReadAt, Date().timeIntervalSince(challengesReadAt) < 30 { return }
        let now = Int(Date().timeIntervalSince1970 * 1000)
        let cached = ChallengeCache.load(uid: uid)
        let read: [Challenge]
        var fullAt = cached?.fullAtMs ?? 0
        if let cached, now - cached.fullAtMs < ChallengeRules.fullRefreshMs {
            guard let recent = try? await cloud.recentChallenges(uid: uid, nowMs: now) else { return }
            read = ChallengeRules.merge(cached: cached.challenges, recent: recent, nowMs: now)
        } else {
            guard let all = try? await cloud.challenges(uid: uid) else { return }
            read = all; fullAt = now
        }
        guard self.uid == uid else { return }
        let list = read.map { $0.renaming(currentNames) }
        challengesReadAt = Date()
        ChallengeWatch.noteRead()
        ChallengeCache.save(.init(challenges: list, fullAtMs: fullAt), uid: uid)
        challenges = list
        ChallengeWatch.markSeen(list, uid: uid)
        await sendPendingChallenges(list, uid: uid)
        await befriendJoiners(list, uid: uid)
        // Background checks only for players someone can challenge (one read, once a week at most).
        if !list.isEmpty { ChallengeWatch.setActive(true) }
        else if fullAt == now { ChallengeWatch.setActive((try? await cloud.hasFriends(uid: uid)) ?? ChallengeWatch.isActive) }
    }
    /// The challenge the home tile shows: a friend's challenge to play first (the closest deadline),
    /// then one of mine left unfinished, then the latest one waiting for the friend.
    func featuredChallenge(now: Int = Int(Date().timeIntervalSince1970 * 1000)) -> (challenge: Challenge, state: Challenge.State)? {
        guard let uid else { return nil }
        let open = challenges.compactMap { c -> (Challenge, Challenge.State)? in
            let state = c.state(for: uid, now: now)
            if case .over = state { return nil }
            return ChallengeRules.cards(c.cardIds) == nil ? nil : (c, state)
        }
        if let turn = open.filter({ $0.1 == .yourTurn }).min(by: { $0.0.createdMs < $1.0.createdMs }) { return turn }
        if let playing = open.first(where: { $0.1 == .playing }) { return playing }
        return open.first { $0.1 == .waiting }
    }
    // MARK: Friend requests (1.7.3, from a player card)

    /// Sent to me and sent by me, waiting; read with Profil and Mes amis, at most every 2 minutes.
    var friendRequestsIn: [FriendRequest] = []
    var friendRequestsSent: [FriendRequest] = []
    @ObservationIgnored private var friendRequestsRead: (uid: String, at: Date)?
    func refreshFriendRequests(force: Bool = false) async {
        guard let cloud, let uid, !isServerFull else { return }
        if !force, let read = friendRequestsRead, read.uid == uid, Date().timeIntervalSince(read.at) < 120 { return }
        guard let found = try? await cloud.friendRequests(uid: uid), self.uid == uid else { return }
        friendRequestsIn = found.incoming; friendRequestsSent = found.sent
        friendRequestsRead = (uid, Date())
    }
    func sendFriendRequest(to player: String, name: String) async throws {
        guard let cloud, let uid else { throw CloudError.offline }
        if isSuspended { throw CloudError.suspended }
        let mine = FriendRequest(id: uid + "_" + player, from: uid, fromName: progress.username, to: player, toName: name)
        do { try await cloud.sendFriendRequest(uid: uid, username: progress.username, to: player, toName: name) }
        catch where CloudError.code(error) == .permissionDenied {
            // Already sent (from another phone): shown as sent.
        }
        if !friendRequestsSent.contains(mine) { friendRequestsSent.append(mine) }
    }
    func acceptFriendRequest(_ request: FriendRequest) async throws {
        guard let cloud, let uid else { throw CloudError.offline }
        try await cloud.acceptFriendRequest(request, uid: uid, username: progress.username.isEmpty ? "Joueur" : progress.username)
        friendRequestsIn.removeAll { $0.id == request.id }
        rankingsVersion += 1
    }
    func refuseFriendRequest(_ request: FriendRequest) async throws {
        guard let cloud else { throw CloudError.offline }
        try await cloud.dropFriendRequest(request)
        friendRequestsIn.removeAll { $0.id == request.id }
    }
    func challengeTally(friend: String? = nil) -> ChallengeTally {
        guard let uid else { return ChallengeTally() }
        return ChallengeTally.of(challenges, me: uid, friend: friend, now: Int(Date().timeIntervalSince1970 * 1000))
    }
    /// Draws 5 public words (avoiding the player's recent ones) and starts the challenger's clock.
    func sendChallenge(to friend: String, name: String) async throws -> Challenge {
        guard let cloud, let uid else { throw CloudError.offline }
        if isSuspended { throw CloudError.suspended }
        let ids = ChallengeRules.draw(seed: ModeRandom.seed(), recent: progress.recentCards)
        let challenge = try await cloud.createChallenge(uid: uid, username: progress.username, friend: friend, friendName: name, cardIDs: ids)
        challenges.insert(challenge, at: 0)
        ChallengeWatch.setActive(true)
        return challenge
    }
    /// A challenge by link: same words and clock as for a friend, but anyone with the code can join.
    func sendOpenChallenge() async throws -> Challenge {
        guard let cloud, let uid else { throw CloudError.offline }
        if isSuspended { throw CloudError.suspended }
        let ids = ChallengeRules.draw(seed: ModeRandom.seed(), recent: progress.recentCards)
        let challenge = try await cloud.createOpenChallenge(uid: uid, username: progress.username, cardIDs: ids)
        challenges.insert(challenge, at: 0)
        ChallengeWatch.setActive(true)
        return challenge
    }
    /// "Revanche" after a live duel the other player has left: a 48-hour challenge, friend or not.
    func sendRevenge(_ last: LiveDuel) async throws -> Challenge {
        guard let cloud, let uid else { throw CloudError.offline }
        if isSuspended { throw CloudError.suspended }
        let ids = ChallengeRules.draw(seed: ModeRandom.seed(), recent: progress.recentCards)
        let challenge = try await cloud.sendRevenge(last, uid: uid, username: progress.username, cardIDs: ids)
        challenges.insert(challenge, at: 0)
        ChallengeWatch.setActive(true)
        return challenge
    }
    /// Joins a challenge by its code (typed, or from an opened link); its author becomes a friend.
    func joinChallenge(code: String) async throws -> Challenge {
        guard let cloud, let uid else { throw CloudError.offline }
        if isSuspended { throw CloudError.suspended }
        let challenge = try await cloud.joinChallenge(code: code, uid: uid, username: progress.username)
        replace(challenge)
        forgetFriendsRanking()
        ChallengeWatch.setActive(true)
        return challenge
    }
    /// A code typed or opened from a link: a friend challenge (joined here) or a live duel (joined by
    /// its own screen, so the 3-2-1 is not missed).
    enum Invite { case challenge(Challenge), duel(String) }
    func openInvite(code: String) async throws -> Invite {
        guard let cloud, uid != nil else { throw CloudError.offline }
        if isSuspended { throw CloudError.suspended }
        switch try await cloud.inviteTarget(code: code) {
        case .duel(let id): return .duel(id)
        case .challenge: return .challenge(try await joinChallenge(code: code))
        }
    }
    /// A live duel counts as a challenge played in the attendance numbers.
    func noteLiveDuelPlayed() { notePlayed("challenge") }

    /// Whoever joined my challenges by link becomes a friend too, once (remembered on the phone).
    private func befriendJoiners(_ list: [Challenge], uid: String) async {
        guard let cloud else { return }
        let key = "challenge.befriended." + uid
        var done = Set(UserDefaults.standard.stringArray(forKey: key) ?? [])
        for c in list where c.code != nil && c.from.uid == uid && !c.isOpen && !done.contains(c.id) {
            guard (try? await cloud.addFriend(uid: uid, friend: c.to.uid, name: c.to.name)) != nil else { continue }
            done.insert(c.id)
            forgetFriendsRanking()
        }
        UserDefaults.standard.set(Array(done), forKey: key)
    }
    /// Starts (or resumes) my side of a challenge: the friend's clock starts on the server here.
    func startChallenge(_ challenge: Challenge) async throws -> Challenge {
        guard let cloud, let uid else { throw CloudError.offline }
        let fresh = challenge.to.uid == uid ? try await cloud.startChallenge(challenge, uid: uid) : challenge
        replace(fresh)
        ChallengeWatch.setActive(true)
        return fresh
    }
    /// What the server made of a finished challenge game.
    enum ChallengeSend { case confirmed, pending, expired }
    /// Sends the finish, then reads the challenge back: only the server's copy says it counts. Sending
    /// twice is harmless (the rules accept one finish), so a retry after a lost answer is safe.
    func finishChallenge(_ challenge: Challenge, skips: Int, errors: Int) async -> (Challenge, ChallengeSend) {
        guard let cloud, let uid else { return (challenge, .pending) }
        var refused = false
        do { _ = try await cloud.finishChallenge(challenge, uid: uid, skips: skips, errors: errors) }
        catch { refused = CloudError.code(error) == .permissionDenied }
        guard let fresh = try? await cloud.challenge(id: challenge.id) else { return (challenge, .pending) }
        replace(fresh)
        if fresh.mine(uid).finished {
            if !challenge.mine(uid).finished { notePlayed("challenge") }
            return (fresh, .confirmed)
        }
        if refused && Int(Date().timeIntervalSince1970 * 1000) >= fresh.finishDeadlineMs() { return (fresh, .expired) }
        return (fresh, .pending)
    }
    /// Finished games the server has not confirmed yet (network lost, app closed): sent again.
    private func sendPendingChallenges(_ list: [Challenge], uid: String) async {
        for challenge in list where !challenge.mine(uid).finished {
            guard let run = ChallengeStore.load(challenge.id), run.game.finished else { continue }
            let (_, outcome) = await finishChallenge(challenge, skips: run.game.skips, errors: run.game.errors)
            if outcome != .pending { ChallengeStore.clear(challenge.id) }
        }
    }
    private func replace(_ challenge: Challenge) {
        if let index = challenges.firstIndex(where: { $0.id == challenge.id }) { challenges[index] = challenge } else { challenges.insert(challenge, at: 0) }
    }

    // MARK: Attendance

    /// Anonymous counts for the admins' attendance page (Core/Usage.swift): kept on this iPhone, never
    /// tied to the account, and sent as a few increments at a time.
    private static let usageKey = "usage.tally"
    @ObservationIgnored private var usage = UserDefaults.standard.data(forKey: AppState.usageKey).flatMap { try? JSONDecoder().decode(UsageTally.self, from: $0) } ?? UsageTally()
    private var countsUsage: Bool { !RuntimeFlags.isTesting }
    /// The app is on screen (launch, or back from the background): counted once a day.
    func noteOpen() {
        guard countsUsage else { return }
        usage.open(day: DailySchedule.key(), platform: "Ios", returning: !progress.username.isEmpty || !progress.attempts.isEmpty)
        saveUsage()
    }
    private func notePlayed(_ mode: String) {
        guard countsUsage else { return }
        usage.play(mode, day: DailySchedule.key())
        saveUsage()
    }
    /// Sends what is waiting: once signed in, and when the app leaves the screen (one write a day or so).
    /// While the free quota is used up, the counts wait on the phone.
    func sendUsage() {
        guard countsUsage, let cloud, !isServerFull else { return }
        let counts = usage.take(oldest: DailySchedule.key(Date().addingTimeInterval(-3 * 86_400)), signedIn: uid != nil)
        guard !counts.isEmpty else { return }
        saveUsage()
        // Sent as the app leaves the screen: without asking iOS for a few seconds, the write often waits
        // on the iPhone until the next launch, and the counts of a past day arrive days later.
        let background = UIApplication.shared.beginBackgroundTask(withName: "usage", expirationHandler: nil)
        Task {
            await cloud.addUsage(counts)
            UIApplication.shared.endBackgroundTask(background)
        }
    }
    private func saveUsage() { UserDefaults.standard.set(try? JSONEncoder().encode(usage), forKey: Self.usageKey) }

    // MARK: Community

    func submit(_ card: Card) async -> Bool {
        do {
            var stored = card
            let word = WordEngine.normalize(card.wordFull)
            if (cards + DailyPool.all).contains(where: { WordEngine.normalize($0.wordFull) == word }) { throw CloudError.wordInGame }
            if cloud != nil && uid == nil { throw CloudError.offline }
            if let cloud, let uid { stored = try await cloud.submit(card: card, uid: uid) }
            else if progress.submissions.contains(where: { WordEngine.normalize($0.card.wordFull) == WordEngine.normalize(card.wordFull) }) {
                throw CloudError.duplicateWord
            }
            progress.submissions.append(Submission(card: stored)); persist(); return true
        } catch { self.error = CloudError.message(error); return false }
    }
    func refreshSubmissions() async {
        guard let cloud, let uid else { return }
        do { progress.submissions = try await cloud.submissions(uid: uid); persist() }
        catch { /* Offline: keep the last known statuses. */ }
    }
}

/// The crowns: last week's number 1 of the Mot du jour (on the daily card) and the winner of the last
/// tournament (on the TOURNOI card). Written each morning by Firebase/tools/champions.mjs.
struct Champions: Codable, Equatable {
    var weekMonday: String
    var weekUid: String
    var weekName: String
    var tournamentWeek: String
    var tournamentUid: String
    var tournamentName: String
    /// 1.7.1 (Yasin 14 Dec): the badge of the Mots du jour by uid, level (1 Bronze I … 18 Légende III) * 2 + 1 if the
    /// player found last week's Mot d'or (champions.mjs dailyBadges, counted each Monday).
    var badges: [String: Int]? = nil

    /// A player's badge level and Mot d'or sparkle, nil without one.
    func badge(_ uid: String) -> (badge: Int, sparkle: Bool)? {
        guard let code = badges?[uid], code / 2 > 0 else { return nil }
        return (min(code / 2, DailyBadge.tiers.count), code % 2 == 1)
    }
    /// Last week's number 1, only during the week after.
    func weekCrown(today: String) -> (uid: String, name: String)? {
        guard !weekUid.isEmpty, let week = DailyScore.weekIndex(weekMonday), let now = DailyScore.weekIndex(today), week == now - 1 else { return nil }
        return (weekUid, weekName)
    }
    /// The last tournament's winner, for three weeks at most (a week without a tournament keeps the crown).
    func tournamentCrown(nowMs: Int) -> (uid: String, name: String)? {
        guard !tournamentUid.isEmpty, let start = TournamentRules.deadlineMs(week: tournamentWeek),
              nowMs - start < 21 * TournamentRules.dayMs else { return nil }
        return (tournamentUid, tournamentName)
    }

    private static let key = "cnsnn.champions"
    static var saved: Champions? { UserDefaults.standard.data(forKey: key).flatMap { try? JSONDecoder().decode(Champions.self, from: $0) } }
    func save() { if let data = try? JSONEncoder().encode(self) { UserDefaults.standard.set(data, forKey: Self.key) } }
}

// MARK: - Progression (1.7.1)

extension AppState {
    static let veteranKey = "cnsnn.progression.veteran"
    /// This phone had already played before 1.7.1. Interface tests play as such a player, unless
    /// `--new-player` asks for the locked modes.
    var veteranHere: Bool {
        if RuntimeFlags.isTesting { return !ProcessInfo.processInfo.arguments.contains("--new-player") }
        return UserDefaults.standard.bool(forKey: Self.veteranKey)
    }
    var wordsFound: Int { Progression.wordsFound(progress) }
    func isOpen(_ item: Unlockable) -> Bool { Progression.isOpen(item, progress: progress, veteranHere: veteranHere) }
    func wordsLeft(_ item: Unlockable) -> Int { Progression.wordsLeft(item, progress: progress, veteranHere: veteranHere) }
    /// What is open and reached now, taken when a game opens: what differs when it closes is celebrated.
    func progressionSnapshot() -> (unlocks: Set<String>, milestone: Int) { Progression.initialSeen(progress, veteranHere: veteranHere) }
    func progressionMoments(since snapshot: (unlocks: Set<String>, milestone: Int)) -> [Progression.Moment] {
        Progression.pending(progress, veteranHere: veteranHere, seenUnlocks: snapshot.unlocks, seenMilestone: snapshot.milestone)
    }
}
