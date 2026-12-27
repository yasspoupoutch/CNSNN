import Foundation

/// The Mot du jour is scored on time only, the lower the better. Hints, one after the other: the
/// word's vowels light up on the keyboard (30 s), then the sentence (30 s more, one minute in all, as the
/// single hint of older versions), then the vowels placed in the word one by one (30 s each), the last
/// one revealing the word: a revealed word ranks after every found one. A lost day counts ten minutes, the most a day can cost. The week's ranking counts the words found first,
/// then their time. Same arithmetic as firestore.rules.
public enum DailyScore {
    /// Both hints together, or the sentence alone (older versions offer only that one).
    public static let hintPenaltyMs = 60_000
    /// The vowels alone.
    public static let vowelsPenaltyMs = 30_000
    /// Each vowel placed in the word.
    public static let letterPenaltyMs = 30_000
    public static let missedMs = 600_000
    /// Days from 1970-01-01 to 2024-01-01, where DailySchedule.dayNumber starts.
    static let epochOffset = 19_723

    public static func penaltyMs(usedHint: Bool, usedVowels: Bool, letters: Int = 0) -> Int {
        (usedHint ? hintPenaltyMs : usedVowels ? vowelsPenaltyMs : 0) + letters * letterPenaltyMs
    }
    public static func scoreMs(timeMs: Int, usedHint: Bool, usedVowels: Bool = false, letters: Int = 0, correct: Bool) -> Int {
        correct ? min(timeMs + penaltyMs(usedHint: usedHint, usedVowels: usedVowels, letters: letters), missedMs) : missedMs
    }
    /// Rattrapage: a missed day played later counts in the week with 5 minutes more (same as firestore.rules `catchUpScore`).
    public static let catchUpPenaltyMs = 300_000
    public static func catchUpScoreMs(timeMs: Int, usedHint: Bool, usedVowels: Bool = false, letters: Int = 0, correct: Bool) -> Int {
        correct ? min(scoreMs(timeMs: timeMs, usedHint: usedHint, usedVowels: usedVowels, letters: letters, correct: true) + catchUpPenaltyMs, missedMs) : missedMs
    }
    /// Days since 1970 for a yyyy-MM-dd key, as the rules' `dayIndex`.
    public static func dayIndex(_ day: String) -> Int? { DailySchedule.dayNumber(forKey: day).map { $0 + epochOffset } }
    /// One number per result that sorts the day's results: the day first, then the score (lost last).
    public static func rank(day: String, scoreMs: Int, correct: Bool) -> Int? {
        dayIndex(day).map { $0 * 1_000_000 + (correct ? scoreMs : 999_999) }
    }
    /// A word revealed by the last hint: after every found word, before the lost ones, the fastest first
    /// (the rules' `revealedRank`).
    public static let revealedFrom = 600_001
    public static let revealedTo = 999_998
    public static func revealedRank(day: String, timeMs: Int) -> Int? {
        dayIndex(day).map { $0 * 1_000_000 + revealedFrom + min(timeMs, revealedTo - revealedFrom) }
    }
    public static func dayBase(_ day: String) -> Int? { dayIndex(day).map { $0 * 1_000_000 } }
    public static func monthIndex(_ day: String) -> Int? {
        let parts = day.split(separator: "-").compactMap { Int($0) }
        return parts.count == 3 ? parts[0] * 12 + parts[1] - 1 : nil
    }
    public static func monthRank(month: Int, saved: Int) -> Int { month * 100_000_000 + saved }
    /// The month's total time after `days` days: every day costs ten minutes minus what was saved.
    public static func monthTotal(saved: Int, days: Int) -> Int { max(0, missedMs * days - saved) }
    public static func dayOfMonth(_ day: String) -> Int { day.split(separator: "-").compactMap { Int($0) }.last ?? 1 }

    public struct Month: Equatable, Sendable {
        public var month: Int, saved: Int, played: Int
        public init(month: Int, saved: Int, played: Int) { self.month = month; self.saved = saved; self.played = played }
        public var rank: Int { DailyScore.monthRank(month: month, saved: saved) }
    }
    /// The month tally after one more result: a new month starts from zero, and a late result from an
    /// older month leaves the current one alone (same as the rules' `tallyMonth`).
    public static func tally(old: Month, day: String, scoreMs: Int) -> Month {
        guard let month = monthIndex(day), month >= old.month else { return old }
        let same = month == old.month
        return Month(month: month, saved: (same ? old.saved : 0) + missedMs - scoreMs, played: (same ? old.played : 0) + 1)
    }

