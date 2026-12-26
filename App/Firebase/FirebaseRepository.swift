import Foundation
import FirebaseCore
import FirebaseAppCheck
import FirebaseAuth
import FirebaseFirestore
import CNSNNCore

struct CloudProfile { let uid: String; let anonymous: Bool; let username: String; var email: String? = nil }
struct CardReport: Identifiable { let id: String; let cardID: String; let reason: String; var word: String? }
/// A pseudo reported from the leaderboard.
struct PlayerReport: Identifiable { let id: String; let playerID: String; let username: String; let reason: String }
/// A player a moderator suspended.
struct SuspendedPlayer: Identifiable { let id: String; let username: String; let reason: String }
/// A player's best Sprint (`sprintRecords/{uid}`): words found in 90 s, checked by the server since 1.3.1.
struct SprintRecord: Identifiable, Equatable { var id: String { uid }; let uid: String; let username: String; let best: Int; var avatar: Int? = nil; var sign: String? = nil }
/// One line of a Défi ranking (Grille or Phrase du jour): the time with the hints' penalty.
struct DefiRank: Identifiable, Equatable { var id: String { uid }; let uid: String; let username: String; let timeMs: Int; let hints: Int; var avatar: Int? = nil; var sign: String? = nil }
/// One day of anonymous attendance (`stats/{day}`): counter name to value.
struct DayUsage: Identifiable { var id: String { day }; let day: String; let counts: [String: Int] }

/// Official totals of one player (`leaderboard/{uid}`), only ever moved by the security rules' checks.
struct LeaderboardEntry: Identifiable, Equatable {
    var id: String { uid }
    let uid: String
    let username: String
    let played: Int
    let wins: Int
    let streak: Int
    let bestStreak: Int
    let bestTimeMs: Int?
    let lastWinDay: String
    var month = 0
    /// Ten minutes per day of the month minus this, the month's total time (see DailyScore).
    var monthSaved = 0
    var monthPlayed = 0
    var monthTally: DailyScore.Month { DailyScore.Month(month: month, saved: monthSaved, played: monthPlayed) }
    /// The month's total time on `day` (lower is better), nil when the player has not played this month.
    func monthTotal(on day: String = DailySchedule.key()) -> Int? {
        guard month > 0, month == DailyScore.monthIndex(day) else { return nil }
        return DailyScore.monthTotal(saved: monthSaved, days: DailyScore.dayOfMonth(day))
    }
    var week = 0
    var weekFound = 0
    /// Total time of the words found this week, hint minutes included.
    var weekTimeMs = 0
    var weekPlayed = 0
    var weekTally: DailyScore.Week { DailyScore.Week(week: week, found: weekFound, timeMs: weekTimeMs, played: weekPlayed) }
    /// This week's tally on `day`, nil when the player has not played this week (or only with an older app).
    func thisWeek(on day: String = DailySchedule.key()) -> DailyScore.Week? {
        guard week > 0, week == DailyScore.weekIndex(day) else { return nil }
        return weekTally
    }
    /// Streak freezes (1.6, `Freeze`); nil on a line written by an older app.
    var freezes: Int? = nil
    /// Days saved by a spent freeze.
    var frozen: [String] = []
    /// The colour chosen in Profil (1.7, `Palette.avatars`); nil on a line written by an older app.
    var avatar: Int? = nil
    /// The sign chosen in Profil (1.7, `AvatarSign`); nil for the pseudo's initial.
    var sign: String? = nil
    /// The stored streak counts while the last win is today or yesterday, or a freeze can still cover the gap.
    func currentStreak(at date: Date = Date()) -> Int {
        lastWinDay == DailySchedule.key(date) || lastWinDay == DailySchedule.key(DailySchedule.previousDay(date))
            || Freeze.use(have: freezes ?? 0, lastWin: lastWinDay, day: DailySchedule.key(date)) > 0 ? streak : 0
    }
    /// Days counted as played for the Mot d'or: those saved by a freeze, and those a win today would save (`lostToday`: not any more).
    func frozenDays(today: String, lostToday: Bool = false) -> Set<String> {
        Set(frozen).union(lostToday ? [] : Freeze.days(Freeze.use(have: freezes ?? 0, lastWin: lastWinDay, day: today), before: today))
    }
    var successRate: Double { played == 0 ? 0 : Double(wins) / Double(played) }
}

/// One line of the friends ranking: the week's tally and today's Mot du jour, when played.
/// A friend request waiting (1.7.3): id "from_to".
struct FriendRequest: Identifiable, Equatable { let id: String; let from: String; let fromName: String; let to: String; let toName: String }
struct FriendStanding: Identifiable, Equatable {
    var id: String { uid }
    let uid: String
    let username: String
    /// The week's words found and time, nil when not played this week.
    let week: DailyScore.Week?
    let streak: Int
    let today: Attempt?
    /// Wrong guesses on today's word, when the player has a result.
    var todayWrong: Int? = nil
    var todayHint = false
    var todayVowels = false
    var todayLetters = 0
    /// The colour chosen in Profil, nil when unknown (older app).
    var avatar: Int? = nil
    var sign: String? = nil
    /// Today's time with the hints (10 min when lost).
    var todayScoreMs: Int? { today.map { DailyScore.scoreMs(timeMs: $0.timeMs, usedHint: todayHint, usedVowels: todayVowels, letters: todayLetters, correct: $0.correct) } }

    static func == (a: FriendStanding, b: FriendStanding) -> Bool {
        a.uid == b.uid && a.username == b.username && a.avatar == b.avatar && a.sign == b.sign && a.week == b.week && a.streak == b.streak
            && a.today?.timeMs == b.today?.timeMs && a.today?.correct == b.today?.correct && a.todayHint == b.todayHint && a.todayVowels == b.todayVowels && a.todayLetters == b.todayLetters
    }
    /// Found today first (fastest first, hint minute included), then the others by the week's ranking.
    static func ordered(_ rows: [FriendStanding]) -> [FriendStanding] {
        rows.sorted { a, b in
            let fa = a.today?.correct == true, fb = b.today?.correct == true
            if fa != fb { return fa }
            if fa, let ta = a.todayScoreMs, let tb = b.todayScoreMs, ta != tb { return ta < tb }
            if a.week?.rank != b.week?.rank { return (a.week?.rank ?? .min) > (b.week?.rank ?? .min) }
            return a.username.localizedCaseInsensitiveCompare(b.username) == .orderedAscending
        }
    }
}

/// One line of the day's ranking.
struct DailyRank: Identifiable, Equatable {
    var id: String { uid }
    let uid: String
    let username: String
    let timeMs: Int
    let usedHint: Bool
    var wrongAnswers = 0
    var usedVowels = false
    /// Vowels placed in the word by the hints after the sentence (30 s each).
    var usedLetters = 0
    /// The last hint revealed the word: ranked after every found word, by time.
    var revealed = false
    /// The colour chosen in Profil, nil when unknown (older app).
    var avatar: Int? = nil
    var sign: String? = nil
    /// The time that ranks: the vowels add 30 s, the sentence a minute in all, each placed vowel 30 s.
    var scoreMs: Int { DailyScore.scoreMs(timeMs: timeMs, usedHint: usedHint, usedVowels: usedVowels, letters: usedLetters, correct: true) }
}

/// Where a finished daily result stands among today's players. Suspended players are left out,
/// as in the ranking.
struct DailyStanding: Equatable {
    let rank: Int?
    /// "3e sur 4": after a found word, everyone who played today's word (found, revealed or lost), like
    /// the Classement tile; after a loss, the players who found it.
    let players: Int
    /// Share of the other players this result beat (slower or not found). Nil when alone.
    let beatenPercent: Int?
    /// Everyone who played today, found or not ("5 joueurs ont tenté ce mot").
    var tried = 0
    /// "Top X %" badge: the share of today's players at or above this rank, rounded up to
    /// 1, 5, 10, 25 or 50 %. Nil for the fastest player (shown as number 1) and the slower half.
    /// What the end of a found Mot du jour celebrates, always something positive (nobody gets a « 90e sur 90 »):
    /// the place for the faster half (everyone under 20 players), the share of players beaten up to the 75 %
    /// mark, then « Bien joué ! » with the time and the streak.
    enum Reveal: Equatable { case place, beaten(Int), bravo }
    var reveal: Reveal {
        guard let rank else { return .bravo }
        if players < 20 || rank * 2 <= players { return .place }
        if rank * 4 <= players * 3, let beaten = beatenPercent, beaten > 0 { return .beaten(beaten) }
        return .bravo
    }

    var topPercent: Int? {
        guard let rank, rank > 1, players > 1 else { return nil }
        let share = Double(rank) * 100 / Double(players)
        return [1, 5, 10, 25, 50].first { share <= Double($0) }
    }
}

/// Server state of today's Mot du jour for the signed-in player.
struct DailySessionState {
    let day: String
    let cardID: String
    let startedAt: Date
    let hintUsed: Bool
    let finished: Bool
    var vowelsUsed = false
    /// Vowels placed in the word (hints after the sentence).
    var lettersUsed = 0
    /// Guesses registered on the server (firestore.rules allows `DailyGuesses.max` a day).
    var guesses = 0
    /// The last hint showed the word.
    var revealed = false
}

enum DailyGuesses {
    static let max = 20
    /// The rules accept a win only 1.5 s after the server start (`finishes`); a little margin for the trip.
    static let earliestWinMs = 1_800
    /// A refused win this early may only be the phone's clock running behind the server's: try once more.
    static let earlyWinRetryMs = 6_000
}

@MainActor final class FirebaseRepository {
    static var isConfigured: Bool { FirebaseApp.app() != nil }
    /// A Firebase account survives reinstalls (keychain), so a returning player can be restored.
    static var hasSignedInUser: Bool { isConfigured && Auth.auth().currentUser != nil }
    static func configureIfPresent() {
        guard Bundle.main.url(forResource: "GoogleService-Info", withExtension: "plist") != nil else { return }
        // App Check (1.7, Yasin 6 Dec): DeviceCheck proves the request comes from our app; set before configure().
        // Monitoring only while it is not enforced in the console: a missing or failed token blocks nothing.
        AppCheck.setAppCheckProviderFactory(DeviceCheckProviderFactory())
        FirebaseApp.configure()
    }
    #if DEBUG
    /// Integration tests only: points the SDK at the local Firebase emulators (Firebase/firebase.json).
    static func configureForEmulator(projectID: String) {
        guard FirebaseApp.app() == nil else { return }
        let options = FirebaseOptions(googleAppID: "1:123456789012:ios:0123456789abcdef", gcmSenderID: "123456789012")
        options.projectID = projectID
        options.apiKey = "emulator-api-key"
        FirebaseApp.configure(options: options)
        Auth.auth().useEmulator(withHost: "127.0.0.1", port: 9099)
        let settings = Firestore.firestore().settings
        settings.host = "127.0.0.1:8080"
        settings.isSSLEnabled = false
        settings.cacheSettings = MemoryCacheSettings()
        Firestore.firestore().settings = settings
    }
    /// Integration tests only: cuts or restores the connection, like a network outage.
    func setNetwork(enabled: Bool) async throws {
        if enabled { try await db.enableNetwork() } else { try await db.disableNetwork() }
    }
    #endif
    private var auth: Auth { Auth.auth() }
    var currentUID: String? { auth.currentUser?.uid }
    var hasCurrentUser: Bool { auth.currentUser != nil }
    var currentEmail: String? { auth.currentUser?.email }
    private var db: Firestore { Firestore.firestore() }

    // MARK: Profile

    func bootstrap(username: String, rulesVersion: Int? = nil) async throws -> CloudProfile {
        let user: User
        if let current = auth.currentUser { user = current }
        else { user = try await auth.signInAnonymously().user }
        let ref = db.collection("users").document(user.uid)
        // Falls back to the cached profile offline, so a returning player keeps their identity.
        let doc = try await ref.getDocument()
        var username = username
        if !doc.exists {
            guard !doc.metadata.isFromCache else { throw CloudError.offline }
            // A deletion cut off halfway (network, app closed) must finish, never bring the profile back.
            if try await db.collection("deletedUsers").document(user.uid).getDocument(source: .server).exists { throw CloudError.deletionPending }
            // The pseudo is reserved in the same batch: the server refuses a profile whose pseudo is taken.
            // An automatic pseudo already taken is simply drawn again.
            let batch = db.batch()
            for attempt in 1...5 {
                do { try await reserve(username, uid: user.uid, in: batch); break }
                catch CloudError.usernameTaken where attempt < 5 && NameFilter.isAutomatic(username) { username = NameFilter.automatic() }
            }
            var data: [String: Any] = ["uid":user.uid,"username":username,"createdAt":FieldValue.serverTimestamp(),"updatedAt":FieldValue.serverTimestamp(),"score":0,"gamesPlayed":0,"correctAnswers":0,"bestTimeMs":NSNull(),"currentStreak":0]
            if let rulesVersion { data["rulesVersion"] = rulesVersion; data["rulesAcceptedAt"] = FieldValue.serverTimestamp() }
            batch.setData(data, forDocument: ref)
            try await batch.commit()
        }
        return CloudProfile(uid:user.uid,anonymous:user.isAnonymous,username:doc.data()?["username"] as? String ?? username,email:user.email)
    }
    /// Renames the profile and, in the same batch, the public leaderboard line. The new pseudo is
    /// reserved and the player's other reservations freed.
    func rename(uid: String, username: String) async throws {
        let batch = db.batch()
        try await reserve(username, uid: uid, in: batch)
        for held in try await db.collection("usernames").whereField("uid", isEqualTo: uid).getDocuments(source: .server).documents
        where held.documentID != Self.nameKey(username) { batch.deleteDocument(held.reference) }
        batch.updateData(["username":username,"updatedAt":FieldValue.serverTimestamp()], forDocument: db.collection("users").document(uid))
        if try await leaderboardEntry(uid: uid) != nil {
            batch.updateData(["username":username,"updatedAt":FieldValue.serverTimestamp()], forDocument: db.collection("leaderboard").document(uid))
        }
        try await batch.commit()
        // Today's result too, if played (the ranking of the day shows it). Best effort, no read:
        // without a result today the write is simply refused.
        resultRef(uid, DailySchedule.key()).updateData(["username": username], completion: nil)
        // The Sprint ranking too, if the player has a line there (refused otherwise).
        db.collection("sprintRecords").document(uid).updateData(["username": username], completion: nil)
        // And the duel ranking, the same way.
        db.collection("duelRanking").document(uid).updateData(["username": username], completion: nil)
        // Today's Grille and Phrase too, so every player sees the new pseudo there (refused if not played).
        for kind in [DefiKind.grid, .phrase] { defiCollection(kind).document(uid + "_" + DailySchedule.key()).updateData(["username": username], completion: nil) }
    }
    /// The colour and sign chosen in Profil, onto the player's public lines (totals, today's result, Sprint record),
    /// so every ranking shows them. Best effort and no read: a line that does not exist simply refuses the write.
    func setAvatar(uid: String, index: Int, sign: String?) {
        let look: [String: Any] = ["avatar": index, "sign": sign ?? FieldValue.delete()]
        db.collection("leaderboard").document(uid).updateData(look, completion: nil)
        resultRef(uid, DailySchedule.key()).updateData(look, completion: nil)
        db.collection("sprintRecords").document(uid).updateData(look, completion: nil)
        db.collection("duelRanking").document(uid).updateData(look, completion: nil)
    }

