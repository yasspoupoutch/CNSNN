import Foundation

/// 1.7.1 progression (notes/modes-a-debloquer, Yasin 12 Dec): a new player starts with the Mot du jour and
/// Classique; Survie, Sprint and Tournoi open with the words found (Duel: open from the start, 1.7.2), and the words found climb
/// milestones (10, 50, 100…) in place of the old Classique levels. Players from before 1.7.1 keep
/// everything open. A friend's duel or challenge link always opens, whatever is locked. Android: Progression.kt.
public enum Unlockable: String, CaseIterable, Sendable, Identifiable {
    case survival, sprint, duo, duel, tournament
    public var id: String { rawValue }
    /// Words found to open it.
    public var words: Int {
        switch self {
        // Yasin 15 Dec (build 60): 30 was too far. Survie 5, Sprint and Double sens 10, Tournoi 15.
        // Yasin 25 Dec (1.7.2): the Duel is open from the install, nothing to find first.
        case .duel: 0
        case .survival: 5
        case .sprint, .duo: 10
        case .tournament: 15
        }
    }
    /// Opens at the same number of words as another one: a single moment for both, the other's.
    public var openedWith: Unlockable? {
        switch self {
        case .duo: .sprint
        default: nil
        }
    }
    public var title: String {
        switch self {
        case .survival: "Survie"
        case .sprint: "Sprint"
        case .duo: "Double sens"
        case .duel: "Duel"
        case .tournament: "Tournoi"
        }
    }
    /// The mode whose own games also open it (a mode already played stays open).
    public var mode: PlayMode? {
        switch self {
        case .survival: .survival
        case .sprint: .sprint
        case .duo: .duo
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
        /// 1.7.1: a badge of the Mots du jour found reached (1 Bronze I … 18 Légende III), full screen.
        case dailyBadge(Int)
    }

    /// What opened or was reached since the last time the phone celebrated. `seen` holds the unlockables
    /// and the milestone already shown on this phone (nil: never set, the first launch of 1.7.1 then records
    /// the present state silently, see `initialSeen`).
    public static func pending(_ progress: Progress, veteranHere: Bool, seenUnlocks: Set<String>, seenMilestone: Int) -> [Moment] {
        var moments: [Moment] = []
        // Open from the install (Duel): nothing to celebrate.
        for item in Unlockable.allCases where item.words > 0 && !seenUnlocks.contains(item.rawValue) && isOpen(item, progress: progress, veteranHere: veteranHere) {
            // Sprint and Double sens too: the Sprint's.
            if let other = item.openedWith, moments.contains(.unlocked(other)) { continue }
            moments.append(.unlocked(item))
        }
        let reached = milestone(words: wordsFound(progress))
        if reached > seenMilestone { moments.append(.milestone(reached)) }
        return moments
    }

    /// What a moment marks as new on the home page: the mode itself and the one opened with it.
    public static func opened(_ item: Unlockable) -> Set<String> {
        Set(([item] + Unlockable.allCases.filter { $0.openedWith == item }).map(\.rawValue))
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

/// 1.7.1 (Yasin 15 Dec, card): under the time, for a player far down the day's ranking (no place shown), the
/// best true progress of his own: his best time on a Mot du jour, faster than yesterday, else his count and the
/// next badge. Always positive, computed on the phone. Android: DailyCheer in core/Progression.kt.
public enum DailyCheer {
    public static func line(_ progress: Progress, today: String) -> String {
        let won = progress.attempts.filter { $0.mode == .daily && $0.correct && $0.catchUp != true && $0.dailyKey != nil }
        let time = { (a: Attempt) in a.scoreMs ?? a.timeMs }
        if let mine = won.first(where: { $0.dailyKey == today }) {
            let before = won.filter { $0.dailyKey! < today }
            if let best = before.map(time).min(), time(mine) < best { return "Votre meilleur temps sur un mot du jour !" }
            if let yesterday = before.first(where: { $0.dailyKey == previous(today) }), time(yesterday) > time(mine) {
                return "\(clock(time(yesterday) - time(mine))) plus vite qu’hier"
            }
        }
        let found = progress.dailyWins
        let count = found == 1 ? "1er mot du jour trouvé" : "\(found)e mot du jour trouvé"
        guard let next = DailyBadge.next(found: found) else { return count }
        return count + ", encore \(next.need - found) pour le badge " + DailyBadge.name(next.level)
    }
    static func previous(_ key: String) -> String {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let parts = key.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3, let day = utc.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])),
              let before = utc.date(byAdding: .day, value: -1, to: day) else { return "" }
        let c = utc.dateComponents([.year, .month, .day], from: before)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
    static func clock(_ ms: Int) -> String { let s = max(1, ms / 1000); return String(format: "%d:%02d", s / 60, s % 60) }
}

/// 1.7.1 (Yasin 13 Dec): a welcome Mot d'or for every player at the 3rd Mot du jour found, whatever the
/// day he started (his own hard word, not the Sunday one), then the Sunday Mot d'or after a full week.
public enum WelcomeGold {
    public static let wordsNeeded = 3
    /// The first days: the end of the Mot du jour shows the way to it, after that the next badge.
    public static func showsWay(found: Int) -> Bool { found <= wordsNeeded }
    /// Open from the 3rd Mot du jour found until it is found, whatever day the player started (a Thursday
    /// starter gets it on Sunday instead of the common Sunday word, which needs a full week anyway).
    /// Never for a player from before 1.7.1 (`veteran`, Progression.isVeteran): it welcomes new players only (Yasin
    /// 14 Dec, build 58: a regular got it on a Monday).
    public static func isOpen(found: Int, done: Bool, veteran: Bool = false) -> Bool { found >= wordsNeeded && !done && !veteran }
    /// The player's own hard word: a built-in "Difficile" single word of 6 to 10 letters, the same for a
    /// given seed (the player's uid, else their pseudo) on every phone. Played on the phone, unranked.
    public static func card(seed: String) -> Card? {
        let pool = (SeedCards.all + ExtraCards.all).filter { card in
            let word = WordEngine.normalize(card.wordFull)
            return card.difficulty == .hard && card.wordFull.allSatisfy { $0.isLetter } && (6...10).contains(word.count)
                && WordEngine.consonants(card.wordFull).count >= 3
        }.sorted { $0.id < $1.id }
        guard !pool.isEmpty else { return nil }
        return pool[Int(fnv1a(seed) % UInt32(pool.count))]
    }
    /// FNV-1a 32 bits over the UTF-8 bytes: the same index on iPhone and Android.
    static func fnv1a(_ text: String) -> UInt32 {
        var hash: UInt32 = 2_166_136_261
        for byte in text.utf8 { hash = (hash ^ UInt32(byte)) &* 16_777_619 }
        return hash
    }
}

/// 1.7.1 (Yasin 13 Dec): Classique's long-term goal, the collection of its categories. Three stars per
/// category: a quarter, half, then all of its words found. Never a number on screen (Yasin: a total makes the
/// game look small), only stars and a gauge. Android: CategoryCollection in core/Progression.kt.
public enum CategoryCollection {
    /// Built-in Classique cards by category (Sports holds Football), for the picker's 11 categories.
    public static let totals: [Category: Int] = {
        var counts: [Category: Int] = [:]
        for card in SeedCards.all + ExtraCards.all {
            for choice in Category.choices where choice.includes(card.category) { counts[choice, default: 0] += 1 }
        }
        return counts
    }()
    private static let categoryOf: [String: Category] = {
        var map: [String: Category] = [:]
        for card in SeedCards.all + ExtraCards.all { map[card.id] = card.category }
        return map
    }()
    /// Distinct built-in cards found in Classique, by picker category.
    public static func found(_ progress: Progress) -> [Category: Int] {
        var ids: Set<String> = []
        for attempt in progress.attempts where attempt.mode == .classic && attempt.correct { ids.insert(attempt.cardID) }
        var counts: [Category: Int] = [:]
        for id in ids {
            guard let category = categoryOf[id] else { continue }
            for choice in Category.choices where choice.includes(category) { counts[choice, default: 0] += 1 }
        }
        return counts
    }
    /// 0 to 3 stars.
    public static func stars(found: Int, total: Int) -> Int {
        guard total > 0 else { return 0 }
        if found >= total { return 3 }
        if found * 2 >= total { return 2 }
        return found * 4 >= total ? 1 : 0
    }
    /// The share found (0…1), for the gauge.
    public static func share(found: Int, total: Int) -> Double { total > 0 ? min(1, Double(found) / Double(total)) : 0 }
    /// The category and its new star count when the word just found earned a star (nil otherwise).
    public static func starJustEarned(_ progress: Progress, cardID: String) -> (category: Category, stars: Int)? {
        guard let category = categoryOf[cardID],
              progress.attempts.filter({ $0.mode == .classic && $0.correct && $0.cardID == cardID }).count == 1 else { return nil }
        let found = found(progress)
        guard let choice = Category.choices.first(where: { $0.includes(category) }), let total = totals[choice] else { return nil }
        let now = stars(found: found[choice] ?? 0, total: total)
        return now > stars(found: (found[choice] ?? 0) - 1, total: total) ? (choice, now) : nil
    }
}