    // The week's ranking (Monday to Sunday): the most words found first, then the lowest total time of
    // the found days, hint minutes included. A lost or unplayed day adds nothing: no invented time.
    /// Weeks since Monday 1969-12-29 (1970-01-01, day 0, was a Thursday), as the rules' `weekIndex`.
    public static func weekIndex(_ day: String) -> Int? { dayIndex(day).map { ($0 + 3) / 7 } }
    /// 1 on Monday to 7 on Sunday.
    public static func dayOfWeek(_ day: String) -> Int { dayIndex(day).map { ($0 + 3) % 7 + 1 } ?? 1 }
    /// Above the most a week can add up to (7 days of 10 minutes), so the time fits in the rank's last digits.
    public static let weekTimeCap = 9_999_999
    /// One number sorts the week, best first when descending: the week, the words found, then the time.
    public static func weekRank(week: Int, found: Int, timeMs: Int) -> Int {
        week * 100_000_000 + found * 10_000_000 + (weekTimeCap - timeMs)
    }

    public struct Week: Equatable, Sendable {
        public var week: Int, found: Int, timeMs: Int, played: Int
        public init(week: Int, found: Int, timeMs: Int, played: Int) { self.week = week; self.found = found; self.timeMs = timeMs; self.played = played }
        public static let none = Week(week: 0, found: 0, timeMs: 0, played: 0)
        public var rank: Int { DailyScore.weekRank(week: week, found: found, timeMs: timeMs) }
    }
    /// The week tally after one more result: a new week starts from zero, and a late result from an
    /// older week leaves the current one alone (same as the rules' `tallyWeek`).
    public static func tally(old: Week, day: String, correct: Bool, scoreMs: Int) -> Week {
        guard let week = weekIndex(day), week >= old.week else { return old }
        let same = week == old.week
        return Week(week: week, found: (same ? old.found : 0) + (correct ? 1 : 0),
                    timeMs: (same ? old.timeMs : 0) + (correct ? scoreMs : 0), played: (same ? old.played : 0) + 1)
    }
}