    // MARK: Unique pseudos

    /// Pseudos are unique whatever the case: usernames/{pseudo in lower case} names the player holding it.
    static func nameKey(_ name: String) -> String { name.lowercased() }
    /// A pseudo that cannot name a Firestore document (a slash, ".." or __x__) cannot be reserved.
    static func reservable(_ name: String) -> Bool {
        let key = nameKey(name)
        return !key.contains("/") && key != "." && key != ".." && !(key.hasPrefix("__") && key.hasSuffix("__"))
    }
    /// Adds the reservation of `name` to the batch, unless the player already holds it.
    private func reserve(_ name: String, uid: String, in batch: WriteBatch) async throws {
        guard Self.reservable(name) else { throw CloudError.usernameInvalid }
        let ref = db.collection("usernames").document(Self.nameKey(name))
        let held = try await ref.getDocument(source: .server)
        if held.exists {
            guard held.data()?["uid"] as? String == uid else { throw CloudError.usernameTaken }
        } else {
            batch.setData(["uid": uid, "createdAt": FieldValue.serverTimestamp()], forDocument: ref)
        }
    }
    /// The pseudo given to an account that signs in without a profile yet (made on the web, say).
    static func fallbackName() -> String { NameFilter.automatic() }

    /// Records that the player accepted the community rules (best effort: the app keeps its own copy).
    func acceptRules(uid: String, version: Int) {
        db.collection("users").document(uid).updateData(["rulesVersion": version, "rulesAcceptedAt": FieldValue.serverTimestamp()])
    }

    // MARK: Accounts

