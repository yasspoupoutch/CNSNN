import Foundation

// Yoyo, the mascot, plays a duel when nobody else is there (Yasin, 27 Dec 2026). Openly Yoyo, never a fake
// pseudo; played on the phone alone (nothing written on the server, no Éclairs won or lost). Real players
// always come first: he is offered only once the search found nobody. The same rules as YoyoBot.kt.
//
// His level: a time per word, chosen before the start and never changed by the score of the duel. It begins
// a little slower than the player's usual time (their past 5-word duels and challenges); the first 3 duels
// against him take the player's rhythm from their own time, then he goes a little faster when the player won,
// a little slower when the player lost. These steps settle where the player wins about 6 duels out of 10,
// whatever their speed (YoyoBotTests and YoyoBotTest.kt simulate it).

public enum YoyoBot {
    public static let uid = "yoyo"
    public static let name = "Yoyo"
    /// His picture: Yoyo à lunettes.
    public static let sign = "facile"

    /// Without any 5-word result yet: a calm pace, so a new player wins the first duels.
    public static let firstWordMs = 25_000
    public static let minWordMs = 3_000
    public static let maxWordMs = 45_000
    /// He starts this much slower than the player's usual time per word.
    public static let ease = 1.15
    /// After a duel the player won, then lost: about 6 wins out of 10 in the long run (ln 1.08 / (ln 1.08 − ln 0.95)).
    public static let afterWin = 0.95
    public static let afterLoss = 1.08
    /// One word out of 12, he passes it (and takes the 20 s, like everyone).
    public static let skipOneIn = 12
    /// Duels in which he learns the player's rhythm from their time.
    public static let learning = 3

    /// Where Yoyo stands for this player, kept on the phone.
    public struct Level: Codable, Equatable, Sendable {
        public var wordMs: Int
        public var played: Int
        public init(wordMs: Int, played: Int = 0) { self.wordMs = wordMs; self.played = played }
    }

    /// The first level: from the player's 5-word scores (duels and challenges), or a calm pace.
    public static func firstLevel(myScoresMs: [Int]) -> Level {
        let scores = myScoresMs.filter { $0 > 0 }.sorted()
        let usual = scores.isEmpty ? firstWordMs : Int(Double(scores[scores.count / 2] / ChallengeRules.words) * ease)
        return Level(wordMs: clamp(usual))
    }

    /// After a duel against him, with the player's own time when they finished. The first 3 times he takes the
    /// player's rhythm from that time (a little slower); after that, small steps only.
    public static func next(_ level: Level, result: LiveDuel.Result, myScoreMs: Int? = nil) -> Level {
        if level.played < learning, let score = myScoreMs, score > 0 {
            return Level(wordMs: clamp(Int(Double(score / ChallengeRules.words) * ease)), played: level.played + 1)
        }
        let steps = level.played < 2 * learning ? 2 : 1
        let factor: Double = switch result { case .won: afterWin; case .lost: afterLoss; case .draw: 1 }
        var ms = Double(level.wordMs)
        for _ in 0..<steps { ms *= factor }
        return Level(wordMs: clamp(Int(ms)), played: level.played + 1)
    }

    /// The moment (ms after the start) he is done with each word, and which ones he passes: all fixed before the start.
    public struct Plan: Equatable, Sendable {
        public var doneMs: [Int]
        public var skipped: [Bool]
        /// His side of the duel, `elapsedMs` after the start.
        public func side(_ base: LiveDuel.Side, startMs: Int, elapsedMs: Int) -> LiveDuel.Side {
            var side = base
            let done = doneMs.filter { $0 <= elapsedMs }.count
            side.done = done
            side.skips = skipped.prefix(done).filter { $0 }.count
            side.finishedMs = done == doneMs.count ? startMs + (doneMs.last ?? 0) : nil
            return side
        }
        public var scoreMs: Int { (doneMs.last ?? 0) + skipped.filter { $0 }.count * ChallengeRules.skipPenaltyMs }
    }

    /// Slower on hard words, a little luck on each one (the same draws as on Android for the same seed).
    public static func plan(cards: [Card], level: Level, seed: UInt64) -> Plan {
        var random = ModeRandom(seed: seed)
        var at = 0
        var plan = Plan(doneMs: [], skipped: [])
        for card in cards {
            let pass = random.int(skipOneIn) == 0
            let weight: Double = switch card.difficulty { case .easy: 0.8; case .medium: 1.0; case .hard: 1.3 }
            // From 0.6 to 1.4 times his pace, 1 on average.
            let luck = 0.6 + 0.8 * Double(random.int(1001)) / 1000
            at += pass ? Int(Double(level.wordMs) * 0.6) : Int(Double(level.wordMs) * weight * luck)
            plan.doneMs.append(at)
            plan.skipped.append(pass)
        }
        return plan
    }

    private static func clamp(_ ms: Int) -> Int { min(max(ms, minWordMs), maxWordMs) }
}
