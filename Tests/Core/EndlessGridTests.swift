import XCTest
@testable import CNSNNCore

final class EndlessGridTests: XCTestCase {
    /// Same checks as every Grille du jour, on many seeds: the words, their single reading, the mystery word.
    func testEveryGridFollowsTheGridRules() {
        let fallback = Set(DefiContent.grids)
        for seed in UInt64(0)..<300 {
            let grid = EndlessGrid.make(seed: seed)
            XCTAssertFalse(fallback.contains(grid), "\(seed)")
            XCTAssertEqual(grid.letters.count, 36)
            XCTAssertTrue(grid.letters.allSatisfy { "BCDFGHJKLMNPQRSTVWXZ".contains($0) }, grid.letters)
            XCTAssertTrue((7...12).contains(grid.words.count))
            XCTAssertEqual(Set(grid.words.map(\.consonants)).count, grid.words.count)
            for (index, word) in grid.words.enumerated() {
                XCTAssertEqual(String(word.cells.map(grid.letter)), word.consonants, word.word)
                XCTAssertEqual(DefiGrid.line(word.cells.first!, word.cells.last!), word.cells, word.word)
                XCTAssertEqual(grid.match(word.cells, found: []), index, word.word)
                XCTAssertEqual(grid.match(word.cells.reversed(), found: []), index, word.word)
                XCTAssertFalse(word.clue.isEmpty)
            }
            XCTAssertEqual(grid.freeCells.map(grid.letter).sorted(), Array(WordEngine.consonants(grid.mystery)).sorted(), grid.mystery)
            XCTAssertTrue(grid.mysteryMatches(grid.mystery.lowercased()))
            XCTAssertFalse(grid.words.map(\.word).contains(grid.mystery))
            XCTAssertTrue(EndlessGrid.themes.map(\.rawValue).contains(grid.theme))
        }
    }

    func testSameSeedSameGridAndSeedsDiffer() {
        XCTAssertEqual(EndlessGrid.make(seed: 42), EndlessGrid.make(seed: 42))
        XCTAssertEqual(Set((UInt64(0)..<300).map { EndlessGrid.make(seed: $0).letters }).count, 300)
    }

    /// Android builds the very same grids (EndlessGridTest.kt holds the same values). Built from the first Grilles du
    /// jour's words, which never change, so new Classique cards don't change these values.
    func testSameGridsAsAndroid() {
        let pools: [[Card]] = DefiContent.grids.prefix(9).map { grid in
            (grid.words.map { ($0.word, $0.clue) } + [(grid.mystery, grid.clue)]).map { word, clue in
                Card(id: word, wordFull: word, hint: clue, category: .general, difficulty: .easy)
            }
        }
        let vectors: [(UInt64, String, String)] = [
            (0, "TICKET", "CFTLTTSPCTTRPRJCTRBCHCFFNNRCMKDSFLMD"),
            (1, "CHOCOLAT", "PLLHTMSKGVRFVRGLSLCLTNNBGNTRVHBNHMMC"),
            (42, "CHOCOLAT", "MHTPLLFBSTCKLNLNSRGHGNLVVMRBCHRMVGNT"),
            (2026, "CHOCOLAT", "NGNRMTHGBRCHCLTRFFLLTNHCSDNMRGBSCTTC"),
            (18_446_744_073_709_551_615, "COQUILLAGE", "QGCCRGCRRTCVRQVNNDLNTTHPLLTCTHBLNLRN"),
        ]
        for (seed, mystery, letters) in vectors {
            let grid = EndlessGrid.build(seed: seed, pools: pools, labels: pools.indices.map { "T\($0)" })
            XCTAssertEqual(grid?.mystery, mystery, "\(seed)")
            XCTAssertEqual(grid?.letters, letters, "\(seed)")
        }
    }
}
