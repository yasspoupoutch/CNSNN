import Foundation

// The Éclairs ⚡ of the live duels: won and lost duel after duel, they rank the players and, later, bring
// together players of the same level. Same rules as DuelRanking.kt; the server checks every change
// (duelRanking/{uid} in Firebase/firestore.rules).

/// A player's line in the duel ranking.
public struct DuelRating: Codable, Sendable, Equatable, Identifiable {
    public var uid: String
    public var name: String
    public var bolts: Int
    /// The most Éclairs ever held: what an emote needs stays earned after a defeat.
    public var best: Int
    public var wins: Int
    public var losses: Int
    /// The day (UTC) of the last duel counted, and how many counted that day against each opponent.
    public var day: String
    public var today: [String: Int]
    public var avatar: Int?
    public var sign: String?

    public init(uid: String, name: String, bolts: Int = 0, best: Int = 0, wins: Int = 0, losses: Int = 0, day: String = "",
                today: [String: Int] = [:], avatar: Int? = nil, sign: String? = nil) {
        self.uid = uid; self.name = name; self.bolts = bolts; self.best = best; self.wins = wins; self.losses = losses
        self.day = day; self.today = today; self.avatar = avatar; self.sign = sign
    }
    public var id: String { uid }
    /// "8 V · 5 D".
    public var tally: String { "\(wins) V · \(losses) D" }
    public func countedToday(_ opponent: String, day: String) -> Int { day == self.day ? today[opponent] ?? 0 : 0 }
}

public enum DuelBolts {
    public static let win = 3
    public static let loss = 1
    /// One more for beating a player who had more Éclairs.
    public static let upset = 1
    /// Against the same opponent, only the first duels of the day count (no win handed over again and again).
    public static let perOpponent = 3
    public static let top = 50

    /// What a result brings, before the floor at zero.
    public static func change(_ result: LiveDuel.Result, mine: Int?, theirs: Int?) -> Int {
        switch result {
        case .won:
            if let mine, let theirs, theirs > mine { return win + upset }
            return win
        case .lost: return -loss
        case .draw: return 0
        }
    }

    /// The line after a duel; nil when it changes nothing (a draw, or too many duels today against this player).
    public static func after(_ rating: DuelRating, duel: LiveDuel, result: LiveDuel.Result, day: String) -> DuelRating? {
        let opponent = duel.theirs(rating.uid)
        let counted = rating.countedToday(opponent.uid, day: day)
        guard result != .draw, counted < perOpponent else { return nil }
        var next = rating
        next.bolts = max(0, rating.bolts + change(result, mine: duel.mine(rating.uid).bolts, theirs: opponent.bolts))
        next.best = max(rating.best, next.bolts)
        if result == .won { next.wins += 1 } else { next.losses += 1 }
        if day != rating.day { next.today = [:] }
        next.day = day
        next.today[opponent.uid] = counted + 1
        return next
    }
}

/// Where a player stands: their place, how many are ranked, and what the next place asks for.
public struct DuelStanding: Sendable, Equatable {
    public struct Next: Sendable, Equatable {
        public var rank: Int
        public var bolts: Int
        public init(rank: Int, bolts: Int) { self.rank = rank; self.bolts = bolts }
    }
    public var rank: Int
    public var players: Int
    public var next: Next?
    public init(rank: Int, players: Int, next: Next? = nil) { self.rank = rank; self.players = players; self.next = next }
}

/// The random opponent: the closest in Éclairs among those waiting. Taking someone far away beats taking
/// nobody, so while few players are around everyone is taken at once (`levelWaitMs` at 0); once the line
/// is busy, raising it makes the first seconds of a search wait for someone of the same level.
public enum DuelMatch {
    public struct Place: Sendable, Equatable {
        public var uid: String
        public var name: String
        public var bolts: Int?
        public var atMs: Int
        public init(uid: String, name: String, bolts: Int?, atMs: Int) { self.uid = uid; self.name = name; self.bolts = bolts; self.atMs = atMs }
    }

    public static let levelWaitMs = 0
    public static let closeBolts = 20

    /// Who to take, best first. A player on an older version (no Éclairs known) comes after the others.
    public static func order(_ places: [Place], mine: Int, waitedMs: Int, levelWaitMs: Int = levelWaitMs) -> [Place] {
        func gap(_ place: Place) -> Int { place.bolts.map { abs($0 - mine) } ?? .max }
        let allowed = waitedMs < levelWaitMs ? places.filter { gap($0) <= closeBolts } : places
        return allowed.sorted { (gap($0), $0.atMs) < (gap($1), $1.atMs) }
    }
}

/// What players send each other during a duel. The id travels, never the picture: today an emoji, later an
/// animated Yoyo under the same id. `bolts`: the Éclairs that open it (0: everyone has it).
public struct DuelEmote: Sendable, Equatable, Identifiable {
    public let id: String
    public let emoji: String
    public let label: String
    public let bolts: Int
    public init(id: String, emoji: String, label: String, bolts: Int = 0) { self.id = id; self.emoji = emoji; self.label = label; self.bolts = bolts }
}

