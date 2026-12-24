import Foundation
import Observation
import CNSNNCore

/// The player's duels as this phone knows them, the twin of Android's DuelStore: their Éclairs and place,
/// their last duels (kept on the phone, only the new ones are read), the ranking. Read when the Duel screen
/// is open, at most every 3 minutes, and brought up to date by each duel played.
@MainActor @Observable final class DuelStore {
    /// What a duel brought: "+3 ⚡", the new total, whether it counted, and the emote it opened, if any.
    struct Gain: Equatable { var duel: String; var change: Int; var total: Int; var counted: Bool; var opened: DuelEmote? = nil }

    private(set) var uid: String?
    private(set) var rating: DuelRating?
    private(set) var standing: DuelStanding?
    /// The Éclairs have been read once (before that, no "0 ⚡" shown by mistake).
    private(set) var ready = false
    private(set) var log: [LiveDuel] = []
    private(set) var revenged: Set<String> = []
    private(set) var top: [DuelRating]?
    private(set) var friends: [DuelRating]?
    private(set) var gain: Gain?
    /// The server's time, learnt from the last write it stamped.
    var clock = ServerClock()
    private var readAt: Date?
    private var topReadAt: Date?
    private var friendsReadAt: Date?
    /// One duel taken into the Éclairs at a time: two at once would start from the same total.
    @ObservationIgnored private var counting: Task<Void, Error>?

    var bolts: Int { rating?.bolts ?? 0 }
    private static let freshSeconds: TimeInterval = 3 * 60
    private var serverNowMs: Int { clock.now(localMs: ChallengeClock.nowMs) }
    private static func isFresh(_ date: Date?) -> Bool { date.map { Date().timeIntervalSince($0) < freshSeconds } ?? false }

    private func attach(_ state: AppState) -> String? {
        guard let user = state.uid else { return nil }
        if user != uid {
            uid = user; rating = nil; standing = nil; ready = false; top = nil; friends = nil; gain = nil
            readAt = nil; topReadAt = nil; friendsReadAt = nil
            log = DuelCache.load(uid: user)
            revenged = Set(DuelCache.revenged(uid: user))
        }
        return user
    }

    /// The Duel screen: my new duels, those not counted yet (app closed too early), then my line and place.
    func refresh(state: AppState) async {
        if ScreenshotDemo.isActive { showDemo(state); return }
        guard let user = attach(state), let cloud = state.cloud, !Self.isFresh(readAt) else { return }
        if let fresh = try? await cloud.duelsAfter(uid: user, cursor: DuelLog.cursor(log, uid: user, now: serverNowMs)) { keep(fresh, user: user) }
        for item in DuelLog.toCount(log.filter { !$0.cardIds.isEmpty }, uid: user, now: serverNowMs) {
            do { try await count(item.duel, result: item.result, state: state, user: user) } catch {
                // Refused: this one will never count, the next ones may. Anything else (no network): later.
                if CloudError.code(error) != .permissionDenied { break }
            }
        }
        do {
            let line = try await cloud.duelRating(uid: user)
            guard uid == user else { return }
            rating = line; ready = true; readAt = Date()
        } catch {}
        await readStanding(cloud)
    }
    private func readStanding(_ cloud: FirebaseRepository) async {
        guard let line = rating else { standing = nil; return }
        if let read = try? await cloud.duelStanding(bolts: line.bolts) { standing = read }
    }

    /// My Éclairs just now, as the server knows them: a duel carries them, and the rules compare.
    func freshBolts(state: AppState) async throws -> Int {
        guard let user = attach(state), let cloud = state.cloud else { throw CloudError.offline }
        let line = try await cloud.duelRating(uid: user)
        rating = line; ready = true
        return line?.bolts ?? 0
    }

    private func keep(_ fresh: [LiveDuel], user: String) {
        guard uid == user else { return }
        log = DuelLog.merge(log, with: fresh)
        DuelCache.save(log, uid: user)
    }

    /// A duel just over: into the last duels, then into the Éclairs. False when the server does not see its
    /// end yet (its clock is a moment behind): asked again a little later.
    func settle(_ duel: LiveDuel, result: LiveDuel.Result, state: AppState) async -> Bool {
        guard let user = attach(state), let cloud = state.cloud else { return true }
        keep([duel], user: user)
        if gain?.duel == duel.id { return true }
        do { try await count(duel, result: result, state: state, user: user) } catch { return false }
        await readStanding(cloud)
        return true
    }
    private func count(_ duel: LiveDuel, result: LiveDuel.Result, state: AppState, user: String) async throws {
        let before = counting
        let turn = Task {
            _ = await before?.result
            try await take(duel, result: result, state: state, user: user)
        }
        counting = turn
        try await turn.value
    }
    private func take(_ duel: LiveDuel, result: LiveDuel.Result, state: AppState, user: String) async throws {
        guard let cloud = state.cloud, log.first(where: { $0.id == duel.id })?.mine(user).counted != true else { return }
        let name = state.progress.username
        let before = try await cloud.duelRating(uid: user) ?? DuelRating(uid: user, name: name)
        let day = Date(timeIntervalSince1970: Double(serverNowMs) / 1000).formatted(.iso8601.year().month().day())
        let after = DuelBolts.after(before, duel: duel, result: result, day: day)
        try await cloud.countDuel(duel, uid: user, username: name, rating: after)
        guard uid == user else { return }
        let line = after ?? before
        // The place is no longer the one read before: asked again just after.
        rating = line; standing = nil; ready = true; readAt = nil; topReadAt = nil; friendsReadAt = nil
        gain = Gain(duel: duel.id, change: line.bolts - before.bolts, total: line.bolts, counted: after != nil,
                    opened: DuelEmotes.opened(before: before.best, after: line.best))
        var marked = duel
        if duel.from.uid == user { marked.from.counted = true } else { marked.to.counted = true }
        keep([marked], user: user)
    }

