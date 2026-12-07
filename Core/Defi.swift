import Foundation

/// A hidden word of the Grille du jour: its full spelling, its clue, and its cells (row * 6 + column, in the
/// word's reading order).
public struct DefiWord: Hashable, Sendable {
    public let word: String
    public let clue: String
    public let cells: [Int]
    public init(word: String, clue: String, cells: [Int]) { self.word = word; self.clue = clue; self.cells = cells }
    public var consonants: String { WordEngine.consonants(word) }
}

/// The Grille du jour (1.7): 6 × 6 consonants. Each word sits on a straight line (8 directions); once they are all
/// found, the cells left over hold the consonants of the mystery word, shuffled, and the player types the word.
/// Same rules as Defi.kt (Scripts/generate_defi.py builds the grids).
public struct DefiGrid: Hashable, Sendable {
    public static let size = 6
    public let theme: String
    public let mystery: String
    public let clue: String
    public let letters: String
    public let words: [DefiWord]
    public init(theme: String, mystery: String, clue: String, letters: String, words: [DefiWord]) {
        self.theme = theme; self.mystery = mystery; self.clue = clue; self.letters = letters; self.words = words
    }
    /// The cells of no word: the mystery word's consonants.
    public var freeCells: [Int] {
        let used = Set(words.flatMap(\.cells))
        return (0..<Self.size * Self.size).filter { !used.contains($0) }
    }
    public func letter(_ cell: Int) -> Character { Array(letters)[cell] }
    /// The word under a straight selection (either way), among the words not found yet; nil when none.
    public func match(_ selection: [Int], found: Set<Int>) -> Int? {
        guard selection.count >= 2 else { return nil }
        let chars = Array(letters)
        let read = String(selection.map { chars[$0] })
        let back = String(read.reversed())
        return words.indices.first { !found.contains($0) && (words[$0].consonants == read || words[$0].consonants == back) }
    }
    public func mysteryMatches(_ answer: String) -> Bool { WordEngine.matches(answer, word: mystery) }
    /// The cells from `a` to `b` when they are on one line (row, column or diagonal), else nil.
    public static func line(_ a: Int, _ b: Int) -> [Int]? {
        let ar = a / size, ac = a % size, br = b / size, bc = b % size
        let dr = br - ar, dc = bc - ac
        guard dr == 0 || dc == 0 || abs(dr) == abs(dc) else { return nil }
        let length = max(abs(dr), abs(dc))
        let sr = dr.signum(), sc = dc.signum()
        return (0...length).map { (ar + sr * $0) * size + ac + sc * $0 }
    }
}

/// The Phrase du jour: a well-known proverb, its moral as the clue.
public struct DefiPhrase: Hashable, Sendable {
    public let text: String
    public let moral: String
    public init(text: String, moral: String) { self.text = text; self.moral = moral }
    /// The board: each word's consonants, "–" for a word without any.
    public var shown: String { WordEngine.shownConsonants(text) }
    public var wordCount: Int { shown.split(separator: " ").count }
    public func matches(_ answer: String) -> Bool { WordEngine.matches(answer, word: text) }
    /// Hint n (1…): the first n words given in full, the rest still in consonants.
    /// How many words at the start of the answer are already right (Yasin, 5 Dec: typed "LA", the word hint must
    /// give the next word, not "LA" again).
    public func rightWords(_ answer: String) -> Int {
        let full = text.split(whereSeparator: { $0.isWhitespace || "-‐‑–—".contains($0) }).map { WordEngine.normalize(String($0)) }.filter { !$0.isEmpty }
        let typed = answer.split(whereSeparator: { $0.isWhitespace || "-‐‑–—".contains($0) }).map { WordEngine.normalize(String($0)) }.filter { !$0.isEmpty }
        return zip(typed, full).prefix { $0 == $1 }.count
    }
    /// The words shown in full after a word hint: one after those already shown or already typed right.
    public func nextWords(shown: Int, answer: String) -> Int { min(wordCount, max(shown, rightWords(answer)) + 1) }
    public func hinted(_ words: Int) -> String {
        let full = text.split(whereSeparator: { $0.isWhitespace || "-‐‑–—".contains($0) }).map(String.init).filter { !WordEngine.normalize($0).isEmpty }
        let board = shown.split(separator: " ").map(String.init)
        // A word given in full keeps its accents ("VÉRITÉ", Yasin 5 Dec); only punctuation around it goes.
        func shownWord(_ word: String) -> String {
            String(word.uppercased(with: Locale(identifier: "fr_FR")).filter { $0.isLetter || "'’".contains($0) })
        }
        return board.indices.map { $0 < words && $0 < full.count ? shownWord(full[$0]) : board[$0] }.joined(separator: " ")
    }
}

/// One finished Défi game (grid or phrase): its time with the hints' penalty already in.
public struct DefiResult: Codable, Hashable, Sendable {
    public var timeMs: Int
    public var hints: Int?
    public init(timeMs: Int, hints: Int = 0) { self.timeMs = timeMs; self.hints = hints }
}

/// What this player did of a day's Défi besides the Mot du jour (kept in the progress, synced).
public struct DefiDay: Codable, Hashable, Sendable {
    public var grid: DefiResult?
    public var phrase: DefiResult?
    public init(grid: DefiResult? = nil, phrase: DefiResult? = nil) { self.grid = grid; self.phrase = phrase }
    public func merged(with other: DefiDay) -> DefiDay {
        func best(_ a: DefiResult?, _ b: DefiResult?) -> DefiResult? {
            guard let a else { return b }
            guard let b else { return a }
            return b.timeMs < a.timeMs ? b : a
        }
        return DefiDay(grid: best(grid, other.grid), phrase: best(phrase, other.phrase))
    }
}

