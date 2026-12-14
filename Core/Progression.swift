import Foundation

/// 1.7.1 progression (notes/modes-a-debloquer, Yasin 12 Dec): a new player starts with the Mot du jour and
/// Classique; Survie, Sprint, Duel and Tournoi open with the words found, and the words found climb
/// milestones (10, 50, 100…) in place of the old Classique levels. Players from before 1.7.1 keep
/// everything open. A friend's duel or challenge link always opens, whatever is locked. Android: Progression.kt.
public enum Unlockable: String, CaseIterable, Sendable, Identifiable {
    case survival, sprint, duel, tournament
    public var id: String { rawValue }
    /// Words found to open it.
    public var words: Int {
        switch self {
        case .survival: 5
        case .sprint: 15
        case .duel, .tournament: 30
        }
    }
    public var title: String {
        switch self {
        case .survival: "Survie"
        case .sprint: "Sprint"
        case .duel: "Duel"
        case .tournament: "Tournoi"
        }
    }
    /// The mode whose own games also open it (a mode already played stays open).
    public var mode: PlayMode? {
        switch self {
        case .survival: .survival
        case .sprint: .sprint
        default: nil
        }
    }
}

public enum Progression {
    /// Word milestones, celebrated once each.
    public static let milestones = [10, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000]
    /// Accounts that played before this day keep every mode open, on any phone (1.7.1 is not out before it).
    public static let veteranBefore: Date = {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        return utc.date(from: DateComponents(year: 2026, month: 12, day: 15))!
    }()

    /// Words found in every mode: Mot du jour and Classique (attempts), Sprint and Survie (their counter, 1.7.1 on).
    public static func wordsFound(_ progress: Progress) -> Int {
        progress.correctAnswers + PlayMode.allCases.reduce(0) { $0 + progress.records($1).total(ModeStat.found) }
    }

    /// A player from before 1.7.1: `veteranHere` is the phone's own note, taken at the first launch of 1.7.1
    /// (it had already played), the date covers the same account on a new phone.
    public static func isVeteran(_ progress: Progress, veteranHere: Bool) -> Bool {
        veteranHere || progress.attempts.contains { $0.date < veteranBefore }
    }

    public static func isOpen(_ item: Unlockable, progress: Progress, veteranHere: Bool) -> Bool {
        if isVeteran(progress, veteranHere: veteranHere) { return true }
        if let mode = item.mode, progress.records(mode).total(ModeStat.games) > 0 { return true }
        return wordsFound(progress) >= item.words
    }

    /// Words still to find (0 when open).
    public static func wordsLeft(_ item: Unlockable, progress: Progress, veteranHere: Bool) -> Int {
        isOpen(item, progress: progress, veteranHere: veteranHere) ? 0 : max(0, item.words - wordsFound(progress))
    }

    /// The highest milestone reached (0 before 10 words).
    public static func milestone(words: Int) -> Int { milestones.last { words >= $0 } ?? 0 }
    /// The next milestone, nil past the last one.
    public static func nextMilestone(words: Int) -> Int? { milestones.first { $0 > words } }

    /// One moment to celebrate on the way back home, in order: modes first, then the milestone.
    public enum Moment: Equatable, Sendable {
        case unlocked(Unlockable)
        case milestone(Int)
        /// A Mot d'or badge reached (1 Bronze … 6 Légende), seen on the home page after Monday's update.
        case badge(Int)
    }

    /// What opened or was reached since the last time the phone celebrated. `seen` holds the unlockables
    /// and the milestone already shown on this phone (nil: never set, the first launch of 1.7.1 then records
    /// the present state silently, see `initialSeen`).
    public static func pending(_ progress: Progress, veteranHere: Bool, seenUnlocks: Set<String>, seenMilestone: Int) -> [Moment] {
        var moments: [Moment] = []
        for item in Unlockable.allCases where !seenUnlocks.contains(item.rawValue) && isOpen(item, progress: progress, veteranHere: veteranHere) {
            // Duel and Tournoi open together: one moment, the duel's.
            if item == .tournament && moments.contains(.unlocked(.duel)) { continue }
            moments.append(.unlocked(item))
        }
        let reached = milestone(words: wordsFound(progress))
        if reached > seenMilestone { moments.append(.milestone(reached)) }
        return moments
    }

    /// The state to record without any celebration (first launch of 1.7.1, veterans, or sign-in to an account).
    public static func initialSeen(_ progress: Progress, veteranHere: Bool) -> (unlocks: Set<String>, milestone: Int) {
        let open = Unlockable.allCases.filter { isOpen($0, progress: progress, veteranHere: veteranHere) }.map(\.rawValue)
        return (Set(open), milestone(words: wordsFound(progress)))
    }
}

/// 1.7.1: the daily reminder is set to the hour the player just played (rounded down to the quarter
/// hour), kept between 8:00 and 19:45 so it never rings at night nor after the 20:00 streak alert.
public enum ReminderTime {
    public static func minutes(playedAt date: Date, calendar: Calendar = .current) -> Int {
        let parts = calendar.dateComponents([.hour, .minute], from: date)
        let raw = (parts.hour ?? 12) * 60 + (parts.minute ?? 0)
        return min(max(raw / 15 * 15, 8 * 60), 19 * 60 + 45)
    }
    /// "12 h", "18 h 30".
    public static func label(_ minutes: Int) -> String {
        let m = minutes % 60
        return m == 0 ? "\(minutes / 60) h" : "\(minutes / 60) h \(String(format: "%02d", m))"
    }
}

/// 1.7.1 badges (Yasin 13 Dec): they count the Mots du jour found in total (no streak needed; Grille and
/// Phrase do not count), easy first, then harder. 18 steps: Bronze I…III to Légende I…III.
/// Android: DailyBadge in core/Progression.kt.
public enum DailyBadge {
    public static let tiers = [1, 3, 7, 15, 30, 50, 75, 100, 150, 200, 250, 300, 365, 450, 550, 700, 850, 1000]
    public static let metals = ["Bronze", "Argent", "Or", "Platine", "Diamant", "Légende"]
    /// Steps reached with `found` daily words (0 before the first).
    public static func level(found: Int) -> Int { tiers.filter { found >= $0 }.count }
    /// The metal (1 Bronze … 6 Légende) of a step (1…18).
    public static func metal(_ level: Int) -> Int { (max(1, min(level, tiers.count)) - 1) / 3 + 1 }
    /// "Bronze II".
    public static func name(_ level: Int) -> String {
        let l = max(1, min(level, tiers.count))
        return metals[(l - 1) / 3] + " " + ["I", "II", "III"][(l - 1) % 3]
    }
    /// The next step to reach: its level, the daily words it needs and those of the step before (nil at the top).
    public static func next(found: Int) -> (level: Int, need: Int, from: Int)? {
        let l = level(found: found)
        guard l < tiers.count else { return nil }
        return (l + 1, tiers[l], l == 0 ? 0 : tiers[l - 1])
    }
}

/// 1.7.1 (Yasin 13 Dec): a welcome Mot d'or for every player at the 3rd Mot du jour found, whatever the
/// day he started (his own hard word, not the Sunday one), then the Sunday Mot d'or after a full week.
public enum WelcomeGold {
    public static let wordsNeeded = 3
    /// The first days: the end of the Mot du jour shows the way to it, after that the next badge.
    public static func showsWay(found: Int) -> Bool { found <= wordsNeeded }
}