    /// Turns the guest into a permanent account. Linking keeps the UID, so nothing is lost.
    func createPermanentAccount(email: String, password: String) async throws -> CloudProfile {
        let credential = EmailAuthProvider.credential(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password)
        if let current = auth.currentUser {
            guard current.isAnonymous else { throw CloudError.permanentAccountAlreadyConnected }
            _ = try await current.link(with: credential)
        } else {
            _ = try await auth.createUser(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password)
        }
        return try await bootstrap(username: Self.fallbackName())
    }
    func signIn(email: String, password: String) async throws -> CloudProfile {
        _ = try await auth.signIn(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password)
        return try await bootstrap(username: Self.fallbackName())
    }
    func resetPassword(email: String) async throws {
        try await auth.sendPasswordReset(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines))
    }
    func signOut() throws { try auth.signOut() }

    /// Deletes every document the player owns, then the Firebase account itself.
    /// Permanent accounts must confirm their password first (Firebase requires a recent login).
    func deleteAccount(uid: String, password: String?) async throws {
        guard let user = auth.currentUser, user.uid == uid else { throw CloudError.authentication }
        if let password, let email = user.email {
            _ = try await user.reauthenticate(with: EmailAuthProvider.credential(withEmail: email, password: password))
        }
        var refs: [DocumentReference] = [
            db.collection("users").document(uid),
            db.collection("users").document(uid).collection("private").document("progress"),
            db.collection("leaderboard").document(uid),
            db.collection("sprintRecords").document(uid),
            db.collection("sprintRuns").document(uid),
            db.collection("duelRanking").document(uid),
        ]
        refs += try await db.collection("users").document(uid).collection("friends").getDocuments(source: .server).documents.map(\.reference)
        refs += try await db.collection("friendCodes").whereField("uid", isEqualTo: uid).getDocuments(source: .server).documents.map(\.reference)
        refs += try await db.collection("usernames").whereField("uid", isEqualTo: uid).getDocuments(source: .server).documents.map(\.reference)
        refs += try await db.collection("challengeInvites").whereField("from", isEqualTo: uid).getDocuments(source: .server).documents.map(\.reference)
        // Live duels, and the place in the waiting line for a random opponent.
        for field in ["from", "to"] {
            refs += try await db.collection("duels").whereField(field, isEqualTo: uid).getDocuments(source: .server).documents.map(\.reference)
        }
        refs.append(db.collection("duelQueue").document(uid))
        // Weekly tournaments since they began: the sign-up and each round's run, deleted without reading.
        for week in TournamentRules.weeks(untilMs: Int(Date().timeIntervalSince1970 * 1000)) {
            refs.append(db.collection("tournaments").document(week).collection("players").document(uid))
            refs += (1...6).map { db.collection("tournaments").document(week).collection("runs").document("\($0)_\(uid)") }
        }
        for (collection, field) in [("dailyResults", "userId"), ("dailySessions", "userId"), ("reports", "userId"), ("playerReports", "userId"),
                                    ("challenges", "from"), ("challenges", "to"), ("gridResults", "uid"), ("phraseResults", "uid"),
                                    ("friendRequests", "from"), ("friendRequests", "to")] {
            refs += try await db.collection(collection).whereField(field, isEqualTo: uid).getDocuments(source: .server).documents.map(\.reference)
        }
        // Approved cards stay in the game without the author's name or id; the other proposals go.
        let authored = try await db.collection("cards").whereField("createdBy", isEqualTo: uid).getDocuments(source: .server).documents
        refs += authored.filter { $0.data()["status"] as? String != "approved" }.map(\.reference)
        let live = authored.filter { $0.data()["status"] as? String == "approved" }.map(\.reference)
        // The profile goes first, with the tombstone that lets friends drop this account and the
        // suspension record: the rules only let the daily history and the rest go once it is gone.
        // The tombstone can only be created once, so a deletion cut off halfway resumes without it.
        let tombstone = db.collection("deletedUsers").document(uid)
        var writes: [BatchWrite] = [.delete(db.collection("banned").document(uid))]
        if try await !tombstone.getDocument(source: .server).exists {
            writes.insert(.set(["deletedAt": FieldValue.serverTimestamp()], tombstone), at: 0)
        }
        writes += refs.map { BatchWrite.delete($0) }
        writes += live.map { BatchWrite.update(["createdBy": "deleted", "authorName": FieldValue.delete()], $0) }
        try await commit(writes)
        // Reports naming this player can only be read once the profile is gone.
        let about = try await db.collection("playerReports").whereField("playerId", isEqualTo: uid).getDocuments(source: .server).documents
        try await commit(about.map { BatchWrite.delete($0.reference) })
        // Mot d'or results, one per Sunday since the first one (6 Dec 2026), deleted without reading. Apart and
        // best effort: rules older than 1.7 refuse it, and that must not stop the rest of the deletion.
        var gold: [BatchWrite] = [], sunday = "2026-12-06"
        while sunday <= DailySchedule.key() {
            gold.append(.delete(db.collection("goldResults").document(uid + "_" + sunday)))
            sunday = DailySchedule.shift(sunday, by: 7)
        }
        try? await commit(gold)
        do { try await user.delete() }
        catch where CloudError.code(error) == .requiresRecentLogin && user.isAnonymous {
            // A guest cannot sign in again: its data is already gone, so simply leave the account.
            try auth.signOut()
        }
    }

    enum BatchWrite {
        case set([String: Any], DocumentReference)
        case update([String: Any], DocumentReference)
        case delete(DocumentReference)
    }
    /// Commits writes in order, 400 per batch (Firestore allows 500).
    private func commit(_ writes: [BatchWrite]) async throws {
        for start in stride(from: 0, to: writes.count, by: 400) {
            let batch = db.batch()
            for write in writes[start..<min(start + 400, writes.count)] {
                switch write {
                case let .set(data, ref): batch.setData(data, forDocument: ref)
                case let .update(data, ref): batch.updateData(data, forDocument: ref)
                case let .delete(ref): batch.deleteDocument(ref)
                }
            }
            try await batch.commit()
        }
    }

    // MARK: Synced progress (practice, not official)

    private func progressRef(_ uid: String) -> DocumentReference {
        db.collection("users").document(uid).collection("private").document("progress")
    }
    func cloudProgress(uid: String) async throws -> CNSNNCore.Progress? {
        let snapshot = try await progressRef(uid).getDocument()
        guard let json = snapshot.data()?["json"] as? String else { return nil }
        return try JSONDecoder().decode(CNSNNCore.Progress.self, from: Data(json.utf8))
    }
    /// Merges this device's progress into the cloud copy in a transaction, so another device's games
    /// saved in the meantime are never overwritten. Returns the merged copy. Needs the network:
    /// offline, nothing is written and the next sync tries again.
    func saveCloudProgress(_ progress: CNSNNCore.Progress, uid: String) async throws -> CNSNNCore.Progress {
        let ref = progressRef(uid)
        let merged = try await Self.transact(db) { transaction in
            let snapshot = try transaction.getDocument(ref)
            var merged = progress
            if let json = snapshot.data()?["json"] as? String {
                merged = progress.merged(with: try JSONDecoder().decode(CNSNNCore.Progress.self, from: Data(json.utf8)))
            }
            let data = try JSONEncoder().encode(merged)
            guard data.count <= 900_000 else { throw CloudError.progressTooLarge }
            transaction.setData(["json": String(decoding: data, as: UTF8.self), "schema": 1, "updatedAt": FieldValue.serverTimestamp()], forDocument: ref)
            return data
        }
        guard let data = merged as? Data else { throw CloudError.offline }
        return try JSONDecoder().decode(CNSNNCore.Progress.self, from: data)
    }

    // MARK: Mot du jour

    private func sessionRef(_ uid: String, _ day: String) -> DocumentReference { db.collection("dailySessions").document(uid + "_" + day) }
    private func resultRef(_ uid: String, _ day: String) -> DocumentReference { db.collection("dailyResults").document(uid + "_" + day) }

    /// A word published by a moderator for that day, which replaces the built-in schedule.
    func dailyChallenge(day: String) async throws -> Card? {
        let doc = try await db.collection("dailyChallenges").document(day).getDocument()
        guard let d = doc.data(), let id = d["cardId"] as? String, let word = d["wordFull"] as? String, let hint = d["hint"] as? String,
              let category = CNSNNCore.Category(rawValue: d["category"] as? String ?? ""),
              let difficulty = Difficulty(rawValue: d["difficulty"] as? String ?? "") else { return nil }
        return Card(id: id, wordFull: word, hint: hint, category: category, difficulty: difficulty)
    }
    // Secret daily words: the server gives the consonants, the hint once revealed and the word
    // once the game is over. A win is accepted only with the right answer (firestore.rules).
    nonisolated static func secretCardID(day: String) -> String { "secret-" + day }
    nonisolated static func secretDay(cardID: String) -> String? {
        cardID.hasPrefix("secret-") ? String(cardID.dropFirst("secret-".count)) : nil
    }
    // Trap day (1.7.1): the variant this account starts with (from the puzzle), then the one its session
    // records (authoritative: a session started without one, by an older app, plays the usual word).
    private var puzzleVariants: [String: Int] = [:]
    private var sessionVariants: [String: Int] = [:]
    private func variant(day: String) async -> Int {
        if let v = sessionVariants[day] { return v }
        if let uid = auth.currentUser?.uid { _ = try? await dailySession(uid: uid, day: day) }
        return sessionVariants[day] ?? 0
    }
    /// Only a trap day's documents carry the lists: any other day needs no variant (and no extra read).
    private func variant(day: String, when list: Any?) async -> Int {
        guard list != nil else { return 0 }
        return await variant(day: day)
    }
    func dailyPuzzle(day: String) async throws -> Card? {
        let doc = try await db.collection("dailyPuzzles").document(day).getDocument()
        guard let d = doc.data(), let consonants = d["consonants"] as? String, !consonants.isEmpty,
              let category = CNSNNCore.Category(rawValue: d["category"] as? String ?? ""),
              let difficulty = Difficulty(rawValue: d["difficulty"] as? String ?? "") else { return nil }
        if let uid = auth.currentUser?.uid {
            puzzleVariants[day] = DailyVariant.of(uid: uid, variants: d["variants"] as? Int ?? 1, assign: d["assign"] as? [String: Int] ?? [:])
        }
        return Card(id: Self.secretCardID(day: day), wordFull: "", hint: "", category: category, difficulty: difficulty, masked: consonants)
    }
    func dailyHint(day: String) async throws -> String? {
        let d = try await db.collection("dailyHints").document(day).getDocument().data()
        let v = await variant(day: day, when: d?["hints"])
        return DailyVariant.pick(d?["hints"] as? [String], v, else: d?["hint"] as? String)
    }
    func dailySecret(day: String) async throws -> Card? {
        let doc = try await db.collection("dailySecrets").document(day).getDocument()
        let v = await variant(day: day, when: doc.data()?["words"])
        guard let d = doc.data(), let word = DailyVariant.pick(d["words"] as? [String], v, else: d["word"] as? String),
              let hint = DailyVariant.pick(d["hints"] as? [String], v, else: d["hint"] as? String),
              let category = CNSNNCore.Category(rawValue: d["category"] as? String ?? ""),
              let difficulty = Difficulty(rawValue: d["difficulty"] as? String ?? "") else { return nil }
        return Card(id: Self.secretCardID(day: day), wordFull: word, hint: hint, category: category, difficulty: difficulty)
    }
    func publishDailyChallenge(day: String, card: Card) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        try await db.collection("dailyChallenges").document(day).setData(["cardId":card.id,"wordFull":card.wordFull,"hint":card.hint,"category":card.category.rawValue,"difficulty":card.difficulty.rawValue,"publishedBy":uid,"publishedAt":FieldValue.serverTimestamp()])
    }

    /// A query, not a direct read: the rules refuse to read a session that does not exist yet
    /// (they check its owner), so the first game of the day would be refused.
    func dailySession(uid: String, day: String) async throws -> DailySessionState? {
        let docs = try await db.collection("dailySessions").whereField("userId", isEqualTo: uid)
            .whereField("day", isEqualTo: day).limit(to: 1).getDocuments(source: .server).documents
        guard let doc = docs.first else { return nil }
        sessionVariants[day] = doc.data()["variant"] as? Int ?? 0
        return Self.session(day: day, doc.data())
    }
    /// Starts today's clock on the server. Only returns once the server has recorded the start,
    /// so the consonants are never shown before the official timer runs.
    /// `catchUp`: a missed day of the week, played later (see CatchUp).
    func startDaily(uid: String, day: String, cardID: String, catchUp: Bool = false) async throws -> DailySessionState {
        let ref = sessionRef(uid, day)
        var data: [String: Any] = ["userId":uid,"day":day,"cardId":cardID,"startedAt":FieldValue.serverTimestamp(),"hintUsed":false]
        if catchUp { data["catchUp"] = true }
        if let v = puzzleVariants[day], v > 0 { data["variant"] = v }
        let payload = data
        let acknowledged = try await Self.awaitWrite { done in
            ref.setData(payload, completion: done)
        }
        guard acknowledged, let session = try await dailySession(uid: uid, day: day) else { throw CloudError.offline }
        return session
    }
    func revealDailyVowels(uid: String, day: String) {
        sessionRef(uid, day).updateData(["vowelsUsed": true])
    }
    /// Records the first hint on the server, then reads the day's vowels (the rules open them only after).
    /// Nil when the network did not confirm; empty for a day published before the vowels existed.
    func revealSecretVowels(uid: String, day: String) async throws -> String? {
        let ref = sessionRef(uid, day)
        guard try await Self.awaitWrite({ done in ref.updateData(["vowelsUsed": true], completion: done) }) else { return nil }
        return try await dailyVowels(day: day) ?? ""
    }
    func dailyVowels(day: String) async throws -> String? {
        let d = try await db.collection("dailyVowels").document(day).getDocument().data()
        let v = await variant(day: day, when: d?["variants"])
        return DailyVariant.pick(d?["variants"] as? [[String: Any]], v, else: d)?["vowels"] as? String
    }
    /// How many vowels the hints after the sentence place (the last one reveals the word): 1 for a day
    /// published before them, so the word is revealed right after the sentence.
    func dailyLetterCount(day: String) async throws -> Int {
        let d = try await db.collection("dailyVowels").document(day).getDocument().data()
        let v = await variant(day: day, when: d?["variants"])
        return DailyVariant.pick(d?["variants"] as? [[String: Any]], v, else: d)?["letters"] as? Int ?? 1
    }
    /// The word with its first `k` vowels placed (the rules open it once the session counts k).
    func dailyLetters(day: String, k: Int) async throws -> String? {
        let d = try await db.collection("dailyLetters").document("\(day)_\(k)").getDocument().data()
        let v = await variant(day: day, when: d?["variants"])
        return DailyVariant.pick(d?["variants"] as? [String], v, else: d?["shown"] as? String)
    }
    /// Records the k-th placed vowel on the server first, then reads the word with it.
    func revealSecretLetter(uid: String, day: String, k: Int) async throws -> String? {
        let ref = sessionRef(uid, day)
        guard try await Self.awaitWrite({ done in ref.updateData(["lettersUsed": k], completion: done) }) else { return nil }
        return try await dailyLetters(day: day, k: k)
    }
    func revealDailyLetter(uid: String, day: String, k: Int) {
        sessionRef(uid, day).updateData(["lettersUsed": k])
    }
    func revealDailyHint(uid: String, day: String) {
        sessionRef(uid, day).updateData(["hintUsed": true])
    }
    /// Records the hint on the server first, since the rules open the hint only after that.
    func revealSecretHint(uid: String, day: String) async throws -> String? {
        let ref = sessionRef(uid, day)
        guard try await Self.awaitWrite({ done in ref.updateData(["hintUsed": true], completion: done) }) else { return nil }
        return try await dailyHint(day: day)
    }
    /// Counts a guess on the server before it can be checked (at most 20 a day, one per second), so a
    /// script cannot try answers until one is accepted. Returns the number of guesses made today.
    func registerGuess(uid: String, day: String, guess: String) async throws -> Int {
        let ref = sessionRef(uid, day)
        let count = try await Self.transact(db) { transaction in
            let data = try transaction.getDocument(ref).data() ?? [:]
            let next = (data["guesses"] as? Int ?? 0) + 1
            guard data["finishedAt"] == nil, next <= DailyGuesses.max else { throw CloudError.noGuessesLeft }
            // Every guess in order (1.7.1): a wrong word stays visible after the right one (trap day).
            let tried = (data["tried"] as? [String] ?? []) + [guess]
            transaction.updateData(["guesses": next, "guess": guess, "guessAt": FieldValue.serverTimestamp(), "tried": tried], forDocument: ref)
            return next
        }
        guard let count = count as? Int else { throw CloudError.offline }
        return count
    }
    /// Stamps the finish with the server time. Returns false if the network did not confirm in time:
    /// the write stays queued and the official result is published on a later launch.
    /// For a secret word, `answer` is the normalized guess: the server refuses a wrong one (permission denied).
    /// `revealed`: the last hint showed the word (after the sentence and every other placed vowel).
    func finishDaily(uid: String, day: String, correct: Bool, wrongAnswers: Int, answer: String? = nil, revealed: Bool = false) async throws -> Bool {
        let ref = sessionRef(uid, day)
        var data: [String: Any] = ["finishedAt":FieldValue.serverTimestamp(),"correct":correct,"wrongAnswers":wrongAnswers]
        if let answer { data["answer"] = answer }
        if revealed { data["revealed"] = true }
        let payload = data
        return try await Self.awaitWrite { done in ref.updateData(payload, completion: done) }
    }
    func dailyResult(uid: String, day: String) async throws -> Attempt? {
        let doc = try await resultRef(uid, day).getDocument(source: .server)
        return doc.data().flatMap { Self.attempt(day: day, $0) }
    }
    /// Publishes the official result of a finished session together with the leaderboard tally,
    /// exactly as the security rules recompute them. Returns the existing result if already published.
    func publishDailyResult(uid: String, day: String) async throws -> Attempt? {
        if let existing = try await dailyResult(uid: uid, day: day) { return existing }
        let sessionDoc = try await sessionRef(uid, day).getDocument(source: .server)
        guard let s = sessionDoc.data(), let started = s["startedAt"] as? Timestamp, let finished = s["finishedAt"] as? Timestamp,
              let cardID = s["cardId"] as? String else { return nil }
        let correct = s["correct"] as? Bool ?? false, usedHint = s["hintUsed"] as? Bool ?? false, wrong = s["wrongAnswers"] as? Int ?? 0
        let usedVowels = s["vowelsUsed"] as? Bool ?? false
        let letters = s["lettersUsed"] as? Int ?? 0, revealed = s["revealed"] as? Bool == true
        let timeMs = Self.millis(finished) - Self.millis(started)
        // A caught-up day counts in the week with 5 minutes more, and stays out of the day's ranking (rank 0).
        let catchUp = s["catchUp"] as? Bool == true
        let scoreMs = catchUp ? DailyScore.catchUpScoreMs(timeMs: timeMs, usedHint: usedHint, usedVowels: usedVowels, letters: letters, correct: correct)
            : DailyScore.scoreMs(timeMs: timeMs, usedHint: usedHint, usedVowels: usedVowels, letters: letters, correct: correct)
        // A word revealed by the last hint ranks after every found word, by time.
        guard let rank = catchUp ? 0 : revealed ? DailyScore.revealedRank(day: day, timeMs: timeMs) : DailyScore.rank(day: day, scoreMs: scoreMs, correct: correct) else { return nil }
        let profile = try await db.collection("users").document(uid).getDocument(source: .server)
        let username = profile.data()?["username"] as? String ?? "Joueur"
        let old = try await leaderboardEntry(uid: uid, source: .server)
        // The colour chosen in Profil goes with the result and the totals, so the rankings show it (no extra read).
        let avatar = CNSNNTheme.savedAvatar, sign = CNSNNTheme.savedSign
        let tally = Self.tally(old: old, uid: uid, username: username, day: day, correct: correct, timeMs: timeMs, scoreMs: scoreMs, catchUp: catchUp, avatar: avatar, sign: sign)
        var result: [String: Any] = ["userId":uid,"username":username,"day":day,"cardId":cardID,"correct":correct,"usedHint":usedHint,
                                     "wrongAnswers":wrong,"timeMs":timeMs,"scoreMs":scoreMs,"rank":rank,"startedAt":started,"finishedAt":finished]
        if catchUp { result["catchUp"] = true }
        if usedVowels { result["usedVowels"] = true }
        if letters > 0 { result["usedLetters"] = letters }
        if revealed { result["revealed"] = true }
        result["avatar"] = avatar
        if let sign { result["sign"] = sign }
        let batch = db.batch()
        batch.setData(result, forDocument: resultRef(uid, day))
        batch.setData(tally, forDocument: db.collection("leaderboard").document(uid))
        _ = try await Self.awaitWrite { done in batch.commit(completion: done) }
        return Attempt(cardID: cardID, mode: .daily, correct: correct, timeMs: timeMs, points: 0, date: finished.dateValue(), dailyKey: day,
                       catchUp: catchUp ? true : nil, scoreMs: scoreMs)
    }

    // MARK: Leaderboard

    func leaderboardEntry(uid: String, source: FirestoreSource = .default) async throws -> LeaderboardEntry? {
        let doc = try await db.collection("leaderboard").document(uid).getDocument(source: source)
        return doc.data().flatMap { Self.entry(uid: uid, $0) }
    }
    /// The week's lines, best first. One number sorts them (weekRank: the week, the words found, then
    /// the time), so the ranking needs no composite index.
    private func weekBoard(_ day: String) -> Query? {
        guard let week = DailyScore.weekIndex(day) else { return nil }
        return db.collection("leaderboard").whereField("weekRank", isGreaterThanOrEqualTo: DailyScore.weekRank(week: week, found: 0, timeMs: DailyScore.weekTimeCap))
            .whereField("weekRank", isLessThan: DailyScore.weekRank(week: week + 1, found: 0, timeMs: DailyScore.weekTimeCap))
    }
    // Rankings show 25 lines (1.7.1: the week too, a player further down sees the lines around his own,
    // see weekAround): a few more are read so suspended players can be left out.
    func weekPlayers(day: String, limit: Int = 25) async throws -> [LeaderboardEntry] {
        guard let board = weekBoard(day) else { return [] }
        let docs = try await board.order(by: "weekRank", descending: true).limit(to: limit + 10).getDocuments().documents
        return Array(docs.filter(Self.visible).compactMap { Self.entry(uid: $0.documentID, $0.data()) }.prefix(limit))
    }
    /// 1.7.1 (Yasin 13 Dec): for a player outside the week's top 25, the 3 lines just ahead (best first) and
    /// the 5 just behind. Two small queries on the same number as the ranking (about 10 reads).
    func weekAround(_ entry: LeaderboardEntry, day: String) async throws -> (ahead: [LeaderboardEntry], behind: [LeaderboardEntry]) {
        guard let week = entry.thisWeek(on: day), let board = weekBoard(day) else { return ([], []) }
        let ahead = try await board.whereField("weekRank", isGreaterThan: week.rank).order(by: "weekRank").limit(to: 4).getDocuments().documents
        let behind = try await board.whereField("weekRank", isLessThan: week.rank).order(by: "weekRank", descending: true).limit(to: 5).getDocuments().documents
        let lines = { (docs: [QueryDocumentSnapshot], count: Int) in Array(docs.filter(Self.visible).compactMap { Self.entry(uid: $0.documentID, $0.data()) }.prefix(count)) }
        return (lines(ahead, 2).reversed(), lines(behind, 3))
    }
    func fastestPlayers(limit: Int = 25) async throws -> [LeaderboardEntry] {
        let docs = try await db.collection("leaderboard").whereField("bestTimeMs", isGreaterThan: 0).order(by: "bestTimeMs").limit(to: limit + 10).getDocuments().documents
        return Array(docs.filter(Self.visible).compactMap { Self.entry(uid: $0.documentID, $0.data()) }.prefix(limit))
    }
    /// A suspended player's totals and results stay stored but are hidden from everyone else.
    private static func visible(_ doc: QueryDocumentSnapshot) -> Bool { doc.data()["suspended"] as? Bool != true }

    // MARK: Sprint ranking

    /// The server notes when a Sprint starts (one write per game), so its score can be checked at the end.
    func startSprint(uid: String) {
        db.collection("sprintRuns").document(uid).setData(["startedAt": FieldValue.serverTimestamp()], completion: nil)
    }
    /// Puts the game just played on the Sprint ranking when it beats the player's line. Two reads, and a
    /// write only for a new record; the rules check the game's start, its length and the score's pace.
    func publishSprint(uid: String, username: String, found: Int) async throws -> Bool {
        guard (1...SprintRecords.maxWords).contains(found) else { return false }
        let run = try await db.collection("sprintRuns").document(uid).getDocument(source: .server)
        guard let startedAt = run.data()?["startedAt"] as? Timestamp else { return false }
        let ref = db.collection("sprintRecords").document(uid)
        let old = try await ref.getDocument(source: .server).data()
        // The same game may raise its line: its score is saved when the app leaves the screen, then at the end.
        guard found > (old?["best"] as? Int ?? 0) else { return false }
        var line: [String: Any] = ["uid": uid, "username": username, "best": found, "rank": SprintRecords.rank(best: found, startedAtMs: Self.millis(startedAt)),
                                   "startedAt": startedAt, "at": FieldValue.serverTimestamp(), "avatar": CNSNNTheme.savedAvatar]
        if let sign = CNSNNTheme.savedSign { line["sign"] = sign }
        try await ref.setData(line)
        return true
    }
    /// The best Sprints, a few more than shown so suspended players can be left out (2 reads for the leader alone).
    func sprintTop(limit: Int = 10) async throws -> [SprintRecord] {
        let docs = try await db.collection("sprintRecords").order(by: "rank", descending: true).limit(to: limit + max(1, limit / 2)).getDocuments().documents
        return Array(docs.filter(Self.visible).compactMap(Self.sprintRecord).prefix(limit))
    }
    /// The player's own line and place, for when they are not in the top (one read and one count).
    func sprintPlace(uid: String) async throws -> (record: SprintRecord, rank: Int)? {
        let doc = try await db.collection("sprintRecords").document(uid).getDocument()
        guard let data = doc.data(), let record = Self.sprintRecord(uid: uid, data), let rank = data["rank"] as? Int else { return nil }
        return (record, try await Self.count(db.collection("sprintRecords").whereField("rank", isGreaterThan: rank)) + 1)
    }
    private static func sprintRecord(_ doc: QueryDocumentSnapshot) -> SprintRecord? { sprintRecord(uid: doc.documentID, doc.data()) }
    private static func sprintRecord(uid: String, _ d: [String: Any]) -> SprintRecord? {
        guard let best = d["best"] as? Int else { return nil }
        return SprintRecord(uid: uid, username: d["username"] as? String ?? "Joueur", best: best, avatar: d["avatar"] as? Int, sign: d["sign"] as? String)
    }
    /// Rank in the week's ranking among the players of the week, nil without a game this week.
    func weekRank(_ entry: LeaderboardEntry, day: String) async throws -> (rank: Int, players: Int)? {
        guard let week = entry.thisWeek(on: day), let board = weekBoard(day) else { return nil }
        let ahead = try await Self.count(board.whereField("weekRank", isGreaterThan: week.rank))
        return (ahead + 1, try await Self.count(board))
    }
    /// Rank in today's ranking (found words, then the words revealed by the last hint) out of everyone who
    /// played today's word (found, revealed or lost): nil before today's word, a nil rank when it was lost.
    /// One read and two counts.
    func dayRank(uid: String, day: String) async throws -> (rank: Int?, players: Int)? {
        guard let board = dayResults(day),
              let mine = try await resultRef(uid, day).getDocument().data()?["rank"] as? Int else { return nil }
        let players = try await Self.count(board)
        guard let base = DailyScore.dayBase(day), mine <= base + DailyScore.revealedTo,
              let ahead = dayResults(day, to: mine - base - 1) else { return (nil, players) }
        let faster = try await (mine > base ? Self.count(ahead) : 0)
        return (faster + 1, max(players, 1))
    }
    /// Today's results, sorted by one number (rank: the day, then the time with the hints, revealed words
    /// after the found ones, lost last).
    private func dayResults(_ day: String, from: Int = 0, to: Int = 999_999) -> Query? {
        guard let base = DailyScore.dayBase(day) else { return nil }
        return db.collection("dailyResults").whereField("rank", isGreaterThanOrEqualTo: base + from).whereField("rank", isLessThanOrEqualTo: base + to)
    }
    func dailyRanking(day: String, limit: Int = 25) async throws -> [DailyRank] {
        guard let found = dayResults(day, to: DailyScore.revealedTo) else { return [] }
        let docs = try await found.order(by: "rank").limit(to: limit + 10).getDocuments().documents
        return Array(docs.filter(Self.visible).compactMap(Self.rank).prefix(limit))
    }
    /// Moderation: today's wins under 5 s, too fast to be read and typed by hand.
    // MARK: Attendance

    /// Adds this phone's anonymous counts to the days' totals (`stats/{day}`, see Core/Usage.swift).
    /// Firestore keeps the write on the phone until it reaches the server: nothing is lost offline.
    /// Returns once the server has the counts (or the write failed: it then waits in Firestore's local queue).
    func addUsage(_ counts: [String: [String: Int]]) async {
        for (day, fields) in counts {
            try? await db.collection("stats").document(day).setData(fields.mapValues { FieldValue.increment(Int64($0)) }, merge: true)
        }
    }
    /// The counts of the days from `day` on, most recent first (admins only: one read per day).
    func usage(since day: String) async throws -> [DayUsage] {
        let docs = try await db.collection("stats").whereField(FieldPath.documentID(), isGreaterThanOrEqualTo: day)
            .getDocuments(source: .server).documents
        return docs.map { doc in DayUsage(day: doc.documentID, counts: doc.data().compactMapValues { ($0 as? NSNumber)?.intValue }) }
            .sorted { $0.day > $1.day }
    }

    func suspiciousResults(day: String) async throws -> [DailyRank] {
        guard let fast = dayResults(day, to: 4999) else { return [] }
        let docs = try await fast.order(by: "rank").limit(to: 20).getDocuments(source: .server).documents
        return docs.filter(Self.visible).compactMap(Self.rank)
    }
    private static func rank(_ doc: QueryDocumentSnapshot) -> DailyRank? {
        let d = doc.data()
        guard let uid = d["userId"] as? String, let timeMs = d["timeMs"] as? Int else { return nil }
        return DailyRank(uid: uid, username: d["username"] as? String ?? "Joueur", timeMs: timeMs, usedHint: d["usedHint"] as? Bool ?? false,
                         wrongAnswers: d["wrongAnswers"] as? Int ?? 0, usedVowels: d["usedVowels"] as? Bool ?? false,
                         usedLetters: d["usedLetters"] as? Int ?? 0, revealed: d["revealed"] as? Bool ?? false, avatar: d["avatar"] as? Int,
                         sign: d["sign"] as? String)
    }
    /// "3e sur 4 aujourd'hui": the rank and count among the players who found the word, like the
    /// day's ranking; "plus rapide que 98 %" counts slower players and those who did not find it.
    /// Suspended players are hidden from the ranking, so they are taken off every count too.
    func standing(day: String, scoreMs: Int, correct: Bool) async throws -> DailyStanding {
        guard let today = dayResults(day), let found = dayResults(day, to: DailyScore.missedMs)
        else { return DailyStanding(rank: nil, players: 0, beatenPercent: nil) }
        let hidden = try await suspendedResults(day: day)
        let tried = try await Self.count(today) - hidden.count
        let finders = try await Self.count(found) - hidden.filter { $0.correct }.count
        guard correct, let behind = dayResults(day, from: scoreMs + 1), let ahead = dayResults(day, to: scoreMs - 1)
        else { return DailyStanding(rank: nil, players: finders, beatenPercent: nil, tried: tried) }
        let slowerOrMissed = try await Self.count(behind) - hidden.filter { !$0.correct || $0.scoreMs > scoreMs }.count
        var faster = 0
        if scoreMs > 0 { faster = try await Self.count(ahead) - hidden.filter { $0.correct && $0.scoreMs < scoreMs }.count }
        let others = tried - 1
        // "12e sur 87": out of everyone who played today's word, found, revealed or lost (Yasin 2026-11-30).
        return DailyStanding(rank: faster + 1, players: max(tried, faster + 1),
                             beatenPercent: others > 0 ? min(100, max(0, slowerOrMissed) * 100 / others) : nil, tried: tried)
    }
    /// Today's results of suspended players (rarely any): their totals carry the flag, a single-field query.
    private func suspendedResults(day: String) async throws -> [(correct: Bool, scoreMs: Int)] {
        let players = try await db.collection("leaderboard").whereField("suspended", isEqualTo: true).limit(to: 100).getDocuments(source: .server).documents
        var results: [(correct: Bool, scoreMs: Int)] = []
        for player in players {
            guard let d = try await resultRef(player.documentID, day).getDocument(source: .server).data(), d["suspended"] as? Bool == true else { continue }
            results.append((d["correct"] as? Bool ?? false, d["scoreMs"] as? Int ?? DailyScore.missedMs))
        }
        return results
    }
    private static func count(_ query: Query) async throws -> Int {
        try await query.count.getAggregation(source: .server).count.intValue
    }

    // MARK: Défi du jour (1.7): Grille and Phrase rankings

    private func defiCollection(_ kind: DefiKind) -> CollectionReference { db.collection(kind == .grid ? "gridResults" : "phraseResults") }
    /// The day's results, sorted by one number (the day, then the time): single-field queries, no index to build.
    private func defiDay(_ kind: DefiKind, _ day: String) -> Query? {
        guard let base = DefiSchedule.dayBase(day) else { return nil }
        return defiCollection(kind).whereField("rank", isGreaterThanOrEqualTo: base).whereField("rank", isLessThan: base + DefiSchedule.daySpan)
    }
    /// The first finish of the day goes on the ranking (one write, refused by the rules for a second try).
    func publishDefi(_ kind: DefiKind, uid: String, username: String, day: String, timeMs: Int, hints: Int) async throws {
        let time = min(max(timeMs, DefiSchedule.minMs), DefiSchedule.maxMs)
        guard let rank = DefiSchedule.rank(day: day, timeMs: time) else { return }
        let ref = defiCollection(kind).document(uid + "_" + day)
        if try await ref.getDocument(source: .server).exists { return }
        var line: [String: Any] = ["uid": uid, "username": username, "day": day, "timeMs": time, "hints": min(max(hints, 0), 40), "rank": rank,
                                   "at": FieldValue.serverTimestamp(), "avatar": CNSNNTheme.savedAvatar]
        if let sign = CNSNNTheme.savedSign { line["sign"] = sign }
        try await ref.setData(line)
    }
    /// The day's fastest, a few more than shown so suspended players can be left out.
    func defiRanking(_ kind: DefiKind, day: String, limit: Int = 25) async throws -> [DefiRank] {
        guard let query = defiDay(kind, day) else { return [] }
        let docs = try await query.order(by: "rank").limit(to: limit + 10).getDocuments().documents
        return Array(docs.filter(Self.visible).compactMap { doc -> DefiRank? in
            let d = doc.data()
            guard let uid = d["uid"] as? String, let time = d["timeMs"] as? Int else { return nil }
            return DefiRank(uid: uid, username: d["username"] as? String ?? "Joueur", timeMs: time, hints: d["hints"] as? Int ?? 0,
                            avatar: d["avatar"] as? Int, sign: d["sign"] as? String)
        }.prefix(limit))
    }
    /// "12e / 55 joueurs": the place of a time among the day's results (two counts, no document read).
    func defiPlace(_ kind: DefiKind, day: String, timeMs: Int) async throws -> (rank: Int, players: Int)? {
        guard let all = defiDay(kind, day), let base = DefiSchedule.dayBase(day),
              let mine = DefiSchedule.rank(day: day, timeMs: min(max(timeMs, DefiSchedule.minMs), DefiSchedule.maxMs)) else { return nil }
        let players = try await Self.count(all)
        let faster = try await Self.count(defiCollection(kind).whereField("rank", isGreaterThanOrEqualTo: base).whereField("rank", isLessThan: mine))
        return (faster + 1, max(players, faster + 1))
    }

    // MARK: Friends

    /// Letters and digits that cannot be confused when read aloud or typed (no I, O, 0, 1).
    nonisolated static let friendCodeAlphabet = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
    nonisolated static func normalizedFriendCode(_ text: String) -> String {
        String(text.uppercased().filter { friendCodeAlphabet.contains($0) }.prefix(6))
    }
    /// The player's friend code, created on first use. The code is the document id, so it is unique.
    func friendCode(uid: String, username: String) async throws -> String {
        let mine = try await db.collection("friendCodes").whereField("uid", isEqualTo: uid).limit(to: 1).getDocuments(source: .server)
        if let existing = mine.documents.first { return existing.documentID }
        for _ in 0..<5 {
            let code = String((0..<6).map { _ in Self.friendCodeAlphabet.randomElement()! })
            let ref = db.collection("friendCodes").document(code)
            do {
                let saved = try await Self.awaitWrite { done in
                    ref.setData(["uid": uid, "username": username, "createdAt": FieldValue.serverTimestamp()], completion: done)
                }
                guard saved else { throw CloudError.offline }
                return code
            } catch where CloudError.code(error) == .permissionDenied {
                continue // Taken by someone else: draw another code.
            }
        }
        throw CloudError.offline
    }
    /// Adds the owner of a friend code to the player's friends, and the player to theirs, so both
    /// see each other at once. Returns the friend's pseudo.
    func addFriend(code: String, uid: String, username: String) async throws -> String {
        let code = Self.normalizedFriendCode(code)
        guard code.count == 6 else { throw CloudError.friendNotFound }
        let doc = try await db.collection("friendCodes").document(code).getDocument(source: .server)
        guard let data = doc.data(), let friend = data["uid"] as? String else { throw CloudError.friendNotFound }
        guard friend != uid else { throw CloudError.friendIsYou }
        let name = try await leaderboardEntry(uid: friend, source: .server)?.username ?? data["username"] as? String ?? "Joueur"
        let ref = db.collection("users").document(uid).collection("friends").document(friend)
        let saved = try await Self.awaitWrite { done in
            ref.setData(["username": name, "addedAt": FieldValue.serverTimestamp()], completion: done)
        }
        guard saved else { throw CloudError.offline }
        // Their side: the code proves they gave it (see firestore.rules). Best effort, theirs is a bonus.
        let back = db.collection("users").document(friend).collection("friends").document(uid)
        _ = try? await Self.awaitWrite { done in
            back.setData(["username": username, "addedAt": FieldValue.serverTimestamp(), "code": code], completion: done)
        }
        return name
    }
    /// One read: how many friends the player has, to notice one added from their phone.
    // MARK: Friend requests (1.7.3, from a player card; firestore.rules friendRequests)

    /// One per pair (id from_to): sent again over itself, the rules refuse it (already sent).
    func sendFriendRequest(uid: String, username: String, to: String, toName: String) async throws {
        let ref = db.collection("friendRequests").document(uid + "_" + to)
        let data: [String: Any] = ["from": uid, "fromName": username, "to": to, "toName": toName, "createdAt": FieldValue.serverTimestamp()]
        guard try await Self.awaitWrite({ done in ref.setData(data, completion: done) }) else { throw CloudError.offline }
    }
    /// The requests sent to me and those I sent, waiting.
    func friendRequests(uid: String) async throws -> (incoming: [FriendRequest], sent: [FriendRequest]) {
        func read(_ field: String) async throws -> [FriendRequest] {
            try await db.collection("friendRequests").whereField(field, isEqualTo: uid).limit(to: 30).getDocuments(source: .server).documents.map { doc in
                let d = doc.data()
                return FriendRequest(id: doc.documentID, from: d["from"] as? String ?? "", fromName: d["fromName"] as? String ?? "Joueur",
                                     to: d["to"] as? String ?? "", toName: d["toName"] as? String ?? "Joueur")
            }
        }
        return (try await read("to"), try await read("from"))
    }
    /// Accepted: each in the other's friends, and the request gone, together.
    func acceptFriendRequest(_ request: FriendRequest, uid: String, username: String) async throws {
        let batch = db.batch()
        batch.setData(["username": username, "addedAt": FieldValue.serverTimestamp()],
                      forDocument: db.collection("users").document(request.from).collection("friends").document(uid))
        batch.setData(["username": request.fromName, "addedAt": FieldValue.serverTimestamp()],
                      forDocument: db.collection("users").document(uid).collection("friends").document(request.from))
        batch.deleteDocument(db.collection("friendRequests").document(request.id))
        guard try await Self.awaitWrite({ done in batch.commit(completion: done) }) else { throw CloudError.offline }
    }
    /// Refused (or taken back): only the request goes.
    func dropFriendRequest(_ request: FriendRequest) async throws {
        let ref = db.collection("friendRequests").document(request.id)
        guard try await Self.awaitWrite({ done in ref.delete(completion: done) }) else { throw CloudError.offline }
    }
    func friendCount(uid: String) async throws -> Int {
        try await Self.count(db.collection("users").document(uid).collection("friends"))
    }
    func removeFriend(uid: String, friend: String) async throws {
        try await db.collection("users").document(uid).collection("friends").document(friend).delete()
    }
    /// The friends' ids and names only (one read each, for the challenge list).
    func friends(uid: String) async throws -> [(uid: String, name: String)] {
        let docs = try await db.collection("users").document(uid).collection("friends").limit(to: 100).getDocuments(source: .server).documents
        return docs.map { (uid: $0.documentID, name: $0.data()["username"] as? String ?? "Joueur") }
            .sorted { $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending }
    }
    /// The player and their friends, with today's Mot du jour result for each.
    func friendsBoard(uid: String, username: String, day: String) async throws -> [FriendStanding] {
        let friends = try await db.collection("users").document(uid).collection("friends").limit(to: 100).getDocuments(source: .server).documents
        var players: [(uid: String, name: String)] = friends.map { (uid: $0.documentID, name: $0.data()["username"] as? String ?? "Joueur") }
        players.insert((uid: uid, name: username), at: 0)
        var rows: [FriendStanding] = []
        for player in players {
            let doc = try await db.collection("leaderboard").document(player.uid).getDocument(source: .server)
            let entry = doc.data().flatMap { Self.entry(uid: player.uid, $0) }
            if player.uid != uid {
                // A friend who deleted their account leaves the list for good (deleted accounts have no totals).
                if entry == nil, try await db.collection("deletedUsers").document(player.uid).getDocument(source: .server).exists {
                    try? await removeFriend(uid: uid, friend: player.uid)
                    continue
                }
                if doc.data()?["suspended"] as? Bool == true { continue }
            }
            // A friend who renamed: their totals carry the new pseudo, the list saved the old one.
            // Writing it back (rarely) keeps the challenge list and new challenges up to date too.
            if player.uid != uid, let current = entry?.username, current != player.name {
                db.collection("users").document(uid).collection("friends").document(player.uid)
                    .setData(["username": current, "addedAt": FieldValue.serverTimestamp()], completion: nil)
            }
            let data = try await resultRef(player.uid, day).getDocument(source: .server).data()
            let today = data.flatMap { Self.attempt(day: day, $0) }
            rows.append(FriendStanding(uid: player.uid, username: entry?.username ?? player.name, week: entry?.thisWeek(on: day),
                                       streak: entry?.currentStreak() ?? 0, today: today, todayWrong: data?["wrongAnswers"] as? Int,
                                       todayHint: data?["usedHint"] as? Bool ?? false, todayVowels: data?["usedVowels"] as? Bool ?? false,
                                       todayLetters: data?["usedLetters"] as? Int ?? 0, avatar: entry?.avatar, sign: entry?.sign))
        }
        return FriendStanding.ordered(rows)
    }

    // MARK: Friend challenges

    /// Sends a challenge to a friend and starts the challenger's clock on the server at once.
    func createChallenge(uid: String, username: String, friend: String, friendName: String, cardIDs: [String]) async throws -> Challenge {
        let random = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12).lowercased()
        let ref = db.collection("challenges").document(ChallengeRules.newId(nowMs: Int(Date().timeIntervalSince1970 * 1000), random: random))
        let data: [String: Any] = ["from": uid, "fromName": username, "to": friend, "toName": friendName, "cardIds": cardIDs,
                                   "createdAt": FieldValue.serverTimestamp(), "fromStartedAt": FieldValue.serverTimestamp()]
        guard try await Self.awaitWrite({ done in ref.setData(data, completion: done) }), let challenge = try await self.challenge(id: ref.documentID) else { throw CloudError.offline }
        return challenge
    }
    /// A challenge by link: nobody named yet, a 6-character code to share. The challenger's clock starts
    /// at once, as for a friend. The code is the invite's id, so a code already taken is refused: new one.
    func createOpenChallenge(uid: String, username: String, cardIDs: [String]) async throws -> Challenge {
        let random = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12).lowercased()
        let ref = db.collection("challenges").document(ChallengeRules.newId(nowMs: Int(Date().timeIntervalSince1970 * 1000), random: random))
        for attempt in 1...3 {
            let code = ChallengeInvite.newCode()
            let batch = db.batch()
            batch.setData(["from": uid, "fromName": username, "to": "", "toName": "", "code": code, "cardIds": cardIDs,
                           "createdAt": FieldValue.serverTimestamp(), "fromStartedAt": FieldValue.serverTimestamp()], forDocument: ref)
            batch.setData(["challenge": ref.documentID, "from": uid, "createdAt": FieldValue.serverTimestamp()],
                          forDocument: db.collection("challengeInvites").document(code))
            do {
                guard try await Self.awaitWrite({ done in batch.commit(completion: done) }) else { throw CloudError.offline }
            } catch where CloudError.code(error) == .permissionDenied && attempt < 3 { continue }
            guard let challenge = try await self.challenge(id: ref.documentID) else { throw CloudError.offline }
            return challenge
        }
        throw CloudError.offline
    }
    /// Takes the empty place of a challenge by link, then adds its author to the player's friends.
    func joinChallenge(code: String, uid: String, username: String) async throws -> Challenge {
        let invite = try await db.collection("challengeInvites").document(code).getDocument(source: .server)
        guard let id = invite.data()?["challenge"] as? String else { throw CloudError.inviteNotFound }
        // Once someone joined, only the two players may read it.
        let found: Challenge?
        do { found = try await challenge(id: id) } catch where CloudError.code(error) == .permissionDenied { throw CloudError.inviteTaken }
        guard let open = found else { throw CloudError.inviteNotFound }
        if open.to.uid == uid { return open }
        guard open.from.uid != uid else { throw CloudError.inviteIsYours }
        guard open.isOpen else { throw CloudError.inviteTaken }
        guard Int(Date().timeIntervalSince1970 * 1000) < open.startDeadlineMs() else { throw CloudError.inviteExpired }
        let ref = db.collection("challenges").document(id)
        guard try await Self.awaitWrite({ done in ref.updateData(["to": uid, "toName": username], completion: done) }) else { throw CloudError.offline }
        try? await addFriend(uid: uid, friend: open.from.uid, name: open.from.name)
        guard let joined = try await challenge(id: id) else { throw CloudError.offline }
        return joined
    }
    /// Adds a player met through a challenge to the friends, once (no write when already there).
    func addFriend(uid: String, friend: String, name: String) async throws {
        let ref = db.collection("users").document(uid).collection("friends").document(friend)
        if try await !ref.getDocument(source: .server).exists {
            try await ref.setData(["username": name, "addedAt": FieldValue.serverTimestamp()])
        }
    }
    /// Starts the friend's clock (once), and adds the challenger to their friends so the scores show up.
    func startChallenge(_ challenge: Challenge, uid: String) async throws -> Challenge {
        let ref = db.collection("challenges").document(challenge.id)
        if challenge.to.startedMs == nil {
            guard try await Self.awaitWrite({ done in ref.updateData(["toStartedAt": FieldValue.serverTimestamp()], completion: done) }) else { throw CloudError.offline }
            try? await addFriend(uid: uid, friend: challenge.from.uid, name: challenge.from.name)
        }
        guard let fresh = try await self.challenge(id: challenge.id) else { throw CloudError.offline }
        return fresh
    }
    /// Stamps the finish with the server time. False if the network did not confirm in time (the write stays queued).
    func finishChallenge(_ challenge: Challenge, uid: String, skips: Int, errors: Int) async throws -> Bool {
        let side = challenge.from.uid == uid ? "from" : "to"
        let ref = db.collection("challenges").document(challenge.id)
        let data: [String: Any] = [side + "FinishedAt": FieldValue.serverTimestamp(), side + "Skips": skips, side + "Errors": errors]
        return try await Self.awaitWrite { done in ref.updateData(data, completion: done) }
    }
    func challenge(id: String) async throws -> Challenge? {
        let doc = try await db.collection("challenges").document(id).getDocument(source: .server)
        return doc.data().flatMap { Self.challenge(id: id, $0) }
    }
    /// The challenges sent and received, newest first (equality queries only: no composite index needed).
    func challenges(uid: String) async throws -> [Challenge] {
        var all: [Challenge] = []
        for field in ["from", "to"] {
            let docs = try await db.collection("challenges").whereField(field, isEqualTo: uid).limit(to: 200).getDocuments(source: .server).documents
            all += docs.compactMap { Self.challenge(id: $0.documentID, $0.data()) }
        }
        return all.sorted { $0.createdMs > $1.createdMs }
    }
    /// The challenges of the last ~52 hours, the only ones a notification can be about. The ids start
    /// with the time, so a cursor on the id keeps this to a few reads (no composite index needed).
    func recentChallenges(uid: String, nowMs: Int) async throws -> [Challenge] {
        var all: [Challenge] = []
        for field in ["from", "to"] {
            let docs = try await db.collection("challenges").whereField(field, isEqualTo: uid).order(by: FieldPath.documentID())
                .start(after: [ChallengeRules.recentFromId(nowMs: nowMs)]).limit(to: 50).getDocuments(source: .server).documents
            all += docs.compactMap { Self.challenge(id: $0.documentID, $0.data()) }
        }
        return all
    }
    /// One read: whether this player has at least one friend to be challenged by.
    func hasFriends(uid: String) async throws -> Bool {
        let docs = try await db.collection("users").document(uid).collection("friends").limit(to: 1).getDocuments(source: .server).documents
        return !docs.isEmpty
    }
    nonisolated static func challenge(id: String, _ d: [String: Any]) -> Challenge? {
        guard let from = d["from"] as? String, let to = d["to"] as? String, let ids = d["cardIds"] as? [String],
              let created = d["createdAt"] as? Timestamp else { return nil }
        func ms(_ key: String) -> Int? { (d[key] as? Timestamp).map(millis) }
        return Challenge(id: id, cardIds: ids, createdMs: millis(created),
                         from: .init(uid: from, name: d["fromName"] as? String ?? "Joueur", startedMs: ms("fromStartedAt"), finishedMs: ms("fromFinishedAt"),
                                     skips: d["fromSkips"] as? Int ?? 0, errors: d["fromErrors"] as? Int ?? 0),
                         to: .init(uid: to, name: d["toName"] as? String ?? "Joueur", startedMs: ms("toStartedAt"), finishedMs: ms("toFinishedAt"),
                                   skips: d["toSkips"] as? Int ?? 0, errors: d["toErrors"] as? Int ?? 0),
                         code: d["code"] as? String)
    }

    // MARK: Live duels

    /// What a 6-character code names: a friend challenge or a live duel (same invites, same links).
    enum InviteTarget { case challenge(String), duel(String) }
    func inviteTarget(code: String) async throws -> InviteTarget {
        let data = try await db.collection("challengeInvites").document(code).getDocument(source: .server).data()
        if let id = (data?["duel"] ?? data?["chrono"]) as? String { return .duel(id) }
        if let id = data?["challenge"] as? String { return .challenge(id) }
        throw CloudError.inviteNotFound
    }
    private func newDuelRef() -> DocumentReference {
        let random = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12).lowercased()
        return db.collection("duels").document(ChallengeRules.newId(nowMs: Int(Date().timeIntervalSince1970 * 1000), random: random))
    }
    /// Writes, then reads back what the server stamped: the gap tells how far this phone's clock is.
    private func stamped(_ ref: DocumentReference, field: String, write: (@escaping (Error?) -> Void) -> Void) async throws -> (data: [String: Any], clock: ServerClock?) {
        let sent = Int(Date().timeIntervalSince1970 * 1000)
        guard try await Self.awaitWrite(write) else { throw CloudError.offline }
        let received = Int(Date().timeIntervalSince1970 * 1000)
        guard let data = try await ref.getDocument(source: .server).data() else { throw CloudError.duelGone }
        var clock: ServerClock?
        if let stamp = data[field] as? Timestamp {
            var learnt = ServerClock()
            learnt.learn(serverMs: Self.millis(stamp), sentMs: sent, receivedMs: received)
            clock = learnt
        }
        return (data, clock)
    }
    /// A duel by link: a code to share, the words come once a friend opens it (within 15 min).
    func createLinkDuel(uid: String, username: String, cardIDs: [String], mode: DuelMode, bolts: Int) async throws -> (duel: LiveDuel, clock: ServerClock?) {
        let ref = newDuelRef()
        for attempt in 1...3 {
            let code = ChallengeInvite.newCode()
            let batch = db.batch()
            var line: [String: Any] = ["from": uid, "fromName": username, "to": "", "toName": "", "code": code, "cardIds": cardIDs,
                                       "fromBolts": bolts, "createdAt": FieldValue.serverTimestamp()]
            if mode != .words { line["mode"] = mode.rawValue }
            batch.setData(line, forDocument: ref)
            // A Chrono code goes under another key: an older version then says it does not know this code, instead of a wrong duel.
            batch.setData([mode == .chrono ? "chrono" : "duel": ref.documentID, "from": uid, "createdAt": FieldValue.serverTimestamp()],
                          forDocument: db.collection("challengeInvites").document(code))
            do {
                let (data, clock) = try await stamped(ref, field: "createdAt") { done in batch.commit(completion: done) }
                guard let duel = Self.duel(id: ref.documentID, data) else { throw CloudError.offline }
                return (duel, clock)
            } catch where CloudError.code(error) == .permissionDenied && attempt < 3 { continue }
        }
        throw CloudError.offline
    }
    /// Withdraws a link nobody joined (and its code), or a rematch nobody accepted.
    func cancelLinkDuel(_ duel: LiveDuel) async {
        let batch = db.batch()
        batch.deleteDocument(db.collection("duels").document(duel.id))
        if let code = duel.code { batch.deleteDocument(db.collection("challengeInvites").document(code)) }
        _ = try? await Self.awaitWrite { done in batch.commit(completion: done) }
    }
    /// Takes the empty place of a duel by link: the words come 5 s later for both.
    func joinDuel(id: String, uid: String, username: String, bolts: Int) async throws -> (duel: LiveDuel, clock: ServerClock?) {
        let ref = db.collection("duels").document(id)
        let found: LiveDuel?
        do { found = try await duel(id: id) } catch where CloudError.code(error) == .permissionDenied { throw CloudError.inviteTaken }
        guard let open = found else { throw CloudError.duelGone }
        if open.to.uid == uid { return (open, nil) }
        guard open.from.uid != uid else { throw CloudError.inviteIsYours }
        guard open.isOpen else { throw CloudError.inviteTaken }
        // Words or a mode this version does not know: say so before taking the place, the friend's duel stays open.
        guard ChallengeRules.cards(open.cardIds, count: LiveDuelRules.words(open.mode)) != nil else { throw CloudError.duelUpdate }
        let (data, clock) = try await stamped(ref, field: "readyAt") { done in
            ref.updateData(["to": uid, "toName": username, "toBolts": bolts, "readyAt": FieldValue.serverTimestamp()], completion: done)
        }
        guard let joined = Self.duel(id: id, data) else { throw CloudError.offline }
        return (joined, clock)
    }
    func duel(id: String) async throws -> LiveDuel? {
        let doc = try await db.collection("duels").document(id).getDocument(source: .server)
        return doc.data().flatMap { Self.duel(id: id, $0) }
    }
    /// Every change of the duel, the other player's included: one read each.
    func listenDuel(id: String, _ change: @escaping (LiveDuel?) -> Void) -> ListenerRegistration {
        db.collection("duels").document(id).addSnapshotListener { snapshot, _ in
            guard let snapshot else { return }
            change(snapshot.data().flatMap { Self.duel(id: id, $0) })
        }
    }
    /// My words behind me so far (the total: a write lost on the way is caught up by the next one).
    /// The 5th is the finish, stamped by the server. Not awaited: Firestore sends them in order.
    func moveInDuel(_ duel: LiveDuel, uid: String, done: Int, skips: Int, completion: @escaping (Error?) -> Void) {
        let side = Self.side(duel, uid)
        var data: [String: Any] = [side + "Done": done, side + "Skips": skips]
        if done >= ChallengeRules.words { data[side + "FinishedAt"] = FieldValue.serverTimestamp() }
        db.collection("duels").document(duel.id).updateData(data, completion: completion)
    }
    /// Chrono: my totals so far; `finish` once the minute is over (or no word is left).
    func moveInChrono(_ duel: LiveDuel, uid: String, done: Int, skips: Int, errors: Int, finish: Bool) {
        let side = Self.side(duel, uid)
        var data: [String: Any] = [side + "Done": done, side + "Skips": skips, side + "Errors": min(errors, 500)]
        if finish { data[side + "FinishedAt"] = FieldValue.serverTimestamp() }
        db.collection("duels").document(duel.id).updateData(data, completion: nil)
    }
    private static func side(_ duel: LiveDuel, _ uid: String) -> String { duel.from.uid == uid ? "from" : "to" }
    func quitDuel(_ duel: LiveDuel, uid: String) {
        db.collection("duels").document(duel.id).updateData([Self.side(duel, uid) + "Quit": true], completion: nil)
    }
    /// An emote (its id only) for the other player, stamped by the server. Best effort.
    func sendEmote(_ duel: LiveDuel, uid: String, emote: DuelEmote) {
        let side = Self.side(duel, uid)
        db.collection("duels").document(duel.id).updateData([side + "Emote": emote.id, side + "EmoteAt": FieldValue.serverTimestamp()], completion: nil)
    }

    /// "Revanche", while both are still on the result: a new duel between the same two, which the last one
    /// names in the same batch, so the other player's screen hears of it. It starts once they accept.
    func askRematch(_ last: LiveDuel, uid: String, username: String, cardIDs: [String], bolts: Int) async throws -> LiveDuel {
        let ref = newDuelRef()
        let other = last.theirs(uid)
        let batch = db.batch()
        var line: [String: Any] = ["from": uid, "fromName": username, "to": other.uid, "toName": other.name, "rematch": last.id, "cardIds": cardIDs,
                                   "fromBolts": bolts, "createdAt": FieldValue.serverTimestamp()]
        if last.mode != .words { line["mode"] = last.mode.rawValue }
        batch.setData(line, forDocument: ref)
        batch.updateData(["again": ref.documentID], forDocument: db.collection("duels").document(last.id))
        guard try await Self.awaitWrite({ done in batch.commit(completion: done) }) else { throw CloudError.offline }
        guard let made = try await duel(id: ref.documentID) else { throw CloudError.offline }
        return made
    }
    func acceptRematch(id: String, bolts: Int) async throws -> (duel: LiveDuel, clock: ServerClock?) {
        let ref = db.collection("duels").document(id)
        let (data, clock) = try await stamped(ref, field: "readyAt") { done in
            ref.updateData(["toBolts": bolts, "readyAt": FieldValue.serverTimestamp()], completion: done)
        }
        guard let started = Self.duel(id: id, data) else { throw CloudError.offline }
        return (started, clock)
    }
    /// "Revanche" once the other player has left: a 48-hour challenge, friend or not, once per duel.
    func sendRevenge(_ last: LiveDuel, uid: String, username: String, cardIDs: [String]) async throws -> Challenge {
        let random = UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12).lowercased()
        let ref = db.collection("challenges").document(ChallengeRules.newId(nowMs: Int(Date().timeIntervalSince1970 * 1000), random: random))
        let other = last.theirs(uid)
        let batch = db.batch()
        batch.setData(["from": uid, "fromName": username, "to": other.uid, "toName": other.name, "duel": last.id, "cardIds": cardIDs,
                       "createdAt": FieldValue.serverTimestamp(), "fromStartedAt": FieldValue.serverTimestamp()], forDocument: ref)
        batch.updateData([Self.side(last, uid) + "Defi": ref.documentID], forDocument: db.collection("duels").document(last.id))
        guard try await Self.awaitWrite({ done in batch.commit(completion: done) }) else { throw CloudError.offline }
        guard let made = try await challenge(id: ref.documentID) else { throw CloudError.offline }
        return made
    }

    // MARK: The Éclairs (Core/DuelRanking.swift, firestore.rules duelRanking)

    /// A player's line, nil before their first duel counted.
    func duelRating(uid: String) async throws -> DuelRating? {
        try await db.collection("duelRanking").document(uid).getDocument(source: .server).data().map { Self.rating(uid: uid, $0) }
    }
    /// Takes a duel into my Éclairs, once: my line and the mark on the duel go together, and the rules check
    /// the result on the duel itself. A line left as it was (a draw, too many duels today): only the mark.
    func countDuel(_ duel: LiveDuel, uid: String, username: String, rating: DuelRating?) async throws {
        let batch = db.batch()
        if let rating {
            var line: [String: Any] = ["username": username, "bolts": rating.bolts, "best": rating.best, "wins": rating.wins, "losses": rating.losses,
                                       "day": rating.day, "today": rating.today, "last": duel.id, "at": FieldValue.serverTimestamp(), "avatar": CNSNNTheme.savedAvatar]
            if let sign = CNSNNTheme.savedSign { line["sign"] = sign }
            batch.setData(line, forDocument: db.collection("duelRanking").document(uid))
        }
        batch.updateData([Self.side(duel, uid) + "Counted": true], forDocument: db.collection("duels").document(duel.id))
        guard try await Self.awaitWrite({ done in batch.commit(completion: done) }) else { throw CloudError.offline }
    }
    /// The best in Éclairs, a few more than shown so suspended players can be left out.
    func duelTop(limit: Int = DuelBolts.top) async throws -> [DuelRating] {
        let docs = try await db.collection("duelRanking").order(by: "bolts", descending: true).limit(to: limit + 10).getDocuments().documents
        return Array(docs.filter(Self.visible).map { Self.rating(uid: $0.documentID, $0.data()) }.prefix(limit))
    }
    /// My place, how many are ranked, and the next place up: two counts and at most two more reads.
    func duelStanding(bolts: Int) async throws -> DuelStanding {
        let lines = db.collection("duelRanking")
        let above = try await Self.count(lines.whereField("bolts", isGreaterThan: bolts))
        var next: DuelStanding.Next?
        if above > 0, let step = try await lines.whereField("bolts", isGreaterThan: bolts).order(by: "bolts").limit(to: 1).getDocuments().documents.first?.data()["bolts"] as? Int {
            next = .init(rank: try await Self.count(lines.whereField("bolts", isGreaterThan: step)) + 1, bolts: step)
        }
        return DuelStanding(rank: above + 1, players: try await Self.count(lines), next: next)
    }
    /// The lines of these players (those who have one), best first.
    func duelRatings(uids: [String]) async throws -> [DuelRating] {
        var all: [DuelRating] = []
        let ids = Array(Set(uids))
        for start in stride(from: 0, to: ids.count, by: 30) {
            let docs = try await db.collection("duelRanking").whereField(FieldPath.documentID(), in: Array(ids[start..<min(start + 30, ids.count)])).getDocuments().documents
            all += docs.filter(Self.visible).map { Self.rating(uid: $0.documentID, $0.data()) }
        }
        return all.sorted { $0.bolts > $1.bolts }
    }
    /// My duels made after `cursor` (a duel id starts with its creation time).
    func duelsAfter(uid: String, cursor: String) async throws -> [LiveDuel] {
        var all: [LiveDuel] = []
        for field in ["from", "to"] {
            let docs = try await db.collection("duels").whereField(field, isEqualTo: uid).order(by: FieldPath.documentID())
                .start(after: [cursor]).limit(to: 50).getDocuments(source: .server).documents
            all += docs.compactMap { Self.duel(id: $0.documentID, $0.data()) }
        }
        return all
    }
    nonisolated static func rating(uid: String, _ d: [String: Any]) -> DuelRating {
        func int(_ key: String) -> Int { (d[key] as? NSNumber)?.intValue ?? 0 }
        return DuelRating(uid: uid, name: d["username"] as? String ?? "Joueur", bolts: int("bolts"), best: int("best"), wins: int("wins"), losses: int("losses"),
                          day: d["day"] as? String ?? "", today: (d["today"] as? [String: Any])?.compactMapValues { ($0 as? NSNumber)?.intValue } ?? [:],
                          avatar: (d["avatar"] as? NSNumber)?.intValue, sign: d["sign"] as? String)
    }

    /// Random opponent, first: someone already waiting in the line (the closest in Éclairs, see DuelMatch), taken in one batch
    /// with my own place gone. Nil when nobody is there (or everyone was taken just before).
    func takeOpponent(uid: String, username: String, cardIDs: [String], clock: ServerClock, bolts: Int, waitedMs: Int) async throws -> (duel: LiveDuel, clock: ServerClock?)? {
        let since = Timestamp(date: Date(timeIntervalSince1970: TimeInterval(clock.now(localMs: Int(Date().timeIntervalSince1970 * 1000)) - LiveDuelRules.searchMs) / 1000))
        let docs = try await db.collection("duelQueue").whereField("at", isGreaterThan: since).order(by: "at").limit(to: 10)
            .getDocuments(source: .server).documents
        let waiting = docs.compactMap { doc -> DuelMatch.Place? in
            let d = doc.data()
            guard doc.documentID != uid, d["duel"] as? String == "", let name = d["name"] as? String else { return nil }
            return .init(uid: doc.documentID, name: name, bolts: (d["bolts"] as? NSNumber)?.intValue, atMs: (d["at"] as? Timestamp).map(Self.millis) ?? 0)
        }
        for place in DuelMatch.order(waiting, mine: bolts, waitedMs: waitedMs) {
            let ref = newDuelRef()
            let batch = db.batch()
            var line: [String: Any] = ["from": uid, "fromName": username, "to": place.uid, "toName": place.name, "random": true, "cardIds": cardIDs,
                                       "fromBolts": bolts, "createdAt": FieldValue.serverTimestamp(), "readyAt": FieldValue.serverTimestamp()]
            if let theirs = place.bolts { line["toBolts"] = theirs }
            batch.setData(line, forDocument: ref)
            batch.updateData(["duel": ref.documentID], forDocument: db.collection("duelQueue").document(place.uid))
            batch.deleteDocument(db.collection("duelQueue").document(uid))
            do {
                let (data, learnt) = try await stamped(ref, field: "readyAt") { done in batch.commit(completion: done) }
                guard let duel = Self.duel(id: ref.documentID, data) else { continue }
                return (duel, learnt)
            } catch where CloudError.code(error) == .permissionDenied { continue }
        }
        return nil
    }
    /// Then, a place in the line, at the server's time: whoever comes next takes me.
    func enterDuelQueue(uid: String, username: String, bolts: Int) async throws -> ServerClock? {
        let ref = db.collection("duelQueue").document(uid)
        return try await stamped(ref, field: "at") { done in
            ref.setData(["name": username, "at": FieldValue.serverTimestamp(), "duel": "", "bolts": bolts], completion: done)
        }.clock
    }
    /// The duel my place was taken for, as soon as someone takes it.
    func listenDuelQueue(uid: String, _ taken: @escaping (String) -> Void) -> ListenerRegistration {
        db.collection("duelQueue").document(uid).addSnapshotListener { snapshot, _ in
            if let id = snapshot?.data()?["duel"] as? String, !id.isEmpty { taken(id) }
        }
    }
    /// Leaves the line, unless someone took my place in the meantime: then that duel.
    func leaveDuelQueue(uid: String) async -> String? {
        let ref = db.collection("duelQueue").document(uid)
        if let id = try? await ref.getDocument(source: .server).data()?["duel"] as? String, !id.isEmpty {
            try? await ref.delete()
            return id
        }
        try? await ref.delete()
        return nil
    }
    nonisolated static func duel(id: String, _ d: [String: Any]) -> LiveDuel? {
        guard let from = d["from"] as? String, let to = d["to"] as? String, let ids = d["cardIds"] as? [String] else { return nil }
        // A write of ours not yet stamped: the server's time comes with the next snapshot.
        let created = (d["createdAt"] as? Timestamp).map(millis) ?? Int(Date().timeIntervalSince1970 * 1000)
        func ms(_ key: String) -> Int? { (d[key] as? Timestamp).map(millis) }
        func side(_ key: String, uid: String) -> LiveDuel.Side {
            .init(uid: uid, name: d[key + "Name"] as? String ?? "Joueur", done: d[key + "Done"] as? Int ?? 0, skips: d[key + "Skips"] as? Int ?? 0,
                  finishedMs: ms(key + "FinishedAt"), quit: d[key + "Quit"] as? Bool ?? false, errors: d[key + "Errors"] as? Int ?? 0,
                  bolts: d[key + "Bolts"] as? Int, counted: d[key + "Counted"] as? Bool ?? false,
                  emote: d[key + "Emote"] as? String, emoteMs: ms(key + "EmoteAt"))
        }
        // A mode made by a newer version: no words to show here, the screen asks for an update.
        let mode = DuelMode.of(d["mode"] as? String)
        return LiveDuel(id: id, cardIds: mode == nil ? [] : ids, createdMs: created, startMs: ms("readyAt").map { $0 + LiveDuelRules.countdownMs },
                        from: side("from", uid: from), to: side("to", uid: to), code: d["code"] as? String, mode: mode ?? .words, again: d["again"] as? String)
    }

    // MARK: Crowns

    /// Last week's number 1 and the last tournament's winner (written by Firebase/tools/champions.mjs). One read.
    func champions() async throws -> Champions {
        let d = try await db.collection("meta").document("champions").getDocument().data() ?? [:]
        return Champions(weekMonday: d["weekMonday"] as? String ?? "", weekUid: d["weekUid"] as? String ?? "", weekName: d["weekName"] as? String ?? "",
                         tournamentWeek: d["tournamentWeek"] as? String ?? "", tournamentUid: d["tournamentUid"] as? String ?? "",
                         tournamentName: d["tournamentName"] as? String ?? "",
                         // 1.7.1: the badge of the Mots du jour (champions.mjs dailyBadges, level * 2 + sparkle), the only badge now.
                         badges: (d["dailyBadges"] as? [String: Any])?.compactMapValues { ($0 as? NSNumber)?.intValue })
    }

    // MARK: Update prompt and message of CNSNN (1.7.2)

    /// `meta/app`, written by Yasin from the console: this platform's latest and minimum versions, and the
    /// message of CNSNN (see Core/AppNotice.swift). One read, at most every 6 hours.
    func appConfig() async throws -> AppConfig {
        let d = try await db.collection("meta").document("app").getDocument().data() ?? [:]
        let mine = d["ios"] as? [String: Any] ?? [:]
        var message: AppMessage?
        if let m = d["message"] as? [String: Any] {
            message = AppMessage(id: m["id"] as? String ?? "", title: m["title"] as? String ?? "", text: m["text"] as? String ?? "",
                                 signature: m["signature"] as? String, button: m["button"] as? String, platform: m["platform"] as? String,
                                 below: m["below"] as? String, uids: m["uids"] as? [String], until: m["until"] as? String)
        }
        return AppConfig(latest: mine["latest"] as? String, minimum: mine["minimum"] as? String, message: message)
    }
    /// The app version on this iPhone, on the profile, so the admin can count who has not updated. Once per version.
    func reportAppVersion(uid: String, version: String) async throws {
        try await db.collection("users").document(uid).updateData(["appVersion": String(version.prefix(20)), "platform": "ios",
                                                                   "appSeenAt": FieldValue.serverTimestamp()])
    }

    // MARK: Weekly tournament

    /// An empty week (or uid) would make Firestore raise an Objective-C exception, which Swift cannot
    /// catch: the app would crash (seen in 1.7 on the tournament screen). Throw a normal error instead.
    private func tournament(_ week: String, uid: String? = nil) throws -> DocumentReference {
        guard !week.isEmpty, uid?.isEmpty != true else { throw CloudError.offline }
        return db.collection("tournaments").document(week)
    }
    private static var nowMs: Int { Int(Date().timeIntervalSince1970 * 1000) }
    /// The players signed up for a week (the draw takes the first 64, or 96: TournamentRules.maxPlayers(week:)).
    func tournamentPlayers(week: String) async throws -> [TournamentPlayer] {
        try await tournament(week).collection("players").order(by: "at").limit(to: 200).getDocuments(source: .server).documents.compactMap { doc in
            guard let at = doc.data()["at"] as? Timestamp else { return nil }
            return TournamentPlayer(uid: doc.documentID, name: doc.data()["name"] as? String ?? "Joueur", atMs: Self.millis(at))
        }
    }
    /// How many have signed up (one read, whatever the number).
    func tournamentCount(week: String) async throws -> Int {
        try await tournament(week).collection("players").count.getAggregation(source: .server).count.intValue
    }
    func isSignedUp(week: String, uid: String) async throws -> Bool {
        try await tournament(week, uid: uid).collection("players").document(uid).getDocument(source: .server).exists
    }
    /// My place in the sign-ups (1 = the first one), nil when I am not signed up: past the places of the
    /// bracket, my place on the waiting list. One read for my sign-up, one for the count before it.
    func signUpPlace(week: String, uid: String) async throws -> Int? {
        let players = try tournament(week, uid: uid).collection("players")
        guard let at = try await players.document(uid).getDocument(source: .server).data()?["at"] as? Timestamp else { return nil }
        return try await players.whereField("at", isLessThan: at).count.getAggregation(source: .server).count.intValue + 1
    }
    func signUp(week: String, uid: String, username: String) async throws {
        let ref = try tournament(week, uid: uid).collection("players").document(uid)
        guard try await Self.awaitWrite({ done in ref.setData(["uid": uid, "name": username, "at": FieldValue.serverTimestamp(), "v": TournamentRules.version], completion: done) }) else { throw CloudError.offline }
    }
    func withdraw(week: String, uid: String) async throws {
        let ref = try tournament(week, uid: uid).collection("players").document(uid)
        guard try await Self.awaitWrite({ done in ref.delete(completion: done) }) else { throw CloudError.offline }
    }
    /// The runs of a week from a round on (the earlier ones never change and stay on the phone).
    func tournamentRuns(week: String, fromRound: Int) async throws -> [TournamentRun] {
        try await tournament(week).collection("runs").whereField("round", isGreaterThanOrEqualTo: fromRound).limit(to: 300)
            .getDocuments(source: .server).documents.compactMap { Self.run($0.data()) }
    }
    func tournamentRun(week: String, round: Int, uid: String) async throws -> TournamentRun? {
        try await tournament(week, uid: uid).collection("runs").document("\(round)_\(uid)").getDocument(source: .server).data().flatMap(Self.run)
    }
    /// Starts my clock for a round (once), then gives its words: drawn by the first player to start.
    func startTournamentRound(week: String, round: Int, uid: String) async throws -> (run: TournamentRun, cardIds: [String], clock: ServerClock?) {
        let runRef = try tournament(week, uid: uid).collection("runs").document("\(round)_\(uid)")
        var run = try await runRef.getDocument(source: .server).data().flatMap(Self.run)
        var clock: ServerClock?
        if run == nil {
            let sent = Self.nowMs
            guard try await Self.awaitWrite({ done in runRef.setData(["uid": uid, "round": round, "startedAt": FieldValue.serverTimestamp()], completion: done) }) else { throw CloudError.offline }
            run = try await runRef.getDocument(source: .server).data().flatMap(Self.run)
            if let run { var learnt = ServerClock(); learnt.learn(serverMs: run.startedMs, sentMs: sent, receivedMs: Self.nowMs); clock = learnt }
        }
        guard let run else { throw CloudError.offline }
        let roundRef = try tournament(week).collection("rounds").document("\(round)")
        if let ids = try await roundRef.getDocument(source: .server).data()?["cardIds"] as? [String] { return (run, ids, clock) }
        do {
            _ = try await Self.awaitWrite { done in
                roundRef.setData(["cardIds": TournamentRules.draw(week: week, round: round), "at": FieldValue.serverTimestamp()], completion: done)
            }
        } catch where CloudError.code(error) == .permissionDenied {} // Someone else drew them just before.
        guard let ids = try await roundRef.getDocument(source: .server).data()?["cardIds"] as? [String] else { throw CloudError.offline }
        return (run, ids, clock)
    }
    func finishTournamentRound(week: String, round: Int, uid: String, skips: Int, errors: Int) async throws -> Bool {
        let ref = try tournament(week, uid: uid).collection("runs").document("\(round)_\(uid)")
        return try await Self.awaitWrite { done in
            ref.updateData(["finishedAt": FieldValue.serverTimestamp(), "skips": skips, "errors": errors], completion: done)
        }
    }
    nonisolated static func run(_ d: [String: Any]) -> TournamentRun? {
        guard let uid = d["uid"] as? String, let round = d["round"] as? Int, let started = d["startedAt"] as? Timestamp else { return nil }
        return TournamentRun(uid: uid, round: round, startedMs: millis(started), finishedMs: (d["finishedAt"] as? Timestamp).map(millis),
                             skips: d["skips"] as? Int ?? 0, errors: d["errors"] as? Int ?? 0)
    }

    // MARK: Cards

    /// Version of the approved catalogue (`meta/cards`), moved by moderators: the cards are downloaded
    /// again only when it changed, which saves the free plan's daily reads. Nil when never set.
    func cardsVersion() async throws -> Int? {
        let doc = try await db.collection("meta").document("cards").getDocument(source: .server)
        return (doc.data()?["updatedAt"] as? Timestamp).map(Self.millis)
    }
    func cards() async throws -> [Card] {
        let snap = try await db.collection("cards").whereField("status",isEqualTo:"approved").limit(to:500).getDocuments(source: .server)
        return snap.documents.compactMap { decode($0.documentID,$0.data()) }
    }
    private func bumpCardsVersion(_ batch: WriteBatch) {
        batch.setData(["updatedAt": FieldValue.serverTimestamp()], forDocument: db.collection("meta").document("cards"))
    }
    /// Proposes a card under its normalized word, which makes duplicates impossible,
    /// and consumes the anti-spam quota (10 s apart, 10 per 24 h) in the same batch.
    func submit(card: Card, uid: String) async throws -> Card {
        let id = WordEngine.normalize(card.wordFull)
        let ref = db.collection("cards").document(id)
        do {
            let existing = try await ref.getDocument(source: .server)
            if existing.exists { throw existing.data()?["status"] as? String == "approved" ? CloudError.wordInGame : CloudError.duplicateWord }
        } catch where CloudError.code(error) == .permissionDenied {
            // Someone else's pending or refused proposal: it exists but is private.
            throw CloudError.duplicateWord
        }
        let userRef = db.collection("users").document(uid)
        let profile = try await userRef.getDocument(source: .server).data() ?? [:]
        var quota: [String: Any] = ["updatedAt": FieldValue.serverTimestamp(), "lastProposalAt": FieldValue.serverTimestamp()]
        if let last = (profile["lastProposalAt"] as? Timestamp)?.dateValue(), Date().timeIntervalSince(last) < 11 { throw CloudError.proposalTooSoon }
        if let window = profile["proposalWindowAt"] as? Timestamp, Date().timeIntervalSince(window.dateValue()) < 24 * 3600 - 60 {
            let count = (profile["proposalCount"] as? Int ?? 0) + 1
            guard count <= 10 else { throw CloudError.proposalQuota }
            quota["proposalWindowAt"] = window; quota["proposalCount"] = count
        } else {
            quota["proposalWindowAt"] = FieldValue.serverTimestamp(); quota["proposalCount"] = 1
        }
        let author = profile["username"] as? String ?? "Joueur"
        let batch = db.batch()
        batch.setData(["wordFull":card.wordFull,"wordNoVowels":WordEngine.consonants(card.wordFull),"normalizedAnswer":id,"hint":card.hint,"category":card.category.rawValue,"difficulty":card.difficulty.rawValue,"createdBy":uid,"createdAt":FieldValue.serverTimestamp(),"status":"pending","authorName":author], forDocument: ref)
        batch.updateData(quota, forDocument: userRef)
        try await batch.commit()
        var stored = card; stored.id = id; stored.author = author
        return stored
    }
    func submissions(uid: String) async throws -> [Submission] {
        let snap = try await db.collection("cards").whereField("createdBy",isEqualTo:uid).order(by:"createdAt",descending:true).limit(to:100).getDocuments()
        return snap.documents.compactMap { doc in
            guard let card = decode(doc.documentID,doc.data()) else { return nil }
            var s = Submission(card:card); s.id = doc.documentID
            s.createdAt = (doc.data()["createdAt"] as? Timestamp)?.dateValue() ?? Date()
            return s
        }
    }
    func report(cardID: String, reason: String) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        do {
            try await db.collection("reports").document(uid+"_"+cardID).setData(["userId":uid,"cardId":cardID,"reason":reason,"createdAt":FieldValue.serverTimestamp(),"status":"pending"])
        } catch where CloudError.code(error) == .permissionDenied { throw CloudError.alreadyReported }
    }

    /// Reports an offensive pseudo seen on the leaderboard.
    func report(player: String, username: String) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        do {
            try await db.collection("playerReports").document(uid + "_" + player).setData(["userId": uid, "playerId": player, "username": username,
                "reason": "Pseudo inapproprié", "createdAt": FieldValue.serverTimestamp(), "status": "pending"])
        } catch where CloudError.code(error) == .permissionDenied { throw CloudError.alreadyReported }
    }

    // MARK: Moderation

    func isSuspended(uid: String) async throws -> Bool {
        try await db.collection("banned").document(uid).getDocument(source: .server).exists
    }
    /// Suspends a player and hides them from the rankings. Nothing is deleted: lifting the suspension
    /// gives back every result and total.
    func suspend(player: String, username: String, reason: String) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        let hide = try await hidingWrites(player: player, suspended: true)
        try await commit([.set(["username": username, "reason": reason, "bannedAt": FieldValue.serverTimestamp(), "bannedBy": uid], db.collection("banned").document(player))] + hide)
    }
    func unsuspend(player: String) async throws {
        let show = try await hidingWrites(player: player, suspended: false)
        try await commit([.delete(db.collection("banned").document(player))] + show)
    }
    /// Sets or clears the `suspended` flag on the player's totals and every daily result.
    private func hidingWrites(player: String, suspended: Bool) async throws -> [BatchWrite] {
        let flag: [String: Any] = ["suspended": suspended ? true : FieldValue.delete()]
        var refs = try await db.collection("dailyResults").whereField("userId", isEqualTo: player).getDocuments(source: .server).documents.map(\.reference)
        let board = db.collection("leaderboard").document(player)
        if try await board.getDocument(source: .server).exists { refs.append(board) }
        let sprint = db.collection("sprintRecords").document(player)
        if try await sprint.getDocument(source: .server).exists { refs.append(sprint) }
        let duels = db.collection("duelRanking").document(player)
        if try await duels.getDocument(source: .server).exists { refs.append(duels) }
        return refs.map { BatchWrite.update(flag, $0) }
    }
    func suspendedPlayers() async throws -> [SuspendedPlayer] {
        try await db.collection("banned").limit(to: 100).getDocuments(source: .server).documents.map {
            SuspendedPlayer(id: $0.documentID, username: $0.data()["username"] as? String ?? "Joueur", reason: $0.data()["reason"] as? String ?? "")
        }
    }
    func pendingPlayerReports() async throws -> [PlayerReport] {
        try await db.collection("playerReports").whereField("status", isEqualTo: "pending").limit(to: 50).getDocuments(source: .server).documents.compactMap { doc in
            let d = doc.data()
            guard let player = d["playerId"] as? String, let name = d["username"] as? String else { return nil }
            return PlayerReport(id: doc.documentID, playerID: player, username: name, reason: d["reason"] as? String ?? "")
        }
    }
    func resolve(playerReport: PlayerReport) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        try await db.collection("playerReports").document(playerReport.id).updateData(["status": "resolved", "reviewedBy": uid, "reviewedAt": FieldValue.serverTimestamp()])
    }

    func isAdmin() async throws -> Bool {
        guard let user = auth.currentUser else { return false }
        if try await user.getIDTokenResult(forcingRefresh:true).claims["admin"] as? Bool == true { return true }
        return try await db.collection("admins").document(user.uid).getDocument(source: .server).exists
    }
    func pendingCards() async throws -> [Card] {
        let snap = try await db.collection("cards").whereField("status",isEqualTo:"pending").limit(to:50).getDocuments(source: .server)
        var cards: [Card] = []
        for doc in snap.documents {
            guard var card = decode(doc.documentID, doc.data()) else { continue }
            // Proposals made before the author's pseudo was stored on the card.
            if card.author == nil, let uid = doc.data()["createdBy"] as? String {
                card.author = try? await db.collection("users").document(uid).getDocument().data()?["username"] as? String
            }
            cards.append(card)
        }
        return cards
    }
    /// Approves or refuses a proposal, optionally fixing its hint, category or difficulty.
    func review(card: Card, approved: Bool) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        var fields: [String: Any] = ["status":approved ? "approved":"rejected","reviewedBy":uid,"reviewedAt":FieldValue.serverTimestamp(),
            "wordNoVowels":WordEngine.consonants(card.wordFull),"hint":card.hint,"category":card.category.rawValue,"difficulty":card.difficulty.rawValue]
        // Older proposals carry no pseudo: the moderator's copy (read from the author's profile) fills it in.
        if let author = card.author { fields["authorName"] = author }
        let batch = db.batch()
        batch.updateData(fields, forDocument: db.collection("cards").document(card.id))
        bumpCardsVersion(batch)
        try await batch.commit()
    }
    func pendingReports() async throws -> [CardReport] {
        let snap = try await db.collection("reports").whereField("status",isEqualTo:"pending").limit(to:50).getDocuments(source: .server)
        var reports: [CardReport] = snap.documents.compactMap { doc in
            guard let cardID = doc.data()["cardId"] as? String, let reason = doc.data()["reason"] as? String else { return nil }
            return CardReport(id:doc.documentID,cardID:cardID,reason:reason)
        }
        for index in reports.indices {
            reports[index].word = try? await db.collection("cards").document(reports[index].cardID).getDocument().data()?["wordFull"] as? String
        }
        return reports
    }
    func withdraw(report: CardReport) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        let batch = db.batch()
        batch.updateData(["status": "rejected", "reviewedBy": uid, "reviewedAt": FieldValue.serverTimestamp()], forDocument: db.collection("cards").document(report.cardID))
        batch.updateData(["status": "resolved", "reviewedBy": uid, "reviewedAt": FieldValue.serverTimestamp()], forDocument: db.collection("reports").document(report.id))
        bumpCardsVersion(batch)
        try await batch.commit()
    }
    func resolve(report: CardReport) async throws {
        guard let uid = auth.currentUser?.uid else { throw CloudError.authentication }
        try await db.collection("reports").document(report.id).updateData(["status":"resolved","reviewedBy":uid,"reviewedAt":FieldValue.serverTimestamp()])
    }

    // MARK: Decoding

    private func decode(_ id: String, _ d: [String:Any]) -> Card? {
        guard let word = d["wordFull"] as? String, let hint = d["hint"] as? String,
        let category = CNSNNCore.Category(rawValue:d["category"] as? String ?? ""),
        let difficulty = Difficulty(rawValue:d["difficulty"] as? String ?? ""),
        let status = ReviewStatus(rawValue:d["status"] as? String ?? "") else { return nil }
        return Card(id:id,wordFull:word,hint:hint,category:category,difficulty:difficulty,status:status,author:d["authorName"] as? String)
    }
    private static func session(day: String, _ d: [String: Any]) -> DailySessionState? {
        guard let cardID = d["cardId"] as? String, let started = d["startedAt"] as? Timestamp else { return nil }
        return DailySessionState(day: day, cardID: cardID, startedAt: started.dateValue(), hintUsed: d["hintUsed"] as? Bool ?? false, finished: d["finishedAt"] != nil,
                                 vowelsUsed: d["vowelsUsed"] as? Bool ?? false, lettersUsed: d["lettersUsed"] as? Int ?? 0, guesses: d["guesses"] as? Int ?? 0,
                                 revealed: d["revealed"] as? Bool == true)
    }
    private static func attempt(day: String, _ d: [String: Any]) -> Attempt? {
        guard let cardID = d["cardId"] as? String, let timeMs = d["timeMs"] as? Int else { return nil }
        let date = (d["finishedAt"] as? Timestamp)?.dateValue() ?? Date()
        return Attempt(cardID: cardID, mode: .daily, correct: d["correct"] as? Bool ?? false, timeMs: timeMs, points: 0, date: date, dailyKey: day,
                       catchUp: d["catchUp"] as? Bool == true ? true : nil, scoreMs: d["scoreMs"] as? Int)
    }
    private static func entry(uid: String, _ d: [String: Any]) -> LeaderboardEntry? {
        guard let played = d["played"] as? Int else { return nil }
        return LeaderboardEntry(uid: uid, username: d["username"] as? String ?? "Joueur", played: played,
                                wins: d["wins"] as? Int ?? 0, streak: d["streak"] as? Int ?? 0, bestStreak: d["bestStreak"] as? Int ?? 0,
                                bestTimeMs: d["bestTimeMs"] as? Int, lastWinDay: d["lastWinDay"] as? String ?? "",
                                month: d["month"] as? Int ?? 0, monthSaved: d["monthSaved"] as? Int ?? 0, monthPlayed: d["monthPlayed"] as? Int ?? 0,
                                week: d["week"] as? Int ?? 0, weekFound: d["weekFound"] as? Int ?? 0, weekTimeMs: d["weekTimeMs"] as? Int ?? 0,
                                weekPlayed: d["weekPlayed"] as? Int ?? 0, freezes: d["freezes"] as? Int, frozen: d["frozen"] as? [String] ?? [],
                                avatar: d["avatar"] as? Int, sign: d["sign"] as? String)
    }
    /// Same arithmetic as the `tallies` rule in Firebase/firestore.rules.
    /// A caught-up day (`catchUp`) counts in the week only: the streak and the best time stay those of days played on time.
    static func tally(old: LeaderboardEntry?, uid: String, username: String, day: String, correct: Bool, timeMs: Int, scoreMs: Int, catchUp: Bool = false, avatar: Int? = nil, sign: String? = nil) -> [String: Any] {
        let lastWin = old?.lastWinDay ?? "", oldStreak = old?.streak ?? 0
        let laterWin = !catchUp && correct && day > lastWin
        let previous = DailySchedule.dayNumber(forKey: day).map { $0 - 1 } == DailySchedule.dayNumber(forKey: lastWin)
        let have = old?.freezes ?? 0
        let use = laterWin ? Freeze.use(have: have, lastWin: lastWin, day: day) : 0
        let streak = catchUp ? oldStreak : laterWin ? (previous || use > 0 ? oldStreak + 1 : 1) : (!correct && day > lastWin ? 0 : oldStreak)
        let best: Any = !catchUp && correct ? (min(old?.bestTimeMs ?? timeMs, timeMs) as Any) : (old?.bestTimeMs.map { $0 as Any } ?? NSNull())
        let month = DailyScore.tally(old: old?.monthTally ?? DailyScore.Month(month: 0, saved: 0, played: 0), day: day, scoreMs: scoreMs)
        // The month stays tallied for the apps from before the weekly ranking (iOS 1.0, Android).
        let week = DailyScore.tally(old: old?.weekTally ?? .none, day: day, correct: correct, scoreMs: scoreMs)
        var tally: [String: Any] = ["uid":uid,"username":username,"played":(old?.played ?? 0) + 1,
                "month":month.month,"monthSaved":month.saved,"monthPlayed":month.played,"monthRank":month.rank,
                "week":week.week,"weekFound":week.found,"weekTimeMs":week.timeMs,"weekPlayed":week.played,"weekRank":week.rank,
                "wins":(old?.wins ?? 0) + (correct ? 1 : 0),"streak":streak,"bestStreak":max(old?.bestStreak ?? 0, streak),
                "bestTimeMs":best,"lastWinDay":laterWin ? day : lastWin,"lastResult":day,"updatedAt":FieldValue.serverTimestamp(),
                "freezes":Freeze.after(have: have, use: use, laterWin: laterWin, streak: streak),"frozen":(old?.frozen ?? []) + Freeze.days(use, before: day)]
        if let avatar = avatar ?? old?.avatar { tally["avatar"] = avatar }
        // The sign follows the player's current choice (none: the initial); an older app passes the colour only.
        if let sign = avatar == nil ? old?.sign : sign { tally["sign"] = sign }
        return tally
    }
    /// Milliseconds exactly as the rules' `timestamp.toMillis()`.
    nonisolated static func millis(_ t: Timestamp) -> Int { Int(t.seconds) * 1000 + Int(t.nanoseconds) / 1_000_000 }

    /// Waits for the server to confirm a write, up to `timeout`. Firestore keeps unconfirmed writes
    /// queued and sends them later, so a timeout is not a failure, only "not confirmed yet".
    /// Runs a Firestore transaction through its completion handler. The SDK's async overload, called from
    /// this main-actor class, runs the update block on Firestore's queue as if it were main-actor code,
    /// which crashes the app ("freed pointer was not the last allocation").
    nonisolated static func transact(_ db: Firestore, _ body: @escaping @Sendable (Transaction) throws -> Any?) async throws -> Any? {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Any?, Error>) in
            db.runTransaction({ transaction, errorPointer -> Any? in
                do { return try body(transaction) } catch {
                    errorPointer?.pointee = error as NSError
                    return nil
                }
            }, completion: { value, error in
                if let error { continuation.resume(throwing: error) } else { continuation.resume(returning: value) }
            })
        }
    }
    static func awaitWrite(timeout: TimeInterval = 10, _ start: (@escaping (Error?) -> Void) -> Void) async throws -> Bool {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Bool, Error>) in
            let gate = OnceGate()
            start { error in
                gate.run { if let error { continuation.resume(throwing: error) } else { continuation.resume(returning: true) } }
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + timeout) { gate.run { continuation.resume(returning: false) } }
        }
    }
}