public enum DefiKind: String, CaseIterable, Sendable {
    case grid = "grille", phrase = "phrase"
    public var title: String { self == .grid ? "Grille du jour" : "Phrase du jour" }
}

public enum DefiSchedule {
    /// The first day of the Défi: from here the grids and phrases follow each other, one per day.
    public static let start = "2026-12-07"
    /// Each hint costs 20 seconds.
    public static let hintMs = 20_000
    /// Rankings: one number per result, the day first, then the time.
    public static let daySpan = 10_000_000
    public static let minMs = 3_000
    /// A time counts 30 min at most, like the Mot du jour's 10 min (Yasin, 5 Dec): a grid opened at midnight and
    /// finished in the afternoon shows 30:00, not 15 hours. The rules accept up to 1 h.
    public static let maxMs = 1_800_000

    private static func index(_ key: String, _ count: Int) -> Int {
        let day = DailySchedule.dayNumber(forKey: key) ?? 0
        let first = DailySchedule.dayNumber(forKey: start) ?? 0
        return ((day - first) % count + count) % count
    }
    public static func grid(forKey key: String) -> DefiGrid {
        if longest { return longestGrid }
        return DefiContent.dated[key]?.grid ?? DefiContent.grids[index(key, DefiContent.grids.count)]
    }
    public static func phrase(forKey key: String) -> DefiPhrase {
        if longest { return longestPhrase }
        return DefiContent.dated[key]?.phrase ?? DefiContent.phrases[index(key, DefiContent.phrases.count)]
    }
    /// UI tests only (`--uitesting --defi-longest`): every day shows the longest mystery word and the longest phrase,
    /// to look at the worst case on every screen size. Never on for players (no such launch argument).
    static let longest: Bool = ProcessInfo.processInfo.arguments.contains("--uitesting") && ProcessInfo.processInfo.arguments.contains("--defi-longest")
    static let longestGrid: DefiGrid = (DefiContent.grids + DefiContent.dated.values.map { $0.grid }).max { $0.mystery.count < $1.mystery.count }!
    static let longestPhrase: DefiPhrase = (DefiContent.phrases + DefiContent.dated.values.map { $0.phrase }).max { $0.text.count < $1.text.count }!
    public static func rank(day: String, timeMs: Int) -> Int? { DailyScore.dayIndex(day).map { $0 * daySpan + min(max(timeMs, minMs), maxMs) } }
    public static func dayBase(_ day: String) -> Int? { DailyScore.dayIndex(day).map { $0 * daySpan } }
}

/// Where a player stands in the Défi: today's three steps, the week's dots, the streak and the unlocked rewards.
public enum DefiProgress {
    /// The Mot du jour counts once played on its day (found, revealed or lost: it is done).
    public static func dailyDone(_ progress: Progress, day: String) -> Bool {
        progress.attempts.contains { $0.mode == .daily && $0.dailyKey == day && $0.onTime }
    }
    public static func steps(_ progress: Progress, day: String) -> [Bool] {
        let d = progress.defi?[day]
        return [dailyDone(progress, day: day), d?.grid != nil, d?.phrase != nil]
    }
    public static func done(_ progress: Progress, day: String) -> Int { steps(progress, day: day).filter { $0 }.count }
    public static func complete(_ progress: Progress, day: String) -> Bool { done(progress, day: day) == 3 }
    /// Days with the three steps done, all time: what unlocks colours and signs.
    public static func completedDays(_ progress: Progress) -> Int {
        (progress.defi?.keys).map { $0.filter { complete(progress, day: $0) }.count } ?? 0
    }
    /// Full days in a row, up to today (or yesterday while today is not complete yet).
    public static func streak(_ progress: Progress, today: String) -> Int {
        var day = complete(progress, day: today) ? today : DailySchedule.shift(today, by: -1)
        var count = 0
        while complete(progress, day: day) { count += 1; day = DailySchedule.shift(day, by: -1) }
        return count
    }
    /// Monday to Sunday of the week holding `day`.
    public static func week(_ day: String) -> [String] {
        let n = DailySchedule.dayNumber(forKey: day) ?? 0
        let monday = DailySchedule.shift(day, by: -(((n % 7) + 7) % 7))
        return (0..<7).map { DailySchedule.shift(monday, by: $0) }
    }
}

/// The vowels' colour, unlocked by completed Défi days (gold is everyone's).
public enum VowelColor: String, CaseIterable, Sendable {
    case gold = "or", mint = "menthe", coral = "corail", lavender = "lavande", sky = "ciel", platinum = "platine"
    public var title: String {
        switch self {
        case .gold: "Or"
        case .mint: "Menthe"
        case .coral: "Corail"
        case .lavender: "Lavande"
        case .sky: "Ciel"
        case .platinum: "Platine"
        }
    }
    public var defis: Int {
        switch self {
        case .gold: 0
        case .mint: 3
        case .coral: 7
        case .lavender: 15
        case .sky: 30
        case .platinum: 60
        }
    }
    public static func of(_ key: String?) -> VowelColor { key.flatMap(VowelColor.init(rawValue:)) ?? .gold }
    /// The next colour to unlock, nil once they all are.
    public static func next(done: Int) -> VowelColor? { allCases.first { $0.defis > done } }
    public func unlocked(done: Int) -> Bool { done >= defis }
}

extension DailySchedule {
    /// The day key `days` days after `key` (before when negative), calendar days in UTC so time zones never shift it.
    public static func shift(_ key: String, by days: Int) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        let parts = key.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3, let date = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])),
              let moved = calendar.date(byAdding: .day, value: days, to: date) else { return key }
        let c = calendar.dateComponents([.year, .month, .day], from: moved)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
}