public enum DuelEmotes {
    public static let all = [
        DuelEmote(id: "langue", emoji: "😜", label: "Tire la langue"),
        DuelEmote(id: "chapeau", emoji: "🎩", label: "Chapeau !"),
        DuelEmote(id: "dur", emoji: "😭", label: "Trop dur"),
        DuelEmote(id: "facile", emoji: "😎", label: "Trop facile"),
    ]
    /// One emote every 5 s; a received one stays 2.5 s next to its player.
    public static let everyMs = 5_000
    public static let shownMs = 2_500

    /// Nil for an emote of a newer version: nothing is shown.
    public static func of(_ id: String?) -> DuelEmote? { all.first { $0.id == id } }
    public static func owned(best: Int, among: [DuelEmote] = all) -> [DuelEmote] { among.filter { best >= $0.bolts } }
    public static func next(best: Int, among: [DuelEmote] = all) -> DuelEmote? { among.filter { best < $0.bolts }.min { $0.bolts < $1.bolts } }
}

/// The last duels of the player, kept on the phone and brought up to date with the new ones only.
public enum DuelLog {
    public static let shown = 5
    private static let kept = 20
    /// A duel older than this has a result for good.
    private static let settledMs = 15 * 60_000
    /// Looked up at most this far back on a new phone.
    private static let windowMs = 7 * 24 * 3_600_000

    private static func settled(_ duel: LiveDuel, uid: String, now: Int) -> Bool {
        now >= duel.createdMs + settledMs && (duel.mine(uid).counted || duel.isOpen || duel.isAsked)
    }

    /// Duels with a greater id are read again: everything after the last one that can no longer change.
    public static func cursor(_ kept: [LiveDuel], uid: String, now: Int) -> String {
        let digits = String(max(0, now - windowMs))
        let floor = String(repeating: "0", count: max(0, 13 - digits.count)) + digits
        let oldest = kept.filter { !settled($0, uid: uid, now: now) && $0.id > floor }.map(\.id).min()
        let known = oldest.map { id in kept.filter { $0.id < id } } ?? kept
        return max(known.map(\.id).max() ?? floor, floor)
    }
    public static func merge(_ old: [LiveDuel], with fresh: [LiveDuel]) -> [LiveDuel] {
        let ids = Set(fresh.map(\.id))
        return Array((old.filter { !ids.contains($0.id) } + fresh).filter { !$0.isOpen }.sorted { $0.id > $1.id }.prefix(kept))
    }
    /// The duels with a result, latest first.
    public static func results(_ kept: [LiveDuel], uid: String, now: Int) -> [(duel: LiveDuel, result: LiveDuel.Result)] {
        kept.compactMap { duel in duel.result(for: uid, now: now).map { (duel, $0) } }
    }
    /// Those whose result is not in the player's Éclairs yet, oldest first.
    public static func toCount(_ kept: [LiveDuel], uid: String, now: Int) -> [(duel: LiveDuel, result: LiveDuel.Result)] {
        results(kept, uid: uid, now: now).filter { !$0.duel.mine(uid).counted }.reversed()
    }
    /// The player met most often in the duels kept (2 at least), the latest on a tie: "Ton rival" in Profil.
    public struct Rival: Equatable, Sendable { public var uid: String; public var name: String; public var wins: Int; public var losses: Int }
    public static func rival(_ kept: [LiveDuel], uid: String, now: Int) -> Rival? {
        var seen: [String: (rival: Rival, played: Int, latest: String)] = [:]
        for (duel, result) in results(kept, uid: uid, now: now) {
            let other = duel.theirs(uid)
            guard !other.uid.isEmpty else { continue }
            var line = seen[other.uid] ?? (Rival(uid: other.uid, name: other.name, wins: 0, losses: 0), 0, duel.id)
            line.played += 1
            if result == .won { line.rival.wins += 1 } else if result == .lost { line.rival.losses += 1 }
            seen[other.uid] = line
        }
        return seen.values.filter { $0.played >= 2 }.max { ($0.played, $0.latest) < ($1.played, $1.latest) }?.rival
    }
    /// Everyone met in the duels kept: the player card's "Défier" works for them as for friends.
    public static func opponents(_ kept: [LiveDuel], uid: String) -> Set<String> {
        Set(kept.map { $0.theirs(uid).uid }.filter { !$0.isEmpty })
    }
    /// "0:20 contre 0:35", or "9 mots contre 7".
    public static func score(_ duel: LiveDuel, uid: String) -> String {
        let me = duel.mine(uid), other = duel.theirs(uid)
        if me.quit || other.quit { return me.quit ? "vous avez quitté" : "a quitté" }
        if duel.mode == .chrono { return "\(me.found) mot\(me.found > 1 ? "s" : "") contre \(other.found)" }
        func time(_ side: LiveDuel.Side) -> String { duel.scoreMs(side).map(ChallengeFormat.time) ?? "—" }
        return "\(time(me)) contre \(time(other))"
    }
}