    /// The ranking of everyone, or of my friends (with me): read again after 3 minutes, or after a duel.
    func loadTop(state: AppState, onlyFriends: Bool) async throws {
        if ScreenshotDemo.isActive { showDemo(state); return }
        guard let user = attach(state), let cloud = state.cloud else { throw CloudError.offline }
        if Self.isFresh(onlyFriends ? friendsReadAt : topReadAt) { return }
        let list = try await onlyFriends ? cloud.duelRatings(uids: [user] + cloud.friends(uid: user).map(\.uid)) : cloud.duelTop()
        guard uid == user else { return }
        if onlyFriends { friends = list; friendsReadAt = Date() } else { top = list; topReadAt = Date() }
        if standing == nil { await refresh(state: state) }
    }

    /// "Revanche" from the last duels: a 48-hour challenge to that opponent, once per duel.
    func revenge(_ duel: LiveDuel, state: AppState) async throws -> Challenge {
        guard let user = attach(state) else { throw CloudError.offline }
        do {
            let made = try await state.sendRevenge(duel)
            remember(duel.id, user: user)
            return made
        } catch where CloudError.code(error) == .permissionDenied {
            // Already sent (from another phone): said plainly, and not offered again.
            remember(duel.id, user: user)
            throw CloudError.revengeSent
        }
    }
    private func remember(_ id: String, user: String) {
        let ids = Array((DuelCache.revenged(uid: user) + [id]).suffix(100))
        revenged = Set(ids)
        DuelCache.setRevenged(ids, uid: user)
    }

    /// Pictures only (`--screenshots`): invented duels and ranking; nothing is read or sent.
    private func showDemo(_ state: AppState) {
        guard !ready else { return }
        let user = state.uid ?? ScreenshotDemo.uid, me = state.progress.username, now = ChallengeClock.nowMs
        uid = user; ready = true
        let mine = DuelRating(uid: user, name: me, bolts: 42, best: 45, wins: 8, losses: 5)
        rating = mine
        standing = DuelStanding(rank: 12, players: 58, next: .init(rank: 11, bolts: 47))
        func duel(hoursAgo: Int, _ other: (uid: String, name: String), mode: DuelMode = .words, mine: (done: Int, ms: Int), theirs: (done: Int, ms: Int)) -> LiveDuel {
            let start = now - hoursAgo * 3_600_000
            func side(_ id: String, _ name: String, _ run: (done: Int, ms: Int)) -> LiveDuel.Side {
                .init(uid: id, name: name, done: run.done, finishedMs: start + run.ms, counted: true)
            }
            return LiveDuel(id: "\(start)-demo", cardIds: ["demo"], createdMs: start, startMs: start, from: side(user, me, mine), to: side(other.uid, other.name, theirs), mode: mode)
        }
        log = [
            duel(hoursAgo: 1, ("demo-lea", "Léa"), mine: (5, 20_000), theirs: (5, 35_000)),
            duel(hoursAgo: 3, ("demo-noritchou", "noritchou"), mine: (5, 41_000), theirs: (5, 29_000)),
            duel(hoursAgo: 5, ("demo-geo", "Geo"), mode: .chrono, mine: (9, 60_000), theirs: (7, 60_000)),
        ]
        let names = [("noritchou", 203), ("Kenza", 171), ("adam77", 149), ("Geo", 118), ("motus_max", 104), ("Sarah.b", 97), ("tomtom", 88), ("Inès", 81), ("Léa", 76)]
        let lines = names.enumerated().map { index, item in
            DuelRating(uid: "demo-\(index)", name: item.0, bolts: item.1, best: item.1, wins: 40 - 3 * index, losses: 12 + index, avatar: index % 5)
        }
        top = lines
        friends = [lines[0], lines[8], mine]
    }
}

/// The last duels kept on this iPhone, per player, and those already followed by a 48-hour challenge.
enum DuelCache {
    private static func key(_ uid: String) -> String { "duels.cache." + uid }
    private static func revengedKey(_ uid: String) -> String { "duels.revenged." + uid }
    static func load(uid: String) -> [LiveDuel] {
        UserDefaults.standard.data(forKey: key(uid)).flatMap { try? JSONDecoder().decode([LiveDuel].self, from: $0) } ?? []
    }
    static func save(_ duels: [LiveDuel], uid: String) {
        if let data = try? JSONEncoder().encode(duels) { UserDefaults.standard.set(data, forKey: key(uid)) }
    }
    /// Oldest first.
    static func revenged(uid: String) -> [String] { UserDefaults.standard.stringArray(forKey: revengedKey(uid)) ?? [] }
    static func setRevenged(_ ids: [String], uid: String) { UserDefaults.standard.set(ids, forKey: revengedKey(uid)) }
    static func clear(uid: String) {
        UserDefaults.standard.removeObject(forKey: key(uid))
        UserDefaults.standard.removeObject(forKey: revengedKey(uid))
    }
}
