import Foundation

/// Grilles en illimité: a new 6 × 6 grid as often as the player wants, built on the phone from the Classique cards
/// of one theme (their clues become the grid's clues). Same rules as the Grille du jour (Scripts/generate_defi.py):
/// each word on a straight line in one of 8 directions, read at one place only, and the cells left over are exactly
/// the mystery word's consonants, shuffled. The same seed gives the same grid on Android (EndlessGrid.kt).
/// Practice only: no ranking, nothing sent to the server.
public enum EndlessGrid {
    /// The themes drawn, in this order (Sports also takes the Football cards). Général and Verbes are too vague for a theme.
    public static let themes: [Category] = [.cuisine, .animals, .geography, .cinema, .nature, .science, .jobs, .sports, .objects]
    private static let n = DefiGrid.size
    private static let dirs: [(Int, Int)] = [(0, 1), (1, 0), (1, 1), (-1, 1), (0, -1), (-1, 0), (-1, -1), (1, -1)]
    private static let minWords = 7, maxWords = 12, candidateCount = 14

    /// Easy and medium cards of one word (no space, hyphen or apostrophe), by theme, in the catalogue's order.
    private static let pools: [[Card]] = themes.map { theme in
        ModeCatalogue.cards.filter { card in
            theme.includes(card.category) && card.difficulty != .hard && card.wordFull.allSatisfy(\.isLetter)
        }
    }

    /// The grid of this seed: always one (a Grille du jour of the list in the very unlikely case nothing fits).
    public static func make(seed: UInt64) -> DefiGrid {
        build(seed: seed, pools: pools, labels: themes.map(\.rawValue))
            ?? DefiContent.grids[Int(seed % UInt64(DefiContent.grids.count))]
    }

    /// The grid of this seed from these card pools, one per theme; nil when 300 tries found none.
    static func build(seed: UInt64, pools: [[Card]], labels: [String]) -> DefiGrid? {
        var r = ModeRandom(seed: seed)
        for _ in 0..<300 {
            let theme = r.int(pools.count)
            let pool = pools[theme]
            let mysteries = pool.filter { (4...7).contains(WordEngine.consonants($0.wordFull).count) && WordEngine.normalize($0.wordFull).count <= 12 }
            if mysteries.isEmpty { continue }
            let mystery = mysteries[r.int(mysteries.count)]
            let key = WordEngine.consonants(mystery.wordFull)
            let words = candidates(pool.filter {
                let k = WordEngine.consonants($0.wordFull)
                return (2...6).contains(k.count) && k != key
            }, &r)
            for _ in 0..<30 {
                if let placed = place(words, key: key, &r) {
                    return DefiGrid(theme: labels[theme], mystery: mystery.wordFull.uppercased(), clue: clue(mystery.hint), letters: placed.letters,
                                    words: placed.words.map { DefiWord(word: $0.card.wordFull.uppercased(), clue: clue($0.card.hint), cells: $0.cells) })
                }
            }
        }
        return nil
    }

    /// A card's hint as a grid clue: without its final full stop, like the Grille du jour's clues.
    private static func clue(_ hint: String) -> String {
        var text = hint.trimmingCharacters(in: .whitespaces)
        if text.hasSuffix(".") { text.removeLast() }
        return text.trimmingCharacters(in: .whitespaces)
    }

    /// Up to 14 cards drawn at random, each with its own consonants (two words read the same would be ambiguous).
    private static func candidates(_ pool: [Card], _ r: inout ModeRandom) -> [Card] {
        var order = Array(pool.indices)
        shuffle(&order, &r)
        var seen = Set<String>(), picked: [Card] = []
        for i in order {
            if picked.count == candidateCount { break }
            if seen.insert(WordEngine.consonants(pool[i].wordFull)).inserted { picked.append(pool[i]) }
        }
        return picked
    }

    private static func shuffle<T>(_ list: inout [T], _ r: inout ModeRandom) {
        guard list.count > 1 else { return }
        for i in stride(from: list.count - 1, through: 1, by: -1) {
            list.swapAt(i, r.int(i + 1))
        }
    }

    /// Places the words one by one, longest first (the 4 longest, then the rest in a random order), skipping those that
    /// don't fit, until the free cells are just as many as the mystery word's consonants. Nil when it doesn't add up.
    private static func place(_ words: [Card], key: String, _ r: inout ModeRandom) -> (letters: String, words: [(card: Card, cells: [Int])])? {
        let keyChars = Array(key)
        var grid = [Character](repeating: " ", count: n * n)
        let skeletons = words.map { Array(WordEngine.consonants($0.wordFull)) }
        var ties: [UInt64] = []
        for _ in words { ties.append(r.next()) }
        let sorted = words.indices.sorted { a, b in
            skeletons[a].count != skeletons[b].count ? skeletons[a].count > skeletons[b].count : ties[a] < ties[b]
        }
        var rest = Array(sorted.dropFirst(4))
        shuffle(&rest, &r)
        let order = Array(sorted.prefix(4)) + rest
        var paths: [(index: Int, cells: [Int])] = []
        for index in order {
            if paths.count >= maxWords { break }
            let k = skeletons[index]
            let freeNow = grid.filter { $0 == " " }.count
            for _ in 0..<200 {
                let (dr, dc) = dirs[r.int(dirs.count)]
                let r0 = r.int(n), c0 = r.int(n)
                let r1 = r0 + dr * (k.count - 1), c1 = c0 + dc * (k.count - 1)
                guard (0..<n).contains(r1), (0..<n).contains(c1) else { continue }
                let path = k.indices.map { (r0 + dr * $0) * n + c0 + dc * $0 }
                if path.enumerated().contains(where: { grid[$0.element] != " " && grid[$0.element] != k[$0.offset] }) { continue }
                let newCells = path.filter { grid[$0] == " " }.count
                if newCells == 0 || freeNow - newCells < keyChars.count { continue }
                for (i, p) in path.enumerated() { grid[p] = k[i] }
                paths.append((index: index, cells: path))
                break
            }
            if grid.filter({ $0 == " " }).count == keyChars.count { break }
        }
        let free = grid.indices.filter { grid[$0] == " " }
        guard free.count == keyChars.count, paths.count >= minWords else { return nil }
        var mix = keyChars
        for _ in 0..<20 {
            shuffle(&mix, &r)
            if mix != keyChars { break }
        }
        for (i, p) in free.enumerated() { grid[p] = mix[i] }
        let letters = String(grid)
        // Each word must read at one place only: elsewhere the player would find a "wrong" spot the app refuses.
        if paths.contains(where: { lines(grid, skeletons[$0.index]) != 1 }) { return nil }
        // The clues in the cards' drawn order, not the placing order.
        return (letters: letters, words: paths.sorted { $0.index < $1.index }.map { (card: words[$0.index], cells: $0.cells) })
    }

    /// How many different straight lines read `k` (either way counts: the reversed reading is another direction).
    private static func lines(_ letters: [Character], _ k: [Character]) -> Int {
        var found = Set<Set<Int>>()
        for start in 0..<n * n {
            for (dr, dc) in dirs {
                let r0 = start / n, c0 = start % n
                let r1 = r0 + dr * (k.count - 1), c1 = c0 + dc * (k.count - 1)
                guard (0..<n).contains(r1), (0..<n).contains(c1) else { continue }
                let path = k.indices.map { (r0 + dr * $0) * n + c0 + dc * $0 }
                if path.enumerated().allSatisfy({ letters[$0.element] == k[$0.offset] }) { found.insert(Set(path)) }
            }
        }
        return found.count
    }
}