/// Classique has no points: the level grows with the words found.
public enum ClassicLevel {
    public static let wordsPerLevel = 20
    public static func level(words: Int) -> Int { words / wordsPerLevel + 1 }
    public static func into(words: Int) -> Int { words % wordsPerLevel }
}
/// The Mot du jour calendar, keyed yyyy-MM-dd on the phone's own time zone: the word changes at the
/// player's local midnight (firestore.rules accepts a day while it is that day somewhere on Earth).
public enum DailySchedule {
    public static var calendar: Calendar {
        var value = Calendar(identifier: .gregorian)
        value.timeZone = .current
        return value
    }
    public static func key(_ date: Date = Date(), in timeZone: TimeZone = .current) -> String {
        var calendar = calendar
        calendar.timeZone = timeZone
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
    public static func previousDay(_ date: Date, in timeZone: TimeZone = .current) -> Date {
        var calendar = calendar
        calendar.timeZone = timeZone
        return calendar.date(byAdding: .day, value: -1, to: date)!
    }
    /// Monday-Tuesday easy, Wednesday-Friday medium, weekend hard (same table as firestore.rules).
    public static func difficulty(forKey key: String) -> Difficulty? {
        guard let day = dayNumber(forKey: key) else { return nil }
        switch ((day % 7) + 7) % 7 { case 0, 1: return .easy; case 2, 3, 4: return .medium; default: return .hard }
    }
    /// The shared Mot du jour: each difficulty walks its frozen pool in order, one word per matching day.
    public static func dailyCard(forKey key: String) -> Card? {
        guard let day = dayNumber(forKey: key), let difficulty = difficulty(forKey: key) else { return nil }
        let week = day >= 0 ? day / 7 : (day - 6) / 7
        let weekday = day - week * 7
        let occurrence: Int
        switch difficulty {
        case .easy: occurrence = week * 2 + weekday
        case .medium: occurrence = week * 3 + weekday - 2
        case .hard: occurrence = week * 2 + weekday - 5
        }
        let pool = DailyPool.pool(difficulty)
        guard !pool.isEmpty else { return nil }
        return pool[((occurrence % pool.count) + pool.count) % pool.count]
    }
    public static func dailyCard(for date: Date = Date()) -> Card? { dailyCard(forKey: key(date)) }
    /// Days since Monday 2024-01-01.
    public static func dayNumber(forKey key: String) -> Int? {
        let parts = key.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        guard let date = utc.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: 12)),
              let reference = utc.date(from: DateComponents(year: 2024, month: 1, day: 1, hour: 12)) else { return nil }
        return utc.dateComponents([.day], from: reference, to: date).day
    }
    /// The Mot du jour's number in shares, like Wordle's: #1 on the first one (14 Oct 2026, Firebase/tools/daily.mjs).
    public static func shareNumber(forKey key: String) -> Int? {
        guard let day = dayNumber(forKey: key), let first = dayNumber(forKey: "2026-10-14") else { return nil }
        return day - first + 1
    }
    /// Hints taken in a Mot du jour, read back from its ranked time (each one costs 30 s; a catch-up's 5 min left out).
    public static func hintsTaken(_ attempt: Attempt) -> Int {
        let extra = (attempt.scoreMs ?? attempt.timeMs) - attempt.timeMs - (attempt.catchUp == true ? DailyScore.catchUpPenaltyMs : 0)
        return max(0, extra / DailyScore.letterPenaltyMs)
    }
    /// Legacy local schedule over an arbitrary catalogue, kept for older saves.
    public static func card(for date: Date, cards: [Card]) -> Card? {
        let sorted = cards.filter { $0.status == .approved }.sorted { $0.id < $1.id }
        guard !sorted.isEmpty else { return nil }
        let seed = key(date).utf8.reduce(UInt64(5381)) { ($0 &* 33) &+ UInt64($1) }
        return sorted[Int(seed % UInt64(sorted.count))]
    }
}
public enum CardPicker {
    /// Classique cards remembered per player, so the same card does not come back for a long while.
    public static let memory = 1000

    public static func candidates(cards: [Card], category: Category?, difficulty: Difficulty?, recent: [String]) -> [Card] {
        let eligible = cards.filter { $0.status == .approved && (category?.includes($0.category) ?? true) && (difficulty == nil || $0.difficulty == difficulty) }
        let seen = Set(recent)
        let fresh = eligible.filter { !seen.contains($0.id) }
        if !fresh.isEmpty { return fresh }
        guard let oldest = eligible.min(by: { (recent.firstIndex(of: $0.id) ?? -1) < (recent.firstIndex(of: $1.id) ?? -1) }) else { return [] }
        return [oldest]
    }

    /// 1.7.2 (Yasin 22 Dec): a new player's first Classique words are easy ones, unless a level was chosen,
    /// because the new players who miss their first words almost never come back (21 % against 42 %).
    public static let beginnerWords = 5
    public static func classicWordsFound(_ progress: Progress) -> Int {
        progress.attempts.filter { $0.correct && $0.mode == .classic }.count
    }
    /// Yasin 24 Dec (thread "Améliorer le premier jour des nouveaux"): the first words stay a real challenge,
    /// but never an expression, a place, a film or a footballer (DR BNJR, Saint-Christophe-et-Niévès…):
    /// one everyday word. A category chosen on purpose keeps its own cards.
    public static let beginnerLeftOut: Set<Category> = [.geography, .cinema, .football]
    public static func isBeginnerWord(_ card: Card, category: Category?) -> Bool {
        guard !card.wordFull.contains(where: { $0 == " " || $0 == "-" || $0 == "'" || $0 == "’" }) else { return false }
        return category != nil || !beginnerLeftOut.contains(card.category)
    }
    public static func deal(cards: [Card], category: Category?, difficulty: Difficulty?, progress: Progress) -> [Card] {
        if difficulty == nil, classicWordsFound(progress) < beginnerWords {
            let first = candidates(cards: cards.filter { isBeginnerWord($0, category: category) }, category: category, difficulty: .easy, recent: progress.recentCards)
            if !first.isEmpty { return first }
            let easy = candidates(cards: cards, category: category, difficulty: .easy, recent: progress.recentCards)
            if !easy.isEmpty { return easy }
        }
        return candidates(cards: cards, category: category, difficulty: difficulty, recent: progress.recentCards)
    }
}