private final class OnceGate: @unchecked Sendable {
    private let lock = NSLock()
    private var done = false
    func run(_ body: () -> Void) {
        lock.lock(); defer { lock.unlock() }
        guard !done else { return }
        done = true; body()
    }
}

enum CloudError: LocalizedError {
    case authentication
    case permanentAccountAlreadyConnected
    case offline
    case progressTooLarge
    case duplicateWord
    case wordInGame
    case proposalTooSoon
    case proposalQuota
    case alreadyReported
    case friendNotFound
    case friendIsYou
    case noGuessesLeft
    case suspended
    case challengeUnavailable
    case deletionPending
    case inviteNotFound
    case inviteIsYours
    case inviteTaken
    case inviteExpired
    case duelGone
    case duelUpdate
    case revengeSent
    case usernameTaken
    case usernameInvalid
    case serverFull

    /// The few Firebase error codes the app reacts to.
    enum Code { case emailInUse, wrongCredentials, weakPassword, invalidEmail, requiresRecentLogin, network, tooManyRequests, permissionDenied, unavailable, serverFull, other }
    static func code(_ error: Error) -> Code {
        if (error as? CloudError) == .serverFull { return .serverFull }
        let error = error as NSError
        switch (error.domain, error.code) {
        case ("FIRAuthErrorDomain", 17007), ("FIRAuthErrorDomain", 17025), ("FIRAuthErrorDomain", 17012): return .emailInUse
        case ("FIRAuthErrorDomain", 17004), ("FIRAuthErrorDomain", 17009), ("FIRAuthErrorDomain", 17011): return .wrongCredentials
        case ("FIRAuthErrorDomain", 17026): return .weakPassword
        case ("FIRAuthErrorDomain", 17008): return .invalidEmail
        case ("FIRAuthErrorDomain", 17014): return .requiresRecentLogin
        case ("FIRAuthErrorDomain", 17020): return .network
        case ("FIRAuthErrorDomain", 17010): return .tooManyRequests
        case ("FIRFirestoreErrorDomain", 7): return .permissionDenied
        case ("FIRFirestoreErrorDomain", 8): return .serverFull
        case ("FIRFirestoreErrorDomain", 14), ("FIRFirestoreErrorDomain", 4): return .unavailable
        default: return .other
        }
    }
    /// A short French explanation for any error shown to the player. The failure also goes to Crashlytics with
    /// the place it happened (the caller's file and function).
    static func message(_ error: Error, file: String = #fileID, line: Int = #line, function: String = #function) -> String {
        Diagnostics.report(error, file: file, line: line, function: function)
        if let error = error as? CloudError { return error.errorDescription ?? "" }
        switch code(error) {
        case .emailInUse: return "Cette adresse a déjà un compte CNSNN. Activez « J’ai déjà un compte » pour vous y connecter."
        case .wrongCredentials: return "Adresse ou mot de passe incorrect."
        case .weakPassword: return "Choisissez un mot de passe d’au moins 8 caractères."
        case .invalidEmail: return "Cette adresse email n’est pas valide."
        case .requiresRecentLogin: return "Pour votre sécurité, saisissez à nouveau votre mot de passe."
        case .network, .unavailable: return CloudError.offline.errorDescription ?? ""
        case .tooManyRequests: return "Trop de tentatives. Réessayez dans quelques minutes."
        case .permissionDenied: return "Action refusée par le serveur. Mettez l’application à jour puis réessayez."
        case .serverFull: return CloudError.serverFull.errorDescription ?? ""
        // Never the SDK's raw text (« Stream removed »…), like Android.
        case .other: return "Une erreur est survenue. Réessayez."
        }
    }
    var errorDescription: String? {
        switch self {
        case .authentication: "Connectez-vous avant cette action."
        case .permanentAccountAlreadyConnected: "Un compte permanent est déjà connecté. Fermez cette fenêtre pour retrouver votre profil."
        case .offline: "Pas de connexion au serveur. Vérifiez le réseau puis réessayez."
        case .progressTooLarge: "Votre historique est trop volumineux pour être synchronisé."
        case .duplicateWord: "Ce mot a déjà été proposé. Essayez-en un autre."
        case .wordInGame: "Ce mot est déjà dans le jeu. Essayez-en un autre."
        case .proposalTooSoon: "Patientez 10 secondes entre deux propositions."
        case .proposalQuota: "Vous avez atteint la limite de 10 propositions par jour. Revenez demain."
        case .alreadyReported: "Votre signalement est déjà envoyé. Merci !"
        case .friendNotFound: "Aucun joueur n’a ce code. Vérifiez les 6 caractères."
        case .friendIsYou: "C’est votre propre code. Envoyez-le à vos amis !"
        case .noGuessesLeft: "Vous avez utilisé vos 20 essais pour aujourd’hui."
        case .suspended: "Votre compte est suspendu : les défis ne sont pas disponibles."
        case .challengeUnavailable: "Ce défi n’est plus disponible. Mettez l’application à jour si le problème continue."
        case .deletionPending: "La suppression de votre compte n’était pas terminée. Elle reprend."
        case .inviteNotFound: "Aucun défi n’a ce code. Vérifiez les 6 caractères."
        case .inviteIsYours: "C’est votre propre défi. Envoyez le lien à un ami !"
        case .inviteTaken: "Quelqu’un a déjà rejoint ce défi. Demandez un nouveau lien."
        case .inviteExpired: "Ce défi a expiré : on a 48 h pour le rejoindre. Demandez un nouveau lien."
        case .duelUpdate: "Votre adversaire a une autre version de l’appli : ce duel ne peut pas se jouer. Mettez CNSNN à jour, puis relancez un duel."
        case .revengeSent: "Votre revanche est déjà partie pour ce duel."
        case .duelGone: "Ce duel n’existe plus : votre ami l’a annulé ou il a expiré. Demandez-lui un nouveau code."
        case .usernameTaken: "Ce pseudo est déjà pris. Choisissez-en un autre."
        case .usernameInvalid: "Ce pseudo ne peut pas contenir de « / ». Choisissez-en un autre."
        case .serverFull: "Beaucoup de joueurs en ce moment : le serveur de CNSNN est saturé. Le mot du jour classé et les classements reviennent dans quelques minutes. Les autres modes restent jouables."
        }
    }
    /// How long the app waits after a full-server refusal before it tries again by itself.
    static let serverFullPause: TimeInterval = 180
    /// Firestore's free daily quota starts again at midnight in California (9 h in Paris most of the year).
    static func quotaReset(after now: Date = Date()) -> Date {
        var california = Calendar(identifier: .gregorian)
        california.timeZone = TimeZone(identifier: "America/Los_Angeles") ?? .current
        return california.nextDate(after: now, matching: DateComponents(hour: 0, minute: 0), matchingPolicy: .nextTime) ?? now.addingTimeInterval(3600)
    }
    /// "9 h", in the phone's time zone.
    static func quotaResetText(after now: Date = Date()) -> String {
        let time = Calendar.current.dateComponents([.hour, .minute], from: quotaReset(after: now))
        return "\(time.hour ?? 9) h" + ((time.minute ?? 0) > 0 ? String(format: "%02d", time.minute ?? 0) : "")
    }
}
