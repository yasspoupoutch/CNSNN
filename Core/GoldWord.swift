import Foundation

/// Le Mot d'or: a player who plays the Mot du jour on each of the 7 days of a week (Monday to Sunday,
/// each on its own day: catch-ups do not count, found or not) may guess a very hard word on Sunday.
/// Badges come from the complete weeks (Firebase/tools/champions.mjs, meta/champions.badges), same
/// rule and thresholds as there: 7 days = +1 week, 4 to 6 = unchanged, 0 to 3 = down one badge.
public enum GoldWord {
    public static let badgeNames = ["Bronze", "Argent", "Or", "Platine", "Diamant", "Légende"]
    /// Complete weeks needed for each badge.
    public static let badgeWeeks = [1, 3, 5, 10, 20, 40]
    /// 0 (no badge) to 6 (Légende).
    public static func badge(weeks: Int) -> Int { badgeWeeks.filter { weeks >= $0 }.count }
    /// A code of meta/champions.badges: complete weeks * 2, + 1 if that player found last week's Mot d'or.
    public static func decode(_ code: Int) -> (badge: Int, sparkle: Bool) { (badge(weeks: code / 2), code % 2 == 1) }

    /// The 7 day keys (Monday first) of the week of `day`.
    public static func week(of day: String) -> [String] {
        guard let number = DailySchedule.dayNumber(forKey: day) else { return [] }
        let monday = number - (((number % 7) + 7) % 7)   // 2024-01-01 was a Monday.
        return (0..<7).map { key(dayNumber: monday + $0) }
    }
    static func key(dayNumber: Int) -> String {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let reference = utc.date(from: DateComponents(year: 2024, month: 1, day: 1, hour: 12))!
        return DailySchedule.key(utc.date(byAdding: .day, value: dayNumber, to: reference)!, in: TimeZone(identifier: "UTC")!)
    }

    public struct Status: Equatable, Sendable {
        /// Days of this week played on their own day, today included.
        public var played: Int
        /// A day before today was not played: no Mot d'or this week.
        public var missed: Bool
        /// 1 (Monday) to 7 (Sunday).
        public var weekday: Int
        public var week: [String]
        /// Days of this week saved by a freeze (shown with a snowflake).
        public var frozen: Set<String> = []
        public var sunday: String { week.last ?? "" }
        /// Sunday, all 7 played: the word is open.
        public var unlocked: Bool { played == 7 }
        /// Days left to play, today included, to open the word.
        public var left: Int { 7 - played }
    }
    public static func status(_ progress: Progress, today: String, frozen: Set<String> = []) -> Status {
        status(played: Set(progress.attempts.filter { $0.mode == .daily && $0.onTime }.compactMap(\.dailyKey)), today: today, frozen: frozen)
    }
    /// From the days whose Mot du jour was played on its own day.
    /// `frozen`: days covered by a freeze, spent or still coverable by a win today (count as played).
    public static func status(played: Set<String>, today: String, frozen: Set<String> = []) -> Status {
        let played = played.union(frozen)
        let week = week(of: today)
        let weekday = (week.firstIndex(of: today) ?? 0) + 1
        let missed = week.prefix(weekday - 1).contains { !played.contains($0) }
        return Status(played: week.filter(played.contains).count, missed: missed, weekday: weekday, week: week, frozen: frozen.intersection(week))
    }

    /// 1.7.1: the player's first Mot du jour was this week, after its Monday: the days before were never theirs
    /// to play, so the panel says when their first full week starts instead of "un jour manqué".
    public static func joinedThisWeek(_ progress: Progress, today: String) -> Bool {
        let days = progress.attempts.filter { $0.mode == .daily }.compactMap(\.dailyKey)
        guard let first = days.min(), let monday = week(of: today).first else { return false }
        return first > monday
    }

    /// The reminders' words (no word, no letter, no hint: only the week).
    /// Noon: nil keeps the usual text. Evening (20h): nil means no evening reminder.
    public static func noonText(_ s: Status) -> String? {
        guard !s.missed, s.weekday >= 2 else { return nil }
        return s.weekday == 7 ? "Dernier jour : jouez le mot du jour pour débloquer le Mot d’or."
            : "Jour \(s.weekday)/7 vers le Mot d’or : ne cassez pas votre semaine."
    }
    public static func eveningText(_ s: Status) -> (title: String, body: String)? {
        guard !s.missed, s.weekday >= 2 else { return nil }
        return ("Votre Mot d’or est en jeu", s.weekday == 7 ? "Jouez le mot du jour avant minuit pour débloquer le Mot d’or."
            : "Jour \(s.weekday)/7 : le mot du jour s’arrête à minuit.")
    }
}

/// Gels de série (1.6): one more each 7th day of a streak, 2 at most. A win after one or two missed days
/// spends one per missed day: the streak goes on and those days count as played for the Mot d'or.
/// Same arithmetic as firestore.rules `freezeUse` / `frozenOk` / `tallies`.
public enum Freeze {
    public static let max = 2
    /// Missed days a win on `day` would cover: 0, 1 or 2.
    public static func use(have: Int, lastWin: String, day: String) -> Int {
        guard let d = DailySchedule.dayNumber(forKey: day), let last = DailySchedule.dayNumber(forKey: lastWin) else { return 0 }
        let gap = d - last - 1
        return gap >= 1 && gap <= min(have, max) ? gap : 0
    }
    /// The days `use` freezes cover before `day`, oldest first.
    public static func days(_ use: Int, before day: String) -> [String] {
        guard use > 0, let d = DailySchedule.dayNumber(forKey: day) else { return [] }
        return (1...use).reversed().map { GoldWord.key(dayNumber: d - $0) }
    }
    /// Freezes after a result: earned on each 7th day of the streak, spent on the covered days.
    public static func after(have: Int, use: Int, laterWin: Bool, streak: Int) -> Int {
        min(max, have - use + (laterWin && streak % 7 == 0 ? 1 : 0))
    }
}