/// Rattrapage: the daily words of the week (Monday to yesterday) a player missed can be played later.
/// They count in the week's ranking with 5 minutes more, and stay out of the day's ranking. A day opens
/// at the player's own midnight (firestore.rules `catchUpOpen` accepts it once the day is over somewhere).
public enum CatchUp {
    public enum Status: Equatable, Sendable {
        /// Played, on the day or caught up: found or not.
        case played(found: Bool)
        /// Missed, can be caught up now.
        case open
        /// Missed, not over on this phone yet: opens at that time.
        case later(Date)
        /// Today, not played yet.
        case today
        /// Later this week.
        case coming
    }
    public struct Day: Equatable, Sendable, Identifiable {
        public let key: String
        public let status: Status
        public var id: String { key }
        public init(key: String, status: Status) { self.key = key; self.status = status }
    }

    /// The midnight that ends the day in `timeZone`.
    public static func opensAt(_ day: String, in timeZone: TimeZone = .current) -> Date? {
        let parts = day.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2]))
            .flatMap { calendar.date(byAdding: .day, value: 1, to: $0) }
    }
    /// Monday to Sunday of today's week. `results`: day to found.
    public static func week(today: String, results: [String: Bool], now: Date = Date(), in timeZone: TimeZone = .current) -> [Day] {
        guard let index = DailyScore.dayIndex(today) else { return [] }
        let utc = TimeZone(identifier: "UTC")!
        let position = DailyScore.dayOfWeek(today)
        return (1...7).map { weekday in
            let key = DailySchedule.key(Date(timeIntervalSince1970: TimeInterval((index + weekday - position) * 86_400)), in: utc)
            if let found = results[key] { return Day(key: key, status: .played(found: found)) }
            if weekday > position { return Day(key: key, status: .coming) }
            if weekday == position { return Day(key: key, status: .today) }
            if let opens = opensAt(key, in: timeZone), opens > now { return Day(key: key, status: .later(opens)) }
            return Day(key: key, status: .open)
        }
    }
    /// The days of today's week before today, Monday first (none on Monday).
    public static func days(today: String, results: [String: Bool], now: Date = Date(), in timeZone: TimeZone = .current) -> [Day] {
        Array(week(today: today, results: results, now: now, in: timeZone).prefix(DailyScore.dayOfWeek(today) - 1))
    }
    /// Missed days still to play, open now or later today.
    public static func toPlay(_ days: [Day]) -> Int {
        days.filter { switch $0.status { case .open, .later: true; default: false } }.count
    }
}

/// Trap day of the Mot du jour (1.7.1, Yasin 11 Dec): everyone sees the same consonants, but each account
/// has its own word, so a word whispered by someone else is refused. Variant 0 is the usual word (older apps
/// all play it); the others are read at their index in the day's lists. Same as firestore.rules uidBucket /
/// variantOf, Firebase/tools/daily.mjs and Android DailyVariant.kt.
public enum DailyVariant {
    /// The account's variant: named by hand in `assign`, else from the uid's last character.
    public static func of(uid: String, variants: Int, assign: [String: Int] = [:]) -> Int {
        guard variants > 1 else { return 0 }
        if let k = assign[uid], k >= 0, k < variants { return k }
        return bucket(uid) % variants
    }
    /// 0 for 0-9 A-K, 1 for L-Z a-f, 2 for g-z (the uid's last character).
    public static func bucket(_ uid: String) -> Int {
        guard let c = uid.unicodeScalars.last else { return 0 }
        switch c {
        case "0"..."9", "A"..."K": return 0
        case "L"..."Z", "a"..."f": return 1
        default: return 2
        }
    }
    /// Element `variant` of a list read from Firestore, else the usual value.
    public static func pick<T>(_ list: [T]?, _ variant: Int, else usual: T?) -> T? {
        guard variant > 0, let list, variant < list.count else { return usual }
        return list[variant]
    }
}
